package io.github.yomitsuapp.yomitsu.reader.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ManhuarmBubbleCompositorTest {

	@Test
	fun parsesPreHydratedDomOverlays() {
		val html = """
			<div id="ocr-global-overlay-container">
				<div id="ocr-text-002_webp-1" class="manga-ocr-button-overlay ocr-k-dialogue"
					data-page-width="940" data-box-width="300" data-box-height="120"
					data-base-font-size="24" data-fill="#0e0e0e" data-kind="dialogue"
					data-text="Two whole hours later."
					style="left: 466.2px; top: 342.7px; width: 276px; height: 120px;">
					Two whole hours later.
				</div>
			</div>
		""".trimIndent()
		val map = ManhuarmBubbleCompositor.parseChapterOcrMap(html)
		val boxes = map["002_webp"].orEmpty()
		assertEquals(1, boxes.size)
		assertEquals("Two whole hours later.", boxes[0].text)
		assertEquals(940f, boxes[0].pageWidth, 0.01f)
		assertTrue(boxes[0].centerAligned)
	}

	@Test
	fun parsesInlineScriptOcrJson() {
		val html = """
			<html><head><script>
				window.mrmOcrData = {
					"000.webp": {
						"width": 940,
						"height": 2400,
						"boxes": [
							{"x": 100, "y": 200, "w": 220, "h": 90, "text": "Hello!", "kind": "dialogue"}
						]
					}
				};
			</script></head><body></body></html>
		""".trimIndent()
		val map = ManhuarmBubbleCompositor.parseChapterOcrMap(html)
		val boxes = map["000.webp"].orEmpty()
		assertEquals(1, boxes.size)
		assertEquals("Hello!", boxes[0].text)
		assertEquals(100f, boxes[0].left, 0.01f)
		assertEquals(940f, boxes[0].pageWidth, 0.01f)
	}

	@Test
	fun parsesFragmentParamsCleanly() {
		val params = ManhuarmBubbleCompositor.parseFragmentParams(
			"ym_ocr_ch=https%3A%2F%2Fmanhuarm.com%2Fmanga%2Fx%2Fch-1%2F&ym_ocr_p=002.webp",
		)
		assertEquals("https://manhuarm.com/manga/x/ch-1/", params["ym_ocr_ch"])
		assertEquals("002.webp", params["ym_ocr_p"])
	}
}
