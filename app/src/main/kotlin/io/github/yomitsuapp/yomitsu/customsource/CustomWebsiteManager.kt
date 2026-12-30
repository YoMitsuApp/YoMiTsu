package io.github.yomitsuapp.yomitsu.customsource

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.yomitsuapp.parsers.model.MediaDomain
import io.github.yomitsuapp.parsers.registry.ConfigurableSourceRegistryLoader
import io.github.yomitsuapp.parsers.registry.RemoteRegistryManifest
import io.github.yomitsuapp.parsers.universal.LegadoSourceRule
import io.github.yomitsuapp.parsers.universal.ProfileStage
import io.github.yomitsuapp.parsers.universal.UniversalNovelExtractorHolder
import io.github.yomitsuapp.parsers.universal.UniversalRuleStore
import io.github.yomitsuapp.parsers.universal.UniversalSiteProfiler
import io.github.yomitsuapp.parsers.universal.UniversalStreamSnifferHolder
import net.dankito.readability4j.Readability4J
import org.jsoup.nodes.Entities
import io.github.yomitsuapp.yomitsu.core.network.BaseHttpClient
import io.github.yomitsuapp.yomitsu.core.parser.bundle.ActiveParsers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

data class CustomWebsiteEntry(
	val id: String,
	val baseUrl: String,
	val displayName: String,
	val mediaDomain: MediaDomain,
	val panelId: String,
	val isNsfw: Boolean,
	val stage: ProfileStage,
	val statusText: String,
	val ruleJson: String? = null,
	val updatedAtMs: Long = System.currentTimeMillis(),
) {
	fun toLegadoRule(): LegadoSourceRule? = ruleJson?.let { raw ->
		runCatching {
			LegadoSourceRule.fromJson(
				JSONObject(raw),
				fallbackUrl = baseUrl,
				fallbackName = displayName,
				fallbackDomain = mediaDomain,
				isNsfw = isNsfw,
			)
		}.getOrNull()
	}

	fun toJson(): JSONObject = JSONObject()
		.put("id", id)
		.put("baseUrl", baseUrl)
		.put("displayName", displayName)
		.put("mediaDomain", mediaDomain.name)
		.put("panelId", panelId)
		.put("isNsfw", isNsfw)
		.put("stage", stage.name)
		.put("statusText", statusText)
		.put("updatedAtMs", updatedAtMs)
		.apply {
			if (!ruleJson.isNullOrBlank()) put("ruleJson", ruleJson)
		}

	companion object {
		fun fromJson(obj: JSONObject): CustomWebsiteEntry? {
			val url = obj.optString("baseUrl").trim()
			val id = obj.optString("id").trim()
			if (url.isEmpty() || id.isEmpty()) return null
			val domain = MediaDomain.entries.firstOrNull {
				it.name == obj.optString("mediaDomain").uppercase()
			} ?: MediaDomain.COMIC
			val stage = ProfileStage.entries.firstOrNull {
				it.name == obj.optString("stage").uppercase()
			} ?: ProfileStage.READY
			return CustomWebsiteEntry(
				id = id,
				baseUrl = url,
				displayName = obj.optString("displayName").ifBlank { id },
				mediaDomain = domain,
				panelId = obj.optString("panelId").ifBlank { domain.name.lowercase() },
				isNsfw = obj.optBoolean("isNsfw", false),
				stage = stage,
				statusText = obj.optString("statusText").ifBlank { "Ready" },
				ruleJson = obj.optString("ruleJson").takeIf { it.isNotBlank() },
				updatedAtMs = obj.optLong("updatedAtMs", 0L),
			)
		}
	}
}

/**
 * Manages user-added custom websites across all 6 panels (`Comic`, `Novel`, `One Novel`, `Anime`,
 * `Donghua`, `Drama`). Persists rules locally, runs **Bot 1 (`UniversalSiteProfiler`)** off the
 * main thread with bounded concurrency, and registers live parsers into [ConfigurableSourceRegistryLoader].
 */
@Singleton
class CustomWebsiteManager @Inject constructor(
	@ApplicationContext private val context: Context,
	@BaseHttpClient private val okHttpProvider: Provider<OkHttpClient>,
) {
	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
	private val storageFile: File by lazy { File(context.filesDir, "custom_websites.json") }
	private val _entries = MutableStateFlow<List<CustomWebsiteEntry>>(emptyList())
	val entries: StateFlow<List<CustomWebsiteEntry>> = _entries.asStateFlow()

	private val sniffer by lazy { HeadlessStreamSniffer(context) }

	@Volatile
	private var loaded = false

	fun ensureLoaded() {
		if (loaded) return
		synchronized(this) {
			if (loaded) return
			loaded = true
			UniversalStreamSnifferHolder.sniffer = { epUrl -> sniffer.sniffStreams(epUrl) }
			UniversalNovelExtractorHolder.extractor = { rawHtml, pageUrl ->
				val article = Readability4J(pageUrl, rawHtml).parse()
				val title = article.title?.trim().orEmpty()
				val content = article.contentWithUtf8Encoding?.trim().orEmpty()
				val textLen = article.textContent?.trim()?.length ?: 0
				if (textLen >= 120 && content.isNotBlank()) {
					if (title.isNotEmpty() && !content.contains("<h1", ignoreCase = true) && !content.contains("<h2", ignoreCase = true)) {
						"<h2>${Entities.escape(title)}</h2>\n$content"
					} else {
						content
					}
				} else {
					null
				}
			}
			val restored = loadFromDisk()
			_entries.value = restored
			syncToRegistry(restored)
		}
	}

	fun addAndProfile(
		rawUrl: String,
		mediaDomain: MediaDomain,
		panelId: String,
		displayName: String? = null,
		isNsfw: Boolean = false,
	): String? {
		ensureLoaded()
		val normalizedUrl = UniversalSiteProfiler.normalizeBaseUrl(rawUrl) ?: return null
		val host = normalizedUrl.removePrefix("https://").removePrefix("http://").substringBefore('/').lowercase()
		val safeName = displayName?.trim()?.takeIf { it.isNotEmpty() }
			?: host.removePrefix("www.").substringBefore('.').replaceFirstChar { it.uppercase() }
		val id = "CUSTOM_" + host.uppercase().replace(Regex("[^A-Z0-9]+"), "_").trim('_').take(48)
		val pending = CustomWebsiteEntry(
			id = id,
			baseUrl = normalizedUrl,
			displayName = safeName,
			mediaDomain = mediaDomain,
			panelId = panelId,
			isNsfw = isNsfw,
			stage = ProfileStage.PROFILING,
			statusText = "Analyzing site structure...",
		)
		upsertEntry(pending)
		runProfilerInBackground(pending)
		return id
	}

	fun reprofile(entryId: String) {
		ensureLoaded()
		val existing = _entries.value.firstOrNull { it.id == entryId } ?: return
		val updated = existing.copy(stage = ProfileStage.PROFILING, statusText = "Analyzing site structure...")
		upsertEntry(updated)
		runProfilerInBackground(updated)
	}

	fun updateSelectors(
		entryId: String,
		cardSelector: String,
		tocContainer: String,
		contentSelector: String,
	) {
		ensureLoaded()
		val existing = _entries.value.firstOrNull { it.id == entryId } ?: return
		val baseRule = existing.toLegadoRule() ?: LegadoSourceRule(
			id = existing.id,
			bookSourceUrl = existing.baseUrl,
			bookSourceName = existing.displayName,
			mediaDomain = existing.mediaDomain,
			isNsfw = existing.isNsfw,
		)
		val patched = baseRule.copy(
			ruleSearch = baseRule.ruleSearch.copy(itemList = cardSelector.trim().ifBlank { baseRule.ruleSearch.itemList }),
			ruleToc = baseRule.ruleToc.copy(container = tocContainer.trim().ifBlank { baseRule.ruleToc.container }),
			ruleContent = baseRule.ruleContent.copy(content = contentSelector.trim().ifBlank { baseRule.ruleContent.content }),
			confidence = maxOf(baseRule.confidence, 0.8f),
		)
		val updated = existing.copy(
			stage = ProfileStage.READY,
			statusText = "Ready (custom selectors)",
			ruleJson = patched.toJson().toString(),
			updatedAtMs = System.currentTimeMillis(),
		)
		upsertEntry(updated)
		syncToRegistry(_entries.value)
	}

	fun remove(entryId: String) {
		ensureLoaded()
		val next = _entries.value.filterNot { it.id == entryId }
		_entries.value = next
		UniversalRuleStore.remove(entryId)
		saveToDisk(next)
		syncToRegistry(next)
	}

	private fun runProfilerInBackground(entry: CustomWebsiteEntry) {
		scope.launch {
			val client = runCatching { okHttpProvider.get() }.getOrElse {
				OkHttpClient.Builder()
					.connectTimeout(10, TimeUnit.SECONDS)
					.readTimeout(15, TimeUnit.SECONDS)
					.build()
			}
			val profiler = UniversalSiteProfiler(httpClient = client)
			val result = profiler.profile(
				rawUrl = entry.baseUrl,
				mediaDomain = entry.mediaDomain,
				displayName = entry.displayName,
				isNsfw = entry.isNsfw,
				onStage = { stage, msg ->
					upsertEntry(
						entry.copy(
							stage = stage,
							statusText = msg,
							updatedAtMs = System.currentTimeMillis(),
						),
					)
				},
			)
			val finalEntry = entry.copy(
				stage = result.stage,
				statusText = result.message.ifBlank { if (result.stage == ProfileStage.READY) "Ready" else result.stage.name },
				ruleJson = result.rule?.toJson()?.toString() ?: entry.ruleJson,
				updatedAtMs = System.currentTimeMillis(),
			)
			upsertEntry(finalEntry)
			syncToRegistry(_entries.value)
		}
	}

	private fun upsertEntry(entry: CustomWebsiteEntry) {
		val current = _entries.value.toMutableList()
		val idx = current.indexOfFirst { it.id == entry.id }
		if (idx >= 0) current[idx] = entry else current.add(0, entry)
		_entries.value = current
		saveToDisk(current)
	}

	private fun syncToRegistry(list: List<CustomWebsiteEntry>) {
		val configs = list.mapNotNull { entry ->
			val rule = entry.toLegadoRule() ?: return@mapNotNull null
			UniversalRuleStore.put(rule)
			rule.toSiteConfig()
		}
		if (configs.isEmpty()) {
			ConfigurableSourceRegistryLoader.removeRepository(REPO_KEY)
		} else {
			ConfigurableSourceRegistryLoader.registerRepositoryManifest(
				REPO_KEY,
				RemoteRegistryManifest(version = 1, sources = configs),
			)
		}
		runCatching { ActiveParsers.notifyDynamicRegistryChanged() }
	}

	private fun loadFromDisk(): List<CustomWebsiteEntry> = runCatching {
		if (!storageFile.exists()) return@runCatching emptyList()
		val arr = JSONArray(storageFile.readText(Charsets.UTF_8))
		(0 until arr.length()).mapNotNull { i ->
			arr.optJSONObject(i)?.let(CustomWebsiteEntry::fromJson)
		}
	}.getOrDefault(emptyList())

	private fun saveToDisk(list: List<CustomWebsiteEntry>) {
		runCatching {
			storageFile.parentFile?.mkdirs()
			val arr = JSONArray()
			list.forEach { arr.put(it.toJson()) }
			storageFile.writeText(arr.toString(), Charsets.UTF_8)
		}
	}

	companion object {
		const val REPO_KEY = "__custom_websites__"
	}
}
