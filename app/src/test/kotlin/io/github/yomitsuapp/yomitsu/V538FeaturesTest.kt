package io.github.yomitsuapp.yomitsu

import io.github.yomitsuapp.yomitsu.core.model.MangaSource
import io.github.yomitsuapp.parsers.site.madara.en.BubbleOverlayBox
import io.github.yomitsuapp.yomitsu.core.exceptions.resolve.CaptchaHandler
import io.github.yomitsuapp.yomitsu.core.telemetry.InstallTelemetryManager
import io.github.yomitsuapp.yomitsu.core.telemetry.TelemetryState
import io.github.yomitsuapp.yomitsu.reader.domain.ManhuarmBubbleCompositor
import io.github.yomitsuapp.yomitsu.reader.domain.ManhuarmStylePrefs
import io.github.yomitsuapp.yomitsu.reader.translate.BubbleTargetLanguage
import io.github.yomitsuapp.yomitsu.reader.translate.LiveBubbleTranslatorManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V538FeaturesTest {

	@Test
	fun captchaNotificationGuardBlocksBackgroundCallsAndUsesDeterministicIds() {
		assertFalse(CaptchaHandler.shouldPostCaptchaNotification(notify = false, isAppForeground = false))
		assertFalse(CaptchaHandler.shouldPostCaptchaNotification(notify = false, isAppForeground = true))
		assertFalse(CaptchaHandler.shouldPostCaptchaNotification(notify = true, isAppForeground = false))
		assertTrue(CaptchaHandler.shouldPostCaptchaNotification(notify = true, isAppForeground = true))

		val id1 = CaptchaHandler.notificationIdFor(MangaSource("QIDIAN"))
		val id2 = CaptchaHandler.notificationIdFor(MangaSource("QIDIAN"))
		assertEquals(id1, id2)
		assertEquals("captcha", CaptchaHandler.notificationTag())
	}

	@Test
	fun liveBubbleTranslatorSupports40PlusLanguagesAndParsersSafely() {
		assertTrue("Expected 40+ target languages", BubbleTargetLanguage.entries.size >= 40)
		assertEquals(BubbleTargetLanguage.PORTUGUESE_BR, BubbleTargetLanguage.fromCode("pt"))
		assertEquals(BubbleTargetLanguage.CHINESE_SIMPLIFIED, BubbleTargetLanguage.fromCode("zh-CN"))

		val glossary = mapOf("仙帝" to "Immortal Emperor")
		assertEquals(
			"The Immortal Emperor arrived",
			LiveBubbleTranslatorManager.applyGlossary("The 仙帝 arrived", glossary),
		)

		val gtxSample = """[[["Hello world","Bonjour le monde",null,null,1]],null,"fr"]"""
		assertEquals("Hello world", LiveBubbleTranslatorManager.parseGoogleGtxResponse(gtxSample))

		val llmSample = "```json\n[\"Hi\",\"Bye\"]\n```"
		assertEquals(listOf("Hi", "Bye"), LiveBubbleTranslatorManager.parseJsonStringArray(llmSample, 2))

		assertTrue(ManhuarmStylePrefs.isManhuarmSource("MANHUARM"))
		assertFalse(ManhuarmStylePrefs.isManhuarmSource("MANGADEX"))
	}

	@Test
	fun manhuarmOverlayJsonRoundTripsFor2_5hSessionCache() {
		val box = BubbleOverlayBox(
			left = 0.12f,
			top = 0.25f,
			width = 0.30f,
			height = 0.14f,
			pageWidth = 940f,
			pageHeight = 1400f,
			text = "KWON SU-GYEOM.",
			normalized = true,
			centerAligned = false,
			fillColor = "#111111",
			outlineColor = "#FFFFFF",
			fontSize = 0.03f,
			isSign = false,
			bgColor = "#FFFFFF",
			fontWeight = "bold",
			fontStyle = "italic",
			textTransform = "uppercase",
			fontScale = 1.15f,
		)
		val encoded = ManhuarmBubbleCompositor.encodeOverlayMapJson(mapOf("001.webp" to listOf(box)))
		val decoded = ManhuarmBubbleCompositor.decodeOverlayMapJson(encoded)
		val list = decoded["001.webp"]
		assertNotNull(list)
		assertEquals(1, list!!.size)
		assertEquals("KWON SU-GYEOM.", list[0].text)
		assertEquals("bold", list[0].fontWeight)
		assertEquals(1.15f, list[0].fontScale, 0.001f)
	}

	@Test
	fun telemetryHeartbeatIsThrottledTo24Hours() {
		assertEquals(24L * 60L * 60L * 1000L, InstallTelemetryManager.HEARTBEAT_INTERVAL_MS)
		val base = TelemetryState(
			installId = "123e4567-e89b-12d3-a456-426614174000",
			installReported = true,
			lastHeartbeatAtMs = 1_000_000L,
			lastReportedVersion = "5.3.8",
			panelCounts = emptyMap(),
		)
		assertFalse(InstallTelemetryManager.shouldSendHeartbeat(base, "5.3.8", 1_000_000L + 12L * 3600_000L))
		assertTrue(InstallTelemetryManager.shouldSendHeartbeat(base, "5.3.8", 1_000_000L + 24L * 3600_000L))
		assertTrue(InstallTelemetryManager.shouldSendHeartbeat(base, "5.3.9", 1_000_000L + 60_000L))
	}

	@Test
	fun versionIsBumpedTo538() {
		assertEquals("5.3.8", BuildConfig.VERSION_NAME)
		assertEquals(5038, BuildConfig.VERSION_CODE)
	}
}
