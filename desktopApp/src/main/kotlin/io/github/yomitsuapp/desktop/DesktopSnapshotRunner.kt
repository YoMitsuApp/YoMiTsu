package io.github.yomitsuapp.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import io.github.yomitsuapp.desktop.model.DesktopTab
import io.github.yomitsuapp.desktop.model.DesktopWorld
import io.github.yomitsuapp.desktop.parsers.DesktopParserBridge
import io.github.yomitsuapp.desktop.ui.DesktopAppState
import io.github.yomitsuapp.desktop.ui.YoMiTsuDesktopRoot
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

@OptIn(ExperimentalComposeUiApi::class)
private fun renderPng(
	width: Int,
	height: Int,
	outFile: File,
	state: DesktopAppState,
	splashTimeSec: Float? = null,
) {
	val scene = ImageComposeScene(
		width = width,
		height = height,
		density = Density(1f),
	) {
		YoMiTsuDesktopRoot(
			state = state,
			splashRenderAtTimeSec = splashTimeSec,
		)
	}
	try {
		val image = scene.render(nanoTime = 1_500_000_000L)
		val data = image.encodeToData(EncodedImageFormat.PNG)
			?: error("Failed to encode PNG for ${outFile.name}")
		outFile.parentFile?.mkdirs()
		outFile.writeBytes(data.bytes)
		println("Rendered ${outFile.name} (${width}x${height}, ${data.size} bytes)")
	} finally {
		scene.close()
	}
}

fun main(args: Array<String>) {
	val outDir = File(args.firstOrNull() ?: "build/snapshots")
	outDir.mkdirs()

	// 1. 3D Cyber-Cat Splash Animation (1280x800)
	renderPng(
		width = 1280,
		height = 800,
		outFile = File(outDir, "splash_1280x800.png"),
		state = DesktopAppState(initialShowSplash = true, preloadLiveCatalog = false),
		splashTimeSec = 3.2f,
	)

	// 2. Main 8-World Navigation Hub (1280x800)
	renderPng(
		width = 1280,
		height = 800,
		outFile = File(outDir, "main_8worlds_1280x800.png"),
		state = DesktopAppState(initialShowSplash = false, initialWorld = DesktopWorld.MAIN, initialTab = DesktopTab.HOME, preloadLiveCatalog = false),
	)

	// 3. Portal Switcher (1280x800)
	renderPng(
		width = 1280,
		height = 800,
		outFile = File(outDir, "portal_1280x800.png"),
		state = DesktopAppState(initialShowSplash = false, initialShowPortal = true, preloadLiveCatalog = false),
	)

	// 4. Sources Catalog Grid backed by :yomitsu-parsers JVM (1280x800)
	val comicSources = DesktopParserBridge.sourcesForWorld(DesktopWorld.COMIC)
	require(comicSources.isNotEmpty()) { "Expected non-empty JVM comic sources from :yomitsu-parsers" }
	renderPng(
		width = 1280,
		height = 800,
		outFile = File(outDir, "catalog_1280x800.png"),
		state = DesktopAppState(initialShowSplash = false, initialWorld = DesktopWorld.COMIC, initialTab = DesktopTab.SOURCES, preloadLiveCatalog = false),
	)

	// 5. Compact 480x800 layout (bottom nav bar)
	renderPng(
		width = 480,
		height = 800,
		outFile = File(outDir, "compact_480x800.png"),
		state = DesktopAppState(initialShowSplash = false, initialWorld = DesktopWorld.MAIN, initialTab = DesktopTab.HOME, preloadLiveCatalog = false),
	)

	println("All 5 headless desktop snapshots written to ${outDir.absolutePath}")
}
