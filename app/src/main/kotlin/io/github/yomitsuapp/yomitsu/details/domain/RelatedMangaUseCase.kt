package io.github.yomitsuapp.yomitsu.details.domain

import io.github.yomitsuapp.yomitsu.core.model.isNsfw
import io.github.yomitsuapp.yomitsu.core.model.matchesRelatedSeed
import io.github.yomitsuapp.yomitsu.core.os.NetworkState
import io.github.yomitsuapp.yomitsu.core.parser.MangaDataRepository
import io.github.yomitsuapp.yomitsu.core.parser.MangaRepository
import io.github.yomitsuapp.yomitsu.core.prefs.AppSettings
import io.github.yomitsuapp.yomitsu.core.util.ext.printStackTraceDebug
import io.github.yomitsuapp.yomitsu.discover.data.DiscoverDismissals
import io.github.yomitsuapp.yomitsu.discover.data.DismissedIndex
import io.github.yomitsuapp.parsers.model.Manga
import io.github.yomitsuapp.parsers.model.MangaListFilter
import io.github.yomitsuapp.parsers.model.SortOrder
import io.github.yomitsuapp.parsers.util.runCatchingCancellable
import io.github.yomitsuapp.yomitsu.suggestions.domain.SuggestionRanking
import io.github.yomitsuapp.yomitsu.suggestions.domain.SuggestionRepository
import io.github.yomitsuapp.yomitsu.suggestions.domain.TagStatistics
import javax.inject.Inject

/**
 * Returns related titles strictly from the exact same [Manga.source] and active panel/media domain
 * (`it.source == seed.source && it.id != seed.id && it.mediaDomain == seed.mediaDomain`).
 * Never mixes cross-source community suggestions or unrelated media panels.
 */
class RelatedMangaUseCase @Inject constructor(
	private val mangaRepositoryFactory: MangaRepository.Factory,
	private val suggestionRepository: SuggestionRepository,
	private val dataRepository: MangaDataRepository,
	private val tagStatistics: TagStatistics,
	private val settings: AppSettings,
	private val dismissals: DiscoverDismissals,
	private val networkState: NetworkState,
) {

	suspend operator fun invoke(seed: Manga): List<Manga>? {
		val excludeNsfw = settings.isNsfwContentDisabled
		val dismissed = runCatchingCancellable { dismissals.get() }.getOrDefault(DismissedIndex.EMPTY)
		val isOnline = networkState.isOnline()

		val picked = LinkedHashMap<Long, Manga>()
		fun add(list: List<Manga>) = list.forEach {
			if (it.matchesRelatedSeed(seed) && !(excludeNsfw && (it.isNsfw() || it.source.isNsfw())) && !dismissed.matches(it)) {
				picked.putIfAbsent(it.id, it)
			}
		}
		if (isOnline) {
			add(sourceRelated(seed).orEmpty())
		}
		if (picked.size >= MIN_RESULTS) {
			return picked.values.take(LIMIT)
		}
		val tagged = if (seed.tags.isEmpty()) {
			runCatchingCancellable { dataRepository.findMangaById(seed.id, withChapters = false) }
				.getOrNull()?.takeIf { it.tags.isNotEmpty() } ?: seed
		} else {
			seed
		}
		val rarity = runCatchingCancellable { tagStatistics.snapshot() }.getOrNull()
			?.let { snapshot -> { title: String -> snapshot.rarity(title) } }
			?: { _: String -> 1.0 }
		val stored = runCatchingCancellable { suggestionRepository.getTopList(MAX_STORED) }
			.onFailure { it.printStackTraceDebug() }
			.getOrDefault(emptyList())
			.filter { it.matchesRelatedSeed(seed) }
		add(likeByTags(tagged, stored, rarity))
		if (picked.isEmpty() && isOnline) {
			add(sourceByTags(tagged, rarity))
		}
		return picked.values.take(LIMIT).ifEmpty { null }
	}

	private suspend fun sourceRelated(seed: Manga): List<Manga>? = runCatchingCancellable {
		mangaRepositoryFactory.create(seed.source).getRelated(seed)
	}.onFailure { it.printStackTraceDebug() }.getOrNull()

	/**
	 * The reader's stored suggestions from the same source & panel that share this item's tags.
	 */
	private fun likeByTags(seed: Manga, stored: List<Manga>, rarity: (String) -> Double): List<Manga> {
		val seedTags = seed.tagTitles()
		if (seedTags.isEmpty()) {
			return emptyList()
		}
		val minShared = if (seedTags.size <= 2) 1 else 2
		return stored.mapNotNull { manga ->
			if (!manga.matchesRelatedSeed(seed)) {
				return@mapNotNull null
			}
			val tags = manga.tagTitles()
			if (tags.count { it in seedTags } < minShared) {
				null
			} else {
				manga to SuggestionRanking.weightedOverlap(seedTags, tags, rarity)
			}
		}.sortedByDescending { it.second }
			.map { it.first }
			.take(LIMIT)
	}

	/**
	 * One search of this item's own source for its rarest tags, strictly scoped to the same source and panel.
	 */
	private suspend fun sourceByTags(seed: Manga, rarity: (String) -> Double): List<Manga> = runCatchingCancellable {
		if (seed.tags.isEmpty()) {
			return@runCatchingCancellable emptyList()
		}
		val repository = mangaRepositoryFactory.create(seed.source)
		val byRarity = seed.tags.sortedByDescending { rarity(it.title) }
		val order = PREFERRED_ORDERS.firstOrNull { it in repository.sortOrders }
		val seedTags = seed.tagTitles()
		val tagCount = if (repository.filterCapabilities.isMultipleTagsSupported) 2 else 1
		var found = repository.getList(0, order, MangaListFilter(tags = byRarity.take(tagCount).toSet()))
		if (found.none { it.matchesRelatedSeed(seed) } && tagCount > 1) {
			found = repository.getList(0, order, MangaListFilter(tags = setOf(byRarity.first())))
		}
		found.filter { it.matchesRelatedSeed(seed) }
			.sortedByDescending { SuggestionRanking.weightedOverlap(seedTags, it.tagTitles(), rarity) }
			.take(LIMIT)
	}.onFailure { it.printStackTraceDebug() }.getOrDefault(emptyList())

	private fun Manga.tagTitles(): Set<String> = tags.mapTo(HashSet()) { SuggestionRanking.normalizeTag(it.title) }

	private companion object {
		const val LIMIT = 20
		const val MIN_RESULTS = 4
		const val MAX_STORED = 200
		val PREFERRED_ORDERS = listOf(SortOrder.UPDATED, SortOrder.NEWEST, SortOrder.RATING, SortOrder.POPULARITY)
	}
}
