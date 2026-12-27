package io.github.yomitsuapp.yomitsu.core.onboarding

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks one-time game-style illustrated onboarding dismissal state:
 * - Global first-launch welcome & username/Matrix identity setup (`onboarding_global_completed`)
 * - Per-panel first-visit banner cards (`onboarding_panel_<id>_completed`)
 */
@Singleton
class OnboardingManager @Inject constructor(
	@ApplicationContext context: Context,
) {
	private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

	private val _globalCompleted = MutableStateFlow(prefs.getBoolean(KEY_GLOBAL_COMPLETED, false))
	val globalCompleted: StateFlow<Boolean> = _globalCompleted.asStateFlow()

	private val _completedPanels = MutableStateFlow(loadCompletedPanels())
	val completedPanels: StateFlow<Set<String>> = _completedPanels.asStateFlow()

	fun isPanelCompleted(panelId: String): Boolean =
		prefs.getBoolean(panelKey(panelId), false)

	fun markGlobalCompleted() {
		prefs.edit { putBoolean(KEY_GLOBAL_COMPLETED, true) }
		_globalCompleted.value = true
	}

	fun markPanelCompleted(panelId: String) {
		val key = panelKey(panelId)
		prefs.edit { putBoolean(key, true) }
		_completedPanels.value = _completedPanels.value + panelId
	}

	private fun loadCompletedPanels(): Set<String> =
		prefs.all.entries
			.filter { (k, v) -> k.startsWith(PANEL_PREFIX) && k.endsWith(PANEL_SUFFIX) && v == true }
			.map { (k, _) -> k.removePrefix(PANEL_PREFIX).removeSuffix(PANEL_SUFFIX) }
			.toSet()

	private fun panelKey(panelId: String): String = "$PANEL_PREFIX$panelId$PANEL_SUFFIX"

	companion object {
		private const val PREFS_NAME = "yomitsu_onboarding_prefs"
		private const val KEY_GLOBAL_COMPLETED = "onboarding_global_completed"
		private const val PANEL_PREFIX = "onboarding_panel_"
		private const val PANEL_SUFFIX = "_completed"
	}
}
