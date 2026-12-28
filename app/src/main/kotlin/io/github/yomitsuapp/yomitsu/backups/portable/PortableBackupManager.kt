package io.github.yomitsuapp.yomitsu.backups.portable

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.yomitsuapp.yomitsu.BuildConfig
import io.github.yomitsuapp.yomitsu.core.db.MangaDatabase
import io.github.yomitsuapp.yomitsu.core.db.entity.MangaEntity
import io.github.yomitsuapp.yomitsu.core.network.BaseHttpClient
import io.github.yomitsuapp.yomitsu.favourites.data.FavouriteCategoryEntity
import io.github.yomitsuapp.yomitsu.favourites.data.FavouriteEntity
import io.github.yomitsuapp.yomitsu.history.data.HistoryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

data class PortableSyncSummary(
	val favoritesCount: Int,
	val historyCount: Int,
	val categoriesCount: Int,
)

@Singleton
class PortableBackupManager @Inject constructor(
	@ApplicationContext private val context: Context,
	private val database: MangaDatabase,
	@BaseHttpClient private val okHttpClient: OkHttpClient,
) {
	private val prefs by lazy {
		context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
	}

	fun defaultFileName(now: Date = Date()): String {
		val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(now)
		return "YoMiTsu-backup-$stamp.zip"
	}

	fun getWebDavUrl(): String = prefs.getString(KEY_WEBDAV_URL, "").orEmpty()
	fun getWebDavUser(): String = prefs.getString(KEY_WEBDAV_USER, "").orEmpty()
	fun getWebDavPassword(): String = prefs.getString(KEY_WEBDAV_PASS, "").orEmpty()

	fun saveWebDavConfig(url: String, user: String, password: String) {
		prefs.edit()
			.putString(KEY_WEBDAV_URL, url.trim())
			.putString(KEY_WEBDAV_USER, user.trim())
			.putString(KEY_WEBDAV_PASS, password)
			.apply()
	}

	suspend fun buildJson(): String = withContext(Dispatchers.IO) {
		val favs = database.getFavouritesDao().findAll()
		val history = database.getHistoryDao().findAll(offset = 0, limit = 1000)
		val categories = database.getFavouriteCategoriesDao().findAll()

		val root = JSONObject()
		root.put("schemaVersion", SCHEMA_VERSION)
		root.put("appVersion", BuildConfig.VERSION_NAME)
		root.put("exportedAtEpochMs", System.currentTimeMillis())
		root.put("devicePlatform", "android")

		val favArr = JSONArray()
		favs.forEach { fm ->
			favArr.put(
				JSONObject().apply {
					put("id", fm.manga.id.toString())
					put("sourceName", fm.manga.source)
					put("title", fm.manga.title)
					put("url", fm.manga.url)
					put("publicUrl", fm.manga.publicUrl)
					put("coverUrl", fm.manga.coverUrl)
					put("worldId", fm.manga.mediaWorld.lowercase(Locale.ROOT))
					put("categoryId", fm.favourite.categoryId.toString())
					put("updatedAtMs", fm.favourite.createdAt)
				},
			)
		}
		root.put("favorites", favArr)

		val histArr = JSONArray()
		history.forEach { hm ->
			histArr.put(
				JSONObject().apply {
					put("id", hm.manga.id.toString())
					put("sourceName", hm.manga.source)
					put("title", hm.manga.title)
					put("url", hm.manga.url)
					put("publicUrl", hm.manga.publicUrl)
					put("coverUrl", hm.manga.coverUrl)
					put("worldId", hm.manga.mediaWorld.lowercase(Locale.ROOT))
					put("progress", hm.history.percent.toDouble())
					put("chapterId", hm.history.chapterId)
					put("page", hm.history.page)
					put("scroll", hm.history.scroll.toDouble())
					put("chaptersCount", hm.history.chaptersCount)
					put("updatedAtMs", hm.history.updatedAt)
				},
			)
		}
		root.put("history", histArr)

		val catArr = JSONArray()
		categories.forEach { cat ->
			catArr.put(
				JSONObject().apply {
					put("id", cat.categoryId.toString())
					put("title", cat.title)
					put("sortOrder", cat.sortKey)
					put("order", cat.order)
					put("track", cat.track)
					put("showInLib", cat.isVisibleInLibrary)
					put("updatedAtMs", cat.createdAt)
				},
			)
		}
		root.put("categories", catArr)

		root.put(
			"readerPrefs",
			JSONObject().apply {
				put("splashPresetId", prefs.getString("splashPresetId", "book_to_phone"))
				put("reduceMotion", prefs.getBoolean("reduceMotion", false))
				put("themeId", prefs.getString("themeId", "midnight_neko"))
				put("readerMode", prefs.getString("readerMode", "webtoon"))
				put("fontScale", prefs.getFloat("fontScale", 1.0f).toDouble())
				put("updatedAtMs", System.currentTimeMillis())
			},
		)
		root.toString(2)
	}

	suspend fun exportToUri(uri: Uri): Result<PortableSyncSummary> = withContext(Dispatchers.IO) {
		runCatching {
			val rawJson = buildJson()
			val parsed = JSONObject(rawJson)
			context.contentResolver.openOutputStream(uri)?.use { os ->
				ZipOutputStream(os.buffered()).use { zos ->
					zos.putNextEntry(ZipEntry(ENTRY_NAME))
					zos.write(rawJson.toByteArray(Charsets.UTF_8))
					zos.closeEntry()
				}
			} ?: error("Unable to open destination file")
			PortableSyncSummary(
				favoritesCount = parsed.optJSONArray("favorites")?.length() ?: 0,
				historyCount = parsed.optJSONArray("history")?.length() ?: 0,
				categoriesCount = parsed.optJSONArray("categories")?.length() ?: 0,
			)
		}
	}

	suspend fun importAndMergeFromUri(uri: Uri): Result<PortableSyncSummary> = withContext(Dispatchers.IO) {
		runCatching {
			val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
				?: error("Unable to open selected backup file")
			val rawJson = extractJsonFromBytes(bytes)
			mergeJsonIntoRoom(rawJson)
		}
	}

	suspend fun syncWithWebDav(): Result<PortableSyncSummary> = withContext(Dispatchers.IO) {
		runCatching {
			val base = getWebDavUrl().trim().trimEnd('/')
			require(base.startsWith("http://") || base.startsWith("https://")) {
				"Configure a valid http:// or https:// WebDAV URL first."
			}
			val targetUrl = if (base.endsWith(".json")) base else "$base/$ENTRY_NAME"
			val user = getWebDavUser()
			val pass = getWebDavPassword()
			val auth = if (user.isNotBlank() || pass.isNotBlank()) Credentials.basic(user, pass) else null

			// 1. Pull remote backup if present & merge (latest-timestamp-wins)
			val getReq = Request.Builder().url(targetUrl).get().apply {
				if (auth != null) header("Authorization", auth)
			}.build()
			runCatching {
				okHttpClient.newCall(getReq).execute().use { resp ->
					if (resp.isSuccessful) {
						val body = resp.body.string()
						if (body.isNotBlank()) mergeJsonIntoRoom(body)
					}
				}
			}

			// 2. Push unified local snapshot back to WebDAV
			val mergedJson = buildJson()
			val putReq = Request.Builder()
				.url(targetUrl)
				.put(mergedJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
				.apply { if (auth != null) header("Authorization", auth) }
				.build()
			okHttpClient.newCall(putReq).execute().use { resp ->
				check(resp.isSuccessful) { "WebDAV upload failed with HTTP ${resp.code}" }
			}
			val parsed = JSONObject(mergedJson)
			PortableSyncSummary(
				favoritesCount = parsed.optJSONArray("favorites")?.length() ?: 0,
				historyCount = parsed.optJSONArray("history")?.length() ?: 0,
				categoriesCount = parsed.optJSONArray("categories")?.length() ?: 0,
			)
		}
	}

	private fun extractJsonFromBytes(bytes: ByteArray): String {
		val isZip = bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
		if (!isZip) return bytes.toString(Charsets.UTF_8)
		ZipInputStream(bytes.inputStream()).use { zis ->
			var fallback: String? = null
			while (true) {
				val entry = zis.nextEntry ?: break
				if (entry.name == ENTRY_NAME) {
					return zis.readBytes().toString(Charsets.UTF_8)
				}
				if (fallback == null && entry.name.endsWith(".json")) {
					fallback = zis.readBytes().toString(Charsets.UTF_8)
				}
				zis.closeEntry()
			}
			return fallback ?: error("ZIP contains no portable JSON backup")
		}
	}

	private suspend fun mergeJsonIntoRoom(rawJson: String): PortableSyncSummary {
		val root = JSONObject(rawJson)
		val catDao = database.getFavouriteCategoriesDao()
		val mangaDao = database.getMangaDao()
		val favDao = database.getFavouritesDao()
		val histDao = database.getHistoryDao()

		val existingCats = catDao.findAll().associateBy { it.categoryId }
		val catArr = root.optJSONArray("categories") ?: JSONArray()
		var catCount = 0
		var fallbackCategoryId = existingCats.keys.minOrNull()
		for (i in 0 until catArr.length()) {
			val o = catArr.optJSONObject(i) ?: continue
			val cid = o.optString("id").toIntOrNull() ?: continue
			val title = o.optString("title").ifBlank { "Imported" }
			val updatedAt = o.optLong("updatedAtMs", 0L)
			val existing = existingCats[cid]
			if (existing == null || updatedAt >= existing.createdAt) {
				catDao.upsert(
					FavouriteCategoryEntity(
						categoryId = cid,
						createdAt = if (updatedAt > 0L) updatedAt else System.currentTimeMillis(),
						sortKey = o.optInt("sortOrder", i),
						title = title,
						order = o.optString("order", "NEWEST"),
						track = o.optBoolean("track", false),
						isVisibleInLibrary = o.optBoolean("showInLib", true),
						deletedAt = 0L,
					),
				)
				catCount++
			}
			if (fallbackCategoryId == null) fallbackCategoryId = cid
		}
		if (fallbackCategoryId == null) {
			val created = catDao.insert(
				FavouriteCategoryEntity(
					categoryId = 0,
					createdAt = System.currentTimeMillis(),
					sortKey = 0,
					title = "General",
					order = "NEWEST",
					track = false,
					isVisibleInLibrary = true,
					deletedAt = 0L,
				),
			)
			fallbackCategoryId = created.toInt()
		}

		val existingFavs = favDao.findAll().associateBy { "${it.manga.source.uppercase(Locale.ROOT)}::${it.manga.url}" }
		val favArr = root.optJSONArray("favorites") ?: JSONArray()
		var favMerged = 0
		for (i in 0 until favArr.length()) {
			val o = favArr.optJSONObject(i) ?: continue
			val url = o.optString("url").ifBlank { continue }
			val source = o.optString("sourceName", "UNKNOWN")
			val title = o.optString("title").ifBlank { "Untitled" }
			val updatedAt = o.optLong("updatedAtMs", 0L)
			val key = "${source.uppercase(Locale.ROOT)}::$url"
			val existing = existingFavs[key]
			if (existing == null || updatedAt >= existing.favourite.createdAt) {
				val mangaId = o.optString("id").toLongOrNull()
					?: existing?.manga?.id
					?: "$source::$url".hashCode().toLong()
				mangaDao.upsert(
					MangaEntity(
						id = mangaId,
						title = title,
						altTitles = null,
						url = url,
						publicUrl = o.optString("publicUrl", url),
						rating = -1f,
						isNsfw = false,
						contentRating = null,
						coverUrl = o.optString("coverUrl", ""),
						largeCoverUrl = null,
						state = null,
						authors = null,
						source = source,
						mediaWorld = o.optString("worldId", "COMIC").uppercase(Locale.ROOT),
					),
					null,
				)
				val catId = o.optString("categoryId").toLongOrNull()?.takeIf { it > 0L } ?: fallbackCategoryId.toLong()
				favDao.upsert(
					FavouriteEntity(
						mangaId = mangaId,
						categoryId = catId,
						sortKey = i,
						isPinned = false,
						createdAt = if (updatedAt > 0L) updatedAt else System.currentTimeMillis(),
						deletedAt = 0L,
					),
				)
				favMerged++
			}
		}

		val existingHist = histDao.findAll(0, 1000).associateBy { "${it.manga.source.uppercase(Locale.ROOT)}::${it.manga.url}" }
		val histArr = root.optJSONArray("history") ?: JSONArray()
		var histMerged = 0
		for (i in 0 until histArr.length()) {
			val o = histArr.optJSONObject(i) ?: continue
			val url = o.optString("url").ifBlank { continue }
			val source = o.optString("sourceName", "UNKNOWN")
			val title = o.optString("title").ifBlank { "Untitled" }
			val updatedAt = o.optLong("updatedAtMs", 0L)
			val key = "${source.uppercase(Locale.ROOT)}::$url"
			val existing = existingHist[key]
			if (existing == null || updatedAt >= existing.history.updatedAt) {
				val mangaId = o.optString("id").toLongOrNull()
					?: existing?.manga?.id
					?: "$source::$url".hashCode().toLong()
				mangaDao.upsert(
					MangaEntity(
						id = mangaId,
						title = title,
						altTitles = null,
						url = url,
						publicUrl = o.optString("publicUrl", url),
						rating = -1f,
						isNsfw = false,
						contentRating = null,
						coverUrl = o.optString("coverUrl", ""),
						largeCoverUrl = null,
						state = null,
						authors = null,
						source = source,
						mediaWorld = o.optString("worldId", "COMIC").uppercase(Locale.ROOT),
					),
					null,
				)
				val ts = if (updatedAt > 0L) updatedAt else System.currentTimeMillis()
				histDao.upsert(
					HistoryEntity(
						mangaId = mangaId,
						createdAt = existing?.history?.createdAt ?: ts,
						updatedAt = ts,
						chapterId = o.optLong("chapterId", 0L),
						page = o.optInt("page", 0),
						scroll = o.optDouble("scroll", 0.0).toFloat(),
						percent = o.optDouble("progress", 0.0).toFloat(),
						deletedAt = 0L,
						chaptersCount = o.optInt("chaptersCount", 0),
					),
				)
				histMerged++
			}
		}

		root.optJSONObject("readerPrefs")?.let { rp ->
			prefs.edit()
				.putString("splashPresetId", rp.optString("splashPresetId", "book_to_phone"))
				.putBoolean("reduceMotion", rp.optBoolean("reduceMotion", false))
				.putString("themeId", rp.optString("themeId", "midnight_neko"))
				.putString("readerMode", rp.optString("readerMode", "webtoon"))
				.putFloat("fontScale", rp.optDouble("fontScale", 1.0).toFloat())
				.apply()
		}
		return PortableSyncSummary(favoritesCount = favMerged, historyCount = histMerged, categoriesCount = catCount)
	}

	companion object {
		const val SCHEMA_VERSION = 1
		const val ENTRY_NAME = "yomitsu_portable_backup.json"
		private const val PREFS_NAME = "yomitsu_portable_sync"
		private const val KEY_WEBDAV_URL = "webdav_url"
		private const val KEY_WEBDAV_USER = "webdav_user"
		private const val KEY_WEBDAV_PASS = "webdav_pass"
	}
}
