package io.github.yomitsuapp.yomitsu.reader.domain

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Build
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONTokener
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Offscreen WebView fallback for `manhuarm.com` chapters whose speech-bubble overlays
 * (`#ocr-global-overlay-container .manga-ocr-button-overlay`) are populated client-side via JS/CSS
 * rather than being present in the raw HTTP HTML response.
 *
 * Uses the app's shared Android [CookieManager] so Cloudflare clearance cookies earned during
 * verification automatically unlock the chapter page.
 */
@Singleton
class ManhuarmWebViewOcrFetcher @Inject constructor(
	@ApplicationContext private val context: Context,
) {

	@SuppressLint("SetJavaScriptEnabled")
	suspend fun fetchRenderedOcrMap(
		chapterUrl: String,
		maxWaitMs: Long = 12_000L,
	): Map<String, List<ManhuarmBubbleCompositor.BubbleBox>> = withContext(Dispatchers.Main) {
		var webView: WebView? = null
		try {
			CookieManager.getInstance().setAcceptCookie(true)
			CookieManager.getInstance().flush()
			val wv = WebView(context).apply {
				setBackgroundColor(Color.TRANSPARENT)
				settings.apply {
					javaScriptEnabled = true
					domStorageEnabled = true
					loadsImagesAutomatically = false
					blockNetworkImage = true
					cacheMode = WebSettings.LOAD_DEFAULT
					useWideViewPort = true
					loadWithOverviewMode = true
					mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
				}
				// Lay out to a canonical 940px chapter width so client-side CSS coordinates line up.
				measure(
					View.MeasureSpec.makeMeasureSpec(CANONICAL_WIDTH_PX, View.MeasureSpec.EXACTLY),
					View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
				)
				layout(0, 0, CANONICAL_WIDTH_PX, 2400)
			}
			webView = wv

			val pageLoaded = withTimeoutOrNull(8_000L) {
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
							finish(true)
						}

						override fun onReceivedError(
							view: WebView?,
							request: WebResourceRequest?,
							error: WebResourceError?,
						) {
							if (request?.isForMainFrame == true) {
								finish(false)
							}
						}
					}
					wv.loadUrl(chapterUrl, mapOf("Referer" to "https://manhuarm.com/"))
				}
			} ?: false

			if (!pageLoaded) return@withContext emptyMap()

			val start = System.currentTimeMillis()
			val accumulated = LinkedHashMap<String, MutableList<ManhuarmBubbleCompositor.BubbleBox>>()
			val seenBubbleIds = HashSet<String>()
			var scrollStep = 0
			while (System.currentTimeMillis() - start < maxWaitMs) {
				// Manhuarm lazily hydrates `.manga-ocr-button-overlay` divs as pages scroll into view.
				val scrollY = scrollStep * 1600
				val scrollHeight = evaluateSimpleNumber(wv, "Math.max(document.body ? document.body.scrollHeight : 0, document.documentElement ? document.documentElement.scrollHeight : 0)")
				evaluateSimpleNumber(wv, "window.scrollTo(0, $scrollY); 1")
				delay(320L)
				val payload = evaluateExtractionScript(wv)
				if (!payload.isNullOrBlank()) {
					mergeJsExtractionPayload(payload, accumulated, seenBubbleIds)
				}
				if (scrollHeight > 0 && scrollY >= scrollHeight && accumulated.isNotEmpty()) {
					break
				}
				scrollStep++
				if (scrollHeight > 0 && scrollY > scrollHeight + 1600 && scrollStep >= 4) {
					break
				}
			}
			accumulated
		} catch (_: Throwable) {
			emptyMap()
		} finally {
			runCatching {
				webView?.stopLoading()
				webView?.webViewClient = WebViewClient()
				webView?.loadUrl("about:blank")
				webView?.destroy()
			}
		}
	}

	private suspend fun evaluateSimpleNumber(wv: WebView, script: String): Int =
		suspendCancellableCoroutine { cont ->
			wv.evaluateJavascript("(function(){ return $script; })();") { raw ->
				val parsed = raw?.trim()?.toDoubleOrNull()?.toInt() ?: 0
				if (cont.isActive) cont.resume(parsed)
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
		rawJson: String,
		out: MutableMap<String, MutableList<ManhuarmBubbleCompositor.BubbleBox>>,
		seenIds: MutableSet<String>,
	) {
		val arr = runCatching { JSONArray(rawJson) }.getOrNull() ?: return
		for (i in 0 until arr.length()) {
			val o = arr.optJSONObject(i) ?: continue
			val key = o.optString("key").lowercase().trim()
			val text = o.optString("text").trim()
			if (key.isEmpty() || text.isEmpty()) continue
			val dedupId = o.optString("id").ifBlank { "$key|${o.optDouble("left", 0.0).toInt()}|${o.optDouble("top", 0.0).toInt()}|$text" }
			if (!seenIds.add(dedupId)) continue
			val width = o.optDouble("width", 0.0).toFloat()
			val height = o.optDouble("height", 0.0).toFloat()
			if (width <= 0f || height <= 0f) continue
			val box = ManhuarmBubbleCompositor.BubbleBox(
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
			)
			out.getOrPut(key) { ArrayList() }.add(box)
		}
	}

	companion object {
		private const val CANONICAL_WIDTH_PX = 940

		private val EXTRACT_OCR_JS = """
			(function() {
				var out = [];
				var nodes = document.querySelectorAll('.manga-ocr-button-overlay, #ocr-global-overlay-container [data-text], #ocr-global-overlay-container div[style*="top"], #ocr-global-overlay-container span[style*="top"], .ocr-overlay [style*="top"], .bubble-overlay [style*="top"], [data-ocr-text], [data-bubble-text]');
				for (var i = 0; i < nodes.length; i++) {
					var el = nodes[i];
					var parentImg = el.parentElement ? el.parentElement.querySelector('img') : null;
					var id = (el.id || '') + ' ' + (el.getAttribute('data-page') || '') + ' ' + (el.getAttribute('data-image') || '') + ' ' + (parentImg ? (parentImg.src || '') : '');
					var m = id.match(/(\d{1,5}[._](?:webp|png|jpe?g|avif))/i);
					if (!m) continue;
					var key = m[1].toLowerCase();
					var span = el.querySelector('span');
					var txt = (el.getAttribute('data-text') || el.getAttribute('data-ocr-text') || el.getAttribute('data-bubble-text') || (span ? span.innerText : '') || el.innerText || el.textContent || '').trim();
					if (!txt) continue;
					var st = el.style || {};
					var rawLeft = String(st.left || '');
					var rawTop = String(st.top || '');
					var rawW = String(st.width || '');
					var rawH = String(st.height || '');
					var isPct = rawLeft.indexOf('%') !== -1 && rawTop.indexOf('%') !== -1;
					var left = isPct ? (parseFloat(rawLeft) / 100.0) : (parseFloat(rawLeft) || 0);
					var top = isPct ? (parseFloat(rawTop) / 100.0) : (parseFloat(rawTop) || 0);
					var w = isPct ? ((rawW.indexOf('%') !== -1 ? parseFloat(rawW) : 22) / 100.0) : (parseFloat(el.getAttribute('data-box-width')) || parseFloat(rawW) || 0);
					var h = isPct ? ((rawH.indexOf('%') !== -1 ? parseFloat(rawH) : 10) / 100.0) : (parseFloat(el.getAttribute('data-box-height')) || parseFloat(rawH) || 0);
					var pw = parseFloat(el.getAttribute('data-page-width')) || 940;
					var ph = parseFloat(el.getAttribute('data-page-height')) || 0;
					if (!isPct && (w <= 0 || h <= 0)) {
						var r = el.getBoundingClientRect();
						if (r && r.width > 0 && r.height > 0) {
							w = r.width;
							h = r.height;
							if (!left) left = r.left + r.width / 2;
							if (!top) top = r.top;
						}
					}
					var fs = parseFloat(el.getAttribute('data-base-font-size')) || parseFloat(st.fontSize) || 0;
					out.push({
						id: el.id || (key + '-' + i),
						key: key,
						text: txt,
						left: left,
						top: top,
						width: w,
						height: h,
						pageWidth: pw,
						pageHeight: ph,
						normalized: isPct,
						centerAligned: el.classList.contains('manga-ocr-button-overlay'),
						fill: el.getAttribute('data-fill') || '',
						outline: el.getAttribute('data-outline') || '',
						fontSize: fs > 0 ? fs : null,
						isSign: (el.getAttribute('data-kind') || '').toLowerCase() === 'sign'
					});
				}
				return out.length > 0 ? JSON.stringify(out) : '';
			})();
		""".trimIndent()
	}
}
