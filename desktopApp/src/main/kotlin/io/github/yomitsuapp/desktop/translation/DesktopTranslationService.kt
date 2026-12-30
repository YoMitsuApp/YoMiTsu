package io.github.yomitsuapp.desktop.translation

import io.github.yomitsuapp.translate.ZeroConfigTranslator

/**
 * Clean pluggable translation provider interface for YoMiTsu Desktop, defaulting to
 * [ZeroConfigDesktopTranslationProvider] backed by `YoMitsuApp/YoMiTsu-NovelTranslator`.
 */
interface DesktopTranslationProvider {
	val providerName: String
	suspend fun translate(text: String, sourceLang: String = "auto", targetLang: String = "en"): String
	suspend fun translateBatch(items: List<String>, sourceLang: String = "auto", targetLang: String = "en"): Map<String, String> =
		items.associateWith { translate(it, sourceLang, targetLang) }
}

object PassthroughDesktopTranslationProvider : DesktopTranslationProvider {
	override val providerName: String = "Original (Passthrough)"
	override suspend fun translate(text: String, sourceLang: String, targetLang: String): String = text
}

class ZeroConfigDesktopTranslationProvider(
	private val delegate: ZeroConfigTranslator = ZeroConfigTranslator(),
) : DesktopTranslationProvider {
	override val providerName: String = "Zero-Config Multi-Provider (Google / MyMemory)"

	override suspend fun translate(text: String, sourceLang: String, targetLang: String): String =
		delegate.translate(text, sourceLang, targetLang).text

	override suspend fun translateBatch(items: List<String>, sourceLang: String, targetLang: String): Map<String, String> =
		delegate.translateBatch(items, sourceLang, targetLang)
}

object DesktopTranslationRegistry {
	@Volatile
	var activeProvider: DesktopTranslationProvider = ZeroConfigDesktopTranslationProvider()

	fun detectLanguage(sourceLocale: String?, targetLang: String = "en", sampleText: String? = null): String? =
		ZeroConfigTranslator.needsTranslationBanner(sourceLocale, targetLang, sampleText)

	fun containsCjk(text: String?): Boolean = !text.isNullOrBlank() && Regex("""[\u4e00-\u9fff]""").containsMatchIn(text)
}
