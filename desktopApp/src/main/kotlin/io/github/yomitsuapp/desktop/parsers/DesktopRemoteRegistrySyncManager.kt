package io.github.yomitsuapp.desktop.parsers

import io.github.yomitsuapp.desktop.model.DesktopPaths
import io.github.yomitsuapp.parsers.registry.ConfigurableSourceRegistryLoader
import io.github.yomitsuapp.parsers.registry.RemoteRegistryManifest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class DesktopRegistrySyncStatus(
	val url: String,
	val ok: Boolean,
	val sourceCount: Int,
	val message: String,
)

/**
 * Pure-JVM remote JSON source registry manager for YoMiTsu Desktop, mirroring Android's
 * `RemoteRegistrySyncManager` (offline cache fallback, graceful 404, local `.json` import).
 */
class DesktopRemoteRegistrySyncManager(
	private val storageDir: File = File(DesktopPaths.dataDir, "remote_registry"),
	private val httpClient: OkHttpClient = defaultHttpClient(),
) {
	private val urlsFile = File(storageDir, "repos.txt")
	private val localImportFile = File(storageDir, "local_import.json")

	init {
		runCatching { storageDir.mkdirs() }
	}

	fun loadRepositoryUrls(): List<String> {
		if (!urlsFile.exists()) return listOf(DEFAULT_REGISTRY_URL)
		val lines = runCatching { urlsFile.readLines(Charsets.UTF_8) }.getOrDefault(emptyList())
			.map { it.trim() }
			.filter { isValidHttpUrl(it) }
			.distinct()
		return lines.ifEmpty { listOf(DEFAULT_REGISTRY_URL) }
	}

	fun addRepositoryUrl(rawUrl: String): Boolean {
		val clean = rawUrl.trim()
		if (!isValidHttpUrl(clean)) return false
		val next = (loadRepositoryUrls() + clean).distinct()
		urlsFile.writeText(next.joinToString("\n"), Charsets.UTF_8)
		return true
	}

	fun removeRepositoryUrl(url: String) {
		val next = loadRepositoryUrls().filterNot { it == url }
		urlsFile.writeText(next.joinToString("\n"), Charsets.UTF_8)
		cacheFileFor(url).delete()
		ConfigurableSourceRegistryLoader.removeRepository(repoKeyFor(url))
	}

	fun loadCachedOnStartup(): Int {
		var count = 0
		for (url in loadRepositoryUrls()) {
			val file = cacheFileFor(url)
			if (file.exists()) {
				runCatching {
					count += ConfigurableSourceRegistryLoader.registerRepositoryManifestJson(
						repoKey = repoKeyFor(url),
						rawJson = file.readText(Charsets.UTF_8),
					).registered.size
				}
			}
		}
		if (localImportFile.exists()) {
			runCatching {
				count += ConfigurableSourceRegistryLoader.registerRepositoryManifestJson(
					repoKey = LOCAL_IMPORT_KEY,
					rawJson = localImportFile.readText(Charsets.UTF_8),
				).registered.size
			}
		}
		return count
	}

	fun importLocalManifestJson(rawJson: String): DesktopRegistrySyncStatus = runCatching {
		val manifest = RemoteRegistryManifest.fromJson(rawJson)
		val res = ConfigurableSourceRegistryLoader.registerRepositoryManifest(LOCAL_IMPORT_KEY, manifest)
		localImportFile.writeText(manifest.toJson(), Charsets.UTF_8)
		DesktopRegistrySyncStatus(
			url = "local://import.json",
			ok = true,
			sourceCount = res.registered.size,
			message = "Imported ${res.registered.size} source(s)",
		)
	}.getOrElse { err ->
		DesktopRegistrySyncStatus("local://import.json", false, 0, "Invalid JSON: ${err.message}")
	}

	suspend fun syncAllNow(): List<DesktopRegistrySyncStatus> = withContext(Dispatchers.IO) {
		val urls = loadRepositoryUrls()
		urls.map { url ->
			withTimeoutOrNull(SYNC_TIMEOUT_MS) {
				syncSingle(url)
			} ?: DesktopRegistrySyncStatus(
				url = url,
				ok = false,
				sourceCount = loadCachedSingle(url),
				message = "Timed out after ${SYNC_TIMEOUT_MS / 1000}s (using cache)",
			)
		}
	}

	private fun syncSingle(url: String): DesktopRegistrySyncStatus {
		val req = Request.Builder().url(url).header("Accept", "application/json").get().build()
		return runCatching {
			httpClient.newCall(req).execute().use { resp ->
				when {
					resp.code == 404 -> {
						val cached = loadCachedSingle(url)
						DesktopRegistrySyncStatus(url, true, cached, "No remote manifest yet (HTTP 404)")
					}
					!resp.isSuccessful -> {
						val cached = loadCachedSingle(url)
						DesktopRegistrySyncStatus(url, false, cached, "HTTP ${resp.code} (using cache)")
					}
					else -> {
						val manifest = RemoteRegistryManifest.fromJson(resp.body.string())
						val loaded = ConfigurableSourceRegistryLoader.registerRepositoryManifest(repoKeyFor(url), manifest)
						cacheFileFor(url).writeText(manifest.toJson(), Charsets.UTF_8)
						DesktopRegistrySyncStatus(url, true, loaded.registered.size, "Loaded ${loaded.registered.size} source(s)")
					}
				}
			}
		}.getOrElse { err ->
			val cached = loadCachedSingle(url)
			DesktopRegistrySyncStatus(url, false, cached, "Offline (${err.message?.take(48) ?: "error"}), using cache")
		}
	}

	private fun loadCachedSingle(url: String): Int {
		val file = cacheFileFor(url)
		if (!file.exists()) return 0
		return runCatching {
			ConfigurableSourceRegistryLoader.registerRepositoryManifestJson(
				repoKeyFor(url),
				file.readText(Charsets.UTF_8),
			).registered.size
		}.getOrDefault(0)
	}

	private fun cacheFileFor(url: String): File = File(storageDir, "${repoKeyFor(url)}.json")

	private fun repoKeyFor(url: String): String =
		MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
			.joinToString("") { "%02x".format(it) }.take(24)

	companion object {
		const val DEFAULT_REGISTRY_URL = "https://yomitsuapp.github.io/YoMiTsu/registry/sources.json"
		private const val LOCAL_IMPORT_KEY = "local_import"
		private const val SYNC_TIMEOUT_MS = 5_000L

		fun isValidHttpUrl(raw: String): Boolean {
			val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return false
			val s = uri.scheme?.lowercase()
			return (s == "https" || s == "http") && !uri.host.isNullOrBlank()
		}

		fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
			.connectTimeout(3, TimeUnit.SECONDS)
			.readTimeout(5, TimeUnit.SECONDS)
			.callTimeout(5, TimeUnit.SECONDS)
			.build()
	}
}
