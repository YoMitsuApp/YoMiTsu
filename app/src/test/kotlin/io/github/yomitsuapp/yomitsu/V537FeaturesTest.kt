package io.github.yomitsuapp.yomitsu

import io.github.yomitsuapp.yomitsu.reader.domain.ManhuarmWebViewOcrFetcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V537FeaturesTest {

	@Test
	fun manhuarmAdBlockerAndDomainGuardWorkCorrectly() {
		assertTrue(ManhuarmWebViewOcrFetcher.isBlockedAdUrl("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js"))
		assertTrue(ManhuarmWebViewOcrFetcher.isBlockedAdUrl("https://cdn.popads.net/pop.js"))
		assertTrue(ManhuarmWebViewOcrFetcher.isBlockedAdUrl("https://adsterra.com/banner.js"))
		assertFalse(ManhuarmWebViewOcrFetcher.isBlockedAdUrl("https://manhuarm.com/manga/title/chapter-1/"))
		assertFalse(ManhuarmWebViewOcrFetcher.isBlockedAdUrl("https://cdn.manhuarmtl.com/001.webp"))

		assertTrue(ManhuarmWebViewOcrFetcher.isAllowedManhuarmUrl("https://manhuarm.com/manga/foo/"))
		assertTrue(ManhuarmWebViewOcrFetcher.isAllowedManhuarmUrl("https://cdn.manhuarmtl.com/img.webp"))
		assertFalse(ManhuarmWebViewOcrFetcher.isAllowedManhuarmUrl("https://evil-redirect.example/offer"))
		assertFalse(ManhuarmWebViewOcrFetcher.isAllowedManhuarmUrl("https://popcash.net/click"))
	}

	@Test
	fun versionIsBumpedTo537() {
		assertEquals("5.3.7", BuildConfig.VERSION_NAME)
		assertEquals(5037, BuildConfig.VERSION_CODE)
	}
}
