package io.github.yomitsuapp.yomitsu.core.telemetry

import android.content.Context
import android.os.Build
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.yomitsuapp.yomitsu.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Privacy-safe anonymous install, 24h health heartbeat, and next-launch crash alert reporter
 * to the configured Telegram bot (`BuildConfig.TELEGRAM_BOT_TOKEN` & `BuildConfig.TELEGRAM_CHAT_ID`).
 *
 * Strictly zero PII (anonymous random UUID only; no email/IMEI/contacts). Runs completely async
 * on `Dispatchers.IO` inside `runCatching` so network outages never block startup or UI smoothness.
 */
@Singleton
class AppHealthTelemetryManager @Inject constructor(
	@ApplicationContext private val context: Context,
) {
	private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
	private val http by lazy {
		OkHttpClient.Builder()
			.connectTimeout(8, TimeUnit.SECONDS)
			.readTimeout(8, TimeUnit.SECONDS)
			.writeTimeout(8, TimeUnit.SECONDS)
			.build()
	}

	private val isConfigured: Boolean
		get() = BuildConfig.TELEGRAM_BOT_TOKEN.isNotBlank() && BuildConfig.TELEGRAM_CHAT_ID.isNotBlank()

	private var crashHandlerInstalled = false

	fun getOrCreateInstallId(): String {
		prefs.getString(KEY_INSTALL_ID, null)?.takeIf { it.isNotBlank() }?.let { return it }
		val created = UUID.randomUUID().toString()
		prefs.edit { putString(KEY_INSTALL_ID, created) }
		return created
	}

	fun installCrashHandler() {
		if (crashHandlerInstalled) return
		crashHandlerInstalled = true
		val previous = Thread.getDefaultUncaughtExceptionHandler()
		Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
			runCatching {
				val sw = StringWriter()
				throwable.printStackTrace(PrintWriter(sw))
				val topLines = sw.toString().lineSequence().take(8).joinToString("\n")
				prefs.edit(commit = true) {
					putString(KEY_PENDING_CRASH, "[${thread.name}] ${throwable::class.java.simpleName}: ${throwable.message}\n$topLines".take(1200))
					putLong(KEY_PENDING_CRASH_AT, System.currentTimeMillis())
				}
			}
			previous?.uncaughtException(thread, throwable)
		}
	}

	fun reportStartupTelemetryAsync() {
		installCrashHandler()
		if (!isConfigured) return
		scope.launch {
			val installId = getOrCreateInstallId()
			// 1. Dispatch cached fatal crash alert if the previous session crashed
			val pendingCrash = prefs.getString(KEY_PENDING_CRASH, null)
			if (!pendingCrash.isNullOrBlank()) {
				val crashTime = prefs.getLong(KEY_PENDING_CRASH_AT, 0L)
				val msg = buildString {
					appendLine("🚨 YoMiTsu Crash Health Alert")
					appendLine("Version: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
					appendLine("Install ID: ${installId.take(8)}…")
					appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
					appendLine("At: ${Instant.ofEpochMilli(if (crashTime > 0) crashTime else System.currentTimeMillis())}")
					appendLine("Summary:")
					append(pendingCrash.take(900))
				}
				if (sendTelegramMessage(msg)) {
					prefs.edit {
						remove(KEY_PENDING_CRASH)
						remove(KEY_PENDING_CRASH_AT)
					}
				}
			}

			// 2. First-install live detection ping (one-time)
			if (!prefs.getBoolean(KEY_FIRST_INSTALL_SENT, false)) {
				val msg = buildString {
					appendLine("✨ YoMiTsu New Live Install")
					appendLine("Version: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
					appendLine("Install ID: $installId")
					appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
					appendLine("OS: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
					appendLine("Locale: ${Locale.getDefault().toLanguageTag()}")
					append("Time: ${Instant.now()}")
				}
				if (sendTelegramMessage(msg)) {
					prefs.edit {
						putBoolean(KEY_FIRST_INSTALL_SENT, true)
						putLong(KEY_LAST_HEARTBEAT_MS, System.currentTimeMillis())
					}
				}
				return@launch
			}

			// 3. Throttled 24-hour active health heartbeat
			val now = System.currentTimeMillis()
			val lastBeat = prefs.getLong(KEY_LAST_HEARTBEAT_MS, 0L)
			if (now - lastBeat >= HEARTBEAT_INTERVAL_MS) {
				val msg = buildString {
					appendLine("💓 YoMiTsu Daily Health Heartbeat")
					appendLine("Version: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
					appendLine("Install ID: ${installId.take(8)}…")
					appendLine("Status: Active • Crash-free session")
					appendLine("Device: ${Build.MODEL} • Android ${Build.VERSION.RELEASE}")
					append("Time: ${Instant.now()}")
				}
				if (sendTelegramMessage(msg)) {
					prefs.edit { putLong(KEY_LAST_HEARTBEAT_MS, now) }
				}
			}
		}
	}

	private fun sendTelegramMessage(text: String): Boolean = runCatching {
		val url = "https://api.telegram.org/bot${BuildConfig.TELEGRAM_BOT_TOKEN}/sendMessage"
		val payload = JSONObject()
			.put("chat_id", BuildConfig.TELEGRAM_CHAT_ID)
			.put("text", text)
			.put("disable_web_page_preview", true)
			.toString()
		val req = Request.Builder()
			.url(url)
			.post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
			.build()
		http.newCall(req).execute().use { it.isSuccessful }
	}.getOrDefault(false)

	companion object {
		private const val PREFS_NAME = "yomitsu_telemetry_prefs"
		private const val KEY_INSTALL_ID = "install_id"
		private const val KEY_FIRST_INSTALL_SENT = "first_install_sent"
		private const val KEY_LAST_HEARTBEAT_MS = "last_heartbeat_ms"
		private const val KEY_PENDING_CRASH = "pending_crash_summary"
		private const val KEY_PENDING_CRASH_AT = "pending_crash_at"
		private const val HEARTBEAT_INTERVAL_MS = 24L * 60L * 60L * 1000L
	}
}
