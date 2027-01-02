package io.github.yomitsuapp.desktop.telemetry

import io.github.yomitsuapp.desktop.model.DesktopPaths
import io.github.yomitsuapp.desktop.model.YOMITSU_VERSION
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.Properties
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Anonymous Desktop install & 24-hour heartbeat reporter using `TELEMETRY_RELAY_URL` env/config.
 * Safely no-ops if unset; never contains raw Telegram bot tokens or chat IDs.
 */
object DesktopInstallTelemetryManager {

	private const val HEARTBEAT_INTERVAL_MS = 24L * 60L * 60L * 1000L
	private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
	private val stateFile: File get() = File(DesktopPaths.dataDir, "install_telemetry_state.json")
	private val configFile: File get() = File(DesktopPaths.dataDir, "telemetry.properties")

	private val http by lazy {
		OkHttpClient.Builder()
			.connectTimeout(8, TimeUnit.SECONDS)
			.readTimeout(10, TimeUnit.SECONDS)
			.build()
	}

	private fun resolveRelayUrl(): String {
		System.getenv("TELEMETRY_RELAY_URL")?.trim()?.takeIf { it.isNotEmpty() }?.let { return it.trimEnd('/') }
		if (configFile.exists()) {
			val props = Properties()
			runCatching { configFile.inputStream().use { props.load(it) } }
			props.getProperty("telemetry_relay_url")?.trim()?.takeIf { it.isNotEmpty() }?.let { return it.trimEnd('/') }
		}
		return ""
	}

	fun detectPlatformName(): String {
		val os = System.getProperty("os.name").orEmpty().lowercase()
		return when {
			os.contains("win") -> "Windows"
			os.contains("mac") || os.contains("darwin") -> "macOS"
			else -> "Linux"
		}
	}

	suspend fun reportOnLaunch(activePanel: String = "Comic", nowMs: Long = System.currentTimeMillis()) =
		withContext(Dispatchers.IO) {
			val baseUrl = resolveRelayUrl()
			if (baseUrl.isEmpty()) return@withContext
			val state = loadState()
			val payload = JSONObject()
				.put("installId", state.optString("installId"))
				.put("platform", detectPlatformName())
				.put("osVersion", "${System.getProperty("os.name")} ${System.getProperty("os.version")}")
				.put("deviceModel", "${System.getProperty("os.arch")} Desktop")
				.put("appVersion", YOMITSU_VERSION)
				.put("locale", Locale.getDefault().toLanguageTag())
				.put("timezone", TimeZone.getDefault().id)
				.put("topPanel", activePanel)
				.toString()

			if (!state.optBoolean("installReported", false)) {
				if (post("$baseUrl/install", payload)) {
					state.put("installReported", true)
						.put("lastReportedVersion", YOMITSU_VERSION)
						.put("lastHeartbeatAtMs", nowMs)
					saveState(state)
					return@withContext
				}
			}
			val lastVer = state.optString("lastReportedVersion", "")
			val lastHb = state.optLong("lastHeartbeatAtMs", 0L)
			if ((lastVer.isNotEmpty() && lastVer != YOMITSU_VERSION) || (nowMs - lastHb) >= HEARTBEAT_INTERVAL_MS) {
				if (post("$baseUrl/heartbeat", payload)) {
					state.put("lastReportedVersion", YOMITSU_VERSION).put("lastHeartbeatAtMs", nowMs)
					saveState(state)
				}
			}
		}

	private fun post(url: String, body: String): Boolean = runCatching {
		val req = Request.Builder().url(url).post(body.toRequestBody(JSON_MEDIA)).build()
		http.newCall(req).execute().use { it.isSuccessful }
	}.getOrDefault(false)

	private fun loadState(): JSONObject = runCatching {
		if (stateFile.exists()) JSONObject(stateFile.readText(Charsets.UTF_8))
		else JSONObject().put("installId", UUID.randomUUID().toString()).put("installReported", false)
			.also(::saveState)
	}.getOrElse {
		JSONObject().put("installId", UUID.randomUUID().toString()).put("installReported", false)
	}

	private fun saveState(obj: JSONObject) {
		runCatching {
			stateFile.parentFile?.mkdirs()
			stateFile.writeText(obj.toString(), Charsets.UTF_8)
		}
	}
}
