package io.github.yomitsuapp.yomitsu.details.domain

import io.github.yomitsuapp.parsers.DirectParsersAccess
import io.github.yomitsuapp.parsers.model.ContentRating
import io.github.yomitsuapp.parsers.model.Manga
import io.github.yomitsuapp.parsers.model.MangaParserSource
import io.github.yomitsuapp.parsers.model.MediaDomain
import io.github.yomitsuapp.parsers.model.RATING_UNKNOWN
import io.github.yomitsuapp.yomitsu.core.model.MangaSourceInfo
import io.github.yomitsuapp.yomitsu.core.model.matchesRelatedSeed
import io.github.yomitsuapp.yomitsu.core.model.relatedHeading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(DirectParsersAccess::class)
class RelatedMangaFilterTest {

	private fun dummy(id: Long, source: MangaParserSource) = Manga(
		id = id,
		title = "Item $id",
		altTitles = emptySet(),
		url = "/item/$id",
		publicUrl = "https://example.com/item/$id",
		rating = RATING_UNKNOWN,
		contentRating = ContentRating.SAFE,
		coverUrl = null,
		tags = emptySet(),
		state = null,
		authors = emptySet(),
		source = source,
	)

	@Test
	fun matchesRelatedSeedRequiresSameSourceSamePanelAndDifferentId() {
		val seed = dummy(1L, MangaParserSource.ANIMEXIN)
		assertFalse(seed.matchesRelatedSeed(seed))
		assertTrue(dummy(2L, MangaParserSource.ANIMEXIN).matchesRelatedSeed(seed))
		assertFalse(dummy(3L, MangaParserSource.DONGHUASTREAM).matchesRelatedSeed(seed))
		assertFalse(dummy(4L, MangaParserSource.ANILISTANIME).matchesRelatedSeed(seed))
		assertFalse(dummy(5L, MangaParserSource.MANGADEX).matchesRelatedSeed(seed))
	}

	@Test
	fun matchesRelatedSeedUnwrapsMangaSourceInfoAndRejectsCrossSource() {
		val seed = dummy(10L, MangaParserSource.ANIMEXIN)
		val wrappedSame = dummy(11L, MangaParserSource.ANIMEXIN).copy(
			source = MangaSourceInfo(MangaParserSource.ANIMEXIN, isEnabled = true, isPinned = false),
		)
		val wrappedOther = dummy(12L, MangaParserSource.DONGHUASTREAM).copy(
			source = MangaSourceInfo(MangaParserSource.DONGHUASTREAM, isEnabled = true, isPinned = false),
		)
		assertTrue(wrappedSame.matchesRelatedSeed(seed))
		assertFalse(wrappedOther.matchesRelatedSeed(seed))
	}

	@Test
	fun relatedHeadingMatchesEveryPanelWorld() {
		assertEquals("Related Donghua", MediaDomain.DONGHUA.relatedHeading())
		assertEquals("Related Anime", MediaDomain.ANIME.relatedHeading())
		assertEquals("Related Novel", MediaDomain.NOVEL.relatedHeading())
		assertEquals("Related Drama", MediaDomain.DRAMA.relatedHeading())
		assertEquals("Related Comic", MediaDomain.COMIC.relatedHeading())
	}
}
