package io.github.yomitsuapp.yomitsu.reader.video

import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.Base64
import java.util.concurrent.TimeUnit

data class ResolvedStream(
	val url: String,
	val referer: String?,
	val origin: String?,
	val userAgent: String,
	val streamKind: StreamKind,
	val label: String? = null,
)

enum class StreamKind {
	HLS,
	DASH,
	SMOOTH_STREAMING,
	PROGRESSIVE,
}

/**
 * Multi-hop ad-free stream resolver for YoMiTsu's native Media3/ExoPlayer engine.
 *
 * Unwraps up to 3 hops of iframe/player pages to extract direct playable `.m3u8`, `.mpd`,
 * `.mp4`, `.mkv`, `.webm`, or `.ts` URLs with matching `Referer`/`Origin`/`User-Agent` headers,
 * stripping ad/popunder/banner domains (including `a-ads`).
 */
object EpisodeStreamResolver {

	const val DEFAULT_MOBILE_UA =
		"Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

	val AD_HOST_KEYWORDS = listOf(
		"doubleclick",
		"googlesyndication",
		"googletagmanager",
		"google-analytics",
		"popads",
		"popcash",
		"adsterra",
		"propellerads",
		"exoclick",
		"juicyads",
		"clickadu",
		"monetag",
		"adservice",
		"trafficjunky",
		"hilltopads",
		"bet365",
		"1xbet",
		"a-ads.com",
		"acceptable.a-ads",
		"a-ads",
		"coinzilla",
		"tsyndicate",
		"onclickalgo",
		"popunder",
		"syndication",
		"/ads/",
		"banner",
	)

	private val DIRECT_MEDIA_REGEX = Regex(
		"""https?:\\?/\\?/[^"'\s<>\\)]+\.(?:m3u8|mpd|mp4|mkv|webm|ts)(?:\?[^"'\s<>\\)]*)?""",
		RegexOption.IGNORE_CASE,
	)

	private val PLAYER_CONFIG_REGEX = Regex(
		"""(?:file|src|url|hls|dash|mp4|stream_url|videoUrl|video_url)\s*["']?\s*[:=]\s*["']((?:https?:)?\\?/\\?/[^"']+\.(?:m3u8|mpd|mp4|mkv|webm|ts)(?:\?[^"']*)?)["']""",
		RegexOption.IGNORE_CASE,
	)

	private val SOURCE_TAG_REGEX = Regex(
		"""<source[^>]+src\s*=\s*["']((?:https?:)?//[^"']+)["']""",
		RegexOption.IGNORE_CASE,
	)

	private val IFRAME_SRC_REGEX = Regex(
		"""<iframe[^>]+(?:data-src|src)\s*=\s*["']((?:https?:)?//[^"']+)["']""",
		RegexOption.IGNORE_CASE,
	)

	private val ATOB_REGEX = Regex("""atob\s*\(\s*["']([A-Za-z0-9+/=_-]{16,})["']\s*\)""")

	private val DAILYMOTION_ID_REGEX = Regex(
		"""dailymotion\.com/(?:embed/)?video/([a-zA-Z0-9]+)|geo\.dailymotion\.com/player(?:/[a-zA-Z0-9_-]+)?(?:\.html)?\?(?:[^#]*&)?video=([a-zA-Z0-9]+)""",
		RegexOption.IGNORE_CASE,
	)

	private val defaultClient by lazy {
		OkHttpClient.Builder()
			.connectTimeout(8, TimeUnit.SECONDS)
			.readTimeout(12, TimeUnit.SECONDS)
			.followRedirects(true)
			.followSslRedirects(true)
			.build()
	}

	fun isAdUrl(url: String): Boolean {
		val lower = url.lowercase()
		return AD_HOST_KEYWORDS.any { lower.contains(it) }
	}

	fun detectStreamKind(url: String, contentType: String? = null): StreamKind {
		val path = url.lowercase().substringBefore('?').substringBefore('#')
		val ct = contentType.orEmpty().lowercase()
		return when {
			path.endsWith(".m3u8") || ct.contains("mpegurl") -> StreamKind.HLS
			path.endsWith(".mpd") || ct.contains("dash+xml") -> StreamKind.DASH
			path.contains(".ism/manifest") || path.endsWith(".ism") || ct.contains("vnd.ms-sstr") -> StreamKind.SMOOTH_STREAMING
			else -> StreamKind.PROGRESSIVE
		}
	}

	fun isDirectMediaUrl(url: String): Boolean {
		val path = url.lowercase().substringBefore('?').substringBefore('#')
		return path.endsWith(".m3u8") ||
			path.endsWith(".mpd") ||
			path.endsWith(".mp4") ||
			path.endsWith(".mkv") ||
			path.endsWith(".webm") ||
			path.endsWith(".ts") ||
			path.contains(".ism/manifest")
	}

	private val PLACEHOLDER_LABELS = setOf(
		"select video server", "select server", "choose server", "choose video server",
		"select player", "choose player", "select mirror", "pick server", "-- select --",
	)

	/**
	 * Preserves the exact trimmed website server label whenever provided. Falls back to host-based
	 * naming ONLY when the source page itself provided no usable label or a dropdown placeholder.
	 */
	fun resolveDisplayLabel(siteLabel: String?, url: String, index: Int = 0, qualityTag: String? = null): String {
		val cleaned = siteLabel?.replace(Regex("\\s+"), " ")?.trim()
		val hasRealLabel = !cleaned.isNullOrEmpty() &&
			!cleaned.startsWith("http", ignoreCase = true) &&
			cleaned.lowercase() !in PLACEHOLDER_LABELS
		val base = if (hasRealLabel) {
			cleaned!!
		} else {
			fallbackHostLabel(url, index)
		}
		val qual = qualityTag?.trim()?.takeIf { it.isNotEmpty() }
		return if (qual != null && !base.contains(qual, ignoreCase = true)) {
			"$base • $qual"
		} else {
			base
		}
	}

	private fun fallbackHostLabel(url: String, index: Int): String {
		val u = url.lowercase()
		val host = when {
			u.contains("dailymotion") -> "Dailymotion"
			u.contains("ok.ru") || u.contains("odnoklassniki") -> "Ok.ru"
			u.contains("odysee") -> "Odysee"
			u.contains("dtube") -> "Dtube"
			u.contains("rumble") -> "Rumble"
			u.contains("dood") -> "DoodStream"
			u.contains("streamtape") -> "StreamTape"
			u.contains("vidhide") -> "VidHide"
			u.contains("mixdrop") -> "MixDrop"
			u.contains("mp4upload") -> "MP4Upload"
			u.contains("streamwish") -> "StreamWish"
			u.contains("voe.") -> "VOE"
			else -> url.removePrefix("https://").removePrefix("http://").substringBefore("/").removePrefix("www.")
				.substringBefore('.').replaceFirstChar { it.uppercase() }.ifBlank { "Server ${index + 1}" }
		}
		return host
	}

	fun resolve(
		rawUrl: String,
		initialReferer: String? = null,
		userAgent: String = DEFAULT_MOBILE_UA,
		client: OkHttpClient = defaultClient,
		maxHops: Int = 3,
		serverLabel: String? = null,
	): ResolvedStream? {
		if (!rawUrl.startsWith("http") || isAdUrl(rawUrl)) return null
		val effectiveLabel = serverLabel?.replace(Regex("\\s+"), " ")?.trim()
			?.takeIf { it.isNotEmpty() && it.lowercase() !in PLACEHOLDER_LABELS }
		resolveDailymotionStream(rawUrl, userAgent, client, effectiveLabel)?.let { return it }
		if (isDirectMediaUrl(rawUrl)) {
			return ResolvedStream(
				url = rawUrl,
				referer = initialReferer,
				origin = extractOrigin(initialReferer ?: rawUrl),
				userAgent = userAgent,
				streamKind = detectStreamKind(rawUrl),
				label = effectiveLabel,
			)
		}

		val visited = hashSetOf<String>()
		val queue = ArrayDeque<Triple<String, String?, Int>>()
		queue.add(Triple(rawUrl, initialReferer, 0))

		while (queue.isNotEmpty()) {
			val (url, referer, depth) = queue.removeFirst()
			if (!visited.add(url) || isAdUrl(url)) continue
			val req = Request.Builder()
				.url(url)
				.header("User-Agent", userAgent)
				.header("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
				.apply {
					if (!referer.isNullOrBlank()) {
						header("Referer", referer)
						extractOrigin(referer)?.let { header("Origin", it) }
					}
				}
				.build()

			val hopResult = runCatching {
				client.newCall(req).execute().use { resp ->
					val finalUrl = resp.request.url.toString()
					val ct = resp.header("Content-Type").orEmpty()
					val ctLower = ct.lowercase()
					if (ctLower.contains("mpegurl") || ctLower.contains("dash+xml") || ctLower.startsWith("video/") || isDirectMediaUrl(finalUrl)) {
						return@use HopOutcome.Found(
							ResolvedStream(
								url = finalUrl,
								referer = referer ?: url,
								origin = extractOrigin(referer ?: url),
								userAgent = userAgent,
								streamKind = detectStreamKind(finalUrl, ct),
								label = effectiveLabel,
							),
						)
					}
					val body = resp.body?.string().orEmpty()
					if (body.isBlank()) return@use HopOutcome.None

					val directCandidate = extractDirectMediaFromBody(body, finalUrl)
					if (directCandidate != null) {
						return@use HopOutcome.Found(
							ResolvedStream(
								url = directCandidate,
								referer = finalUrl,
								origin = extractOrigin(finalUrl),
								userAgent = userAgent,
								streamKind = detectStreamKind(directCandidate),
								label = effectiveLabel,
							),
						)
					}

					if (depth < maxHops) {
						val nested = extractNestedEmbedUrls(body, finalUrl)
						return@use HopOutcome.Nested(finalUrl, nested)
					}
					HopOutcome.None
				}
			}.getOrDefault(HopOutcome.None)

			when (hopResult) {
				is HopOutcome.Found -> return hopResult.stream
				is HopOutcome.Nested -> {
					hopResult.urls.take(4).forEach { nextUrl ->
						if (nextUrl !in visited && !isAdUrl(nextUrl)) {
							queue.add(Triple(nextUrl, hopResult.parentUrl, depth + 1))
						}
					}
				}
				HopOutcome.None -> Unit
			}
		}
		return null
	}

	private sealed interface HopOutcome {
		data class Found(val stream: ResolvedStream) : HopOutcome
		data class Nested(val parentUrl: String, val urls: List<String>) : HopOutcome
		data object None : HopOutcome
	}

	internal fun extractDirectMediaFromBody(body: String, baseUrl: String): String? {
		val candidates = linkedSetOf<String>()

		PLAYER_CONFIG_REGEX.findAll(body).forEach { m ->
			normalizeUrl(m.groupValues[1], baseUrl)?.let(candidates::add)
		}
		SOURCE_TAG_REGEX.findAll(body).forEach { m ->
			normalizeUrl(m.groupValues[1], baseUrl)?.takeIf(::isDirectMediaUrl)?.let(candidates::add)
		}
		DIRECT_MEDIA_REGEX.findAll(body).forEach { m ->
			normalizeUrl(m.value, baseUrl)?.let(candidates::add)
		}
		ATOB_REGEX.findAll(body).forEach { m ->
			decodeBase64(m.groupValues[1])?.let { decoded ->
				DIRECT_MEDIA_REGEX.findAll(decoded).forEach { dm ->
					normalizeUrl(dm.value, baseUrl)?.let(candidates::add)
				}
			}
		}

		// Prefer adaptive manifests (.m3u8 / .mpd) first, then MP4/MKV/WEBM, then TS segments
		return candidates.filterNot(::isAdUrl)
			.sortedBy { url ->
				val p = url.lowercase().substringBefore('?')
				when {
					p.endsWith(".m3u8") -> 0
					p.endsWith(".mpd") -> 1
					p.endsWith(".mp4") -> 2
					p.endsWith(".mkv") || p.endsWith(".webm") -> 3
					else -> 4
				}
			}
			.firstOrNull()
	}

	private fun extractNestedEmbedUrls(body: String, baseUrl: String): List<String> {
		val out = linkedSetOf<String>()
		IFRAME_SRC_REGEX.findAll(body).forEach { m ->
			normalizeUrl(m.groupValues[1], baseUrl)?.takeIf { !isAdUrl(it) }?.let(out::add)
		}
		return out.toList()
	}

	private fun decodeBase64(raw: String): String? = runCatching {
		val normalized = raw.replace('-', '+').replace('_', '/')
		val padded = when (normalized.length % 4) {
			2 -> "$normalized=="
			3 -> "$normalized="
			else -> normalized
		}
		String(Base64.getDecoder().decode(padded), Charsets.UTF_8)
	}.getOrNull()

	private fun normalizeUrl(raw: String, baseUrl: String): String? {
		val cleaned = raw.trim().replace("\\/", "/").replace("&amp;", "&")
		if (cleaned.isEmpty() || cleaned.startsWith("javascript:") || cleaned.startsWith("data:") || cleaned.startsWith("#")) {
			return null
		}
		return when {
			cleaned.startsWith("http://") || cleaned.startsWith("https://") -> cleaned
			cleaned.startsWith("//") -> "https:$cleaned"
			else -> runCatching { URI(baseUrl).resolve(cleaned).toString() }.getOrNull()
		}
	}

	internal fun extractDailymotionVideoId(url: String): String? {
		val match = DAILYMOTION_ID_REGEX.find(url) ?: return null
		return match.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() }
			?: match.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }
	}

	private fun resolveDailymotionStream(
		rawUrl: String,
		userAgent: String,
		client: OkHttpClient,
		serverLabel: String? = null,
	): ResolvedStream? {
		val videoId = extractDailymotionVideoId(rawUrl) ?: return null
		val metaUrl = "https://www.dailymotion.com/player/metadata/video/$videoId"
		val req = Request.Builder()
			.url(metaUrl)
			.header("User-Agent", userAgent)
			.header("Referer", "https://www.dailymotion.com/")
			.header("Origin", "https://www.dailymotion.com")
			.header("Accept", "application/json")
			.build()
		return runCatching {
			client.newCall(req).execute().use { resp ->
				if (!resp.isSuccessful) return@use null
				val body = resp.body?.string().orEmpty()
				val m3u8 = Regex("""https?:\\?/\\?/[^"'\s]+\.m3u8[^"'\s]*""", RegexOption.IGNORE_CASE)
					.find(body)?.value?.replace("\\/", "/") ?: return@use null
				ResolvedStream(
					url = m3u8,
					referer = "https://www.dailymotion.com/",
					origin = "https://www.dailymotion.com",
					userAgent = userAgent,
					streamKind = StreamKind.HLS,
					label = serverLabel,
				)
			}
		}.getOrNull()
	}

	fun embedHeadersFor(url: String, episodeReferer: String?): Map<String, String> {
		val lower = url.lowercase()
		val referer = when {
			lower.contains("dailymotion.com") || lower.contains("dmcdn.net") -> "https://www.dailymotion.com/"
			!episodeReferer.isNullOrBlank() -> episodeReferer
			else -> extractOrigin(url)?.plus("/")
		}
		val origin = referer?.let(::extractOrigin)
		return buildMap {
			if (!referer.isNullOrBlank()) put("Referer", referer)
			if (!origin.isNullOrBlank()) put("Origin", origin)
		}
	}

	private fun extractOrigin(url: String): String? = runCatching {
		val uri = URI(url)
		if (uri.scheme != null && uri.host != null) "${uri.scheme}://${uri.host}" else null
	}.getOrNull()
}
