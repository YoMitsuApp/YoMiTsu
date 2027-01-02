/*
 * Adapted in part from https://github.com/kiritsuguxs/yomotsu (Apache License 2.0).
 * See NOTICE in the repository root for attribution details.
 */
package io.github.yomitsuapp.yomitsu.reader.translate

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Dual-stage speech-bubble text region detector designed with strict `UnsatisfiedLinkError` and
 * `NoClassDefFoundError` safety:
 * 1. Tries ML Kit Text Recognition reflectively if packaged on device/APK.
 * 2. Falls back cleanly to a pure-Kotlin connected-component speech-bubble heuristic (detecting
 *    enclosed high-luminance low-saturation bubbles and sampling interior fill luminance).
 */
object LiveBubbleRegionDetector {

	suspend fun detectTextRegions(bitmap: Bitmap): List<DetectedBubbleRegion> {
		if (bitmap.isRecycled || bitmap.width < 32 || bitmap.height < 32) return emptyList()
		val mlKitRegions = runCatchingMlKit(bitmap)
		if (mlKitRegions.isNotEmpty()) return mlKitRegions
		return detectBrightBubbleRegions(bitmap)
	}

	/**
	 * Pure-Kotlin speech-bubble detector that runs safely on any JVM/Android device without native
	 * libraries. Identifies enclosed light-background speech bubbles containing dark text strokes.
	 */
	fun detectBrightBubbleRegions(bitmap: Bitmap): List<DetectedBubbleRegion> {
		val origW = bitmap.width
		val origH = bitmap.height
		if (origW < 40 || origH < 40) return emptyList()
		val targetW = min(origW, 240)
		val scale = targetW.toFloat() / origW.toFloat()
		val targetH = max(1, (origH * scale).toInt())
		val small = if (targetW == origW && targetH == origH) bitmap else Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
		return try {
			val pixels = IntArray(targetW * targetH)
			small.getPixels(pixels, 0, targetW, 0, 0, targetW, targetH)
			val bright = BooleanArray(pixels.size)
			val dark = BooleanArray(pixels.size)
			for (i in pixels.indices) {
				val c = pixels[i]
				val r = Color.red(c)
				val g = Color.green(c)
				val b = Color.blue(c)
				val lum = (r * 299 + g * 587 + b * 114) / 1000
				val sat = max(r, max(g, b)) - min(r, min(g, b))
				bright[i] = lum >= 220 && sat <= 42
				dark[i] = lum <= 115
			}
			val visited = BooleanArray(pixels.size)
			val queue = IntArray(pixels.size)
			val found = ArrayList<DetectedBubbleRegion>()
			val totalArea = (targetW * targetH).toFloat()

			for (y in 2 until targetH - 2) {
				for (x in 2 until targetW - 2) {
					val seed = y * targetW + x
					if (visited[seed] || !bright[seed]) continue
					var head = 0
					var tail = 1
					queue[0] = seed
					visited[seed] = true
					var minX = x
					var maxX = x
					var minY = y
					var maxY = y
					var touchesEdge = false

					while (head < tail) {
						val idx = queue[head++]
						val cx = idx % targetW
						val cy = idx / targetW
						if (cx == 0 || cy == 0 || cx == targetW - 1 || cy == targetH - 1) touchesEdge = true
						if (cx < minX) minX = cx
						if (cx > maxX) maxX = cx
						if (cy < minY) minY = cy
						if (cy > maxY) maxY = cy

						if (cx > 0 && !visited[idx - 1] && bright[idx - 1]) {
							visited[idx - 1] = true; queue[tail++] = idx - 1
						}
						if (cx + 1 < targetW && !visited[idx + 1] && bright[idx + 1]) {
							visited[idx + 1] = true; queue[tail++] = idx + 1
						}
						if (cy > 0 && !visited[idx - targetW] && bright[idx - targetW]) {
							visited[idx - targetW] = true; queue[tail++] = idx - targetW
						}
						if (cy + 1 < targetH && !visited[idx + targetW] && bright[idx + targetW]) {
							visited[idx + targetW] = true; queue[tail++] = idx + targetW
						}
					}

					val bw = maxX - minX + 1
					val bh = maxY - minY + 1
					val areaFrac = tail / totalArea
					if (touchesEdge || bw < 14 || bh < 10 || areaFrac < 0.004f || areaFrac > 0.25f) continue
					val aspect = bw.toFloat() / bh.toFloat()
					if (aspect < 0.2f || aspect > 4.8f) continue

					// Require interior dark glyph pixels inside the bounding box (eliminates blank white panels).
					var darkCount = 0
					val boxPixels = bw * bh
					for (py in minY..maxY) {
						val rowOff = py * targetW
						for (px in minX..maxX) {
							if (dark[rowOff + px]) darkCount++
						}
					}
					val darkRatio = darkCount.toFloat() / max(1, boxPixels)
					if (darkRatio < 0.025f || darkRatio > 0.45f) continue

					found += DetectedBubbleRegion(
						left = minX.toFloat() / targetW,
						top = minY.toFloat() / targetH,
						width = bw.toFloat() / targetW,
						height = bh.toFloat() / targetH,
						fillColorArgb = Color.WHITE,
						textColorArgb = Color.rgb(16, 16, 24),
						isVertical = bh > bw * 1.45f,
					)
				}
			}
			found.take(24)
		} finally {
			if (small !== bitmap) small.recycle()
		}
	}

	/**
	 * Attempts ML Kit Text Recognition strictly through reflection so missing Play Services or
	 * native libraries never throw uncaught `UnsatisfiedLinkError` / `NoClassDefFoundError`.
	 */
	private suspend fun runCatchingMlKit(bitmap: Bitmap): List<DetectedBubbleRegion> {
		val bw = bitmap.width.toFloat()
		val bh = bitmap.height.toFloat()
		return try {
			val inputImageCls = Class.forName("com.google.mlkit.vision.common.InputImage")
			val fromBitmap = inputImageCls.getMethod("fromBitmap", Bitmap::class.java, Int::class.javaPrimitiveType)
			val inputImage = fromBitmap.invoke(null, bitmap, 0) ?: return emptyList()

			val optsCls = Class.forName("com.google.mlkit.vision.text.latin.TextRecognizerOptions")
			val defaultOpts = optsCls.getField("DEFAULT_OPTIONS").get(null)
			val textRecCls = Class.forName("com.google.mlkit.vision.text.TextRecognition")
			val getClient = textRecCls.getMethod(
				"getClient",
				Class.forName("com.google.mlkit.vision.text.TextRecognizerOptionsInterface"),
			)
			val client = getClient.invoke(null, defaultOpts) ?: return emptyList()
			val processMethod = client.javaClass.getMethod("process", inputImageCls)
			val task = processMethod.invoke(client, inputImage) ?: return emptyList()

			suspendCancellableCoroutine { cont ->
				try {
					val addOk = task.javaClass.getMethod(
						"addOnSuccessListener",
						Class.forName("com.google.android.gms.tasks.OnSuccessListener"),
					)
					val addErr = task.javaClass.getMethod(
						"addOnFailureListener",
						Class.forName("com.google.android.gms.tasks.OnFailureListener"),
					)
					val okProxy = java.lang.reflect.Proxy.newProxyInstance(
						task.javaClass.classLoader,
						arrayOf(Class.forName("com.google.android.gms.tasks.OnSuccessListener")),
					) { _, _, args ->
						val visionText = args?.firstOrNull()
						val out = ArrayList<DetectedBubbleRegion>()
						if (visionText != null) {
							val blocks = visionText.javaClass.getMethod("getTextBlocks").invoke(visionText) as? List<*>
							blocks?.forEach { block ->
								if (block == null) return@forEach
								val txt = (block.javaClass.getMethod("getText").invoke(block) as? String)?.trim().orEmpty()
								val rect = block.javaClass.getMethod("getBoundingBox").invoke(block) as? Rect
								if (txt.isNotEmpty() && rect != null && rect.width() > 12 && rect.height() > 10) {
									val fill = sampleBorderFillColor(bitmap, rect)
									val lum = (Color.red(fill) * 299 + Color.green(fill) * 587 + Color.blue(fill) * 114) / 1000
									val textColor = if (lum >= 128) Color.rgb(16, 16, 24) else Color.WHITE
									out += DetectedBubbleRegion(
										left = (rect.left / bw).coerceIn(0f, 0.98f),
										top = (rect.top / bh).coerceIn(0f, 0.98f),
										width = (rect.width() / bw).coerceIn(0.03f, 0.95f),
										height = (rect.height() / bh).coerceIn(0.02f, 0.9f),
										sourceText = txt,
										fillColorArgb = fill,
										textColorArgb = textColor,
										isVertical = rect.height() > rect.width() * 1.45f,
									)
								}
							}
						}
						runCatching { client.javaClass.getMethod("close").invoke(client) }
						if (cont.isActive) cont.resume(out)
						null
					}
					val errProxy = java.lang.reflect.Proxy.newProxyInstance(
						task.javaClass.classLoader,
						arrayOf(Class.forName("com.google.android.gms.tasks.OnFailureListener")),
					) { _, _, _ ->
						runCatching { client.javaClass.getMethod("close").invoke(client) }
						if (cont.isActive) cont.resume(emptyList())
						null
					}
					addOk.invoke(task, okProxy)
					addErr.invoke(task, errProxy)
				} catch (_: Throwable) {
					runCatching { client.javaClass.getMethod("close").invoke(client) }
					if (cont.isActive) cont.resume(emptyList())
				}
			}
		} catch (_: Throwable) {
			emptyList()
		}
	}

	/** Samples median-ish interior bubble border color for clean inpainting fill. */
	fun sampleBorderFillColor(bitmap: Bitmap, rect: Rect): Int {
		val w = bitmap.width
		val h = bitmap.height
		val x0 = (rect.left - 3).coerceIn(0, w - 1)
		val x1 = (rect.right + 3).coerceIn(0, w - 1)
		val y0 = (rect.top - 3).coerceIn(0, h - 1)
		val y1 = (rect.bottom + 3).coerceIn(0, h - 1)
		val samples = ArrayList<Int>(32)
		val stepX = max(1, (x1 - x0) / 8)
		val stepY = max(1, (y1 - y0) / 8)
		var x = x0
		while (x <= x1) {
			samples += bitmap.getPixel(x, y0)
			samples += bitmap.getPixel(x, y1)
			x += stepX
		}
		var y = y0
		while (y <= y1) {
			samples += bitmap.getPixel(x0, y)
			samples += bitmap.getPixel(x1, y)
			y += stepY
		}
		if (samples.isEmpty()) return Color.WHITE
		val reds = samples.map { Color.red(it) }.sorted()
		val greens = samples.map { Color.green(it) }.sorted()
		val blues = samples.map { Color.blue(it) }.sorted()
		val mid = samples.size / 2
		val r = reds[mid]
		val g = greens[mid]
		val b = blues[mid]
		return if (abs(r - g) < 18 && abs(g - b) < 18 && r > 220) Color.WHITE else Color.rgb(r, g, b)
	}
}
