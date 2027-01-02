package io.github.yomitsuapp.yomitsu

import io.github.yomitsuapp.yomitsu.core.adblock.UBlockAdBlockEngine
import io.github.yomitsuapp.yomitsu.core.icons.AppIconCatalog
import io.github.yomitsuapp.yomitsu.core.startup.StartupAnimationConfig
import io.github.yomitsuapp.yomitsu.core.startup.StartupAnimationPrefs
import io.github.yomitsuapp.yomitsu.core.util.YoMiTsuNotificationIcon
import io.github.yomitsuapp.yomitsu.reader.translate.LiveBubbleTranslatorManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V540FeaturesTest {

	@Test
	fun versionIs540() {
		assertTrue(BuildConfig.VERSION_NAME.startsWith("5."))
		assertTrue(BuildConfig.VERSION_CODE >= 5040)
	}

	@Test
	fun splashTogglesAreIndependentlyKeyed() {
		assertTrue(StartupAnimationPrefs.KEY_APP_ICON_SPLASH_ENABLED != StartupAnimationPrefs.KEY_CYBER_CAT_SPLASH_ENABLED)
		val cfg = StartupAnimationConfig(appIconSplashEnabled = false, cyberCatSplashEnabled = true)
		assertFalse(cfg.appIconSplashEnabled)
		assertTrue(cfg.cyberCatSplashEnabled)
		assertTrue(cfg.splashEnabled)
	}

	@Test
	fun notificationSmallIconsMapToMonochromeVectorsForAllAliases() {
		for (entry in AppIconCatalog.entries) {
			val res = YoMiTsuNotificationIcon.smallIconResFor(entry)
			assertTrue("Alias ${entry.id} must resolve to a valid drawable", res != 0)
		}
	}

	@Test
	fun uBlockOriginStripsTrackingParamsBlocksVastAndParsesBundle() {
		assertEquals(
			"https://example.org/chapter/1",
			UBlockAdBlockEngine.stripTrackingParams("https://example.org/chapter/1?utm_source=x&fbclid=abc"),
		)
		assertTrue(UBlockAdBlockEngine.shouldBlockRequest("https://cdn.example.org/preroll/vast.xml", "https://animexin.dev/watch/1"))
		UBlockAdBlockEngine.parseCompiledBundle(
			sequenceOf(
				"D:bad-tracker-v540.example",
				"E:allowed-v540.example",
				"D:allowed-v540.example",
				"P:/super_pop_ad_v540",
			),
		)
		assertTrue(UBlockAdBlockEngine.matchesAdRule("https://sub.bad-tracker-v540.example/script.js"))
		assertFalse(UBlockAdBlockEngine.matchesAdRule("https://allowed-v540.example/ok.js"))
		assertTrue(UBlockAdBlockEngine.matchesAdRule("https://site.org/super_pop_ad_v540.js"))

		val cwd = File(".").canonicalFile
		val root = if (File(cwd, "app/src/main/assets/ublock_lists.txt.gz").exists()) cwd else cwd.parentFile
		val gz = File(root, "app/src/main/assets/ublock_lists.txt.gz")
		assertTrue("Missing compiled filter bundle $gz", gz.exists())
		assertTrue("Filter bundle should be > 100 KB, was ${gz.length()}", gz.length() > 100_000L)
	}

	@Test
	fun clients5BatchParserHandlesSingleAndMultiElementArrays() {
		assertEquals(
			listOf("Hello"),
			LiveBubbleTranslatorManager.parseClients5BatchJson("""["Hello"]""", 1),
		)
		assertEquals(
			listOf("One", "Two"),
			LiveBubbleTranslatorManager.parseClients5BatchJson("""[["One","zh"],["Two","zh"]]""", 2),
		)
	}
}
