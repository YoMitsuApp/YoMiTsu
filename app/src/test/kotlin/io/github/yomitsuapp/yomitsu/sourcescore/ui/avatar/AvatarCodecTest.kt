package io.github.yomitsuapp.yomitsu.sourcescore.ui.avatar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AvatarCodecTest {

	@Test
	fun `all family presets, supporter presets, crowns, and frames round-trip cleanly`() {
		for (family in AvatarFamily.entries) {
			assertTrue(family.presets.isNotEmpty())
			for (preset in family.presets + family.supporterPresets) {
				for (crown in listOf(false, true)) {
					for (frame in AvatarFrame.entries) {
						val spec = AvatarSpec(family, preset.state, hasCrown = crown, frame = frame)
						val encoded = AvatarCodec.encode(spec)
						val decoded = AvatarCodec.decode(encoded)
						assertEquals("round-trip failed for $encoded", spec, decoded)
					}
				}
			}
		}
	}

	@Test
	fun `family sizes match YoMiTsu Heroes and Emblems schema`() {
		assertEquals(listOf(8, 6), AvatarFamily.YOMITSU_HEROES.layerSizes)
		assertEquals(listOf(8, 6), AvatarFamily.YOMITSU_EMBLEMS.layerSizes)
		assertEquals(listOf(10, 5, 4, 5, 4, 5, 7), AvatarFamily.FANTASY_FOLK.layerSizes)
		assertEquals(listOf(10, 4, 4, 4, 6), AvatarFamily.FANTASY_CREATURES.layerSizes)
	}

	@Test
	fun `legacy koto1 and gcat1 codes safely map to YoMiTsu Heroes`() {
		val legacy = AvatarCodec.decode("koto1:00000")!!
		assertEquals(AvatarFamily.YOMITSU_HEROES, legacy.family)
		assertFalse(legacy.requiresSupporter)

		val legacyCat = AvatarCodec.decode("gcat1:1230102")!!
		assertEquals(AvatarFamily.YOMITSU_HEROES, legacyCat.family)
		assertFalse(legacyCat.requiresSupporter)
	}

	@Test
	fun `supporter requirements and free fallback mapping work cleanly`() {
		val freeHero = AvatarCodec.decode("ymh1:00")!!
		assertFalse(freeHero.requiresSupporter)
		assertEquals(freeHero, freeHero.toFreeEquivalent())

		val royalHero = AvatarCodec.decode("ymh1:31+c1+f2")!!
		assertTrue(royalHero.requiresSupporter)
		assertEquals("ymh1:31", royalHero.toFreeEquivalent().encode())
		assertFalse(royalHero.toFreeEquivalent().requiresSupporter)
	}

	@Test
	fun `decodePreferred prefers avatarV2 and falls back to legacy avatar`() {
		val preferred = AvatarCodec.decodePreferred("ymh1:31+c1+f2", "ymh1:00")
		assertEquals("ymh1:31+c1+f2", preferred?.encode())

		val legacyOnly = AvatarCodec.decodePreferred(null, "yme1:20")
		assertEquals("yme1:20", legacyOnly?.encode())
	}

	@Test
	fun `removed heritages, species, bad suffixes, and invalid codes are rejected`() {
		listOf(
			null,
			"",
			"   ",
			"ymh1:99",
			"ymh1:00+f4",
			"ymh1:00+f1+c1",
			"gfolk1:0500000",
			"gfant1:04000",
			"gfant1:00006",
			"folio1:00000",
			"relay1:00000",
			"nook1:00000",
			"gmanga1:00000",
			"https://example.com/avatar.png",
		).forEach { bad ->
			assertNull("expected $bad to fail decoding", AvatarCodec.decode(bad))
		}
	}

	@Test
	fun `fallback is deterministic per author seed and stays free`() {
		val first = AvatarCodec.decodeOrFallback(null, "reader#4f2a")
		val second = AvatarCodec.decodeOrFallback(null, "reader#4f2a")
		assertEquals(first, second)
		assertEquals(AvatarFamily.YOMITSU_HEROES, first.family)
		assertFalse(first.requiresSupporter)
		assertNotNull(AvatarCodec.decode(first.encode()))
	}
}
