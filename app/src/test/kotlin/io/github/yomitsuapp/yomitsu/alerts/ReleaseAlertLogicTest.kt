package io.github.yomitsuapp.yomitsu.alerts

import io.github.yomitsuapp.parsers.DirectParsersAccess
import io.github.yomitsuapp.parsers.model.MangaChapter
import io.github.yomitsuapp.parsers.model.MangaParserSource
import io.github.yomitsuapp.yomitsu.alerts.data.ReleaseAlertEntity
import io.github.yomitsuapp.yomitsu.alerts.work.ReleaseAlertWorker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(DirectParsersAccess::class)
class ReleaseAlertLogicTest {

	private fun chapter(id: Long, number: Float, title: String) = MangaChapter(
		id = id,
		title = title,
		number = number,
		volume = 0,
		url = "/ep-$id",
		scanlator = null,
		uploadDate = 0L,
		branch = null,
		source = MangaParserSource.ANIMEXIN,
	)

	private fun sub(lastId: Long, lastNum: Float, lastTitle: String, domain: String = "DONGHUA") =
		ReleaseAlertEntity(
			mangaId = 42L,
			sourceName = "ANIMEXIN",
			mediaDomain = domain,
			title = "Test Series",
			url = "/test",
			publicUrl = "https://animexin.dev/test",
			coverUrl = null,
			lastKnownChapterId = lastId,
			lastKnownChapterNumber = lastNum,
			lastKnownChapterTitle = lastTitle,
			lastCheckedAt = 0L,
			enabled = true,
		)

	@Test
	fun detectsOnlyNewlyAddedEpisodesAfterKnownSnapshot() {
		val live = listOf(
			chapter(1L, 1f, "Episode 1"),
			chapter(2L, 2f, "Episode 2"),
			chapter(3L, 3f, "Episode 3"),
			chapter(4L, 4f, "Episode 4"),
		)
		val detected = ReleaseAlertWorker.detectNewReleases(sub(2L, 2f, "Episode 2"), live)
		assertEquals(listOf(3L, 4L), detected.map { it.id })
	}

	@Test
	fun returnsEmptyWhenNoNewReleaseExists() {
		val live = listOf(chapter(1L, 1f, "Ep 1"), chapter(2L, 2f, "Ep 2"))
		assertTrue(ReleaseAlertWorker.detectNewReleases(sub(2L, 2f, "Ep 2"), live).isEmpty())
	}

	@Test
	fun usesStreamingVsReadingNotificationTitles() {
		assertEquals("New Episode Released", ReleaseAlertWorker.notificationTitleForDomain("ANIME"))
		assertEquals("New Episode Released", ReleaseAlertWorker.notificationTitleForDomain("DONGHUA"))
		assertEquals("New Episode Released", ReleaseAlertWorker.notificationTitleForDomain("DRAMA"))
		assertEquals("New Chapter Released", ReleaseAlertWorker.notificationTitleForDomain("COMIC"))
		assertEquals("New Chapter Released", ReleaseAlertWorker.notificationTitleForDomain("NOVEL"))
	}
}
