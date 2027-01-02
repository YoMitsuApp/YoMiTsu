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
import android.util.LruCache
import android.webkit.CookieManager
import io.github.yomitsuapp.parsers.model.MangaPage
import io.github.yomitsuapp.parsers.site.madara.en.BubbleOverlayBox
import io.github.yomitsuapp.parsers.site.madara.en.ManhuarmOverlayCache
import io.github.yomitsuapp.parsers.site.madara.en.ManhuarmOverlayParser
import io.github.yomitsuapp.parsers.util.await
import io.github.yomitsuapp.yomitsu.core.cache.SessionTempCacheManager
import io.github.yomitsuapp.yomitsu.core.network.CommonHeaders
import io.github.yomitsuapp.yomitsu.core.network.cookies.CookieSyncHelper
import io.github.yomitsuapp.yomitsu.core.network.cookies.MutableCookieJar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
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
 * - Uses shared [ManhuarmOverlayCache] keyed by canonical image URL (host/query/fragment stripped)
 *   AND `(chapterUrl, pageIndex)` / filename fallbacks.
 * - Preserves a `.ocr_raw` backup of the downloaded image so changing any control inside the
 *   Manhuarm-only floating gear (`⚙️`) drawer re-renders live without re-downloading images.
 * - Bounds concurrent bitmap compositing with `Semaphore(3)` to eliminate UI lag.
 */
@Singleton
class ManhuarmBubbleCompositor @Inject constructor(
	private val webViewOcrFetcher: ManhuarmWebViewOcrFetcher,
	private val cookieJar: MutableCookieJar,
	private val stylePrefs: ManhuarmStylePrefs,
	private val sessionTempCache: SessionTempCacheManager,
) {
	private val fetchMutex = Mutex()
	private val compositeSemaphore = Semaphore(4)
	private val emptyChaptersCooldownMs = ConcurrentHashMap<String, Long>()
	private val chapterMaps = ConcurrentHashMap<String, Map<String, List<BubbleOverlayBox>>>()
	private val touchedFiles = ConcurrentHashMap.newKeySet<String>()
	// In-memory LRU cache of decoded raw page Bitmaps (~16 MB cap) for <30ms live gear-drawer re-composites.
	private val rawBitmapCache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
		override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
	}

	fun isComposited(file: File): Boolean {
		val marker = File(file.parentFile, "${file.name}.ocr_done")
		if (!marker.exists()) return false
		val expectedSig = currentStyleSignature()
		return runCatching { marker.readText().trim() == expectedSig }.getOrDefault(false)
	}

	fun clearCompositedCache() {
		// Keep the 2.5h overlay JSON disk cache intact so changing fonts/size/colors re-composites
		// instantaneously from `rawBitmapCache` + cached JSON without re-downloading or re-running WebView OCR.
		touchedFiles.forEach { path ->
			runCatching { File("$path.ocr_done").delete() }
		}
		touchedFiles.clear()
	}

	fun purgeAllCaches() {
		sessionTempCache.clearCompositedPrefix("manhuarm_ocr_")
		rawBitmapCache.evictAll()
		clearCompositedCache()
	}

	suspend fun compositeIfNeeded(
		page: MangaPage,
		pageUrl: String,
		downloadedFile: File,
		okHttp: OkHttpClient,
	): Boolean = withContext(Dispatchers.IO) {
		if (!ManhuarmOverlayParser.isManhuarmUrlOrSource(page.source.name, pageUrl)) return@withContext false
		val marker = File(downloadedFile.parentFile, "${downloadedFile.name}.ocr_done")
		val rawBackup = File(downloadedFile.parentFile, "${downloadedFile.name}.ocr_raw")
		val styleSig = currentStyleSignature()
		if (marker.exists() && runCatching { marker.readText().trim() == styleSig }.getOrDefault(false)) {
			return@withContext true
		}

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

		compositeSemaphore.withPermit {
			// Save unmodified original bytes once so live gear-drawer re-renders never re-download images.
			if (!rawBackup.exists() && downloadedFile.exists()) {
				runCatching { downloadedFile.copyTo(rawBackup, overwrite = true) }
			}
			val decodeTarget = if (rawBackup.exists() && rawBackup.length() > 0L) rawBackup else downloadedFile
			val cacheKey = decodeTarget.absolutePath
			val cachedRaw = rawBitmapCache.get(cacheKey)?.takeUnless { it.isRecycled }
			val decoded = cachedRaw ?: BitmapFactory.decodeFile(decodeTarget.absolutePath)?.also { bmp ->
				rawBitmapCache.put(cacheKey, bmp)
			} ?: return@withPermit false
			val mutable = withContext(Dispatchers.Default) {
				decoded.copy(Bitmap.Config.ARGB_8888, true).also { canvasCopy ->
					drawBubbles(canvasCopy, pageBoxes, stylePrefs.style.value)
				}
			}
			try {
				val temp = File(downloadedFile.parentFile, "${downloadedFile.name}.ocr.tmp")
				FileOutputStream(temp).use { out ->
					mutable.compress(Bitmap.CompressFormat.PNG, 100, out)
				}
				if (temp.length() > 0L) {
					temp.renameTo(downloadedFile)
					runCatching { marker.writeText(styleSig) }
					touchedFiles += downloadedFile.absolutePath
					true
				} else {
					temp.delete()
					false
				}
			} finally {
				mutable.recycle()
			}
		}
	}

	private fun currentStyleSignature(): String {
		val s = stylePrefs.style.value
		return "${s.textSizePercent}|${s.originalStyleEnabled}|${s.fontId}|${s.textColorHex}|${s.outlineColorHex}|${s.textCase.name}"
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

		// Also keep Manhuarm's 2.5h overlay JSON cache on disk inside SessionTempCacheManager.
		resolveChapterMap(chapterUrl, okHttp)
		return ManhuarmOverlayCache.get(chapterUrl, imageUrl, pageIndex, fileName)
	}

	/**
	 * Fetches and caches a chapter's overlay map (RAM + 2.5h `SessionTempCacheManager` JSON).
	 * Safe to call in parallel with downloading page images so WebView extraction overlaps I/O.
	 */
	suspend fun resolveChapterMap(
		chapterUrl: String,
		okHttp: OkHttpClient,
	): Map<String, List<BubbleOverlayBox>> = fetchMutex.withLock {
		val chKey = ManhuarmOverlayCache.canonicalChapterKey(chapterUrl)
		val existing = chapterMaps[chKey]
		if (!existing.isNullOrEmpty()) return@withLock existing

		// Check 2.5h ephemeral disk JSON cache before touching HTTP/WebView.
		val diskCacheKey = "manhuarm_ocr_json_${chKey.hashCode()}.json"
		val cachedJson = sessionTempCache.getBytes(diskCacheKey)?.toString(Charsets.UTF_8)
		if (!cachedJson.isNullOrBlank()) {
			val restored = decodeOverlayMapJson(cachedJson)
			if (restored.isNotEmpty()) {
				chapterMaps[chKey] = restored
				ManhuarmOverlayCache.putChapterMap(chapterUrl, restored)
				return@withLock restored
			}
		}

		val lastEmptyAt = emptyChaptersCooldownMs[chKey] ?: 0L
		if (lastEmptyAt > 0L && System.currentTimeMillis() - lastEmptyAt < EMPTY_RETRY_TTL_MS) {
			return@withLock emptyList<BubbleOverlayBox>().let { emptyMap() }
		}
		val httpMap = fetchChapterOcrMap(chapterUrl, okHttp)
		val resolved = httpMap.ifEmpty {
			webViewOcrFetcher.fetchRenderedOcrMap(chapterUrl)
		}
		if (resolved.isNotEmpty()) {
			emptyChaptersCooldownMs.remove(chKey)
			chapterMaps[chKey] = resolved
			ManhuarmOverlayCache.putChapterMap(chapterUrl, resolved)
			runCatching {
				val encoded = encodeOverlayMapJson(resolved).toByteArray(Charsets.UTF_8)
				sessionTempCache.putBytes(diskCacheKey, encoded)
			}
		} else {
			emptyChaptersCooldownMs[chKey] = System.currentTimeMillis()
		}
		resolved
	}

	/**
	 * Pre-warms Chapter + 1's overlay JSON and its first 3 page images in parallel (`Semaphore(4)`).
	 */
	suspend fun prewarmNextChapter(
		nextChapterUrl: String,
		firstPageUrls: List<String>,
		okHttp: OkHttpClient,
	) = withContext(Dispatchers.IO) {
		if (!nextChapterUrl.startsWith("http")) return@withContext
		kotlinx.coroutines.coroutineScope {
			val overlayDeferred = async {
				runCatching { resolveChapterMap(nextChapterUrl, okHttp) }
			}
			val imgSem = Semaphore(4)
			val imgs = firstPageUrls.take(3).filter { it.startsWith("http") }.map { url ->
				async {
					imgSem.withPermit {
						runCatching {
							val clean = url.substringBefore('#')
							val req = Request.Builder().url(clean).get().header("Referer", "https://manhuarm.com/").build()
							okHttp.newCall(req).execute().use { resp ->
								if (resp.isSuccessful) {
									sessionTempCache.putBytes("manhuarm_pre_${clean.hashCode()}", resp.body.bytes())
								}
							}
						}
					}
				}
			}
			overlayDeferred.await()
			imgs.forEach { it.await() }
		}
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

	private fun drawBubbles(bitmap: Bitmap, boxes: List<BubbleOverlayBox>, readerStyle: ManhuarmReaderStyle) {
		val canvas = Canvas(bitmap)
		val bw = bitmap.width.toFloat()
		val bh = bitmap.height.toFloat()
		val sizeFactor = readerStyle.textSizePercent / 100f
		val userFill = parseColorOrDefault(readerStyle.textColorHex, Color.rgb(14, 14, 14))
		val userOutline = parseColorOrDefault(readerStyle.outlineColorHex, Color.WHITE)

		for (box in boxes) {
			val rawText = box.text.trim()
			if (rawText.isEmpty()) continue
			val transformed = when {
				readerStyle.originalStyleEnabled && box.textTransform.equals("uppercase", ignoreCase = true) -> rawText.uppercase()
				readerStyle.originalStyleEnabled && box.textTransform.equals("lowercase", ignoreCase = true) -> rawText.lowercase()
				else -> ManhuarmStylePrefs.applyCase(rawText, readerStyle.textCase)
			}

			val scaleX = if (box.normalized) bw else if (box.pageWidth > 0f) bw / box.pageWidth else 1f
			val scaleY = if (box.normalized) bh else if (box.pageHeight > 0f) bh / box.pageHeight else scaleX

			val rectWidth = (box.width * scaleX * 0.94f).coerceIn(28f, bw * 0.92f)
			val rectHeight = (box.height * scaleY).coerceIn(20f, bh * 0.85f)
			val centerX = if (box.centerAligned) box.left * scaleX else (box.left + box.width * 0.5f) * scaleX
			val topY = box.top * scaleY
			val drawLeft = (centerX - rectWidth * 0.5f).coerceIn(4f, max(4f, bw - rectWidth - 4f))
			val drawTop = topY.coerceIn(4f, max(4f, bh - rectHeight - 4f))

			val targetWidthPx = max(24, rectWidth.roundToInt())
			val sfxScale = if (readerStyle.originalStyleEnabled) box.fontScale.coerceIn(0.85f, 1.8f) else 1.0f
			val basePref = ((box.fontSize ?: (rectHeight * 0.28f)) * scaleX)
				.coerceIn(12f, max(16f, min(bw * 0.06f, 64f)))
			val preferredSize = (basePref * sizeFactor * sfxScale).coerceIn(10f, max(20f, bw * 0.11f))

			val useBold = if (readerStyle.originalStyleEnabled) {
				box.isSign || box.fontWeight?.lowercase()?.let { it == "bold" || (it.toIntOrNull() ?: 0) >= 600 } == true
			} else true
			val useItalic = readerStyle.originalStyleEnabled && box.fontStyle.equals("italic", ignoreCase = true)
			val tf = stylePrefs.resolveTypeface(readerStyle.fontId, bold = useBold, italic = useItalic)

			val fillColor = if (readerStyle.originalStyleEnabled && !box.fillColor.isNullOrBlank()) {
				parseColorOrDefault(box.fillColor, userFill)
			} else userFill
			val outlineColor = if (readerStyle.originalStyleEnabled && !box.outlineColor.isNullOrBlank()) {
				parseColorOrDefault(box.outlineColor, userOutline)
			} else userOutline

			val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
				color = fillColor
				typeface = tf
				style = Paint.Style.FILL
			}
			val strokePaint = TextPaint(fillPaint).apply {
				color = outlineColor
				style = Paint.Style.STROKE
				strokeJoin = Paint.Join.ROUND
				strokeCap = Paint.Cap.ROUND
			}

			val layout = if (readerStyle.textSizePercent > 100) {
				fillPaint.textSize = preferredSize
				buildLayout(transformed, fillPaint, targetWidthPx)
			} else {
				fitTextLayout(transformed, fillPaint, targetWidthPx, rectHeight, preferredSize)
			}
			strokePaint.textSize = fillPaint.textSize
			strokePaint.strokeWidth = max(2.2f, fillPaint.textSize * if (box.isSign) 0.16f else 0.13f)
			val strokeLayout = buildLayout(transformed, strokePaint, targetWidthPx)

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

		fun parseChapterOcrMap(html: String): Map<String, List<BubbleOverlayBox>> =
			ManhuarmOverlayParser.parseChapterOcrMap(html)

		fun encodeOverlayMapJson(map: Map<String, List<BubbleOverlayBox>>): String {
			val root = org.json.JSONObject()
			for ((k, boxes) in map) {
				val arr = org.json.JSONArray()
				for (b in boxes) {
					arr.put(
						org.json.JSONObject()
							.put("left", b.left)
							.put("top", b.top)
							.put("width", b.width)
							.put("height", b.height)
							.put("pageWidth", b.pageWidth)
							.put("pageHeight", b.pageHeight)
							.put("text", b.text)
							.put("normalized", b.normalized)
							.put("centerAligned", b.centerAligned)
							.put("fillColor", b.fillColor ?: "")
							.put("outlineColor", b.outlineColor ?: "")
							.put("fontSize", b.fontSize?.toDouble() ?: -1.0)
							.put("isSign", b.isSign)
							.put("bgColor", b.bgColor ?: "")
							.put("fontWeight", b.fontWeight ?: "")
							.put("fontStyle", b.fontStyle ?: "")
							.put("textTransform", b.textTransform ?: "")
							.put("fontScale", b.fontScale.toDouble()),
					)
				}
				root.put(k, arr)
			}
			return root.toString()
		}

		fun decodeOverlayMapJson(raw: String): Map<String, List<BubbleOverlayBox>> = runCatching {
			val root = org.json.JSONObject(raw)
			val out = LinkedHashMap<String, List<BubbleOverlayBox>>()
			val keys = root.keys()
			while (keys.hasNext()) {
				val k = keys.next()
				val arr = root.optJSONArray(k) ?: continue
				val list = ArrayList<BubbleOverlayBox>(arr.length())
				for (i in 0 until arr.length()) {
					val o = arr.optJSONObject(i) ?: continue
					val fs = o.optDouble("fontSize", -1.0).toFloat()
					list += BubbleOverlayBox(
						left = o.optDouble("left", 0.0).toFloat(),
						top = o.optDouble("top", 0.0).toFloat(),
						width = o.optDouble("width", 0.0).toFloat(),
						height = o.optDouble("height", 0.0).toFloat(),
						pageWidth = o.optDouble("pageWidth", 940.0).toFloat(),
						pageHeight = o.optDouble("pageHeight", 0.0).toFloat(),
						text = o.optString("text"),
						normalized = o.optBoolean("normalized", false),
						centerAligned = o.optBoolean("centerAligned", true),
						fillColor = o.optString("fillColor").ifBlank { null },
						outlineColor = o.optString("outlineColor").ifBlank { null },
						fontSize = if (fs > 0f) fs else null,
						isSign = o.optBoolean("isSign", false),
						bgColor = o.optString("bgColor").ifBlank { null },
						fontWeight = o.optString("fontWeight").ifBlank { null },
						fontStyle = o.optString("fontStyle").ifBlank { null },
						textTransform = o.optString("textTransform").ifBlank { null },
						fontScale = o.optDouble("fontScale", 1.0).toFloat(),
					)
				}
				if (list.isNotEmpty()) out[k] = list
			}
			out
		}.getOrDefault(emptyMap())
	}
}
