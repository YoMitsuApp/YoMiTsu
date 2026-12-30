package io.github.yomitsuapp.yomitsu

import android.app.Application
import androidx.preference.PreferenceManager
import io.github.yomitsuapp.parsers.model.ContentRating
import io.github.yomitsuapp.parsers.model.MediaDomain
import io.github.yomitsuapp.parsers.registry.ConfigurableSourceRegistryLoader
import io.github.yomitsuapp.yomitsu.core.model.MangaSource
import io.github.yomitsuapp.yomitsu.core.model.isNsfw
import io.github.yomitsuapp.yomitsu.core.parser.bundle.ActiveParsers
import io.github.yomitsuapp.yomitsu.core.parser.registry.RemoteRegistrySyncManager
import io.github.yomitsuapp.yomitsu.core.prefs.AppSettings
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
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.io.IOException

/**
 * Verifies remote JSON registry syncing, offline cache fallback, graceful HTTP 404 handling,
 * local `.json` import, and strict `isNsfw` / `ContentRating.ADULT` gating on Android.
 * Uses purely synthetic local JSON payloads and fake OkHttp interceptors (zero external requests).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class RemoteRegistryAndNsfwTest {

	@Before
	fun setUp() {
		ConfigurableSourceRegistryLoader.clear()
		ActiveParsers.notifyDynamicRegistryChanged()
		val app = RuntimeEnvironment.getApplication()
		PreferenceManager.getDefaultSharedPreferences(app).edit().clear().commit()
		java.io.File(app.filesDir, "remote_registry").deleteRecursively()
	}

	@After
	fun tearDown() {
		ConfigurableSourceRegistryLoader.clear()
		ActiveParsers.notifyDynamicRegistryChanged()
	}

	private fun manifestJson(vararg entries: String): String = """
		{
		  "version": 1,
		  "updatedAt": "2026-12-30T15:30:00Z",
		  "sources": [${entries.joinToString(",")}]
		}
	""".trimIndent()

	private val adultEntry = """
		{
		  "id": "SYNTH_ADULT_ANIME",
		  "displayName": "Synthetic Adult Anime",
		  "baseUrl": "https://adult.example.test",
		  "mediaDomain": "ANIME",
		  "isNsfw": true,
		  "contentRating": "ADULT",
		  "engineType": "HTML_TEMPLATE"
		}
	""".trimIndent()

	private val safeEntry = """
		{
		  "id": "SYNTH_SAFE_ANIME",
		  "displayName": "Synthetic Safe Anime",
		  "baseUrl": "https://safe.example.test",
		  "mediaDomain": "ANIME",
		  "isNsfw": false,
		  "contentRating": "SAFE",
		  "engineType": "HTML_TEMPLATE"
		}
	""".trimIndent()

	private val adultByRatingOnlyEntry = """
		{
		  "id": "SYNTH_RATING_ADULT",
		  "displayName": "Synthetic Rating Adult",
		  "baseUrl": "https://rating-adult.example.test",
		  "mediaDomain": "ANIME",
		  "isNsfw": false,
		  "contentRating": "ADULT",
		  "engineType": "JSON_API"
		}
	""".trimIndent()

	@Test
	fun `remote fetch caches manifests and falls back cleanly on offline and HTTP 404`() = runBlocking {
		val app = RuntimeEnvironment.getApplication()
		var mode = "ok"
		val client = OkHttpClient.Builder()
			.addInterceptor(
				Interceptor { chain ->
					val req = chain.request()
					when (mode) {
						"offline" -> throw IOException("simulated offline")
						"404" -> Response.Builder()
							.request(req)
							.protocol(Protocol.HTTP_1_1)
							.code(404)
							.message("Not Found")
							.body("".toResponseBody("text/plain".toMediaType()))
							.build()
						else -> Response.Builder()
							.request(req)
							.protocol(Protocol.HTTP_1_1)
							.code(200)
							.message("OK")
							.body(manifestJson(adultEntry, safeEntry, adultByRatingOnlyEntry).toResponseBody("application/json".toMediaType()))
							.build()
					}
				},
			)
			.build()

		val manager = RemoteRegistrySyncManager(app, client)

		// 1. Live sync succeeds and activates dynamic sources immediately without restart.
		val okResults = manager.syncAllNow()
		assertEquals(1, okResults.size)
		assertTrue(okResults.single().success)
		assertEquals(3, okResults.single().sourceCount)
		assertNotNull(ActiveParsers.findSource("SYNTH_ADULT_ANIME"))
		assertNotNull(ActiveParsers.findSource("SYNTH_SAFE_ANIME"))
		assertNotNull(ActiveParsers.findSource("SYNTH_RATING_ADULT"))

		// 2. Clear in-memory registry and verify offline mode reloads cleanly from disk cache.
		ConfigurableSourceRegistryLoader.clear()
		ActiveParsers.notifyDynamicRegistryChanged()
		mode = "offline"
		val offlineResults = manager.syncAllNow()
		assertEquals(1, offlineResults.size)
		assertFalse(offlineResults.single().success)
		assertEquals(3, offlineResults.single().sourceCount)
		assertNotNull(ActiveParsers.findSource("SYNTH_SAFE_ANIME"))

		// 3. HTTP 404 is handled gracefully (success=true) while keeping cached sources intact.
		mode = "404"
		val notFoundResults = manager.syncAllNow()
		assertTrue(notFoundResults.single().success)
		assertEquals(3, notFoundResults.single().sourceCount)
		assertNotNull(ActiveParsers.findSource("SYNTH_ADULT_ANIME"))

		// 4. Cold-start cache loader restores sources without network access.
		ConfigurableSourceRegistryLoader.clear()
		val freshManager = RemoteRegistrySyncManager(app, client)
		assertEquals(3, freshManager.loadCachedOnStartup())
		assertNotNull(ActiveParsers.findSource("SYNTH_RATING_ADULT"))

		// 5. Removing repository clears both cache and registered dynamic sources.
		freshManager.removeRepositoryUrl(RemoteRegistrySyncManager.DEFAULT_REGISTRY_URL)
		assertNull(ActiveParsers.findSource("SYNTH_SAFE_ANIME"))
	}

	@Test
	fun `local json import and nsfw gating strictly enforce ADULT and isNsfw flags`() = runBlocking {
		val app = RuntimeEnvironment.getApplication()
		val manager = RemoteRegistrySyncManager(app, OkHttpClient())

		val importRes = manager.importLocalManifestJson(manifestJson(adultEntry, safeEntry, adultByRatingOnlyEntry))
		assertTrue(importRes.success)
		assertEquals(3, importRes.sourceCount)

		val adultSource = MangaSource("SYNTH_ADULT_ANIME")
		val safeSource = MangaSource("SYNTH_SAFE_ANIME")
		val ratingAdultSource = MangaSource("SYNTH_RATING_ADULT")

		assertTrue(adultSource.isNsfw())
		assertFalse(safeSource.isNsfw())
		assertTrue(ratingAdultSource.isNsfw())

		val loadedAdult = ConfigurableSourceRegistryLoader.findSource("SYNTH_RATING_ADULT")!!
		assertEquals(MediaDomain.ANIME, loadedAdult.mediaDomain)
		assertEquals(ContentRating.ADULT, loadedAdult.contentRating)

		// Verify AppSettings polarity: when NSFW is disabled (hidden), adult dynamic sources are gated out.
		val settings = AppSettings(app)
		val pool = listOf(adultSource, safeSource, ratingAdultSource)

		settings.isNsfwContentDisabled = true
		val visibleWhenHidden = pool.filterNot { settings.isNsfwContentDisabled && it.isNsfw() }
		assertEquals(listOf(safeSource), visibleWhenHidden)

		settings.isNsfwContentDisabled = false
		val visibleWhenShown = pool.filterNot { settings.isNsfwContentDisabled && it.isNsfw() }
		assertEquals(3, visibleWhenShown.size)

		// Verify invalid JSON is rejected cleanly without crashing.
		val badImport = manager.importLocalManifestJson("{not-valid-json")
		assertFalse(badImport.success)
		assertTrue(badImport.message.contains("Invalid", ignoreCase = true))
	}
}
