/*
 * Adapted in part from https://github.com/kiritsuguxs/yomotsu (Apache License 2.0).
 * See NOTICE in the repository root for attribution details.
 */
package io.github.yomitsuapp.yomitsu.reader.translate

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import io.github.yomitsuapp.parsers.model.MangaPage
import io.github.yomitsuapp.yomitsu.core.cache.SessionTempCacheManager
import io.github.yomitsuapp.yomitsu.reader.domain.ManhuarmStylePrefs
import kotlinx.coroutines.Dispatchers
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
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Multi-language Live Speech-Bubble OCR, Cleaning/Inpainting & Translation Manager.
 *
 * - Supports 45+ target languages via free Google Translate (`gtx` / `clients5`) with zero API keys,
 *   plus optional Gemini and Groq API backends configured in the Reader 🌐 sheet.
 * - Preserves `.live_tr_raw` backup of original downloaded images so toggling translation OFF or
 *   changing languages restores/re-renders cleanly without re-downloading.
 * - Strictly skips `MANHUARM` so Manhuarm's native DOM overlay & floating ⚙️ drawer remain untouched.
 */
@Singleton
class LiveBubbleTranslatorManager @Inject constructor(
	private val prefs: LiveBubblePrefs,
	private val sessionTempCache: SessionTempCacheManager,
) {
	private val compositeSemaphore = Semaphore(2)
	private val translationMemoryCache = LruCache<String, String>(1024)
	private val touchedFiles = ConcurrentHashMap.newKeySet<String>()
	private val activeJobsCount = java.util.concurrent.atomic.AtomicInteger(0)
	private val _isTranslating = kotlinx.coroutines.flow.MutableStateFlow(false)
	val isTranslating: kotlinx.coroutines.flow.StateFlow<Boolean> = _isTranslating

	val settingsFlow get() = prefs.settings

	fun isEnabled(): Boolean = prefs.settings.value.enabled

	fun clearCompositedCache() {
		touchedFiles.forEach { path ->
			val f = File(path)
			val raw = File(f.parentFile, "${f.name}.live_tr_raw")
			val marker = File(f.parentFile, "${f.name}.live_tr_done")
			if (raw.exists() && raw.length() > 0L) {
				runCatching { raw.copyTo(f, overwrite = true) }
			}
			runCatching { marker.delete() }
		}
		touchedFiles.clear()
	}

	suspend fun compositeIfNeeded(
		page: MangaPage,
		downloadedFile: File,
		okHttp: OkHttpClient,
		seriesKey: String = page.source.name,
	): Boolean = withContext(Dispatchers.IO) {
		val cfg = prefs.settings.value
		// Never interfere with Manhuarm's native DOM speech-bubble overlay & gear drawer.
		if (ManhuarmStylePrefs.isManhuarmSource(page.source.name)) return@withContext false

		val rawBackup = File(downloadedFile.parentFile, "${downloadedFile.name}.live_tr_raw")
		val marker = File(downloadedFile.parentFile, "${downloadedFile.name}.live_tr_done")

		if (!cfg.enabled) {
			if (rawBackup.exists() && rawBackup.length() > 0L && marker.exists()) {
				runCatching { rawBackup.copyTo(downloadedFile, overwrite = true) }
				runCatching { marker.delete() }
			}
			return@withContext false
		}

		val sig = cfg.signature()
		if (marker.exists() && runCatching { marker.readText().trim() == sig }.getOrDefault(false)) {
			return@withContext true
		}

		compositeSemaphore.withPermit {
			_isTranslating.value = activeJobsCount.incrementAndGet() > 0
			try {
				if (!rawBackup.exists() && downloadedFile.exists()) {
					runCatching { downloadedFile.copyTo(rawBackup, overwrite = true) }
				}
				val srcFile = if (rawBackup.exists() && rawBackup.length() > 0L) rawBackup else downloadedFile
				val decoded = BitmapFactory.decodeFile(srcFile.absolutePath) ?: return@withPermit false
				try {
					val regions = LiveBubbleRegionDetector.detectTextRegions(decoded, cfg.sourceLanguage)
					val withText = regions.filter { it.sourceText.isNotBlank() }
					if (withText.isEmpty()) {
						runCatching { marker.writeText(sig) }
						return@withPermit false
					}
					val glossary = prefs.loadGlossary(seriesKey)
					val translated = translateBatch(
						texts = withText.map { it.sourceText },
						target = cfg.targetLanguage,
						cfg = cfg,
						glossary = glossary,
						okHttp = okHttp,
					)
					val readyRegions = withText.mapIndexed { idx, r ->
						r.copy(translatedText = translated.getOrElse(idx) { r.sourceText })
					}
					val mutable = decoded.copy(Bitmap.Config.ARGB_8888, true)
					try {
						LiveBubbleCompositor.renderTranslations(
							bitmap = mutable,
							regions = readyRegions,
							fontScalePercent = cfg.fontScalePercent,
							autoCleanFill = cfg.autoCleanFill,
						)
						val tmp = File(downloadedFile.parentFile, "${downloadedFile.name}.live_tr.tmp")
						FileOutputStream(tmp).use { out -> mutable.compress(Bitmap.CompressFormat.PNG, 100, out) }
						if (tmp.length() > 0L) {
							tmp.renameTo(downloadedFile)
							runCatching { marker.writeText(sig) }
							touchedFiles += downloadedFile.absolutePath
							true
						} else {
							tmp.delete()
							false
						}
					} finally {
						mutable.recycle()
					}
				} finally {
					decoded.recycle()
				}
			} finally {
				_isTranslating.value = activeJobsCount.decrementAndGet() > 0
			}
		}
	}

	suspend fun translateBatch(
		texts: List<String>,
		target: BubbleTargetLanguage,
		cfg: LiveBubbleSettings = prefs.settings.value,
		glossary: Map<String, String> = emptyMap(),
		okHttp: OkHttpClient,
	): List<String> = withContext(Dispatchers.IO) {
		if (texts.isEmpty()) return@withContext emptyList()
		val results = MutableList(texts.size) { texts[it] }
		val uncachedIndices = ArrayList<Int>()
		for (i in texts.indices) {
			val src = applyGlossary(texts[i].trim(), glossary)
			val cacheKey = "${target.code}:${src.hashCode()}:${src.length}"
			val hit = translationMemoryCache.get(cacheKey)
				?: sessionTempCache.getBytes("tr_${cacheKey.hashCode()}.txt")?.toString(Charsets.UTF_8)
			if (hit != null) {
				results[i] = hit
			} else {
				uncachedIndices += i
			}
		}
		if (uncachedIndices.isEmpty()) return@withContext results

		val batchInputs = uncachedIndices.map { applyGlossary(texts[it].trim(), glossary) }
		val translatedBatch: List<String>? = when (cfg.engineMode) {
			LiveBubbleEngineMode.GEMINI -> translateViaGemini(batchInputs, target, cfg.geminiApiKey, okHttp)
				?: translateViaGoogleFree(batchInputs, cfg.sourceLanguage, target, okHttp)
			LiveBubbleEngineMode.GROQ -> translateViaGroq(batchInputs, target, cfg.groqApiKey, okHttp)
				?: translateViaGoogleFree(batchInputs, cfg.sourceLanguage, target, okHttp)
			LiveBubbleEngineMode.GOOGLE_FREE -> translateViaGoogleFree(batchInputs, cfg.sourceLanguage, target, okHttp)
			LiveBubbleEngineMode.AUTO -> {
				(if (cfg.geminiApiKey.isNotBlank()) translateViaGemini(batchInputs, target, cfg.geminiApiKey, okHttp) else null)
					?: (if (cfg.groqApiKey.isNotBlank()) translateViaGroq(batchInputs, target, cfg.groqApiKey, okHttp) else null)
					?: translateViaGoogleFree(batchInputs, cfg.sourceLanguage, target, okHttp)
			}
		}
		if (translatedBatch != null && translatedBatch.size == batchInputs.size) {
			for (j in uncachedIndices.indices) {
				val idx = uncachedIndices[j]
				val src = batchInputs[j]
				val out = translatedBatch[j].ifBlank { src }
				results[idx] = out
				val cacheKey = "${target.code}:${src.hashCode()}:${src.length}"
				translationMemoryCache.put(cacheKey, out)
				runCatching { sessionTempCache.putBytes("tr_${cacheKey.hashCode()}.txt", out.toByteArray(Charsets.UTF_8)) }
			}
		}
		results
	}

	private suspend fun translateViaGoogleFree(
		texts: List<String>,
		source: BubbleSourceLanguage,
		target: BubbleTargetLanguage,
		okHttp: OkHttpClient,
	): List<String>? = withTimeoutOrNull(10_000L) {
		// Ported from yomotsu GoogleClients5BatchTranslator (Apache-2.0): GET batch with repeated q=
		val unique = ArrayList<String>()
		val indexMap = LinkedHashMap<String, Int>()
		val textToUnique = IntArray(texts.size)
		for (i in texts.indices) {
			val s = texts[i].trim()
			val existing = indexMap[s]
			if (existing != null) {
				textToUnique[i] = existing
			} else {
				val u = unique.size
				indexMap[s] = u
				unique += s
				textToUnique[i] = u
			}
		}
		if (unique.isEmpty()) return@withTimeoutOrNull texts
		val translatedUnique = MutableList(unique.size) { unique[it] }

		var chunkStart = 0
		while (chunkStart < unique.size) {
			var chunkEnd = chunkStart
			var estLen = 96
			while (chunkEnd < unique.size && (chunkEnd - chunkStart) < 12) {
				val itemEst = unique[chunkEnd].length * 3 + 4
				if (chunkEnd > chunkStart && estLen + itemEst > 3_400) break
				estLen += itemEst
				chunkEnd++
			}
			val batch = unique.subList(chunkStart, chunkEnd)
			val sb = StringBuilder("https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl=")
				.append(URLEncoder.encode(source.googleCode, "UTF-8"))
				.append("&tl=").append(URLEncoder.encode(target.googleCode, "UTF-8"))
			for (item in batch) {
				sb.append("&q=").append(URLEncoder.encode(item, "UTF-8"))
			}
			val batchOut = runCatching {
				okHttp.newCall(
					Request.Builder()
						.url(sb.toString())
						.header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
						.header("Accept", "application/json,text/plain,*/*")
						.get()
						.build(),
				).execute().use { resp ->
					if (!resp.isSuccessful) return@use null
					parseClients5BatchJson(resp.body.string(), batch.size)
				}
			}.getOrNull()
			if (batchOut != null && batchOut.size == batch.size) {
				for (k in batch.indices) {
					translatedUnique[chunkStart + k] = batchOut[k].ifBlank { batch[k] }
				}
			} else {
				// Fallback to single gtx calls per line
				for (k in batch.indices) {
					val line = batch[k]
					val q = URLEncoder.encode(line, "UTF-8")
					val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=${source.googleCode}&tl=${target.googleCode}&dt=t&q=$q"
					val single = runCatching {
						okHttp.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
							if (!resp.isSuccessful) return@use null
							parseGoogleGtxResponse(resp.body.string())
						}
					}.getOrNull()
					translatedUnique[chunkStart + k] = single?.ifBlank { line } ?: line
				}
			}
			chunkStart = chunkEnd
		}
		List(texts.size) { translatedUnique[textToUnique[it]] }
	}

	private suspend fun translateViaGemini(
		texts: List<String>,
		target: BubbleTargetLanguage,
		apiKey: String,
		okHttp: OkHttpClient,
	): List<String>? {
		if (apiKey.isBlank()) return null
		return withTimeoutOrNull(12_000L) {
			runCatching {
				val prompt = "Translate each comic speech bubble line into ${target.displayName} (${target.code}). " +
					"Return ONLY a JSON array of strings with the exact same length (${texts.size}). Input:\n" +
					JSONArray(texts).toString()
				val bodyJson = JSONObject()
					.put(
						"contents",
						JSONArray().put(
							JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt))),
						),
					)
					.toString()
				val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=$apiKey"
				okHttp.newCall(
					Request.Builder()
						.url(url)
						.post(bodyJson.toRequestBody(JSON_MEDIA))
						.build(),
				).execute().use { resp ->
					if (!resp.isSuccessful) return@use null
					val raw = JSONObject(resp.body.string())
						.optJSONArray("candidates")?.optJSONObject(0)
						?.optJSONObject("content")?.optJSONArray("parts")
						?.optJSONObject(0)?.optString("text").orEmpty()
					parseJsonStringArray(raw, texts.size)
				}
			}.getOrNull()
		}
	}

	private suspend fun translateViaGroq(
		texts: List<String>,
		target: BubbleTargetLanguage,
		apiKey: String,
		okHttp: OkHttpClient,
	): List<String>? {
		if (apiKey.isBlank()) return null
		return withTimeoutOrNull(12_000L) {
			runCatching {
				val prompt = "Translate each comic speech bubble line into ${target.displayName} (${target.code}). " +
					"Return ONLY a JSON array of strings with exact length ${texts.size}:\n" +
					JSONArray(texts).toString()
				val bodyJson = JSONObject()
					.put("model", "llama-3.3-70b-versatile")
					.put(
						"messages",
						JSONArray().put(JSONObject().put("role", "user").put("content", prompt)),
					)
					.toString()
				okHttp.newCall(
					Request.Builder()
						.url("https://api.groq.com/openai/v1/chat/completions")
						.header("Authorization", "Bearer $apiKey")
						.post(bodyJson.toRequestBody(JSON_MEDIA))
						.build(),
				).execute().use { resp ->
					if (!resp.isSuccessful) return@use null
					val raw = JSONObject(resp.body.string())
						.optJSONArray("choices")?.optJSONObject(0)
						?.optJSONObject("message")?.optString("content").orEmpty()
					parseJsonStringArray(raw, texts.size)
				}
			}.getOrNull()
		}
	}

	companion object {
		private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

		fun applyGlossary(text: String, glossary: Map<String, String>): String {
			if (glossary.isEmpty()) return text
			var out = text
			for ((src, dst) in glossary) {
				if (src.isNotBlank() && dst.isNotBlank()) {
					out = out.replace(src, dst, ignoreCase = false)
				}
			}
			return out
		}

		fun parseGoogleGtxResponse(rawJson: String): String? = runCatching {
			val outer = JSONArray(rawJson)
			val segments = outer.optJSONArray(0) ?: return@runCatching null
			val sb = StringBuilder()
			for (i in 0 until segments.length()) {
				val seg = segments.optJSONArray(i)?.optString(0).orEmpty()
				sb.append(seg)
			}
			sb.toString().trim().takeIf { it.isNotEmpty() }
		}.getOrNull()

		fun parseClients5BatchJson(body: String, expectedCount: Int): List<String>? = runCatching {
			val arr = JSONArray(body.trim())
			if (expectedCount == 1 && arr.length() == 1 && arr.optJSONArray(0) == null) {
				return@runCatching listOf(arr.optString(0, "").trim())
			}
			if (arr.length() != expectedCount) return@runCatching null
			List(expectedCount) { i ->
				val nested = arr.optJSONArray(i)
				(if (nested != null) nested.optString(0, "") else arr.optString(i, "")).trim()
			}
		}.getOrNull()

		fun parseJsonStringArray(raw: String, expectedSize: Int): List<String>? = runCatching {
			val start = raw.indexOf('[')
			val end = raw.lastIndexOf(']')
			if (start < 0 || end <= start) return@runCatching null
			val arr = JSONArray(raw.substring(start, end + 1))
			if (arr.length() != expectedSize) return@runCatching null
			List(arr.length()) { idx -> arr.optString(idx) }
		}.getOrNull()
	}
}
