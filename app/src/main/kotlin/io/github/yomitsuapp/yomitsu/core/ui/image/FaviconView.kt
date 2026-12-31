package io.github.yomitsuapp.yomitsu.core.ui.image

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import androidx.annotation.AttrRes
import androidx.annotation.StyleRes
import androidx.core.content.withStyledAttributes
import coil3.Image
import coil3.asImage
import coil3.request.Disposable
import coil3.request.ImageRequest
import io.github.yomitsuapp.parsers.health.SourceHealthStatus
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.exceptions.resolve.CaptchaHandler.Companion.suppressCaptchaErrors
import io.github.yomitsuapp.yomitsu.core.health.SourceHealthRegistryStore
import io.github.yomitsuapp.yomitsu.core.image.CoilImageView
import io.github.yomitsuapp.yomitsu.core.parser.favicon.faviconUri
import io.github.yomitsuapp.yomitsu.core.util.ext.isAnimationsEnabled
import io.github.yomitsuapp.yomitsu.core.util.ext.mangaSourceExtra
import io.github.yomitsuapp.parsers.model.MangaSource

class FaviconView @JvmOverloads constructor(
	context: Context,
	attrs: AttributeSet? = null,
	@AttrRes defStyleAttr: Int = 0,
) : CoilImageView(context, attrs, defStyleAttr) {

	@StyleRes
	private var iconStyle: Int = R.style.FaviconDrawable

	private var healthStatus: SourceHealthStatus? = null
	private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
	private val badgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		style = Paint.Style.STROKE
		color = Color.parseColor("#0D0D12")
	}
	private val badgeGlyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		textAlign = Paint.Align.CENTER
		color = Color.WHITE
	}

	init {
		context.withStyledAttributes(attrs, R.styleable.FaviconView, defStyleAttr) {
			iconStyle = getResourceId(R.styleable.FaviconView_iconStyle, iconStyle)
		}
		if (isInEditMode) {
			setImageDrawable(
				FaviconDrawable(
					context = context,
					styleResId = iconStyle,
					name = context.getString(R.string.app_name).random().toString(),
				),
			)
		}
	}

	fun setHealthBadge(status: SourceHealthStatus?) {
		if (healthStatus != status) {
			healthStatus = status
			invalidate()
		}
	}

	override fun onDraw(canvas: Canvas) {
		super.onDraw(canvas)
		val st = healthStatus ?: return
		val density = resources.displayMetrics.density
		val radius = (8.5f * density).coerceAtMost(width * 0.24f)
		val cx = width - radius - (1.5f * density)
		val cy = radius + (1.5f * density)
		badgeBgPaint.color = when (st) {
			SourceHealthStatus.FIRE -> Color.parseColor("#FF5722")
			SourceHealthStatus.DARK_FIRE -> Color.parseColor("#374151")
		}
		badgeBorderPaint.strokeWidth = 1.5f * density
		canvas.drawCircle(cx, cy, radius, badgeBgPaint)
		canvas.drawCircle(cx, cy, radius, badgeBorderPaint)
		badgeGlyphPaint.textSize = radius * 1.15f
		val glyph = if (st == SourceHealthStatus.FIRE) "🔥" else "●"
		if (st == SourceHealthStatus.DARK_FIRE) {
			badgeGlyphPaint.color = Color.parseColor("#9CA3AF")
		} else {
			badgeGlyphPaint.color = Color.WHITE
		}
		val fm = badgeGlyphPaint.fontMetrics
		canvas.drawText(glyph, cx, cy - (fm.ascent + fm.descent) * 0.5f, badgeGlyphPaint)
	}

	fun setImageAsync(mangaSource: MangaSource): Disposable {
		setHealthBadge(SourceHealthRegistryStore.statusSnapshotOf(mangaSource.name))
		val fallbackFactory: (ImageRequest) -> Image? = {
			FaviconDrawable(context, iconStyle, mangaSource.name).asImage()
		}
		val placeholderFactory: (ImageRequest) -> Image? = if (context.isAnimationsEnabled) {
			{ AnimatedFaviconDrawable(context, iconStyle, mangaSource.name).asImage() }
		} else {
			fallbackFactory
		}
		return enqueueRequest(
			newRequestBuilder()
				.data(mangaSource.faviconUri())
				.error(fallbackFactory)
				.fallback(fallbackFactory)
				.placeholder(placeholderFactory)
				.mangaSourceExtra(mangaSource)
				.suppressCaptchaErrors()
				.build(),
		)
	}
}
