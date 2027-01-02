package io.github.yomitsuapp.yomitsu.core.sync

import io.github.yomitsuapp.parsers.model.Manga
import io.github.yomitsuapp.parsers.model.MangaChapter
import io.github.yomitsuapp.yomitsu.core.cache.SessionTempCacheManager
import io.github.yomitsuapp.yomitsu.core.parser.MangaRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Proactive background sync bot pre-fetching upcoming chapters / episode server lists into
 * [SessionTempCacheManager] using a bounded dispatcher (`Dispatchers.IO.limitedParallelism(3)`),
 * `Semaphore(2)`, and strict `4s` per-probe timeouts so navigation never stalls.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class SourceBackgroundSyncBot @Inject constructor(
	private val repositoryFactory: MangaRepository.Factory,
	private val tempCache: SessionTempCacheManager,
	private val manhuarmBubbleCompositor: io.github.yomitsuapp.yomitsu.reader.domain.ManhuarmBubbleCompositor,
	@io.github.yomitsuapp.yomitsu.core.network.MangaHttpClient private val okHttp: okhttp3.OkHttpClient,
) {
	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(3))
	private val semaphore = Semaphore(2)
	private var activeSourceKey: String? = null
	private var activeJob: Job? = null

	fun prefetchUpcoming(
		manga: Manga,
		chapters: List<MangaChapter>,
		currentIndex: Int,
		lookaheadCount: Int = 2,
	) {
		val sourceKey = "${manga.source.name}:${manga.id}"
		if (activeSourceKey != sourceKey) {
			cancelActive()
			activeSourceKey = sourceKey
		}
		val upcoming = chapters.drop((currentIndex + 1).coerceAtLeast(0)).take(lookaheadCount)
		if (upcoming.isEmpty()) return

		activeJob?.cancel()
		activeJob = scope.launch {
			val repo = runCatching { repositoryFactory.create(manga.source) }.getOrNull() ?: return@launch
			for (ch in upcoming) {
				semaphore.withPermit {
					val cacheKey = "prefetch_${manga.source.name}_${ch.id}.json"
					if (tempCache.getBytes(cacheKey) != null) return@withPermit
					withTimeoutOrNull(4_000L) {
						runCatching {
							val pages = repo.getPages(ch)
							if (pages.isNotEmpty()) {
								val arr = JSONArray()
								pages.take(24).forEach { arr.put(it.url) }
								tempCache.putBytes(cacheKey, arr.toString().toByteArray(Charsets.UTF_8))
								if (io.github.yomitsuapp.yomitsu.reader.domain.ManhuarmStylePrefs.isManhuarmSource(manga.source.name)) {
									val firstUrls = pages.take(3).map { it.url }
									val chapterUrl = ch.url.let { raw ->
										if (raw.startsWith("http")) raw else "https://manhuarm.com/${raw.trimStart('/')}"
									}
									runCatching {
										manhuarmBubbleCompositor.prewarmNextChapter(chapterUrl, firstUrls, okHttp)
									}
								}
							}
						}
					}
				}
			}
		}
	}

	fun cancelActive() {
		activeJob?.cancel()
		activeJob = null
		activeSourceKey = null
	}
}
