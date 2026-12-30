package io.github.yomitsuapp.yomitsu.core.parser.registry

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.yomitsuapp.parsers.registry.ConfigurableSourceRegistryLoader
import io.github.yomitsuapp.parsers.registry.RemoteRegistryManifest
import io.github.yomitsuapp.yomitsu.core.network.BaseHttpClient
import io.github.yomitsuapp.yomitsu.core.parser.bundle.ActiveParsers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URI
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

data class RemoteRegistrySyncResult(
	val url: String,
	val success: Boolean,
	val sourceCount: Int,
	val rejectedCount: Int,
	val message: String,
)

/**
 * Fetches, caches, validates, and dynamically activates remote JSON source registries over HTTPS
 * (`https://yomitsuapp.github.io/YoMiTsu/registry/sources.json` by default, plus any user-added
 * repository URLs or locally imported `.json` manifests).
 *
 * Gracefully handles HTTP `404` and offline states so previously cached manifests continue working
 * uninterrupted and missing default endpoints never surface fatal errors.
 */
@Singleton
class RemoteRegistrySyncManager @Inject constructor(
	@ApplicationContext private val context: Context,
	@BaseHttpClient private val httpClientProvider: Provider<OkHttpClient>,
) {
	constructor(context: Context, httpClient: OkHttpClient) : this(context, Provider { httpClient })

	private val prefs: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)
	private val cacheDir: File by lazy {
		File(context.filesDir, "remote_registry").apply { runCatching { mkdirs() } }
	}

	private val _repositoryUrls = MutableStateFlow(loadRepositoryUrls())
	val repositoryUrls: StateFlow<List<String>> = _repositoryUrls.asStateFlow()

	private val _lastSyncSummary = MutableStateFlow("")
	val lastSyncSummary: StateFlow<String> = _lastSyncSummary.asStateFlow()

	private val _isSyncing = MutableStateFlow(false)
	val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

	fun loadRepositoryUrls(): List<String> {
		val stored = prefs.getString(KEY_REPO_URLS, null)
		if (stored.isNullOrBlank()) {
			return listOf(DEFAULT_REGISTRY_URL)
		}
		val parsed = stored.lines().map { it.trim() }.filter { isValidHttpUrl(it) }.distinct()
		return if (parsed.isEmpty()) listOf(DEFAULT_REGISTRY_URL) else parsed
	}

	fun addRepositoryUrl(rawUrl: String): Boolean {
		val clean = rawUrl.trim()
		if (!isValidHttpUrl(clean)) return false
		val next = (_repositoryUrls.value + clean).distinct()
		saveRepositoryUrls(next)
		return true
	}

	fun removeRepositoryUrl(url: String) {
		val next = _repositoryUrls.value.filterNot { it == url }
		saveRepositoryUrls(next)
		runCatching { cacheFileFor(url).delete() }
		runCatching { ConfigurableSourceRegistryLoader.removeRepository(repoKeyFor(url)) }
		runCatching { ActiveParsers.notifyDynamicRegistryChanged() }
	}

	/**
	 * Loads all cached remote manifests and imported local `.json` manifests from disk immediately
	 * so dynamic sources appear offline on cold launch.
	 */
	fun loadCachedOnStartup(): Int = runCatching {
		var count = 0
		for (url in _repositoryUrls.value) {
			val cached = cacheFileFor(url)
			if (cached.exists()) {
				runCatching {
					val res = ConfigurableSourceRegistryLoader.registerRepositoryManifestJson(
						repoKey = repoKeyFor(url),
						rawJson = cached.readText(Charsets.UTF_8),
					)
					count += res.registered.size
				}
			}
		}
		val localFile = File(cacheDir, LOCAL_IMPORT_FILE)
		if (localFile.exists()) {
			runCatching {
				val res = ConfigurableSourceRegistryLoader.registerRepositoryManifestJson(
					repoKey = LOCAL_IMPORT_KEY,
					rawJson = localFile.readText(Charsets.UTF_8),
				)
				count += res.registered.size
			}
		}
		if (count > 0) {
			runCatching { ActiveParsers.notifyDynamicRegistryChanged() }
		}
		count
	}.getOrDefault(0)

	/**
	 * Imports a local JSON manifest string directly, validates it, caches it to disk, and activates
	 * its sources immediately without restarting the app.
	 */
	suspend fun importLocalManifestJson(rawJson: String): RemoteRegistrySyncResult = withContext(Dispatchers.IO) {
		runCatching {
			val manifest = RemoteRegistryManifest.fromJson(rawJson)
			val res = ConfigurableSourceRegistryLoader.registerRepositoryManifest(LOCAL_IMPORT_KEY, manifest)
			File(cacheDir, LOCAL_IMPORT_FILE).writeText(manifest.toJson(), Charsets.UTF_8)
			ActiveParsers.notifyDynamicRegistryChanged()
			val msg = "Imported ${res.registered.size} source(s)" +
				if (res.rejected.isNotEmpty()) " (${res.rejected.size} rejected)" else ""
			_lastSyncSummary.value = msg
			RemoteRegistrySyncResult(
				url = "local://import.json",
				success = true,
				sourceCount = res.registered.size,
				rejectedCount = res.rejected.size,
				message = msg,
			)
		}.getOrElse { err ->
			val msg = "Invalid manifest JSON: ${err.message}"
			_lastSyncSummary.value = msg
			RemoteRegistrySyncResult(
				url = "local://import.json",
				success = false,
				sourceCount = 0,
				rejectedCount = 0,
				message = msg,
			)
		}
	}

	suspend fun syncAllNow(): List<RemoteRegistrySyncResult> = withContext(Dispatchers.IO) {
		_isSyncing.value = true
		try {
			val urls = _repositoryUrls.value
			val results = urls.map { syncSingleUrl(it) }
			ActiveParsers.notifyDynamicRegistryChanged()
			val totalSources = ConfigurableSourceRegistryLoader.sources.size
			val okCount = results.count { it.success }
			_lastSyncSummary.value = "Synced $okCount/${results.size} repos • $totalSources remote source(s) active"
			results
		} finally {
			_isSyncing.value = false
		}
	}

	private fun syncSingleUrl(url: String): RemoteRegistrySyncResult {
		val req = Request.Builder()
			.url(url)
			.header("Accept", "application/json")
			.header("User-Agent", "YoMiTsu-RegistrySync/1.0")
			.get()
			.build()
		return runCatching {
			httpClientProvider.get().newCall(req).execute().use { resp ->
				when {
					resp.code == 404 -> {
						// Gracefully retain any cached manifest when the remote endpoint is not published yet.
						val cachedCount = loadCachedFileIfPresent(url)
						RemoteRegistrySyncResult(url, success = true, sourceCount = cachedCount, rejectedCount = 0, message = "No remote manifest yet (HTTP 404)")
					}
					!resp.isSuccessful -> {
						val cachedCount = loadCachedFileIfPresent(url)
						RemoteRegistrySyncResult(url, success = false, sourceCount = cachedCount, rejectedCount = 0, message = "HTTP ${resp.code} (using cache)")
					}
					else -> {
						val rawBody = resp.body.string()
						val manifest = RemoteRegistryManifest.fromJson(rawBody)
						val loaded = ConfigurableSourceRegistryLoader.registerRepositoryManifest(repoKeyFor(url), manifest)
						cacheFileFor(url).writeText(manifest.toJson(), Charsets.UTF_8)
						RemoteRegistrySyncResult(
							url = url,
							success = true,
							sourceCount = loaded.registered.size,
							rejectedCount = loaded.rejected.size,
							message = "Loaded ${loaded.registered.size} source(s)",
						)
					}
				}
			}
		}.getOrElse { err ->
			val cachedCount = loadCachedFileIfPresent(url)
			RemoteRegistrySyncResult(
				url = url,
				success = false,
				sourceCount = cachedCount,
				rejectedCount = 0,
				message = "Offline / unreachable (${err.message?.take(48) ?: "error"}), using cache",
			)
		}
	}

	private fun loadCachedFileIfPresent(url: String): Int {
		val file = cacheFileFor(url)
		if (!file.exists()) return 0
		return runCatching {
			ConfigurableSourceRegistryLoader.registerRepositoryManifestJson(
				repoKey = repoKeyFor(url),
				rawJson = file.readText(Charsets.UTF_8),
			).registered.size
		}.getOrDefault(0)
	}

	private fun saveRepositoryUrls(urls: List<String>) {
		val cleaned = urls.map { it.trim() }.filter { isValidHttpUrl(it) }.distinct()
		_repositoryUrls.value = cleaned
		prefs.edit { putString(KEY_REPO_URLS, cleaned.joinToString("\n")) }
	}

	private fun cacheFileFor(url: String): File = File(cacheDir, "${repoKeyFor(url)}.json")

	private fun repoKeyFor(url: String): String {
		val md = MessageDigest.getInstance("SHA-256")
		return md.digest(url.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }.take(24)
	}

	companion object {
		const val DEFAULT_REGISTRY_URL = "https://yomitsuapp.github.io/YoMiTsu/registry/sources.json"
		const val KEY_REPO_URLS = "remote_registry_urls"
		private const val LOCAL_IMPORT_FILE = "local_import.json"
		private const val LOCAL_IMPORT_KEY = "local_import"

		fun isValidHttpUrl(raw: String): Boolean {
			val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return false
			val scheme = uri.scheme?.lowercase()
			return (scheme == "https" || scheme == "http") && !uri.host.isNullOrBlank()
		}
	}
}
