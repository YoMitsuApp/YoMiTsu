package io.github.yomitsuapp.yomitsu.core.startup

/**
 * Centralized readiness gate guaranteeing Android 13+ `POST_NOTIFICATIONS` (and similar cold-start
 * system permission banners) never appear over the OS launch logo or while [StartupAnimationOverlay]
 * is still visible or fading out.
 *
 * A prompt may fire **only** when [isMainPanelReadyForPrompts] is `true` — meaning the splash
 * overlay has completely exited (`onSplashCompletelyDismissed`) AND the Main Panel is actively
 * resumed (`onMainPanelResumed`).
 */
class MainPanelReadinessGate {

	@Volatile
	var isSplashOverlayVisible: Boolean = false
		private set

	@Volatile
	var isMainPanelResumed: Boolean = false
		private set

	@Volatile
	var isNotificationPermissionPending: Boolean = false
		private set

	@Volatile
	var hasRequestedNotificationPermission: Boolean = false
		private set

	val isMainPanelReadyForPrompts: Boolean
		get() = !isSplashOverlayVisible && isMainPanelResumed

	fun onSplashShown() {
		isSplashOverlayVisible = true
	}

	fun onSplashCompletelyDismissed() {
		isSplashOverlayVisible = false
	}

	fun onMainPanelResumed() {
		isMainPanelResumed = true
	}

	fun onMainPanelPaused() {
		isMainPanelResumed = false
	}

	fun requestNotificationPromptWhenReady() {
		if (!hasRequestedNotificationPermission) {
			isNotificationPermissionPending = true
		}
	}

	/**
	 * Atomically checks readiness and marks the single session request consumed.
	 * Returns `true` at most once per fresh session and only when the Main Panel is visibly ready.
	 */
	@Synchronized
	fun consumeIfReadyForNotificationPrompt(): Boolean {
		if (!isMainPanelReadyForPrompts || !isNotificationPermissionPending || hasRequestedNotificationPermission) {
			return false
		}
		isNotificationPermissionPending = false
		hasRequestedNotificationPermission = true
		return true
	}
}
