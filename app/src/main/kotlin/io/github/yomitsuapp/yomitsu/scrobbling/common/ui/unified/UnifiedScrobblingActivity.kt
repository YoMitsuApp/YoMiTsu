package io.github.yomitsuapp.yomitsu.scrobbling.common.ui.unified

import android.app.Activity
import android.content.Intent
import android.graphics.RectF
import android.os.Bundle
import android.widget.ImageView
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.target.ImageViewTarget
import dagger.hilt.android.AndroidEntryPoint
import io.github.yomitsuapp.yomitsu.BuildConfig
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.nav.AppRouter
import io.github.yomitsuapp.yomitsu.core.nav.router
import io.github.yomitsuapp.yomitsu.core.onboarding.OnboardingManager
import io.github.yomitsuapp.yomitsu.core.onboarding.PanelOnboardingBanner
import io.github.yomitsuapp.yomitsu.core.theme.BrandThemeManager
import io.github.yomitsuapp.yomitsu.core.ui.menu.GlassMenuAction
import io.github.yomitsuapp.yomitsu.core.ui.menu.GlassMenuDialog
import io.github.yomitsuapp.yomitsu.core.ui.theme.GlassCard
import io.github.yomitsuapp.yomitsu.core.ui.theme.GlassIllustrationBackground
import io.github.yomitsuapp.yomitsu.core.ui.theme.GlassStateCard
import io.github.yomitsuapp.yomitsu.core.ui.theme.toComposeShape
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.yomitsuapp.yomitsu.core.ui.widgets.NavAmbientOverlayView
import io.github.yomitsuapp.yomitsu.discussion.ui.GlobalDiscussionActivity
import io.github.yomitsuapp.yomitsu.main.ui.portal.PortalOverlayActivity
import io.github.yomitsuapp.yomitsu.scrobbling.common.domain.model.ScrobblerService
import io.github.yomitsuapp.yomitsu.settings.SettingsActivity
import io.github.yomitsuapp.yomitsu.settings.appearance.BrandCustomizerActivity
import javax.inject.Inject

/**
 * Redesigned `YoMiTsu Tracker` multi-nav panel shell matching the unified app design:
 * - Detached Top Bar (`ic_emblem_tracker` + `YoMiTsu Tracker` + panel-scoped Search + Hamburger + Glass 3-Dot)
 * - Persistent 5-slot bottom bar: `Home` • `Feed` • `[Portal]` • `Sources` • `History`
 * - Detached circular Matrix `Discussion` button (`#tracker`)
 * - All 7 live trackers (`MyAnimeList`, `ComicK`, `AniList`, `Kitsu`, `Shikimori`, `MangaBaka`, `Hardcover`)
 */
@AndroidEntryPoint
class UnifiedScrobblingActivity : AppCompatActivity() {

	@Inject
	lateinit var brandThemeManager: BrandThemeManager

	@Inject
	lateinit var onboardingManager: OnboardingManager

	@Inject
	lateinit var imageLoader: ImageLoader

	private val viewModel: UnifiedScrobblingViewModel by viewModels()

	private val portalLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
		if (result.resultCode == Activity.RESULT_OK) {
			finish()
		}
	}

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		WindowCompat.setDecorFitsSystemWindows(window, false)
		val palette = brandThemeManager.getPanelPalette(BrandThemeManager.PANEL_TRACKER)
		val accent = Color(palette.primaryHex)
		val secondary = Color(palette.secondaryHex)

		setContent {
			MaterialTheme {
				val items by viewModel.trackedItems.collectAsState()
				val services by viewModel.trackerServices.collectAsState()
				val searchQuery by viewModel.searchQuery.collectAsState()
				val isAscending by viewModel.isAscending.collectAsState()
				val portalShape by brandThemeManager.portalShape.collectAsState()
				val completedPanels by onboardingManager.completedPanels.collectAsState()
				var tab by remember { mutableIntStateOf(0) } // 0=Home, 1=Feed, 2=Sources, 3=History
				var selectedLiveService by remember { mutableStateOf<ScrobblerService?>(null) }
				var trackerPillRect by remember { mutableStateOf(RectF()) }
				var trackerCircleRect by remember { mutableStateOf(RectF()) }
				var trackerPortalX by remember { mutableFloatStateOf(0f) }
				val ambientOverlayRef = remember { mutableStateOf<NavAmbientOverlayView?>(null) }
				val lifecycleOwner = LocalLifecycleOwner.current
				DisposableEffect(lifecycleOwner) {
					val observer = LifecycleEventObserver { _, event ->
						when (event) {
							Lifecycle.Event.ON_PAUSE -> ambientOverlayRef.value?.pause()
							Lifecycle.Event.ON_RESUME -> ambientOverlayRef.value?.resume()
							else -> Unit
						}
					}
					lifecycleOwner.lifecycle.addObserver(observer)
					onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
				}

				val showTrackerMenu = {
					GlassMenuDialog.show(
						context = this,
						title = "YoMiTsu Tracker Menu",
						subtitle = "v${BuildConfig.VERSION_NAME} • 7 Live Trackers",
						illustrationRes = R.drawable.portal_yomitsu_tracker,
						accentHex = palette.primaryHex,
						secondaryHex = palette.secondaryHex,
						actions = listOf(
							GlassMenuAction(
								label = "Toggle Sort (${if (isAscending) "A → Z" else "Z → A"})",
								iconRes = if (isAscending) R.drawable.ic_sort_asc else R.drawable.ic_sort_desc,
								onClick = { viewModel.toggleSortOrder() },
							),
							GlassMenuAction(
								label = "Logo & Brand Studio",
								subtitle = "Portal shape, colors & RGB/Hex",
								iconRes = R.drawable.ic_emblem_main,
								tintIcon = false,
								onClick = { startActivity(Intent(this, BrandCustomizerActivity::class.java)) },
							),
							GlassMenuAction(
								label = "Report Bug / Broken Source",
								subtitle = "Auto-screenshot & route to GitHub",
								iconRes = R.drawable.ic_alert_outline,
								onClick = {
									io.github.yomitsuapp.yomitsu.core.reporter.ReportIssueBottomSheet.captureAndShow(
										activity = this,
										context = io.github.yomitsuapp.yomitsu.core.reporter.IssueReportContext(
											category = io.github.yomitsuapp.yomitsu.core.reporter.IssueCategory.TRACKER_SYNC,
											panelName = "YoMiTsu Tracker",
										),
									)
								},
							),
							GlassMenuAction(
								label = "Global Settings",
								subtitle = "Tracker accounts, backup & appearance",
								iconRes = R.drawable.ic_settings,
								onClick = { startActivity(Intent(this, SettingsActivity::class.java)) },
							),
							GlassMenuAction(
								label = "Return to Main Panel",
								iconRes = R.drawable.ic_emblem_main,
								tintIcon = false,
								onClick = { finish() },
							),
						),
					)
				}

				GlassIllustrationBackground(
					illustrationRes = R.drawable.portal_yomitsu_tracker,
					accentColor = accent,
					scrimAlpha = 0.80f,
				) {
					Box(modifier = Modifier.fillMaxSize()) {
					Column(
						modifier = Modifier
							.fillMaxSize()
							.statusBarsPadding()
							.navigationBarsPadding(),
					) {
						// Detached Top Bar
						Row(
							modifier = Modifier
								.fillMaxWidth()
								.padding(horizontal = 10.dp, vertical = 6.dp),
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(6.dp),
						) {
							Row(
								modifier = Modifier
									.clip(CircleShape)
									.background(Color(0xCC11131E))
									.border(1.dp, accent.copy(alpha = 0.55f), CircleShape)
									.clickable {
										portalLauncher.launch(PortalOverlayActivity.newIntent(this@UnifiedScrobblingActivity, fromTracker = true))
									}
									.padding(start = 6.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
								verticalAlignment = Alignment.CenterVertically,
							) {
								Image(
									painter = painterResource(R.drawable.avatar_hd_tracker),
									contentDescription = "Tracker",
									contentScale = ContentScale.Crop,
									modifier = Modifier.size(28.dp).clip(CircleShape),
								)
								Spacer(Modifier.width(6.dp))
								Text("Tracker", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
							}
							Box(
								modifier = Modifier
									.weight(1f)
									.height(40.dp)
									.clip(CircleShape)
									.background(Color(0xCC11131E))
									.border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
									.padding(horizontal = 12.dp),
								contentAlignment = Alignment.CenterStart,
							) {
								if (searchQuery.isEmpty()) {
									Text("Search tracked…", color = Color(0xFF9C96AF), fontSize = 12.sp)
								}
								BasicTextField(
									value = searchQuery,
									onValueChange = viewModel::setSearchQuery,
									singleLine = true,
									textStyle = TextStyle(color = Color.White, fontSize = 12.5.sp),
									cursorBrush = SolidColor(accent),
									modifier = Modifier.fillMaxWidth(),
								)
							}
							IconPill(R.drawable.ic_drawer_menu, accent, showTrackerMenu)
							IconPill(R.drawable.ic_more_vert, accent, showTrackerMenu)
						}

						if (!completedPanels.contains("tracker")) {
							PanelOnboardingBanner(
								title = "YoMiTsu Tracker",
								subtitle = "7 Live Syncing Trackers",
								tips = listOf(
									"Connect MAL, ComicK, AniList, Kitsu, Shikimori, MangaBaka & Hardcover in Sources",
									"Tap + Track on any Series Detail page to sync it here automatically",
								),
								illustrationRes = R.drawable.portal_yomitsu_tracker,
								accentHex = palette.primaryHex,
								secondaryHex = palette.secondaryHex,
								onDismiss = { onboardingManager.markPanelCompleted("tracker") },
							)
						}

						// Tab Content Area
						Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
							val activeLive = selectedLiveService
							if (activeLive != null) {
								LiveTrackerBrowserView(
									service = activeLive,
									imageLoader = imageLoader,
									accent = accent,
									secondary = secondary,
									onBack = { selectedLiveService = null },
									onOpenSettings = { router.openScrobblerSettings(activeLive) },
									onOpenUrl = { url ->
										runCatching { startActivity(AppRouter.browserIntent(this@UnifiedScrobblingActivity, url, null, null)) }
									},
								)
							} else when (tab) {
								2 -> TrackerSourcesTab(
									services = services.toList(),
									accent = accent,
									secondary = secondary,
									onOpenService = { svc -> selectedLiveService = svc },
								)
								1 -> TrackerFeedTab(
									items = items.toList(),
									services = services.toList(),
									accent = accent,
									secondary = secondary,
									onOpenSeries = { router.openDetails(it.mangaId) },
									onOpenSources = { tab = 2 },
								)
								3 -> TrackerListTab(
									imageLoader = imageLoader,
									headerTitle = "TRACKING HISTORY",
									headerSubtitle = "${items.size} synced series",
									items = items.toList(),
									accent = accent,
									secondary = secondary,
									onOpenSeries = { router.openDetails(it.mangaId) },
									onOpenSources = { tab = 2 },
								)
								else -> TrackerListTab(
									imageLoader = imageLoader,
									headerTitle = "YOMITSU TRACKER HOME",
									headerSubtitle = "${services.count { it.isConnected }} of 7 trackers signed in • ${items.size} series",
									items = items.toList(),
									accent = accent,
									secondary = secondary,
									onOpenSeries = { router.openDetails(it.mangaId) },
									onOpenSources = { tab = 2 },
								)
							}
						}

						// Persistent 5-slot Bottom Navigation Bar + Detached Circular Discussion Button
						Row(
							modifier = Modifier
								.fillMaxWidth()
								.padding(horizontal = 10.dp, vertical = 8.dp),
							horizontalArrangement = Arrangement.spacedBy(8.dp),
							verticalAlignment = Alignment.CenterVertically,
						) {
							Surface(
								shape = RoundedCornerShape(28.dp),
								color = Color(0xE00F111A),
								modifier = Modifier
									.weight(1f)
									.onGloballyPositioned { coords ->
										val b = coords.boundsInWindow()
										val r = RectF(b.left, b.top, b.right, b.bottom)
										if (trackerPillRect != r) trackerPillRect = r
									}
									.border(1.dp, accent.copy(alpha = 0.58f), RoundedCornerShape(28.dp)),
							) {
								Row(
									modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
									horizontalArrangement = Arrangement.SpaceEvenly,
									verticalAlignment = Alignment.CenterVertically,
								) {
									TrackerNavSlot("Home", R.drawable.ic_home, tab == 0 && selectedLiveService == null, accent) { selectedLiveService = null; tab = 0 }
									TrackerNavSlot("Feed", R.drawable.ic_feed, tab == 1 && selectedLiveService == null, accent) { selectedLiveService = null; tab = 1 }
									Image(
										painter = painterResource(R.drawable.avatar_hd_tracker),
										contentDescription = "Portal",
										contentScale = ContentScale.Crop,
										modifier = Modifier
											.size(40.dp)
											.onGloballyPositioned { coords ->
												val b = coords.boundsInWindow()
												trackerPortalX = (b.left + b.right) * 0.5f
											}
											.clip(portalShape.toComposeShape())
											.border(1.5.dp, secondary, portalShape.toComposeShape())
											.clickable {
												portalLauncher.launch(PortalOverlayActivity.newIntent(this@UnifiedScrobblingActivity, fromTracker = true))
											},
									)
									TrackerNavSlot("Sources", R.drawable.ic_manga_source, tab == 2 || selectedLiveService != null, accent) { selectedLiveService = null; tab = 2 }
									TrackerNavSlot("History", R.drawable.ic_history, tab == 3 && selectedLiveService == null, accent) { selectedLiveService = null; tab = 3 }
								}
							}
							Surface(
								onClick = {
									startActivity(GlobalDiscussionActivity.newIntent(this@UnifiedScrobblingActivity, BrandThemeManager.PANEL_TRACKER))
								},
								shape = CircleShape,
								color = Color(0xE60F111A),
								modifier = Modifier
									.size(48.dp)
									.onGloballyPositioned { coords ->
										val b = coords.boundsInWindow()
										val r = RectF(b.left, b.top, b.right, b.bottom)
										if (trackerCircleRect != r) trackerCircleRect = r
									}
									.border(1.3.dp, accent.copy(alpha = 0.78f), CircleShape),
							) {
								Box(contentAlignment = Alignment.Center) {
									Icon(
										painter = painterResource(R.drawable.ic_discussion_bubble),
										contentDescription = "Tracker Discussion",
										tint = secondary,
										modifier = Modifier.size(22.dp),
									)
								}
							}
						}
					}
					AndroidView(
						factory = { ctx ->
							NavAmbientOverlayView(ctx).also { overlay ->
								overlay.setBrandColors(accent.toArgb(), secondary.toArgb())
								ambientOverlayRef.value = overlay
							}
						},
						update = { overlay ->
							overlay.setBrandColors(accent.toArgb(), secondary.toArgb())
							if (trackerPillRect.width() > 0f) {
								overlay.updateAnchorWindowBounds(trackerPillRect, trackerCircleRect, trackerPortalX)
							}
						},
						modifier = Modifier
							.align(Alignment.BottomCenter)
							.fillMaxWidth()
							.height(192.dp),
					)
					}
				}
			}
		}
	}
}

@Composable
private fun IconPill(iconRes: Int, accent: Color, onClick: () -> Unit) {
	Box(
		modifier = Modifier
			.size(38.dp)
			.clip(CircleShape)
			.background(Color(0xCC11131E))
			.border(1.dp, accent.copy(alpha = 0.45f), CircleShape)
			.clickable(onClick = onClick),
		contentAlignment = Alignment.Center,
	) {
		Icon(painterResource(iconRes), contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
	}
}

@Composable
private fun TrackerNavSlot(label: String, iconRes: Int, selected: Boolean, accent: Color, onClick: () -> Unit) {
	Column(
		modifier = Modifier
			.clip(RoundedCornerShape(16.dp))
			.background(if (selected) accent.copy(alpha = 0.22f) else Color.Transparent)
			.clickable(onClick = onClick)
			.padding(horizontal = 8.dp, vertical = 5.dp),
		horizontalAlignment = Alignment.CenterHorizontally,
	) {
		Icon(
			painter = painterResource(iconRes),
			contentDescription = label,
			tint = if (selected) accent else Color(0xFFD0C9DF),
			modifier = Modifier.size(19.dp),
		)
		Text(label, color = if (selected) Color.White else Color(0xFFB7B0C9), fontSize = 9.5.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
	}
}

@Composable
private fun TrackerListTab(
	imageLoader: ImageLoader,
	headerTitle: String,
	headerSubtitle: String,
	items: List<UnifiedScrobblingItem>,
	accent: Color,
	secondary: Color,
	onOpenSeries: (UnifiedScrobblingItem) -> Unit,
	onOpenSources: () -> Unit,
) {
	LazyColumn(
		modifier = Modifier.fillMaxSize(),
		contentPadding = PaddingValues(14.dp),
		verticalArrangement = Arrangement.spacedBy(10.dp),
	) {
		item {
			GlassCard(accentColor = accent) {
				Text(headerTitle, color = secondary, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
				Text(headerSubtitle, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
			}
		}
		if (items.isEmpty()) {
			item {
				GlassStateCard(
					title = "No Tracked Series Yet",
					message = "Connect any of the 7 tracking services or tap + Track on a Series Detail page.",
					accentColor = accent,
					actionLabel = "Open Tracker Sources",
					onAction = onOpenSources,
				)
			}
		} else {
			items(items, key = { it.mangaId }) { item ->
				GlassCard(
					accentColor = accent,
					modifier = Modifier.clickable { onOpenSeries(item) },
				) {
					Row(verticalAlignment = Alignment.CenterVertically) {
						Box(
							modifier = Modifier.size(width = 48.dp, height = 66.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF151829)),
						) {
							val cover = item.coverUrl
							if (!cover.isNullOrBlank()) {
								AndroidView(
									factory = { ctx -> ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP } },
									update = { iv ->
										val req = ImageRequest.Builder(iv.context)
											.data(cover)
											.target(ImageViewTarget(iv))
											.crossfade(true)
											.build()
										imageLoader.enqueue(req)
									},
									modifier = Modifier.fillMaxSize(),
								)
							}
						}
						Spacer(Modifier.width(12.dp))
						Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
							Text(item.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
							Text(
								text = buildString {
									item.status?.let { append(it.name.replace('_', ' ')) }
									if (item.rating > 0f) {
										if (isNotEmpty()) append(" • ")
										append("Score ${(item.rating * 100).toInt()}%")
									}
								}.ifBlank { "Tracked" },
								color = secondary,
								fontSize = 11.sp,
							)
							Text(item.services.joinToString(" • ") { it.name }, color = accent, fontSize = 10.sp)
						}
					}
				}
			}
		}
	}
}

@Composable
private fun TrackerFeedTab(
	items: List<UnifiedScrobblingItem>,
	services: List<TrackerServiceStatus>,
	accent: Color,
	secondary: Color,
	onOpenSeries: (UnifiedScrobblingItem) -> Unit,
	onOpenSources: () -> Unit,
) {
	LazyColumn(
		modifier = Modifier.fillMaxSize(),
		contentPadding = PaddingValues(14.dp),
		verticalArrangement = Arrangement.spacedBy(10.dp),
	) {
		item {
			GlassCard(accentColor = secondary) {
				Text("LIVE ACTIVITY FEED", color = secondary, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
				Text(
					text = "Synced across ${services.count { it.isConnected }} connected tracker(s)",
					color = Color.White,
					fontSize = 14.sp,
					fontWeight = FontWeight.Bold,
				)
			}
		}
		if (items.isEmpty()) {
			item {
				GlassStateCard(
					title = "Feed Is Quiet",
					message = "Connect MAL, ComicK, AniList, Kitsu, Shikimori, MangaBaka or Hardcover to stream live tracking updates.",
					accentColor = secondary,
					actionLabel = "Connect Trackers",
					onAction = onOpenSources,
				)
			}
		} else {
			items(items, key = { "feed_${it.mangaId}" }) { item ->
				GlassCard(accentColor = accent, modifier = Modifier.clickable { onOpenSeries(item) }) {
					Text("${item.services.joinToString(", ") { it.name }} • Active Sync", color = secondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
					Spacer(Modifier.height(2.dp))
					Text(item.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
					Text("Tap to view details & sync progress", color = Color(0xFFC8C1D8), fontSize = 11.sp)
				}
			}
		}
	}
}

@Composable
private fun TrackerSourcesTab(
	services: List<TrackerServiceStatus>,
	accent: Color,
	secondary: Color,
	onOpenService: (ScrobblerService) -> Unit,
) {
	LazyColumn(
		modifier = Modifier.fillMaxSize(),
		contentPadding = PaddingValues(14.dp),
		verticalArrangement = Arrangement.spacedBy(10.dp),
	) {
		item {
			GlassCard(accentColor = accent) {
				Text("TRACKING SOURCES", color = secondary, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
				Text("Tap any service to view live tracking lists & manage login.", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
			}
		}
		items(services, key = { it.service.id }) { status ->
			GlassCard(
				accentColor = if (status.isConnected) Color(0xFF2ECC71) else accent,
				modifier = Modifier.clickable { onOpenService(status.service) },
			) {
				Row(verticalAlignment = Alignment.CenterVertically) {
					AndroidView(
						factory = { ctx ->
							ImageView(ctx).apply {
								scaleType = ImageView.ScaleType.FIT_CENTER
							}
						},
						update = { iv ->
							if (iv.tag != status.service.iconResId) {
								iv.tag = status.service.iconResId
								iv.setImageResource(status.service.iconResId)
							}
						},
						modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)),
					)
					Spacer(Modifier.width(12.dp))
					Column(modifier = Modifier.weight(1f)) {
						Text(
							text = stringResource(status.service.titleResId),
							color = Color.White,
							fontSize = 15.sp,
							fontWeight = FontWeight.Bold,
						)
						Text(
							text = if (status.isConnected) "Connected • ${status.itemCount} tracked item(s)" else "Tap to connect & sync live list",
							color = if (status.isConnected) Color(0xFF2ECC71) else Color(0xFFC8C1D8),
							fontSize = 11.sp,
						)
					}
					Box(
						modifier = Modifier
							.clip(CircleShape)
							.background(if (status.isConnected) Color(0x332ECC71) else accent.copy(alpha = 0.22f))
							.border(1.dp, if (status.isConnected) Color(0xFF2ECC71) else accent, CircleShape)
							.padding(horizontal = 10.dp, vertical = 5.dp),
					) {
						Text(
							text = "Browse Live",
							color = Color.White,
							fontSize = 10.sp,
							fontWeight = FontWeight.Bold,
						)
					}
				}
			}
		}
	}
}

@Composable
private fun LiveTrackerBrowserView(
	service: ScrobblerService,
	imageLoader: ImageLoader,
	accent: Color,
	secondary: Color,
	onBack: () -> Unit,
	onOpenSettings: () -> Unit,
	onOpenUrl: (String) -> Unit,
) {
	val scope = rememberCoroutineScope()
	var query by remember(service) { mutableStateOf("") }
	var mediaFilter by remember(service) {
		mutableStateOf(
			if (service == ScrobblerService.COMICK || service == ScrobblerService.MANGABAKA || service == ScrobblerService.HARDCOVER) "Manga" else "All",
		)
	}
	var entries by remember(service) { mutableStateOf<List<LiveTrackerEntry>>(emptyList()) }
	var statusNote by remember(service) { mutableStateOf("Loading live ${service.name} catalog…") }
	var isLoading by remember(service) { mutableStateOf(true) }

	suspend fun load(q: String, filter: String) {
		isLoading = true
		val (list, note) = withContext(Dispatchers.IO) {
			TrackerLiveDiscovery.fetchLiveCatalog(service, q, filter)
		}
		entries = list
		statusNote = note
		isLoading = false
	}

	LaunchedEffect(service, mediaFilter) {
		load(query, mediaFilter)
	}

	LazyColumn(
		modifier = Modifier.fillMaxSize(),
		contentPadding = PaddingValues(14.dp),
		verticalArrangement = Arrangement.spacedBy(10.dp),
	) {
		item(key = "live_header") {
			GlassCard(accentColor = accent, cornerRadius = 20.dp) {
				Row(verticalAlignment = Alignment.CenterVertically) {
					Box(
						modifier = Modifier
							.size(34.dp)
							.clip(CircleShape)
							.background(Color(0x55FFFFFF))
							.clickable(onClick = onBack),
						contentAlignment = Alignment.Center,
					) {
						Icon(painterResource(R.drawable.ic_text_back), contentDescription = "Back", tint = Color.White, modifier = Modifier.size(18.dp))
					}
					Spacer(Modifier.width(10.dp))
					Column(modifier = Modifier.weight(1f)) {
						Text(stringResource(service.titleResId), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
						Text(statusNote, color = secondary, fontSize = 10.5.sp, maxLines = 2)
					}
					Box(
						modifier = Modifier
							.clip(CircleShape)
							.background(accent.copy(alpha = 0.25f))
							.border(1.dp, accent, CircleShape)
							.clickable(onClick = onOpenSettings)
							.padding(horizontal = 10.dp, vertical = 6.dp),
					) {
						Text("Account", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
					}
				}
				Spacer(Modifier.height(10.dp))
				Row(
					modifier = Modifier.fillMaxWidth(),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(8.dp),
				) {
					Box(
						modifier = Modifier
							.weight(1f)
							.height(38.dp)
							.clip(CircleShape)
							.background(Color(0xAA0E101A))
							.border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
							.padding(horizontal = 12.dp),
						contentAlignment = Alignment.CenterStart,
					) {
						if (query.isEmpty()) Text("Search ${service.name}…", color = Color(0xFF9C96AF), fontSize = 12.sp)
						BasicTextField(
							value = query,
							onValueChange = { query = it },
							singleLine = true,
							textStyle = TextStyle(color = Color.White, fontSize = 12.5.sp),
							cursorBrush = SolidColor(accent),
							modifier = Modifier.fillMaxWidth(),
						)
					}
					Box(
						modifier = Modifier
							.clip(CircleShape)
							.background(secondary)
							.clickable { scope.launch { load(query, mediaFilter) } }
							.padding(horizontal = 12.dp, vertical = 8.dp),
					) {
						Text("Go", color = Color(0xFF0A0A10), fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
					}
				}
				Spacer(Modifier.height(8.dp))
				Row(
					modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
					horizontalArrangement = Arrangement.spacedBy(6.dp),
				) {
					listOf("All", "Anime", "Manga").forEach { f ->
						val active = mediaFilter == f
						Box(
							modifier = Modifier
								.clip(CircleShape)
								.background(if (active) accent else Color(0xAA161826))
								.border(1.dp, if (active) accent else Color.White.copy(alpha = 0.16f), CircleShape)
								.clickable { mediaFilter = f }
								.padding(horizontal = 12.dp, vertical = 5.dp),
						) {
							Text(f, color = if (active) Color(0xFF0A0A10) else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
						}
					}
				}
			}
		}

		if (isLoading) {
			item(key = "live_loading") {
				Box(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
					CircularProgressIndicator(color = accent)
				}
			}
		} else if (entries.isEmpty()) {
			item(key = "live_empty") {
				GlassStateCard(
					title = "No Results",
					message = statusNote,
					accentColor = accent,
					actionLabel = "Manage Account",
					onAction = onOpenSettings,
				)
			}
		} else {
			items(entries, key = { it.id }) { e ->
				GlassCard(
					accentColor = accent,
					modifier = Modifier.clickable { onOpenUrl(e.webUrl) },
				) {
					Row(verticalAlignment = Alignment.CenterVertically) {
						Box(
							modifier = Modifier
								.size(width = 50.dp, height = 70.dp)
								.clip(RoundedCornerShape(10.dp))
								.background(Color(0xFF151829)),
						) {
							val c = e.coverUrl
							if (!c.isNullOrBlank()) {
								var bmp by remember(c) { mutableStateOf<android.graphics.Bitmap?>(null) }
								LaunchedEffect(c) {
									bmp = withContext(Dispatchers.IO) { TrackerLiveDiscovery.fetchCoverBitmap(c) }
								}
								bmp?.let { b ->
									Image(
										bitmap = b.asImageBitmap(),
										contentDescription = e.title,
										contentScale = ContentScale.Crop,
										modifier = Modifier.fillMaxSize(),
									)
								}
							}
						}
						Spacer(Modifier.width(12.dp))
						Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
							Text(e.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
							Text(e.subtitle, color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
							Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
								e.scoreText?.let { Text(it, color = secondary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold) }
								e.statusText?.let { Text(it, color = Color(0xFFC8C1D8), fontSize = 10.5.sp) }
							}
						}
						Text("›", color = accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
					}
				}
			}
		}
	}
}
