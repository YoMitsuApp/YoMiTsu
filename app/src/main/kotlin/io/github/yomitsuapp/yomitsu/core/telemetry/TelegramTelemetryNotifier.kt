package io.github.yomitsuapp.yomitsu.core.telemetry

import android.os.Build
import io.github.yomitsuapp.yomitsu.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.MessageDigest
import java.time.Instant
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Dedicated multi-topic Telegram notifier routing automated alerts strictly to their assigned
 * forum topics on `-1005685072238` (keeping `# General` clean). Never logs `TELEGRAM_BOT_TOKEN`.
 */
object TelegramTelemetryNotifier {

	private const val INSTALL_SALT = "yomitsu-v507-anon-install"
	private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

	private val http by lazy {
		OkHttpClient.Builder()
			.connectTimeout(8, TimeUnit.SECONDS)
			.readTimeout(10, TimeUnit.SECONDS)
			.writeTimeout(10, TimeUnit.SECONDS)
			.build()
	}

	val isConfigured: Boolean
		get() = BuildConfig.TELEGRAM_BOT_TOKEN.isNotBlank() && BuildConfig.TELEGRAM_CHAT_ID.isNotBlank()

	fun hashInstallId(rawUuid: String): String {
		val md = MessageDigest.getInstance("SHA-256")
		val digest = md.digest("$INSTALL_SALT:$rawUuid".toByteArray(Charsets.UTF_8))
		return digest.take(8).joinToString("") { "%02x".format(it) }
	}

	suspend fun sendToTopic(threadId: Int, text: String): Boolean = withContext(Dispatchers.IO) {
		sendToTopicSync(threadId, text)
	}

	fun sendToTopicSync(threadId: Int, text: String): Boolean {
		if (!isConfigured) return false
		return runCatching {
			val payload = JSONObject()
				.put("chat_id", BuildConfig.TELEGRAM_CHAT_ID)
				.put("text", text)
				.put("disable_web_page_preview", true)
				.apply {
					if (threadId > 1) put("message_thread_id", threadId)
				}
				.toString()
			val req = Request.Builder()
				.url("https://api.telegram.org/bot${BuildConfig.TELEGRAM_BOT_TOKEN}/sendMessage")
				.post(payload.toRequestBody(JSON_MEDIA))
				.build()
			http.newCall(req).execute().use { it.isSuccessful }
		}.getOrDefault(false)
	}

	fun sendNewInstallSync(rawInstallUuid: String): Boolean {
		val hashed = hashInstallId(rawInstallUuid)
		val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "unknown" }
		val msg = buildString {
			appendLine("✨ YoMiTsu Live Device Install")
			appendLine("Version: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
			appendLine("Anon Hash: #$hashed")
			appendLine("Android SDK: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
			appendLine("CPU Arch: $abi")
			appendLine("Locale: ${Locale.getDefault().toLanguageTag()}")
			append("Time: ${Instant.now()}")
		}
		return sendToTopicSync(BuildConfig.TELEGRAM_THREAD_INSTALLS, msg)
	}

	fun sendHeartbeatSync(rawInstallUuid: String): Boolean {
		val hashed = hashInstallId(rawInstallUuid)
		val msg = buildString {
			appendLine("💓 YoMiTsu 24h Health Heartbeat")
			appendLine("Version: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
			appendLine("Anon Hash: #$hashed • Crash-free session")
			appendLine("SDK: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
			append("Time: ${Instant.now()}")
		}
		return sendToTopicSync(BuildConfig.TELEGRAM_THREAD_INSTALLS, msg)
	}

	fun sendCrashAlertSync(rawInstallUuid: String, crashSummary: String, crashTimeMs: Long): Boolean {
		val hashed = hashInstallId(rawInstallUuid)
		val msg = buildString {
			appendLine("🚨 YoMiTsu Crash Health Alert")
			appendLine("Version: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
			appendLine("Anon Hash: #$hashed")
			appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} • API ${Build.VERSION.SDK_INT}")
			appendLine("At: ${Instant.ofEpochMilli(if (crashTimeMs > 0) crashTimeMs else System.currentTimeMillis())}")
			append(crashSummary.take(900))
		}
		return sendToTopicSync(BuildConfig.TELEGRAM_THREAD_SOURCES, msg)
	}

	suspend fun sendSponsorRequest(
		title: String,
		targetRepo: String,
		isSponsor: Boolean,
		username: String?,
		description: String,
		issueUrl: String?,
	): Boolean {
		val badge = if (isSponsor) "💜 PRIORITY SPONSOR REQUEST" else "✨ Feature / Source Request"
		val msg = buildString {
			appendLine(badge)
			appendLine("Title: $title")
			appendLine("Target: YoMitsuApp/$targetRepo")
			appendLine("From: ${username?.takeIf { it.isNotBlank() } ?: "Community User"}${if (isSponsor) " (Verified Sponsor)" else ""}")
			appendLine("App: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • API ${Build.VERSION.SDK_INT}")
			appendLine("Details: ${description.take(480)}")
			issueUrl?.takeIf { it.isNotBlank() }?.let { append("Issue: $it") }
		}
		return sendToTopic(BuildConfig.TELEGRAM_THREAD_SPONSORS, msg)
	}

	suspend fun sendBrokenSourceAlert(
		sourceName: String?,
		panelName: String,
		errorSummary: String,
		issueUrl: String?,
	): Boolean {
		val msg = buildString {
			appendLine("🛠 Broken Source Alert")
			appendLine("Source: ${sourceName ?: "Unknown"} • Panel: $panelName")
			appendLine("App: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
			appendLine("Error: ${errorSummary.take(360)}")
			issueUrl?.takeIf { it.isNotBlank() }?.let { append("Issue: $it") }
		}
		return sendToTopic(BuildConfig.TELEGRAM_THREAD_SOURCES, msg)
	}
}
