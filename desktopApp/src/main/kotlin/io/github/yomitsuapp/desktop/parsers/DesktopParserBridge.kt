package io.github.yomitsuapp.desktop.parsers

import io.github.yomitsuapp.desktop.model.DesktopWorld
import io.github.yomitsuapp.desktop.model.YOMITSU_LATEST_RELEASE_API
import io.github.yomitsuapp.desktop.model.YOMITSU_PUBLIC_SPONSORS_JSON
import io.github.yomitsuapp.desktop.model.YOMITSU_VERSION
import io.github.yomitsuapp.parsers.MangaLoaderContext
import io.github.yomitsuapp.parsers.MangaParser
import io.github.yomitsuapp.parsers.ParsersBundle
import io.github.yomitsuapp.parsers.bitmap.Bitmap
import io.github.yomitsuapp.parsers.bitmap.Rect
import io.github.yomitsuapp.parsers.config.ConfigKey
import io.github.yomitsuapp.parsers.config.MangaSourceConfig
import io.github.yomitsuapp.parsers.core.ParsersBundleImpl
import io.github.yomitsuapp.parsers.registry.ConfigurableParserMangaSource
import io.github.yomitsuapp.parsers.registry.ConfigurableSourceRegistryLoader
import io.github.yomitsuapp.parsers.model.ContentType
import io.github.yomitsuapp.parsers.model.Manga
import io.github.yomitsuapp.parsers.model.MangaChapter
import io.github.yomitsuapp.parsers.model.MangaListFilter
import io.github.yomitsuapp.parsers.model.MangaPage
import io.github.yomitsuapp.parsers.model.MangaSource
import io.github.yomitsuapp.parsers.model.MediaDomain
import io.github.yomitsuapp.parsers.model.ParserMangaSource
import io.github.yomitsuapp.parsers.model.SortOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO

private class DesktopBitmap(val image: BufferedImage) : Bitmap {
	override val width: Int get() = image.width
	override val height: Int get() = image.height

	override fun drawBitmap(sourceBitmap: Bitmap, src: Rect, dst: Rect) {
		val srcImg = (sourceBitmap as? DesktopBitmap)?.image ?: return
		val g = image.createGraphics()
		try {
			g.drawImage(
				srcImg,
				dst.left, dst.top, dst.right, dst.bottom,
				src.left, src.top, src.right, src.bottom,
				null,
			)
		} finally {
			g.dispose()
		}
	}
}

private class InMemoryDesktopCookieJar : CookieJar {
	private val store = ConcurrentHashMap<String, MutableList<Cookie>>()

	override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
		val list = store.getOrPut(url.host) { mutableListOf() }
		synchronized(list) {
			for (c in cookies) {
				list.removeAll { it.name == c.name && it.path == c.path }
				list.add(c)
			}
		}
	}

	override fun loadForRequest(url: HttpUrl): List<Cookie> {
		val list = store[url.host] ?: return emptyList()
		val now = System.currentTimeMillis()
		return synchronized(list) {
			list.removeAll { it.expiresAt < now }
			list.filter { it.matches(url) }
		}
	}
}

private object DefaultSourceConfig : MangaSourceConfig {
	override fun <T> get(key: ConfigKey<T>): T = key.defaultValue
}

object DesktopParserBridge : MangaLoaderContext() {

	private const val DESKTOP_UA =
		"Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

	override val cookieJar: CookieJar = InMemoryDesktopCookieJar()

	@Volatile
	private var cachedRegistryVersion: Long = -1L

	@Volatile
	private var cachedCompositeBundle: ParsersBundle = ParsersBundleImpl

	override val parsers: ParsersBundle
		get() {
			val ver = runCatching { ConfigurableSourceRegistryLoader.version }.getOrDefault(-1L)
			if (ver < 0L) return ParsersBundleImpl
			if (ver != cachedRegistryVersion) {
				synchronized(this) {
					if (ver != cachedRegistryVersion) {
						cachedCompositeBundle = runCatching {
							ConfigurableSourceRegistryLoader.createCompositeBundle(ParsersBundleImpl)
						}.getOrDefault(ParsersBundleImpl)
						cachedRegistryVersion = ver
					}
				}
			}
			return cachedCompositeBundle
		}

	override val httpClient: OkHttpClient = OkHttpClient.Builder()
		.cookieJar(cookieJar)
		.connectTimeout(15, TimeUnit.SECONDS)
		.readTimeout(25, TimeUnit.SECONDS)
		.writeTimeout(15, TimeUnit.SECONDS)
		.followRedirects(true)
		.build()

	private val maxCacheBytes = 48L * 1024L * 1024L
	private var cachedBytesTotal = 0L
	private val imageCache = object : LinkedHashMap<String, ByteArray>(48, 0.75f, true) {
		override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>?): Boolean {
			val shouldRemove = size > 64 || cachedBytesTotal > maxCacheBytes
			if (shouldRemove && eldest != null) {
				cachedBytesTotal = (cachedBytesTotal - eldest.value.size).coerceAtLeast(0L)
			}
			return shouldRemove
		}
	}
	private val refererCache = ConcurrentHashMap<String, String>()

	override suspend fun evaluateJs(script: String): String? = null

	override suspend fun evaluateJs(baseUrl: String, script: String, timeout: Long): String? = null

	override fun getConfig(source: MangaSource): MangaSourceConfig = DefaultSourceConfig

	override fun getDefaultUserAgent(): String = DESKTOP_UA

	override fun getPreferredLocales(): List<Locale> = listOf(Locale.ENGLISH, Locale.getDefault())

	override fun redrawImageResponse(response: Response, redraw: (Bitmap) -> Bitmap): Response {
		val srcImg = response.body.byteStream().use { ImageIO.read(it) }
			?: return response
		val outImg = (redraw(DesktopBitmap(srcImg)) as DesktopBitmap).image
		val baos = ByteArrayOutputStream()
		ImageIO.write(outImg, "png", baos)
		return response.newBuilder()
			.body(baos.toByteArray().toResponseBody("image/png".toMediaTypeOrNull()))
			.build()
	}

	override fun createBitmap(width: Int, height: Int): Bitmap =
		DesktopBitmap(BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB))

	@Volatile
	private var cachedRevision: String? = null

	@Volatile
	private var cachedSortedSources: List<ParserMangaSource> = emptyList()

	val allSources: List<ParserMangaSource>
		get() {
			val bundle = parsers
			val rev = runCatching { bundle.revision }.getOrDefault(ParsersBundleImpl.revision)
			if (rev != cachedRevision) {
				synchronized(this) {
					if (rev != cachedRevision) {
						cachedSortedSources = runCatching {
							bundle.sources.sortedWith(
								compareBy<ParserMangaSource> { it.isBroken }.thenBy { it.title.lowercase() },
							)
						}.getOrElse {
							ParsersBundleImpl.sources.sortedWith(
								compareBy<ParserMangaSource> { it.isBroken }.thenBy { it.title.lowercase() },
							)
						}
						cachedRevision = rev
					}
				}
			}
			return cachedSortedSources
		}

	fun isNsfw(source: ParserMangaSource): Boolean =
		source.contentType == ContentType.HENTAI ||
			(source as? ConfigurableParserMangaSource)?.isNsfw == true ||
			runCatching { ConfigurableSourceRegistryLoader.isNsfw(source.name) }.getOrDefault(false)

	fun sourcesForWorld(world: DesktopWorld, includeNsfw: Boolean = true): List<ParserMangaSource> {
		val pool = if (includeNsfw) allSources else allSources.filterNot(::isNsfw)
		return when (world) {
			DesktopWorld.MAIN, DesktopWorld.TRACKER -> pool
			DesktopWorld.ONE_NOVEL -> pool.filter { src ->
				val upper = src.name.uppercase()
				upper.contains("ONENOVEL") || upper.contains("MTLWORLD") || upper.contains("SHADOWKNIGHT") || upper == "QIDIAN"
			}.ifEmpty { pool.filter { it.mediaDomain == MediaDomain.NOVEL } }
			else -> {
				val domain = world.mediaDomain ?: return pool
				pool.filter { it.mediaDomain == domain }
			}
		}
	}

	fun worldForSource(source: ParserMangaSource): DesktopWorld {
		val upper = source.name.uppercase()
		if (upper.contains("ONENOVEL") || upper.contains("MTLWORLD") || upper.contains("SHADOWKNIGHT")) {
			return DesktopWorld.ONE_NOVEL
		}
		return when (source.mediaDomain) {
			MediaDomain.NOVEL -> DesktopWorld.NOVEL
			MediaDomain.ANIME -> DesktopWorld.ANIME
			MediaDomain.DONGHUA -> DesktopWorld.DONGHUA
			MediaDomain.DRAMA -> DesktopWorld.DRAMA
			MediaDomain.COMIC -> DesktopWorld.COMIC
		}
	}

	fun countSourcesByWorld(includeNsfw: Boolean = true): Map<DesktopWorld, Int> =
		DesktopWorld.entries.associateWith { sourcesForWorld(it, includeNsfw = includeNsfw).size }

	private fun parserFor(source: ParserMangaSource): MangaParser = newParserInstance(source)

	fun refererForSource(source: ParserMangaSource): String? = refererCache.getOrPut(source.name) {
		runCatching { "https://${parserFor(source).domain}/" }.getOrDefault("")
	}.takeIf { it.isNotBlank() }

	suspend fun prefetchPages(source: ParserMangaSource, pages: List<MangaPage>) = withContext(Dispatchers.IO) {
		val ref = refererForSource(source)
		for (p in pages) {
			runCatching {
				val resolved = parserFor(source).getPageUrl(p)
				if (resolved.startsWith("http") && !resolved.contains(".m3u8") && !resolved.contains(".mp4")) {
					fetchImageBytes(resolved, ref)
				}
			}
		}
	}

	suspend fun loadCatalog(
		source: ParserMangaSource,
		query: String = "",
		offset: Int = 0,
	): Result<List<Manga>> = withContext(Dispatchers.IO) {
		runCatching {
			val parser = parserFor(source)
			val orders = parser.availableSortOrders
			val preferred = when {
				query.isNotBlank() && SortOrder.RELEVANCE in orders -> SortOrder.RELEVANCE
				SortOrder.POPULARITY in orders -> SortOrder.POPULARITY
				SortOrder.UPDATED in orders -> SortOrder.UPDATED
				else -> orders.first()
			}
			val filter = if (query.isBlank()) MangaListFilter.EMPTY else MangaListFilter(query = query.trim())
			parser.getList(offset = offset, order = preferred, filter = filter)
		}
	}

	suspend fun loadDetails(source: ParserMangaSource, manga: Manga): Result<Manga> = withContext(Dispatchers.IO) {
		runCatching {
			parserFor(source).getDetails(manga)
		}
	}

	suspend fun loadPages(source: ParserMangaSource, chapter: MangaChapter): Result<List<MangaPage>> =
		withContext(Dispatchers.IO) {
			runCatching {
				parserFor(source).getPages(chapter)
			}
		}

	suspend fun resolvePageUrl(source: ParserMangaSource, page: MangaPage): Result<String> =
		withContext(Dispatchers.IO) {
			runCatching {
				parserFor(source).getPageUrl(page)
			}
		}

	suspend fun fetchImageBytes(url: String, referer: String? = null): ByteArray? = withContext(Dispatchers.IO) {
		if (url.isBlank()) return@withContext null
		synchronized(imageCache) { imageCache[url] }?.let { return@withContext it }
		runCatching {
			val req = Request.Builder()
				.url(url)
				.header("User-Agent", DESKTOP_UA)
				.apply {
					if (!referer.isNullOrBlank()) header("Referer", referer)
				}
				.build()
			httpClient.newCall(req).execute().use { resp ->
				if (!resp.isSuccessful) return@use null
				val rawBytes = resp.body.bytes()
				val bytes = if (url.contains("ym_ocr_ch=")) {
					DesktopManhuarmCompositor.compositeForPageUrl(url, rawBytes, httpClient)
				} else {
					rawBytes
				}
				if (bytes.isNotEmpty() && bytes.size <= 10 * 1024 * 1024) {
					synchronized(imageCache) {
						val prev = imageCache.put(url, bytes)
						if (prev != null) cachedBytesTotal -= prev.size
						cachedBytesTotal += bytes.size
					}
				}
				bytes.takeIf { it.isNotEmpty() }
			}
		}.getOrNull()
	}

	suspend fun verifyPublicSponsor(usernameInput: String): Result<String?> = withContext(Dispatchers.IO) {
		val username = usernameInput.trim().removePrefix("@")
		if (username.isBlank()) return@withContext Result.success(null)
		runCatching {
			val req = Request.Builder()
				.url(YOMITSU_PUBLIC_SPONSORS_JSON)
				.header("Accept", "application/json")
				.header("User-Agent", "YoMiTsu-Desktop/$YOMITSU_VERSION")
				.build()
			httpClient.newCall(req).execute().use { resp ->
				if (!resp.isSuccessful) return@use null
				val root = JSONObject(resp.body.string())
				val arr = root.optJSONArray("sponsors") ?: return@use null
				for (i in 0 until arr.length()) {
					val item = arr.optJSONObject(i) ?: continue
					val login = item.optString("username").ifBlank { item.optString("login") }
					if (login.equals(username, ignoreCase = true)) {
						return@use item.optString("tier").ifBlank { "GitHub Sponsor" }
					}
				}
				null
			}
		}
	}

	suspend fun checkLatestRelease(): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
		runCatching {
			val req = Request.Builder()
				.url(YOMITSU_LATEST_RELEASE_API)
				.header("Accept", "application/vnd.github+json")
				.header("User-Agent", "YoMiTsu-Desktop/$YOMITSU_VERSION")
				.build()
			httpClient.newCall(req).execute().use { resp ->
				if (!resp.isSuccessful) error("HTTP ${resp.code}")
				val json = JSONObject(resp.body.string())
				val tag = json.optString("tag_name", "v$YOMITSU_VERSION")
				val url = json.optString("html_url", "https://github.com/YoMitsuApp/YoMiTsu/releases")
				tag to url
			}
		}
	}
}
