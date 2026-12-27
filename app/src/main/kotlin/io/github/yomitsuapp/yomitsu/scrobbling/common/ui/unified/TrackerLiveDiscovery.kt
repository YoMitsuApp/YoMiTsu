package io.github.yomitsuapp.yomitsu.scrobbling.common.ui.unified

import io.github.yomitsuapp.yomitsu.BuildConfig
import io.github.yomitsuapp.yomitsu.scrobbling.common.domain.model.ScrobblerService
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

data class LiveTrackerEntry(
	val id: String,
	val title: String,
	val subtitle: String,
	val coverUrl: String?,
	val webUrl: String,
	val scoreText: String?,
	val statusText: String?,
	val sourceLabel: String,
)

/**
 * Public discovery/search REST & GraphQL client for all 7 trackers inside `YoMiTsu Tracker → Sources`.
 * Runs strictly on `Dispatchers.IO` inside `runCatching` so unauthenticated users always see live
 * trending/popular & searchable entries instead of an empty `"There is nothing here"` placeholder.
 */
object TrackerLiveDiscovery {

	private val json = Json { ignoreUnknownKeys = true }
	private val http by lazy {
		OkHttpClient.Builder()
			.connectTimeout(10, TimeUnit.SECONDS)
			.readTimeout(12, TimeUnit.SECONDS)
			.build()
	}

	private val ua = "YoMiTsu/${BuildConfig.VERSION_NAME} (Android; Tracker)"
	private val JSON_MT = "application/json; charset=utf-8".toMediaType()

	fun fetchLiveCatalog(
		service: ScrobblerService,
		query: String = "",
		mediaFilter: String = "All", // All | Anime | Manga
	): Pair<List<LiveTrackerEntry>, String> {
		val q = query.trim()
		val wantManga = mediaFilter.equals("Manga", ignoreCase = true)
		val primary = runCatching {
			when (service) {
				ScrobblerService.KITSU -> fetchKitsu(q, wantManga)
				ScrobblerService.ANILIST -> fetchAniList(q, if (wantManga) "MANGA" else "ANIME")
				ScrobblerService.MAL -> fetchJikanMal(q, wantManga)
				ScrobblerService.SHIKIMORI -> fetchShikimori(q, wantManga)
				ScrobblerService.COMICK -> fetchComicK(q)
				ScrobblerService.MANGABAKA -> fetchMangaBaka(q)
				ScrobblerService.HARDCOVER -> fetchHardcover(q)
				else -> emptyList()
			}
		}.getOrDefault(emptyList())

		if (primary.isNotEmpty()) {
			return primary to "Live from ${service.name} API (${primary.size})"
		}
		// Transparent fallback to AniList public GraphQL if a service rate-limits, requires auth, or CF-blocks
		val fallbackType = if (wantManga || service == ScrobblerService.COMICK || service == ScrobblerService.MANGABAKA || service == ScrobblerService.HARDCOVER) "MANGA" else "ANIME"
		val fallback = runCatching { fetchAniList(q, fallbackType) }.getOrDefault(emptyList())
		return if (fallback.isNotEmpty()) {
			fallback to "${service.name} requires auth or is rate-limited • Showing live AniList $fallbackType catalog (${fallback.size})"
		} else {
			emptyList<LiveTrackerEntry>() to "Could not reach ${service.name}. Check network or tap Manage Account."
		}
	}

	private fun fetchKitsu(query: String, manga: Boolean): List<LiveTrackerEntry> {
		val kind = if (manga) "manga" else "anime"
		val url = if (query.isNotEmpty()) {
			"https://kitsu.io/api/edge/$kind?filter[text]=${enc(query)}&page[limit]=20"
		} else {
			"https://kitsu.io/api/edge/$kind?sort=popularityRank&page[limit]=20"
		}
		val req = Request.Builder()
			.url(url)
			.header("Accept", "application/vnd.api+json")
			.header("User-Agent", ua)
			.build()
		return http.newCall(req).execute().use { resp ->
			if (!resp.isSuccessful) return emptyList()
			val data = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject["data"]?.jsonArray ?: return emptyList()
			data.mapNotNull { el ->
				val obj = el.jsonObject
				val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
				val attr = obj["attributes"]?.jsonObject ?: return@mapNotNull null
				val titles = attr["titles"]?.jsonObject
				val title = attr["canonicalTitle"]?.jsonPrimitive?.contentOrNull
					?: titles?.get("en")?.jsonPrimitive?.contentOrNull
					?: titles?.get("en_jp")?.jsonPrimitive?.contentOrNull
					?: return@mapNotNull null
				val cover = attr["posterImage"]?.jsonObject?.let {
					it["medium"]?.jsonPrimitive?.contentOrNull ?: it["small"]?.jsonPrimitive?.contentOrNull
				}
				val score = formatPercentScore(attr["averageRating"]?.jsonPrimitive?.contentOrNull)
				val status = attr["status"]?.jsonPrimitive?.contentOrNull?.replaceFirstChar { it.uppercase() }
				val slug = attr["slug"]?.jsonPrimitive?.contentOrNull ?: id
				val countLabel = if (manga) {
					attr["chapterCount"]?.jsonPrimitive?.intOrNull?.let { "$it chapters" } ?: "Manga"
				} else {
					attr["episodeCount"]?.jsonPrimitive?.intOrNull?.let { "$it episodes" } ?: "Anime"
				}
				LiveTrackerEntry(
					id = "kitsu_$id",
					title = title,
					subtitle = "Kitsu • $countLabel",
					coverUrl = cover,
					webUrl = "https://kitsu.io/$kind/$slug",
					scoreText = score,
					statusText = status,
					sourceLabel = "Kitsu",
				)
			}
		}
	}

	private fun fetchAniList(query: String, mediaType: String): List<LiveTrackerEntry> {
		val gql = if (query.isNotEmpty()) {
			"""query(${'$'}s: String, ${'$'}t: MediaType) { Page(perPage: 20) { media(search: ${'$'}s, type: ${'$'}t, sort: POPULARITY_DESC) { id siteUrl title { romaji english } coverImage { large } averageScore status episodes chapters } } }"""
		} else {
			"""query(${'$'}t: MediaType) { Page(perPage: 20) { media(type: ${'$'}t, sort: POPULARITY_DESC) { id siteUrl title { romaji english } coverImage { large } averageScore status episodes chapters } } }"""
		}
		val vars = if (query.isNotEmpty()) {
			"""{"s":${jsonString(query)},"t":"$mediaType"}"""
		} else {
			"""{"t":"$mediaType"}"""
		}
		val payload = """{"query":${jsonString(gql)},"variables":$vars}"""
		val req = Request.Builder()
			.url("https://graphql.anilist.co")
			.post(payload.toRequestBody(JSON_MT))
			.header("User-Agent", ua)
			.build()
		return http.newCall(req).execute().use { resp ->
			if (!resp.isSuccessful) return emptyList()
			val arr = json.parseToJsonElement(resp.body?.string().orEmpty())
				.jsonObject["data"]?.jsonObject?.get("Page")?.jsonObject?.get("media")?.jsonArray ?: return emptyList()
			arr.mapNotNull { el ->
				val obj = el.jsonObject
				val id = obj["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
				val tObj = obj["title"]?.jsonObject
				val title = tObj?.get("english")?.jsonPrimitive?.contentOrNull
					?: tObj?.get("romaji")?.jsonPrimitive?.contentOrNull
					?: return@mapNotNull null
				val cover = obj["coverImage"]?.jsonObject?.get("large")?.jsonPrimitive?.contentOrNull
				val score = obj["averageScore"]?.jsonPrimitive?.intOrNull?.let { "$it%" }
				val status = obj["status"]?.jsonPrimitive?.contentOrNull?.replace('_', ' ')
				val count = obj["episodes"]?.jsonPrimitive?.intOrNull?.let { "$it ep" }
					?: obj["chapters"]?.jsonPrimitive?.intOrNull?.let { "$it ch" }
					?: mediaType
				LiveTrackerEntry(
					id = "anilist_$id",
					title = title,
					subtitle = "AniList • $count",
					coverUrl = cover,
					webUrl = obj["siteUrl"]?.jsonPrimitive?.contentOrNull ?: "https://anilist.co/anime/$id",
					scoreText = score,
					statusText = status,
					sourceLabel = "AniList",
				)
			}
		}
	}

	private fun fetchJikanMal(query: String, manga: Boolean): List<LiveTrackerEntry> {
		val kind = if (manga) "manga" else "anime"
		val url = if (query.isNotEmpty()) {
			"https://api.jikan.moe/v4/$kind?q=${enc(query)}&limit=20"
		} else {
			"https://api.jikan.moe/v4/top/$kind?limit=20"
		}
		val req = Request.Builder().url(url).header("User-Agent", ua).build()
		return http.newCall(req).execute().use { resp ->
			if (!resp.isSuccessful) return emptyList()
			val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject["data"]?.jsonArray ?: return emptyList()
			arr.mapNotNull { el ->
				val obj = el.jsonObject
				val id = obj["mal_id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
				val title = obj["title_english"]?.jsonPrimitive?.contentOrNull
					?: obj["title"]?.jsonPrimitive?.contentOrNull
					?: return@mapNotNull null
				val cover = obj["images"]?.jsonObject?.get("jpg")?.jsonObject?.get("image_url")?.jsonPrimitive?.contentOrNull
				val score = obj["score"]?.jsonPrimitive?.floatOrNull?.takeIf { it > 0f }?.let { formatStarScore(it.toDouble()) }
				val status = obj["status"]?.jsonPrimitive?.contentOrNull
				LiveTrackerEntry(
					id = "mal_$id",
					title = title,
					subtitle = "MyAnimeList • ${obj["type"]?.jsonPrimitive?.contentOrNull ?: kind.uppercase()}",
					coverUrl = cover,
					webUrl = obj["url"]?.jsonPrimitive?.contentOrNull ?: "https://myanimelist.net/$kind/$id",
					scoreText = score,
					statusText = status,
					sourceLabel = "MyAnimeList",
				)
			}
		}
	}

	private fun fetchShikimori(query: String, manga: Boolean): List<LiveTrackerEntry> {
		val kind = if (manga) "mangas" else "animes"
		val url = if (query.isNotEmpty()) {
			"https://shikimori.io/api/$kind?search=${enc(query)}&limit=20"
		} else {
			"https://shikimori.io/api/$kind?order=popularity&limit=20"
		}
		val req = Request.Builder().url(url).header("User-Agent", ua).build()
		return http.newCall(req).execute().use { resp ->
			if (!resp.isSuccessful) return emptyList()
			val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray
			arr.mapNotNull { el ->
				val obj = el.jsonObject
				val id = obj["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
				val title = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
				val imgPath = obj["image"]?.jsonObject?.get("original")?.jsonPrimitive?.contentOrNull
				val cover = imgPath?.let { if (it.startsWith("http")) it else "https://shikimori.io$it" }
				val rel = obj["url"]?.jsonPrimitive?.contentOrNull ?: "/$kind/$id"
				LiveTrackerEntry(
					id = "shiki_$id",
					title = title,
					subtitle = "Shikimori • ${obj["kind"]?.jsonPrimitive?.contentOrNull?.uppercase() ?: kind}",
					coverUrl = cover,
					webUrl = if (rel.startsWith("http")) rel else "https://shikimori.io$rel",
					scoreText = obj["score"]?.jsonPrimitive?.contentOrNull?.takeIf { it != "0.0" }?.let { formatSmartScore(it) },
					statusText = obj["status"]?.jsonPrimitive?.contentOrNull?.replaceFirstChar { it.uppercase() },
					sourceLabel = "Shikimori",
				)
			}
		}
	}

	private fun fetchComicK(query: String): List<LiveTrackerEntry> {
		val endpoints = if (query.isNotEmpty()) {
			listOf("https://api.comick.dev/v1.0/search?q=${enc(query)}&limit=20", "https://api.comick.fun/v1.0/search?q=${enc(query)}&limit=20")
		} else {
			listOf("https://api.comick.dev/v1.0/search?sort=view&limit=20", "https://api.comick.fun/v1.0/search?sort=view&limit=20")
		}
		for (url in endpoints) {
			val list = runCatching {
				val req = Request.Builder().url(url).header("User-Agent", ua).build()
				http.newCall(req).execute().use { resp ->
					if (!resp.isSuccessful) return@use emptyList()
					val arr = json.parseToJsonElement(resp.body?.string().orEmpty()) as? JsonArray ?: return@use emptyList()
					arr.mapNotNull { el ->
						val obj = el.jsonObject
						val slug = obj["slug"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
						val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
						val b2key = obj["md_covers"]?.jsonArray?.firstOrNull()?.jsonObject?.get("b2key")?.jsonPrimitive?.contentOrNull
						val cover = b2key?.let { "https://meo.comick.pictures/$it" }
						LiveTrackerEntry(
							id = "comick_$slug",
							title = title,
							subtitle = "ComicK • ${obj["country"]?.jsonPrimitive?.contentOrNull?.uppercase() ?: "Comic"}",
							coverUrl = cover,
							webUrl = "https://comick.io/comic/$slug",
							scoreText = formatSmartScore(obj["rating"]?.jsonPrimitive?.contentOrNull),
							statusText = null,
							sourceLabel = "ComicK",
						)
					}
				}
			}.getOrDefault(emptyList())
			if (list.isNotEmpty()) return list
		}
		return emptyList()
	}

	private fun fetchMangaBaka(query: String): List<LiveTrackerEntry> {
		val url = if (query.isNotEmpty()) {
			"https://api.mangabaka.org/v1/series/search?q=${enc(query)}&limit=20"
		} else {
			"https://api.mangabaka.org/v1/series/search?q=solo&limit=20"
		}
		val req = Request.Builder().url(url).header("User-Agent", ua).build()
		return http.newCall(req).execute().use { resp ->
			if (!resp.isSuccessful) return emptyList()
			val root = json.parseToJsonElement(resp.body?.string().orEmpty())
			val arr: JsonArray = when (root) {
				is JsonArray -> root
				is JsonObject -> root["data"]?.jsonArray ?: root["results"]?.jsonArray ?: return emptyList()
				else -> return emptyList()
			}
			arr.mapNotNull { el ->
				val obj = el.jsonObject
				val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
				val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
				LiveTrackerEntry(
					id = "mangabaka_$id",
					title = title,
					subtitle = "MangaBaka",
					coverUrl = obj["cover"]?.jsonObject?.get("raw")?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
						?: obj["cover_url"]?.jsonPrimitive?.contentOrNull,
					webUrl = "https://mangabaka.org/$id",
					scoreText = formatSmartScore(obj["rating"]?.jsonPrimitive?.contentOrNull),
					statusText = obj["status"]?.jsonPrimitive?.contentOrNull,
					sourceLabel = "MangaBaka",
				)
			}
		}
	}

	private fun fetchHardcover(query: String): List<LiveTrackerEntry> {
		// Hardcover requires bearer token on GraphQL; try unauthenticated public endpoint cleanly first
		val gql = """{ books(limit: 12) { id title } }"""
		val req = Request.Builder()
			.url("https://api.hardcover.app/v1/graphql")
			.post("""{"query":${jsonString(gql)}}""".toRequestBody(JSON_MT))
			.header("User-Agent", ua)
			.build()
		return http.newCall(req).execute().use { resp ->
			if (!resp.isSuccessful) return emptyList()
			val arr = json.parseToJsonElement(resp.body?.string().orEmpty())
				.jsonObject["data"]?.jsonObject?.get("books")?.jsonArray ?: return emptyList()
			arr.mapNotNull { el ->
				val obj = el.jsonObject
				val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
				val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
				if (query.isNotEmpty() && !title.contains(query, ignoreCase = true)) return@mapNotNull null
				LiveTrackerEntry(
					id = "hardcover_$id",
					title = title,
					subtitle = "Hardcover • Novel/Book",
					coverUrl = null,
					webUrl = "https://hardcover.app/books/$id",
					scoreText = null,
					statusText = null,
					sourceLabel = "Hardcover",
				)
			}
		}
	}

	private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

	private fun formatPercentScore(raw: String?): String? {
		val v = raw?.trim()?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: return null
		return String.format(Locale.US, "%.1f%%", v)
	}

	private fun formatStarScore(v: Double): String =
		String.format(Locale.US, "★ %.1f", v)

	private fun formatSmartScore(raw: String?): String? {
		val v = raw?.trim()?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: return null
		return if (v > 10.0) {
			String.format(Locale.US, "%.1f%%", v)
		} else {
			String.format(Locale.US, "★ %.1f", v)
		}
	}

	private val coverCache = android.util.LruCache<String, android.graphics.Bitmap>(48)

	fun fetchCoverBitmap(imageUrl: String): android.graphics.Bitmap? {
		coverCache.get(imageUrl)?.let { return it }
		return runCatching {
			val req = Request.Builder()
				.url(imageUrl)
				.header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36")
				.build()
			http.newCall(req).execute().use { resp ->
				if (!resp.isSuccessful) return null
				val bytes = resp.body?.bytes() ?: return null
				android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also { bmp ->
					coverCache.put(imageUrl, bmp)
				}
			}
		}.getOrNull()
	}

	private fun jsonString(s: String): String =
		"\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""
}
