package io.github.yomitsuapp.yomitsu.core.telemetry

import android.content.Context
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.yomitsuapp.yomitsu.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class TelemetryState(
	val installId: String,
	val installReported: Boolean,
	val lastHeartbeatAtMs: Long,
	val lastReportedVersion: String,
	val panelCounts: Map<String, Int>,
)

/**
 * Anonymous, privacy-preserving install & 24-hour heartbeat reporter targeting the serverless
 * Cloudflare Worker relay (`BuildConfig.TELEMETRY_RELAY_URL`).
 *
 * - Never embeds or reads raw Telegram bot tokens or private chat IDs.
 * - Safely no-ops whenever `BuildConfig.TELEMETRY_RELAY_URL` is blank.
 * - Persists state inside permanent `filesDir/install_telemetry_state.json` (never cleared on
 *   cache trim or app close).
 */
@Singleton
class InstallTelemetryManager @Inject constructor(
	@ApplicationContext private val context: Context,
) {
	private val stateFile: File by lazy { File(context.filesDir, STATE_FILE_NAME) }
	private val http by lazy {
		OkHttpClient.Builder()
			.connectTimeout(8, TimeUnit.SECONDS)
			.readTimeout(10, TimeUnit.SECONDS)
			.writeTimeout(10, TimeUnit.SECONDS)
			.build()
	}

	private val relayBaseUrl: String
		get() = BuildConfig.TELEMETRY_RELAY_URL.trim().trimEnd('/')

	fun recordPanelVisit(panelName: String) {
		val clean = panelName.trim().ifBlank { return }
		synchronized(this) {
			val cur = loadState()
			val counts = cur.panelCounts.toMutableMap()
			counts[clean] = (counts[clean] ?: 0) + 1
			saveState(cur.copy(panelCounts = counts))
		}
	}

	suspend fun reportOnLaunch(
		activePanel: String = "Comic",
		nowMs: Long = System.currentTimeMillis(),
	) = withContext(Dispatchers.IO) {
		val baseUrl = relayBaseUrl
		if (baseUrl.isEmpty()) return@withContext
		val cur = synchronized(this@InstallTelemetryManager) { loadState() }
		val topPanel = cur.panelCounts.maxByOrNull { it.value }?.key ?: activePanel
		val version = BuildConfig.VERSION_NAME

		val body = buildPayloadJson(
			installId = cur.installId,
			platform = "Android",
			osVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
			deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
			appVersion = version,
			locale = Locale.getDefault().toLanguageTag(),
			timezone = TimeZone.getDefault().id,
			topPanel = topPanel,
		)

		var updated = cur
		if (!cur.installReported) {
			if (postJson("$baseUrl/install", body)) {
				updated = updated.copy(
					installReported = true,
					lastReportedVersion = version,
					lastHeartbeatAtMs = nowMs,
				)
				synchronized(this@InstallTelemetryManager) { saveState(updated) }
				return@withContext
			}
		}

		if (shouldSendHeartbeat(updated, version, nowMs)) {
			if (postJson("$baseUrl/heartbeat", body)) {
				updated = updated.copy(
					lastHeartbeatAtMs = nowMs,
					lastReportedVersion = version,
				)
				synchronized(this@InstallTelemetryManager) { saveState(updated) }
			}
		}
	}

	private fun postJson(url: String, jsonBody: String): Boolean = runCatching {
		val req = Request.Builder()
			.url(url)
			.post(jsonBody.toRequestBody(JSON_MEDIA))
			.build()
		http.newCall(req).execute().use { resp -> resp.isSuccessful }
	}.getOrDefault(false)

	private fun loadState(): TelemetryState = runCatching {
		if (!stateFile.exists()) {
			val fresh = TelemetryState(
				installId = UUID.randomUUID().toString(),
				installReported = false,
				lastHeartbeatAtMs = 0L,
				lastReportedVersion = "",
				panelCounts = emptyMap(),
			)
			saveState(fresh)
			return@runCatching fresh
		}
		val obj = JSONObject(stateFile.readText(Charsets.UTF_8))
		val id = obj.optString("installId").trim().ifBlank { UUID.randomUUID().toString() }
		val panelObj = obj.optJSONObject("panelCounts")
		val counts = LinkedHashMap<String, Int>()
		if (panelObj != null) {
			val keys = panelObj.keys()
			while (keys.hasNext()) {
				val k = keys.next()
				counts[k] = panelObj.optInt(k, 0)
			}
		}
		TelemetryState(
			installId = id,
			installReported = obj.optBoolean("installReported", false),
			lastHeartbeatAtMs = obj.optLong("lastHeartbeatAtMs", 0L),
			lastReportedVersion = obj.optString("lastReportedVersion", ""),
			panelCounts = counts,
		)
	}.getOrElse {
		TelemetryState(
			installId = UUID.randomUUID().toString(),
			installReported = false,
			lastHeartbeatAtMs = 0L,
			lastReportedVersion = "",
			panelCounts = emptyMap(),
		)
	}

	private fun saveState(state: TelemetryState) {
		runCatching {
			stateFile.parentFile?.mkdirs()
			val panelObj = JSONObject()
			state.panelCounts.forEach { (k, v) -> panelObj.put(k, v) }
			val obj = JSONObject()
				.put("installId", state.installId)
				.put("installReported", state.installReported)
				.put("lastHeartbeatAtMs", state.lastHeartbeatAtMs)
				.put("lastReportedVersion", state.lastReportedVersion)
				.put("panelCounts", panelObj)
			stateFile.writeText(obj.toString(), Charsets.UTF_8)
		}
	}

	companion object {
		const val STATE_FILE_NAME = "install_telemetry_state.json"
		const val HEARTBEAT_INTERVAL_MS = 24L * 60L * 60L * 1000L // 24 hours (free-tier high-scale safe)
		private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

		fun shouldSendHeartbeat(state: TelemetryState, currentVersion: String, nowMs: Long): Boolean {
			if (state.lastReportedVersion.isNotEmpty() && state.lastReportedVersion != currentVersion) return true
			return (nowMs - state.lastHeartbeatAtMs) >= HEARTBEAT_INTERVAL_MS
		}

		fun buildPayloadJson(
			installId: String,
			platform: String,
			osVersion: String,
			deviceModel: String,
			appVersion: String,
			locale: String,
			timezone: String,
			topPanel: String,
		): String = JSONObject()
			.put("installId", installId)
			.put("platform", platform)
			.put("osVersion", osVersion)
			.put("deviceModel", deviceModel)
			.put("appVersion", appVersion)
			.put("locale", locale)
			.put("timezone", timezone)
			.put("topPanel", topPanel)
			.toString()
	}
}
