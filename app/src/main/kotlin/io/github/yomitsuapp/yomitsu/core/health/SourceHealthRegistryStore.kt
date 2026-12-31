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
import io.github.yomitsuapp.parsers.health.SourceHealthCheckBot
import io.github.yomitsuapp.parsers.health.SourceHealthRecord
import io.github.yomitsuapp.parsers.health.SourceHealthStatus
import io.github.yomitsuapp.parsers.model.MangaParserSource
import io.github.yomitsuapp.yomitsu.core.parser.MangaLoaderContextImpl
import io.github.yomitsuapp.yomitsu.core.parser.bundle.ActiveParsers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Permanent persistent store for global 24-hour `FIRE` / `DARK_FIRE` source health badges.
 *
 * - Stored strictly inside `context.filesDir/source_health_registry.json` (completely isolated
 *   from `cacheDir` and `SessionTempCacheManager`, so app closes and cache trims **never** wipe badges).
 * - Sticky policy: offline startup or transient network failures **never** clear existing badges.
 *   Badges only change when a definitive 24-hour verification result arrives.
 */
@Singleton
class SourceHealthRegistryStore @Inject constructor(
	@ApplicationContext private val context: Context,
) {
	private val storageFile: File by lazy { File(context.filesDir, FILE_NAME) }
	private val http by lazy {
		OkHttpClient.Builder()
			.connectTimeout(8, TimeUnit.SECONDS)
			.readTimeout(12, TimeUnit.SECONDS)
			.followRedirects(true)
			.build()
	}

	private val _statuses = MutableStateFlow<Map<String, SourceHealthStatus>>(emptyMap())
	val statuses: StateFlow<Map<String, SourceHealthStatus>> = _statuses.asStateFlow()

	private val _records = MutableStateFlow<Map<String, SourceHealthRecord>>(emptyMap())
	val records: StateFlow<Map<String, SourceHealthRecord>> = _records.asStateFlow()

	@Volatile
	private var loaded = false

	fun ensureLoaded() {
		if (loaded) return
		synchronized(this) {
			if (loaded) return
			loaded = true
			val loadedMap = loadFromDisk()
			_records.value = loadedMap
			_statuses.value = loadedMap.mapValues { it.value.status }
			globalStatusSnapshot = _statuses.value
		}
	}

	fun statusOf(sourceId: String): SourceHealthStatus? {
		ensureLoaded()
		return _statuses.value[sourceId.uppercase()]
	}

	suspend fun syncRemoteManifest(force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
		ensureLoaded()
		val lastSync = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
			.getLong(KEY_LAST_SYNC_MS, 0L)
		val now = System.currentTimeMillis()
		if (!force && lastSync > 0L && (now - lastSync) < SYNC_INTERVAL_MS && _records.value.isNotEmpty()) {
			return@withContext false
		}
		var fetched: String? = null
		for (url in REMOTE_URLS) {
			fetched = runCatching {
				val req = Request.Builder().url(url).get().build()
				http.newCall(req).execute().use { resp ->
					if (resp.isSuccessful) resp.body.string() else null
				}
			}.getOrNull()
			if (!fetched.isNullOrBlank()) break
		}
		if (fetched.isNullOrBlank()) {
			// Offline or transient failure: preserve ALL existing persisted badges untouched.
			return@withContext false
		}
		val parsed = parseManifest(fetched)
		if (parsed.isEmpty()) return@withContext false
		mergeAndPersist(parsed)
		context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
			.edit().putLong(KEY_LAST_SYNC_MS, now).apply()
		true
	}

	@OptIn(io.github.yomitsuapp.parsers.DirectParsersAccess::class)
	suspend fun verifyCustomSourcesLocally(loaderContext: MangaLoaderContextImpl) = withContext(Dispatchers.IO) {
		ensureLoaded()
		val customSources = ActiveParsers.sources.filter {
			it.name.startsWith("CUSTOM_", ignoreCase = true)
		}
		if (customSources.isEmpty()) return@withContext
		val updated = LinkedHashMap<String, SourceHealthRecord>()
		for (src in customSources) {
			if (src is MangaParserSource) {
				val rec = runCatching {
					SourceHealthCheckBot.verifySource(src, loaderContext, timeoutMs = 15_000L)
				}.getOrNull()
				if (rec != null) {
					updated[rec.sourceId.uppercase()] = rec
				}
			}
		}
		if (updated.isNotEmpty()) {
			mergeAndPersist(updated)
		}
	}

	fun putRecord(record: SourceHealthRecord) {
		ensureLoaded()
		mergeAndPersist(mapOf(record.sourceId.uppercase() to record))
	}

	private fun mergeAndPersist(incoming: Map<String, SourceHealthRecord>) {
		synchronized(this) {
			val merged = LinkedHashMap(_records.value)
			incoming.forEach { (k, v) -> merged[k.uppercase()] = v }
			_records.value = merged
			_statuses.value = merged.mapValues { it.value.status }
			globalStatusSnapshot = _statuses.value
			saveToDisk(merged)
		}
	}

	private fun loadFromDisk(): Map<String, SourceHealthRecord> = runCatching {
		if (!storageFile.exists()) return@runCatching emptyMap()
		parseManifest(storageFile.readText(Charsets.UTF_8))
	}.getOrDefault(emptyMap())

	private fun saveToDisk(map: Map<String, SourceHealthRecord>) {
		runCatching {
			storageFile.parentFile?.mkdirs()
			val json = SourceHealthCheckBot.buildManifestJson(map.values.toList())
			storageFile.writeText(json.toString(), Charsets.UTF_8)
		}
	}

	companion object {
		const val FILE_NAME = "source_health_registry.json"
		private const val PREFS_NAME = "yomitsu_source_health_prefs"
		private const val KEY_LAST_SYNC_MS = "last_remote_sync_ms"
		const val SYNC_INTERVAL_MS = 24L * 60L * 60L * 1000L
		const val WORK_NAME = "yomitsu_source_health_24h_sync"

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
