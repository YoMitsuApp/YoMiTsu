package io.github.yomitsuapp.yomitsu

import io.github.yomitsuapp.yomitsu.core.github.ReleaseNotesEntry
import io.github.yomitsuapp.yomitsu.core.github.ReleaseNotesHelper
import io.github.yomitsuapp.yomitsu.core.github.ReleaseSectionKind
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
		assertFalse(ReleaseNotesHelper.isMeaningfulReleaseBody("https://github.com/YoMitsuApp/YoMiTsu/releases/tag/v5.0.6"))
		assertFalse(ReleaseNotesHelper.isMeaningfulReleaseBody("**Full Changelog**: https://github.com/YoMitsuApp/YoMiTsu/compare/v5.0.5...v5.0.6"))

		val sections = ReleaseNotesHelper.resolveStructuredSections("5.0.6", "https://github.com/YoMitsuApp/YoMiTsu/releases/tag/v5.0.6")
		assertTrue(sections.isNotEmpty())
		assertTrue(sections.any { it.kind == ReleaseSectionKind.NEW_FEATURES })
		assertTrue(sections.any { it.kind == ReleaseSectionKind.SOURCE_FIXES })
	}

	@Test
	fun `markdown release notes classify all four categories cleanly`() {
		val md = """
			## New Features
			- Added 10 dark-purple cyber-cat animated splash screens.
			- Added detailed in-app changelog screen.

			## Source & Parser Fixes
			- Wired universal Report Broken Source button in-place.

			## Bug Fixes
			- Fixed ContextThemeWrapper unwrap inside RecyclerViews.

			## Security & Performance
			- Zero-delay parallel launch on obsidian background.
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
	fun `bundled changelog contains v5_0_6 through v5_0_3 newest first`() {
		val merged = ReleaseNotesHelper.mergeWithBundled(
			listOf(
				ReleaseNotesEntry(
					version = "v5.0.6",
					tagName = "v5.0.6",
					codename = "YoMiTsu v5.0.6",
					publishedDate = "2026-12-28",
					htmlUrl = "https://github.com/YoMitsuApp/YoMiTsu/releases/tag/v5.0.6",
					sections = emptyList(),
					isFromGitHub = true,
				),
			),
		)
		val versions = merged.map { it.version }
		assertTrue("v5.0.6" in versions)
		assertTrue("v5.0.5" in versions)
		assertTrue("v5.0.4" in versions)
		assertTrue("v5.0.3" in versions)
		assertEquals("v5.0.6", merged.first().version)
		assertTrue(merged.first().sections.sumOf { it.items.size } >= 4)
	}

	@Test
	fun `cyber cat splash catalog has exactly 10 presets with default book_to_phone`() {
		assertEquals(10, StartupAnimationCatalog.entries.size)
		assertEquals("book_to_phone", StartupAnimationCatalog.defaultAnimation.id)
		assertEquals("midnight_neon_torii", StartupAnimationCatalog.findById("shrine_neko").id)
		assertEquals("amethyst_sakura_drift", StartupAnimationCatalog.findById("sakura_reader").id)
		assertEquals("book_to_phone", StartupAnimationCatalog.findById("unknown_legacy_id").id)
		assertEquals(7, StartupAnimationConfig.DEFAULT_DURATION_SECONDS)
		assertEquals(6, StartupAnimationConfig.MIN_DURATION_SECONDS)
		assertEquals(10, StartupAnimationConfig.MAX_DURATION_SECONDS)
	}
}
