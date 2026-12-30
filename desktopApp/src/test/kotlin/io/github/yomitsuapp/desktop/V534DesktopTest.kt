package io.github.yomitsuapp.desktop

import io.github.yomitsuapp.desktop.parsers.DesktopManhuarmCompositor
import io.github.yomitsuapp.desktop.parsers.DesktopParserBridge
import io.github.yomitsuapp.desktop.ui.formatDesktopServerLabel
import io.github.yomitsuapp.parsers.model.MangaPage
import io.github.yomitsuapp.parsers.site.madara.en.BubbleOverlayBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

class V534DesktopTest {

	@Test
	fun `DesktopManhuarmCompositor renders dialogue pixels onto blank bubble PNG and wraps lines`() {
		System.setProperty("java.awt.headless", "true")
		val blank = BufferedImage(400, 300, BufferedImage.TYPE_INT_ARGB).apply {
			val g = createGraphics()
			g.color = Color.WHITE
			g.fillRect(0, 0, width, height)
			g.dispose()
		}
		val baos = ByteArrayOutputStream()
		ImageIO.write(blank, "png", baos)
		val rawBytes = baos.toByteArray()

		val box = BubbleOverlayBox(
			left = 0.1f,
			top = 0.2f,
			width = 0.8f,
			height = 0.4f,
			pageWidth = 0f,
			pageHeight = 0f,
			text = "Hello world from Manhuarm!",
			normalized = true,
			centerAligned = false,
			fillColor = "#111111",
			outlineColor = "#FFFFFF",
			fontSize = 0.06f,
			isSign = false,
		)
		val composited = DesktopManhuarmCompositor.compositeBytes(rawBytes, listOf(box))
		val decoded = ImageIO.read(ByteArrayInputStream(composited))
		assertNotNull(decoded)
		assertEquals(400, decoded.width)
		assertEquals(300, decoded.height)

		var darkPixels = 0
		for (y in 0 until decoded.height) {
			for (x in 0 until decoded.width) {
				val rgb = decoded.getRGB(x, y)
				val r = (rgb shr 16) and 0xFF
				val g = (rgb shr 8) and 0xFF
				val b = rgb and 0xFF
				if (r < 120 && g < 120 && b < 120) darkPixels++
			}
		}
		assertTrue("Expected composited dark dialogue pixels > 100, got $darkPixels", darkPixels > 100)

		val wrapped = DesktopManhuarmCompositor.wrapLines("one two three four five", 10) { it.length }
		assertTrue(wrapped.size >= 2)
		assertFalse(wrapped.any { it.isBlank() })
	}

	@Test
	fun `formatDesktopServerLabel preserves exact site labels verbatim`() {
		val dummySource = DesktopParserBridge.allSources.first()
		val labeled = MangaPage(
			id = 1L,
			url = "https://geo.dailymotion.com/player.html?video=x9abc12",
			preview = "Hardsub English Dailymotion AX",
			source = dummySource,
		)
		assertEquals("Hardsub English Dailymotion AX", formatDesktopServerLabel(labeled, 0))

		val placeholder = labeled.copy(preview = "Select Video Server")
		assertEquals("Dailymotion", formatDesktopServerLabel(placeholder, 0))
	}
}
