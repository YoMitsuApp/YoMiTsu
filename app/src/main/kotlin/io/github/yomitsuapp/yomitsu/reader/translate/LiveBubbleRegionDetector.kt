/*
 * Adapted in part from https://github.com/kiritsuguxs/yomotsu (Apache License 2.0).
 * See NOTICE in the repository root for attribution details.
 */
package io.github.yomitsuapp.yomitsu.reader.translate

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Real ML Kit multi-script OCR + speech-bubble text region detector with strict `Throwable`
 * safety:
 * 1. Invokes bundled ML Kit Text Recognition clients (`Japanese`, `Chinese`, `Korean`, `Latin`).
 *    In `AUTO` mode, runs Japanese/Chinese/Korean/Latin recognizers and selects the richest
 *    detected script result (so raw manga, manhua, manhwa, and western comics all translate).
 * 2. Falls back cleanly to a pure-Kotlin connected-component speech-bubble detector if ML Kit is
 *    unavailable (e.g., JVM unit tests or devices without native libs).
 */
object LiveBubbleRegionDetector {

	suspend fun detectTextRegions(
		bitmap: Bitmap,
		sourceLanguage: BubbleSourceLanguage = BubbleSourceLanguage.AUTO,
	): List<DetectedBubbleRegion> {
		if (bitmap.isRecycled || bitmap.width < 32 || bitmap.height < 32) return emptyList()
		val mlKitRegions = runMlKitOcr(bitmap, sourceLanguage)
		if (mlKitRegions.isNotEmpty()) return mlKitRegions
		return detectBrightBubbleRegions(bitmap)
	}

	private suspend fun runMlKitOcr(
		bitmap: Bitmap,
		sourceLanguage: BubbleSourceLanguage,
	): List<DetectedBubbleRegion> {
		return try {
			val inputImage = InputImage.fromBitmap(bitmap, 0)
			val candidates: List<Pair<String, () -> TextRecognizer>> = when (sourceLanguage) {
				BubbleSourceLanguage.JAPANESE -> listOf(
					"ja" to { TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build()) },
				)
				BubbleSourceLanguage.CHINESE -> listOf(
					"zh" to { TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build()) },
				)
				BubbleSourceLanguage.KOREAN -> listOf(
					"ko" to { TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build()) },
				)
				BubbleSourceLanguage.ENGLISH -> listOf(
					"latin" to { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) },
				)
				BubbleSourceLanguage.AUTO -> listOf(
					"ja" to { TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build()) },
					"zh" to { TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build()) },
					"ko" to { TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build()) },
					"latin" to { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) },
				)
			}

			var bestRegions: List<DetectedBubbleRegion> = emptyList()
			var bestScore = 0
			for ((script, factory) in candidates) {
				val regions = recognizeWithClient(bitmap, inputImage, factory)
				val score = scoreRegions(script, regions)
				if (score > bestScore) {
					bestScore = score
					bestRegions = regions
				}
				// Early exit in AUTO mode when a CJK recognizer extracts plenty of real native glyphs
				if (sourceLanguage == BubbleSourceLanguage.AUTO && regions.size >= 3 && script != "latin" && hasScriptChars(script, regions)) {
					break
				}
			}
			bestRegions
		} catch (_: Throwable) {
			emptyList()
		}
	}

	private suspend fun recognizeWithClient(
		bitmap: Bitmap,
		inputImage: InputImage,
		factory: () -> TextRecognizer,
	): List<DetectedBubbleRegion> {
		val client = try {
			factory()
		} catch (_: Throwable) {
			return emptyList()
		}
		val bw = bitmap.width.toFloat()
		val bh = bitmap.height.toFloat()
		return suspendCancellableCoroutine { cont ->
			try {
				client.process(inputImage)
					.addOnSuccessListener { visionText ->
						val out = ArrayList<DetectedBubbleRegion>(visionText.textBlocks.size)
						for (block in visionText.textBlocks) {
							val txt = block.text.replace(Regex("\\s+"), " ").trim()
							val rect = block.boundingBox ?: continue
							if (txt.isEmpty() || rect.width() < 12 || rect.height() < 10) continue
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
						runCatching { client.close() }
						if (cont.isActive) cont.resume(out)
					}
					.addOnFailureListener {
						runCatching { client.close() }
						if (cont.isActive) cont.resume(emptyList())
					}
			} catch (_: Throwable) {
				runCatching { client.close() }
				if (cont.isActive) cont.resume(emptyList())
			}
		}
	}

	private fun hasScriptChars(script: String, regions: List<DetectedBubbleRegion>): Boolean {
		val all = regions.joinToString("") { it.sourceText }
		return when (script) {
			"ja" -> all.any { it in '\u3040'..'\u30FF' }
			"ko" -> all.any { it in '\uAC00'..'\uD7AF' || it in '\u1100'..'\u11FF' }
			"zh" -> all.any { it in '\u4E00'..'\u9FFF' }
			else -> all.any { it.isLetter() }
		}
	}

	private fun scoreRegions(script: String, regions: List<DetectedBubbleRegion>): Int {
		if (regions.isEmpty()) return 0
		val all = regions.joinToString("") { it.sourceText }
		val scriptBonus = when (script) {
			"ja" -> all.count { it in '\u3040'..'\u30FF' } * 4 + all.count { it in '\u4E00'..'\u9FFF' } * 2
			"ko" -> all.count { it in '\uAC00'..'\uD7AF' } * 4
			"zh" -> all.count { it in '\u4E00'..'\u9FFF' } * 3
			else -> all.count { it.isLetter() && it.code < 128 } * 2
		}
		return regions.size * 5 + scriptBonus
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
