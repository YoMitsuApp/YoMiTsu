package io.github.yomitsuapp.yomitsu.core.github

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import io.github.yomitsuapp.yomitsu.BuildConfig
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.network.BaseHttpClient
import io.github.yomitsuapp.yomitsu.core.os.AppValidator
import io.github.yomitsuapp.yomitsu.core.prefs.AppSettings
import io.github.yomitsuapp.yomitsu.core.util.ext.asArrayList
import io.github.yomitsuapp.yomitsu.core.util.ext.printStackTraceDebug
import io.github.yomitsuapp.parsers.util.await
import io.github.yomitsuapp.parsers.util.json.mapJSONNotNull
import io.github.yomitsuapp.parsers.util.parseJson
import io.github.yomitsuapp.parsers.util.parseJsonArray
import io.github.yomitsuapp.parsers.util.runCatchingCancellable
import io.github.yomitsuapp.parsers.util.suspendlazy.getOrNull
import javax.inject.Inject
import javax.inject.Singleton

private const val CONTENT_TYPE_APK = "application/vnd.android.package-archive"

@Singleton
class AppUpdateRepository @Inject constructor(
	private val appValidator: AppValidator,
	private val settings: AppSettings,
	@BaseHttpClient private val okHttpProvider: dagger.Lazy<OkHttpClient>,
	@ApplicationContext context: Context,
) {

	private val availableUpdate = MutableStateFlow<AppVersion?>(null)
	private val repoSlug = BuildConfig.GITHUB_UPDATES_REPO.ifBlank { context.getString(R.string.github_updates_repo) }
	private val releasesUrl = "https://api.github.com/repos/$repoSlug/releases?page=1&per_page=10"
	private val latestReleaseUrl = "https://api.github.com/repos/$repoSlug/releases/latest"

	val isUpdateAvailable: Boolean
		get() = availableUpdate.value != null

	fun observeAvailableUpdate() = availableUpdate.asStateFlow()

	private fun parseAppVersionFromRelease(json: JSONObject): AppVersion? {
		val releaseTag = json.optString("tag_name")
		if (releaseTag.isBlank()) return null
		val assets = json.optJSONArray("assets")
		val asset = assets?.find { jo ->
			jo.optString("content_type") == CONTENT_TYPE_APK ||
				jo.optString("name").endsWith(".apk", ignoreCase = true)
		} ?: return null
		val versionName = releaseTag.removePrefix("v").removePrefix("V")
		val rawBody = json.optString("body").orEmpty()
		val body = if (ReleaseNotesHelper.isMeaningfulReleaseBody(rawBody)) {
			rawBody
		} else {
			ReleaseNotesHelper.findBundledByVersion(versionName)?.let { entry ->
				buildString {
					entry.sections.forEach { sec ->
						appendLine("## ${sec.title}")
						sec.items.forEach { appendLine("- $it") }
						appendLine()
					}
				}.trim()
			} ?: rawBody
		}
		return AppVersion(
			id = json.optLong("id", 0L),
			url = json.optString("html_url", "https://github.com/$repoSlug/releases/tag/$releaseTag"),
			name = versionName,
			apkSize = asset.optLong("size", 0L),
			apkUrl = asset.optString("browser_download_url", ""),
			description = body,
			publishedAt = ReleaseNotesHelper.formatIsoDate(json.optString("published_at")),
		)
	}

	/**
	 * Fetches the latest release directly from `/releases/latest` so the Update Card always receives
	 * the full Markdown `body` field with graceful fallback to bundled release notes.
	 */
	suspend fun fetchLatestRelease(): AppVersion? = withContext(Dispatchers.IO) {
		runCatchingCancellable {
			val request = Request.Builder()
				.get()
				.header("Accept", "application/vnd.github+json")
				.url(latestReleaseUrl)
				.build()
			val json = okHttpProvider.get().newCall(request).await().parseJson()
			parseAppVersionFromRelease(json)
		}.getOrNull()
	}

	suspend fun getAvailableVersions(): List<AppVersion> {
		val request = Request.Builder()
			.get()
			.header("Accept", "application/vnd.github+json")
			.url(releasesUrl)
			.build()
		val jsonArray = okHttpProvider.get().newCall(request).await().parseJsonArray()
		return jsonArray.mapJSONNotNull { json ->
			parseAppVersionFromRelease(json)
		}
	}

	/**
	 * Fetches up to 10 GitHub releases (including releases without APK assets) and merges them
	 * with bundled release notes for `v5.0.6`–`v3.5.5` so the Changelog screen is always rich
	 * even when offline or when a remote tag has terse notes.
	 */
	suspend fun getAllReleasesForChangelog(): List<ReleaseNotesEntry> = withContext(Dispatchers.IO) {
		val remoteEntries = runCatchingCancellable {
			val request = Request.Builder()
				.get()
				.header("Accept", "application/vnd.github+json")
				.url(releasesUrl)
				.build()
			val jsonArray = okHttpProvider.get().newCall(request).await().parseJsonArray()
			jsonArray.mapJSONNotNull { json ->
				val tag = json.optString("tag_name")
				if (tag.isBlank()) return@mapJSONNotNull null
				val cleanTag = if (tag.startsWith("v", true)) tag else "v$tag"
				val versionKey = ReleaseNotesHelper.normalizeVersionKey(cleanTag)
				val rawTitle = json.optString("name").orEmpty().trim()
				val codename = rawTitle
					.removePrefix("YoMiTsu").trim()
					.removePrefix(cleanTag).trim()
					.removePrefix("—").removePrefix("-").trim()
				val sections = ReleaseNotesHelper.resolveStructuredSections(versionKey, json.optString("body"))
				ReleaseNotesEntry(
					version = cleanTag,
					tagName = cleanTag,
					codename = codename.ifBlank { ReleaseNotesHelper.findBundledByVersion(versionKey)?.codename ?: "Release $cleanTag" },
					publishedDate = ReleaseNotesHelper.formatIsoDate(json.optString("published_at")),
					htmlUrl = json.optString("html_url", "https://github.com/$repoSlug/releases/tag/$cleanTag"),
					sections = sections,
					isFromGitHub = true,
				)
			}
		}.onFailure { it.printStackTraceDebug() }.getOrDefault(emptyList())
		ReleaseNotesHelper.mergeWithBundled(remoteEntries)
	}

	suspend fun fetchUpdate(): AppVersion? = withContext(Dispatchers.Default) {
		if (!isUpdateSupported()) return@withContext null

		runCatchingCancellable {
			val currentVersion = VersionId(BuildConfig.VERSION_NAME)
			val candidates = mutableListOf<AppVersion>()
			// Always check `/releases/latest` first for the authoritative latest release notes body
			fetchLatestRelease()?.let { candidates += it }
			runCatchingCancellable { getAvailableVersions() }.getOrNull()?.let { list ->
				list.forEach { v ->
					if (candidates.none { ReleaseNotesHelper.normalizeVersionKey(it.name) == ReleaseNotesHelper.normalizeVersionKey(v.name) }) {
						candidates += v
					}
				}
			}

			val available = candidates.asArrayList()
			available.sortBy { it.versionId }

			if (currentVersion.isStable && !settings.isUnstableUpdatesAllowed) {
				available.retainAll { it.versionId.isStable }
			}

			val maxVersion = available.maxByOrNull { it.versionId }
			maxVersion?.takeIf { it.versionId > currentVersion }
		}.onFailure {
			it.printStackTraceDebug()
		}.onSuccess {
			availableUpdate.value = it
		}.getOrNull()
	}

	@Suppress("KotlinConstantConditions")
	fun isUpdateSupported(): Boolean = true

	private inline fun JSONArray.find(predicate: (JSONObject) -> Boolean): JSONObject? {
		val size = length()
		for (i in 0 until size) {
			val jo = getJSONObject(i)
			if (predicate(jo)) {
				return jo
			}
		}
		return null
	}
}
