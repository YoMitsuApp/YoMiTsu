package io.github.yomitsuapp.yomitsu

import io.github.yomitsuapp.yomitsu.reader.video.EpisodeStreamResolver
import io.github.yomitsuapp.yomitsu.reader.video.StreamKind
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class V534AndroidTest {

	@Test
	fun `resolveDisplayLabel preserves exact website server labels and only falls back for blank or placeholders`() {
		assertEquals(
			"Hardsub English Dailymotion AX",
			EpisodeStreamResolver.resolveDisplayLabel(
				siteLabel = "  Hardsub   English Dailymotion AX ",
				url = "https://geo.dailymotion.com/player.html?video=x9abc12",
				index = 0,
			),
		)
		assertEquals(
			"All Sub Player Rumble AX",
			EpisodeStreamResolver.resolveDisplayLabel(
				siteLabel = "All Sub Player Rumble AX",
				url = "https://rumble.com/embed/v1234/",
				index = 1,
			),
		)
		assertEquals(
			"Dailymotion",
			EpisodeStreamResolver.resolveDisplayLabel(
				siteLabel = "Select Video Server",
				url = "https://geo.dailymotion.com/player.html?video=x9abc12",
				index = 0,
			),
		)
		assertEquals(
			"Odysee",
			EpisodeStreamResolver.resolveDisplayLabel(
				siteLabel = "",
				url = "https://odysee.com/\$/embed/test/1",
				index = 2,
			),
		)
		assertEquals(
			"Hardsub English Dailymotion AX • 1080p",
			EpisodeStreamResolver.resolveDisplayLabel(
				siteLabel = "Hardsub English Dailymotion AX",
				url = "https://cdn.example.test/master.m3u8",
				index = 0,
				qualityTag = "1080p",
			),
		)
	}

	@Test
	fun `resolve passes exact site label through for direct streams and Dailymotion metadata resolution`() {
		val direct = EpisodeStreamResolver.resolve(
			rawUrl = "https://cdn.example.test/video/master.m3u8",
			initialReferer = "https://animexin.dev/",
			serverLabel = "Hardsub Indonesia Odysee AX",
		)
		assertNotNull(direct)
		assertEquals("Hardsub Indonesia Odysee AX", direct!!.label)
		assertEquals(StreamKind.HLS, direct.streamKind)

		val mockClient = OkHttpClient.Builder()
			.addInterceptor(Interceptor { chain ->
				val json = """{"qualities":{"auto":[{"type":"application/x-mpegURL","url":"https://www.dailymotion.com/cdn/manifest/video/x9abc12.m3u8"}]}}"""
				Response.Builder()
					.request(chain.request())
					.protocol(Protocol.HTTP_1_1)
					.code(200)
					.message("OK")
					.body(json.toResponseBody("application/json".toMediaType()))
					.build()
			})
			.build()

		val dm = EpisodeStreamResolver.resolve(
			rawUrl = "https://geo.dailymotion.com/player.html?video=x9abc12",
			client = mockClient,
			serverLabel = "Hardsub English Dailymotion AX",
		)
		assertNotNull(dm)
		assertEquals("Hardsub English Dailymotion AX", dm!!.label)
		assertEquals(StreamKind.HLS, dm.streamKind)
	}
}
