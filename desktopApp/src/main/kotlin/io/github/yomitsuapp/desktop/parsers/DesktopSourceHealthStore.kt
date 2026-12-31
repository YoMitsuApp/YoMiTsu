package io.github.yomitsuapp.desktop.parsers

import io.github.yomitsuapp.desktop.model.DesktopPaths
import io.github.yomitsuapp.parsers.health.SourceHealthCheckBot
import io.github.yomitsuapp.parsers.health.SourceHealthRecord
import io.github.yomitsuapp.parsers.health.SourceHealthStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Permanent persistent Desktop store (`~/.config/YoMiTsu/source_health_registry.json`) for
 * global 24-hour `FIRE` / `DARK_FIRE` badges. Offline startup never clears persisted badges.
 */
object DesktopSourceHealthStore {

	private const val SYNC_INTERVAL_MS = 24L * 60L * 60L * 1000L
	private val REMOTE_URLS = listOf(
		"https://yomitsuapp.github.io/YoMiTsu/registry/source_health.json",
		"https://raw.githubusercontent.com/YoMitsuApp/YoMiTsu/main/registry/source_health.json",
	)

	private val storageFile: File get() = File(DesktopPaths.dataDir, "source_health_registry.json")
	private val metaFile: File get() = File(DesktopPaths.dataDir, "source_health_meta.json")
	private val http by lazy {
		OkHttpClient.Builder()
			.connectTimeout(8, TimeUnit.SECONDS)
			.readTimeout(12, TimeUnit.SECONDS)
			.build()
	}

	private val _statuses = MutableStateFlow<Map<String, SourceHealthStatus>>(emptyMap())
	val statuses: StateFlow<Map<String, SourceHealthStatus>> = _statuses.asStateFlow()

	@Volatile
	private var loaded = false

	fun ensureLoaded() {
		if (loaded) return
		synchronized(this) {
			if (loaded) return
			loaded = true
			_statuses.value = loadFromDisk().mapValues { it.value.status }
		}
	}

	fun statusOf(sourceId: String): SourceHealthStatus? {
		ensureLoaded()
		return _statuses.value[sourceId.uppercase()]
	}

	fun sortRank(sourceId: String): Int = when (statusOf(sourceId)) {
		SourceHealthStatus.FIRE -> 0
		null -> 1
		SourceHealthStatus.DARK_FIRE -> 2
	}

	suspend fun syncRemoteManifest(force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
		ensureLoaded()
		val lastMs = runCatching {
			if (metaFile.exists()) JSONObject(metaFile.readText()).optLong("lastSyncMs", 0L) else 0L
		}.getOrDefault(0L)
		val now = System.currentTimeMillis()
		if (!force && lastMs > 0L && (now - lastMs) < SYNC_INTERVAL_MS && _statuses.value.isNotEmpty()) {
			return@withContext false
		}
		var body: String? = null
		for (url in REMOTE_URLS) {
			body = runCatching {
				http.newCall(Request.Builder().url(url).get().build()).execute().use { r ->
					if (r.isSuccessful) r.body.string() else null
				}
			}.getOrNull()
			if (!body.isNullOrBlank()) break
		}
		if (body.isNullOrBlank()) return@withContext false
		val parsed = parseManifest(body)
		if (parsed.isEmpty()) return@withContext false
		synchronized(this@DesktopSourceHealthStore) {
			val merged = LinkedHashMap(loadFromDisk())
			merged.putAll(parsed)
			storageFile.parentFile?.mkdirs()
			storageFile.writeText(SourceHealthCheckBot.buildManifestJson(merged.values.toList(), now).toString(), Charsets.UTF_8)
			metaFile.writeText(JSONObject().put("lastSyncMs", now).toString(), Charsets.UTF_8)
			_statuses.value = merged.mapValues { it.value.status }
		}
		true
	}

	private fun loadFromDisk(): Map<String, SourceHealthRecord> = runCatching {
		if (!storageFile.exists()) return@runCatching emptyMap()
		parseManifest(storageFile.readText(Charsets.UTF_8))
	}.getOrDefault(emptyMap())

	internal fun parseManifest(rawJson: String): Map<String, SourceHealthRecord> {
		val out = LinkedHashMap<String, SourceHealthRecord>()
		val arr = runCatching { JSONObject(rawJson).optJSONArray("sources") }.getOrNull() ?: return emptyMap()
		for (i in 0 until arr.length()) {
			val item = arr.optJSONObject(i) ?: continue
			val id = item.optString("sourceId").trim().uppercase()
			if (id.isEmpty()) continue
			val status = when (item.optString("status").uppercase()) {
				"FIRE" -> SourceHealthStatus.FIRE
				"DARK_FIRE" -> SourceHealthStatus.DARK_FIRE
				else -> continue
			}
			out[id] = SourceHealthRecord(
				sourceId = id,
				panel = item.optString("panel", "COMIC"),
				status = status,
				verifiedAtEpochMs = item.optLong("verifiedAtEpochMs", 0L),
				reason = item.optString("reason", ""),
			)
		}
		return out
	}
}
