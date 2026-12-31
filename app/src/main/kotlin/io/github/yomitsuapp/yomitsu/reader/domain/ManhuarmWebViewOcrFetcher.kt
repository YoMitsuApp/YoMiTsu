package io.github.yomitsuapp.yomitsu.reader.domain

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Message
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.yomitsuapp.parsers.site.madara.en.BubbleOverlayBox
import io.github.yomitsuapp.parsers.site.madara.en.ManhuarmOverlayCache
import io.github.yomitsuapp.yomitsu.core.network.cookies.CookieSyncHelper
import io.github.yomitsuapp.yomitsu.core.network.cookies.MutableCookieJar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Reusable warm-pool offscreen WebView overlay extractor for `manhuarm.com` / `manhuarmmtl.com`.
 *
 * - Blocks ad/popunder domains in `shouldInterceptRequest`.
 * - Disables popup windows (`setSupportMultipleWindows(false)` + `onCreateWindow` returning `false`).
 * - Cancels off-domain redirects (`shouldOverrideUrlLoading` / `onPageStarted`) and navigates back.
 * - Step-scrolls the full chapter container height using a `MutationObserver` so lazy speech
 *   bubbles hydrate completely before extraction.
 * - Strictly passive read-only inspection: aborts immediately on CAPTCHA/Cloudflare gates.
 */
@Singleton
class ManhuarmWebViewOcrFetcher @Inject constructor(
	@ApplicationContext private val context: Context,
	private val cookieJar: MutableCookieJar,
) {
	private val poolMutex = Mutex()
	private var warmWebView: WebView? = null

	@SuppressLint("SetJavaScriptEnabled")
	suspend fun fetchRenderedOcrMap(
		chapterUrl: String,
		maxScrollMs: Long = 14_000L,
	): Map<String, List<BubbleOverlayBox>> = poolMutex.withLock {
		withContext(Dispatchers.Main) {
			try {
				CookieManager.getInstance().setAcceptCookie(true)
				CookieSyncHelper.flushForUrl(chapterUrl, cookieJar)
				val wv = obtainWarmWebView()

				val pageLoaded = withTimeoutOrNull(7_000L) {
					suspendCancellableCoroutine { cont ->
						var resumed = false
						fun finish(ok: Boolean) {
							if (!resumed && cont.isActive) {
								resumed = true
								cont.resume(ok)
							}
						}
						wv.webViewClient = object : WebViewClient() {
							override fun shouldInterceptRequest(
								view: WebView?,
								request: WebResourceRequest?,
							): WebResourceResponse? {
								val reqUrl = request?.url?.toString()?.lowercase().orEmpty()
								if (isBlockedAdUrl(reqUrl)) {
									return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
								}
								return super.shouldInterceptRequest(view, request)
							}

							override fun shouldOverrideUrlLoading(
								view: WebView?,
								request: WebResourceRequest?,
							): Boolean {
								val target = request?.url?.toString().orEmpty()
								if (target.startsWith("http") && !isAllowedManhuarmUrl(target)) {
									return true // Cancel off-domain ad redirect
								}
								return false
							}

							override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
								if (!url.isNullOrBlank() && url.startsWith("http") && !isAllowedManhuarmUrl(url)) {
									view?.stopLoading()
									if (view?.canGoBack() == true) {
										view.goBack()
									}
									return
								}
								super.onPageStarted(view, url, favicon)
							}

							override fun onPageFinished(view: WebView?, url: String?) {
								if (!url.isNullOrBlank() && url.startsWith("http") && !isAllowedManhuarmUrl(url)) {
									if (view?.canGoBack() == true) view.goBack()
									return
								}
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
						wv.loadUrl(chapterUrl, mapOf("Referer" to "https://manhuarm.com/"))
					}
				} ?: false
				if (!pageLoaded) return@withContext emptyMap()

				val challenge = evaluateSimpleString(wv, CHALLENGE_CHECK_JS)
				if (challenge == "CHALLENGE") return@withContext emptyMap()

				// Event-driven MutationObserver wait for initial overlay hydration.
				withTimeoutOrNull(2_700L) {
					awaitOverlaysViaObserver(wv)
				}

				val accumulated = LinkedHashMap<String, MutableList<BubbleOverlayBox>>()
				val seenBubbleIds = HashSet<String>()

				// Extract initial viewport overlays, then step-scroll full chapter height waiting on observer.
				evaluateExtractionScript(wv)?.takeIf { it.isNotBlank() }?.let {
					mergeJsExtractionPayload(chapterUrl, it, accumulated, seenBubbleIds)
				}

				val scrollStart = System.currentTimeMillis()
				var scrollStep = 1
				var lastHeight = 0
				while (System.currentTimeMillis() - scrollStart < maxScrollMs && scrollStep <= 40) {
					val scrollHeight = evaluateSimpleNumber(
						wv,
						"Math.max(document.body ? document.body.scrollHeight : 0, document.documentElement ? document.documentElement.scrollHeight : 0)",
					)
					val scrollY = scrollStep * 1200
					evaluateSimpleNumber(wv, "window.scrollTo(0, $scrollY); 1")
					// Brief MutationObserver settle for newly scrolled-in bubble elements
					awaitScrollHydrationTick(wv, settleMs = 260L)
					evaluateExtractionScript(wv)?.takeIf { it.isNotBlank() }?.let {
						mergeJsExtractionPayload(chapterUrl, it, accumulated, seenBubbleIds)
					}
					if (scrollHeight > 0 && scrollY >= scrollHeight && scrollHeight == lastHeight) {
						// One final settle pass at the very bottom so trailing bubbles are never missed.
						delay(200L)
						evaluateExtractionScript(wv)?.takeIf { it.isNotBlank() }?.let {
							mergeJsExtractionPayload(chapterUrl, it, accumulated, seenBubbleIds)
						}
						break
					}
					lastHeight = scrollHeight
					scrollStep++
				}

				if (accumulated.isNotEmpty()) {
					ManhuarmOverlayCache.putChapterMap(chapterUrl, accumulated)
				}
				CookieSyncHelper.flushForUrl(wv.url ?: chapterUrl, cookieJar)
				runCatching {
					wv.stopLoading()
					wv.loadUrl("about:blank")
				}
				accumulated
			} catch (_: Throwable) {
				releaseWarmWebView()
				emptyMap()
			}
		}
	}

	@SuppressLint("SetJavaScriptEnabled")
	private fun obtainWarmWebView(): WebView {
		warmWebView?.let { return it }
		return WebView(context).apply {
			setBackgroundColor(Color.TRANSPARENT)
			settings.apply {
				javaScriptEnabled = true
				domStorageEnabled = true
				loadsImagesAutomatically = true
				blockNetworkImage = false
				setSupportMultipleWindows(false)
				javaScriptCanOpenWindowsAutomatically = false
				cacheMode = WebSettings.LOAD_CACHE_ELSE_NETWORK
				useWideViewPort = true
				loadWithOverviewMode = true
				mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
			}
			webChromeClient = object : WebChromeClient() {
				override fun onCreateWindow(
					view: WebView?,
					isDialog: Boolean,
					isUserGesture: Boolean,
					resultMsg: Message?,
				): Boolean = false
			}
			measure(
				View.MeasureSpec.makeMeasureSpec(CANONICAL_WIDTH_PX, View.MeasureSpec.EXACTLY),
				View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
			)
			layout(0, 0, CANONICAL_WIDTH_PX, 2400)
		}.also { warmWebView = it }
	}

	fun releaseWarmWebView() {
		runCatching {
			warmWebView?.stopLoading()
			warmWebView?.webViewClient = WebViewClient()
			warmWebView?.loadUrl("about:blank")
			warmWebView?.destroy()
		}
		warmWebView = null
	}

	private suspend fun awaitOverlaysViaObserver(wv: WebView): Boolean {
		evaluateSimpleString(wv, INSTALL_OBSERVER_JS)
		val deadline = System.currentTimeMillis() + OBSERVER_TIMEOUT_MS
		while (System.currentTimeMillis() < deadline) {
			val flag = evaluateSimpleString(wv, "window.__ymOcrReady ? '1' : '0'")
			if (flag == "1") return true
			delay(110L)
		}
		return false
	}

	private suspend fun awaitScrollHydrationTick(wv: WebView, settleMs: Long) {
		val before = evaluateSimpleNumber(wv, "window.__ymOcrMutations || 0")
		delay(120L)
		val mid = evaluateSimpleNumber(wv, "window.__ymOcrMutations || 0")
		if (mid > before) {
			delay(settleMs)
		}
	}

	private suspend fun evaluateSimpleNumber(wv: WebView, script: String): Int =
		suspendCancellableCoroutine { cont ->
			wv.evaluateJavascript("(function(){ return $script; })();") { raw ->
				val parsed = raw?.trim()?.toDoubleOrNull()?.toInt() ?: 0
				if (cont.isActive) cont.resume(parsed)
			}
		}

	private suspend fun evaluateSimpleString(wv: WebView, script: String): String? =
		suspendCancellableCoroutine { cont ->
			wv.evaluateJavascript(script) { raw ->
				if (cont.isActive) cont.resume(decodeJsString(raw))
			}
		}

	private suspend fun evaluateExtractionScript(wv: WebView): String? =
		suspendCancellableCoroutine { cont ->
			wv.evaluateJavascript(EXTRACT_OCR_JS) { raw ->
				if (cont.isActive) cont.resume(decodeJsString(raw))
			}
		}

	private fun decodeJsString(raw: String?): String? {
		if (raw.isNullOrBlank() || raw == "null") return null
		return runCatching {
			val decoded = JSONTokener(raw).nextValue()
			when (decoded) {
				is String -> decoded
				else -> raw
			}
		}.getOrNull()
	}

	private fun mergeJsExtractionPayload(
		chapterUrl: String,
		rawJson: String,
		out: MutableMap<String, MutableList<BubbleOverlayBox>>,
		seenIds: MutableSet<String>,
	) {
		val arr = runCatching { JSONArray(rawJson) }.getOrNull() ?: return
		val pageGroups = LinkedHashMap<Triple<String, Int, String>, MutableList<BubbleOverlayBox>>()
		for (i in 0 until arr.length()) {
			val o = arr.optJSONObject(i) ?: continue
			val imageUrl = o.optString("imageUrl").trim()
			val key = o.optString("key").lowercase().trim()
				.ifBlank { imageUrl.substringBefore('?').substringBefore('#').substringAfterLast('/').lowercase() }
			val pageIndex = o.optInt("pageIndex", -1)
			val text = o.optString("text").trim()
			if ((key.isEmpty() && imageUrl.isEmpty() && pageIndex < 0) || text.isEmpty()) continue
			val dedupId = o.optString("id").ifBlank { "$key|$pageIndex|${o.optDouble("left", 0.0).toInt()}|${o.optDouble("top", 0.0).toInt()}|$text" }
			if (!seenIds.add(dedupId)) continue
			val width = o.optDouble("width", 0.0).toFloat()
			val height = o.optDouble("height", 0.0).toFloat()
			if (width <= 0f || height <= 0f) continue
			val box = BubbleOverlayBox(
				left = o.optDouble("left", 0.0).toFloat(),
				top = o.optDouble("top", 0.0).toFloat(),
				width = width,
				height = height,
				pageWidth = o.optDouble("pageWidth", CANONICAL_WIDTH_PX.toDouble()).toFloat(),
				pageHeight = o.optDouble("pageHeight", 0.0).toFloat(),
				text = text,
				normalized = o.optBoolean("normalized", false),
				centerAligned = o.optBoolean("centerAligned", true),
				fillColor = o.optString("fill").ifBlank { null },
				outlineColor = o.optString("outline").ifBlank { null },
				fontSize = o.optDouble("fontSize", Double.NaN).toFloat().takeIf { !it.isNaN() && it > 0f },
				isSign = o.optBoolean("isSign", false),
				bgColor = o.optString("bgColor").ifBlank { null },
				fontWeight = o.optString("fontWeight").ifBlank { null },
				fontStyle = o.optString("fontStyle").ifBlank { null },
				textTransform = o.optString("textTransform").ifBlank { null },
				fontScale = o.optDouble("fontScale", 1.0).toFloat().takeIf { !it.isNaN() && it > 0f } ?: 1.0f,
			)
			if (key.isNotEmpty()) out.getOrPut(key) { ArrayList() }.add(box)
			if (imageUrl.isNotEmpty()) out.getOrPut(imageUrl) { ArrayList() }.add(box)
			if (pageIndex >= 0) out.getOrPut("idx:$pageIndex") { ArrayList() }.add(box)
			pageGroups.getOrPut(Triple(imageUrl, pageIndex, key)) { ArrayList() }.add(box)
		}
		for ((meta, boxes) in pageGroups) {
			ManhuarmOverlayCache.putPage(
				chapterUrl = chapterUrl,
				imageUrl = meta.first.ifBlank { null },
				pageIndex = meta.second.takeIf { it >= 0 },
				boxes = boxes,
			)
		}
	}

	companion object {
		private const val CANONICAL_WIDTH_PX = 940
		private const val OBSERVER_TIMEOUT_MS = 2_500L

		private val AD_BLOCK_TOKENS = listOf(
			"doubleclick",
			"googlesyndication",
			"google-analytics",
			"googletagmanager",
			"analytics",
			"popads",
			"popcash",
			"propellerads",
			"adsterra",
			"exoclick",
			"juicyads",
			"hilltopads",
			"onclickads",
			"monetag",
			"highperformanceformat",
			"syndication",
			"trafficjunky",
			"adnxs",
			"taboola",
			"outbrain",
			"mgid",
			"betting",
			"1xbet",
		)

		fun isBlockedAdUrl(url: String): Boolean {
			val low = url.lowercase()
			return AD_BLOCK_TOKENS.any { low.contains(it) }
		}

		fun isAllowedManhuarmUrl(url: String): Boolean {
			val host = runCatching { java.net.URI(url).host?.lowercase().orEmpty() }.getOrDefault("")
			return host.isEmpty() ||
				host == "manhuarm.com" ||
				host.endsWith(".manhuarm.com") ||
				host == "manhuarmtl.com" ||
				host.endsWith(".manhuarmtl.com") ||
				host == "manhuarmmtl.com" ||
				host.endsWith(".manhuarmmtl.com")
		}

		private val CHALLENGE_CHECK_JS = """
			(function() {
				var t = (document.title || '').toLowerCase();
				if (t.indexOf('just a moment') !== -1 || document.querySelector('#cf-challenge-running, .cf-turnstile, #tcaptcha_transform')) {
					return 'CHALLENGE';
				}
				return 'OK';
			})();
		""".trimIndent()

		private val INSTALL_OBSERVER_JS = """
			(function() {
				var sel = '.manga-ocr-button-overlay, #ocr-global-overlay-container [data-text], .ocr-overlay [style*="top"], .bubble-overlay [style*="top"], [data-ocr-text], [data-bubble-text]';
				window.__ymOcrMutations = window.__ymOcrMutations || 0;
				window.__ymOcrReady = document.querySelectorAll(sel).length > 0;
				try {
					if (!window.__ymOcrObs) {
						window.__ymOcrObs = new MutationObserver(function() {
							window.__ymOcrMutations = (window.__ymOcrMutations || 0) + 1;
							if (document.querySelectorAll(sel).length > 0) {
								window.__ymOcrReady = true;
							}
						});
						window.__ymOcrObs.observe(document.documentElement || document.body, { childList: true, subtree: true, attributes: true });
					}
					requestAnimationFrame(function() {
						if (document.querySelectorAll(sel).length > 0) {
							window.__ymOcrReady = true;
						}
					});
				} catch (e) {}
				return window.__ymOcrReady ? '1' : '0';
			})();
		""".trimIndent()

		private val EXTRACT_OCR_JS = """
			(function() {
				var out = [];
				var imgEls = Array.prototype.slice.call(
					document.querySelectorAll('div.reading-content img, div.page-break img, img.wp-manga-chapter-img, img.mrm-plain-page')
				);
				var imgMeta = [];
				for (var idx = 0; idx < imgEls.length; idx++) {
					var im = imgEls[idx];
					var r = im.getBoundingClientRect();
					var src = im.currentSrc || im.getAttribute('data-src') || im.getAttribute('src') || '';
					var fnameMatch = src.match(/(\d{1,5}[._](?:webp|png|jpe?g|avif))/i);
					imgMeta.push({
						el: im,
						idx: idx,
						src: src,
						key: fnameMatch ? fnameMatch[1].toLowerCase() : '',
						rect: r,
						absTop: r.top + window.scrollY,
						absLeft: r.left + window.scrollX,
						absBottom: r.bottom + window.scrollY,
						absRight: r.right + window.scrollX
					});
				}
				var nodes = document.querySelectorAll('.manga-ocr-button-overlay, #ocr-global-overlay-container [data-text], #ocr-global-overlay-container div[style*="top"], #ocr-global-overlay-container span[style*="top"], .ocr-overlay [style*="top"], .bubble-overlay [style*="top"], [data-ocr-text], [data-bubble-text]');
				for (var i = 0; i < nodes.length; i++) {
					var el = nodes[i];
					var span = el.querySelector('span');
					var txt = (el.getAttribute('data-text') || el.getAttribute('data-ocr-text') || el.getAttribute('data-bubble-text') || (span ? span.innerText : '') || el.innerText || el.textContent || '').trim();
					if (!txt) continue;

					var er = el.getBoundingClientRect();
					var eAbsTop = er.top + window.scrollY;
					var eAbsLeft = er.left + window.scrollX;
					var eAbsRight = er.right + window.scrollX;
					var eAbsBottom = er.bottom + window.scrollY;
					var cs = window.getComputedStyle ? window.getComputedStyle(el) : {};
					var st = el.style || {};

					var matched = null;
					var bestOverlap = 0;
					for (var j = 0; j < imgMeta.length; j++) {
						var mInfo = imgMeta[j];
						if (mInfo.rect.width <= 0 || mInfo.rect.height <= 0 || er.width <= 0 || er.height <= 0) continue;
						var ox = Math.max(0, Math.min(eAbsRight, mInfo.absRight) - Math.max(eAbsLeft, mInfo.absLeft));
						var oy = Math.max(0, Math.min(eAbsBottom, mInfo.absBottom) - Math.max(eAbsTop, mInfo.absTop));
						var area = ox * oy;
						if (area > bestOverlap) {
							bestOverlap = area;
							matched = mInfo;
						}
					}
					if (!matched) {
						var parentImg = el.parentElement ? el.parentElement.querySelector('img') : null;
						var idHint = (el.id || '') + ' ' + (el.getAttribute('data-page') || '') + ' ' + (el.getAttribute('data-image') || '') + ' ' + (parentImg ? (parentImg.currentSrc || parentImg.getAttribute('data-src') || parentImg.src || '') : '');
						var fm = idHint.match(/(\d{1,5}[._](?:webp|png|jpe?g|avif))/i);
						if (fm) {
							var hintKey = fm[1].toLowerCase();
							for (var k = 0; k < imgMeta.length; k++) {
								if (imgMeta[k].key === hintKey) { matched = imgMeta[k]; break; }
							}
						}
					}

					var bgColor = (el.getAttribute('data-bg') || cs.backgroundColor || '').trim();
					if (bgColor === 'rgba(0, 0, 0, 0)' || bgColor === 'transparent') bgColor = '';
					var fillColor = (el.getAttribute('data-fill') || cs.color || '').trim();
					var fontWeight = (el.getAttribute('data-weight') || cs.fontWeight || '').trim();
					var fontStyle = (el.getAttribute('data-style') || cs.fontStyle || '').trim();
					var textTransform = (el.getAttribute('data-transform') || cs.textTransform || '').trim();
					var isSign = (el.getAttribute('data-kind') || '').toLowerCase() === 'sign';
					var fontScale = parseFloat(el.getAttribute('data-font-scale')) || (isSign ? 1.15 : 1.0);
					var fs = parseFloat(el.getAttribute('data-base-font-size')) || parseFloat(st.fontSize) || parseFloat(cs.fontSize) || 0;

					if (matched && matched.rect.width > 20 && matched.rect.height > 20 && er.width > 0 && er.height > 0) {
						out.push({
							id: el.id || ((matched.key || matched.idx) + '-' + i),
							key: matched.key || '',
							imageUrl: matched.src || '',
							pageIndex: matched.idx,
							text: txt,
							left: Math.max(0, Math.min(0.98, (eAbsLeft - matched.absLeft) / matched.rect.width)),
							top: Math.max(0, Math.min(0.98, (eAbsTop - matched.absTop) / matched.rect.height)),
							width: Math.max(0.05, Math.min(0.96, er.width / matched.rect.width)),
							height: Math.max(0.02, Math.min(0.90, er.height / matched.rect.height)),
							pageWidth: matched.rect.width,
							pageHeight: matched.rect.height,
							normalized: true,
							centerAligned: false,
							fill: fillColor,
							outline: el.getAttribute('data-outline') || '',
							bgColor: bgColor,
							fontWeight: fontWeight,
							fontStyle: fontStyle,
							textTransform: textTransform,
							fontScale: fontScale,
							fontSize: fs > 0 ? (fs / matched.rect.width) : null,
							isSign: isSign
						});
						continue;
					}

					var pImg = el.parentElement ? el.parentElement.querySelector('img') : null;
					var rawId = (el.id || '') + ' ' + (el.getAttribute('data-page') || '') + ' ' + (el.getAttribute('data-image') || '') + ' ' + (pImg ? (pImg.currentSrc || pImg.getAttribute('data-src') || pImg.src || '') : '');
					var km = rawId.match(/(\d{1,5}[._](?:webp|png|jpe?g|avif))/i);
					if (!km && !matched) continue;
					var key = km ? km[1].toLowerCase() : (matched ? matched.key : '');
					var rawLeft = String(st.left || '');
					var rawTop = String(st.top || '');
					var rawW = String(st.width || '');
					var rawH = String(st.height || '');
					var isPct = rawLeft.indexOf('%') !== -1 && rawTop.indexOf('%') !== -1;
					var left = isPct ? (parseFloat(rawLeft) / 100.0) : (parseFloat(rawLeft) || 0);
					var top = isPct ? (parseFloat(rawTop) / 100.0) : (parseFloat(rawTop) || 0);
					var w = isPct ? ((rawW.indexOf('%') !== -1 ? parseFloat(rawW) : 22) / 100.0) : (parseFloat(el.getAttribute('data-box-width')) || parseFloat(rawW) || 0);
					var h = isPct ? ((rawH.indexOf('%') !== -1 ? parseFloat(rawH) : 10) / 100.0) : (parseFloat(el.getAttribute('data-box-height')) || parseFloat(rawH) || 0);
					if (w <= 0 || h <= 0) continue;
					out.push({
						id: el.id || (key + '-' + i),
						key: key,
						imageUrl: matched ? matched.src : '',
						pageIndex: matched ? matched.idx : -1,
						text: txt,
						left: left,
						top: top,
						width: w,
						height: h,
						pageWidth: parseFloat(el.getAttribute('data-page-width')) || 940,
						pageHeight: parseFloat(el.getAttribute('data-page-height')) || 0,
						normalized: isPct,
						centerAligned: el.classList.contains('manga-ocr-button-overlay'),
						fill: fillColor,
						outline: el.getAttribute('data-outline') || '',
						bgColor: bgColor,
						fontWeight: fontWeight,
						fontStyle: fontStyle,
						textTransform: textTransform,
						fontScale: fontScale,
						fontSize: fs > 0 ? fs : null,
						isSign: isSign
					});
				}
				return out.length > 0 ? JSON.stringify(out) : '';
			})();
		""".trimIndent()
	}
}
