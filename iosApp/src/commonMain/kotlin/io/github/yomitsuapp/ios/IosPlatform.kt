package io.github.yomitsuapp.ios

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image as SkiaImage

expect fun loadBundleBytes(relativePath: String): ByteArray?
expect fun openIosExternalUrl(url: String)
expect fun getIosPref(key: String, defaultValue: String): String
expect fun setIosPref(key: String, value: String)

object IosImageDecoder {
	private val cache = mutableMapOf<String, ImageBitmap>()

	fun loadAsset(relativePath: String): ImageBitmap? {
		cache[relativePath]?.let { return it }
		val bytes = loadBundleBytes(relativePath) ?: return null
		return decode(bytes)?.also { cache[relativePath] = it }
	}

	fun decode(bytes: ByteArray): ImageBitmap? = runCatching {
		SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
	}.getOrNull()
}
