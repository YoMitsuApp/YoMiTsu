package io.github.yomitsuapp.yomitsu.onenovel.translation

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class TranslationLanguage(
	val code: String,
	val displayName: String,
	val mlKitCode: String,
) {
	ENGLISH("en", "English", TranslateLanguage.ENGLISH),
	HINDI("hi", "Hindi", TranslateLanguage.HINDI),
	SPANISH("es", "Spanish", TranslateLanguage.SPANISH),
	INDONESIAN("id", "Indonesian", TranslateLanguage.INDONESIAN),
	FRENCH("fr", "French", TranslateLanguage.FRENCH),
	GERMAN("de", "German", TranslateLanguage.GERMAN),
	JAPANESE("ja", "Japanese", TranslateLanguage.JAPANESE),
	KOREAN("ko", "Korean", TranslateLanguage.KOREAN),
	ARABIC("ar", "Arabic", TranslateLanguage.ARABIC),
	RUSSIAN("ru", "Russian", TranslateLanguage.RUSSIAN),
	;

	companion object {
		fun fromCode(code: String?): TranslationLanguage =
			entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ENGLISH
	}
}

enum class NovelTranslationMode(val label: String) {
	TRANSLATED("Translated"),
	ORIGINAL("Original Chinese"),
	BILINGUAL("Bilingual"),
	;

	fun next(): NovelTranslationMode = when (this) {
		TRANSLATED -> ORIGINAL
		ORIGINAL -> BILINGUAL
		BILINGUAL -> TRANSLATED
	}

	companion object {
		fun fromName(raw: String?): NovelTranslationMode =
			entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TRANSLATED
	}
}

/**
 * On-device Chinese -> Preferred Language translation powered by Google ML Kit Translate (`17.0.3`),
 * with memory + disk caching and Wi-Fi/any-network model download control.
 */
@Singleton
class NovelTranslationService @Inject constructor(
	@ApplicationContext private val context: Context,
) {
	private val prefs: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)
	private val cacheDir = File(context.cacheDir, "novel_translations").apply { mkdirs() }
	private val memoryCache = ConcurrentHashMap<String, String>()
	private val translators = ConcurrentHashMap<String, Translator>()

	var preferredLanguage: TranslationLanguage
		get() = TranslationLanguage.fromCode(prefs.getString(KEY_TARGET_LANG, TranslationLanguage.ENGLISH.code))
		set(value) = prefs.edit { putString(KEY_TARGET_LANG, value.code) }

	var wifiOnlyDownload: Boolean
		get() = prefs.getBoolean(KEY_WIFI_ONLY, false)
		set(value) = prefs.edit { putBoolean(KEY_WIFI_ONLY, value) }

	var readerMode: NovelTranslationMode
		get() = NovelTranslationMode.fromName(prefs.getString(KEY_READER_MODE, NovelTranslationMode.TRANSLATED.name))
		set(value) = prefs.edit { putString(KEY_READER_MODE, value.name) }

	fun containsCjk(text: String?): Boolean {
		if (text.isNullOrBlank()) return false
		return CJK_REGEX.containsMatchIn(text)
	}

	private fun translatorFor(target: TranslationLanguage): Translator =
		translators.getOrPut(target.code) {
			val opts = TranslatorOptions.Builder()
				.setSourceLanguage(TranslateLanguage.CHINESE)
				.setTargetLanguage(target.mlKitCode)
				.build()
			Translation.getClient(opts)
		}

	suspend fun isModelDownloaded(target: TranslationLanguage = preferredLanguage): Boolean =
		withContext(Dispatchers.IO) {
			runCatching {
				val manager = RemoteModelManager.getInstance()
				val zhReady = manager.isModelDownloadedAwait(TranslateRemoteModel.Builder(TranslateLanguage.CHINESE).build())
				val tgtReady = manager.isModelDownloadedAwait(TranslateRemoteModel.Builder(target.mlKitCode).build())
				zhReady && tgtReady
			}.getOrDefault(false)
		}

	suspend fun ensureModelDownloaded(
		target: TranslationLanguage = preferredLanguage,
		requireWifi: Boolean = wifiOnlyDownload,
	): Result<Unit> = withContext(Dispatchers.IO) {
		runCatching {
			val condBuilder = DownloadConditions.Builder()
			if (requireWifi) condBuilder.requireWifi()
			val translator = translatorFor(target)
			suspendCancellableCoroutine<Unit> { cont ->
				translator.downloadModelIfNeeded(condBuilder.build())
					.addOnSuccessListener { if (cont.isActive) cont.resume(Unit) }
					.addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
			}
		}
	}

	suspend fun translateChinese(
		text: String,
		target: TranslationLanguage = preferredLanguage,
		autoDownload: Boolean = true,
	): String = withContext(Dispatchers.IO) {
		val trimmed = text.trim()
		if (trimmed.isEmpty() || !containsCjk(trimmed)) return@withContext text
		val cacheKey = hashKey(target.code, trimmed)
		memoryCache[cacheKey]?.let { return@withContext it }
		val cacheFile = File(cacheDir, "$cacheKey.txt")
		if (cacheFile.exists()) {
			val cached = runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrNull()
			if (!cached.isNullOrBlank()) {
				memoryCache[cacheKey] = cached
				return@withContext cached
			}
		}
		if (autoDownload && !isModelDownloaded(target)) {
			ensureModelDownloaded(target).onFailure { return@withContext text }
		}
		val translator = translatorFor(target)
		val translated = runCatching {
			suspendCancellableCoroutine<String> { cont ->
				translator.translate(trimmed)
					.addOnSuccessListener { res -> if (cont.isActive) cont.resume(res) }
					.addOnFailureListener { err -> if (cont.isActive) cont.resumeWithException(err) }
			}
		}.getOrDefault(text)
		if (translated != text && translated.isNotBlank()) {
			memoryCache[cacheKey] = translated
			runCatching { cacheFile.writeText(translated, Charsets.UTF_8) }
		}
		translated
	}

	private suspend fun RemoteModelManager.isModelDownloadedAwait(model: TranslateRemoteModel): Boolean =
		suspendCancellableCoroutine { cont ->
			isModelDownloaded(model)
				.addOnSuccessListener { ok -> if (cont.isActive) cont.resume(ok) }
				.addOnFailureListener { if (cont.isActive) cont.resume(false) }
		}

	private fun hashKey(lang: String, text: String): String {
		val md = MessageDigest.getInstance("SHA-256")
		val bytes = md.digest("$lang|$text".toByteArray(Charsets.UTF_8))
		return bytes.joinToString("") { "%02x".format(it) }.take(32)
	}

	companion object {
		const val KEY_TARGET_LANG = "preferred_translation_lang"
		const val KEY_WIFI_ONLY = "translation_wifi_only"
		const val KEY_READER_MODE = "novel_translation_mode"
		private val CJK_REGEX = Regex("""[\u4e00-\u9fff]""")
	}
}
