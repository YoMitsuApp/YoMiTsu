/*
 * Adapted in part from https://github.com/kiritsuguxs/yomotsu (Apache License 2.0).
 * See NOTICE in the repository root for attribution details.
 */
package io.github.yomitsuapp.yomitsu.reader.translate

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.math.max
import kotlin.math.min

/**
 * Speech-bubble cleaning/inpainting fill and whole-word-preserving binary-search typesetting
 * renderer adapted from YoMotsu's `AotPageInpainter` / `TranslationTextFit` (Apache-2.0).
 *
 * - Solid enclosed speech bubbles ([DetectedBubbleRegion.hasUniformInterior] && ![DetectedBubbleRegion.isNonBubbleCaptionOrSfx]):
 *   soft rounded-ellipse background fill matching the sampled interior color.
 * - Non-bubble SFX, narration, captions, and gradient bubbles:
 *   no destructive opaque white box — crisp high-contrast rounded outline halo preserves artwork.
 */
object LiveBubbleCompositor {

	fun renderTranslations(
		bitmap: Bitmap,
		regions: List<DetectedBubbleRegion>,
		fontScalePercent: Int = 100,
		autoCleanFill: Boolean = true,
	) {
		val canvas = Canvas(bitmap)
		val bw = bitmap.width.toFloat()
		val bh = bitmap.height.toFloat()
		val scaleFactor = (fontScalePercent.coerceIn(70, 150)) / 100f

		for (region in regions) {
			val text = region.translatedText.ifBlank { region.sourceText }.trim()
			if (text.isEmpty()) continue

			val left = (region.left * bw).coerceIn(2f, max(2f, bw - 20f))
			val top = (region.top * bh).coerceIn(2f, max(2f, bh - 16f))
			val rectW = (region.width * bw).coerceIn(24f, bw - left - 2f)
			val rectH = (region.height * bh).coerceIn(18f, bh - top - 2f)

			val useSolidFill = autoCleanFill && region.hasUniformInterior && !region.isNonBubbleCaptionOrSfx
			if (useSolidFill) {
				val pad = min(8f, min(rectW, rectH) * 0.10f)
				val fillRect = RectF(
					(left - pad).coerceAtLeast(1f),
					(top - pad).coerceAtLeast(1f),
					(left + rectW + pad).coerceAtMost(bw - 1f),
					(top + rectH + pad).coerceAtMost(bh - 1f),
				)
				val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
					color = region.fillColorArgb
					style = Paint.Style.FILL
				}
				val radius = min(fillRect.width(), fillRect.height()) * 0.30f
				canvas.drawRoundRect(fillRect, radius, radius, fillPaint)
			}

			val lum = (Color.red(region.fillColorArgb) * 299 + Color.green(region.fillColorArgb) * 587 + Color.blue(region.fillColorArgb) * 114) / 1000
			val strokeColor = if (useSolidFill) {
				if (lum >= 128) Color.argb(180, 255, 255, 255) else Color.argb(200, 0, 0, 0)
			} else {
				// Stronger translucent halo for non-bubble SFX/narration/caption text over artwork
				if (lum >= 128) Color.argb(235, 255, 255, 255) else Color.argb(235, 8, 8, 16)
			}

			val fillTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
				color = region.textColorArgb
				typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
				style = Paint.Style.FILL
			}
			val strokeTextPaint = TextPaint(fillTextPaint).apply {
				color = strokeColor
				style = Paint.Style.STROKE
				strokeJoin = Paint.Join.ROUND
				strokeCap = Paint.Cap.ROUND
			}

			val targetWidthPx = max(20, (rectW * (if (useSolidFill) 0.94f else 1.0f)).toInt())
			val targetHeightPx = max(16f, rectH * (if (useSolidFill) 0.94f else 1.05f))
			val sourceCeiling = max(14f, min(bw * 0.05f, 44f) * scaleFactor)
			val maxAllowed = if (useSolidFill) min(48f, sourceCeiling * 1.25f) else sourceCeiling
			val fittedSize = fitFontSize(
				text = text,
				paint = fillTextPaint,
				widthPx = targetWidthPx,
				maxHeightPx = targetHeightPx,
				minSizePx = 10f,
				maxSizePx = maxAllowed,
			)
			fillTextPaint.textSize = fittedSize
			strokeTextPaint.textSize = fittedSize
			strokeTextPaint.strokeWidth = max(if (useSolidFill) 1.8f else 3.2f, fittedSize * (if (useSolidFill) 0.14f else 0.24f))

			val fillLayout = buildLayout(text, fillTextPaint, targetWidthPx)
			val strokeLayout = buildLayout(text, strokeTextPaint, targetWidthPx)
			val drawX = left + (rectW - targetWidthPx) * 0.5f
			val drawY = top + ((rectH - fillLayout.height) * 0.5f).coerceAtLeast(0f)

			canvas.save()
			canvas.translate(drawX, drawY)
			strokeLayout.draw(canvas)
			fillLayout.draw(canvas)
			canvas.restore()
		}
	}

	/**
	 * Whole-word-preserving binary search adapted from YoMotsu's `TranslationTextFit`.
	 * Prefers the largest size that keeps all words unbroken across line wraps, falling back
	 * cleanly if a single token exceeds the column width.
	 */
	fun fitFontSize(
		text: String,
		paint: TextPaint,
		widthPx: Int,
		maxHeightPx: Float,
		minSizePx: Float = 10f,
		maxSizePx: Float = 40f,
	): Float {
		fun fits(size: Float, requireWholeWords: Boolean): Boolean {
			paint.textSize = size
			val layout = buildLayout(text, paint, widthPx)
			if (layout.height > maxHeightPx) return false
			if (!requireWholeWords) return true
			for (line in 0 until layout.lineCount - 1) {
				val end = layout.getLineEnd(line)
				if (end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()) {
					return false
				}
			}
			return true
		}

		var lo = minSizePx
		var hi = max(minSizePx, maxSizePx)
		var wholeWordBest: Float? = null
		repeat(9) {
			val mid = (lo + hi) * 0.5f
			if (fits(mid, requireWholeWords = true)) {
				wholeWordBest = mid
				lo = mid
			} else {
				hi = mid
			}
		}
		if (wholeWordBest != null) return wholeWordBest!!

		lo = minSizePx
		hi = max(minSizePx, maxSizePx)
		var best = lo
		repeat(9) {
			val mid = (lo + hi) * 0.5f
			if (fits(mid, requireWholeWords = false)) {
				best = mid
				lo = mid
			} else {
				hi = mid
			}
		}
		return best
	}

	private fun buildLayout(text: String, paint: TextPaint, widthPx: Int): StaticLayout =
		StaticLayout.Builder.obtain(text, 0, text.length, paint, widthPx)
			.setAlignment(Layout.Alignment.ALIGN_CENTER)
			.setIncludePad(false)
			.setLineSpacing(0f, 1.06f)
			.build()
}
