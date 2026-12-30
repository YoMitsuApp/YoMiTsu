package io.github.yomitsuapp.desktop

import io.github.yomitsuapp.desktop.model.DesktopWorld
import io.github.yomitsuapp.desktop.parsers.DesktopParserBridge
import io.github.yomitsuapp.desktop.parsers.DesktopRemoteRegistrySyncManager
import io.github.yomitsuapp.parsers.registry.ConfigurableSourceRegistryLoader
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.nio.file.Files

class DesktopRemoteRegistryAndNsfwTest {

	@After
	fun tearDown() {
		ConfigurableSourceRegistryLoader.clear()
	}

	@Test
	fun `desktop registry sync handles ok offline 404 local import and nsfw gating`() = runBlocking {
		val tmpDir = Files.createTempDirectory("yomitsu-desktop-reg-test").toFile()
		var mode = "ok"
		val payload = """
			{
			  "version": 1,
			  "updatedAt": "2026-12-30T15:35:00Z",
			  "sources": [
			    {
			      "id": "DT_SYNTH_ADULT",
			      "displayName": "Desktop Synth Adult",
			      "baseUrl": "https://dt-adult.example.test",
			      "mediaDomain": "ANIME",
			      "isNsfw": true,
			      "contentRating": "ADULT",
			      "engineType": "HTML_TEMPLATE"
			    },
			    {
			      "id": "DT_SYNTH_SAFE",
			      "displayName": "Desktop Synth Safe",
			      "baseUrl": "https://dt-safe.example.test",
			      "mediaDomain": "ANIME",
			      "isNsfw": false,
			      "contentRating": "SAFE",
			      "engineType": "HTML_TEMPLATE"
			    }
			  ]
			}
		""".trimIndent()

		val fakeClient = OkHttpClient.Builder()
			.addInterceptor(
				Interceptor { chain ->
					val req = chain.request()
					when (mode) {
						"offline" -> throw IOException("offline")
						"404" -> Response.Builder()
							.request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
							.body("".toResponseBody("text/plain".toMediaType())).build()
						else -> Response.Builder()
							.request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
							.body(payload.toResponseBody("application/json".toMediaType())).build()
					}
				},
			)
			.build()

		try {
			val mgr = DesktopRemoteRegistrySyncManager(storageDir = tmpDir, httpClient = fakeClient)
			val okRes = mgr.syncAllNow()
			assertTrue(okRes.single().ok)
			assertEquals(2, okRes.single().sourceCount)

			// Verify DesktopParserBridge picks up dynamic sources immediately without lazy staleness.
			val animeWithNsfw = DesktopParserBridge.sourcesForWorld(DesktopWorld.ANIME, includeNsfw = true)
			val animeWithoutNsfw = DesktopParserBridge.sourcesForWorld(DesktopWorld.ANIME, includeNsfw = false)
			assertNotNull(animeWithNsfw.firstOrNull { it.name == "DT_SYNTH_ADULT" })
			assertNotNull(animeWithNsfw.firstOrNull { it.name == "DT_SYNTH_SAFE" })
			assertNull(animeWithoutNsfw.firstOrNull { it.name == "DT_SYNTH_ADULT" })
			assertNotNull(animeWithoutNsfw.firstOrNull { it.name == "DT_SYNTH_SAFE" })

			// Offline falls back cleanly to cached file.
			ConfigurableSourceRegistryLoader.clear()
			mode = "offline"
			val offRes = mgr.syncAllNow()
			assertFalse(offRes.single().ok)
			assertEquals(2, offRes.single().sourceCount)

			// 404 is treated gracefully while preserving cache.
			mode = "404"
			val notFound = mgr.syncAllNow()
			assertTrue(notFound.single().ok)
			assertEquals(2, notFound.single().sourceCount)

			// Local JSON import works offline.
			val localJson = """{"version":1,"sources":[{"id":"DT_LOCAL_1","displayName":"Local One","baseUrl":"https://local.example.test","mediaDomain":"ANIME","isNsfw":false}]}"""
			val imported = mgr.importLocalManifestJson(localJson)
			assertTrue(imported.ok)
			assertEquals(1, imported.sourceCount)
			assertNotNull(DesktopParserBridge.sourcesForWorld(DesktopWorld.ANIME, includeNsfw = false).firstOrNull { it.name == "DT_LOCAL_1" })
		} finally {
			tmpDir.deleteRecursively()
		}
	}
}
