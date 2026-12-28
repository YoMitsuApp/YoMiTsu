package io.github.yomitsuapp.desktop

import io.github.yomitsuapp.desktop.model.DesktopSplashCatalog
import io.github.yomitsuapp.desktop.model.DesktopWorld
import io.github.yomitsuapp.desktop.model.SPONSOR_EXCLUSIVE_SPLASH_IDS
import io.github.yomitsuapp.desktop.model.YOMITSU_SPONSORS_URL
import io.github.yomitsuapp.desktop.model.YOMITSU_TELEGRAM_URL
import io.github.yomitsuapp.desktop.model.YOMITSU_TRACKERS
import io.github.yomitsuapp.desktop.model.YOMITSU_VERSION
import io.github.yomitsuapp.desktop.parsers.DesktopParserBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopParityTest {

	@Test
	fun `desktop app exposes all 8 isolated worlds and 7 trackers`() {
		assertEquals(8, DesktopWorld.entries.size)
		assertEquals(7, YOMITSU_TRACKERS.size)
		assertEquals("https://t.me/+ZmskPRQo9RFmMTI1", YOMITSU_TELEGRAM_URL)
		assertEquals("https://github.com/sponsors/OneShadowAK", YOMITSU_SPONSORS_URL)
		assertEquals("5.2.0", YOMITSU_VERSION)
	}

	@Test
	fun `desktop splash studio bundles all 15 cyber cat assets and Digital Neko icon`() {
		assertEquals(15, DesktopSplashCatalog.presets.size)
		assertEquals(setOf("royal_velvet_cape", "santa_cyber_cat"), SPONSOR_EXCLUSIVE_SPLASH_IDS)
		val cl = javaClass.classLoader
		assertNotNull("Digital Neko desktop icon missing", cl.getResource("icons/yomitsu_digital_neko.png"))
		assertNotNull("Digital Neko ico missing", cl.getResource("icons/yomitsu_digital_neko.ico"))
		assertNotNull("Digital Neko icns missing", cl.getResource("icons/yomitsu_digital_neko.icns"))
		for (preset in DesktopSplashCatalog.presets) {
			assertNotNull("Missing splash resource: ${preset.imageResource}", cl.getResource(preset.imageResource))
			preset.secondaryImageResource?.let {
				assertNotNull("Missing secondary splash resource: $it", cl.getResource(it))
			}
		}
		for (world in DesktopWorld.entries) {
			assertNotNull("Missing avatar: ${world.avatarResource}", cl.getResource(world.avatarResource))
			world.portalResource?.let {
				assertNotNull("Missing portal art: $it", cl.getResource(it))
			}
		}
	}

	@Test
	fun `desktop bridge loads real yomitsu-parsers JVM sources across domains`() {
		assertTrue("Expected > 100 JVM sources", DesktopParserBridge.allSources.size > 100)
		val counts = DesktopParserBridge.countSourcesByWorld()
		assertTrue("Expected Comic sources > 0", (counts[DesktopWorld.COMIC] ?: 0) > 0)
		assertTrue("Expected Novel sources > 0", (counts[DesktopWorld.NOVEL] ?: 0) > 0)
	}
}
