package io.github.yomitsuapp.desktop.sync

import io.github.yomitsuapp.desktop.model.DesktopPrefsState
import io.github.yomitsuapp.desktop.model.SavedSeriesEntry
import io.github.yomitsuapp.desktop.model.YOMITSU_VERSION
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

const val PORTABLE_BACKUP_SCHEMA_VERSION = 1
const val PORTABLE_BACKUP_ENTRY_NAME = "yomitsu_portable_backup.json"

data class PortableBackupBundle(
	val schemaVersion: Int = PORTABLE_BACKUP_SCHEMA_VERSION,
	val appVersion: String = YOMITSU_VERSION,
	val exportedAtEpochMs: Long = System.currentTimeMillis(),
	val devicePlatform: String = "desktop",
	val favorites: List<SavedSeriesEntry> = emptyList(),
	val history: List<SavedSeriesEntry> = emptyList(),
	val splashPresetId: String = "book_to_phone",
	val reduceMotion: Boolean = false,
	val prefsUpdatedAtMs: Long = 0L,
)

data class DesktopWebDavConfig(
	val endpointUrl: String = "",
	val username: String = "",
	val password: String = "",
	val remoteFileName: String = PORTABLE_BACKUP_ENTRY_NAME,
) {
	fun targetUrl(): String {
		val base = endpointUrl.trim().trimEnd('/')
		return if (base.endsWith(".json")) base else "$base/$remoteFileName"
	}

	fun authHeader(): String? {
		if (username.isBlank() && password.isBlank()) return null
		val raw = "$username:$password".toByteArray(Charsets.UTF_8)
		return "Basic ${Base64.getEncoder().encodeToString(raw)}"
	}
}

object DesktopPortableSync {
	val backupsDir: File
		get() = File(System.getProperty("user.home"), ".yomitsu/backups").also { it.mkdirs() }

	fun defaultBackupFileName(date: LocalDate = LocalDate.now()): String =
		"YoMiTsu-backup-${date.format(DateTimeFormatter.BASIC_ISO_DATE)}.zip"

	fun encodeJson(bundle: PortableBackupBundle): String {
		val root = JSONObject()
		root.put("schemaVersion", bundle.schemaVersion)
		root.put("appVersion", bundle.appVersion)
		root.put("exportedAtEpochMs", bundle.exportedAtEpochMs)
		root.put("devicePlatform", bundle.devicePlatform)

		val favArr = JSONArray()
		bundle.favorites.forEach { favArr.put(entryToJson(it)) }
		root.put("favorites", favArr)

		val histArr = JSONArray()
		bundle.history.forEach { histArr.put(entryToJson(it)) }
		root.put("history", histArr)

		root.put("categories", JSONArray())

		val prefsObj = JSONObject()
		prefsObj.put("splashPresetId", bundle.splashPresetId)
		prefsObj.put("reduceMotion", bundle.reduceMotion)
		prefsObj.put("themeId", "midnight_neko")
		prefsObj.put("readerMode", "webtoon")
		prefsObj.put("fontScale", 1.0)
		prefsObj.put("updatedAtMs", bundle.prefsUpdatedAtMs)
		root.put("readerPrefs", prefsObj)
		return root.toString(2)
	}

	fun decodeJson(rawJson: String): PortableBackupBundle {
		val root = JSONObject(rawJson)
		val prefs = root.optJSONObject("readerPrefs")
		return PortableBackupBundle(
			schemaVersion = root.optInt("schemaVersion", PORTABLE_BACKUP_SCHEMA_VERSION),
			appVersion = root.optString("appVersion", YOMITSU_VERSION),
			exportedAtEpochMs = root.optLong("exportedAtEpochMs", 0L),
			devicePlatform = root.optString("devicePlatform", "unknown"),
			favorites = parseEntryArray(root.optJSONArray("favorites")),
			history = parseEntryArray(root.optJSONArray("history")),
			splashPresetId = prefs?.optString("splashPresetId", "book_to_phone") ?: "book_to_phone",
			reduceMotion = prefs?.optBoolean("reduceMotion", false) ?: false,
			prefsUpdatedAtMs = prefs?.optLong("updatedAtMs", 0L) ?: 0L,
		)
	}

	fun merge(local: PortableBackupBundle, remote: PortableBackupBundle): PortableBackupBundle {
		val favMap = LinkedHashMap<String, SavedSeriesEntry>()
		(local.favorites + remote.favorites).forEach { e ->
			val key = "${e.sourceName.uppercase()}::${e.url}"
			val cur = favMap[key]
			if (cur == null || e.timestampMs >= cur.timestampMs) favMap[key] = e
		}
		val histMap = LinkedHashMap<String, SavedSeriesEntry>()
		(local.history + remote.history).forEach { e ->
			val key = "${e.sourceName.uppercase()}::${e.url}"
			val cur = histMap[key]
			if (cur == null || e.timestampMs >= cur.timestampMs) histMap[key] = e
		}
		val useRemotePrefs = remote.prefsUpdatedAtMs > local.prefsUpdatedAtMs
		return PortableBackupBundle(
			schemaVersion = maxOf(local.schemaVersion, remote.schemaVersion, PORTABLE_BACKUP_SCHEMA_VERSION),
			appVersion = if (remote.exportedAtEpochMs > local.exportedAtEpochMs) remote.appVersion else local.appVersion,
			exportedAtEpochMs = maxOf(local.exportedAtEpochMs, remote.exportedAtEpochMs),
			devicePlatform = local.devicePlatform,
			favorites = favMap.values.sortedByDescending { it.timestampMs },
			history = histMap.values.sortedByDescending { it.timestampMs },
			splashPresetId = if (useRemotePrefs) remote.splashPresetId else local.splashPresetId,
			reduceMotion = if (useRemotePrefs) remote.reduceMotion else local.reduceMotion,
			prefsUpdatedAtMs = maxOf(local.prefsUpdatedAtMs, remote.prefsUpdatedAtMs),
		)
	}

	fun exportZip(
		favorites: List<SavedSeriesEntry>,
		history: List<SavedSeriesEntry>,
		prefs: DesktopPrefsState,
		outputFile: File = File(backupsDir, defaultBackupFileName()),
	): File {
		val bundle = PortableBackupBundle(
			exportedAtEpochMs = System.currentTimeMillis(),
			favorites = favorites,
			history = history,
			splashPresetId = prefs.splash.presetId,
			reduceMotion = prefs.splash.reduceMotion,
			prefsUpdatedAtMs = System.currentTimeMillis(),
		)
		val jsonBytes = encodeJson(bundle).toByteArray(Charsets.UTF_8)
		outputFile.parentFile?.mkdirs()
		ZipOutputStream(outputFile.outputStream().buffered()).use { zos ->
			zos.putNextEntry(ZipEntry(PORTABLE_BACKUP_ENTRY_NAME))
			zos.write(jsonBytes)
			zos.closeEntry()
		}
		return outputFile
	}

	fun importFile(file: File): PortableBackupBundle {
		val jsonText = if (file.extension.equals("zip", ignoreCase = true)) {
			ZipFile(file).use { zf ->
				val entry = zf.getEntry(PORTABLE_BACKUP_ENTRY_NAME)
					?: zf.entries().asSequence().firstOrNull { it.name.endsWith(".json") }
					?: error("No portable JSON backup found inside ${file.name}")
				zf.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
			}
		} else {
			file.readText(Charsets.UTF_8)
		}
		return decodeJson(jsonText)
	}

	fun syncWithWebDav(config: DesktopWebDavConfig, local: PortableBackupBundle): Result<PortableBackupBundle> = runCatching {
		val url = config.targetUrl()
		require(url.startsWith("http://") || url.startsWith("https://")) { "Invalid WebDAV URL" }
		val auth = config.authHeader()

		val remote = runCatching {
			val conn = (URL(url).openConnection() as HttpURLConnection).apply {
				requestMethod = "GET"
				connectTimeout = 12_000
				readTimeout = 20_000
				setRequestProperty("Accept", "application/json")
				if (auth != null) setRequestProperty("Authorization", auth)
			}
			try {
				if (conn.responseCode in 200..299) {
					decodeJson(conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
				} else null
			} finally {
				conn.disconnect()
			}
		}.getOrNull()

		val merged = if (remote != null) merge(local, remote) else local
		val payload = encodeJson(merged).toByteArray(Charsets.UTF_8)
		val putConn = (URL(url).openConnection() as HttpURLConnection).apply {
			requestMethod = "PUT"
			doOutput = true
			connectTimeout = 12_000
			readTimeout = 25_000
			setRequestProperty("Content-Type", "application/json; charset=utf-8")
			if (auth != null) setRequestProperty("Authorization", auth)
		}
		try {
			putConn.outputStream.use { it.write(payload) }
			val code = putConn.responseCode
			check(code in 200..299) { "WebDAV PUT failed with HTTP $code" }
		} finally {
			putConn.disconnect()
		}
		merged
	}

	private fun entryToJson(entry: SavedSeriesEntry): JSONObject = JSONObject().apply {
		put("id", entry.id.toString())
		put("sourceName", entry.sourceName)
		put("sourceTitle", entry.sourceTitle)
		put("worldId", entry.worldId)
		put("title", entry.title)
		put("url", entry.url)
		put("publicUrl", entry.publicUrl)
		entry.coverUrl?.let { put("coverUrl", it) }
		entry.lastChapterTitle?.let { put("lastChapterTitle", it) }
		put("updatedAtMs", entry.timestampMs)
	}

	private fun parseEntryArray(arr: JSONArray?): List<SavedSeriesEntry> {
		if (arr == null) return emptyList()
		val out = mutableListOf<SavedSeriesEntry>()
		for (i in 0 until arr.length()) {
			val o = arr.optJSONObject(i) ?: continue
			val url = o.optString("url").ifBlank { continue }
			val title = o.optString("title").ifBlank { "Untitled" }
			val id = o.optString("id").toLongOrNull() ?: url.hashCode().toLong()
			out += SavedSeriesEntry(
				id = id,
				sourceName = o.optString("sourceName", "UNKNOWN"),
				sourceTitle = o.optString("sourceTitle", o.optString("sourceName", "Unknown")),
				worldId = o.optString("worldId", "comic"),
				title = title,
				url = url,
				publicUrl = o.optString("publicUrl", url),
				coverUrl = o.optString("coverUrl").ifBlank { null },
				lastChapterTitle = o.optString("lastChapterTitle").ifBlank { null },
				timestampMs = o.optLong("updatedAtMs", 0L),
			)
		}
		return out
	}

	@Suppress("unused")
	fun zipBytes(bundle: PortableBackupBundle): ByteArray {
		val baos = ByteArrayOutputStream()
		ZipOutputStream(baos).use { zos ->
			zos.putNextEntry(ZipEntry(PORTABLE_BACKUP_ENTRY_NAME))
			zos.write(encodeJson(bundle).toByteArray(Charsets.UTF_8))
			zos.closeEntry()
		}
		return baos.toByteArray()
	}
}
