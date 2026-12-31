package io.github.yomitsuapp.yomitsu.reader.text

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.yomitsuapp.parsers.site.yomitsu.QidianChapterExtractor
import io.github.yomitsuapp.yomitsu.core.network.cookies.CookieSyncHelper
import io.github.yomitsuapp.yomitsu.core.network.cookies.MutableCookieJar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONTokener
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Post-captcha offscreen WebView fallback for Qidian chapters (`qidian.com` / `m.qidian.com`)
 * whose SSR HTTP response returned a truncated snippet or empty stub even after the user already
 * cleared verification in [CookieManager].
 *
 * Strictly passive read-only DOM wait (`#j_chapterBox` / `.main-text-wrap` / `main.content`):
 * aborts immediately if a captcha/challenge or paid VIP paywall appears (never attempts to solve,
 * click, or bypass any challenge or paywall).
 */
@Singleton
class QidianWebViewChapterFetcher @Inject constructor(
	@ApplicationContext private val context: Context,
	private val cookieJar: MutableCookieJar,
) {

	@SuppressLint("SetJavaScriptEnabled")
	suspend fun fetchHydratedChapterHtml(
		chapterUrl: String,
		maxWaitMs: Long = 14_000L,
	): String? = withContext(Dispatchers.Main) {
		var webView: WebView? = null
		try {
			CookieManager.getInstance().setAcceptCookie(true)
			CookieSyncHelper.flushForUrl(chapterUrl, cookieJar)
			val wv = WebView(context).apply {
				setBackgroundColor(Color.TRANSPARENT)
				settings.apply {
					javaScriptEnabled = true
					domStorageEnabled = true
					loadsImagesAutomatically = false
					blockNetworkImage = true
					cacheMode = WebSettings.LOAD_DEFAULT
					mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
				}
			}
			webView = wv

			val loaded = withTimeoutOrNull(8_000L) {
				suspendCancellableCoroutine { cont ->
					var resumed = false
					fun finish(ok: Boolean) {
						if (!resumed && cont.isActive) {
							resumed = true
							cont.resume(ok)
						}
					}
					wv.webViewClient = object : WebViewClient() {
						override fun onPageFinished(view: WebView?, url: String?) {
							CookieSyncHelper.flushForUrl(url ?: chapterUrl, cookieJar)
							finish(true)
						}

						override fun onReceivedError(
							view: WebView?,
							request: WebResourceRequest?,
							error: WebResourceError?,
						) {
							if (request?.isForMainFrame == true) finish(false)
						}
					}
					wv.loadUrl(chapterUrl, mapOf("Referer" to "https://m.qidian.com/"))
				}
			} ?: false

			if (!loaded) return@withContext null

			val start = System.currentTimeMillis()
			var lastCount = -1
			var stablePolls = 0
			var scrollStep = 0
			while (System.currentTimeMillis() - start < maxWaitMs) {
				val state = evalString(wv, CHECK_DOM_JS).orEmpty()
				if (state == "CHALLENGE") return@withContext null
				if (state == "VIP") {
					val rawHtml = evalString(wv, "document.documentElement ? document.documentElement.outerHTML : ''")
					if (!rawHtml.isNullOrBlank()) {
						val parsed = QidianChapterExtractor.extractFromHtml(rawHtml, chapterUrl)
						if (parsed.html.isNotBlank() && parsed.isVipLocked) {
							CookieSyncHelper.flushForUrl(wv.url ?: chapterUrl, cookieJar)
							return@withContext parsed.html
						}
					}
					return@withContext null
				}
				val count = state.toIntOrNull() ?: 0
				if (count > 0 && count == lastCount) {
					stablePolls++
					if (count >= 4 && stablePolls >= 2) {
						val rawHtml = evalString(wv, "document.documentElement ? document.documentElement.outerHTML : ''")
						if (!rawHtml.isNullOrBlank()) {
							val parsed = QidianChapterExtractor.extractFromHtml(rawHtml, chapterUrl)
							if (parsed.html.isNotBlank() && parsed.paragraphs.isNotEmpty()) {
								CookieSyncHelper.flushForUrl(wv.url ?: chapterUrl, cookieJar)
								return@withContext parsed.html
							}
						}
					}
				} else {
					stablePolls = 0
					lastCount = count
				}
				// Scroll down in steps to trigger lazy chapter hydration.
				val scrollY = (++scrollStep) * 1200
				evalString(wv, "window.scrollTo(0, $scrollY); 'ok'")
				delay(450L)
			}
			// Timeout fallback: return whatever unlocked paragraphs finished hydrating.
			val rawHtml = evalString(wv, "document.documentElement ? document.documentElement.outerHTML : ''")
			if (!rawHtml.isNullOrBlank()) {
				val parsed = QidianChapterExtractor.extractFromHtml(rawHtml, chapterUrl)
				if (parsed.html.isNotBlank() && parsed.paragraphs.isNotEmpty()) {
					CookieSyncHelper.flushForUrl(wv.url ?: chapterUrl, cookieJar)
					return@withContext parsed.html
				}
			}
			null
		} catch (_: Throwable) {
			null
		} finally {
			runCatching {
				webView?.stopLoading()
				webView?.webViewClient = WebViewClient()
				webView?.loadUrl("about:blank")
				webView?.destroy()
			}
		}
	}

	private suspend fun evalString(wv: WebView, script: String): String? =
		suspendCancellableCoroutine { cont ->
			wv.evaluateJavascript(script) { raw ->
				val decoded = if (raw.isNullOrBlank() || raw == "null") null else {
					runCatching { JSONTokener(raw).nextValue()?.toString() }.getOrNull()
				}
				if (cont.isActive) cont.resume(decoded)
			}
		}

	private companion object {
		private val CHECK_DOM_JS = """
			(function() {
				var t = (document.title || '').toLowerCase();
				if (t.indexOf('just a moment') !== -1 || t.indexOf('captcha') !== -1 || document.querySelector('#cf-challenge-running, .cf-turnstile, #tcaptcha_transform')) {
					return 'CHALLENGE';
				}
				if (document.querySelector('.vip-limit-wrap, .j_subscribeBtn, #j_buyChapterBtn')) {
					return 'VIP';
				}
				var paras = document.querySelectorAll('#j_chapterBox .read-content p, .main-text-wrap .read-content p, #j_chapterBox p, .main-text-wrap p, main.content p > span.content-text, .read-content p');
				return String(paras ? paras.length : 0);
			})();
		""".trimIndent()
	}
}
