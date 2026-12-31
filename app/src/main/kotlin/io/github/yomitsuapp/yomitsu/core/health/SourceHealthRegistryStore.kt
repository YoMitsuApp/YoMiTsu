package io.github.yomitsuapp.yomitsu.core.health

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.yomitsuapp.parsers.DirectParsersAccess
import io.github.yomitsuapp.parsers.health.SourceHealthCheckBot
import io.github.yomitsuapp.parsers.health.SourceHealthRecord
import io.github.yomitsuapp.parsers.health.SourceHealthStatus
import io.github.yomitsuapp.parsers.model.MangaParserSource
import io.github.yomitsuapp.yomitsu.BuildConfig
import io.github.yomitsuapp.yomitsu.core.parser.MangaLoaderContextImpl
import io.github.yomitsuapp.yomitsu.core.parser.bundle.ActiveParsers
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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Permanent persistent store for global `FIRE` / `DARK_FIRE` source health badges.
 *
 * - All disk/JSON I/O and network probes run on a dedicated bounded dispatcher
 *   (`Dispatchers.IO.limitedParallelism(3)`) with strict `4s` per-probe timeouts so main-thread
 *   scrolling and startup never block or trigger ANRs.
 * - Stored strictly inside `context.filesDir/source_health_registry.json` (isolated from `cacheDir`).
 * - Offline startup or transient network failures **never** clear persisted badges.
 * - Supports global community voting (`POST /health-vote` on `TELEMETRY_RELAY_URL` when configured).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class SourceHealthRegistryStore @Inject constructor(
	@ApplicationContext private val context: Context,
) {
	private val ioDispatcher = Dispatchers.IO.limitedParallelism(3)
	private val storageFile: File by lazy { File(context.filesDir, FILE_NAME) }
	private val http by lazy {
		OkHttpClient.Builder()
			.connectTimeout(4, TimeUnit.SECONDS)
			.readTimeout(4, TimeUnit.SECONDS)
			.callTimeout(5, TimeUnit.SECONDS)
			.followRedirects(true)
			.build()
	}

	private val _statuses = MutableStateFlow<Map<String, SourceHealthStatus>>(emptyMap())
	val statuses: StateFlow<Map<String, SourceHealthStatus>> = _statuses.asStateFlow()

	private val _records = MutableStateFlow<Map<String, SourceHealthRecord>>(emptyMap())
	val records: StateFlow<Map<String, SourceHealthRecord>> = _records.asStateFlow()

	@Volatile
	private var loaded = false

	private val stateLock = Any()

	suspend fun ensureLoadedAsync() = withContext(ioDispatcher) {
		if (loaded) return@withContext
		val loadedMap = loadFromDisk()
		synchronized(stateLock) {
			if (!loaded) {
				loaded = true
				_records.value = loadedMap
				val statusMap = loadedMap.mapValues { it.value.status }
				_statuses.value = statusMap
				globalStatusSnapshot = statusMap
			}
		}
	}

	/** Non-blocking lock-free snapshot read safe on the main thread. */
	fun statusOf(sourceId: String): SourceHealthStatus? =
		globalStatusSnapshot[sourceId.uppercase()]

	/** Backwards-compatible load helper; always use [ensureLoadedAsync] off the main thread. */
	fun ensureLoaded() {
		if (loaded) return
		val loadedMap = loadFromDisk()
		synchronized(stateLock) {
			if (!loaded) {
				loaded = true
				_records.value = loadedMap
				val statusMap = loadedMap.mapValues { it.value.status }
				_statuses.value = statusMap
				globalStatusSnapshot = statusMap
			}
		}
	}

	suspend fun syncRemoteManifest(force: Boolean = false): Boolean = withContext(ioDispatcher) {
		ensureLoadedAsync()
		val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
		val lastSync = prefs.getLong(KEY_LAST_SYNC_MS, 0L)
		val now = System.currentTimeMillis()
		if (!force && lastSync > 0L && (now - lastSync) < SYNC_INTERVAL_MS && _records.value.isNotEmpty()) {
			return@withContext false
		}
		var fetched: String? = null
		for (url in REMOTE_URLS) {
			fetched = withTimeoutOrNull(4_500L) {
				runCatching {
					http.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
						if (resp.isSuccessful) resp.body.string() else null
					}
				}.getOrNull()
			}
			if (!fetched.isNullOrBlank()) break
		}
		if (fetched.isNullOrBlank()) return@withContext false
		val parsed = parseManifest(fetched)
		if (parsed.isEmpty()) return@withContext false
		mergeAndPersistAsync(parsed)
		// Also overlay latest global votes from relay if configured
		syncRelayVotesIfConfigured()
		prefs.edit().putLong(KEY_LAST_SYNC_MS, now).apply()
		true
	}

	private suspend fun syncRelayVotesIfConfigured() {
		val relay = BuildConfig.TELEMETRY_RELAY_URL.trim().trimEnd('/')
		if (relay.isEmpty()) return
		val raw = withTimeoutOrNull(4_000L) {
			runCatching {
				http.newCall(Request.Builder().url("$relay/health-votes").get().build()).execute().use { resp ->
					if (resp.isSuccessful) resp.body.string() else null
				}
			}.getOrNull()
		} ?: return
		val parsed = parseManifest(raw)
		if (parsed.isNotEmpty()) {
			mergeAndPersistAsync(parsed)
		}
	}

	/**
	 * Immediately applies a user's Fire (`FIRE`) or Dark Fire (`DARK_FIRE`) vote locally and posts
	 * it to `POST /health-vote` on the shared Cloudflare Worker relay so all users see it globally.
	 */
	suspend fun submitUserVote(
		sourceId: String,
		panel: String,
		status: SourceHealthStatus,
		seriesTitle: String = "",
	): Boolean = withContext(ioDispatcher) {
		ensureLoadedAsync()
		val normalizedId = sourceId.trim().uppercase()
		val now = System.currentTimeMillis()
		val localRec = SourceHealthRecord(
			sourceId = normalizedId,
			panel = panel.uppercase(),
			status = status,
			verifiedAtEpochMs = now,
			reason = "user_vote",
		)
		mergeAndPersistAsync(mapOf(normalizedId to localRec))

		val relay = BuildConfig.TELEMETRY_RELAY_URL.trim().trimEnd('/')
		if (relay.isEmpty()) return@withContext false
		val installId = context.getSharedPreferences("yomitsu_telemetry_prefs", Context.MODE_PRIVATE)
			.getString("anon_install_id", null).orEmpty()
		val payload = JSONObject()
			.put("sourceId", normalizedId)
			.put("panel", panel.uppercase())
			.put("status", status.name)
			.put("seriesTitle", seriesTitle.take(100))
			.put("installId", installId)
			.put("appVersion", BuildConfig.VERSION_NAME)
			.toString()
		withTimeoutOrNull(4_000L) {
			runCatching {
				val body = payload.toRequestBody(JSON_MEDIA_TYPE)
				http.newCall(Request.Builder().url("$relay/health-vote").post(body).build()).execute().use { it.isSuccessful }
			}.getOrDefault(false)
		} ?: false
	}

	@OptIn(DirectParsersAccess::class)
	suspend fun verifyCustomSourcesLocally(loaderContext: MangaLoaderContextImpl) = withContext(ioDispatcher) {
		ensureLoadedAsync()
		val customSources = ActiveParsers.sources.filter {
			it.name.startsWith("CUSTOM_", ignoreCase = true)
		}
		if (customSources.isEmpty()) return@withContext
		val updated = LinkedHashMap<String, SourceHealthRecord>()
		for (src in customSources) {
			if (src is MangaParserSource) {
				val rec = runCatching {
					SourceHealthCheckBot.verifySourceOrNull(src, loaderContext, timeoutMs = 4_000L)
				}.getOrNull()
				if (rec != null) {
					updated[rec.sourceId.uppercase()] = rec
				}
			}
		}
		if (updated.isNotEmpty()) {
			mergeAndPersistAsync(updated)
		}
	}

	suspend fun putRecordAsync(record: SourceHealthRecord) = withContext(ioDispatcher) {
		ensureLoadedAsync()
		mergeAndPersistAsync(mapOf(record.sourceId.uppercase() to record))
	}

	private fun mergeAndPersistAsync(incoming: Map<String, SourceHealthRecord>) {
		val snapshotForDisk: List<SourceHealthRecord>
		synchronized(stateLock) {
			val merged = LinkedHashMap(_records.value)
			incoming.forEach { (k, v) -> merged[k.uppercase()] = v }
			_records.value = merged
			val statusMap = merged.mapValues { it.value.status }
			_statuses.value = statusMap
			globalStatusSnapshot = statusMap
			snapshotForDisk = merged.values.toList()
		}
		// Write JSON strictly outside the state lock so reads never stall on disk I/O.
		saveToDisk(snapshotForDisk)
	}

	private fun loadFromDisk(): Map<String, SourceHealthRecord> = runCatching {
		if (!storageFile.exists()) return@runCatching emptyMap()
		parseManifest(storageFile.readText(Charsets.UTF_8))
	}.getOrDefault(emptyMap())

	private fun saveToDisk(list: List<SourceHealthRecord>) {
		runCatching {
			storageFile.parentFile?.mkdirs()
			val json = SourceHealthCheckBot.buildManifestJson(list)
			val tmp = File(storageFile.parentFile, "$FILE_NAME.tmp")
			tmp.writeText(json.toString(), Charsets.UTF_8)
			tmp.renameTo(storageFile)
		}
	}

	companion object {
		const val FILE_NAME = "source_health_registry.json"
		private const val PREFS_NAME = "yomitsu_source_health_prefs"
		private const val KEY_LAST_SYNC_MS = "last_remote_sync_ms"
		const val SYNC_INTERVAL_MS = 24L * 60L * 60L * 1000L
		const val WORK_NAME = "yomitsu_source_health_24h_sync"
		private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

		val REMOTE_URLS = listOf(
			"https://yomitsuapp.github.io/YoMiTsu/registry/source_health.json",
			"https://raw.githubusercontent.com/YoMitsuApp/YoMiTsu/main/registry/source_health.json",
		)

		@Volatile
		var globalStatusSnapshot: Map<String, SourceHealthStatus> = emptyMap()
			private set

		fun statusSnapshotOf(sourceId: String): SourceHealthStatus? =
			globalStatusSnapshot[sourceId.uppercase()]

		fun parseManifest(rawJson: String): Map<String, SourceHealthRecord> {
			val out = LinkedHashMap<String, SourceHealthRecord>()
			val obj = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyMap()
			val arr: JSONArray = obj.optJSONArray("sources") ?: return emptyMap()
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

		fun sortRank(sourceId: String): Int = when (statusSnapshotOf(sourceId)) {
			SourceHealthStatus.FIRE -> 0
			null -> 1
			SourceHealthStatus.DARK_FIRE -> 2
		}

		fun schedulePeriodic(context: Context) {
			val req = PeriodicWorkRequestBuilder<SourceHealthSyncWorker>(24, TimeUnit.HOURS)
				.setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
				.build()
			WorkManager.getInstance(context).enqueueUniquePeriodicWork(
				WORK_NAME,
				ExistingPeriodicWorkPolicy.KEEP,
				req,
			)
		}
	}
}

@HiltWorker
class SourceHealthSyncWorker @AssistedInject constructor(
	@Assisted appContext: Context,
	@Assisted params: WorkerParameters,
	private val store: SourceHealthRegistryStore,
	private val loaderContext: MangaLoaderContextImpl,
) : CoroutineWorker(appContext, params) {

	override suspend fun doWork(): Result {
		runCatching { store.syncRemoteManifest(force = true) }
		runCatching { store.verifyCustomSourcesLocally(loaderContext) }
		return Result.success()
	}
}
