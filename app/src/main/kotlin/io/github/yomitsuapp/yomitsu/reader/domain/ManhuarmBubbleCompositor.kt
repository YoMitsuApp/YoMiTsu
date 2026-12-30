package io.github.yomitsuapp.yomitsu.reader.domain

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import android.webkit.CookieManager
import androidx.core.net.toUri
import io.github.yomitsuapp.parsers.model.MangaPage
import io.github.yomitsuapp.parsers.util.await
import io.github.yomitsuapp.yomitsu.core.network.CommonHeaders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Composites translated speech-bubble text back onto OCR-cleaned blank bubbles served by
 * `cdn.manhuarmtl.com` for `MANHUARM` chapters.
 *
 * `Manhuarm.kt` encodes the chapter URL and image file name in URL fragment params:
 * `#ym_ocr_ch=<urlencoded_chapter_url>&ym_ocr_p=<urlencoded_filename>`.
 * Fragments are stripped automatically on the wire by OkHttp per RFC 3986.
 */
@Singleton
class ManhuarmBubbleCompositor @Inject constructor(
	private val webViewOcrFetcher: ManhuarmWebViewOcrFetcher,
) {

	private val chapterCache = LruCache<String, Map<String, List<BubbleBox>>>(8)
	private val fetchMutex = Mutex()
	private val emptyChaptersAttempted = LruCache<String, Boolean>(12)

	data class BubbleBox(
		val left: Float,
		val top: Float,
		val width: Float,
		val height: Float,
		val pageWidth: Float,
		val pageHeight: Float,
		val text: String,
		val normalized: Boolean,
		val centerAligned: Boolean,
		val fillColor: String?,
		val outlineColor: String?,
		val fontSize: Float?,
		val isSign: Boolean,
	)

	suspend fun compositeIfNeeded(
		page: MangaPage,
		pageUrl: String,
		downloadedFile: File,
		okHttp: OkHttpClient,
	): Unit = withContext(Dispatchers.IO) {
		if (page.source.name != MANHUARM_SOURCE) return@withContext
		val fragment = pageUrl.substringAfter('#', "")
		if (fragment.isEmpty() || !fragment.contains("ym_ocr_ch=")) return@withContext

		val params = parseFragmentParams(fragment)
		val chapterUrl = params["ym_ocr_ch"]?.takeIf { it.startsWith("http") } ?: return@withContext
		val fileName = params["ym_ocr_p"]?.takeIf { it.isNotBlank() }
			?: pageUrl.substringBefore('#').substringBefore('?').substringAfterLast('/')
		if (fileName.isBlank()) return@withContext

		val pageBoxes = resolveBoxesForPage(chapterUrl, fileName, okHttp)
		if (pageBoxes.isEmpty()) return@withContext

		val sourceBitmap = BitmapFactory.decodeFile(downloadedFile.absolutePath) ?: return@withContext
		val mutable = if (sourceBitmap.isMutable) {
			sourceBitmap
		} else {
			sourceBitmap.copy(Bitmap.Config.ARGB_8888, true).also { sourceBitmap.recycle() }
		}
		try {
			drawBubbles(mutable, pageBoxes)
			val temp = File(downloadedFile.parentFile, "${downloadedFile.name}.ocr.tmp")
			FileOutputStream(temp).use { out ->
				mutable.compress(Bitmap.CompressFormat.PNG, 100, out)
			}
			if (temp.length() > 0L) {
				temp.renameTo(downloadedFile)
			} else {
				temp.delete()
			}
		} finally {
			mutable.recycle()
		}
	}

	private suspend fun resolveBoxesForPage(
		chapterUrl: String,
		fileName: String,
		okHttp: OkHttpClient,
	): List<BubbleBox> {
		val map = fetchMutex.withLock {
			synchronized(chapterCache) { chapterCache.get(chapterUrl) }
				?: run {
					if (synchronized(emptyChaptersAttempted) { emptyChaptersAttempted.get(chapterUrl) == true }) {
						return@run emptyMap()
					}
					val httpMap = fetchChapterOcrMap(chapterUrl, okHttp)
					val resolved = httpMap.ifEmpty {
						webViewOcrFetcher.fetchRenderedOcrMap(chapterUrl)
					}
					if (resolved.isNotEmpty()) {
						synchronized(chapterCache) { chapterCache.put(chapterUrl, resolved) }
					} else {
						synchronized(emptyChaptersAttempted) { emptyChaptersAttempted.put(chapterUrl, true) }
					}
					resolved
				}
		}
		val normalizedKey = fileName.lowercase()
		val underscoreKey = normalizedKey.replace('.', '_')
		val stemKey = normalizedKey.substringBeforeLast('.')
		return map[normalizedKey]
			?: map[underscoreKey]
			?: map[stemKey]
			?: map.entries.firstOrNull { (k, _) ->
				val lk = k.lowercase()
				lk.endsWith("/$normalizedKey") || lk == stemKey.trimStart('0').ifEmpty { "0" }
			}?.value
			.orEmpty()
	}

	private suspend fun fetchChapterOcrMap(
		chapterUrl: String,
		okHttp: OkHttpClient,
	): Map<String, List<BubbleBox>> = runCatching {
		val webViewCookie = runCatching { CookieManager.getInstance().getCookie(chapterUrl) }.getOrNull()
		val reqBuilder = Request.Builder()
			.url(chapterUrl)
			.get()
			.header(CommonHeaders.ACCEPT, "text/html,application/xhtml+xml")
			.header("Referer", "https://manhuarm.com/")
		if (!webViewCookie.isNullOrBlank()) {
			reqBuilder.header("Cookie", webViewCookie)
		}
		val html = okHttp.newCall(reqBuilder.build()).await().use { resp ->
			if (!resp.isSuccessful) return@runCatching emptyMap()
			resp.body.string()
		}
		parseChapterOcrMap(html)
	}.getOrDefault(emptyMap())

	private fun drawBubbles(bitmap: Bitmap, boxes: List<BubbleBox>) {
		val canvas = Canvas(bitmap)
		val bw = bitmap.width.toFloat()
		val bh = bitmap.height.toFloat()
		for (box in boxes) {
			val text = box.text.trim()
			if (text.isEmpty()) continue

			val scaleX = if (box.normalized) bw else if (box.pageWidth > 0f) bw / box.pageWidth else 1f
			val scaleY = if (box.normalized) bh else if (box.pageHeight > 0f) bh / box.pageHeight else scaleX

			val rectWidth = (box.width * scaleX * 0.94f).coerceIn(28f, bw * 0.92f)
			val rectHeight = (box.height * scaleY).coerceIn(20f, bh * 0.85f)
			val centerX = if (box.centerAligned) box.left * scaleX else (box.left + box.width * 0.5f) * scaleX
			val topY = box.top * scaleY
			val drawLeft = (centerX - rectWidth * 0.5f).coerceIn(4f, max(4f, bw - rectWidth - 4f))
			val drawTop = topY.coerceIn(4f, max(4f, bh - rectHeight - 4f))

			val targetWidthPx = max(24, rectWidth.roundToInt())
			val preferredSize = ((box.fontSize ?: (rectHeight * 0.28f)) * scaleX)
				.coerceIn(12f, max(16f, min(bw * 0.06f, 64f)))

			val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
				color = parseColorOrDefault(box.fillColor, Color.rgb(14, 14, 14))
				typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
				style = Paint.Style.FILL
			}
			val strokePaint = TextPaint(fillPaint).apply {
				color = parseColorOrDefault(box.outlineColor, Color.WHITE)
				style = Paint.Style.STROKE
				strokeJoin = Paint.Join.ROUND
				strokeCap = Paint.Cap.ROUND
			}

			val layout = fitTextLayout(text, fillPaint, targetWidthPx, rectHeight, preferredSize)
			strokePaint.textSize = fillPaint.textSize
			strokePaint.strokeWidth = max(2.2f, fillPaint.textSize * if (box.isSign) 0.16f else 0.13f)
			val strokeLayout = buildLayout(text, strokePaint, targetWidthPx)

			val offsetY = drawTop + ((rectHeight - layout.height) * 0.5f).coerceAtLeast(0f)
			canvas.save()
			canvas.translate(drawLeft, offsetY)
			strokeLayout.draw(canvas)
			layout.draw(canvas)
			canvas.restore()
		}
	}

	private fun fitTextLayout(
		text: String,
		paint: TextPaint,
		widthPx: Int,
		maxHeightPx: Float,
		startSizePx: Float,
	): StaticLayout {
		var size = startSizePx
		val minSize = 11f
		var best = run {
			paint.textSize = size
			buildLayout(text, paint, widthPx)
		}
		while (best.height > maxHeightPx * 1.08f && size > minSize) {
			size = max(minSize, size * 0.88f)
			paint.textSize = size
			best = buildLayout(text, paint, widthPx)
		}
		return best
	}

	private fun buildLayout(text: String, paint: TextPaint, widthPx: Int): StaticLayout =
		StaticLayout.Builder.obtain(text, 0, text.length, paint, widthPx)
			.setAlignment(Layout.Alignment.ALIGN_CENTER)
			.setIncludePad(false)
			.setLineSpacing(0f, 1.08f)
			.build()

	private fun parseColorOrDefault(raw: String?, default: Int): Int {
		if (raw.isNullOrBlank()) return default
		return runCatching { Color.parseColor(raw.trim()) }.getOrDefault(default)
	}

	companion object {
		const val MANHUARM_SOURCE = "MANHUARM"

		private val PAGE_FILE_KEY_REGEX = Regex("""(\d{1,5}[._](?:webp|png|jpe?g|avif))""", RegexOption.IGNORE_CASE)
		private val JSON_ASSIGN_REGEX = Regex(
			"""(?:var|let|const|window\.)?\s*([A-Za-z0-9_]*ocr[A-Za-z0-9_]*)\s*=\s*(\{[\s\S]*?\}|\[[\s\S]*?\])\s*;""",
			RegexOption.IGNORE_CASE,
		)
		private val CSS_PX_REGEX = Regex("""(-?\d+(?:\.\d+)?)px""")

		internal fun parseFragmentParams(fragment: String): Map<String, String> {
			if (fragment.isBlank()) return emptyMap()
			val out = LinkedHashMap<String, String>()
			for (part in fragment.split('&')) {
				val eq = part.indexOf('=')
				if (eq <= 0) continue
				val k = part.substring(0, eq)
				val v = runCatching { URLDecoder.decode(part.substring(eq + 1), "UTF-8") }
					.getOrDefault(part.substring(eq + 1))
				out[k] = v
			}
			return out
		}

		/**
		 * Extracts per-page OCR bubble coordinates from a `manhuarm.com` chapter HTML document.
		 * Supports pre-hydrated `.manga-ocr-button-overlay` DOM nodes, embedded `<script>` JSON
		 * objects assigned to `*ocr*` variables, and generic JSON blobs mapping `NNN.webp` keys.
		 */
		fun parseChapterOcrMap(html: String): Map<String, List<BubbleBox>> {
			val result = LinkedHashMap<String, MutableList<BubbleBox>>()
			if (html.isBlank()) return emptyMap()

			// 1. Pre-hydrated DOM overlays (if server/WebView already hydrated them)
			if (html.contains("manga-ocr-button-overlay")) {
				val doc = Jsoup.parse(html)
				for (el in doc.select(".manga-ocr-button-overlay")) {
					val id = el.id()
					val fileKey = PAGE_FILE_KEY_REGEX.find(id)?.groupValues?.getOrNull(1)?.lowercase()
						?: continue
					val text = el.attr("data-text").ifBlank { el.text() }.trim()
					if (text.isEmpty()) continue
					val style = el.attr("style")
					val left = extractStylePx(style, "left") ?: continue
					val top = extractStylePx(style, "top") ?: continue
					val width = el.attr("data-box-width").toFloatOrNull()
						?: extractStylePx(style, "width")
						?: continue
					val height = el.attr("data-box-height").toFloatOrNull()
						?: extractStylePx(style, "height")
						?: continue
					val pw = el.attr("data-page-width").toFloatOrNull() ?: 940f
					val fs = el.attr("data-base-font-size").toFloatOrNull()
						?: extractStylePx(style, "font-size")
					result.getOrPut(fileKey) { ArrayList() }.add(
						BubbleBox(
							left = left,
							top = top,
							width = width,
							height = height,
							pageWidth = pw,
							pageHeight = 0f,
							text = text,
							normalized = false,
							centerAligned = true,
							fillColor = el.attr("data-fill").ifBlank { null },
							outlineColor = el.attr("data-outline").ifBlank { null },
							fontSize = fs,
							isSign = el.attr("data-kind").equals("sign", ignoreCase = true),
						),
					)
				}
				if (result.isNotEmpty()) return result
			}

			// 2. Embedded `<script>` JSON payloads
			val doc = Jsoup.parse(html)
			for (script in doc.select("script")) {
				val data = script.data()
				if (data.length < 20) continue
				if (!data.contains("ocr", ignoreCase = true) && !data.contains(".webp", ignoreCase = true)) {
					continue
				}
				for (m in JSON_ASSIGN_REGEX.findAll(data)) {
					val rawJson = m.groupValues[2]
					parseJsonCandidate(rawJson, result)
				}
				if (result.isEmpty() && script.attr("type").contains("json", ignoreCase = true)) {
					parseJsonCandidate(data.trim(), result)
				}
			}
			return result
		}

		private fun parseJsonCandidate(
			rawJson: String,
			out: MutableMap<String, MutableList<BubbleBox>>,
		) {
			if (rawJson.startsWith("{")) {
				val obj = runCatching { JSONObject(rawJson) }.getOrNull() ?: return
				extractFromJsonObject(obj, out)
			} else if (rawJson.startsWith("[")) {
				val arr = runCatching { JSONArray(rawJson) }.getOrNull() ?: return
				extractFromJsonArray(arr, out)
			}
		}

		private fun extractFromJsonObject(
			obj: JSONObject,
			out: MutableMap<String, MutableList<BubbleBox>>,
		) {
			val keys = obj.keys()
			while (keys.hasNext()) {
				val key = keys.next()
				val value = obj.opt(key) ?: continue
				val cleanKey = PAGE_FILE_KEY_REGEX.find(key)?.groupValues?.getOrNull(1)?.lowercase()
					?: key.substringAfterLast('/').substringBefore('?').lowercase()
				if (value is JSONArray && PAGE_FILE_KEY_REGEX.containsMatchIn(key)) {
					for (i in 0 until value.length()) {
						val boxObj = value.optJSONObject(i) ?: continue
						parseBoxObject(boxObj)?.let { out.getOrPut(cleanKey) { ArrayList() }.add(it) }
					}
				} else if (value is JSONObject) {
					val boxesArr = value.optJSONArray("boxes") ?: value.optJSONArray("items") ?: value.optJSONArray("overlays")
					if (boxesArr != null && PAGE_FILE_KEY_REGEX.containsMatchIn(key)) {
						val pw = value.optDouble("width", value.optDouble("pageWidth", 0.0)).toFloat()
						val ph = value.optDouble("height", value.optDouble("pageHeight", 0.0)).toFloat()
						for (i in 0 until boxesArr.length()) {
							val boxObj = boxesArr.optJSONObject(i) ?: continue
							parseBoxObject(boxObj, pw, ph)?.let { out.getOrPut(cleanKey) { ArrayList() }.add(it) }
						}
					} else {
						extractFromJsonObject(value, out)
					}
				} else if (value is JSONArray && key.equals("pages", ignoreCase = true)) {
					extractFromJsonArray(value, out)
				}
			}
		}

		private fun extractFromJsonArray(
			arr: JSONArray,
			out: MutableMap<String, MutableList<BubbleBox>>,
		) {
			for (i in 0 until arr.length()) {
				val item = arr.optJSONObject(i) ?: continue
				val pageKey = item.optString("page").ifBlank { item.optString("image") }
					.ifBlank { item.optString("file") }
					.let { PAGE_FILE_KEY_REGEX.find(it)?.groupValues?.getOrNull(1)?.lowercase() ?: "$i" }
				val boxes = item.optJSONArray("boxes") ?: item.optJSONArray("bubbles") ?: item.optJSONArray("items")
				if (boxes != null) {
					val pw = item.optDouble("width", item.optDouble("pageWidth", 0.0)).toFloat()
					val ph = item.optDouble("height", item.optDouble("pageHeight", 0.0)).toFloat()
					for (j in 0 until boxes.length()) {
						val b = boxes.optJSONObject(j) ?: continue
						parseBoxObject(b, pw, ph)?.let { out.getOrPut(pageKey) { ArrayList() }.add(it) }
					}
				}
			}
		}

		private fun parseBoxObject(
			b: JSONObject,
			fallbackPageWidth: Float = 0f,
			fallbackPageHeight: Float = 0f,
		): BubbleBox? {
			val text = b.optString("text").ifBlank { b.optString("translated") }
				.ifBlank { b.optString("data-text") }.trim()
			if (text.isEmpty()) return null

			val bbox = b.optJSONArray("bbox") ?: b.optJSONArray("box")
			var left = Float.NaN
			var top = Float.NaN
			var width = Float.NaN
			var height = Float.NaN
			if (bbox != null && bbox.length() >= 4) {
				val a = bbox.optDouble(0).toFloat()
				val c = bbox.optDouble(1).toFloat()
				val d = bbox.optDouble(2).toFloat()
				val e = bbox.optDouble(3).toFloat()
				left = a
				top = c
				width = if (d > a && b.optBoolean("xyxy", true)) d - a else d
				height = if (e > c && b.optBoolean("xyxy", true)) e - c else e
			} else {
				left = (b.optDouble("x", b.optDouble("left", Double.NaN))).toFloat()
				top = (b.optDouble("y", b.optDouble("top", Double.NaN))).toFloat()
				width = (b.optDouble("w", b.optDouble("width", b.optDouble("boxWidth", Double.NaN)))).toFloat()
				height = (b.optDouble("h", b.optDouble("height", b.optDouble("boxHeight", Double.NaN)))).toFloat()
			}
			if (left.isNaN() || top.isNaN() || width.isNaN() || height.isNaN() || width <= 0f || height <= 0f) {
				return null
			}
			val pw = b.optDouble("pageWidth", b.optDouble("page_width", fallbackPageWidth.toDouble())).toFloat()
			val ph = b.optDouble("pageHeight", b.optDouble("page_height", fallbackPageHeight.toDouble())).toFloat()
			val normalized = max(left + width, top + height) <= 1.5f && pw <= 0f && ph <= 0f
			val fs = b.optDouble("fontSize", b.optDouble("baseFontSize", b.optDouble("font_size", Double.NaN))).toFloat()
				.takeIf { !it.isNaN() && it > 0f }
			return BubbleBox(
				left = left,
				top = top,
				width = width,
				height = height,
				pageWidth = if (pw > 0f) pw else 940f,
				pageHeight = ph,
				text = text,
				normalized = normalized,
				centerAligned = b.has("centerX") || b.optBoolean("centered", false),
				fillColor = b.optString("fill").ifBlank { null },
				outlineColor = b.optString("outline").ifBlank { null },
				fontSize = fs,
				isSign = b.optString("kind").equals("sign", ignoreCase = true),
			)
		}

		private fun extractStylePx(style: String, prop: String): Float? {
			val match = Regex("""(?:^|;)\s*${Regex.escape(prop)}\s*:\s*([^;]+)""", RegexOption.IGNORE_CASE)
				.find(style) ?: return null
			return CSS_PX_REGEX.find(match.groupValues[1])?.groupValues?.getOrNull(1)?.toFloatOrNull()
		}
	}
}
