package io.github.yomitsuapp.yomitsu.core.startup

import android.content.Context
import android.os.PowerManager
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class StartupAnimationConfig(
	val appIconSplashEnabled: Boolean = true,
	val cyberCatSplashEnabled: Boolean = true,
	val selectedAnimationId: String = StartupAnimationCatalog.defaultAnimation.id,
	val durationSeconds: Int = DEFAULT_DURATION_SECONDS,
	val showTitleTagline: Boolean = true,
	val showPurpleGlow: Boolean = true,
	val showParticles: Boolean = true,
	val coldStartOnly: Boolean = true,
	val reduceMotion: Boolean = false,
	val autoDisableBatterySaver: Boolean = true,
) {
	/** Compatibility alias referring strictly to the 3D Cyber-Cat splash toggle. */
	val splashEnabled: Boolean get() = cyberCatSplashEnabled

	companion object {
		const val MIN_DURATION_SECONDS = 1
		const val MAX_DURATION_SECONDS = 10
		const val DEFAULT_DURATION_SECONDS = 1
	}
}

@Singleton
class StartupAnimationPrefs @Inject constructor(
	@ApplicationContext private val context: Context,
) {
	private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

	private val _config = MutableStateFlow(readConfig())
	val config: StateFlow<StartupAnimationConfig> = _config.asStateFlow()

	private var playedThisProcess = false
	private var iconSplashPlayedThisProcess = false

	private fun readConfig(): StartupAnimationConfig {
		val savedId = prefs.getString(KEY_SELECTED_ID, StartupAnimationCatalog.defaultAnimation.id)
		val duration = prefs.getInt(KEY_DURATION_SECONDS, StartupAnimationConfig.DEFAULT_DURATION_SECONDS)
			.coerceIn(StartupAnimationConfig.MIN_DURATION_SECONDS, StartupAnimationConfig.MAX_DURATION_SECONDS)
		val cyberCatEnabled = if (prefs.contains(KEY_CYBER_CAT_SPLASH_ENABLED)) {
			prefs.getBoolean(KEY_CYBER_CAT_SPLASH_ENABLED, true)
		} else {
			prefs.getBoolean(KEY_LEGACY_SPLASH_ENABLED, true)
		}
		val appIconEnabled = prefs.getBoolean(KEY_APP_ICON_SPLASH_ENABLED, true)
		return StartupAnimationConfig(
			appIconSplashEnabled = appIconEnabled,
			cyberCatSplashEnabled = cyberCatEnabled,
			selectedAnimationId = StartupAnimationCatalog.findById(savedId).id,
			durationSeconds = duration,
			showTitleTagline = prefs.getBoolean(KEY_SHOW_TITLE, true),
			showPurpleGlow = prefs.getBoolean(KEY_SHOW_GLOW, true),
			showParticles = prefs.getBoolean(KEY_SHOW_PARTICLES, true),
			coldStartOnly = prefs.getBoolean(KEY_COLD_START_ONLY, true),
			reduceMotion = prefs.getBoolean(KEY_REDUCE_MOTION, false),
			autoDisableBatterySaver = prefs.getBoolean(KEY_BATTERY_SAVER_OFF, true),
		)
	}

	private fun update(block: StartupAnimationConfig.() -> StartupAnimationConfig) {
		val next = _config.value.block()
		prefs.edit {
			putBoolean(KEY_APP_ICON_SPLASH_ENABLED, next.appIconSplashEnabled)
			putBoolean(KEY_CYBER_CAT_SPLASH_ENABLED, next.cyberCatSplashEnabled)
			putString(KEY_SELECTED_ID, next.selectedAnimationId)
			putInt(
				KEY_DURATION_SECONDS,
				next.durationSeconds.coerceIn(
					StartupAnimationConfig.MIN_DURATION_SECONDS,
					StartupAnimationConfig.MAX_DURATION_SECONDS,
				),
			)
			putBoolean(KEY_SHOW_TITLE, next.showTitleTagline)
			putBoolean(KEY_SHOW_GLOW, next.showPurpleGlow)
			putBoolean(KEY_SHOW_PARTICLES, next.showParticles)
			putBoolean(KEY_COLD_START_ONLY, next.coldStartOnly)
			putBoolean(KEY_REDUCE_MOTION, next.reduceMotion)
			putBoolean(KEY_BATTERY_SAVER_OFF, next.autoDisableBatterySaver)
		}
		_config.value = next
	}

	fun setAppIconSplashEnabled(enabled: Boolean) = update { copy(appIconSplashEnabled = enabled) }
	fun setCyberCatSplashEnabled(enabled: Boolean) = update { copy(cyberCatSplashEnabled = enabled) }
	fun setSplashEnabled(enabled: Boolean) = setCyberCatSplashEnabled(enabled)
	fun setSelectedAnimation(id: String) = update { copy(selectedAnimationId = StartupAnimationCatalog.findById(id).id) }
	fun setDurationSeconds(seconds: Int) = update {
		copy(durationSeconds = seconds.coerceIn(StartupAnimationConfig.MIN_DURATION_SECONDS, StartupAnimationConfig.MAX_DURATION_SECONDS))
	}
	fun setShowTitleTagline(show: Boolean) = update { copy(showTitleTagline = show) }
	fun setShowPurpleGlow(show: Boolean) = update { copy(showPurpleGlow = show) }
	fun setShowParticles(show: Boolean) = update { copy(showParticles = show) }
	fun setColdStartOnly(only: Boolean) = update { copy(coldStartOnly = only) }
	fun setReduceMotion(reduce: Boolean) = update { copy(reduceMotion = reduce) }
	fun setAutoDisableBatterySaver(disable: Boolean) = update { copy(autoDisableBatterySaver = disable) }

	fun shouldShowAppIconSplash(isFreshCreate: Boolean): Boolean {
		val cfg = _config.value
		if (!cfg.appIconSplashEnabled) return false
		if (cfg.coldStartOnly && (!isFreshCreate || iconSplashPlayedThisProcess)) return false
		iconSplashPlayedThisProcess = true
		return true
	}

	fun resolveForLaunch(isFreshCreate: Boolean, @Suppress("UNUSED_PARAMETER") pairedIconAnimationId: String = ""): StartupAnimationEntry? {
		val cfg = _config.value
		if (!cfg.cyberCatSplashEnabled) return null
		if (cfg.coldStartOnly && (!isFreshCreate || playedThisProcess)) return null
		if (cfg.autoDisableBatterySaver) {
			val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
			if (pm?.isPowerSaveMode == true) return null
		}
		playedThisProcess = true
		return StartupAnimationCatalog.resolvePlayable(context, cfg.selectedAnimationId)
	}

	companion object {
		const val PREFS_NAME = "yomitsu_startup_anim_prefs"
		const val KEY_APP_ICON_SPLASH_ENABLED = "enable_app_icon_splash"
		const val KEY_CYBER_CAT_SPLASH_ENABLED = "enable_cyber_cat_splash"
		private const val KEY_LEGACY_SPLASH_ENABLED = "splash_enabled_v506"
		private const val KEY_SELECTED_ID = "selected_cyber_cat_splash_id"
		private const val KEY_DURATION_SECONDS = "splash_duration_seconds"
		private const val KEY_SHOW_TITLE = "show_title_tagline"
		private const val KEY_SHOW_GLOW = "show_purple_glow"
		private const val KEY_SHOW_PARTICLES = "show_particles"
		private const val KEY_COLD_START_ONLY = "cold_start_only"
		private const val KEY_REDUCE_MOTION = "reduce_motion"
		private const val KEY_BATTERY_SAVER_OFF = "battery_saver_off"
	}
}
