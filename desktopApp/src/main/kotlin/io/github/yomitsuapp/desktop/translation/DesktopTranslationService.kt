package io.github.yomitsuapp.desktop.translation

/**
 * Clean pluggable translation provider interface for YoMiTsu Desktop.
 */
interface DesktopTranslationProvider {
	val providerName: String
	suspend fun translate(text: String, sourceLang: String = "zh", targetLang: String = "en"): String
}

object PassthroughDesktopTranslationProvider : DesktopTranslationProvider {
	override val providerName: String = "Original (Passthrough)"
	override suspend fun translate(text: String, sourceLang: String, targetLang: String): String = text
}

object DesktopTranslationRegistry {
	@Volatile
	var activeProvider: DesktopTranslationProvider = PassthroughDesktopTranslationProvider

	fun containsCjk(text: String?): Boolean = !text.isNullOrBlank() && Regex("""[\u4e00-\u9fff]""").containsMatchIn(text)
}
