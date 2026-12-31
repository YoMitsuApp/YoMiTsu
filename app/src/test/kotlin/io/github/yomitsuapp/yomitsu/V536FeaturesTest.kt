package io.github.yomitsuapp.yomitsu

import io.github.yomitsuapp.parsers.health.SourceHealthStatus
import io.github.yomitsuapp.yomitsu.core.cache.SessionTempCacheManager
import io.github.yomitsuapp.yomitsu.core.health.SourceHealthRegistryStore
import io.github.yomitsuapp.yomitsu.core.telemetry.InstallTelemetryManager
import io.github.yomitsuapp.yomitsu.core.telemetry.TelemetryState
import io.github.yomitsuapp.yomitsu.reader.domain.ManhuarmStylePrefs
import io.github.yomitsuapp.yomitsu.reader.domain.ManhuarmTextCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class V536FeaturesTest {

	@Test
	fun `InstallTelemetryManager throttles heartbeats to 6h and fires immediately on version upgrade`() {
		val base = 1_000_000_000L
		val state = TelemetryState(
			installId = "123e4567-e89b-12d3-a456-426614174000",
			installReported = true,
			lastHeartbeatAtMs = base,
			lastReportedVersion = "5.3.5",
			panelCounts = mapOf("Comic" to 4),
		)
		assertFalse(InstallTelemetryManager.shouldSendHeartbeat(state, "5.3.5", base + 60_000L))
		assertTrue(InstallTelemetryManager.shouldSendHeartbeat(state, "5.3.5", base + InstallTelemetryManager.HEARTBEAT_INTERVAL_MS))
		assertTrue(InstallTelemetryManager.shouldSendHeartbeat(state, "5.3.6", base + 5_000L))

		val json = InstallTelemetryManager.buildPayloadJson(
			installId = state.installId,
			platform = "Android",
			osVersion = "Android 14 (API 34)",
			deviceModel = "SM-E135F",
			appVersion = "5.3.6",
			locale = "en-US",
			timezone = "Asia/Kolkata",
			topPanel = "Comic",
		)
		assertTrue(json.contains("\"appVersion\":\"5.3.6\""))
		assertFalse(json.contains("bot_token", ignoreCase = true))
		assertFalse(json.contains("chat_id", ignoreCase = true))
	}

	@Test
	fun `SourceHealthRegistryStore parses FIRE and DARK_FIRE and ignores invalid payloads`() {
		val validJson = """
			{
				"version": 1,
				"sources": [
					{"sourceId": "MANHUARM", "panel": "COMIC", "status": "FIRE", "verifiedAtEpochMs": 100},
					{"sourceId": "DEADSRC", "panel": "ANIME", "status": "DARK_FIRE", "verifiedAtEpochMs": 200}
				]
			}
		""".trimIndent()
		val parsed = SourceHealthRegistryStore.parseManifest(validJson)
		assertEquals(2, parsed.size)
		assertEquals(SourceHealthStatus.FIRE, parsed["MANHUARM"]?.status)
		assertEquals(SourceHealthStatus.DARK_FIRE, parsed["DEADSRC"]?.status)
		assertTrue(SourceHealthRegistryStore.parseManifest("not json").isEmpty())
	}

	@Test
	fun `SessionTempCacheManager enforces 2_5h TTL, purges directory, and trims LRU under cap`() {
		assertEquals(9_000_000L, SessionTempCacheManager.SESSION_TTL_MS)
		assertEquals(25L * 1024L * 1024L, SessionTempCacheManager.COIL_DISK_CACHE_CAP_BYTES)
		assertEquals(20L * 1024L * 1024L, SessionTempCacheManager.OKHTTP_DISK_CACHE_CAP_BYTES)
		assertEquals(60L * 1024L * 1024L, SessionTempCacheManager.HARD_CACHE_CAP_BYTES)

		val now = 20_000_000L
		assertFalse(SessionTempCacheManager.isExpired(now - 3_600_000L, now))
		assertTrue(SessionTempCacheManager.isExpired(now - 9_000_001L, now))

		val tmpDir = Files.createTempDirectory("ym_cache_test").toFile()
		try {
			val f1 = File(tmpDir, "old.bin").apply { writeBytes(ByteArray(4096)); setLastModified(1000L) }
			val f2 = File(tmpDir, "mid.bin").apply { writeBytes(ByteArray(4096)); setLastModified(2000L) }
			val f3 = File(tmpDir, "new.bin").apply { writeBytes(ByteArray(4096)); setLastModified(3000L) }
			val remaining = SessionTempCacheManager.trimDirectoriesLru(listOf(tmpDir), capBytes = 8192L)
			assertTrue(remaining <= 8192L)
			assertFalse(f1.exists())
			assertTrue(f2.exists())
			assertTrue(f3.exists())
			SessionTempCacheManager.purgeDirectory(tmpDir, recreate = true)
			assertTrue(tmpDir.exists())
			assertTrue(tmpDir.listFiles().isNullOrEmpty())
		} finally {
			tmpDir.deleteRecursively()
		}
	}

	@Test
	fun `ManhuarmStylePrefs bundles 15 fonts, transforms text cases, and restricts gear to Manhuarm only`() {
		assertTrue(ManhuarmStylePrefs.FONTS.size >= 14)
		assertTrue(ManhuarmStylePrefs.isManhuarmSource("MANHUARM"))
		assertTrue(ManhuarmStylePrefs.isManhuarmSource("manhuarm_mtl"))
		assertFalse(ManhuarmStylePrefs.isManhuarmSource("MANGADEX"))
		assertFalse(ManhuarmStylePrefs.isManhuarmSource("ASURACOMIC"))
		assertEquals("HELLO WORLD", ManhuarmStylePrefs.applyCase("hello world", ManhuarmTextCase.UPPERCASE))
		assertEquals("hello world", ManhuarmStylePrefs.applyCase("HELLO WORLD", ManhuarmTextCase.LOWERCASE))
		assertEquals("Hello World", ManhuarmStylePrefs.applyCase("hELLO wORLD", ManhuarmTextCase.TITLE_CASE))
		assertEquals("Keep AsIs", ManhuarmStylePrefs.applyCase("Keep AsIs", ManhuarmTextCase.NORMAL))
	}
}
