package io.github.yomitsuapp.yomitsu.core.ui.image

import android.content.Context
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import androidx.annotation.AttrRes
import androidx.annotation.StyleRes
import androidx.core.content.ContextCompat
import androidx.core.content.withStyledAttributes
import coil3.Image
import coil3.asImage
import coil3.request.Disposable
import coil3.request.ImageRequest
import io.github.yomitsuapp.parsers.health.SourceHealthStatus
import io.github.yomitsuapp.parsers.model.MangaSource
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.exceptions.resolve.CaptchaHandler.Companion.suppressCaptchaErrors
import io.github.yomitsuapp.yomitsu.core.health.SourceHealthRegistryStore
import io.github.yomitsuapp.yomitsu.core.image.CoilImageView
import io.github.yomitsuapp.yomitsu.core.parser.favicon.faviconUri
import io.github.yomitsuapp.yomitsu.core.util.ext.isAnimationsEnabled
import io.github.yomitsuapp.yomitsu.core.util.ext.mangaSourceExtra
import kotlin.math.roundToInt

class FaviconView @JvmOverloads constructor(
	context: Context,
	attrs: AttributeSet? = null,
	@AttrRes defStyleAttr: Int = 0,
) : CoilImageView(context, attrs, defStyleAttr) {

	@StyleRes
	private var iconStyle: Int = R.style.FaviconDrawable

	private var healthStatus: SourceHealthStatus? = null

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
		val badge = getCachedBadge(context, st) ?: return
		val density = resources.displayMetrics.density
		val size = (19f * density).coerceAtMost(width * 0.48f).roundToInt().coerceAtLeast(10)
		val right = (width - density * 0.5f).roundToInt()
		val top = (density * 0.5f).roundToInt()
		badge.setBounds(right - size, top, right, top + size)
		badge.draw(canvas)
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

	private companion object {
		@Volatile
		var fireDrawable: Drawable? = null

		@Volatile
		var darkFireDrawable: Drawable? = null

		fun getCachedBadge(context: Context, status: SourceHealthStatus): Drawable? = when (status) {
			SourceHealthStatus.FIRE -> fireDrawable ?: ContextCompat.getDrawable(
				context.applicationContext,
				R.drawable.ic_badge_fire,
			)?.also { fireDrawable = it }
			SourceHealthStatus.DARK_FIRE -> darkFireDrawable ?: ContextCompat.getDrawable(
				context.applicationContext,
				R.drawable.ic_badge_dark_fire,
			)?.also { darkFireDrawable = it }
		}
	}
}
