package io.github.yomitsuapp.yomitsu.core.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.annotation.DrawableRes
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.icons.AppIconCatalog
import io.github.yomitsuapp.yomitsu.core.icons.AppIconEntry
import io.github.yomitsuapp.yomitsu.core.icons.AppIconManager
import io.github.yomitsuapp.yomitsu.core.icons.IconCategory
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Dynamically resolves the currently enabled launcher `<activity-alias>` and supplies:
 * - [largeIcon]: cached rounded-square full-color [Bitmap] matching the active launcher icon.
 * - [smallIconRes]: matching transparent monochrome vector silhouette for status-bar rendering.
 *
 * Call [invalidateCacheAndNotify] whenever the user changes launcher icons so cached bitmaps
 * clear immediately and active/ongoing notifications refresh live.
 */
object YoMiTsuNotificationIcon {

	private const val LARGE_ICON_PX = 192
	private const val CORNER_RADIUS_PX = 42f

	@Volatile
	private var cachedEntryId: String? = null

	@Volatile
	private var cachedLogo: Bitmap? = null

	private val iconChangeListeners = CopyOnWriteArraySet<() -> Unit>()

	fun registerIconChangeListener(listener: () -> Unit) {
		iconChangeListeners.add(listener)
	}

	fun unregisterIconChangeListener(listener: () -> Unit) {
		iconChangeListeners.remove(listener)
	}

	fun invalidateCache() {
		synchronized(this) {
			cachedEntryId = null
			cachedLogo = null
		}
	}

	fun invalidateCacheAndNotify() {
		invalidateCache()
		for (listener in iconChangeListeners) {
			runCatching { listener() }
		}
	}

	/**
	 * Resolves the currently active [AppIconEntry] from `PackageManager` component enabled state,
	 * falling back to `yomitsu_app_icon_prefs` and then [AppIconCatalog.defaultIcon].
	 */
	fun resolveActiveIcon(context: Context): AppIconEntry {
		val appCtx = context.applicationContext ?: context
		val pm = appCtx.packageManager
		val pkg = appCtx.packageName
		val enabledFromPm = runCatching {
			AppIconCatalog.entries.firstOrNull { entry ->
				val comp = ComponentName(pkg, "${AppIconCatalog.ALIAS_PACKAGE_PREFIX}${entry.aliasSuffix}")
				pm.getComponentEnabledSetting(comp) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
			}
		}.getOrNull()
		if (enabledFromPm != null) return enabledFromPm

		val savedId = runCatching {
			appCtx.getSharedPreferences(AppIconManager.PREFS_NAME, Context.MODE_PRIVATE)
				.getString(AppIconManager.KEY_ACTIVE_ICON, null)
		}.getOrNull()
		return AppIconCatalog.findById(savedId)
	}

	@DrawableRes
	fun smallIconRes(context: Context): Int {
		val entry = resolveActiveIcon(context)
		return smallIconResFor(entry)
	}

	@DrawableRes
	fun smallIconResFor(entry: AppIconEntry): Int = when {
		entry.id == "yomitsu_crest" -> R.drawable.ic_stat_neko_crest
		entry.category == IconCategory.READER -> R.drawable.ic_stat_neko_reader
		entry.category == IconCategory.STREAMER -> R.drawable.ic_stat_neko_streamer
		entry.category == IconCategory.MOBILE -> R.drawable.ic_stat_neko_mobile
		entry.category == IconCategory.COZY -> R.drawable.ic_stat_neko_cozy
		entry.category == IconCategory.MINIMAL -> R.drawable.ic_stat_neko_minimal
		else -> R.drawable.ic_stat_neko_default
	}

	fun largeIcon(context: Context): Bitmap? {
		val entry = resolveActiveIcon(context)
		val existing = cachedLogo
		if (cachedEntryId == entry.id && existing != null && !existing.isRecycled) {
			return existing
		}
		synchronized(this) {
			val again = cachedLogo
			if (cachedEntryId == entry.id && again != null && !again.isRecycled) {
				return again
			}
			val appCtx = context.applicationContext ?: context
			val raw = runCatching {
				BitmapFactory.decodeResource(appCtx.resources, entry.previewRes)
			}.getOrNull() ?: runCatching {
				ContextCompat.getDrawable(appCtx, entry.previewRes)?.toBitmap(LARGE_ICON_PX, LARGE_ICON_PX)
			}.getOrNull() ?: runCatching {
				ContextCompat.getDrawable(appCtx, R.mipmap.ic_launcher)?.toBitmap(LARGE_ICON_PX, LARGE_ICON_PX)
			}.getOrNull() ?: return null

			val rounded = renderRoundedSquare(raw, LARGE_ICON_PX, CORNER_RADIUS_PX)
			cachedEntryId = entry.id
			cachedLogo = rounded
			return rounded
		}
	}

	fun applyBrandIcons(context: Context, builder: NotificationCompat.Builder, includeLargeIcon: Boolean = true): NotificationCompat.Builder {
		builder.setSmallIcon(smallIconRes(context))
		if (includeLargeIcon) {
			largeIcon(context)?.let { builder.setLargeIcon(it) }
		}
		return builder
	}

	private fun renderRoundedSquare(source: Bitmap, sizePx: Int, radiusPx: Float): Bitmap {
		val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(out)
		val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
		val shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
		val scale = maxOf(sizePx.toFloat() / source.width, sizePx.toFloat() / source.height)
		val dx = (sizePx - source.width * scale) * 0.5f
		val dy = (sizePx - source.height * scale) * 0.5f
		val matrix = Matrix().apply {
			setScale(scale, scale)
			postTranslate(dx, dy)
		}
		shader.setLocalMatrix(matrix)
		paint.shader = shader
		canvas.drawRoundRect(RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()), radiusPx, radiusPx, paint)
		return out
	}
}
