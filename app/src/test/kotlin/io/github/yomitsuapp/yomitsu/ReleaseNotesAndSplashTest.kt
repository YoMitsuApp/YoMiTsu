package io.github.yomitsuapp.yomitsu

import io.github.yomitsuapp.yomitsu.core.github.ReleaseNotesEntry
import io.github.yomitsuapp.yomitsu.core.github.ReleaseNotesHelper
import io.github.yomitsuapp.yomitsu.core.github.ReleaseSectionKind
import io.github.yomitsuapp.yomitsu.core.sponsors.SponsorManager
import io.github.yomitsuapp.yomitsu.core.startup.StartupAnimationCatalog
import io.github.yomitsuapp.yomitsu.core.startup.StartupAnimationConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseNotesAndSplashTest {

	@Test
	fun `raw link release body is rejected and falls back to bundled notes`() {
		assertFalse(ReleaseNotesHelper.isMeaningfulReleaseBody(""))
		assertFalse(ReleaseNotesHelper.isMeaningfulReleaseBody("https://github.com/YoMitsuApp/YoMiTsu/releases/tag/v5.0.7"))
		assertFalse(ReleaseNotesHelper.isMeaningfulReleaseBody("**Full Changelog**: https://github.com/YoMitsuApp/YoMiTsu/compare/v5.0.6...v5.0.7"))

		val sections = ReleaseNotesHelper.resolveStructuredSections("5.0.7", "https://github.com/YoMitsuApp/YoMiTsu/releases/tag/v5.0.7")
		assertTrue(sections.isNotEmpty())
		assertTrue(sections.any { it.kind == ReleaseSectionKind.NEW_FEATURES })
	}

	@Test
	fun `markdown release notes classify all four categories cleanly`() {
		val md = """
			## New Features
			- Added 15 3D/4D cyber-cat animated splash screens with kinetic typography.
			- Added GitHub Sponsors hub and priority feature requests.

			## Source & Parser Fixes
			- Wired universal Report Broken Source button to Telegram #broken-sources.

			## Bug Fixes
			- Eliminated pre-splash black screen with frame-synced handoff.

			## Security & Performance
			- Added anonymous salted SHA-256 live install counter with opt-out toggle.
		""".trimIndent()
		assertTrue(ReleaseNotesHelper.isMeaningfulReleaseBody(md))
		val parsed = ReleaseNotesHelper.parseMarkdownSections(md)
		assertEquals(4, parsed.size)
		assertEquals(ReleaseSectionKind.NEW_FEATURES, parsed[0].kind)
		assertEquals(ReleaseSectionKind.SOURCE_FIXES, parsed[1].kind)
		assertEquals(ReleaseSectionKind.BUG_FIXES, parsed[2].kind)
		assertEquals(ReleaseSectionKind.SECURITY_PERF, parsed[3].kind)
	}

	@Test
	fun `bundled changelog contains v5_3_2 through v5_0_3 newest first`() {
		val merged = ReleaseNotesHelper.mergeWithBundled(
			listOf(
				ReleaseNotesEntry(
					version = "v5.3.0",
					tagName = "v5.3.0",
					codename = "YoMiTsu v5.3.0",
					publishedDate = "2026-12-28",
					htmlUrl = "https://github.com/YoMitsuApp/YoMiTsu/releases/tag/v5.3.0",
					sections = emptyList(),
					isFromGitHub = true,
				),
			),
		)
		val versions = merged.map { it.version }
		assertTrue("v5.4.1" in versions)
		assertTrue("v5.4.0" in versions)
		assertTrue("v5.3.9" in versions)
		assertTrue("v5.3.8" in versions)
		assertTrue("v5.3.7" in versions)
		assertTrue("v5.3.5" in versions)
		assertTrue("v5.3.4" in versions)
		assertTrue("v5.3.3" in versions)
		assertTrue("v5.3.2" in versions)
		assertTrue("v5.3.1" in versions)
		assertTrue("v5.3.0" in versions)
		assertTrue("v5.1.0" in versions)
		assertTrue("v5.0.9" in versions)
		assertTrue("v5.0.8" in versions)
		assertTrue("v5.0.7" in versions)
		assertTrue("v5.0.6" in versions)
		assertTrue("v5.0.5" in versions)
		assertTrue("v5.0.4" in versions)
		assertTrue("v5.0.3" in versions)
		assertEquals("v5.4.1", merged.first().version)
		assertTrue(merged.first().sections.sumOf { it.items.size } >= 4)
	}

	@Test
	fun `cyber cat splash catalog preserves all 15 presets plus 6 v539 funny cat presets`() {
		assertEquals(21, StartupAnimationCatalog.entries.size)
		assertEquals("dragon_hoodie_speed", StartupAnimationCatalog.defaultAnimation.id)
		assertEquals(21, StartupAnimationCatalog.entries.map { it.id }.toSet().size)
		assertEquals(setOf("royal_velvet_cape", "santa_cyber_cat"), SponsorManager.SPONSOR_EXCLUSIVE_SPLASH_IDS)
		val exclusives = StartupAnimationCatalog.entries.filter { it.isSponsorExclusive }.map { it.id }.toSet()
		assertEquals(SponsorManager.SPONSOR_EXCLUSIVE_SPLASH_IDS, exclusives)
		assertEquals("midnight_samurai_kimono", StartupAnimationCatalog.findById("shrine_neko").id)
		assertEquals("midnight_samurai_kimono", StartupAnimationCatalog.findById("sakura_reader").id)
		assertEquals("dragon_hoodie_speed", StartupAnimationCatalog.findById("unknown_legacy_id").id)
		assertEquals(1, StartupAnimationConfig.DEFAULT_DURATION_SECONDS)
		assertEquals(1, StartupAnimationConfig.MIN_DURATION_SECONDS)
		assertEquals(10, StartupAnimationConfig.MAX_DURATION_SECONDS)
	}
}
