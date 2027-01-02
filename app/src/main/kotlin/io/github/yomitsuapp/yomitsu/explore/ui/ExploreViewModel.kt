package io.github.yomitsuapp.yomitsu.explore.ui

import androidx.collection.LongSet
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.plus
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.db.MangaDatabase
import io.github.yomitsuapp.yomitsu.core.model.MangaSourceInfo
import io.github.yomitsuapp.yomitsu.core.model.MediaWorld
import io.github.yomitsuapp.yomitsu.core.model.isNsfw
import io.github.yomitsuapp.yomitsu.core.model.mediaDomain
import io.github.yomitsuapp.yomitsu.core.model.mediaWorld
import io.github.yomitsuapp.yomitsu.core.model.mediaDomain
import io.github.yomitsuapp.yomitsu.core.os.AppShortcutManager
import io.github.yomitsuapp.yomitsu.core.prefs.AppSettings
import io.github.yomitsuapp.yomitsu.core.prefs.MediaPanelStore
import io.github.yomitsuapp.parsers.model.MediaDomain
import io.github.yomitsuapp.yomitsu.core.prefs.observeAsFlow
import io.github.yomitsuapp.yomitsu.core.prefs.observeAsStateFlow
import io.github.yomitsuapp.yomitsu.core.ui.BaseViewModel
import io.github.yomitsuapp.yomitsu.core.ui.util.ReversibleAction
import io.github.yomitsuapp.yomitsu.core.util.ext.MutableEventFlow
import io.github.yomitsuapp.yomitsu.core.util.ext.call
import io.github.yomitsuapp.yomitsu.core.util.ext.combine
import io.github.yomitsuapp.yomitsu.discover.data.DiscoverDismissals
import io.github.yomitsuapp.yomitsu.explore.data.MangaSourcesRepository
import io.github.yomitsuapp.yomitsu.explore.data.SourcePreset
import io.github.yomitsuapp.yomitsu.explore.data.SourcePresetsRepository
import io.github.yomitsuapp.yomitsu.explore.domain.ExploreRepository
import io.github.yomitsuapp.yomitsu.explore.ui.model.ExploreButtons
import io.github.yomitsuapp.yomitsu.explore.ui.model.ExploreWrapBanner
import io.github.yomitsuapp.yomitsu.wrap.domain.WrapAvailability
import io.github.yomitsuapp.yomitsu.explore.ui.model.MangaSourceItem
import io.github.yomitsuapp.yomitsu.explore.ui.model.RecommendationsItem
import io.github.yomitsuapp.yomitsu.list.ui.model.EmptyHint
import io.github.yomitsuapp.yomitsu.list.ui.model.ListHeader
import io.github.yomitsuapp.yomitsu.list.ui.model.ListModel
import io.github.yomitsuapp.yomitsu.list.ui.model.LoadingState
import io.github.yomitsuapp.yomitsu.list.ui.model.MangaCompactListModel
import io.github.yomitsuapp.parsers.model.Manga
import io.github.yomitsuapp.parsers.model.MangaSource
import io.github.yomitsuapp.yomitsu.sourcescore.domain.SourceRanker
import io.github.yomitsuapp.parsers.util.runCatchingCancellable
import io.github.yomitsuapp.yomitsu.suggestions.domain.SuggestionRepository
import javax.inject.Inject

@HiltViewModel
class ExploreViewModel @Inject constructor(
	private val settings: AppSettings,
	private val suggestionRepository: SuggestionRepository,
	private val exploreRepository: ExploreRepository,
	private val sourcesRepository: MangaSourcesRepository,
	private val presetsRepository: SourcePresetsRepository,
	private val shortcutManager: AppShortcutManager,
	private val sourceRanker: SourceRanker,
	private val dismissals: DiscoverDismissals,
	private val db: MangaDatabase,
	private val mediaPanelStore: MediaPanelStore,
) : BaseViewModel() {

	val activeDomain: StateFlow<MediaDomain> = mediaPanelStore.activeDomain
	val activeWorld: StateFlow<MediaWorld?> = mediaPanelStore.activeWorld
	val comicShow18Plus: StateFlow<Boolean> = mediaPanelStore.comicShow18Plus
	val animeShow18Plus: StateFlow<Boolean> = mediaPanelStore.animeShow18Plus
	val customOneNovelSources: StateFlow<List<Pair<String, String>>> = mediaPanelStore.customOneNovelSources
	val isNsfwContentDisabled: Boolean
		get() = settings.isNsfwContentDisabled

	fun selectDomain(domain: MediaDomain) {
		mediaPanelStore.select(domain)
	}

	fun setComicShow18Plus(show: Boolean) {
		mediaPanelStore.setComicShow18Plus(show)
	}

	fun setAnimeShow18Plus(show: Boolean) {
		mediaPanelStore.setAnimeShow18Plus(show)
	}

	fun addCustomOneNovelSource(name: String, url: String) {
		mediaPanelStore.addCustomOneNovelSource(name, url)
	}

	val isGrid = settings.observeAsStateFlow(
		key = AppSettings.KEY_SOURCES_GRID,
		scope = viewModelScope + Dispatchers.IO,
		valueProducer = { isSourcesGridMode },
	)

	val isAllSourcesEnabled = settings.observeAsStateFlow(
		scope = viewModelScope + Dispatchers.IO,
		key = AppSettings.KEY_SOURCES_ENABLED_ALL,
		valueProducer = { isAllSourcesEnabled },
	)

	private val isSuggestionsEnabled = settings.observeAsFlow(
		key = AppSettings.KEY_SUGGESTIONS,
		valueProducer = { isSuggestionsEnabled },
	)

	private val activePresetFlow: StateFlow<SourcePreset?> = settings.observeAsFlow(
		key = AppSettings.KEY_ACTIVE_SOURCE_PRESET,
		valueProducer = { activeSourcePresetId },
	).flatMapLatest { id ->
		if (id == 0L) flowOf(null) else presetsRepository.observe(id)
	}.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, null)

	val onOpenManga = MutableEventFlow<Manga>()
	val onActionDone = MutableEventFlow<ReversibleAction>()
	val onShowSuggestionsTip = MutableEventFlow<Unit>()
	private val isRandomLoading = MutableStateFlow(false)

	val presets: StateFlow<List<SourcePreset>> = presetsRepository.observeAll()
		.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, emptyList())

	val activePresetId: Long
		get() = settings.activeSourcePresetId

	fun setActivePreset(presetId: Long) {
		settings.activeSourcePresetId = presetId
	}

	val content: StateFlow<List<ListModel>> = isLoading.flatMapLatest { loading ->
		if (loading && contentSnapshot.isEmpty()) {
			flowOf(buildImmediateContentList())
		} else {
			createContentFlow()
		}
	}.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, buildImmediateContentList())

	@Volatile
	private var contentSnapshot: List<ListModel> = emptyList()

	fun immediateSourcesFor(
		effectiveWorld: MediaWorld,
		showComic18: Boolean,
		showAnime18: Boolean,
		skipNsfw: Boolean,
	): List<MangaSourceInfo> {
		val list = sourcesRepository.allMangaSources
			.map { MangaSourceInfo(it, isEnabled = true, isPinned = false) }
			.filter { info ->
				val src = info.mangaSource
				val worldMatch = src.mediaWorld == effectiveWorld ||
					(effectiveWorld == MediaWorld.ONE_NOVEL && (
						src.name.equals("ONENOVEL", ignoreCase = true) ||
							src.name.equals("QIDIAN", ignoreCase = true)
						))
				val nsfwMatch = when {
					skipNsfw && src.isNsfw() -> false
					effectiveWorld == MediaWorld.COMIC -> if (showComic18) src.isNsfw() else !src.isNsfw()
					effectiveWorld == MediaWorld.ANIME -> if (showAnime18) src.isNsfw() else !src.isNsfw()
					else -> true
				}
				worldMatch && nsfwMatch
			}
		return list.sortedBy { info ->
			io.github.yomitsuapp.yomitsu.core.health.SourceHealthRegistryStore.sortRank(info.name)
		}
	}

	private fun buildImmediateContentList(): List<ListModel> {
		val world = mediaPanelStore.activeWorld.value ?: MediaWorld.fromDomain(mediaPanelStore.activeDomain.value)
		val immediate = immediateSourcesFor(
			effectiveWorld = world,
			showComic18 = mediaPanelStore.comicShow18Plus.value,
			showAnime18 = mediaPanelStore.animeShow18Plus.value,
			skipNsfw = settings.isNsfwContentDisabled,
		)
		val result = ArrayList<ListModel>(immediate.size + 3)
		result += ExploreButtons(isRandomLoading.value, null)
		if (immediate.isNotEmpty()) {
			result += ListHeader(
				textRes = R.string.remote_sources,
				buttonTextRes = if (settings.isAllSourcesEnabled) R.string.manage else R.string.catalog,
			)
			immediate.mapTo(result) { MangaSourceItem(it, settings.isSourcesGridMode, false) }
		}
		return result
	}

	init {
		launchJob(Dispatchers.Default) {
			if (!settings.isSuggestionsEnabled && settings.isTipEnabled(TIP_SUGGESTIONS)) {
				onShowSuggestionsTip.call(Unit)
			}
		}
	}

	fun openRandom() {
		if (isRandomLoading.value) {
			return
		}
		launchJob(Dispatchers.Default) {
			isRandomLoading.value = true
			try {
				val manga = exploreRepository.findRandomManga(tagsLimit = 8)
				onOpenManga.call(manga)
			} finally {
				isRandomLoading.value = false
			}
		}
	}

	fun disableSources(sources: Collection<MangaSource>) {
		launchJob(Dispatchers.Default) {
			val preset = activePresetFlow.value
			if (preset != null) {
				val namesToRemove = sources.mapTo(HashSet(sources.size)) { it.name }
				val updated = preset.sources - namesToRemove
				presetsRepository.updatePresetSources(preset.id, updated)
				val message = if (sources.size == 1) R.string.source_disabled else R.string.sources_disabled
				onActionDone.call(ReversibleAction(message, null))
			} else {
				val rollback = sourcesRepository.setSourcesEnabled(sources, isEnabled = false)
				val message = if (sources.size == 1) R.string.source_disabled else R.string.sources_disabled
				onActionDone.call(ReversibleAction(message, rollback))
			}
		}
	}

	fun requestPinShortcut(source: MangaSource) {
		launchLoadingJob(Dispatchers.Default) {
			shortcutManager.requestPinShortcut(source)
		}
	}

	fun setSourcesPinned(sources: Collection<MangaSource>, isPinned: Boolean) {
		launchJob(Dispatchers.Default) {
			sourcesRepository.setIsPinned(sources, isPinned)
			val message = if (sources.size == 1) {
				if (isPinned) R.string.source_pinned else R.string.source_unpinned
			} else {
				if (isPinned) R.string.sources_pinned else R.string.sources_unpinned
			}
			onActionDone.call(ReversibleAction(message, null))
		}
	}

	fun respondSuggestionTip(isAccepted: Boolean) {
		settings.isSuggestionsEnabled = isAccepted
		settings.closeTip(TIP_SUGGESTIONS)
	}

	fun sourcesSnapshot(ids: LongSet): List<MangaSourceInfo> {
		return content.value.mapNotNull {
			(it as? MangaSourceItem)?.takeIf { x -> x.id in ids }?.source
		}
	}

	private val isNsfwDisabledFlow = settings.observeAsFlow(
		key = AppSettings.KEY_DISABLE_NSFW,
		valueProducer = { isNsfwContentDisabled },
	)

	private fun observeSourcesForDisplay(): Flow<List<MangaSourceInfo>> =
		combine(
			combine(
				activePresetFlow,
				mediaPanelStore.activeWorld,
				mediaPanelStore.activeDomain,
				mediaPanelStore.comicShow18Plus,
				mediaPanelStore.animeShow18Plus,
			) { preset: SourcePreset?, world: MediaWorld?, domain: MediaDomain, comic18: Boolean, anime18: Boolean ->
				listOf(preset, world ?: MediaWorld.fromDomain(domain), comic18, anime18)
			},
			isNsfwDisabledFlow,
		) { args, skipNsfw ->
			args to skipNsfw
		}.flatMapLatest { (args, skipNsfw) ->
			val preset = args[0] as SourcePreset?
			val effectiveWorld = args[1] as MediaWorld
			val showComic18 = args[2] as Boolean
			val showAnime18 = args[3] as Boolean
			val baseFlow: Flow<List<MangaSourceInfo>> = if (preset != null) {
				combine(
					sourcesRepository.observeSourcesSortOrder(),
					sourcesRepository.observeScoreUpdates(),
				) { order, _ ->
					sourcesRepository.sortForDisplay(getPresetSources(preset, skipNsfw), order)
				}
			} else {
				sourcesRepository.observeEnabledSources()
			}
			val fallbackImmediate = immediateSourcesFor(effectiveWorld, showComic18, showAnime18, skipNsfw)
			baseFlow
				.catch { emit(fallbackImmediate) }
				.onStart { emit(fallbackImmediate) }
				.mapLatest { list ->
					val matchesWorldAndNsfw: (MangaSourceInfo) -> Boolean = { info ->
						val src = info.mangaSource
						val worldMatch = src.mediaWorld == effectiveWorld ||
							(effectiveWorld == MediaWorld.ONE_NOVEL && (
								src.name.equals("ONENOVEL", ignoreCase = true) ||
									src.name.equals("QIDIAN", ignoreCase = true)
								))
						val nsfwMatch = when {
							skipNsfw && src.isNsfw() -> false
							effectiveWorld == MediaWorld.COMIC -> if (showComic18) src.isNsfw() else !src.isNsfw()
							effectiveWorld == MediaWorld.ANIME -> if (showAnime18) src.isNsfw() else !src.isNsfw()
							else -> true
						}
						worldMatch && nsfwMatch
					}
					val filtered = list.filter(matchesWorldAndNsfw)
					if (filtered.isNotEmpty()) filtered else fallbackImmediate
				}
		}

	private fun getPresetSources(preset: SourcePreset, skipNsfw: Boolean = settings.isNsfwContentDisabled): List<MangaSourceInfo> {
		if (preset.sources.isEmpty()) return emptyList()
		return sourcesRepository.allMangaSources
			.filter { it.name in preset.sources && (!skipNsfw || !it.isNsfw()) }
			.map { MangaSourceInfo(it, isEnabled = true, isPinned = false) }
	}

	private fun createContentFlow() = combine(
		observeSourcesForDisplay(),
		getSuggestionFlow().onStart { emit(emptyList()) },
		isGrid,
		isRandomLoading,
		isAllSourcesEnabled,
		activePresetFlow,
	) { sources, suggestions, grid, randomLoading, allSourcesEnabled, activePreset ->
		buildList(sources, suggestions, grid, randomLoading, allSourcesEnabled, activePreset).also {
			contentSnapshot = it
		}
	}.flowOn(Dispatchers.Default).withErrorHandling()

	private suspend fun buildList(
		sources: List<MangaSourceInfo>,
		recommendation: List<Manga>,
		isGrid: Boolean,
		randomLoading: Boolean,
		allSourcesEnabled: Boolean,
		activePreset: SourcePreset?,
	): List<ListModel> {
		val result = ArrayList<ListModel>(sources.size + 3)
		result += ExploreButtons(randomLoading, activePreset?.title)
		val earliestStatsMs = runCatchingCancellable {
			db.getStatsDao().getEarliestSessionTimestamp()
		}.getOrNull()
		if (WrapAvailability.isAvailableForUser(earliestStatsMs)) {
			result += ExploreWrapBanner(WrapAvailability.WRAP_YEAR)
		}
		if (recommendation.isNotEmpty()) {
			result += ListHeader(R.string.suggestions, R.string.more, R.id.nav_suggestions)
			result += RecommendationsItem(recommendation.toRecommendationList())
		}
		if (sources.isNotEmpty()) {
			result += ListHeader(
				textRes = R.string.remote_sources,
				buttonTextRes = if (allSourcesEnabled) R.string.manage else R.string.catalog,
			)
			// Markers come from the community score, ranked within this user's language. A failure
			// here just means no markers - it must never cost the source list itself.
			val trending = runCatchingCancellable {
				sourceRanker.trendingSources(sources.map { it.mangaSource })
			}.getOrDefault(emptySet())
			// Auto-sort verified FIRE sources to the top and DARK_FIRE sources to the bottom,
			// preserving pinned/user order inside each health bucket.
			val sortedSources = sources.sortedBy { info ->
				val healthRank = io.github.yomitsuapp.yomitsu.core.health.SourceHealthRegistryStore.sortRank(info.name)
				val pinOffset = if (info.isPinned) 0 else 1
				healthRank * 10 + pinOffset
			}
			sortedSources.mapTo(result) { MangaSourceItem(it, isGrid, it.name in trending) }
		} else {
			result += EmptyHint(
				icon = R.drawable.ic_empty_common,
				textPrimary = R.string.no_manga_sources,
				textSecondary = R.string.no_manga_sources_text,
				actionStringRes = R.string.catalog,
			)
		}
		return result
	}

	private fun getLoadingStateList() = listOf(
		ExploreButtons(isRandomLoading.value),
		LoadingState(),
	)

	private fun getSuggestionFlow() = combine(
		isSuggestionsEnabled.mapLatest { isEnabled ->
			if (isEnabled) {
				runCatchingCancellable {
					// More than shown: some of them may have been passed on since they were stored
					suggestionRepository.getRandomList(SUGGESTIONS_COUNT * 2)
				}.getOrDefault(emptyList())
			} else {
				emptyList()
			}
		},
		dismissals.observe(),
	) { list, dismissed ->
		list.filterNot { dismissed.matches(it) }.take(SUGGESTIONS_COUNT)
	}

	private fun List<Manga>.toRecommendationList() = map { manga ->
		MangaCompactListModel(
			manga = manga,
			override = null,
			subtitle = manga.tags.joinToString { it.title },
			counter = 0,
		)
	}

	companion object {

		private const val TIP_SUGGESTIONS = "suggestions"
		private const val SUGGESTIONS_COUNT = 8
	}
}
