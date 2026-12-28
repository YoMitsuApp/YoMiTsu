package io.github.yomitsuapp.desktop

import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.yomitsuapp.desktop.model.DesktopPrefsStore
import io.github.yomitsuapp.desktop.model.YOMITSU_VERSION
import io.github.yomitsuapp.desktop.ui.DesktopAppState
import io.github.yomitsuapp.desktop.ui.DesktopResourceImages
import io.github.yomitsuapp.desktop.ui.YoMiTsuDesktopRoot
import java.awt.Dimension

fun main() = application {
	val prefs = remember { DesktopPrefsStore.load() }
	val appState = remember { DesktopAppState(initialPrefs = prefs) }
	val windowState = rememberWindowState(size = DpSize(1280.dp, 800.dp))
	val iconBmp = remember { DesktopResourceImages.load("icons/yomitsu_digital_neko.png") }

	Window(
		onCloseRequest = ::exitApplication,
		title = "YoMiTsu v$YOMITSU_VERSION",
		state = windowState,
		icon = iconBmp?.let { BitmapPainter(it) },
		onPreviewKeyEvent = { event ->
			if (event.type != KeyEventType.KeyDown) return@Window false
			when (event.key) {
				Key.Escape -> {
					if (windowState.placement == WindowPlacement.Fullscreen) {
						windowState.placement = WindowPlacement.Floating
						appState.isFullscreen = false
						true
					} else {
						appState.handleEscape()
					}
				}
				Key.F -> {
					if (appState.activeChapter != null) {
						val nextFull = windowState.placement != WindowPlacement.Fullscreen
						windowState.placement = if (nextFull) WindowPlacement.Fullscreen else WindowPlacement.Floating
						appState.isFullscreen = nextFull
						true
					} else {
						false
					}
				}
				Key.DirectionRight, Key.Spacebar -> {
					if (appState.activeChapter != null) {
						appState.nextReaderPage()
						true
					} else {
						false
					}
				}
				Key.DirectionLeft -> {
					if (appState.activeChapter != null) {
						appState.prevReaderPage()
						true
					} else {
						false
					}
				}
				else -> false
			}
		},
	) {
		window.minimumSize = Dimension(480, 720)
		YoMiTsuDesktopRoot(
			state = appState,
			onToggleWindowFullscreen = {
				windowState.placement = if (appState.isFullscreen) WindowPlacement.Fullscreen else WindowPlacement.Floating
			},
		)
	}
}
