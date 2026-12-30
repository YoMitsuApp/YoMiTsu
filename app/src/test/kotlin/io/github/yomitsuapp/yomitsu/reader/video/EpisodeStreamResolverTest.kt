package io.github.yomitsuapp.yomitsu.reader.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodeStreamResolverTest {

	@Test
	fun adUrlsAreFilteredOutIncludingAadsAndPopunders() {
		assertTrue(EpisodeStreamResolver.isAdUrl("https://acceptable.a-ads.com/23456"))
		assertTrue(EpisodeStreamResolver.isAdUrl("https://cdn.popads.net/pop.js"))
		assertTrue(EpisodeStreamResolver.isAdUrl("https://example.com/ads/banner.js"))
		assertFalse(EpisodeStreamResolver.isAdUrl("https://cdn.example.com/video/master.m3u8"))
	}

	@Test
	fun detectsHlsDashAndProgressiveStreamKinds() {
		assertEquals(StreamKind.HLS, EpisodeStreamResolver.detectStreamKind("https://cdn.example.com/stream/master.m3u8?token=1"))
		assertEquals(StreamKind.DASH, EpisodeStreamResolver.detectStreamKind("https://cdn.example.com/video/manifest.mpd"))
		assertEquals(StreamKind.SMOOTH_STREAMING, EpisodeStreamResolver.detectStreamKind("https://cdn.example.com/video.ism/Manifest"))
		assertEquals(StreamKind.PROGRESSIVE, EpisodeStreamResolver.detectStreamKind("https://cdn.example.com/ep1.mp4"))
	}

	@Test
	fun extractDirectMediaPrefersAdaptiveManifestAndSkipsAds() {
		val html = """
			<script>
				var ad = "https://acceptable.a-ads.com/banner.mp4";
				var config = { file: "https:\/\/cdn.example.com\/ep1\/720p.mp4" };
				var hls = "https://cdn.example.com/ep1/master.m3u8?sig=abc";
			</script>
		""".trimIndent()
		assertEquals(
			"https://cdn.example.com/ep1/master.m3u8?sig=abc",
			EpisodeStreamResolver.extractDirectMediaFromBody(html, "https://embed.example.com/v/1"),
		)
	}

	@Test
	fun extractsDailymotionIdAndAppliesMatchingEmbedHeaders() {
		assertEquals("x84sh87", EpisodeStreamResolver.extractDailymotionVideoId("https://www.dailymotion.com/embed/video/x84sh87"))
		assertEquals("x84sh87", EpisodeStreamResolver.extractDailymotionVideoId("https://geo.dailymotion.com/player.html?video=x84sh87"))
		val dmHeaders = EpisodeStreamResolver.embedHeadersFor("https://geo.dailymotion.com/player.html?video=x84sh87", "https://animexin.dev/ep-1/")
		assertEquals("https://www.dailymotion.com/", dmHeaders["Referer"])
		assertEquals("https://www.dailymotion.com", dmHeaders["Origin"])
		val thirdPartyHeaders = EpisodeStreamResolver.embedHeadersFor("https://vidhide.com/e/abc", "https://animexin.dev/ep-1/")
		assertEquals("https://animexin.dev/ep-1/", thirdPartyHeaders["Referer"])
		assertEquals("https://animexin.dev", thirdPartyHeaders["Origin"])
	}
}
