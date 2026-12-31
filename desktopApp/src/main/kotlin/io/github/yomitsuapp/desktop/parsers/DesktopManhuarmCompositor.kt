package io.github.yomitsuapp.desktop.parsers

import io.github.yomitsuapp.parsers.site.madara.en.BubbleOverlayBox
import io.github.yomitsuapp.parsers.site.madara.en.ManhuarmOverlayCache
import io.github.yomitsuapp.parsers.site.madara.en.ManhuarmOverlayParser
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import javax.imageio.ImageIO
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-JVM speech-bubble text compositor for `Manhuarm` (`manhuarm.com` / `manhuarmmtl.com`) pages
 * on Linux/Windows/macOS Desktop. Mirrors Android's `ManhuarmBubbleCompositor` using `Graphics2D`
 * and shares overlay parsing via [ManhuarmOverlayParser].
 */
object DesktopManhuarmCompositor {

	private val emptyChaptersCooldownMs = ConcurrentHashMap<String, Long>()
	private const val EMPTY_RETRY_TTL_MS = 15_000L
	// In-memory LRU cache of decoded raw BufferedImages (max 16 pages) for <30ms live gear-drawer re-composites.
	private val rawImageCache = object : LinkedHashMap<Int, BufferedImage>(16, 0.75f, true) {
		override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, BufferedImage>?): Boolean = size > 16
	}

	/**
	 * Composites wrapped speech-bubble dialogue directly onto raw image bytes when [boxes] is non-empty.
	 * Returns PNG bytes; safe to call headlessly (`java.awt.headless=true`).
	 */
	fun compositeBytes(
		rawImageBytes: ByteArray,
		boxes: List<BubbleOverlayBox>,
		style: DesktopManhuarmStyle = DesktopManhuarmStylePrefs.style.value,
	): ByteArray {
		if (rawImageBytes.isEmpty() || boxes.isEmpty()) return rawImageBytes
		val key = rawImageBytes.contentHashCode()
		val src = synchronized(rawImageCache) { rawImageCache[key] }
			?: runCatching { ImageIO.read(ByteArrayInputStream(rawImageBytes)) }.getOrNull()?.also { img ->
				synchronized(rawImageCache) { rawImageCache[key] = img }
			}
			?: return rawImageBytes
		val canvasImg = BufferedImage(src.width, src.height, BufferedImage.TYPE_INT_ARGB)
		val g = canvasImg.createGraphics()
		try {
			g.drawImage(src, 0, 0, null)
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
			val bw = canvasImg.width.toFloat()
			val bh = canvasImg.height.toFloat()
			val sizeFactor = style.textSizePercent / 100f
			val userFill = parseColor(style.textColorHex, Color(14, 14, 14))
			val userOutline = parseColor(style.outlineColorHex, Color.WHITE)

			for (box in boxes) {
				val rawText = box.text.trim()
				if (rawText.isEmpty()) continue
				val text = when {
					style.originalStyleEnabled && box.textTransform.equals("uppercase", ignoreCase = true) -> rawText.uppercase()
					style.originalStyleEnabled && box.textTransform.equals("lowercase", ignoreCase = true) -> rawText.lowercase()
					else -> DesktopManhuarmStylePrefs.applyCase(rawText, style.textCase)
				}
				val scaleX = if (box.normalized) bw else if (box.pageWidth > 0f) bw / box.pageWidth else 1f
				val scaleY = if (box.normalized) bh else if (box.pageHeight > 0f) bh / box.pageHeight else scaleX
				val rectW = (box.width * scaleX * 0.94f).coerceIn(28f, bw * 0.92f)
				val rectH = (box.height * scaleY).coerceIn(20f, bh * 0.85f)
				val centerX = if (box.centerAligned) box.left * scaleX else (box.left + box.width * 0.5f) * scaleX
				val drawLeft = (centerX - rectW * 0.5f).coerceIn(4f, max(4f, bw - rectW - 4f))
				val drawTop = (box.top * scaleY).coerceIn(4f, max(4f, bh - rectH - 4f))

				val sfxScale = if (style.originalStyleEnabled) box.fontScale.coerceIn(0.85f, 1.8f) else 1.0f
				val useBold = if (style.originalStyleEnabled) {
					box.isSign || box.fontWeight?.lowercase()?.let { it == "bold" || (it.toIntOrNull() ?: 0) >= 600 } == true
				} else true
				val useItalic = style.originalStyleEnabled && box.fontStyle.equals("italic", ignoreCase = true)

				var fontSize = (((box.fontSize ?: (rectH * 0.28f)) * scaleX)
					.coerceIn(11f, max(16f, min(bw * 0.06f, 52f))) * sizeFactor * sfxScale)
					.coerceIn(10f, max(20f, bw * 0.11f))
				var lines: List<String> = emptyList()
				var lineHeight = fontSize * 1.18f
				var chosenFont = DesktopManhuarmStylePrefs.resolveFont(style.fontId, fontSize, useBold, useItalic)
				if (style.textSizePercent > 100) {
					g.font = chosenFont
					val fm = g.fontMetrics
					lineHeight = fm.height.toFloat()
					lines = wrapLines(text, rectW.toInt()) { s -> fm.stringWidth(s) }
				} else {
					while (fontSize >= 10f) {
						chosenFont = DesktopManhuarmStylePrefs.resolveFont(style.fontId, fontSize, useBold, useItalic)
						g.font = chosenFont
						val fm = g.fontMetrics
						lineHeight = fm.height.toFloat()
						lines = wrapLines(text, rectW.toInt()) { s -> fm.stringWidth(s) }
						if (lines.size * lineHeight <= rectH * 1.1f || fontSize <= 10.5f) break
						fontSize = max(10f, fontSize * 0.88f)
					}
				}
				val fill = if (style.originalStyleEnabled && !box.fillColor.isNullOrBlank()) parseColor(box.fillColor, userFill) else userFill
				val outline = if (style.originalStyleEnabled && !box.outlineColor.isNullOrBlank()) parseColor(box.outlineColor, userOutline) else userOutline
				g.font = chosenFont
				val fm = g.fontMetrics
				val totalH = lines.size * lineHeight
				var y = drawTop + ((rectH - totalH) * 0.5f).coerceAtLeast(0f) + fm.ascent
				if (!box.bgColor.isNullOrBlank()) {
					val bgParsed = runCatching { Color.decode(box.bgColor!!.trim()) }.getOrNull()
					if (bgParsed != null) {
						val padX = 8
						val padY = 5
						g.color = bgParsed
						g.fillRoundRect(
							(drawLeft - padX).roundToInt().coerceAtLeast(2),
							(drawTop + ((rectH - totalH) * 0.5f).coerceAtLeast(0f) - padY).roundToInt().coerceAtLeast(2),
							(rectW + padX * 2).roundToInt().coerceAtMost((bw - 4f).roundToInt()),
							(totalH + padY * 2).roundToInt().coerceAtMost((bh - 4f).roundToInt()),
							12,
							12,
						)
					}
				}
				val strokeW = max(2f, fontSize * if (box.isSign) 0.16f else 0.12f)
				for (line in lines) {
					val x = drawLeft + (rectW - fm.stringWidth(line)) * 0.5f
					val glyphVec = chosenFont.createGlyphVector(g.fontRenderContext, line)
					val outlineShape = glyphVec.getOutline(x, y)
					g.color = outline
					g.stroke = BasicStroke(strokeW, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
					g.draw(outlineShape)
					g.color = fill
					g.fill(outlineShape)
					y += lineHeight
				}
			}
		} finally {
			g.dispose()
		}
		val baos = ByteArrayOutputStream()
		ImageIO.write(canvasImg, "png", baos)
		return baos.toByteArray()
	}

	fun compositeForPageUrl(
		pageUrl: String,
		rawImageBytes: ByteArray,
		client: OkHttpClient,
	): ByteArray {
		if (!pageUrl.contains("ym_ocr_ch=")) return rawImageBytes
		val fragment = pageUrl.substringAfter('#', "")
		val params = ManhuarmOverlayParser.parseFragmentParams(fragment)
		val chapterUrl = params["ym_ocr_ch"]?.takeIf { it.startsWith("http") } ?: return rawImageBytes
		val cleanImageUrl = pageUrl.substringBefore('#')
		val fileName = params["ym_ocr_p"]?.takeIf { it.isNotBlank() }
			?: cleanImageUrl.substringBefore('?').substringAfterLast('/')
		val pageIndex = params["ym_ocr_idx"]?.toIntOrNull()
		var boxes = ManhuarmOverlayCache.get(chapterUrl, cleanImageUrl, pageIndex, fileName)
		if (boxes.isEmpty()) {
			val chKey = ManhuarmOverlayCache.canonicalChapterKey(chapterUrl)
			val lastEmptyAt = emptyChaptersCooldownMs[chKey] ?: 0L
			if (lastEmptyAt == 0L || System.currentTimeMillis() - lastEmptyAt >= EMPTY_RETRY_TTL_MS) {
				val parsedMap = runCatching {
					val req = Request.Builder()
						.url(chapterUrl)
						.header("Referer", "https://manhuarm.com/")
						.header("Accept", "text/html,application/xhtml+xml")
						.build()
					client.newCall(req).execute().use { resp ->
						if (!resp.isSuccessful) emptyMap()
						else ManhuarmOverlayParser.parseChapterOcrMap(resp.body.string())
					}
				}.getOrDefault(emptyMap())
				if (parsedMap.isNotEmpty()) {
					emptyChaptersCooldownMs.remove(chKey)
					ManhuarmOverlayCache.putChapterMap(chapterUrl, parsedMap)
				} else {
					emptyChaptersCooldownMs[chKey] = System.currentTimeMillis()
				}
				boxes = ManhuarmOverlayCache.get(chapterUrl, cleanImageUrl, pageIndex, fileName)
			}
		}
		if (boxes.isEmpty()) return rawImageBytes
		return compositeBytes(rawImageBytes, boxes)
	}

	/** Optional OkHttp [Interceptor] that transparently composites Manhuarm overlays. */
	fun okHttpInterceptor(fetchClient: OkHttpClient): Interceptor = Interceptor { chain ->
		val req = chain.request()
		val urlStr = req.url.toString()
		val resp = chain.proceed(req)
		if (!resp.isSuccessful || !ManhuarmOverlayParser.isManhuarmUrlOrSource(null, urlStr)) {
			return@Interceptor resp
		}
		val ct = resp.header("Content-Type").orEmpty()
		if (!ct.startsWith("image/")) return@Interceptor resp
		val raw = resp.body.bytes()
		val composited = compositeForPageUrl(urlStr, raw, fetchClient)
		resp.newBuilder()
			.body(composited.toResponseBody("image/png".toMediaTypeOrNull()))
			.build()
	}

	internal fun wrapLines(text: String, maxWidthPx: Int, measure: (String) -> Int): List<String> {
		val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
		if (words.isEmpty()) return emptyList()
		val lines = mutableListOf<String>()
		var current = StringBuilder()
		for (word in words) {
			val candidate = if (current.isEmpty()) word else "$current $word"
			if (current.isEmpty() || measure(candidate) <= maxWidthPx) {
				if (current.isNotEmpty()) current.append(' ')
				current.append(word)
			} else {
				lines += current.toString()
				current = StringBuilder(word)
			}
		}
		if (current.isNotEmpty()) lines += current.toString()
		return lines
	}

	private fun parseColor(raw: String?, fallback: Color): Color {
		if (raw.isNullOrBlank()) return fallback
		return runCatching { Color.decode(raw.trim()) }.getOrDefault(fallback)
	}
}
