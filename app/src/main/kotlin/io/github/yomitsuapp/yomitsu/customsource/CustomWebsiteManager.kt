package io.github.yomitsuapp.yomitsu.customsource

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import io.github.yomitsuapp.yomitsu.core.network.BaseHttpClient
import io.github.yomitsuapp.yomitsu.core.network.cookies.CookieSyncHelper
import io.github.yomitsuapp.yomitsu.core.network.cookies.MutableCookieJar
import io.github.yomitsuapp.yomitsu.core.parser.bundle.ActiveParsers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import net.dankito.readability4j.Readability4J
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.jsoup.nodes.Entities
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import kotlin.coroutines.resume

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
	private val cookieJar: MutableCookieJar,
) {
	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
	private val storageFile: File by lazy { File(context.filesDir, "custom_websites.json") }
	private val _entries = MutableStateFlow<List<CustomWebsiteEntry>>(emptyList())
	val entries: StateFlow<List<CustomWebsiteEntry>> = _entries.asStateFlow()

	private val sniffer by lazy { HeadlessStreamSniffer(context) }
	private val pageFetcher by lazy { OffscreenPageFetcher(context, cookieJar) }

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
		// Perform disk I/O, registry updates, and profiling strictly off the Main thread.
		scope.launch {
			ensureLoaded()
			upsertEntry(pending)
			runProfilerSuspend(pending)
		}
		return id
	}

	fun reprofile(entryId: String) {
		scope.launch {
			ensureLoaded()
			val existing = _entries.value.firstOrNull { it.id == entryId } ?: return@launch
			val updated = existing.copy(stage = ProfileStage.PROFILING, statusText = "Analyzing site structure...")
			upsertEntry(updated)
			runProfilerSuspend(updated)
		}
	}

	fun updateSelectors(
		entryId: String,
		cardSelector: String,
		tocContainer: String,
		contentSelector: String,
	) {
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
			val updated = existing.copy(
				stage = ProfileStage.READY,
				statusText = "Ready (custom selectors)",
				ruleJson = patched.toJson().toString(),
				updatedAtMs = System.currentTimeMillis(),
			)
			upsertEntry(updated)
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

	private suspend fun runProfilerSuspend(entry: CustomWebsiteEntry) {
		val client = runCatching { okHttpProvider.get() }.getOrElse {
			OkHttpClient.Builder()
				.connectTimeout(10, TimeUnit.SECONDS)
				.readTimeout(15, TimeUnit.SECONDS)
				.build()
		}
		val profiler = UniversalSiteProfiler(
			httpClient = client,
			pageFetcher = { targetUrl -> pageFetcher.fetchRenderedHtml(targetUrl) },
		)
		val result = runCatching {
			profiler.profile(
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
		}.getOrElse { err ->
			val failedEntry = entry.copy(
				stage = ProfileStage.FAILED,
				statusText = err.message ?: "Site analysis failed.",
				updatedAtMs = System.currentTimeMillis(),
			)
			upsertEntry(failedEntry)
			return
		}
		val finalEntry = entry.copy(
			stage = result.stage,
			statusText = result.message.ifBlank { if (result.stage == ProfileStage.READY) "Ready" else result.stage.name },
			ruleJson = result.rule?.toJson()?.toString() ?: entry.ruleJson,
			updatedAtMs = System.currentTimeMillis(),
		)
		upsertEntry(finalEntry)
		syncToRegistry(_entries.value)
	}

	/**
	 * Passive offscreen WebView renderer used by [UniversalSiteProfiler] for JS/SPA pages or when
	 * static HTTP yields fewer than 3 cards. Reuses already-cleared [CookieManager] cookies and
	 * never solves, clicks, or bypasses CAPTCHAs or anti-bot challenges.
	 */
	private class OffscreenPageFetcher(
		private val appContext: Context,
		private val cookieJar: MutableCookieJar,
	) {
		@SuppressLint("SetJavaScriptEnabled")
		suspend fun fetchRenderedHtml(url: String, maxWaitMs: Long = 9_000L): String? =
			withContext(Dispatchers.Main) {
				var webView: WebView? = null
				try {
					CookieManager.getInstance().setAcceptCookie(true)
					CookieSyncHelper.flushForUrl(url, cookieJar)
					val wv = WebView(appContext).apply {
						setBackgroundColor(Color.TRANSPARENT)
						settings.apply {
							javaScriptEnabled = true
							domStorageEnabled = true
							loadsImagesAutomatically = false
							blockNetworkImage = true
							cacheMode = WebSettings.LOAD_DEFAULT
							mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
							userAgentString = UniversalSiteProfiler.DEFAULT_UA
						}
					}
					webView = wv

					val loaded = withTimeoutOrNull(7_000L) {
						suspendCancellableCoroutine { cont ->
							var resumed = false
							fun finish(ok: Boolean) {
								if (!resumed && cont.isActive) {
									resumed = true
									cont.resume(ok)
								}
							}
							wv.webViewClient = object : WebViewClient() {
								override fun onPageFinished(view: WebView?, finishedUrl: String?) {
									CookieSyncHelper.flushForUrl(finishedUrl ?: url, cookieJar)
									finish(true)
								}

								override fun onReceivedError(
									view: WebView?,
									request: WebResourceRequest?,
									error: WebResourceError?,
								) {
									if (request?.isForMainFrame == true) finish(false)
								}
							}
							wv.loadUrl(url)
						}
					} ?: false
					if (!loaded) return@withContext null

					// Passive wait for client-side SPA hydration (aborts immediately on challenge).
					val deadline = System.currentTimeMillis() + maxWaitMs
					var lastLen = 0
					var stablePolls = 0
					while (System.currentTimeMillis() < deadline) {
						delay(450L)
						val html = evalString(wv, "document.documentElement ? document.documentElement.outerHTML : ''")
						if (html.isNullOrBlank()) continue
						if (UniversalSiteProfiler.looksLikeChallenge(html)) {
							return@withContext html
						}
						if (html.length > 2_000 && html.length == lastLen) {
							stablePolls++
							if (stablePolls >= 2) {
								CookieSyncHelper.flushForUrl(wv.url ?: url, cookieJar)
								return@withContext html
							}
						} else {
							stablePolls = 0
							lastLen = html.length
						}
					}
					val finalHtml = evalString(wv, "document.documentElement ? document.documentElement.outerHTML : ''")
					CookieSyncHelper.flushForUrl(wv.url ?: url, cookieJar)
					finalHtml
				} catch (_: Throwable) {
					null
				} finally {
					runCatching {
						webView?.stopLoading()
						webView?.webViewClient = WebViewClient()
						webView?.loadUrl("about:blank")
						webView?.destroy()
					}
				}
			}

		private suspend fun evalString(wv: WebView, script: String): String? =
			suspendCancellableCoroutine { cont ->
				wv.evaluateJavascript(script) { raw ->
					val decoded = if (raw.isNullOrBlank() || raw == "null") null else {
						runCatching { JSONTokener(raw).nextValue()?.toString() }.getOrNull()
					}
					if (cont.isActive) cont.resume(decoded)
				}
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
