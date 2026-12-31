package io.github.yomitsuapp.desktop.parsers

import io.github.yomitsuapp.desktop.model.DesktopPaths
import io.github.yomitsuapp.parsers.model.MediaDomain
import io.github.yomitsuapp.parsers.registry.ConfigurableSourceRegistryLoader
import io.github.yomitsuapp.parsers.registry.RemoteRegistryManifest
import io.github.yomitsuapp.parsers.universal.LegadoSourceRule
import io.github.yomitsuapp.parsers.universal.ProfileStage
import io.github.yomitsuapp.parsers.universal.UniversalNovelExtractorHolder
import io.github.yomitsuapp.parsers.universal.UniversalRuleStore
import io.github.yomitsuapp.parsers.universal.UniversalSiteProfiler
import net.dankito.readability4j.Readability4J
import org.jsoup.nodes.Entities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class DesktopCustomWebsiteEntry(
	val id: String,
	val baseUrl: String,
	val displayName: String,
	val mediaDomain: MediaDomain,
	val worldId: String,
	val isNsfw: Boolean,
	val stage: ProfileStage,
	val statusText: String,
	val ruleJson: String? = null,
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
		.put("worldId", worldId)
		.put("isNsfw", isNsfw)
		.put("stage", stage.name)
		.put("statusText", statusText)
		.apply { if (!ruleJson.isNullOrBlank()) put("ruleJson", ruleJson) }

	companion object {
		fun fromJson(obj: JSONObject): DesktopCustomWebsiteEntry? {
			val url = obj.optString("baseUrl").trim()
			val id = obj.optString("id").trim()
			if (url.isEmpty() || id.isEmpty()) return null
			val domain = MediaDomain.entries.firstOrNull { it.name == obj.optString("mediaDomain").uppercase() } ?: MediaDomain.COMIC
			val stage = ProfileStage.entries.firstOrNull { it.name == obj.optString("stage").uppercase() } ?: ProfileStage.READY
			return DesktopCustomWebsiteEntry(
				id = id,
				baseUrl = url,
				displayName = obj.optString("displayName").ifBlank { id },
				mediaDomain = domain,
				worldId = obj.optString("worldId").ifBlank { domain.name.lowercase() },
				isNsfw = obj.optBoolean("isNsfw", false),
				stage = stage,
				statusText = obj.optString("statusText").ifBlank { "Ready" },
				ruleJson = obj.optString("ruleJson").takeIf { it.isNotBlank() },
			)
		}
	}
}

class DesktopCustomWebsiteManager(
	private val storageFile: File = File(DesktopPaths.dataDir, "custom_websites.json"),
	private val onRegistryChanged: () -> Unit = {},
) {
	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
	private val _entries = MutableStateFlow<List<DesktopCustomWebsiteEntry>>(emptyList())
	val entries: StateFlow<List<DesktopCustomWebsiteEntry>> = _entries.asStateFlow()

	@Volatile
	private var loaded = false

	fun ensureLoaded() {
		if (loaded) return
		synchronized(this) {
			if (loaded) return
			loaded = true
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
		worldId: String,
		displayName: String? = null,
		isNsfw: Boolean = false,
	): String? {
		val normalizedUrl = UniversalSiteProfiler.normalizeBaseUrl(rawUrl) ?: return null
		val host = normalizedUrl.removePrefix("https://").removePrefix("http://").substringBefore('/').lowercase()
		val safeName = displayName?.trim()?.takeIf { it.isNotEmpty() }
			?: host.removePrefix("www.").substringBefore('.').replaceFirstChar { it.uppercase() }
		val id = "CUSTOM_" + host.uppercase().replace(Regex("[^A-Z0-9]+"), "_").trim('_').take(48)
		val pending = DesktopCustomWebsiteEntry(
			id = id,
			baseUrl = normalizedUrl,
			displayName = safeName,
			mediaDomain = mediaDomain,
			worldId = worldId,
			isNsfw = isNsfw,
			stage = ProfileStage.PROFILING,
			statusText = "Analyzing site structure...",
		)
		scope.launch {
			ensureLoaded()
			upsert(pending)
			runProfilerSuspend(pending)
		}
		return id
	}

	fun reprofile(entryId: String) {
		scope.launch {
			ensureLoaded()
			val existing = _entries.value.firstOrNull { it.id == entryId } ?: return@launch
			val pending = existing.copy(stage = ProfileStage.PROFILING, statusText = "Analyzing site structure...")
			upsert(pending)
			runProfilerSuspend(pending)
		}
	}

	fun updateSelectors(entryId: String, cardSelector: String, tocContainer: String, contentSelector: String) {
		scope.launch {
			ensureLoaded()
			val existing = _entries.value.firstOrNull { it.id == entryId } ?: return@launch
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
			upsert(existing.copy(stage = ProfileStage.READY, statusText = "Ready (custom selectors)", ruleJson = patched.toJson().toString()))
			syncToRegistry(_entries.value)
		}
	}

	fun remove(entryId: String) {
		scope.launch {
			ensureLoaded()
			val next = _entries.value.filterNot { it.id == entryId }
			_entries.value = next
			UniversalRuleStore.remove(entryId)
			saveToDisk(next)
			syncToRegistry(next)
		}
	}

	private suspend fun runProfilerSuspend(entry: DesktopCustomWebsiteEntry) {
		val profiler = UniversalSiteProfiler(httpClient = DesktopParserBridge.httpClient)
		val result = runCatching {
			profiler.profile(
				rawUrl = entry.baseUrl,
				mediaDomain = entry.mediaDomain,
				displayName = entry.displayName,
				isNsfw = entry.isNsfw,
				onStage = { stage, msg -> upsert(entry.copy(stage = stage, statusText = msg)) },
			)
		}.getOrElse { err ->
			upsert(entry.copy(stage = ProfileStage.FAILED, statusText = err.message ?: "Site analysis failed."))
			return
		}
		upsert(
			entry.copy(
				stage = result.stage,
				statusText = result.message.ifBlank { if (result.stage == ProfileStage.READY) "Ready" else result.stage.name },
				ruleJson = result.rule?.toJson()?.toString() ?: entry.ruleJson,
			),
		)
		syncToRegistry(_entries.value)
	}

	private fun upsert(entry: DesktopCustomWebsiteEntry) {
		val list = _entries.value.toMutableList()
		val idx = list.indexOfFirst { it.id == entry.id }
		if (idx >= 0) list[idx] = entry else list.add(0, entry)
		_entries.value = list
		saveToDisk(list)
	}

	private fun syncToRegistry(list: List<DesktopCustomWebsiteEntry>) {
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
		onRegistryChanged()
	}

	private fun loadFromDisk(): List<DesktopCustomWebsiteEntry> = runCatching {
		if (!storageFile.exists()) return@runCatching emptyList()
		val arr = JSONArray(storageFile.readText(Charsets.UTF_8))
		(0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(DesktopCustomWebsiteEntry::fromJson) }
	}.getOrDefault(emptyList())

	private fun saveToDisk(list: List<DesktopCustomWebsiteEntry>) {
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
