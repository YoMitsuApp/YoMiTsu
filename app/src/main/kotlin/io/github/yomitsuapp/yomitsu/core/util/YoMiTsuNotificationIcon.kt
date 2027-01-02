package io.github.yomitsuapp.yomitsu.core.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import io.github.yomitsuapp.yomitsu.R

/**
 * Provides YoMiTsu's full-color launcher logo as a cached [Bitmap] for notification `setLargeIcon`,
 * paired with the crisp monochrome status-bar silhouette [R.drawable.ic_stat_yomitsu].
 */
object YoMiTsuNotificationIcon {

	@Volatile
	private var cachedLogo: Bitmap? = null

	fun largeIcon(context: Context): Bitmap? {
		cachedLogo?.takeUnless { it.isRecycled }?.let { return it }
		synchronized(this) {
			cachedLogo?.takeUnless { it.isRecycled }?.let { return it }
			val appCtx = context.applicationContext ?: context
			val decoded = runCatching {
				BitmapFactory.decodeResource(appCtx.resources, R.drawable.ic_neko_digital_neko)
			}.getOrNull() ?: runCatching {
				ContextCompat.getDrawable(appCtx, R.mipmap.ic_launcher)?.toBitmap(192, 192)
			}.getOrNull()
			if (decoded != null) {
				cachedLogo = decoded
			}
			return decoded
		}
	}
}
