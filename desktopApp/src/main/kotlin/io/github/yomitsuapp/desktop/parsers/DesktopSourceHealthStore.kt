package io.github.yomitsuapp.desktop.parsers

import io.github.yomitsuapp.desktop.model.DesktopPaths
import io.github.yomitsuapp.desktop.model.YOMITSU_VERSION
import io.github.yomitsuapp.parsers.health.SourceHealthCheckBot
import io.github.yomitsuapp.parsers.health.SourceHealthRecord
import io.github.yomitsuapp.parsers.health.SourceHealthStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Permanent persistent Desktop store (`~/.config/YoMiTsu/source_health_registry.json`) for
 * global `FIRE` / `DARK_FIRE` badges + user voting (`POST /health-vote`).
 * Uses a bounded dispatcher (`Dispatchers.IO.limitedParallelism(3)`) and strict `4s` timeouts.
 */
@OptIn(ExperimentalCoroutinesApi::class)
object DesktopSourceHealthStore {

	private const val SYNC_INTERVAL_MS = 24L * 60L * 60L * 1000L
	private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
	private val ioDispatcher = Dispatchers.IO.limitedParallelism(3)
	private val REMOTE_URLS = listOf(
		"https://yomitsuapp.github.io/YoMiTsu/registry/source_health.json",
		"https://raw.githubusercontent.com/YoMitsuApp/YoMiTsu/main/registry/source_health.json",
	)

	private val storageFile: File get() = File(DesktopPaths.dataDir, "source_health_registry.json")
	private val metaFile: File get() = File(DesktopPaths.dataDir, "source_health_meta.json")
	private val http by lazy {
		OkHttpClient.Builder()
			.connectTimeout(4, TimeUnit.SECONDS)
			.readTimeout(4, TimeUnit.SECONDS)
			.callTimeout(5, TimeUnit.SECONDS)
			.build()
	}

	private val _statuses = MutableStateFlow<Map<String, SourceHealthStatus>>(emptyMap())
	val statuses: StateFlow<Map<String, SourceHealthStatus>> = _statuses.asStateFlow()

	@Volatile
	private var loaded = false

	private val stateLock = Any()

	fun ensureLoaded() {
		if (loaded) return
		val loadedMap = loadFromDisk()
		synchronized(stateLock) {
			if (!loaded) {
				loaded = true
				_statuses.value = loadedMap.mapValues { it.value.status }
			}
		}
	}

	fun statusOf(sourceId: String): SourceHealthStatus? =
		_statuses.value[sourceId.uppercase()]

	fun sortRank(sourceId: String): Int = when (statusOf(sourceId)) {
		SourceHealthStatus.FIRE -> 0
		null -> 1
		SourceHealthStatus.DARK_FIRE -> 2
	}

	private fun relayUrl(): String =
		System.getenv("TELEMETRY_RELAY_URL")?.trim()?.trimEnd('/').orEmpty()

	suspend fun syncRemoteManifest(force: Boolean = false): Boolean = withContext(ioDispatcher) {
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
			body = withTimeoutOrNull(4_500L) {
				runCatching {
					http.newCall(Request.Builder().url(url).get().build()).execute().use { r ->
						if (r.isSuccessful) r.body.string() else null
					}
				}.getOrNull()
			}
			if (!body.isNullOrBlank()) break
		}
		if (body.isNullOrBlank()) return@withContext false
		val parsed = parseManifest(body)
		if (parsed.isEmpty()) return@withContext false
		mergeAndPersist(parsed, now)
		syncRelayVotesIfConfigured()
		runCatching { metaFile.writeText(JSONObject().put("lastSyncMs", now).toString(), Charsets.UTF_8) }
		true
	}

	private suspend fun syncRelayVotesIfConfigured() {
		val relay = relayUrl()
		if (relay.isEmpty()) return
		val raw = withTimeoutOrNull(4_000L) {
			runCatching {
				http.newCall(Request.Builder().url("$relay/health-votes").get().build()).execute().use { r ->
					if (r.isSuccessful) r.body.string() else null
				}
			}.getOrNull()
		} ?: return
		val parsed = parseManifest(raw)
		if (parsed.isNotEmpty()) mergeAndPersist(parsed, System.currentTimeMillis())
	}

	suspend fun submitUserVote(
		sourceId: String,
		panel: String,
		status: SourceHealthStatus,
		seriesTitle: String = "",
	): Boolean = withContext(ioDispatcher) {
		ensureLoaded()
		val id = sourceId.trim().uppercase()
		val now = System.currentTimeMillis()
		mergeAndPersist(
			mapOf(id to SourceHealthRecord(id, panel.uppercase(), status, now, "user_vote")),
			now,
		)
		val relay = relayUrl()
		if (relay.isEmpty()) return@withContext false
		val payload = JSONObject()
			.put("sourceId", id)
			.put("panel", panel.uppercase())
			.put("status", status.name)
			.put("seriesTitle", seriesTitle.take(100))
			.put("appVersion", YOMITSU_VERSION)
			.toString()
		withTimeoutOrNull(4_000L) {
			runCatching {
				http.newCall(Request.Builder().url("$relay/health-vote").post(payload.toRequestBody(JSON_MEDIA_TYPE)).build())
					.execute().use { it.isSuccessful }
			}.getOrDefault(false)
		} ?: false
	}

	private fun mergeAndPersist(incoming: Map<String, SourceHealthRecord>, now: Long) {
		val diskSnapshot: List<SourceHealthRecord>
		synchronized(stateLock) {
			val merged = LinkedHashMap(loadFromDisk())
			merged.putAll(incoming)
			_statuses.value = merged.mapValues { it.value.status }
			diskSnapshot = merged.values.toList()
		}
		runCatching {
			storageFile.parentFile?.mkdirs()
			val tmp = File(storageFile.parentFile, "source_health_registry.json.tmp")
			tmp.writeText(SourceHealthCheckBot.buildManifestJson(diskSnapshot, now).toString(), Charsets.UTF_8)
			tmp.renameTo(storageFile)
		}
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
