package io.github.yomitsuapp.yomitsu.core.telemetry

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.PrintWriter
import java.io.StringWriter
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Privacy-first anonymous install counter, 24h health heartbeat, and next-launch crash alert
 * reporter backed by [TelegramTelemetryNotifier] dedicated forum topics (never `# General`).
 *
 * Strictly zero PII (salted SHA-256 hash of random install UUID only; no email/IMEI/contacts).
 * Users can opt out anytime via `Settings → Privacy & Security`.
 */
@Singleton
class AppHealthTelemetryManager @Inject constructor(
	@ApplicationContext private val context: Context,
) {
	private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

	private var crashHandlerInstalled = false

	fun isInstallCounterEnabled(): Boolean = prefs.getBoolean(KEY_OPT_IN, true)

	fun setInstallCounterEnabled(enabled: Boolean) {
		prefs.edit { putBoolean(KEY_OPT_IN, enabled) }
	}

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
		if (!isInstallCounterEnabled() || !TelegramTelemetryNotifier.isConfigured) return
		scope.launch {
			val installId = getOrCreateInstallId()
			val pendingCrash = prefs.getString(KEY_PENDING_CRASH, null)
			if (!pendingCrash.isNullOrBlank()) {
				val crashTime = prefs.getLong(KEY_PENDING_CRASH_AT, 0L)
				if (TelegramTelemetryNotifier.sendCrashAlertSync(installId, pendingCrash, crashTime)) {
					prefs.edit {
						remove(KEY_PENDING_CRASH)
						remove(KEY_PENDING_CRASH_AT)
					}
				}
			}

			if (!prefs.getBoolean(KEY_FIRST_INSTALL_SENT, false)) {
				if (TelegramTelemetryNotifier.sendNewInstallSync(installId)) {
					prefs.edit {
						putBoolean(KEY_FIRST_INSTALL_SENT, true)
						putLong(KEY_LAST_HEARTBEAT_MS, System.currentTimeMillis())
					}
				}
				return@launch
			}

			val now = System.currentTimeMillis()
			val lastBeat = prefs.getLong(KEY_LAST_HEARTBEAT_MS, 0L)
			if (now - lastBeat >= HEARTBEAT_INTERVAL_MS) {
				if (TelegramTelemetryNotifier.sendHeartbeatSync(installId)) {
					prefs.edit { putLong(KEY_LAST_HEARTBEAT_MS, now) }
				}
			}
		}
	}

	companion object {
		const val PREFS_NAME = "yomitsu_telemetry_prefs"
		const val KEY_OPT_IN = "install_counter_opt_in"
		private const val KEY_INSTALL_ID = "install_id"
		private const val KEY_FIRST_INSTALL_SENT = "first_install_sent"
		private const val KEY_LAST_HEARTBEAT_MS = "last_heartbeat_ms"
		private const val KEY_PENDING_CRASH = "pending_crash_summary"
		private const val KEY_PENDING_CRASH_AT = "pending_crash_at"
		private const val HEARTBEAT_INTERVAL_MS = 24L * 60L * 60L * 1000L
	}
}
