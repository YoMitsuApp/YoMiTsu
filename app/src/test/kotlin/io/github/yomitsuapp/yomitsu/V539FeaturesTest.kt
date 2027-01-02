package io.github.yomitsuapp.yomitsu

import io.github.yomitsuapp.yomitsu.core.adblock.UBlockAdBlockEngine
import io.github.yomitsuapp.yomitsu.core.model.MediaWorld
import io.github.yomitsuapp.yomitsu.core.startup.StartupAnimationCatalog
import io.github.yomitsuapp.yomitsu.core.startup.StartupAnimationConfig
import io.github.yomitsuapp.yomitsu.reader.translate.BubbleSourceLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V539FeaturesTest {

	@Test
	fun uBlockEngineBlocksAdsPopupsAndRedirectsAndRespectsWhitelist() {
		assertTrue(UBlockAdBlockEngine.matchesAdRule("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js"))
		assertTrue(UBlockAdBlockEngine.matchesAdRule("https://cdn.popads.net/pop.js"))
		assertTrue(UBlockAdBlockEngine.matchesAdRule("https://example.org/video/vast.xml"))
		assertFalse(UBlockAdBlockEngine.matchesAdRule("https://animexin.dev/anime/supreme-god-emperor/"))

		assertTrue(UBlockAdBlockEngine.isPopupBlocked("https://ads.example-pop.com/offer", "https://animexin.dev/watch/1"))
		assertTrue(UBlockAdBlockEngine.isRedirectBlocked("intent://evil.app/#Intent;end", "https://animexin.dev/watch/1"))
		assertFalse(UBlockAdBlockEngine.isRedirectBlocked("https://animexin.dev/episode-2", "https://animexin.dev/episode-1"))
	}

	@Test
	fun liveBubbleSupportsMultiScriptSourceLanguages() {
		assertEquals(BubbleSourceLanguage.AUTO, BubbleSourceLanguage.fromCode(null))
		assertEquals(BubbleSourceLanguage.JAPANESE, BubbleSourceLanguage.fromCode("ja"))
		assertEquals(BubbleSourceLanguage.CHINESE, BubbleSourceLanguage.fromCode("zh"))
		assertEquals(BubbleSourceLanguage.KOREAN, BubbleSourceLanguage.fromCode("ko"))
		assertEquals(BubbleSourceLanguage.ENGLISH, BubbleSourceLanguage.fromCode("en"))
	}

	@Test
	fun mythicalBeastPortalThemesConfiguredAcrossAllFiveMediaWorlds() {
		assertTrue(MediaWorld.COMIC.badgeText.contains("AZURE DRAGON", ignoreCase = true))
		assertTrue(MediaWorld.NOVEL.badgeText.contains("GOLDEN KIRIN", ignoreCase = true))
		assertTrue(MediaWorld.ANIME.badgeText.contains("VERMILION PHOENIX", ignoreCase = true))
		assertTrue(MediaWorld.DONGHUA.badgeText.contains("IMPERIAL DRAGON", ignoreCase = true))
		assertTrue(MediaWorld.DRAMA.badgeText.contains("WHITE TIGER", ignoreCase = true))
	}

	@Test
	fun splashDurationTargetIsAtMost1_5SecondsWithTurboDragonCatDefault() {
		assertEquals("dragon_hoodie_speed", StartupAnimationCatalog.defaultAnimation.id)
		assertFalse(StartupAnimationCatalog.defaultAnimation.showEyelids)
		assertEquals(1, StartupAnimationConfig.DEFAULT_DURATION_SECONDS)
	}

	@Test
	fun versionIsBumpedTo539OrHigher() {
		assertTrue(BuildConfig.VERSION_CODE >= 5039)
		assertTrue(BuildConfig.VERSION_NAME.startsWith("5."))
	}
}
