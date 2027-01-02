/*
 * Adapted in part from https://github.com/kiritsuguxs/yomotsu (Apache License 2.0).
 * See NOTICE in the repository root for attribution details.
 */
package io.github.yomitsuapp.yomitsu.reader.translate

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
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
import kotlin.math.sqrt

/**
 * Enhanced multi-script ML Kit OCR + speech-bubble/caption/SFX region detector adapted from
 * YoMotsu (`MlKitOcrEngine`, `PaddleWebtoonTiler`, `MlKitLineClusterer`, `SpeechBubbleAnalyzer`, Apache-2.0):
 *
 * 1. Vertical tiling for tall Webtoon/Manhwa strips (> 3600px) with 22% overlap and seam-clipping
 *    deduplication so long strips are never squashed into unreadable blurs.
 * 2. Multi-lobe line clustering (`clusterLines`) splitting diagonal figure-8 double balloons while
 *    keeping normal centered multi-line paragraphs intact.
 * 3. Dual-axis ring color sampling + interior bright-pixel recovery (for spiky shout bubbles over
 *    dark panels) + uniform-interior variance check so solid enclosed speech bubbles receive clean
 *    inpaint fills while non-bubble SFX/narration/caption/gradient text receives a protective halo.
 * 4. Pure-Kotlin bright-bubble connected-component fallback when ML Kit native libs are unavailable.
 */
object LiveBubbleRegionDetector {

	private data class LineInput(
		val text: String,
		val x: Float,
		val y: Float,
		val width: Float,
		val height: Float,
		val symHeight: Float,
	)

	private data class RawOcrBox(
		val text: String,
		val x: Float,
		val y: Float,
		val width: Float,
		val height: Float,
		val score: Float = 1f,
	)

	private data class TileWindow(val top: Int, val bottom: Int)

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

			val tiles = planVerticalTiles(bitmap.width, bitmap.height)
			var bestRegions: List<DetectedBubbleRegion> = emptyList()
			var bestScore = 0
			for ((script, factory) in candidates) {
				val regions = recognizeTiled(bitmap, tiles, factory)
				val score = scoreRegions(script, regions)
				if (score > bestScore) {
					bestScore = score
					bestRegions = regions
				}
				if (sourceLanguage == BubbleSourceLanguage.AUTO && regions.size >= 3 && script != "latin" && hasScriptChars(script, regions)) {
					break
				}
			}
			bestRegions
		} catch (_: Throwable) {
			emptyList()
		}
	}

	/** Plans overlapping vertical windows for tall webtoon strips so ML Kit keeps full resolution. */
	private fun planVerticalTiles(imageWidth: Int, imageHeight: Int): List<TileWindow> {
		val maxUntiled = max(3200, imageWidth * 3)
		if (imageHeight <= maxUntiled) return listOf(TileWindow(0, imageHeight))
		val tileH = maxUntiled.coerceAtMost(imageHeight)
		val overlap = (imageWidth * 0.22f).toInt().coerceIn(128, 256).coerceAtMost(tileH / 3)
		val step = (tileH - overlap).coerceAtLeast(1)
		val out = ArrayList<TileWindow>()
		var top = 0
		while (top < imageHeight) {
			val rem = imageHeight - top
			if (rem <= tileH) {
				val adjTop = if (out.isNotEmpty() && rem < overlap + 64) (imageHeight - tileH).coerceAtLeast(0) else top
				val cand = TileWindow(adjTop, imageHeight)
				if (out.lastOrNull() != cand) out += cand
				break
			}
			out += TileWindow(top, top + tileH)
			top += step
		}
		return out
	}

	private suspend fun recognizeTiled(
		bitmap: Bitmap,
		tiles: List<TileWindow>,
		factory: () -> TextRecognizer,
	): List<DetectedBubbleRegion> {
		val client = try {
			factory()
		} catch (_: Throwable) {
			return emptyList()
		}
		return try {
			val rawBoxes = ArrayList<RawOcrBox>()
			for ((idx, tile) in tiles.withIndex()) {
				val sliceH = (tile.bottom - tile.top).coerceAtLeast(1)
				val tileBitmap = if (tiles.size == 1) bitmap else Bitmap.createBitmap(bitmap, 0, tile.top, bitmap.width, sliceH)
				try {
					val visionText = processOnce(client, InputImage.fromBitmap(tileBitmap, 0)) ?: continue
					val prevTile = tiles.getOrNull(idx - 1)
					val nextTile = tiles.getOrNull(idx + 1)
					for (box in extractClusteredBoxes(visionText, tile.top.toFloat())) {
						val localMinY = box.y - tile.top
						val localMaxY = localMinY + box.height
						val clippedTop = prevTile != null && localMinY <= 5f && (box.y + box.height) <= prevTile.bottom - 5f
						val clippedBot = nextTile != null && localMaxY >= sliceH - 5f && box.y >= nextTile.top + 5f
						if (!clippedTop && !clippedBot) {
							rawBoxes += box
						}
					}
				} finally {
					if (tileBitmap !== bitmap) tileBitmap.recycle()
				}
			}

			val deduped = deduplicateBoxes(rawBoxes)
			val bw = bitmap.width.toFloat()
			val bh = bitmap.height.toFloat()
			deduped.map { box ->
				val rect = Rect(
					box.x.toInt().coerceIn(0, bitmap.width - 1),
					box.y.toInt().coerceIn(0, bitmap.height - 1),
					(box.x + box.width).toInt().coerceIn(1, bitmap.width),
					(box.y + box.height).toInt().coerceIn(1, bitmap.height),
				)
				val fill = sampleSmartBackgroundColor(bitmap, rect)
				val uniform = isUniformInterior(bitmap, rect, fill)
				val lum = luminance(fill)
				val textColor = if (lum >= 128) Color.rgb(16, 16, 24) else Color.WHITE
				val nonBubble = !uniform || looksLikeSfxOrCaption(box.text, rect, bitmap)
				DetectedBubbleRegion(
					left = (rect.left / bw).coerceIn(0f, 0.98f),
					top = (rect.top / bh).coerceIn(0f, 0.98f),
					width = (rect.width() / bw).coerceIn(0.03f, 0.95f),
					height = (rect.height() / bh).coerceIn(0.02f, 0.9f),
					sourceText = box.text,
					fillColorArgb = fill,
					textColorArgb = textColor,
					isVertical = rect.height() > rect.width() * 1.45f,
					hasUniformInterior = uniform,
					isNonBubbleCaptionOrSfx = nonBubble,
				)
			}
		} finally {
			runCatching { client.close() }
		}
	}

	private suspend fun processOnce(client: TextRecognizer, inputImage: InputImage): Text? =
		suspendCancellableCoroutine { cont ->
			try {
				client.process(inputImage)
					.addOnSuccessListener { if (cont.isActive) cont.resume(it) }
					.addOnFailureListener { if (cont.isActive) cont.resume(null) }
			} catch (_: Throwable) {
				if (cont.isActive) cont.resume(null)
			}
		}

	/** Splits multi-lobe figure-8 ML Kit textBlocks cleanly while keeping normal paragraphs intact. */
	private fun extractClusteredBoxes(result: Text, offsetY: Float): List<RawOcrBox> {
		val out = ArrayList<RawOcrBox>()
		for (block in result.textBlocks) {
			val lines = block.lines.mapNotNull { line ->
				val b = line.boundingBox ?: return@mapNotNull null
				val clean = line.text.replace(Regex("\\s+"), " ").trim()
				if (clean.isEmpty() || b.width() < 6 || b.height() < 6) return@mapNotNull null
				val symHeights = line.elements.mapNotNull { it.boundingBox?.height()?.toFloat() }.filter { it > 0f }.sorted()
				LineInput(
					text = clean,
					x = b.left.toFloat(),
					y = b.top.toFloat(),
					width = b.width().toFloat(),
					height = b.height().toFloat(),
					symHeight = symHeights.getOrNull(symHeights.size / 2) ?: b.height().toFloat(),
				)
			}.sortedWith(compareBy<LineInput> { it.y }.thenBy { it.x })

			if (lines.isEmpty()) {
				val txt = block.text.replace(Regex("\\s+"), " ").trim()
				val r = block.boundingBox ?: continue
				if (txt.isNotEmpty() && r.width() >= 12 && r.height() >= 10) {
					out += RawOcrBox(txt, r.left.toFloat(), r.top.toFloat() + offsetY, r.width().toFloat(), r.height().toFloat())
				}
				continue
			}

			val clusters = ArrayList<MutableList<LineInput>>()
			for (line in lines) {
				val cur = clusters.lastOrNull()
				if (cur == null || shouldSplitCluster(cur, line)) {
					clusters += mutableListOf(line)
				} else {
					cur += line
				}
			}
			for (cluster in clusters) {
				val minX = cluster.minOf { it.x }
				val minY = cluster.minOf { it.y }
				val maxX = cluster.maxOf { it.x + it.width }
				val maxY = cluster.maxOf { it.y + it.height }
				val w = maxX - minX
				val h = maxY - minY
				if (w < 12f || h < 10f) continue
				val txt = cluster.joinToString(" ") { it.text }.trim()
				if (txt.isNotEmpty()) {
					out += RawOcrBox(txt, minX, minY + offsetY, w, h, score = sqrt((w * h).toDouble()).toFloat())
				}
			}
		}
		return out
	}

	private fun shouldSplitCluster(cluster: List<LineInput>, next: LineInput): Boolean {
		val cLeft = cluster.minOf { it.x }
		val cRight = cluster.maxOf { it.x + it.width }
		val cBottom = cluster.maxOf { it.y + it.height }
		val cWidth = (cRight - cLeft).coerceAtLeast(1f)
		val cCenterX = (cLeft + cRight) * 0.5f

		val nRight = next.x + next.width
		val nWidth = next.width.coerceAtLeast(1f)
		val nCenterX = next.x + nWidth * 0.5f

		val overlap = (min(cRight, nRight) - max(cLeft, next.x)).coerceAtLeast(0f)
		val overlapRatio = overlap / min(cWidth, nWidth).coerceAtLeast(1f)
		val centerDiff = abs(cCenterX - nCenterX)
		val maxW = max(cWidth, nWidth)

		if (overlapRatio < 0.15f && centerDiff > maxW * 0.55f) return true
		val lastEndsSentence = cluster.last().text.trimEnd().dropLastWhile { it in "\"'”’)]}" }.lastOrNull()?.let { it in ".!?…" } == true
		if (lastEndsSentence && overlapRatio < 0.52f && centerDiff > maxW * 0.38f) return true
		val gapY = (next.y - cBottom).coerceAtLeast(0f)
		val symH = min(cluster.last().symHeight, next.symHeight).coerceAtLeast(1f)
		return lastEndsSentence && gapY > symH * 1.4f
	}

	private fun deduplicateBoxes(boxes: List<RawOcrBox>): List<RawOcrBox> {
		if (boxes.size <= 1) return boxes
		val sorted = boxes.sortedByDescending { it.score }
		val kept = ArrayList<RawOcrBox>(boxes.size)
		for (cand in sorted) {
			val dup = kept.any { ex ->
				val ovW = (min(ex.x + ex.width, cand.x + cand.width) - max(ex.x, cand.x)).coerceAtLeast(0f)
				val ovH = (min(ex.y + ex.height, cand.y + cand.height) - max(ex.y, cand.y)).coerceAtLeast(0f)
				if (ovW <= 0f || ovH <= 0f) return@any false
				val minArea = min(ex.width * ex.height, cand.width * cand.height).coerceAtLeast(1f)
				(ovW * ovH) / minArea >= 0.50f
			}
			if (!dup) kept += cand
		}
		return kept.sortedWith(compareBy<RawOcrBox> { it.y }.thenBy { it.x })
	}

	private fun looksLikeSfxOrCaption(text: String, rect: Rect, bitmap: Bitmap): Boolean {
		val stripped = text.trim()
		if (stripped.length <= 3 && stripped.all { !it.isWhitespace() } && rect.height() > bitmap.height * 0.055f) {
			return true
		}
		return false
	}

	/**
	 * Dual-axis outer ring sampling + interior bright-pixel recovery for spiky shout bubbles
	 * drawn over dark panels (adapted from YoMotsu `SpeechBubbleAnalyzer`).
	 */
	fun sampleSmartBackgroundColor(bitmap: Bitmap, rect: Rect): Int {
		val outer = sampleBorderFillColor(bitmap, rect)
		if (luminance(outer) >= 135) return outer
		// Check whether interior between glyphs is mostly bright white (shout bubble over dark panel)
		val stepX = max(1, rect.width() / 10)
		val stepY = max(1, rect.height() / 10)
		var total = 0
		val bright = ArrayList<Int>(32)
		var y = rect.top
		while (y < rect.bottom) {
			var x = rect.left
			while (x < rect.right) {
				val px = bitmap.getPixel(x, y)
				total++
				if (luminance(px) >= 215) bright += px
				x += stepX
			}
			y += stepY
		}
		if (total >= 12 && bright.size.toFloat() / total >= 0.42f) {
			val mid = bright.size / 2
			val r = bright.map { Color.red(it) }.sorted()[mid]
			val g = bright.map { Color.green(it) }.sorted()[mid]
			val b = bright.map { Color.blue(it) }.sorted()[mid]
			return if (abs(r - g) < 18 && abs(g - b) < 18 && r > 220) Color.WHITE else Color.rgb(r, g, b)
		}
		return outer
	}

	/** Rejects gradients, speed lines, and artwork-backed SFX from destructive opaque rectangular fills. */
	private fun isUniformInterior(bitmap: Bitmap, rect: Rect, bgColor: Int): Boolean {
		if (rect.width() < 10 || rect.height() < 10) return true
		val x0 = (rect.left - 2).coerceAtLeast(0)
		val x1 = (rect.right + 2).coerceAtMost(bitmap.width - 1)
		val y0 = (rect.top - 2).coerceAtLeast(0)
		val y1 = (rect.bottom + 2).coerceAtMost(bitmap.height - 1)
		var count = 0
		var sum = 0.0
		var sum2 = 0.0
		val stepX = max(1, (x1 - x0) / 8)
		val stepY = max(1, (y1 - y0) / 8)
		var x = x0
		while (x <= x1) {
			for (yy in listOf(y0, y1)) {
				val px = bitmap.getPixel(x, yy)
				if (colorDistSq(px, bgColor) <= 2200) {
					val l = luminance(px).toDouble()
					count++; sum += l; sum2 += l * l
				}
			}
			x += stepX
		}
		var y = y0
		while (y <= y1) {
			for (xx in listOf(x0, x1)) {
				val px = bitmap.getPixel(xx, y)
				if (colorDistSq(px, bgColor) <= 2200) {
					val l = luminance(px).toDouble()
					count++; sum += l; sum2 += l * l
				}
			}
			y += stepY
		}
		if (count < 8) return false
		val mean = sum / count
		val std = sqrt((sum2 / count - mean * mean).coerceAtLeast(0.0))
		return std <= 24.0
	}

	private fun luminance(color: Int): Int =
		(Color.red(color) * 299 + Color.green(color) * 587 + Color.blue(color) * 114) / 1000

	private fun colorDistSq(a: Int, b: Int): Int {
		val dr = Color.red(a) - Color.red(b)
		val dg = Color.green(a) - Color.green(b)
		val db = Color.blue(a) - Color.blue(b)
		return dr * dr + dg * dg + db * db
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

	/** Pure-Kotlin speech-bubble fallback detector safe on JVM tests or devices without ML Kit. */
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
				val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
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
					var head = 0; var tail = 1
					queue[0] = seed; visited[seed] = true
					var minX = x; var maxX = x; var minY = y; var maxY = y
					var touchesEdge = false
					while (head < tail) {
						val idx = queue[head++]
						val cx = idx % targetW; val cy = idx / targetW
						if (cx == 0 || cy == 0 || cx == targetW - 1 || cy == targetH - 1) touchesEdge = true
						if (cx < minX) minX = cx; if (cx > maxX) maxX = cx
						if (cy < minY) minY = cy; if (cy > maxY) maxY = cy
						if (cx > 0 && !visited[idx - 1] && bright[idx - 1]) { visited[idx - 1] = true; queue[tail++] = idx - 1 }
						if (cx + 1 < targetW && !visited[idx + 1] && bright[idx + 1]) { visited[idx + 1] = true; queue[tail++] = idx + 1 }
						if (cy > 0 && !visited[idx - targetW] && bright[idx - targetW]) { visited[idx - targetW] = true; queue[tail++] = idx - targetW }
						if (cy + 1 < targetH && !visited[idx + targetW] && bright[idx + targetW]) { visited[idx + targetW] = true; queue[tail++] = idx + targetW }
					}
					val bw = maxX - minX + 1; val bh = maxY - minY + 1
					val areaFrac = tail / totalArea
					if (touchesEdge || bw < 14 || bh < 10 || areaFrac < 0.004f || areaFrac > 0.25f) continue
					val aspect = bw.toFloat() / bh.toFloat()
					if (aspect < 0.2f || aspect > 4.8f) continue
					var darkCount = 0
					for (py in minY..maxY) {
						val rowOff = py * targetW
						for (px in minX..maxX) if (dark[rowOff + px]) darkCount++
					}
					val darkRatio = darkCount.toFloat() / max(1, bw * bh)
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

	/** Samples median interior bubble border color for clean inpainting fill. */
	fun sampleBorderFillColor(bitmap: Bitmap, rect: Rect): Int {
		val w = bitmap.width; val h = bitmap.height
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
		val mid = samples.size / 2
		val r = samples.map { Color.red(it) }.sorted()[mid]
		val g = samples.map { Color.green(it) }.sorted()[mid]
		val b = samples.map { Color.blue(it) }.sorted()[mid]
		return if (abs(r - g) < 18 && abs(g - b) < 18 && r > 220) Color.WHITE else Color.rgb(r, g, b)
	}
}
