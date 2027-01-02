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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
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
	GOOGLE_FREE("Google Translate (Free - Instant)", "clients5-dict-chrome-ex"),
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
	private val chapterCacheDir = File(context.cacheDir, "novel_chapter_translations").apply { mkdirs() }
	private val offlineModelsDir = File(context.filesDir, "offline_translation_models").apply { mkdirs() }
	private val memoryCache = ConcurrentHashMap<String, String>()
	private val inFlight = ConcurrentHashMap<String, CompletableDeferred<String>>()
	private val translators = ConcurrentHashMap<String, Translator>()
	private val sessionDismissedBanners = ConcurrentHashMap.newKeySet<String>()
	private val httpClient: OkHttpClient by lazy {
		OkHttpClient.Builder()
			.connectTimeout(6, TimeUnit.SECONDS)
			.readTimeout(8, TimeUnit.SECONDS)
			.writeTimeout(6, TimeUnit.SECONDS)
			.retryOnConnectionFailure(true)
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
				?: translateViaFreeGoogleParallel(pending, sourceLang, target)
			NovelTranslatorProvider.DEEPSEEK -> translateViaOpenAiCompatible(
				endpoint = "https://api.deepseek.com/v1/chat/completions",
				model = customModelName.ifBlank { activeProvider.defaultModel },
				texts = pending,
				target = target,
			) ?: translateViaFreeGoogleParallel(pending, sourceLang, target)
			NovelTranslatorProvider.OPENAI -> translateViaOpenAiCompatible(
				endpoint = "https://api.openai.com/v1/chat/completions",
				model = customModelName.ifBlank { activeProvider.defaultModel },
				texts = pending,
				target = target,
			) ?: translateViaFreeGoogleParallel(pending, sourceLang, target)
			NovelTranslatorProvider.GROQ -> translateViaOpenAiCompatible(
				endpoint = "https://api.groq.com/openai/v1/chat/completions",
				model = customModelName.ifBlank { activeProvider.defaultModel },
				texts = pending,
				target = target,
			) ?: translateViaFreeGoogleParallel(pending, sourceLang, target)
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
				} ?: translateViaFreeGoogleParallel(pending, sourceLang, target)
			}
			NovelTranslatorProvider.GOOGLE_FREE -> translateViaFreeGoogleParallel(pending, sourceLang, target)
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

		// Never invoke ML Kit offline pack checks when GOOGLE_FREE is selected.
		if (activeProvider == NovelTranslatorProvider.GOOGLE_FREE) {
			val fallbackMap = runCatching {
				// Use pure HTTP retry directly instead of ZeroConfigTranslator's ML Kit fallback
				translateChunkWithFailover(pending, sourceLang, target)
			}.getOrNull()
			for (i in pending.indices) {
				val src = pending[i]
				val v = fallbackMap?.getOrNull(i)?.takeIf { it.isNotBlank() } ?: src
				out[src] = v
				if (v != src) {
					writeCache(hashKey("${activeProvider.name}|${sourceLang}|${target.code}", src), v)
				}
			}
			trimDiskCacheIfNeeded()
			return@withContext out
		}

		// Fallback for non-GOOGLE_FREE providers
		val fallbackMap = runCatching { zeroConfigTranslator.translateBatch(pending, sourceLang, target.code) }.getOrDefault(emptyMap())
		for (src in pending) {
			val v = fallbackMap[src]?.takeIf { it.isNotBlank() } ?: src
			out[src] = v
			if (v.isNotBlank() && v != src) {
				writeCache(hashKey("${activeProvider.name}|${sourceLang}|${target.code}", src), v)
			}
		}
		trimDiskCacheIfNeeded()
		out
	}

	/**
	 * Progressive chapter translation pipeline:
	 * 1. Instant `0ms` hit from chapter-level JSON cache keyed by `(chapterUrl, targetLang, provider)`.
	 * 2. Translates visible/priority paragraphs FIRST (`< 800ms`) and emits immediately via [onBatchReady].
	 * 3. Streams remaining ~1,800-character chunks in parallel (`Semaphore(4)`) across failover endpoints.
	 * 4. Never touches ML Kit / offline model downloads when `GOOGLE_FREE` is active.
	 */
	suspend fun translateProgressive(
		items: List<String>,
		sourceLang: String = "auto",
		target: TranslationLanguage = preferredLanguage,
		chapterUrl: String = "",
		visibleStartIndex: Int = 0,
		priorityCount: Int = 12,
		onBatchReady: suspend (Map<String, String>) -> Unit,
	): Map<String, String> = withContext(Dispatchers.IO) {
		val activeProvider = provider
		val cleaned = items.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
		if (cleaned.isEmpty()) return@withContext emptyMap()

		val result = ConcurrentHashMap<String, String>()
		val chapterKey = if (chapterUrl.isNotBlank()) {
			hashKey("chapter|${activeProvider.name}|${target.code}", chapterUrl)
		} else {
			""
		}
		if (chapterKey.isNotEmpty()) {
			val cachedChapter = readChapterCache(chapterKey)
			if (cachedChapter != null && cachedChapter.isNotEmpty()) {
				result.putAll(cachedChapter)
				withContext(Dispatchers.Main) { onBatchReady(cachedChapter) }
				if (cleaned.all { result.containsKey(it) }) {
					return@withContext LinkedHashMap(result)
				}
			}
		}

		// Immediately emit per-paragraph cache hits
		val immediateHits = LinkedHashMap<String, String>()
		val uncached = ArrayList<String>(cleaned.size)
		for (s in cleaned) {
			if (result.containsKey(s)) continue
			val cached = readCache(hashKey("${activeProvider.name}|${sourceLang}|${target.code}", s))
			if (cached != null) {
				result[s] = cached
				immediateHits[s] = cached
			} else {
				uncached += s
			}
		}
		if (immediateHits.isNotEmpty()) {
			withContext(Dispatchers.Main) { onBatchReady(immediateHits) }
		}
		if (uncached.isEmpty()) {
			if (chapterKey.isNotEmpty()) writeChapterCache(chapterKey, result)
			return@withContext LinkedHashMap(result)
		}

		// Order uncached paragraphs so currently visible viewport items come first (subtitle at index 0 stays first too).
		val safeStart = visibleStartIndex.coerceIn(0, (uncached.size - 1).coerceAtLeast(0))
		val priorityEnd = (safeStart + priorityCount).coerceAtMost(uncached.size)
		val priority = ArrayList<String>(priorityCount + 1)
		if (safeStart > 0 && uncached.isNotEmpty()) priority += uncached[0]
		for (i in safeStart until priorityEnd) {
			val s = uncached[i]
			if (s !in priority) priority += s
		}
		val rest = uncached.filterNot { it in priority }

		suspend fun processChunkAndEmit(chunk: List<String>) {
			if (chunk.isEmpty()) return
			val translated = translateBatchForActiveProvider(chunk, sourceLang, target, activeProvider)
			if (translated.isNullOrEmpty() || translated.size != chunk.size) return
			val delta = LinkedHashMap<String, String>(chunk.size)
			for (i in chunk.indices) {
				val src = chunk[i]
				val dst = translated[i].ifBlank { src }
				if (dst != src) {
					result[src] = dst
					delta[src] = dst
					writeCache(hashKey("${activeProvider.name}|${sourceLang}|${target.code}", src), dst)
				}
			}
			if (delta.isNotEmpty()) {
				withContext(Dispatchers.Main) { onBatchReady(delta) }
			}
		}

		// 1. Priority visible chunk FIRST for fast first paint (< 800ms)
		for (chunk in chunkParagraphs(priority, maxChars = 1_600, maxItems = 12)) {
			processChunkAndEmit(chunk)
		}

		// 2. Remaining chunks in parallel with Semaphore(4)
		val remainingChunks = chunkParagraphs(rest, maxChars = 1_800, maxItems = 14)
		if (remainingChunks.isNotEmpty()) {
			val sem = Semaphore(4)
			coroutineScope {
				remainingChunks.map { chunk ->
					async(Dispatchers.IO) {
						sem.withPermit { processChunkAndEmit(chunk) }
					}
				}.awaitAll()
			}
		}

		if (chapterKey.isNotEmpty() && result.isNotEmpty()) {
			writeChapterCache(chapterKey, result)
		}
		trimDiskCacheIfNeeded()
		LinkedHashMap(result)
	}

	private suspend fun translateBatchForActiveProvider(
		chunk: List<String>,
		sourceLang: String,
		target: TranslationLanguage,
		activeProvider: NovelTranslatorProvider,
	): List<String>? = when (activeProvider) {
		NovelTranslatorProvider.ML_KIT_OFFLINE -> chunk.map { translateWithMlKitOnly(it, target) ?: it }
		NovelTranslatorProvider.GEMINI -> translateViaGemini(chunk, target)
			?: translateChunkWithFailover(chunk, sourceLang, target)
		NovelTranslatorProvider.DEEPSEEK -> translateViaOpenAiCompatible(
			endpoint = "https://api.deepseek.com/v1/chat/completions",
			model = customModelName.ifBlank { activeProvider.defaultModel },
			texts = chunk,
			target = target,
		) ?: translateChunkWithFailover(chunk, sourceLang, target)
		NovelTranslatorProvider.OPENAI -> translateViaOpenAiCompatible(
			endpoint = "https://api.openai.com/v1/chat/completions",
			model = customModelName.ifBlank { activeProvider.defaultModel },
			texts = chunk,
			target = target,
		) ?: translateChunkWithFailover(chunk, sourceLang, target)
		NovelTranslatorProvider.GROQ -> translateViaOpenAiCompatible(
			endpoint = "https://api.groq.com/openai/v1/chat/completions",
			model = customModelName.ifBlank { activeProvider.defaultModel },
			texts = chunk,
			target = target,
		) ?: translateChunkWithFailover(chunk, sourceLang, target)
		NovelTranslatorProvider.CUSTOM_OPENAI -> {
			val ep = customEndpointUrl.trim()
			if (ep.isNotEmpty()) {
				translateViaOpenAiCompatible(
					endpoint = if (ep.endsWith("/chat/completions")) ep else ep.trimEnd('/') + "/chat/completions",
					model = customModelName.ifBlank { "gpt-4o-mini" },
					texts = chunk,
					target = target,
				)
			} else {
				null
			} ?: translateChunkWithFailover(chunk, sourceLang, target)
		}
		NovelTranslatorProvider.GOOGLE_FREE -> translateChunkWithFailover(chunk, sourceLang, target)
	}

	private fun chunkParagraphs(
		texts: List<String>,
		maxChars: Int = 1_800,
		maxItems: Int = 14,
	): List<List<String>> {
		if (texts.isEmpty()) return emptyList()
		val chunks = ArrayList<List<String>>()
		var start = 0
		while (start < texts.size) {
			var end = start
			var totalChars = 0
			while (end < texts.size && (end - start) < maxItems) {
				val len = texts[end].length
				if (end > start && totalChars + len > maxChars) break
				totalChars += len
				end++
			}
			chunks += texts.subList(start, end)
			start = end
		}
		return chunks
	}

	private suspend fun translateViaFreeGoogleParallel(
		texts: List<String>,
		sourceLang: String,
		target: TranslationLanguage,
	): List<String>? {
		val chunks = chunkParagraphs(texts, maxChars = 1_800, maxItems = 14)
		val sem = Semaphore(4)
		val results = coroutineScope {
			chunks.map { chunk ->
				async(Dispatchers.IO) {
					sem.withPermit { translateChunkWithFailover(chunk, sourceLang, target) }
				}
			}.awaitAll()
		}
		val merged = ArrayList<String>(texts.size)
		for (i in chunks.indices) {
			val chunk = chunks[i]
			val res = results[i]
			if (res != null && res.size == chunk.size) {
				merged += res
			} else {
				merged += chunk
			}
		}
		return merged
	}

	/**
	 * Resilient multi-endpoint free Google Translate failover:
	 * 1. `clients5.google.com/translate_a/t?client=dict-chrome-ex` (exact 1:1 JSON array, fastest & lowest 429 rate)
	 * 2. `translate.googleapis.com/translate_a/single?client=gtx` (numbered XML-safe paragraph markers)
	 * 3. `translate.google.com/m` (mobile HTML fallback)
	 * Retries HTTP 429 / 5xx with brief exponential backoff (`200ms`, `500ms`).
	 */
	private suspend fun translateChunkWithFailover(
		chunk: List<String>,
		sourceLang: String,
		target: TranslationLanguage,
	): List<String>? {
		val sl = if (sourceLang.isBlank() || sourceLang == "und") "auto" else sourceLang
		for (attempt in 0..1) {
			translateViaClients5Chunk(chunk, sl, target)?.let { return it }
			if (attempt == 0) delay(200L)
		}
		translateViaGtxChunk(chunk, sl, target)?.let { return it }
		return translateViaGoogleMobileFallback(chunk, sl, target)
	}

	private fun translateViaClients5Chunk(
		chunk: List<String>,
		sl: String,
		target: TranslationLanguage,
	): List<String>? {
		val sb = StringBuilder("https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl=")
			.append(URLEncoder.encode(sl, "UTF-8"))
			.append("&tl=").append(URLEncoder.encode(target.code, "UTF-8"))
		chunk.forEach { sb.append("&q=").append(URLEncoder.encode(it, "UTF-8")) }
		return runCatching {
			httpClient.newCall(
				Request.Builder()
					.url(sb.toString())
					.header("User-Agent", BROWSER_UA)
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
		}.getOrNull()
	}

	private fun translateViaGtxChunk(
		chunk: List<String>,
		sl: String,
		target: TranslationLanguage,
	): List<String>? {
		val joined = chunk.mapIndexed { idx, s -> "<p id=\"$idx\">$s</p>" }.joinToString("\n")
		val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=" +
			URLEncoder.encode(sl, "UTF-8") +
			"&tl=" + URLEncoder.encode(target.code, "UTF-8") +
			"&dt=t&q=" + URLEncoder.encode(joined, "UTF-8")
		return runCatching {
			httpClient.newCall(
				Request.Builder()
					.url(url)
					.header("User-Agent", BROWSER_UA)
					.header("Accept", "application/json,*/*")
					.get()
					.build(),
			).execute().use { resp ->
				if (!resp.isSuccessful) return@use null
				val root = JSONArray(resp.body.string())
				val segs = root.optJSONArray(0) ?: return@use null
				val full = buildString {
					for (i in 0 until segs.length()) {
						append(segs.optJSONArray(i)?.optString(0, "").orEmpty())
					}
				}
				val parsed = ArrayList<String>(chunk.size)
				for (idx in chunk.indices) {
					val m = Regex("""<\s*p[^>]*id\s*=\s*["']?$idx["']?[^>]*>(.*?)</\s*p\s*>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
						.find(full) ?: return@use null
					parsed += m.groupValues[1].trim()
				}
				parsed
			}
		}.getOrNull()
	}

	private fun translateViaGoogleMobileFallback(
		chunk: List<String>,
		sl: String,
		target: TranslationLanguage,
	): List<String>? {
		val out = ArrayList<String>(chunk.size)
		for (item in chunk) {
			val url = "https://translate.google.com/m?sl=" +
				URLEncoder.encode(sl, "UTF-8") +
				"&tl=" + URLEncoder.encode(target.code, "UTF-8") +
				"&q=" + URLEncoder.encode(item, "UTF-8")
			val tr = runCatching {
				httpClient.newCall(
					Request.Builder()
						.url(url)
						.header("User-Agent", BROWSER_UA)
						.header("Accept", "text/html,*/*")
						.get()
						.build(),
				).execute().use { resp ->
					if (!resp.isSuccessful) return@use null
					val html = resp.body.string()
					val raw = MOBILE_RESULT_REGEX.find(html)?.groupValues?.getOrNull(1) ?: return@use null
					org.jsoup.parser.Parser.unescapeEntities(raw, false).trim()
				}
			}.getOrNull() ?: return null
			out += tr
		}
		return out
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

	private fun readChapterCache(chapterKey: String): Map<String, String>? {
		val file = File(chapterCacheDir, "$chapterKey.json")
		if (!file.exists()) return null
		return runCatching {
			val obj = JSONObject(file.readText(Charsets.UTF_8))
			val out = LinkedHashMap<String, String>(obj.length())
			val it = obj.keys()
			while (it.hasNext()) {
				val k = it.next()
				val v = obj.optString(k)
				if (v.isNotBlank()) out[k] = v
			}
			out
		}.getOrNull()
	}

	private fun writeChapterCache(chapterKey: String, map: Map<String, String>) {
		if (map.isEmpty()) return
		runCatching {
			val obj = JSONObject()
			map.forEach { (k, v) -> if (k.isNotBlank() && v.isNotBlank()) obj.put(k, v) }
			File(chapterCacheDir, "$chapterKey.json").writeText(obj.toString(), Charsets.UTF_8)
			val files = chapterCacheDir.listFiles() ?: return@runCatching
			if (files.size > MAX_CHAPTER_CACHE_FILES) {
				files.sortedBy { it.lastModified() }.take(files.size - MAX_CHAPTER_CACHE_FILES).forEach { it.delete() }
			}
		}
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
		private const val MAX_CHAPTER_CACHE_FILES = 250
		private const val BROWSER_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
		private val MOBILE_RESULT_REGEX = Regex("""class=["']result-container["'][^>]*>(.*?)</div>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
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
