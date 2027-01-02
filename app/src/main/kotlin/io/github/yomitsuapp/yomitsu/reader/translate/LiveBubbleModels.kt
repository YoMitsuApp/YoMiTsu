/*
 * Adapted in part from https://github.com/kiritsuguxs/yomotsu (Apache License 2.0).
 * See NOTICE in the repository root for attribution details.
 */
package io.github.yomitsuapp.yomitsu.reader.translate

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 45+ target languages for YoMiTsu's Live Speech-Bubble OCR & Translation engine,
 * adapted from YoMotsu's `TextTranslatorLanguage` catalog (Apache-2.0).
 */
enum class BubbleTargetLanguage(
	val code: String,
	val googleCode: String,
	val displayName: String,
	val nativeName: String,
) {
	ENGLISH("en", "en", "English", "English"),
	SPANISH("es", "es", "Spanish", "Español"),
	PORTUGUESE_BR("pt", "pt", "Portuguese (Brazil)", "Português (Brasil)"),
	FRENCH("fr", "fr", "French", "Français"),
	GERMAN("de", "de", "German", "Deutsch"),
	ITALIAN("it", "it", "Italian", "Italiano"),
	RUSSIAN("ru", "ru", "Russian", "Русский"),
	JAPANESE("ja", "ja", "Japanese", "日本語"),
	KOREAN("ko", "ko", "Korean", "한국어"),
	CHINESE_SIMPLIFIED("zh-CN", "zh-CN", "Chinese (Simplified)", "简体中文"),
	CHINESE_TRADITIONAL("zh-TW", "zh-TW", "Chinese (Traditional)", "繁體中文"),
	ARABIC("ar", "ar", "Arabic", "العربية"),
	HINDI("hi", "hi", "Hindi", "हिन्दी"),
	INDONESIAN("id", "id", "Indonesian", "Bahasa Indonesia"),
	VIETNAMESE("vi", "vi", "Vietnamese", "Tiếng Việt"),
	THAI("th", "th", "Thai", "ไทย"),
	TURKISH("tr", "tr", "Turkish", "Türkçe"),
	POLISH("pl", "pl", "Polish", "Polski"),
	DUTCH("nl", "nl", "Dutch", "Nederlands"),
	SWEDISH("sv", "sv", "Swedish", "Svenska"),
	NORWEGIAN("no", "no", "Norwegian", "Norsk"),
	DANISH("da", "da", "Danish", "Dansk"),
	FINNISH("fi", "fi", "Finnish", "Suomi"),
	CZECH("cs", "cs", "Czech", "Čeština"),
	SLOVAK("sk", "sk", "Slovak", "Slovenčina"),
	HUNGARIAN("hu", "hu", "Hungarian", "Magyar"),
	ROMANIAN("ro", "ro", "Romanian", "Română"),
	BULGARIAN("bg", "bg", "Bulgarian", "Български"),
	GREEK("el", "el", "Greek", "Ελληνικά"),
	UKRAINIAN("uk", "uk", "Ukrainian", "Українська"),
	HEBREW("he", "iw", "Hebrew", "עברית"),
	PERSIAN("fa", "fa", "Persian", "فارسی"),
	URDU("ur", "ur", "Urdu", "اردو"),
	BENGALI("bn", "bn", "Bengali", "বাংলা"),
	TAMIL("ta", "ta", "Tamil", "தமிழ்"),
	TELUGU("te", "te", "Telugu", "తెలుగు"),
	MARATHI("mr", "mr", "Marathi", "मराठी"),
	MALAY("ms", "ms", "Malay", "Bahasa Melayu"),
	TAGALOG("tl", "tl", "Tagalog / Filipino", "Filipino"),
	CATALAN("ca", "ca", "Catalan", "Català"),
	CROATIAN("hr", "hr", "Croatian", "Hrvatski"),
	SERBIAN("sr", "sr", "Serbian", "Српски"),
	SLOVENIAN("sl", "sl", "Slovenian", "Slovenščina"),
	ESTONIAN("et", "et", "Estonian", "Eesti"),
	LATVIAN("lv", "lv", "Latvian", "Latviešu"),
	LITHUANIAN("lt", "lt", "Lithuanian", "Lietuvių"),
	SWAHILI("sw", "sw", "Swahili", "Kiswahili"),
	;

	companion object {
		fun fromCode(code: String?): BubbleTargetLanguage {
			if (code.isNullOrBlank()) return ENGLISH
			return entries.firstOrNull {
				it.code.equals(code, ignoreCase = true) || it.googleCode.equals(code, ignoreCase = true)
			} ?: ENGLISH
		}
	}
}

enum class LiveBubbleEngineMode(val label: String) {
	AUTO("Auto (Gemini/Groq → Free Google)"),
	GOOGLE_FREE("Free Google Translate (No Key)"),
	GEMINI("Gemini API"),
	GROQ("Groq API"),
	;

	companion object {
		fun fromName(raw: String?): LiveBubbleEngineMode =
			entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AUTO
	}
}

data class DetectedBubbleRegion(
	val left: Float,
	val top: Float,
	val width: Float,
	val height: Float,
	val sourceText: String = "",
	val translatedText: String = "",
	val fillColorArgb: Int = 0xFFFFFFFF.toInt(),
	val textColorArgb: Int = 0xFF101018.toInt(),
	val isVertical: Boolean = false,
	val hasUniformInterior: Boolean = true,
	val isNonBubbleCaptionOrSfx: Boolean = false,
)

enum class BubbleSourceLanguage(
	val code: String,
	val googleCode: String,
	val displayName: String,
) {
	AUTO("auto", "auto", "Auto Detect"),
	JAPANESE("ja", "ja", "Japanese"),
	CHINESE("zh", "zh-CN", "Chinese"),
	KOREAN("ko", "ko", "Korean"),
	ENGLISH("en", "en", "English"),
	;

	companion object {
		fun fromCode(code: String?): BubbleSourceLanguage {
			if (code.isNullOrBlank()) return AUTO
			return entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: AUTO
		}
	}
}

data class LiveBubbleSettings(
	val enabled: Boolean = false,
	val sourceLangCode: String = BubbleSourceLanguage.AUTO.code,
	val targetLangCode: String = BubbleTargetLanguage.ENGLISH.code,
	val engineMode: LiveBubbleEngineMode = LiveBubbleEngineMode.AUTO,
	val geminiApiKey: String = "",
	val groqApiKey: String = "",
	val fontScalePercent: Int = 100,
	val autoCleanFill: Boolean = true,
) {
	val sourceLanguage: BubbleSourceLanguage
		get() = BubbleSourceLanguage.fromCode(sourceLangCode)

	val targetLanguage: BubbleTargetLanguage
		get() = BubbleTargetLanguage.fromCode(targetLangCode)

	fun signature(): String =
		"$enabled|$sourceLangCode|$targetLangCode|${engineMode.name}|$fontScalePercent|$autoCleanFill"
}

@Singleton
class LiveBubblePrefs @Inject constructor(
	@ApplicationContext context: Context,
) {
	private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
	private val glossaryFile = File(context.filesDir, GLOSSARY_FILE_NAME)

	private val _settings = MutableStateFlow(loadSettings())
	val settings: StateFlow<LiveBubbleSettings> = _settings.asStateFlow()

	fun update(transform: (LiveBubbleSettings) -> LiveBubbleSettings) {
		val next = transform(_settings.value)
		_settings.value = next
		prefs.edit {
			putBoolean(KEY_ENABLED, next.enabled)
			putString(KEY_SOURCE_LANG, next.sourceLangCode)
			putString(KEY_TARGET_LANG, next.targetLangCode)
			putString(KEY_ENGINE_MODE, next.engineMode.name)
			putString(KEY_GEMINI_KEY, next.geminiApiKey.trim())
			putString(KEY_GROQ_KEY, next.groqApiKey.trim())
			putInt(KEY_FONT_SCALE, next.fontScalePercent.coerceIn(70, 150))
			putBoolean(KEY_AUTO_CLEAN, next.autoCleanFill)
		}
	}

	fun setEnabled(enabled: Boolean) = update { it.copy(enabled = enabled) }

	fun setTargetLanguage(lang: BubbleTargetLanguage) = update { it.copy(targetLangCode = lang.code) }

	fun loadGlossary(seriesKey: String): Map<String, String> = runCatching {
		if (!glossaryFile.exists()) return@runCatching emptyMap()
		val root = JSONObject(glossaryFile.readText(Charsets.UTF_8))
		val obj = root.optJSONObject(seriesKey) ?: return@runCatching emptyMap()
		val out = LinkedHashMap<String, String>()
		val it = obj.keys()
		while (it.hasNext()) {
			val k = it.next()
			val v = obj.optString(k)
			if (k.isNotBlank() && v.isNotBlank()) out[k] = v
		}
		out
	}.getOrDefault(emptyMap())

	fun saveGlossaryEntry(seriesKey: String, sourceTerm: String, translatedTerm: String) {
		val src = sourceTerm.trim()
		val dst = translatedTerm.trim()
		if (seriesKey.isBlank() || src.isEmpty() || dst.isEmpty()) return
		runCatching {
			glossaryFile.parentFile?.mkdirs()
			val root = if (glossaryFile.exists()) {
				runCatching { JSONObject(glossaryFile.readText(Charsets.UTF_8)) }.getOrDefault(JSONObject())
			} else {
				JSONObject()
			}
			val obj = root.optJSONObject(seriesKey) ?: JSONObject()
			obj.put(src, dst)
			root.put(seriesKey, obj)
			glossaryFile.writeText(root.toString(), Charsets.UTF_8)
		}
	}

	private fun loadSettings(): LiveBubbleSettings = LiveBubbleSettings(
		// Always start OFF on cold launch so comic chapters open instantly without stalling on OCR.
		enabled = false,
		sourceLangCode = prefs.getString(KEY_SOURCE_LANG, BubbleSourceLanguage.AUTO.code)
			?: BubbleSourceLanguage.AUTO.code,
		targetLangCode = prefs.getString(KEY_TARGET_LANG, BubbleTargetLanguage.ENGLISH.code)
			?: BubbleTargetLanguage.ENGLISH.code,
		engineMode = LiveBubbleEngineMode.fromName(prefs.getString(KEY_ENGINE_MODE, null)),
		geminiApiKey = prefs.getString(KEY_GEMINI_KEY, "").orEmpty(),
		groqApiKey = prefs.getString(KEY_GROQ_KEY, "").orEmpty(),
		fontScalePercent = prefs.getInt(KEY_FONT_SCALE, 100).coerceIn(70, 150),
		autoCleanFill = prefs.getBoolean(KEY_AUTO_CLEAN, true),
	)

	companion object {
		private const val PREFS_NAME = "yomitsu_live_bubble_prefs"
		private const val GLOSSARY_FILE_NAME = "live_bubble_glossary.json"
		private const val KEY_ENABLED = "enabled"
		private const val KEY_SOURCE_LANG = "source_lang"
		private const val KEY_TARGET_LANG = "target_lang"
		private const val KEY_ENGINE_MODE = "engine_mode"
		private const val KEY_GEMINI_KEY = "gemini_api_key"
		private const val KEY_GROQ_KEY = "groq_api_key"
		private const val KEY_FONT_SCALE = "font_scale"
		private const val KEY_AUTO_CLEAN = "auto_clean"
	}
}
