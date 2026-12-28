package io.github.yomitsuapp.ios

import io.github.yomitsuapp.parsers.kmp.KmpWebDavClient
import io.github.yomitsuapp.parsers.kmp.PortableBackupJson
import io.github.yomitsuapp.parsers.kmp.PortableBackupPayload
import io.github.yomitsuapp.parsers.kmp.PortableReaderPrefs
import io.github.yomitsuapp.parsers.kmp.WebDavSyncConfig

object IosPortableSyncStore {
	private const val KEY_BACKUP_JSON = "portable_backup_json"
	private const val KEY_WEBDAV_URL = "webdav_endpoint_url"
	private const val KEY_WEBDAV_USER = "webdav_username"

	fun loadWebDavUrl(): String = getIosPref(KEY_WEBDAV_URL, "")
	fun loadWebDavUser(): String = getIosPref(KEY_WEBDAV_USER, "")
	fun saveWebDavConfig(url: String, user: String) {
		setIosPref(KEY_WEBDAV_URL, url.trim())
		setIosPref(KEY_WEBDAV_USER, user.trim())
	}

	fun buildLocalPayload(activePresetId: String): PortableBackupPayload {
		val cached = getIosPref(KEY_BACKUP_JSON, "")
		val base = if (cached.isNotBlank()) runCatching { PortableBackupJson.decode(cached) }.getOrNull() else null
		return (base ?: PortableBackupPayload(appVersion = IOS_YOMITSU_VERSION, devicePlatform = "ios")).copy(
			appVersion = IOS_YOMITSU_VERSION,
			devicePlatform = "ios",
			readerPrefs = PortableReaderPrefs(splashPresetId = activePresetId),
		)
	}

	fun exportJson(activePresetId: String): String {
		val text = PortableBackupJson.encode(buildLocalPayload(activePresetId))
		setIosPref(KEY_BACKUP_JSON, text)
		return text
	}

	fun importAndMergeJson(rawJson: String, activePresetId: String): Result<PortableBackupPayload> = runCatching {
		val remote = PortableBackupJson.decode(rawJson)
		val merged = PortableBackupJson.merge(buildLocalPayload(activePresetId), remote)
		setIosPref(KEY_BACKUP_JSON, PortableBackupJson.encode(merged))
		merged
	}

	suspend fun syncWebDav(
		endpointUrl: String,
		username: String,
		password: String,
		activePresetId: String,
	): Result<PortableBackupPayload> = runCatching {
		require(endpointUrl.startsWith("http://") || endpointUrl.startsWith("https://")) { "Invalid WebDAV URL" }
		val cfg = WebDavSyncConfig(endpointUrl = endpointUrl.trim(), username = username.trim(), password = password)
		val merged = KmpWebDavClient.syncMerge(cfg, buildLocalPayload(activePresetId))
		setIosPref(KEY_BACKUP_JSON, PortableBackupJson.encode(merged))
		merged
	}
}
