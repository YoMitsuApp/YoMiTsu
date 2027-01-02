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
import io.github.yomitsuapp.translate.ZeroConfigTranslator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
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
	ORIGINAL("Original"),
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

enum class NovelTranslatorProvider(val label: String, val defaultModel: String) {
	GOOGLE_FREE("Free Google Batch (Default)", "clients5-dict-chrome-ex"),
	ML_KIT_OFFLINE("Offline ML Kit Pack", "mlkit-on-device"),
	GEMINI("Gemini API", "gemini-2.0-flash"),
	DEEPSEEK("DeepSeek API", "deepseek-chat"),
	OPENAI("ChatGPT / OpenAI", "gpt-4o-mini"),
	GROQ("Groq API", "llama-3.3-70b-versatile"),
	CUSTOM_OPENAI("Custom OpenAI-Compatible", ""),
	;

	companion object {
		fun fromName(raw: String?): NovelTranslatorProvider =
			entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: GOOGLE_FREE
	}
}

/**
 * Fast batched Novel & Metadata translation service supporting:
 * - Default `< 1s` `clients5.google.com/translate_a/t?client=dict-chrome-ex` GET batching
 * - In-flight request deduplication & persistent LRU disk cache (max 4,000 entries)
 * - Online LLM providers: Gemini, DeepSeek, ChatGPT/OpenAI, Groq, and Custom OpenAI-compatible
 * - Cultivation / xianxia glossary-aware prompting
 * - Downloadable & removable offline ML Kit On-Device language packs (`RemoteModelManager`)
 */
@Singleton
class NovelTranslationService @Inject constructor(
	@ApplicationContext private val context: Context,
) {
	private val prefs: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)
	private val cacheDir = File(context.cacheDir, "novel_translations").apply { mkdirs() }
	private val offlineModelsDir = File(context.filesDir, "offline_translation_models").apply { mkdirs() }
	private val memoryCache = ConcurrentHashMap<String, String>()
	private val inFlight = ConcurrentHashMap<String, CompletableDeferred<String>>()
	private val translators = ConcurrentHashMap<String, Translator>()
	private val sessionDismissedBanners = ConcurrentHashMap.newKeySet<String>()
	private val httpClient: OkHttpClient by lazy {
		OkHttpClient.Builder()
			.connectTimeout(12, TimeUnit.SECONDS)
			.readTimeout(20, TimeUnit.SECONDS)
			.writeTimeout(12, TimeUnit.SECONDS)
			.build()
	}
	private val zeroConfigTranslator = ZeroConfigTranslator(
		offlineFallback = { text, sourceLang, targetLang ->
			if (sourceLang.startsWith("zh", ignoreCase = true) || containsCjk(text)) {
				translateWithMlKitOnly(text, TranslationLanguage.fromCode(targetLang))
			} else {
				null
			}
		},
	)

	var preferredLanguage: TranslationLanguage
		get() = TranslationLanguage.fromCode(prefs.getString(KEY_TARGET_LANG, TranslationLanguage.ENGLISH.code))
		set(value) = prefs.edit { putString(KEY_TARGET_LANG, value.code) }

	var provider: NovelTranslatorProvider
		get() = NovelTranslatorProvider.fromName(prefs.getString(KEY_PROVIDER, NovelTranslatorProvider.GOOGLE_FREE.name))
		set(value) = prefs.edit { putString(KEY_PROVIDER, value.name) }

	var apiKey: String
		get() = prefs.getString(KEY_API_KEY, "").orEmpty()
		set(value) = prefs.edit { putString(KEY_API_KEY, value.trim()) }

	var customEndpointUrl: String
		get() = prefs.getString(KEY_CUSTOM_ENDPOINT, "").orEmpty()
		set(value) = prefs.edit { putString(KEY_CUSTOM_ENDPOINT, value.trim()) }

	var customModelName: String
		get() = prefs.getString(KEY_CUSTOM_MODEL, "").orEmpty()
		set(value) = prefs.edit { putString(KEY_CUSTOM_MODEL, value.trim()) }

	var useCultivationGlossary: Boolean
		get() = prefs.getBoolean(KEY_XIANXIA_GLOSSARY, true)
		set(value) = prefs.edit { putBoolean(KEY_XIANXIA_GLOSSARY, value) }

	var isReaderTranslateEnabled: Boolean
		get() = prefs.getBoolean(KEY_READER_TRANSLATE_ENABLED, true)
		set(value) = prefs.edit { putBoolean(KEY_READER_TRANSLATE_ENABLED, value) }

	fun isAlwaysTranslateSource(sourceKey: String): Boolean {
		if (sourceKey.isBlank()) return false
		val saved = prefs.getStringSet(KEY_ALWAYS_TRANSLATE_SOURCES, emptySet()).orEmpty()
		return sourceKey in saved
	}

	fun setAlwaysTranslateSource(sourceKey: String, enabled: Boolean) {
		if (sourceKey.isBlank()) return
		val next = prefs.getStringSet(KEY_ALWAYS_TRANSLATE_SOURCES, emptySet()).orEmpty().toMutableSet()
		if (enabled) next.add(sourceKey) else next.remove(sourceKey)
		prefs.edit { putStringSet(KEY_ALWAYS_TRANSLATE_SOURCES, next) }
	}

	fun isBannerDismissedForSession(sourceKey: String): Boolean =
		sourceKey.isNotBlank() && sessionDismissedBanners.contains(sourceKey)

	fun dismissBannerForSession(sourceKey: String) {
		if (sourceKey.isNotBlank()) sessionDismissedBanners.add(sourceKey)
	}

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

	suspend fun translateText(
		text: String,
		sourceLang: String = "auto",
		target: TranslationLanguage = preferredLanguage,
	): String = withContext(Dispatchers.IO) {
		val trimmed = text.trim()
		if (trimmed.isEmpty()) return@withContext text
		val cacheKey = hashKey("${provider.name}|${sourceLang}|${target.code}", trimmed)
		readCache(cacheKey)?.let { return@withContext it }

		// In-flight deduplication so identical titles/paragraphs never hit the network twice concurrently.
		val newDeferred = CompletableDeferred<String>()
		val existing = inFlight.putIfAbsent(cacheKey, newDeferred)
		if (existing != null) {
			return@withContext runCatching { existing.await() }.getOrDefault(text)
		}
		try {
			val map = translateBatch(listOf(trimmed), sourceLang, target)
			val result = map[trimmed]?.ifBlank { text } ?: text
			newDeferred.complete(result)
			result
		} catch (t: Throwable) {
			newDeferred.complete(text)
			text
		} finally {
			inFlight.remove(cacheKey, newDeferred)
		}
	}

	suspend fun translateBatch(
		items: List<String>,
		sourceLang: String = "auto",
		target: TranslationLanguage = preferredLanguage,
	): Map<String, String> = withContext(Dispatchers.IO) {
		val out = LinkedHashMap<String, String>()
		val uncached = LinkedHashSet<String>()
		val activeProvider = provider
		for (raw in items) {
			val trimmed = raw.trim()
			if (trimmed.isEmpty()) continue
			val cacheKey = hashKey("${activeProvider.name}|${sourceLang}|${target.code}", trimmed)
			val cached = readCache(cacheKey)
			if (cached != null) {
				out[trimmed] = cached
			} else {
				uncached += trimmed
			}
		}
		if (uncached.isEmpty()) return@withContext out

		val pending = uncached.toList()
		val translatedList: List<String>? = when (activeProvider) {
			NovelTranslatorProvider.ML_KIT_OFFLINE -> pending.map { translateWithMlKitOnly(it, target) ?: it }
			NovelTranslatorProvider.GEMINI -> translateViaGemini(pending, target)
				?: translateViaClients5Batch(pending, sourceLang, target)
			NovelTranslatorProvider.DEEPSEEK -> translateViaOpenAiCompatible(
				endpoint = "https://api.deepseek.com/v1/chat/completions",
				model = customModelName.ifBlank { activeProvider.defaultModel },
				texts = pending,
				target = target,
			) ?: translateViaClients5Batch(pending, sourceLang, target)
			NovelTranslatorProvider.OPENAI -> translateViaOpenAiCompatible(
				endpoint = "https://api.openai.com/v1/chat/completions",
				model = customModelName.ifBlank { activeProvider.defaultModel },
				texts = pending,
				target = target,
			) ?: translateViaClients5Batch(pending, sourceLang, target)
			NovelTranslatorProvider.GROQ -> translateViaOpenAiCompatible(
				endpoint = "https://api.groq.com/openai/v1/chat/completions",
				model = customModelName.ifBlank { activeProvider.defaultModel },
				texts = pending,
				target = target,
			) ?: translateViaClients5Batch(pending, sourceLang, target)
			NovelTranslatorProvider.CUSTOM_OPENAI -> {
				val ep = customEndpointUrl.trim()
				if (ep.isNotEmpty()) {
					translateViaOpenAiCompatible(
						endpoint = if (ep.endsWith("/chat/completions")) ep else ep.trimEnd('/') + "/chat/completions",
						model = customModelName.ifBlank { "gpt-4o-mini" },
						texts = pending,
						target = target,
					)
				} else {
					null
				} ?: translateViaClients5Batch(pending, sourceLang, target)
			}
			NovelTranslatorProvider.GOOGLE_FREE -> translateViaClients5Batch(pending, sourceLang, target)
		}

		if (translatedList != null && translatedList.size == pending.size) {
			for (i in pending.indices) {
				val src = pending[i]
				val dst = translatedList[i].ifBlank { src }
				out[src] = dst
				if (dst != src) {
					writeCache(hashKey("${activeProvider.name}|${sourceLang}|${target.code}", src), dst)
				}
			}
			trimDiskCacheIfNeeded()
			return@withContext out
		}

		// Final fallback: ZeroConfigTranslator + ML Kit offline
		val fallbackMap = runCatching { zeroConfigTranslator.translateBatch(pending, sourceLang, target.code) }.getOrDefault(emptyMap())
		for (src in pending) {
			val v = fallbackMap[src]?.takeIf { it.isNotBlank() } ?: translateWithMlKitOnly(src, target) ?: src
			out[src] = v
			if (v.isNotBlank() && v != src) {
				writeCache(hashKey("${activeProvider.name}|${sourceLang}|${target.code}", src), v)
			}
		}
		trimDiskCacheIfNeeded()
		out
	}

	private suspend fun translateViaClients5Batch(
		texts: List<String>,
		sourceLang: String,
		target: TranslationLanguage,
	): List<String>? = withTimeoutOrNull(12_000L) {
		val sl = if (sourceLang.isBlank() || sourceLang == "und") "auto" else sourceLang
		val out = ArrayList<String>(texts.size)
		var start = 0
		while (start < texts.size) {
			var end = start
			var estLen = 96
			while (end < texts.size && (end - start) < 12) {
				val itemEst = texts[end].length * 3 + 4
				if (end > start && estLen + itemEst > 3_400) break
				estLen += itemEst
				end++
			}
			val chunk = texts.subList(start, end)
			val sb = StringBuilder("https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl=")
				.append(URLEncoder.encode(sl, "UTF-8"))
				.append("&tl=").append(URLEncoder.encode(target.code, "UTF-8"))
			chunk.forEach { sb.append("&q=").append(URLEncoder.encode(it, "UTF-8")) }
			val parsed = runCatching {
				httpClient.newCall(
					Request.Builder()
						.url(sb.toString())
						.header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
						.header("Accept", "application/json,text/plain,*/*")
						.get()
						.build(),
				).execute().use { resp ->
					if (!resp.isSuccessful) return@use null
					val arr = JSONArray(resp.body.string().trim())
					if (chunk.size == 1 && arr.length() == 1 && arr.optJSONArray(0) == null) {
						return@use listOf(arr.optString(0, "").trim())
					}
					if (arr.length() != chunk.size) return@use null
					List(chunk.size) { i ->
						val nested = arr.optJSONArray(i)
						(if (nested != null) nested.optString(0, "") else arr.optString(i, "")).trim()
					}
				}
			}.getOrNull() ?: return@withTimeoutOrNull null
			out += parsed
			start = end
		}
		out
	}

	private fun buildSystemPrompt(target: TranslationLanguage, count: Int): String {
		val glossaryRule = if (useCultivationGlossary) {
			" Preserve xianxia/cultivation terminology consistently (Dao, Qi, Spiritual Root, Golden Core, Nascent Soul, Tribulation, Sect, Senior/Junior Brother, Young Master, Dantian)."
		} else {
			""
		}
		return "You are a literary web-novel translator. Translate the JSON array of $count paragraphs into natural ${target.displayName} (${target.code}).$glossaryRule Return ONLY a valid JSON array of exactly $count translated strings with no commentary or markdown fences."
	}

	private suspend fun translateViaGemini(
		texts: List<String>,
		target: TranslationLanguage,
	): List<String>? {
		val key = apiKey
		if (key.isBlank()) return null
		val model = customModelName.ifBlank { NovelTranslatorProvider.GEMINI.defaultModel }
		return withTimeoutOrNull(22_000L) {
			val out = ArrayList<String>(texts.size)
			for (chunk in texts.chunked(18)) {
				val prompt = "${buildSystemPrompt(target, chunk.size)}\n${JSONArray(chunk)}"
				val body = JSONObject()
					.put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
					.toString()
				val res = runCatching {
					httpClient.newCall(
						Request.Builder()
							.url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$key")
							.post(body.toRequestBody(JSON_MEDIA))
							.build(),
					).execute().use { resp ->
						if (!resp.isSuccessful) return@use null
						val raw = JSONObject(resp.body.string())
							.optJSONArray("candidates")?.optJSONObject(0)
							?.optJSONObject("content")?.optJSONArray("parts")
							?.optJSONObject(0)?.optString("text").orEmpty()
						parseJsonStringArray(raw, chunk.size)
					}
				}.getOrNull() ?: return@withTimeoutOrNull null
				out += res
			}
			out
		}
	}

	private suspend fun translateViaOpenAiCompatible(
		endpoint: String,
		model: String,
		texts: List<String>,
		target: TranslationLanguage,
	): List<String>? {
		val key = apiKey
		if (key.isBlank() && !endpoint.startsWith("http://localhost") && !endpoint.startsWith("http://127.")) return null
		return withTimeoutOrNull(24_000L) {
			val out = ArrayList<String>(texts.size)
			for (chunk in texts.chunked(18)) {
				val body = JSONObject()
					.put("model", model)
					.put(
						"messages",
						JSONArray()
							.put(JSONObject().put("role", "system").put("content", buildSystemPrompt(target, chunk.size)))
							.put(JSONObject().put("role", "user").put("content", JSONArray(chunk).toString())),
					)
					.toString()
				val reqBuilder = Request.Builder()
					.url(endpoint)
					.post(body.toRequestBody(JSON_MEDIA))
				if (key.isNotBlank()) reqBuilder.header("Authorization", "Bearer $key")
				val res = runCatching {
					httpClient.newCall(reqBuilder.build()).execute().use { resp ->
						if (!resp.isSuccessful) return@use null
						val raw = JSONObject(resp.body.string())
							.optJSONArray("choices")?.optJSONObject(0)
							?.optJSONObject("message")?.optString("content").orEmpty()
						parseJsonStringArray(raw, chunk.size)
					}
				}.getOrNull() ?: return@withTimeoutOrNull null
				out += res
			}
			out
		}
	}

	private fun parseJsonStringArray(raw: String, expectedSize: Int): List<String>? = runCatching {
		val start = raw.indexOf('[')
		val end = raw.lastIndexOf(']')
		if (start < 0 || end <= start) return@runCatching null
		val arr = JSONArray(raw.substring(start, end + 1))
		if (arr.length() != expectedSize) return@runCatching null
		List(arr.length()) { arr.optString(it) }
	}.getOrNull()

	private fun readCache(cacheKey: String): String? {
		memoryCache[cacheKey]?.let { return it }
		val file = File(cacheDir, "$cacheKey.txt")
		if (!file.exists()) return null
		val disk = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
		if (!disk.isNullOrBlank()) {
			memoryCache[cacheKey] = disk
			return disk
		}
		return null
	}

	private fun writeCache(cacheKey: String, value: String) {
		if (value.isBlank()) return
		memoryCache[cacheKey] = value
		runCatching { File(cacheDir, "$cacheKey.txt").writeText(value, Charsets.UTF_8) }
	}

	private fun trimDiskCacheIfNeeded() {
		runCatching {
			val files = cacheDir.listFiles() ?: return
			if (files.size <= MAX_DISK_CACHE_FILES) return
			files.sortedBy { it.lastModified() }.take(files.size - MAX_DISK_CACHE_FILES).forEach { it.delete() }
		}
	}

	fun offlineModelsStorageBytes(): Long {
		val files = offlineModelsDir.listFiles() ?: return 0L
		return files.sumOf { if (it.isFile) it.length() else 0L }
	}

	fun listInstalledOfflineFiles(): List<File> =
		offlineModelsDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name }.orEmpty()

	fun deleteOfflineModelFile(fileName: String): Boolean {
		val f = File(offlineModelsDir, fileName)
		return f.exists() && f.delete()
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

	suspend fun deleteMlKitModel(target: TranslationLanguage = preferredLanguage): Result<Unit> =
		withContext(Dispatchers.IO) {
			runCatching {
				val manager = RemoteModelManager.getInstance()
				val tgtModel = TranslateRemoteModel.Builder(target.mlKitCode).build()
				suspendCancellableCoroutine<Unit> { cont ->
					manager.deleteDownloadedModel(tgtModel)
						.addOnSuccessListener { if (cont.isActive) cont.resume(Unit) }
						.addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
				}
			}
		}

	suspend fun translateChinese(
		text: String,
		target: TranslationLanguage = preferredLanguage,
		autoDownload: Boolean = false,
	): String = withContext(Dispatchers.IO) {
		val trimmed = text.trim()
		if (trimmed.isEmpty() || !containsCjk(trimmed)) return@withContext text
		val viaBatch = translateText(trimmed, "zh-CN", target)
		if (viaBatch != trimmed && viaBatch.isNotBlank()) return@withContext viaBatch
		if (autoDownload && !isModelDownloaded(target)) {
			ensureModelDownloaded(target).onFailure { return@withContext text }
		}
		translateWithMlKitOnly(trimmed, target) ?: text
	}

	private suspend fun translateWithMlKitOnly(
		trimmed: String,
		target: TranslationLanguage,
	): String? {
		val cacheKey = hashKey("mlkit|${target.code}", trimmed)
		readCache(cacheKey)?.let { return it }
		if (!isModelDownloaded(target)) return null
		val translator = translatorFor(target)
		val translated = runCatching {
			suspendCancellableCoroutine<String> { cont ->
				translator.translate(trimmed)
					.addOnSuccessListener { res -> if (cont.isActive) cont.resume(res) }
					.addOnFailureListener { err -> if (cont.isActive) cont.resumeWithException(err) }
			}
		}.getOrNull() ?: return null
		if (translated != trimmed && translated.isNotBlank()) {
			writeCache(cacheKey, translated)
			return translated
		}
		return null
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
		private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
		private const val MAX_DISK_CACHE_FILES = 4_000
		const val KEY_TARGET_LANG = "preferred_translation_lang"
		const val KEY_PROVIDER = "novel_translator_provider"
		const val KEY_API_KEY = "novel_translator_api_key"
		const val KEY_CUSTOM_ENDPOINT = "novel_translator_custom_endpoint"
		const val KEY_CUSTOM_MODEL = "novel_translator_custom_model"
		const val KEY_XIANXIA_GLOSSARY = "novel_translator_xianxia_glossary"
		const val KEY_READER_TRANSLATE_ENABLED = "novel_reader_translate_enabled"
		const val KEY_WIFI_ONLY = "translation_wifi_only"
		const val KEY_READER_MODE = "novel_translation_mode"
		const val KEY_ALWAYS_TRANSLATE_SOURCES = "always_translate_sources"
		private val CJK_REGEX = Regex("""[\u4e00-\u9fff]""")
	}
}

/**
 * Lightweight in-memory overlay used by catalog grids, series details, and chapter/episode lists
 * so auto-translation updates visible cards instantaneously without mutating Room/parser models.
 */
object TranslatedTextOverlay {
	private val map = ConcurrentHashMap<String, String>()
	private val enabledSources = ConcurrentHashMap.newKeySet<String>()

	fun putAll(entries: Map<String, String>) {
		for ((k, v) in entries) {
			if (k.isNotBlank() && v.isNotBlank() && v != k) {
				map[k.trim()] = v.trim()
			}
		}
	}

	fun setSourceEnabled(sourceKey: String, enabled: Boolean) {
		if (sourceKey.isBlank()) return
		if (enabled) enabledSources.add(sourceKey) else enabledSources.remove(sourceKey)
	}

	fun isSourceEnabled(sourceKey: String): Boolean = sourceKey in enabledSources

	fun resolve(original: String?, sourceKey: String? = null): String {
		if (original.isNullOrBlank()) return original.orEmpty()
		if (sourceKey != null && !enabledSources.contains(sourceKey)) return original
		return map[original.trim()] ?: original
	}
}
