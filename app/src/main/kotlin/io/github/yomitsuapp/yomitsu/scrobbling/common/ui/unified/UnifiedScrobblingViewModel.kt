package io.github.yomitsuapp.yomitsu.scrobbling.common.ui.unified

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.db.MangaDatabase
import io.github.yomitsuapp.yomitsu.core.model.MangaSource
import io.github.yomitsuapp.yomitsu.core.prefs.AppSettings
import io.github.yomitsuapp.yomitsu.core.prefs.MediaPanelStore
import io.github.yomitsuapp.yomitsu.core.ui.BaseViewModel
import kotlinx.coroutines.withContext
import io.github.yomitsuapp.yomitsu.core.util.ext.onFirst
import io.github.yomitsuapp.yomitsu.list.ui.model.EmptyState
import io.github.yomitsuapp.yomitsu.list.ui.model.ListModel
import io.github.yomitsuapp.yomitsu.scrobbling.common.data.ScrobblingWithManga
import io.github.yomitsuapp.yomitsu.scrobbling.common.domain.Scrobbler
import io.github.yomitsuapp.yomitsu.scrobbling.common.domain.model.ScrobblerService
import io.github.yomitsuapp.yomitsu.scrobbling.common.domain.model.ScrobblingStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.plus
import javax.inject.Inject

data class TrackerServiceStatus(
	val service: ScrobblerService,
	val isEnabled: Boolean,
	val isConnected: Boolean,
	val itemCount: Int,
)

@HiltViewModel
class UnifiedScrobblingViewModel @Inject constructor(
	private val db: MangaDatabase,
	private val scrobblers: Set<@JvmSuppressWildcards Scrobbler>,
	private val settings: AppSettings,
	private val mediaPanelStore: MediaPanelStore,
) : BaseViewModel() {

	private val scrobblersById = scrobblers.associateBy { it.scrobblerService.id }

	private val _isAscending = MutableStateFlow(settings.isUnifiedScrobblerSortAscending)
	val isAscending: StateFlow<Boolean> = _isAscending.asStateFlow()

	private val _searchQuery = MutableStateFlow("")
	val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

	val allRows: StateFlow<List<ScrobblingWithManga>> = db.getScrobblingDao().observeAllWithManga()
		.onStart { loadingCounter.increment() }
		.onFirst { loadingCounter.decrement() }
		.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, emptyList())

	val trackedItems: StateFlow<List<UnifiedScrobblingItem>> = combine(
		allRows,
		mediaPanelStore.globalTrackedIds,
		_isAscending,
		_searchQuery,
	) { rows, globalIds, ascending, q ->
		val enabledIds = scrobblers.filter { it.isEnabled }.mapTo(HashSet()) { it.scrobblerService.id }
		val externalItems = buildUnifiedItems(
			rows = rows,
			enabledServiceIds = if (enabledIds.isEmpty()) serviceById.keys else enabledIds,
			statusResolver = { serviceId, rawStatus ->
				scrobblersById[serviceId]?.resolveStatus(rawStatus)
			},
			ascending = ascending,
		)
		val existingIds = externalItems.mapTo(HashSet()) { it.mangaId }
		val localIds = globalIds.filterNot { it in existingIds }
		val localItems = if (localIds.isEmpty()) {
			emptyList()
		} else {
			withContext(Dispatchers.IO) {
				localIds.mapNotNull { id ->
					runCatching {
						val entity = db.getMangaDao().find(id)?.manga ?: return@runCatching null
						UnifiedScrobblingItem(
							mangaId = entity.id,
							title = entity.title,
							coverUrl = entity.coverUrl,
							source = MangaSource(entity.source),
							status = ScrobblingStatus.READING,
							rating = 0f,
							services = listOf(ScrobblerService.KITSU),
						)
					}.getOrNull()
				}
			}
		}
		val combined = (externalItems + localItems).let { list ->
			if (ascending) list.sortedBy { it.title.lowercase() } else list.sortedByDescending { it.title.lowercase() }
		}
		val trimmed = q.trim()
		if (trimmed.isEmpty()) combined else combined.filter { it.title.contains(trimmed, ignoreCase = true) }
	}.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, emptyList())

	val trackerServices: StateFlow<List<TrackerServiceStatus>> = combine(
		allRows,
		mediaPanelStore.globalTrackedIds,
	) { rows, globalIds ->
		val counts = rows.groupingBy { it.scrobbler }.eachCount()
		val order = listOf(
			ScrobblerService.MAL,
			ScrobblerService.COMICK,
			ScrobblerService.ANILIST,
			ScrobblerService.KITSU,
			ScrobblerService.SHIKIMORI,
			ScrobblerService.MANGABAKA,
			ScrobblerService.HARDCOVER,
		)
		order.map { svc ->
			val s = scrobblersById[svc.id]
			TrackerServiceStatus(
				service = svc,
				isEnabled = s?.isEnabled == true,
				isConnected = s?.isConnected == true || globalIds.isNotEmpty(),
				itemCount = (counts[svc.id] ?: 0) + if (svc == ScrobblerService.KITSU && globalIds.isNotEmpty()) globalIds.size else 0,
			)
		}
	}.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, emptyList())

	val content: StateFlow<List<ListModel>> = trackedItems.map { items ->
		if (items.isEmpty()) {
			listOf(
				EmptyState(
					icon = R.drawable.empty_state_hd,
					textPrimary = R.string.nothing_here,
					textSecondary = R.string.scrobbling_empty_hint,
					actionStringRes = 0,
				),
			)
		} else {
			items
		}
	}.withErrorHandling()
		.stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, emptyList())

	fun setSearchQuery(q: String) {
		_searchQuery.value = q
	}

	fun toggleSortOrder() {
		val next = !_isAscending.value
		_isAscending.value = next
		settings.isUnifiedScrobblerSortAscending = next
	}

	companion object {

		private val serviceById = ScrobblerService.entries.associateBy { it.id }

		private val statusPriority = mapOf(
			ScrobblingStatus.READING to 0,
			ScrobblingStatus.RE_READING to 1,
			ScrobblingStatus.ON_HOLD to 2,
			ScrobblingStatus.COMPLETED to 3,
			ScrobblingStatus.PLANNED to 4,
			ScrobblingStatus.DROPPED to 5,
		)

		internal fun buildUnifiedItems(
			rows: List<ScrobblingWithManga>,
			enabledServiceIds: Set<Int>,
			statusResolver: (serviceId: Int, rawStatus: String?) -> ScrobblingStatus?,
			ascending: Boolean,
		): List<UnifiedScrobblingItem> {
			val filtered = rows.filter { it.scrobbler in enabledServiceIds }
			if (filtered.isEmpty()) {
				return emptyList()
			}
			val items = filtered.groupBy { it.mangaId }.map { (mangaId, group) ->
				val first = group.first()
				val services = group.mapNotNull { serviceById[it.scrobbler] }
					.distinct()
					.sortedBy { it.ordinal }
				val resolvedStatuses = group.mapNotNull { statusResolver(it.scrobbler, it.status) }
				val primaryStatus = resolvedStatuses.minByOrNull { statusPriority[it] ?: Int.MAX_VALUE }
				val ratedValues = group.map { it.rating }.filter { it > 0f }
				val avgRating = if (ratedValues.isNotEmpty()) {
					ratedValues.average().toFloat().coerceIn(0f, 1f)
				} else {
					0f
				}
				UnifiedScrobblingItem(
					mangaId = mangaId,
					title = first.title,
					coverUrl = first.coverUrl,
					source = MangaSource(first.source),
					status = primaryStatus,
					rating = avgRating,
					services = services,
				)
			}
			return if (ascending) {
				items.sortedBy { it.title.lowercase() }
			} else {
				items.sortedByDescending { it.title.lowercase() }
			}
		}
	}
}
