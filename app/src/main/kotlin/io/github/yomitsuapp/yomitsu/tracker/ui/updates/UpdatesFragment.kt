package io.github.yomitsuapp.yomitsu.tracker.ui.updates

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.Fragment
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.target.ImageViewTarget
import dagger.hilt.android.AndroidEntryPoint
import io.github.yomitsuapp.parsers.model.Manga
import io.github.yomitsuapp.parsers.model.MangaListFilter
import io.github.yomitsuapp.parsers.model.SortOrder
import io.github.yomitsuapp.yomitsu.core.model.MediaWorld
import io.github.yomitsuapp.yomitsu.core.model.isNsfw
import io.github.yomitsuapp.yomitsu.core.model.mediaWorld
import io.github.yomitsuapp.yomitsu.core.nav.router
import io.github.yomitsuapp.yomitsu.core.parser.MangaRepository
import io.github.yomitsuapp.yomitsu.core.prefs.AppSettings
import io.github.yomitsuapp.yomitsu.core.prefs.MediaPanelStore
import io.github.yomitsuapp.yomitsu.core.theme.BrandThemeManager
import io.github.yomitsuapp.yomitsu.core.ui.theme.GlassCard
import io.github.yomitsuapp.yomitsu.core.ui.theme.GlassIllustrationBackground
import io.github.yomitsuapp.yomitsu.core.ui.theme.GlassStateCard
import io.github.yomitsuapp.yomitsu.explore.data.MangaSourcesRepository
import io.github.yomitsuapp.yomitsu.list.domain.ListFilterOption
import io.github.yomitsuapp.yomitsu.tracker.domain.TrackingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

private data class DeduplicatedUpdateItem(
	val key: String,
	val manga: Manga,
	val newCount: Int,
	val latestLabel: String,
	val timestampMs: Long,
	val isFromTracked: Boolean,
	val sourceTitle: String,
)

private val liveFeedCache = ConcurrentHashMap<String, Pair<Long, List<DeduplicatedUpdateItem>>>()
private const val CACHE_TTL_MS = 10 * 60 * 1000L

/**
 * Live website-synced `Updates` Feed (replacing the old duplicate starred `History` view):
 * - Combines tracked library series with `newChapters > 0` AND live latest releases from the active
 *   panel's `Sources` (with `Dispatchers.IO` parallel-safe fetching & 10-min cache)
 * - Groups chronologically by Date & Day (`Today`, `Yesterday`, formatted `EEE, MMM d`)
 * - Deduplicates simultaneous multi-chapter/episode drops into ONE single card per series showing
 *   `+N Updates` (or `NEW`) badge + latest release title
 */
@AndroidEntryPoint
class UpdatesFragment : Fragment() {

	@Inject
	lateinit var trackingRepository: TrackingRepository

	@Inject
	lateinit var sourcesRepository: MangaSourcesRepository

	@Inject
	lateinit var mangaRepositoryFactory: MangaRepository.Factory

	@Inject
	lateinit var mediaPanelStore: MediaPanelStore

	@Inject
	lateinit var brandThemeManager: BrandThemeManager

	@Inject
	lateinit var settings: AppSettings

	@Inject
	lateinit var imageLoader: ImageLoader

	override fun onCreateView(
		inflater: LayoutInflater,
		container: ViewGroup?,
		savedInstanceState: Bundle?,
	): View = ComposeView(requireContext()).apply {
		setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
		setContent {
			val activeWorld by mediaPanelStore.activeWorld.collectAsState()
			val trackedRows by remember {
				trackingRepository.observeUpdatedManga(limit = 0, filterOptions = emptySet<ListFilterOption>())
			}.collectAsState(initial = emptyList())
			val palette = brandThemeManager.getEffectivePalette(activeWorld)
			val accent = Color(palette.primaryHex)
			val secondary = Color(palette.secondaryHex)
			val illusRes = brandThemeManager.getIllustrationForWorld(activeWorld)
			val scope = rememberCoroutineScope()

			var liveItems by remember(activeWorld?.id) {
				val cached = liveFeedCache[activeWorld?.id ?: "all"]?.second.orEmpty()
				mutableStateOf(cached)
			}
			var isSyncing by remember(activeWorld?.id) { mutableStateOf(false) }
			var lastSyncStatus by remember(activeWorld?.id) { mutableStateOf<String?>(null) }

			suspend fun runLiveSync(force: Boolean) {
				val cacheKey = activeWorld?.id ?: "all"
				val cached = liveFeedCache[cacheKey]
				if (!force && cached != null && System.currentTimeMillis() - cached.first < CACHE_TTL_MS) {
					liveItems = cached.second
					lastSyncStatus = "Synced from cached sources"
					return
				}
				isSyncing = true
				lastSyncStatus = "Syncing latest releases…"
				val (fetched, syncedSourceCount) = withContext(Dispatchers.IO) {
					val skipNsfw = settings.isNsfwContentDisabled
					val enabled = runCatching { sourcesRepository.getEnabledSources() }.getOrDefault(emptyList())
					val pool = (enabled.ifEmpty { sourcesRepository.allMangaSources.toList() })
						.filter { src ->
							if (skipNsfw && src.isNsfw()) return@filter false
							if (activeWorld == null) true else src.mediaWorld == activeWorld
						}
						.sortedByDescending { src ->
							val n = src.name.uppercase()
							when {
								n.contains("MANGADEX") || n.contains("ASURA") || n.contains("KISSKH") ||
									n.contains("QIDIAN") || n.contains("DONGHUA4K") || n.contains("ANIMEKHOR") ||
									n.contains("DRAMACOOL") || n.contains("NOVELBIN") || n.contains("WUXIA") -> 2
								n.contains("EN") -> 1
								else -> 0
							}
						}
						.take(4)
					val now = System.currentTimeMillis()
					val collected = mutableListOf<DeduplicatedUpdateItem>()
					var okCount = 0
					val results = coroutineScope {
						pool.map { src ->
							async {
								src to withTimeoutOrNull(7_000L) {
									runCatching {
										mangaRepositoryFactory.create(src).getList(0, SortOrder.UPDATED, MangaListFilter.EMPTY)
									}.getOrNull()
								}.orEmpty()
							}
						}.awaitAll()
					}
					for ((src, list) in results) {
						if (list.isNotEmpty()) {
							okCount++
							list.take(8).forEachIndexed { idx, m ->
								val normKey = "${m.source.name}_${m.title.trim().lowercase(Locale.ROOT)}"
								val latest = m.chapters?.lastOrNull()?.title?.takeIf { it.isNotBlank() }
									?: "New release available"
								collected += DeduplicatedUpdateItem(
									key = normKey,
									manga = m,
									newCount = 1,
									latestLabel = latest,
									timestampMs = now - (idx * 60_000L),
									isFromTracked = false,
									sourceTitle = src.name.replace('_', ' '),
								)
							}
						}
					}
					collected to okCount
				}
				val dedupedLive = fetched
					.groupBy { it.key }
					.map { (_, group) ->
						val first = group.first()
						first.copy(newCount = group.size.coerceAtLeast(1))
					}
					.sortedByDescending { it.timestampMs }
				liveFeedCache[cacheKey] = System.currentTimeMillis() to dedupedLive
				liveItems = dedupedLive
				isSyncing = false
				lastSyncStatus = if (syncedSourceCount > 0) {
					"Synced ${dedupedLive.size} latest drop(s) from $syncedSourceCount source(s)"
				} else {
					"Showing tracked updates (enable sources for live drops)"
				}
			}

			LaunchedEffect(activeWorld?.id) {
				runLiveSync(force = false)
			}

			val merged = remember(trackedRows, liveItems, activeWorld?.id) {
				val skipNsfw = settings.isNsfwContentDisabled
				val trackedItems = trackedRows
					.filter { row ->
						if (skipNsfw && row.manga.isNsfw()) return@filter false
						if (activeWorld == null) true else row.manga.mediaWorld == activeWorld
					}
					.groupBy { "${it.manga.source.name}_${it.manga.title.trim().lowercase(Locale.ROOT)}" }
					.map { (k, group) ->
						val newest = group.maxByOrNull { it.lastChapterDate?.toEpochMilli() ?: 0L } ?: group.first()
						val totalNew = group.sumOf { it.newChapters.coerceAtLeast(1) }
						val latestTitle = newest.manga.chapters?.lastOrNull()?.title?.takeIf { it.isNotBlank() }
							?: "$totalNew new release(s)"
						DeduplicatedUpdateItem(
							key = k,
							manga = newest.manga,
							newCount = totalNew,
							latestLabel = latestTitle,
							timestampMs = newest.lastChapterDate?.toEpochMilli() ?: System.currentTimeMillis(),
							isFromTracked = true,
							sourceTitle = newest.manga.source.name.replace('_', ' '),
						)
					}
				val byKey = LinkedHashMap<String, DeduplicatedUpdateItem>()
				for (item in trackedItems) byKey[item.key] = item
				for (item in liveItems) {
					val existing = byKey[item.key]
					if (existing == null) {
						byKey[item.key] = item
					}
				}
				byKey.values.sortedByDescending { it.timestampMs }
			}

			val groupedByDate = remember(merged) {
				val grouped = LinkedHashMap<String, MutableList<DeduplicatedUpdateItem>>()
				for (item in merged) {
					val label = formatDateDayHeader(item.timestampMs)
					grouped.getOrPut(label) { mutableListOf() }.add(item)
				}
				grouped.entries.map { it.key to it.value.toList() }
			}

			GlassIllustrationBackground(
				illustrationRes = illusRes,
				accentColor = accent,
				scrimAlpha = 0.80f,
			) {
				LazyColumn(
					modifier = Modifier.fillMaxSize(),
					contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 120.dp),
					verticalArrangement = Arrangement.spacedBy(10.dp),
				) {
					item(key = "updates_header") {
						GlassCard(accentColor = accent, cornerRadius = 22.dp) {
							Row(
								modifier = Modifier.fillMaxWidth(),
								verticalAlignment = Alignment.CenterVertically,
							) {
								Column(modifier = Modifier.weight(1f)) {
									Text(
										text = "LIVE UPDATES FEED",
										color = secondary,
										fontSize = 10.sp,
										fontWeight = FontWeight.ExtraBold,
										letterSpacing = 1.1.sp,
									)
									Text(
										text = activeWorld?.title ?: "All Panels",
										color = Color.White,
										fontSize = 18.sp,
										fontWeight = FontWeight.ExtraBold,
									)
									Text(
										text = lastSyncStatus ?: "Grouped by date • Deduplicated per series",
										color = Color(0xFFD0C9DF),
										fontSize = 11.sp,
									)
								}
								Spacer(Modifier.width(8.dp))
								Box(
									modifier = Modifier
										.clip(CircleShape)
										.background(if (isSyncing) Color(0x33FFFFFF) else accent)
										.clickable(enabled = !isSyncing) {
											scope.launch { runLiveSync(force = true) }
										}
										.padding(horizontal = 13.dp, vertical = 8.dp),
									contentAlignment = Alignment.Center,
								) {
									if (isSyncing) {
										CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
									} else {
										Text("Sync", color = Color(0xFF0A0A10), fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
									}
								}
							}
						}
					}

					if (groupedByDate.isEmpty() && !isSyncing) {
						item(key = "updates_empty") {
							GlassStateCard(
								title = "No New Releases Yet",
								message = "Tap Sync above to pull the latest releases from active ${activeWorld?.shortLabel ?: "panel"} sources.",
								accentColor = accent,
								actionLabel = "Sync Now",
								onAction = { scope.launch { runLiveSync(force = true) } },
							)
						}
					} else {
						groupedByDate.forEach { (dateLabel, itemsForDay) ->
							item(key = "header_$dateLabel") {
								Text(
									text = dateLabel,
									color = secondary,
									fontSize = 12.sp,
									fontWeight = FontWeight.Bold,
									modifier = Modifier.padding(start = 6.dp, top = 6.dp, bottom = 2.dp),
								)
							}
							items(itemsForDay, key = { "${dateLabel}_${it.key}" }) { entry ->
								UpdateSeriesCard(
									entry = entry,
									imageLoader = imageLoader,
									accent = accent,
									secondary = secondary,
									onClick = { router.openDetails(entry.manga) },
								)
							}
						}
					}
				}
			}
		}
	}
}

@Composable
private fun UpdateSeriesCard(
	entry: DeduplicatedUpdateItem,
	imageLoader: ImageLoader,
	accent: Color,
	secondary: Color,
	onClick: () -> Unit,
) {
	GlassCard(
		accentColor = if (entry.isFromTracked) secondary else accent,
		modifier = Modifier.clickable(onClick = onClick),
	) {
		Row(verticalAlignment = Alignment.CenterVertically) {
			Box(
				modifier = Modifier
					.size(width = 54.dp, height = 74.dp)
					.clip(RoundedCornerShape(10.dp))
					.background(Color(0xFF151829)),
			) {
				val cover = entry.manga.coverUrl
				if (!cover.isNullOrBlank()) {
					AndroidView(
						factory = { ctx -> ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP } },
						update = { iv ->
							if (iv.tag != cover) {
								iv.tag = cover
								val req = ImageRequest.Builder(iv.context)
									.data(cover)
									.target(ImageViewTarget(iv))
									.crossfade(true)
									.build()
								imageLoader.enqueue(req)
							}
						},
						modifier = Modifier.fillMaxSize(),
					)
				}
			}
			Spacer(Modifier.width(12.dp))
			Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
				Row(
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(6.dp),
				) {
					Box(
						modifier = Modifier
							.clip(CircleShape)
							.background(if (entry.isFromTracked) Color(0xFF2ECC71) else accent)
							.padding(horizontal = 8.dp, vertical = 2.dp),
					) {
						Text(
							text = if (entry.newCount > 1) "+${entry.newCount} Updates" else "NEW",
							color = Color(0xFF0A0A10),
							fontSize = 9.5.sp,
							fontWeight = FontWeight.ExtraBold,
						)
					}
					Text(
						text = entry.sourceTitle,
						color = secondary,
						fontSize = 10.sp,
						fontWeight = FontWeight.SemiBold,
						maxLines = 1,
						overflow = TextOverflow.Ellipsis,
					)
				}
				Text(
					text = entry.manga.title,
					color = Color.White,
					fontSize = 14.5.sp,
					fontWeight = FontWeight.Bold,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
				Text(
					text = entry.latestLabel,
					color = Color(0xFFD0C9DF),
					fontSize = 11.5.sp,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
			}
			Text("›", color = accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
		}
	}
}

private fun formatDateDayHeader(timestampMs: Long): String {
	if (timestampMs <= 0L) return "Recent"
	val calNow = Calendar.getInstance()
	val calItem = Calendar.getInstance().apply { timeInMillis = timestampMs }
	val dayDiff = calNow.get(Calendar.DAY_OF_YEAR) - calItem.get(Calendar.DAY_OF_YEAR)
	val sameYear = calNow.get(Calendar.YEAR) == calItem.get(Calendar.YEAR)
	return when {
		sameYear && dayDiff == 0 -> "Today • ${SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(timestampMs))}"
		sameYear && dayDiff == 1 -> "Yesterday • ${SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(timestampMs))}"
		else -> SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()).format(Date(timestampMs))
	}
}
