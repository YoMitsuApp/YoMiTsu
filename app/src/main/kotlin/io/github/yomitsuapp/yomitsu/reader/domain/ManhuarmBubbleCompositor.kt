package io.github.yomitsuapp.yomitsu.reader.domain

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.webkit.CookieManager
import io.github.yomitsuapp.parsers.model.MangaPage
import io.github.yomitsuapp.parsers.site.madara.en.BubbleOverlayBox
import io.github.yomitsuapp.parsers.site.madara.en.ManhuarmOverlayCache
import io.github.yomitsuapp.parsers.site.madara.en.ManhuarmOverlayParser
import io.github.yomitsuapp.parsers.util.await
import io.github.yomitsuapp.yomitsu.core.network.CommonHeaders
import io.github.yomitsuapp.yomitsu.core.network.cookies.CookieSyncHelper
import io.github.yomitsuapp.yomitsu.core.network.cookies.MutableCookieJar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Composites translated speech-bubble text back onto OCR-cleaned blank bubbles served by
 * `cdn.manhuarmtl.com` for `MANHUARM` chapters.
 *
 * Uses shared [ManhuarmOverlayCache] keyed by canonical image URL (query/CDN host stripped) AND
 * `(chapterUrl, pageIndex)` / filename fallbacks, and caches composited PNG bytes with `.ocr_done`.
 */
@Singleton
class ManhuarmBubbleCompositor @Inject constructor(
	private val webViewOcrFetcher: ManhuarmWebViewOcrFetcher,
	private val cookieJar: MutableCookieJar,
) {

	private val fetchMutex = Mutex()
	private val emptyChaptersCooldownMs = ConcurrentHashMap<String, Long>()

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
		val pageIndex = params["ym_ocr_idx"]?.toIntOrNull()
		val cleanImageUrl = pageUrl.substringBefore('#')

		val pageBoxes = resolveBoxesForPage(chapterUrl, cleanImageUrl, pageIndex, fileName, okHttp)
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
		imageUrl: String,
		pageIndex: Int?,
		fileName: String,
		okHttp: OkHttpClient,
	): List<BubbleOverlayBox> {
		ManhuarmOverlayCache.get(chapterUrl, imageUrl, pageIndex, fileName)
			.takeIf { it.isNotEmpty() }?.let { return it }

		fetchMutex.withLock {
			ManhuarmOverlayCache.get(chapterUrl, imageUrl, pageIndex, fileName)
				.takeIf { it.isNotEmpty() }?.let { return@withLock it }

			val chKey = ManhuarmOverlayCache.canonicalChapterKey(chapterUrl)
			val lastEmptyAt = emptyChaptersCooldownMs[chKey] ?: 0L
			if (lastEmptyAt > 0L && System.currentTimeMillis() - lastEmptyAt < EMPTY_RETRY_TTL_MS) {
				return@withLock emptyList()
			}
			val httpMap = fetchChapterOcrMap(chapterUrl, okHttp)
			val resolved = httpMap.ifEmpty {
				webViewOcrFetcher.fetchRenderedOcrMap(chapterUrl)
			}
			if (resolved.isNotEmpty()) {
				emptyChaptersCooldownMs.remove(chKey)
				ManhuarmOverlayCache.putChapterMap(chapterUrl, resolved)
			} else {
				emptyChaptersCooldownMs[chKey] = System.currentTimeMillis()
			}
			ManhuarmOverlayCache.get(chapterUrl, imageUrl, pageIndex, fileName)
		}.let { return it }
	}

	private suspend fun fetchChapterOcrMap(
		chapterUrl: String,
		okHttp: OkHttpClient,
	): Map<String, List<BubbleOverlayBox>> = runCatching {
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
		CookieSyncHelper.flushForUrl(chapterUrl, cookieJar)
		ManhuarmOverlayParser.parseChapterOcrMap(html)
	}.getOrDefault(emptyMap())

	private fun drawBubbles(bitmap: Bitmap, boxes: List<BubbleOverlayBox>) {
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
			if (!box.bgColor.isNullOrBlank()) {
				val bgParsed = runCatching { Color.parseColor(box.bgColor!!.trim()) }.getOrNull()
				if (bgParsed != null && Color.alpha(bgParsed) > 0) {
					val padX = 8f
					val padY = 5f
					val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
						color = bgParsed
						style = Paint.Style.FILL
					}
					val bgRect = RectF(
						(drawLeft - padX).coerceAtLeast(2f),
						(offsetY - padY).coerceAtLeast(2f),
						(drawLeft + rectWidth + padX).coerceAtMost(bw - 2f),
						(offsetY + layout.height + padY).coerceAtMost(bh - 2f),
					)
					canvas.drawRoundRect(bgRect, 12f, 12f, bgPaint)
				}
			}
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
		private const val EMPTY_RETRY_TTL_MS = 15_000L

		internal fun parseFragmentParams(fragment: String): Map<String, String> =
			ManhuarmOverlayParser.parseFragmentParams(fragment)

		/**
		 * Delegates to pure-JVM [ManhuarmOverlayParser] so Android and Desktop share identical
		 * DOM/CSS/%/JSON overlay parsing rules.
		 */
		fun parseChapterOcrMap(html: String): Map<String, List<BubbleOverlayBox>> =
			ManhuarmOverlayParser.parseChapterOcrMap(html)
	}
}
