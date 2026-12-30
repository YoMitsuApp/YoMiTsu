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
import io.github.yomitsuapp.parsers.model.MangaPage
import io.github.yomitsuapp.parsers.util.await
import io.github.yomitsuapp.parsers.site.madara.en.ManhuarmOverlayParser
import io.github.yomitsuapp.yomitsu.core.network.CommonHeaders
import io.github.yomitsuapp.yomitsu.core.network.cookies.CookieSyncHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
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

	fun isComposited(file: File): Boolean =
		File(file.parentFile, "${file.name}.ocr_done").exists()

	suspend fun compositeIfNeeded(
		page: MangaPage,
		pageUrl: String,
		downloadedFile: File,
		okHttp: OkHttpClient,
	): Boolean = withContext(Dispatchers.IO) {
		if (!ManhuarmOverlayParser.isManhuarmUrlOrSource(page.source.name, pageUrl)) return@withContext false
		val marker = File(downloadedFile.parentFile, "${downloadedFile.name}.ocr_done")
		if (marker.exists()) return@withContext true
		val fragment = pageUrl.substringAfter('#', "")
		if (fragment.isEmpty() || !fragment.contains("ym_ocr_ch=")) return@withContext false

		val params = ManhuarmOverlayParser.parseFragmentParams(fragment)
		val chapterUrl = params["ym_ocr_ch"]?.takeIf { it.startsWith("http") } ?: return@withContext false
		val fileName = params["ym_ocr_p"]?.takeIf { it.isNotBlank() }
			?: pageUrl.substringBefore('#').substringBefore('?').substringAfterLast('/')
		if (fileName.isBlank()) return@withContext false

		val pageBoxes = resolveBoxesForPage(chapterUrl, fileName, okHttp)
		if (pageBoxes.isEmpty()) return@withContext false

		val sourceBitmap = BitmapFactory.decodeFile(downloadedFile.absolutePath) ?: return@withContext false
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
				runCatching { marker.writeText("1") }
				true
			} else {
				temp.delete()
				false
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
		CookieSyncHelper.flushForUrl(chapterUrl)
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

		internal fun parseFragmentParams(fragment: String): Map<String, String> =
			ManhuarmOverlayParser.parseFragmentParams(fragment)

		/**
		 * Delegates to pure-JVM [ManhuarmOverlayParser] so Android and Desktop share identical
		 * DOM/CSS/%/JSON overlay parsing rules.
		 */
		fun parseChapterOcrMap(html: String): Map<String, List<BubbleBox>> =
			ManhuarmOverlayParser.parseChapterOcrMap(html).mapValues { (_, list) ->
				list.map { b ->
					BubbleBox(
						left = b.left,
						top = b.top,
						width = b.width,
						height = b.height,
						pageWidth = b.pageWidth,
						pageHeight = b.pageHeight,
						text = b.text,
						normalized = b.normalized,
						centerAligned = b.centerAligned,
						fillColor = b.fillColor,
						outlineColor = b.outlineColor,
						fontSize = b.fontSize,
						isSign = b.isSign,
					)
				}
			}
	}
}
