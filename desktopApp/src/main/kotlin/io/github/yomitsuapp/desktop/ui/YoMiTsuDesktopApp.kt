package io.github.yomitsuapp.desktop.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.yomitsuapp.desktop.model.DesktopPrefsState
import io.github.yomitsuapp.desktop.model.DesktopPrefsStore
import io.github.yomitsuapp.desktop.model.DesktopStateStore
import io.github.yomitsuapp.desktop.model.DesktopSplashCatalog
import io.github.yomitsuapp.desktop.model.DesktopTab
import io.github.yomitsuapp.desktop.model.DesktopWorld
import io.github.yomitsuapp.desktop.model.SPONSOR_EXCLUSIVE_SPLASH_IDS
import io.github.yomitsuapp.desktop.model.SavedSeriesEntry
import io.github.yomitsuapp.desktop.model.YOMITSU_REPO_URL
import io.github.yomitsuapp.desktop.model.YOMITSU_SPONSORS_URL
import io.github.yomitsuapp.desktop.model.YOMITSU_TELEGRAM_URL
import io.github.yomitsuapp.desktop.model.YOMITSU_TRACKERS
import io.github.yomitsuapp.desktop.model.YOMITSU_VERSION
import io.github.yomitsuapp.desktop.sync.DesktopPortableSync
import io.github.yomitsuapp.desktop.sync.DesktopWebDavConfig
import io.github.yomitsuapp.desktop.sync.PortableBackupBundle
import io.github.yomitsuapp.desktop.model.YOMITSU_WEBSITE_URL
import io.github.yomitsuapp.desktop.parsers.DesktopCustomWebsiteEntry
import io.github.yomitsuapp.desktop.parsers.DesktopCustomWebsiteManager
import io.github.yomitsuapp.desktop.parsers.DesktopParserBridge
import io.github.yomitsuapp.desktop.parsers.DesktopRemoteRegistrySyncManager
import io.github.yomitsuapp.desktop.translation.DesktopTranslationRegistry
import io.github.yomitsuapp.ai.AiChatMessage
import io.github.yomitsuapp.ai.AiScreenContext
import io.github.yomitsuapp.ai.YoMiTsuAiAssistant
import io.github.yomitsuapp.translate.TranslateLanguageOption
import io.github.yomitsuapp.parsers.core.PanelWorld
import io.github.yomitsuapp.parsers.model.Manga
import io.github.yomitsuapp.parsers.model.MangaChapter
import io.github.yomitsuapp.parsers.model.MangaPage
import io.github.yomitsuapp.parsers.model.MediaDomain
import io.github.yomitsuapp.parsers.model.ParserMangaSource
import io.github.yomitsuapp.parsers.registry.ConfigurableSourceRegistryLoader
import io.github.yomitsuapp.parsers.universal.ProfileStage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jsoup.Jsoup
import java.awt.Desktop
import java.io.File
import java.net.URI
import java.util.Base64

class DesktopAppState(
	initialPrefs: DesktopPrefsState = DesktopPrefsState(),
	initialWorld: DesktopWorld = DesktopWorld.fromId(initialPrefs.lastWorldId),
	initialTab: DesktopTab = DesktopTab.HOME,
	initialShowSplash: Boolean = initialPrefs.splash.playOnLaunch,
	initialShowPortal: Boolean = false,
	val preloadLiveCatalog: Boolean = true,
) {
	var prefs by mutableStateOf(initialPrefs)
	var activeWorld by mutableStateOf(initialWorld)
	var activeTab by mutableStateOf(initialTab)
	var showSplash by mutableStateOf(initialShowSplash)
	var showPortal by mutableStateOf(initialShowPortal)
	var showAiSheet by mutableStateOf(false)
	var showCustomWebsiteDialog by mutableStateOf(false)
	var translatedTitles by mutableStateOf<Map<String, String>>(emptyMap())
	var bannerTranslated by mutableStateOf(false)
	var isFullscreen by mutableStateOf(false)

	var registryGeneration by mutableIntStateOf(0)
	var registryStatusText by mutableStateOf<String?>(null)
	var catalogRequestId by mutableIntStateOf(0)
	var catalogLoadedForSource by mutableStateOf<String?>(null)
	val registrySyncManager: DesktopRemoteRegistrySyncManager = DesktopRemoteRegistrySyncManager()
	val customWebsiteManager: DesktopCustomWebsiteManager = DesktopCustomWebsiteManager()

	var selectedSource by mutableStateOf<ParserMangaSource?>(null)
	var searchQuery by mutableStateOf("")
	var catalogItems by mutableStateOf<List<Manga>>(emptyList())
	var isLoadingCatalog by mutableStateOf(false)
	var catalogError by mutableStateOf<String?>(null)

	var selectedSeries by mutableStateOf<Manga?>(null)
	var selectedSeriesDetails by mutableStateOf<Manga?>(null)
	var isLoadingDetails by mutableStateOf(false)

	var activeChapter by mutableStateOf<MangaChapter?>(null)
	var readerPages by mutableStateOf<List<MangaPage>>(emptyList())
	var readerPageIndex by mutableIntStateOf(0)
	var selectedVideoServerIndex by mutableIntStateOf(0)
	var isLoadingPages by mutableStateOf(false)
	var readerError by mutableStateOf<String?>(null)

	var statusBanner by mutableStateOf<String?>(null)
	var updateStatusText by mutableStateOf("Installed: v$YOMITSU_VERSION")
	var sponsorInput by mutableStateOf(initialPrefs.sponsorUsername)
	var sponsorMessage by mutableStateOf<String?>(null)

	val history = mutableStateListOf<SavedSeriesEntry>()
	val library = mutableStateListOf<SavedSeriesEntry>()

	init {
		if (preloadLiveCatalog) {
			val (savedLib, savedHist) = DesktopStateStore.load()
			library.addAll(savedLib)
			history.addAll(savedHist)
		}
	}

	fun persistLibraryAndHistory() {
		if (preloadLiveCatalog) {
			DesktopStateStore.save(library.toList(), history.toList())
		}
	}

	fun persistPrefs(updated: DesktopPrefsState) {
		prefs = updated
		DesktopPrefsStore.save(updated)
	}

	fun switchWorld(world: DesktopWorld) {
		catalogRequestId++
		activeWorld = world
		showPortal = false
		showCustomWebsiteDialog = false
		selectedSeries = null
		selectedSeriesDetails = null
		activeChapter = null
		selectedVideoServerIndex = 0
		isLoadingCatalog = false
		catalogLoadedForSource = null
		catalogError = null
		catalogItems = emptyList()
		val worldSources = DesktopParserBridge.sourcesForWorld(world, includeNsfw = !prefs.hideNsfwSources)
		selectedSource = worldSources.firstOrNull { !it.isBroken } ?: worldSources.firstOrNull()
		persistPrefs(prefs.copy(lastWorldId = world.id))
	}

	fun handleEscape(): Boolean {
		if (showSplash) {
			showSplash = false
			return true
		}
		if (showCustomWebsiteDialog) {
			showCustomWebsiteDialog = false
			return true
		}
		if (isFullscreen) {
			isFullscreen = false
			return true
		}
		if (activeChapter != null) {
			activeChapter = null
			return true
		}
		if (showPortal) {
			showPortal = false
			return true
		}
		if (selectedSeries != null) {
			selectedSeries = null
			selectedSeriesDetails = null
			return true
		}
		return false
	}

	fun nextReaderPage() {
		if (readerPages.isNotEmpty() && readerPageIndex < readerPages.lastIndex) {
			readerPageIndex++
		}
	}

	fun prevReaderPage() {
		if (readerPageIndex > 0) {
			readerPageIndex--
		}
	}
}

fun openWithVideoPlayer(url: String, referer: String? = null) {
	val os = System.getProperty("os.name").lowercase()
	if ("linux" in os) {
		val mpvCmd = buildList {
			add("mpv")
			if (!referer.isNullOrBlank()) add("--referrer=$referer")
			add("--ytdl-format=bestvideo[height<=?2160]+bestaudio/best")
			add(url)
		}
		if (runCatching { ProcessBuilder(mpvCmd).start() }.isSuccess) return
		val vlcCmd = buildList {
			add("vlc")
			if (!referer.isNullOrBlank()) add(":http-referrer=$referer")
			add(url)
		}
		if (runCatching { ProcessBuilder(vlcCmd).start() }.isSuccess) return
	}
	openExternalUrl(url)
}

fun openExternalUrl(url: String) {
	runCatching {
		if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
			Desktop.getDesktop().browse(URI(url))
			return
		}
	}
	runCatching {
		val os = System.getProperty("os.name").lowercase()
		when {
			"linux" in os -> ProcessBuilder("xdg-open", url).start()
			"mac" in os -> ProcessBuilder("open", url).start()
			"win" in os -> ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start()
		}
	}
}

@Composable
fun YoMiTsuDesktopRoot(
	state: DesktopAppState,
	onToggleWindowFullscreen: () -> Unit = {},
	splashRenderAtTimeSec: Float? = null,
) {
	val scope = rememberCoroutineScope()
	val accent = Color(state.activeWorld.accentHex)
	val secondary = Color(state.activeWorld.secondaryHex)
	val regVersion by ConfigurableSourceRegistryLoader.versionFlow.collectAsState()
	val worldCounts = remember(state.registryGeneration, regVersion, state.prefs.hideNsfwSources) {
		DesktopParserBridge.countSourcesByWorld(includeNsfw = !state.prefs.hideNsfwSources)
	}
	val customEntries by state.customWebsiteManager.entries.collectAsState()

	LaunchedEffect(regVersion, customEntries, state.preloadLiveCatalog) {
		if (state.preloadLiveCatalog) {
			state.registryGeneration++
		}
	}

	LaunchedEffect(state.preloadLiveCatalog) {
		if (!state.preloadLiveCatalog) return@LaunchedEffect
		val beforeCached = ConfigurableSourceRegistryLoader.version
		withContext(Dispatchers.IO) {
			io.github.yomitsuapp.desktop.parsers.DesktopSourceHealthStore.ensureLoaded()
			io.github.yomitsuapp.desktop.parsers.DesktopSourceHealthStore.syncRemoteManifest(force = false)
			io.github.yomitsuapp.desktop.telemetry.DesktopInstallTelemetryManager.reportOnLaunch(state.activeWorld.shortLabel)
			state.customWebsiteManager.ensureLoaded()
			state.registrySyncManager.loadCachedOnStartup()
		}
		if (ConfigurableSourceRegistryLoader.version != beforeCached) {
			state.registryGeneration++
		}
		delay(1_500L)
		val beforeSync = ConfigurableSourceRegistryLoader.version
		val statuses = withTimeoutOrNull(5_000L) { state.registrySyncManager.syncAllNow() }
		if (ConfigurableSourceRegistryLoader.version != beforeSync) {
			state.registryGeneration++
		}
		if (!statuses.isNullOrEmpty()) {
			state.registryStatusText = statuses.joinToString(" • ") { it.message }
		}
	}

	LaunchedEffect(state.activeWorld, state.activeTab, state.preloadLiveCatalog, state.prefs.hideNsfwSources) {
		if (!state.preloadLiveCatalog) return@LaunchedEffect
		if (state.activeTab == DesktopTab.EXPLORE && !state.isLoadingCatalog) {
			val src = state.selectedSource
				?: DesktopParserBridge.sourcesForWorld(state.activeWorld, includeNsfw = !state.prefs.hideNsfwSources)
					.firstOrNull { !it.isBroken }
				?: return@LaunchedEffect
			if (state.catalogLoadedForSource == src.name && state.catalogItems.isNotEmpty()) return@LaunchedEffect
			val reqId = ++state.catalogRequestId
			state.selectedSource = src
			state.isLoadingCatalog = true
			state.catalogError = null
			val res = DesktopParserBridge.loadCatalog(src, state.searchQuery)
			if (reqId == state.catalogRequestId) {
				state.isLoadingCatalog = false
				res.onSuccess { list ->
					state.catalogItems = list
					state.catalogLoadedForSource = src.name
				}.onFailure { err ->
					state.catalogError = err.message ?: "Failed to load catalog from ${src.title}"
					state.catalogLoadedForSource = src.name
				}
			}
		}
	}

	YoMiTsuDesktopTheme(accentColor = accent, secondaryColor = secondary) {
		Box(
			modifier = Modifier
				.fillMaxSize()
				.background(
					Brush.verticalGradient(
						listOf(Color(state.activeWorld.bgTopHex), Color(state.activeWorld.bgBottomHex)),
					),
				),
		) {
			BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
				val isCompact = maxWidth < 600.dp
				val isMedium = maxWidth in 600.dp..1023.dp
				val isExpanded = maxWidth >= 1024.dp
				val showSplit = maxWidth >= 840.dp

				if (state.activeChapter != null && state.selectedSource != null) {
					DesktopReaderView(
						state = state,
						source = state.selectedSource!!,
						chapter = state.activeChapter!!,
						onToggleFullscreen = {
							state.isFullscreen = !state.isFullscreen
							onToggleWindowFullscreen()
						},
					)
				} else {
					Row(modifier = Modifier.fillMaxSize()) {
						if (isExpanded) {
							ExpandedNavDrawer(
								state = state,
								worldCounts = worldCounts,
								onOpenPortal = { state.showPortal = true },
							)
						} else if (isMedium) {
							CompactNavRail(
								state = state,
								onOpenPortal = { state.showPortal = true },
							)
						}

						Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
							DesktopTopBar(
								state = state,
								isCompact = isCompact,
								sourceCount = worldCounts[state.activeWorld] ?: 0,
								onOpenPortal = { state.showPortal = true },
								onRunSearch = {
									val src = state.selectedSource
										?: DesktopParserBridge.sourcesForWorld(state.activeWorld, includeNsfw = !state.prefs.hideNsfwSources)
											.firstOrNull { !it.isBroken }
									if (src != null) {
										val reqId = ++state.catalogRequestId
										state.selectedSource = src
										state.isLoadingCatalog = true
										state.catalogError = null
										state.catalogLoadedForSource = null
										state.activeTab = DesktopTab.EXPLORE
										scope.launch {
											val res = DesktopParserBridge.loadCatalog(src, state.searchQuery)
											if (reqId == state.catalogRequestId) {
												state.isLoadingCatalog = false
												res.onSuccess {
													state.catalogItems = it
													state.catalogLoadedForSource = src.name
												}.onFailure {
													state.catalogError = it.message ?: "Search failed"
													state.catalogLoadedForSource = src.name
												}
											}
										}
									}
								},
							)

							Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
								if (state.selectedSource != null) {
								DesktopTranslationBanner(state = state)
							}

							AnimatedContent(
									targetState = Triple(state.activeWorld, state.activeTab, state.selectedSeries?.id),
									transitionSpec = {
										(fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 20 }) togetherWith
											fadeOut(tween(150))
									},
									label = "desktopWorldTabTransition",
								) { (world, tab, _) ->
									when {
										state.selectedSeries != null && !showSplit -> {
											SeriesDetailPanel(
												state = state,
												manga = state.selectedSeriesDetails ?: state.selectedSeries!!,
												source = state.selectedSource ?: DesktopParserBridge.allSources.first(),
												onBack = {
													state.selectedSeries = null
													state.selectedSeriesDetails = null
												},
											)
										}
										world == DesktopWorld.TRACKER && tab != DesktopTab.SETTINGS -> {
											TrackerHubPanel(state = state)
										}
										tab == DesktopTab.HOME -> HomeHistoryPanel(state = state, worldCounts = worldCounts)
										tab == DesktopTab.EXPLORE -> ExploreSplitPanel(state = state, isWide = showSplit)
										tab == DesktopTab.LIBRARY -> LibraryPanel(state = state)
										tab == DesktopTab.SOURCES -> SourcesPanel(state = state)
										tab == DesktopTab.SETTINGS -> SettingsStudioPanel(state = state)
									}
								}
							}

							if (isCompact) {
								CompactBottomBar(
									state = state,
									onOpenPortal = { state.showPortal = true },
								)
							}
						}
					}
				}
			}

			AnimatedVisibility(
				visible = state.showPortal,
				enter = fadeIn(tween(220)),
				exit = fadeOut(tween(180)),
			) {
				PortalSwitcherOverlay(
					state = state,
					worldCounts = worldCounts,
					onDismiss = { state.showPortal = false },
				)
			}

			if (!state.showSplash && !state.showPortal) {
				val showAddCustomBtn = state.activeTab == DesktopTab.SOURCES && state.activeWorld != DesktopWorld.TRACKER
				if (showAddCustomBtn || state.prefs.enableAiAssistant) {
					Column(
						horizontalAlignment = Alignment.End,
						verticalArrangement = Arrangement.spacedBy(8.dp),
						modifier = Modifier
							.align(Alignment.BottomEnd)
							.padding(end = 18.dp, bottom = 78.dp),
					) {
						if (showAddCustomBtn) {
							Surface(
								onClick = { state.showCustomWebsiteDialog = true },
								shape = RoundedCornerShape(14.dp),
								color = Color(0xFF141122).copy(alpha = 0.94f),
								shadowElevation = 10.dp,
								border = BorderStroke(1.4.dp, Color(0xFF2CE6C8)),
								modifier = Modifier.size(width = 62.dp, height = 44.dp),
							) {
								Column(
									horizontalAlignment = Alignment.CenterHorizontally,
									verticalArrangement = Arrangement.Center,
								) {
									Text("+", color = Color(0xFF2CE6C8), fontSize = 13.sp, lineHeight = 13.sp, fontWeight = FontWeight.Black)
									Text("Add", color = Color.White, fontSize = 9.sp, lineHeight = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
								}
							}
						}
						if (state.prefs.enableAiAssistant) {
							Surface(
								onClick = { state.showAiSheet = true },
								shape = RoundedCornerShape(14.dp),
								color = Color(0xFF141122).copy(alpha = 0.94f),
								shadowElevation = 10.dp,
								border = BorderStroke(1.4.dp, Color(state.activeWorld.accentHex)),
								modifier = Modifier.size(width = 62.dp, height = 46.dp),
							) {
								Column(
									horizontalAlignment = Alignment.CenterHorizontally,
									verticalArrangement = Arrangement.Center,
								) {
									Text("✦", color = Color(state.activeWorld.secondaryHex), fontSize = 11.sp, fontWeight = FontWeight.Bold)
									Text("YoMiTsu", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
								}
							}
						}
					}
				}
			}

			if (state.showCustomWebsiteDialog) {
				DesktopCustomWebsiteOverlay(
					state = state,
					onDismiss = { state.showCustomWebsiteDialog = false },
				)
			}

			if (state.showAiSheet) {
				DesktopAiChatOverlay(
					state = state,
					onDismiss = { state.showAiSheet = false },
				)
			}

			if (state.showSplash) {
				val activePreset = DesktopSplashCatalog.findById(state.prefs.splash.presetId)
				DesktopSplashOverlay(
					preset = activePreset,
					config = state.prefs.splash,
					renderAtTimeSec = splashRenderAtTimeSec,
					onFinished = { state.showSplash = false },
				)
			}
		}
	}
}

@Composable
private fun ExpandedNavDrawer(
	state: DesktopAppState,
	worldCounts: Map<DesktopWorld, Int>,
	onOpenPortal: () -> Unit,
) {
	val avatar = remember { DesktopResourceImages.load("icons/yomitsu_digital_neko.png") }
	Surface(
		color = YoMiTsuColors.Midnight.copy(alpha = 0.96f),
		modifier = Modifier.width(236.dp).fillMaxHeight(),
		border = BorderStroke(1.dp, YoMiTsuColors.Border.copy(alpha = 0.7f)),
	) {
		Column(
			modifier = Modifier.fillMaxSize().padding(14.dp).verticalScroll(rememberScrollState()),
			verticalArrangement = Arrangement.spacedBy(6.dp),
		) {
			Row(
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(10.dp),
				modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onOpenPortal).padding(6.dp),
			) {
				if (avatar != null) {
					Image(
						bitmap = avatar,
						contentDescription = "YoMiTsu Digital Neko",
						modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)),
						contentScale = ContentScale.Crop,
					)
				}
				Column {
					Text("YoMiTsu", fontSize = 17.sp, fontWeight = FontWeight.Black, color = YoMiTsuColors.TextPrimary)
					Text("Desktop v$YOMITSU_VERSION", fontSize = 11.sp, color = YoMiTsuColors.Secondary)
				}
			}

			Spacer(Modifier.height(4.dp))
			Text("NAVIGATION", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = YoMiTsuColors.TextMuted, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
			DesktopTab.entries.forEach { tab ->
				val selected = state.activeTab == tab
				val accent = Color(state.activeWorld.accentHex)
				Row(
					modifier = Modifier
						.fillMaxWidth()
						.clip(RoundedCornerShape(12.dp))
						.background(if (selected) accent.copy(alpha = 0.2f) else Color.Transparent)
						.border(1.dp, if (selected) accent.copy(alpha = 0.55f) else Color.Transparent, RoundedCornerShape(12.dp))
						.clickable {
							state.selectedSeries = null
							state.activeTab = tab
						}
						.padding(horizontal = 12.dp, vertical = 9.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(10.dp),
				) {
					Icon(
						imageVector = tabIcon(tab),
						contentDescription = tab.label,
						tint = if (selected) accent else YoMiTsuColors.TextSecondary,
						modifier = Modifier.size(18.dp),
					)
					Text(
						text = tab.label,
						fontSize = 13.5.sp,
						fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
						color = if (selected) YoMiTsuColors.TextPrimary else YoMiTsuColors.TextSecondary,
					)
				}
			}

			HorizontalDivider(color = YoMiTsuColors.Border.copy(alpha = 0.6f), modifier = Modifier.padding(vertical = 6.dp))
			Row(
				modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
				horizontalArrangement = Arrangement.SpaceBetween,
				verticalAlignment = Alignment.CenterVertically,
			) {
				Text("8 WORLDS", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = YoMiTsuColors.TextMuted)
				Text(
					"Portal",
					fontSize = 10.5.sp,
					fontWeight = FontWeight.Bold,
					color = YoMiTsuColors.Secondary,
					modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onOpenPortal).padding(horizontal = 6.dp, vertical = 2.dp),
				)
			}

			DesktopWorld.entries.forEach { world ->
				val selected = state.activeWorld == world
				val wColor = Color(world.accentHex)
				val count = worldCounts[world] ?: 0
				Row(
					modifier = Modifier
						.fillMaxWidth()
						.clip(RoundedCornerShape(11.dp))
						.background(if (selected) wColor.copy(alpha = 0.16f) else Color.Transparent)
						.border(1.dp, if (selected) wColor.copy(alpha = 0.55f) else Color.Transparent, RoundedCornerShape(11.dp))
						.clickable { state.switchWorld(world) }
						.padding(horizontal = 10.dp, vertical = 7.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(9.dp),
				) {
					Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(wColor))
					Text(
						text = world.shortLabel,
						fontSize = 12.8.sp,
						fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
						color = if (selected) YoMiTsuColors.TextPrimary else YoMiTsuColors.TextSecondary,
						modifier = Modifier.weight(1f),
						maxLines = 1,
						overflow = TextOverflow.Ellipsis,
					)
					if (world != DesktopWorld.TRACKER) {
						Text(count.toString(), fontSize = 10.5.sp, color = YoMiTsuColors.TextMuted)
					}
				}
			}

			Spacer(Modifier.weight(1f, fill = true))
			HorizontalDivider(color = YoMiTsuColors.Border.copy(alpha = 0.6f), modifier = Modifier.padding(vertical = 6.dp))
			PillActionButton(
				icon = DesktopIcons.Heart,
				label = "Sponsor YoMiTsu",
				containerColor = YoMiTsuColors.Sakura.copy(alpha = 0.18f),
				contentColor = YoMiTsuColors.Sakura,
				onClick = { openExternalUrl(YOMITSU_SPONSORS_URL) },
			)
			PillActionButton(
				icon = DesktopIcons.Send,
				label = "Telegram Community",
				containerColor = YoMiTsuColors.TelegramBlue.copy(alpha = 0.16f),
				contentColor = YoMiTsuColors.TelegramBlue,
				onClick = { openExternalUrl(YOMITSU_TELEGRAM_URL) },
			)
		}
	}
}

@Composable
private fun CompactNavRail(
	state: DesktopAppState,
	onOpenPortal: () -> Unit,
) {
	val avatar = remember(state.activeWorld.avatarResource) { DesktopResourceImages.load(state.activeWorld.avatarResource) }
	Surface(
		color = YoMiTsuColors.Midnight.copy(alpha = 0.96f),
		modifier = Modifier.width(74.dp).fillMaxHeight(),
		border = BorderStroke(1.dp, YoMiTsuColors.Border.copy(alpha = 0.65f)),
	) {
		Column(
			modifier = Modifier.fillMaxSize().padding(vertical = 12.dp),
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.spacedBy(8.dp),
		) {
			Box(
				modifier = Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).border(1.5.dp, Color(state.activeWorld.accentHex), RoundedCornerShape(13.dp)).clickable(onClick = onOpenPortal),
			) {
				if (avatar != null) Image(avatar, "Switch World", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
			}
			Spacer(Modifier.height(6.dp))
			DesktopTab.entries.forEach { tab ->
				val selected = state.activeTab == tab
				val accent = Color(state.activeWorld.accentHex)
				Column(
					horizontalAlignment = Alignment.CenterHorizontally,
					modifier = Modifier
						.clip(RoundedCornerShape(12.dp))
						.background(if (selected) accent.copy(alpha = 0.22f) else Color.Transparent)
						.clickable {
							state.selectedSeries = null
							state.activeTab = tab
						}
						.padding(horizontal = 10.dp, vertical = 8.dp),
				) {
					Icon(tabIcon(tab), tab.label, tint = if (selected) accent else YoMiTsuColors.TextSecondary, modifier = Modifier.size(20.dp))
					Text(tab.label.take(6), fontSize = 9.5.sp, color = if (selected) YoMiTsuColors.TextPrimary else YoMiTsuColors.TextMuted)
				}
			}
			Spacer(Modifier.weight(1f))
			IconButton(onClick = { openExternalUrl(YOMITSU_SPONSORS_URL) }) {
				Icon(DesktopIcons.Heart, "Sponsor", tint = YoMiTsuColors.Sakura, modifier = Modifier.size(20.dp))
			}
			IconButton(onClick = { openExternalUrl(YOMITSU_TELEGRAM_URL) }) {
				Icon(DesktopIcons.Send, "Telegram", tint = YoMiTsuColors.TelegramBlue, modifier = Modifier.size(20.dp))
			}
		}
	}
}

@Composable
private fun CompactBottomBar(
	state: DesktopAppState,
	onOpenPortal: () -> Unit,
) {
	val accent = Color(state.activeWorld.accentHex)
	Surface(
		color = YoMiTsuColors.Card.copy(alpha = 0.96f),
		shape = RoundedCornerShape(24.dp),
		border = BorderStroke(1.dp, YoMiTsuColors.Border),
		modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
	) {
		Row(
			modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
			horizontalArrangement = Arrangement.SpaceEvenly,
			verticalAlignment = Alignment.CenterVertically,
		) {
			listOf(DesktopTab.HOME, DesktopTab.EXPLORE).forEach { tab ->
				BottomTabIcon(tab, state.activeTab == tab, accent) { state.selectedSeries = null; state.activeTab = tab }
			}
			Box(
				modifier = Modifier
					.size(42.dp)
					.clip(CircleShape)
					.background(accent.copy(alpha = 0.24f))
					.border(1.5.dp, accent, CircleShape)
					.clickable(onClick = onOpenPortal),
				contentAlignment = Alignment.Center,
			) {
				Icon(DesktopIcons.Portal, "Worlds", tint = accent, modifier = Modifier.size(22.dp))
			}
			listOf(DesktopTab.LIBRARY, DesktopTab.SETTINGS).forEach { tab ->
				BottomTabIcon(tab, state.activeTab == tab, accent) { state.selectedSeries = null; state.activeTab = tab }
			}
		}
	}
}

@Composable
private fun BottomTabIcon(tab: DesktopTab, selected: Boolean, accent: Color, onClick: () -> Unit) {
	Box(
		modifier = Modifier
			.clip(RoundedCornerShape(14.dp))
			.background(if (selected) accent.copy(alpha = 0.22f) else Color.Transparent)
			.clickable(onClick = onClick)
			.padding(horizontal = 12.dp, vertical = 8.dp),
	) {
		Icon(tabIcon(tab), tab.label, tint = if (selected) accent else YoMiTsuColors.TextSecondary, modifier = Modifier.size(20.dp))
	}
}

@Composable
private fun DesktopTopBar(
	state: DesktopAppState,
	isCompact: Boolean,
	sourceCount: Int,
	onOpenPortal: () -> Unit,
	onRunSearch: () -> Unit,
) {
	val world = state.activeWorld
	val accent = Color(world.accentHex)
	val avatar = remember(world.avatarResource) { DesktopResourceImages.load(world.avatarResource) }
	Row(
		modifier = Modifier
			.fillMaxWidth()
			.padding(horizontal = 16.dp, vertical = 12.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(10.dp),
	) {
		Row(
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(8.dp),
			modifier = Modifier
				.clip(RoundedCornerShape(16.dp))
				.background(YoMiTsuColors.Card)
				.border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
				.clickable(onClick = onOpenPortal)
				.padding(horizontal = 10.dp, vertical = 6.dp),
		) {
			if (avatar != null) {
				Image(avatar, world.title, modifier = Modifier.size(26.dp).clip(CircleShape), contentScale = ContentScale.Crop)
			}
			Text(
				text = if (isCompact) world.shortLabel else world.title,
				fontWeight = FontWeight.Bold,
				fontSize = 13.5.sp,
				color = YoMiTsuColors.TextPrimary,
				maxLines = 1,
			)
		}

		OutlinedTextField(
			value = state.searchQuery,
			onValueChange = { state.searchQuery = it },
			singleLine = true,
			placeholder = { Text("Search ${world.shortLabel.lowercase()}...", fontSize = 13.sp, color = YoMiTsuColors.TextMuted) },
			leadingIcon = { Icon(DesktopIcons.Search, "Search", tint = YoMiTsuColors.TextSecondary, modifier = Modifier.size(18.dp)) },
			trailingIcon = {
				if (state.searchQuery.isNotBlank()) {
					IconButton(onClick = onRunSearch) {
						Icon(DesktopIcons.Next, "Go", tint = accent, modifier = Modifier.size(18.dp))
					}
				}
			},
			shape = RoundedCornerShape(18.dp),
			colors = OutlinedTextFieldDefaults.colors(
				focusedBorderColor = accent,
				unfocusedBorderColor = YoMiTsuColors.Border,
				focusedContainerColor = YoMiTsuColors.Card,
				unfocusedContainerColor = YoMiTsuColors.Card.copy(alpha = 0.85f),
				focusedTextColor = YoMiTsuColors.TextPrimary,
				unfocusedTextColor = YoMiTsuColors.TextPrimary,
			),
			modifier = Modifier.weight(1f).height(48.dp),
		)

		if (!isCompact) {
			Surface(
				color = YoMiTsuColors.Card,
				shape = RoundedCornerShape(14.dp),
				border = BorderStroke(1.dp, YoMiTsuColors.Border),
			) {
				Text(
					text = sourceCountLabel(sourceCount),
					fontSize = 11.5.sp,
					fontWeight = FontWeight.SemiBold,
					color = accent,
					modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
				)
			}
			IconButton(
				onClick = onRunSearch,
				modifier = Modifier.size(38.dp).clip(CircleShape).background(accent.copy(alpha = 0.2f)),
			) {
				Icon(DesktopIcons.Refresh, "Refresh", tint = accent, modifier = Modifier.size(18.dp))
			}
		}
	}
}

@Composable
private fun HomeHistoryPanel(
	state: DesktopAppState,
	worldCounts: Map<DesktopWorld, Int>,
) {
	val world = state.activeWorld
	val accent = Color(world.accentHex)
	val nekoIcon = remember { DesktopResourceImages.load("icons/yomitsu_digital_neko.png") }

	LazyColumn(
		contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
		verticalArrangement = Arrangement.spacedBy(16.dp),
		modifier = Modifier.fillMaxSize(),
	) {
		item {
			Surface(
				shape = RoundedCornerShape(22.dp),
				color = YoMiTsuColors.Card,
				border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
				modifier = Modifier.fillMaxWidth(),
			) {
				Row(
					modifier = Modifier
						.fillMaxWidth()
						.background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.22f), Color.Transparent)))
						.padding(20.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(16.dp),
				) {
					if (nekoIcon != null) {
						Image(
							bitmap = nekoIcon,
							contentDescription = "Digital Neko",
							modifier = Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)),
							contentScale = ContentScale.Crop,
						)
					}
					Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
						Text(world.badge, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = accent, letterSpacing = 1.sp)
						Text(
							if (world == DesktopWorld.MAIN) "YoMiTsu Desktop Command Hub" else world.title,
							fontSize = 20.sp,
							fontWeight = FontWeight.Black,
							color = YoMiTsuColors.TextPrimary,
						)
						Text(world.description, fontSize = 12.8.sp, color = YoMiTsuColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
						Spacer(Modifier.height(4.dp))
						Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
							Button(
								onClick = { state.activeTab = DesktopTab.EXPLORE },
								colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = YoMiTsuColors.Obsidian),
								shape = RoundedCornerShape(12.dp),
								contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
							) {
								Text("Explore (${worldCounts[world] ?: 0})", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
							}
							OutlinedButton(
								onClick = { state.showSplash = true },
								shape = RoundedCornerShape(12.dp),
								border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
								contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
							) {
								Text("3D Splash", fontSize = 12.sp, color = YoMiTsuColors.TextPrimary, maxLines = 1)
							}
						}
					}
				}
			}
		}

		item {
			Text("Isolated Media Worlds", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = YoMiTsuColors.TextPrimary)
		}

		item {
			Row(
				modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
				horizontalArrangement = Arrangement.spacedBy(12.dp),
			) {
				DesktopWorld.entries.filter { it != DesktopWorld.MAIN }.forEach { w ->
					val wColor = Color(w.accentHex)
					val portalImg = remember(w.portalResource) { w.portalResource?.let { DesktopResourceImages.load(it) } }
					Surface(
						shape = RoundedCornerShape(18.dp),
						color = YoMiTsuColors.Card,
						border = BorderStroke(1.dp, if (state.activeWorld == w) wColor else wColor.copy(alpha = 0.35f)),
						modifier = Modifier.width(168.dp).height(210.dp).clickable { state.switchWorld(w) },
					) {
						Box(modifier = Modifier.fillMaxSize()) {
							if (portalImg != null) {
								Image(portalImg, w.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
							}
							Box(
								modifier = Modifier.fillMaxSize().background(
									Brush.verticalGradient(listOf(Color.Transparent, YoMiTsuColors.Obsidian.copy(alpha = 0.45f), YoMiTsuColors.Obsidian.copy(alpha = 0.94f))),
								),
							)
							Column(
								modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
								verticalArrangement = Arrangement.spacedBy(2.dp),
							) {
								Text(w.shortLabel, fontWeight = FontWeight.Black, fontSize = 15.sp, color = Color.White)
								Text(
									if (w == DesktopWorld.TRACKER) "7 Live Trackers" else sourceCountLabel(worldCounts[w] ?: 0),
									fontSize = 11.sp,
									fontWeight = FontWeight.SemiBold,
									color = wColor,
								)
							}
						}
					}
				}
			}
		}

		item {
			Text("Recent History", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = YoMiTsuColors.TextPrimary)
		}

		if (state.history.isEmpty()) {
			item {
				Surface(
					shape = RoundedCornerShape(16.dp),
					color = YoMiTsuColors.Card.copy(alpha = 0.8f),
					border = BorderStroke(1.dp, YoMiTsuColors.Border),
					modifier = Modifier.fillMaxWidth(),
				) {
					Column(
						modifier = Modifier.padding(24.dp),
						horizontalAlignment = Alignment.CenterHorizontally,
						verticalArrangement = Arrangement.spacedBy(6.dp),
					) {
						Icon(DesktopIcons.History, null, tint = accent, modifier = Modifier.size(28.dp))
						Text("No reading or watching history yet", fontWeight = FontWeight.SemiBold, color = YoMiTsuColors.TextPrimary)
						Text("Open Explore to browse live :yomitsu-parsers sources across Comics, Novels, Anime, Donghua & Drama.", fontSize = 12.sp, color = YoMiTsuColors.TextMuted, textAlign = TextAlign.Center)
					}
				}
			}
		} else {
			items(state.history.toList(), key = { "${it.sourceName}_${it.id}" }) { entry ->
				Surface(
					shape = RoundedCornerShape(14.dp),
					color = YoMiTsuColors.Card,
					border = BorderStroke(1.dp, YoMiTsuColors.Border),
					modifier = Modifier.fillMaxWidth(),
				) {
					Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
						NetworkCoverImage(entry.coverUrl, entry.title, null, Modifier.size(48.dp, 68.dp).clip(RoundedCornerShape(8.dp)))
						Column(modifier = Modifier.weight(1f)) {
							Text(entry.title, fontWeight = FontWeight.Bold, color = YoMiTsuColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
							Text("${entry.sourceTitle} • ${entry.lastChapterTitle ?: "Opened"}", fontSize = 12.sp, color = YoMiTsuColors.TextSecondary)
						}
					}
				}
			}
		}

		item {
			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.spacedBy(10.dp),
			) {
				Surface(
					shape = RoundedCornerShape(14.dp),
					color = YoMiTsuColors.Card,
					border = BorderStroke(1.dp, YoMiTsuColors.Sakura.copy(alpha = 0.4f)),
					modifier = Modifier.weight(1f).clickable { openExternalUrl(YOMITSU_SPONSORS_URL) },
				) {
					Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
						Icon(DesktopIcons.Heart, "Sponsor", tint = YoMiTsuColors.Sakura, modifier = Modifier.size(20.dp))
						Column {
							Text("Support YoMiTsu", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = YoMiTsuColors.TextPrimary)
							Text("GitHub Sponsors", fontSize = 11.sp, color = YoMiTsuColors.TextMuted)
						}
					}
				}
				Surface(
					shape = RoundedCornerShape(14.dp),
					color = YoMiTsuColors.Card,
					border = BorderStroke(1.dp, YoMiTsuColors.TelegramBlue.copy(alpha = 0.4f)),
					modifier = Modifier.weight(1f).clickable { openExternalUrl(YOMITSU_TELEGRAM_URL) },
				) {
					Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
						Icon(DesktopIcons.Send, "Telegram", tint = YoMiTsuColors.TelegramBlue, modifier = Modifier.size(20.dp))
						Column {
							Text("Telegram Community", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = YoMiTsuColors.TextPrimary)
							Text("Announcements & Help", fontSize = 11.sp, color = YoMiTsuColors.TextMuted)
						}
					}
				}
			}
		}
	}
}

@Composable
private fun ExploreSplitPanel(
	state: DesktopAppState,
	isWide: Boolean,
) {
	val scope = rememberCoroutineScope()
	val worldSources = remember(state.activeWorld, state.registryGeneration, state.prefs.hideNsfwSources) {
		DesktopParserBridge.sourcesForWorld(state.activeWorld, includeNsfw = !state.prefs.hideNsfwSources)
	}
	val accent = Color(state.activeWorld.accentHex)
	val activeSourceReferer = remember(state.selectedSource?.name) {
		state.selectedSource?.let { DesktopParserBridge.refererForSource(it) }
	}

	Row(modifier = Modifier.fillMaxSize()) {
		Column(modifier = Modifier.weight(if (isWide && state.selectedSeries != null) 0.56f else 1f).fillMaxHeight()) {
			// Source chips row
			Row(
				modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				worldSources.take(60).forEach { src ->
					val selected = state.selectedSource?.name == src.name
					Surface(
						shape = RoundedCornerShape(99.dp),
						color = if (selected) accent.copy(alpha = 0.24f) else YoMiTsuColors.Card,
						border = BorderStroke(1.dp, if (selected) accent else YoMiTsuColors.Border),
						modifier = Modifier.clickable {
							val reqId = ++state.catalogRequestId
							state.selectedSource = src
							state.selectedSeries = null
							state.isLoadingCatalog = true
							state.catalogError = null
							state.catalogLoadedForSource = null
							scope.launch {
								val res = DesktopParserBridge.loadCatalog(src, state.searchQuery)
								if (reqId == state.catalogRequestId) {
									state.isLoadingCatalog = false
									res.onSuccess {
										state.catalogItems = it
										state.catalogLoadedForSource = src.name
									}.onFailure {
										state.catalogError = it.message ?: "Failed loading ${src.title}"
										state.catalogLoadedForSource = src.name
									}
								}
							}
						},
					) {
						Text(
							text = if (src.isBroken) "${src.title} (!)" else src.title,
							fontSize = 11.5.sp,
							fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
							color = if (selected) YoMiTsuColors.TextPrimary else YoMiTsuColors.TextSecondary,
							modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
						)
					}
				}
			}

			Spacer(Modifier.height(6.dp))

			when {
				state.isLoadingCatalog -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
					Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
						CircularProgressIndicator(color = accent)
						Text("Loading from ${state.selectedSource?.title ?: "source"}...", color = YoMiTsuColors.TextSecondary, fontSize = 13.sp)
					}
				}
				state.catalogError != null -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
					Surface(shape = RoundedCornerShape(18.dp), color = YoMiTsuColors.Card, border = BorderStroke(1.dp, YoMiTsuColors.Sakura.copy(alpha = 0.4f))) {
						Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
							Text("Source could not load", fontWeight = FontWeight.Bold, color = YoMiTsuColors.TextPrimary)
							Text(state.catalogError!!, fontSize = 12.sp, color = YoMiTsuColors.TextMuted, textAlign = TextAlign.Center)
							Button(
								onClick = {
									val src = state.selectedSource ?: return@Button
									val reqId = ++state.catalogRequestId
									state.isLoadingCatalog = true
									state.catalogError = null
									scope.launch {
										val res = DesktopParserBridge.loadCatalog(src, state.searchQuery)
										if (reqId == state.catalogRequestId) {
											res.onSuccess {
												state.catalogItems = it
												state.catalogLoadedForSource = src.name
											}.onFailure {
												state.catalogError = it.message
												state.catalogLoadedForSource = src.name
											}
											state.isLoadingCatalog = false
										}
									}
								},
								colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = YoMiTsuColors.Obsidian),
							) { Text("Retry") }
						}
					}
				}
				state.catalogItems.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
					Text(
						text = "Select a source above to browse ${state.activeWorld.title} (${worldSources.size} JVM parsers ready).",
						color = YoMiTsuColors.TextSecondary,
						textAlign = TextAlign.Center,
					)
				}
				else -> {
					val overlayTitle = state.prefs.cardTitlePosition == "overlay"
					val gridGap = if (state.prefs.cardGridSpacing == "compact") 2.dp else 10.dp
					LazyVerticalGrid(
						columns = GridCells.Adaptive(minSize = 152.dp),
						contentPadding = PaddingValues(16.dp),
						horizontalArrangement = Arrangement.spacedBy(gridGap),
						verticalArrangement = Arrangement.spacedBy(gridGap),
						modifier = Modifier.fillMaxSize(),
					) {
						items(state.catalogItems, key = { it.id }, contentType = { "series_card" }) { manga ->
							val isSelected = state.selectedSeries?.id == manga.id
							Surface(
								shape = RoundedCornerShape(12.dp),
								color = YoMiTsuColors.Card,
								border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) accent else YoMiTsuColors.Border),
								modifier = Modifier.clickable {
									state.selectedSeries = manga
									state.selectedSeriesDetails = manga
									val src = state.selectedSource ?: return@clickable
									scope.launch {
										state.isLoadingDetails = true
										DesktopParserBridge.loadDetails(src, manga).onSuccess {
											state.selectedSeriesDetails = it
										}
										state.isLoadingDetails = false
									}
								},
							) {
								if (overlayTitle) {
									Box(modifier = Modifier.fillMaxWidth().aspectRatio(0.72f)) {
										NetworkCoverImage(manga.coverUrl, manga.title, activeSourceReferer, Modifier.fillMaxSize())
										Box(
											modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter)
												.background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE60B0E17))))
												.padding(horizontal = 8.dp, vertical = 8.dp),
										) {
											Text(manga.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
										}
									}
								} else {
									Column {
										NetworkCoverImage(
											url = manga.coverUrl,
											title = manga.title,
											referer = activeSourceReferer,
											modifier = Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)),
										)
										Text(
											text = manga.title,
											fontSize = 12.5.sp,
											fontWeight = FontWeight.SemiBold,
											color = YoMiTsuColors.TextPrimary,
											maxLines = 2,
											overflow = TextOverflow.Ellipsis,
											modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
										)
									}
								}
							}
						}
					}
				}
			}
		}

		if (isWide && state.selectedSeries != null && state.selectedSource != null) {
			Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(YoMiTsuColors.Border))
			Box(modifier = Modifier.weight(0.44f).fillMaxHeight()) {
				SeriesDetailPanel(
					state = state,
					manga = state.selectedSeriesDetails ?: state.selectedSeries!!,
					source = state.selectedSource!!,
					onBack = {
						state.selectedSeries = null
						state.selectedSeriesDetails = null
					},
				)
			}
		}
	}
}

@Composable
private fun SeriesDetailPanel(
	state: DesktopAppState,
	manga: Manga,
	source: ParserMangaSource,
	onBack: () -> Unit,
) {
	val scope = rememberCoroutineScope()
	val accent = Color(state.activeWorld.accentHex)
	val saved = state.library.any { it.id == manga.id && it.sourceName == source.name }
	val chapters = manga.chapters.orEmpty()

	Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
		Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
			IconButton(onClick = onBack) { Icon(DesktopIcons.Back, "Back", tint = YoMiTsuColors.TextPrimary) }
			Text(manga.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = YoMiTsuColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
		}
		Spacer(Modifier.height(10.dp))
		Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
			NetworkCoverImage(manga.largeCoverUrl ?: manga.coverUrl, manga.title, null, Modifier.size(104.dp, 148.dp).clip(RoundedCornerShape(12.dp)))
			Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
				Text(source.title, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = accent)
				Text(manga.authors.joinToString(", ").ifBlank { "Unknown author" }, fontSize = 12.sp, color = YoMiTsuColors.TextSecondary)
				manga.state?.let {
					Text(it.name, fontSize = 11.sp, color = YoMiTsuColors.Emerald, fontWeight = FontWeight.Bold)
				}
				Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					val firstCh = chapters.firstOrNull()
					if (firstCh != null) {
						val primaryLabel = if (state.activeWorld.isVideoWorld) "Watch" else "Read"
						Button(
							onClick = {
								state.history.removeAll { it.id == manga.id && it.sourceName == source.name }
								state.history.add(
									0,
									SavedSeriesEntry(manga.id, source.name, source.title, state.activeWorld.id, manga.title, manga.url, manga.publicUrl, manga.coverUrl, firstCh.title ?: "Ch. ${firstCh.numberString() ?: "?"}"),
								)
								state.persistLibraryAndHistory()
								state.activeChapter = firstCh
								state.readerPages = emptyList()
								state.readerPageIndex = 0
								state.selectedVideoServerIndex = 0
								state.readerError = null
								scope.launch {
									state.isLoadingPages = true
									DesktopParserBridge.loadPages(source, firstCh)
										.onSuccess { state.readerPages = it }
										.onFailure { state.readerError = it.message ?: "Failed to load content" }
									state.isLoadingPages = false
								}
							},
							colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = YoMiTsuColors.Obsidian),
							shape = RoundedCornerShape(10.dp),
							contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
						) {
							Text(primaryLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold)
						}
					}
					Button(
						onClick = {
							if (saved) {
								state.library.removeAll { it.id == manga.id && it.sourceName == source.name }
							} else {
								state.library.add(
									0,
									SavedSeriesEntry(manga.id, source.name, source.title, state.activeWorld.id, manga.title, manga.url, manga.publicUrl, manga.coverUrl),
								)
							}
							state.persistLibraryAndHistory()
						},
						colors = ButtonDefaults.buttonColors(containerColor = if (saved) YoMiTsuColors.CardElevated else accent, contentColor = if (saved) YoMiTsuColors.TextPrimary else YoMiTsuColors.Obsidian),
						shape = RoundedCornerShape(10.dp),
						contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
					) {
						Text(if (saved) "In Library" else "+ Library", fontSize = 12.sp, fontWeight = FontWeight.Bold)
					}
					var alertEnabled by remember(manga.id, source.name) { mutableStateOf(false) }
					OutlinedButton(
						onClick = {
							alertEnabled = !alertEnabled
							if (alertEnabled && !saved) {
								state.library.add(
									0,
									SavedSeriesEntry(manga.id, source.name, source.title, state.activeWorld.id, manga.title, manga.url, manga.publicUrl, manga.coverUrl),
								)
								state.persistLibraryAndHistory()
							}
						},
						shape = RoundedCornerShape(10.dp),
						contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
					) {
						Text(
							if (alertEnabled) "Alert Release On" else "Alert Release",
							fontSize = 12.sp,
							color = if (alertEnabled) YoMiTsuColors.Primary else YoMiTsuColors.TextSecondary,
							fontWeight = if (alertEnabled) FontWeight.Bold else FontWeight.Normal,
						)
					}
					OutlinedButton(
						onClick = { openExternalUrl(manga.publicUrl) },
						shape = RoundedCornerShape(10.dp),
						contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
					) {
						Text("Browser", fontSize = 12.sp, color = YoMiTsuColors.TextSecondary)
					}
					val healthMap by io.github.yomitsuapp.desktop.parsers.DesktopSourceHealthStore.statuses.collectAsState()
					val currentHealth = healthMap[source.name.uppercase()]
					val voteScope = rememberCoroutineScope()
					var voteStatusMsg by remember(manga.id, source.name) { mutableStateOf<String?>(null) }
					OutlinedButton(
						onClick = {
							voteScope.launch {
								val ok = io.github.yomitsuapp.desktop.parsers.DesktopSourceHealthStore.submitUserVote(
									sourceId = source.name,
									panel = source.mediaDomain.name,
									status = io.github.yomitsuapp.parsers.health.SourceHealthStatus.FIRE,
									seriesTitle = manga.title,
								)
								voteStatusMsg = if (ok) "Working (global)" else "Working (local)"
							}
						},
						shape = RoundedCornerShape(10.dp),
						border = BorderStroke(1.dp, if (currentHealth == io.github.yomitsuapp.parsers.health.SourceHealthStatus.FIRE) Color(0xFFEA580C) else Color(0x33C4A7E7)),
						contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
					) {
						DesktopFlameBadge(isFire = true, sizeDp = 14)
						Spacer(Modifier.width(4.dp))
						Text("Working", fontSize = 11.5.sp, color = if (currentHealth == io.github.yomitsuapp.parsers.health.SourceHealthStatus.FIRE) Color(0xFFFB923C) else YoMiTsuColors.TextSecondary)
					}
					OutlinedButton(
						onClick = {
							voteScope.launch {
								val ok = io.github.yomitsuapp.desktop.parsers.DesktopSourceHealthStore.submitUserVote(
									sourceId = source.name,
									panel = source.mediaDomain.name,
									status = io.github.yomitsuapp.parsers.health.SourceHealthStatus.DARK_FIRE,
									seriesTitle = manga.title,
								)
								voteStatusMsg = if (ok) "Not Working (global)" else "Not Working (local)"
							}
						},
						shape = RoundedCornerShape(10.dp),
						border = BorderStroke(1.dp, if (currentHealth == io.github.yomitsuapp.parsers.health.SourceHealthStatus.DARK_FIRE) Color(0xFF6B7280) else Color(0x33C4A7E7)),
						contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
					) {
						DesktopFlameBadge(isFire = false, sizeDp = 14)
						Spacer(Modifier.width(4.dp))
						Text("Not Working", fontSize = 11.5.sp, color = if (currentHealth == io.github.yomitsuapp.parsers.health.SourceHealthStatus.DARK_FIRE) Color(0xFFD1D5DB) else YoMiTsuColors.TextSecondary)
					}
					if (voteStatusMsg != null) {
						Text(voteStatusMsg!!, fontSize = 10.5.sp, color = Color(0xFF2CE6C8))
					}
				}
			}
		}
		if (!manga.description.isNullOrBlank()) {
			Spacer(Modifier.height(10.dp))
			Text(
				manga.description!!.replace(Regex("<[^>]+>"), " ").trim(),
				fontSize = 12.sp,
				color = YoMiTsuColors.TextSecondary,
				maxLines = 4,
				overflow = TextOverflow.Ellipsis,
			)
		}
		Spacer(Modifier.height(12.dp))
		val unitLabel = if (state.activeWorld.isVideoWorld) "Episodes" else "Chapters"
		val relatedHeading = PanelWorld.relatedHeadingForDomain(source.mediaDomain.name)
		val relatedSameSource = remember(manga.id, source.name, state.catalogItems) {
			state.catalogItems.filter {
				it.source.name.equals(manga.source.name, ignoreCase = true) && it.id != manga.id
			}.take(10)
		}
		Text("$unitLabel (${chapters.size})", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = YoMiTsuColors.TextPrimary)
		Spacer(Modifier.height(6.dp))
		if (state.isLoadingDetails && chapters.isEmpty()) {
			Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
				CircularProgressIndicator(color = accent, modifier = Modifier.size(24.dp))
			}
		} else {
			LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
				items(chapters, key = { it.id }, contentType = { "chapter_row" }) { ch ->
					Surface(
						shape = RoundedCornerShape(10.dp),
						color = YoMiTsuColors.Card,
						border = BorderStroke(1.dp, YoMiTsuColors.Border),
						modifier = Modifier.fillMaxWidth().clickable {
							state.history.removeAll { it.id == manga.id && it.sourceName == source.name }
							state.history.add(
								0,
								SavedSeriesEntry(manga.id, source.name, source.title, state.activeWorld.id, manga.title, manga.url, manga.publicUrl, manga.coverUrl, ch.title ?: "Ch. ${ch.numberString() ?: "?"}"),
							)
							state.persistLibraryAndHistory()
							state.activeChapter = ch
							state.readerPages = emptyList()
							state.readerPageIndex = 0
							state.selectedVideoServerIndex = 0
							state.readerError = null
							scope.launch {
								state.isLoadingPages = true
								DesktopParserBridge.loadPages(source, ch)
									.onSuccess { state.readerPages = it }
									.onFailure { state.readerError = it.message ?: "Failed to load content" }
								state.isLoadingPages = false
							}
						},
					) {
						Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
							Text(
								ch.title?.takeIf { it.isNotBlank() } ?: "Chapter ${ch.numberString() ?: "?"}",
								fontSize = 12.5.sp,
								color = YoMiTsuColors.TextPrimary,
								maxLines = 1,
								overflow = TextOverflow.Ellipsis,
								modifier = Modifier.weight(1f),
							)
							Icon(if (state.activeWorld.isVideoWorld) DesktopIcons.Play else DesktopIcons.Next, if (state.activeWorld.isVideoWorld) "Watch" else "Read", tint = accent, modifier = Modifier.size(16.dp))
						}
					}
				}
				if (relatedSameSource.isNotEmpty()) {
					item(key = "related_header", contentType = "related_header") {
						Spacer(Modifier.height(14.dp))
						Text(relatedHeading, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = accent)
						Spacer(Modifier.height(6.dp))
					}
					item(key = "related_row", contentType = "related_row") {
						Row(
							modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
							horizontalArrangement = Arrangement.spacedBy(8.dp),
						) {
							relatedSameSource.forEach { rel ->
								Surface(
									shape = RoundedCornerShape(12.dp),
									color = YoMiTsuColors.Card,
									border = BorderStroke(1.dp, YoMiTsuColors.Border),
									modifier = Modifier.width(104.dp).clickable {
										state.selectedSeries = rel
										state.selectedSeriesDetails = rel
										scope.launch {
											state.isLoadingDetails = true
											DesktopParserBridge.loadDetails(source, rel).onSuccess {
												state.selectedSeriesDetails = it
											}
											state.isLoadingDetails = false
										}
									},
								) {
									Column {
										NetworkCoverImage(rel.coverUrl, rel.title, DesktopParserBridge.refererForSource(source), Modifier.fillMaxWidth().height(132.dp))
										Text(rel.title, fontSize = 10.5.sp, color = YoMiTsuColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(6.dp))
									}
								}
							}
						}
					}
				}
			}
		}
	}
}

@Composable
private fun DesktopReaderView(
	state: DesktopAppState,
	source: ParserMangaSource,
	chapter: MangaChapter,
	onToggleFullscreen: () -> Unit,
) {
	val accent = Color(state.activeWorld.accentHex)
	val isManhuarm = source.name.contains("MANHUARM", ignoreCase = true)
	var showManhuarmGear by remember { mutableStateOf(false) }
	val manhuarmStyle by io.github.yomitsuapp.desktop.parsers.DesktopManhuarmStylePrefs.style.collectAsState()
	val page = state.readerPages.getOrNull(state.readerPageIndex)
	val isVideo = state.activeWorld.isVideoWorld
	var novelFontSize by remember { mutableIntStateOf(16) }
	val resolvedUrl by produceState<String?>(initialValue = null, page?.id) {
		value = if (page == null || isVideo) null else DesktopParserBridge.resolvePageUrl(source, page).getOrNull()
	}
	val isNovelHtml = resolvedUrl?.startsWith("data:text/html") == true
	val novelParagraphs = remember(resolvedUrl) {
		if (!isNovelHtml || resolvedUrl == null) emptyList()
		else runCatching {
			val b64 = resolvedUrl!!.substringAfter("base64,", "")
			val html = String(Base64.getDecoder().decode(b64), Charsets.UTF_8)
			val doc = Jsoup.parseBodyFragment(html)
			doc.select("p, h1, h2, h3, li").mapNotNull { it.text().trim().takeIf { t -> t.isNotEmpty() } }
				.ifEmpty { doc.body().text().split(Regex("\\n+")).map { it.trim() }.filter { it.isNotEmpty() } }
		}.getOrDefault(emptyList())
	}

	// Preload next 2 comic pages off the UI thread
	LaunchedEffect(state.readerPageIndex, state.readerPages, isVideo, isNovelHtml) {
		if (!isVideo && !isNovelHtml && state.readerPages.isNotEmpty()) {
			val upcoming = state.readerPages.drop(state.readerPageIndex + 1).take(2)
			if (upcoming.isNotEmpty()) {
				DesktopParserBridge.prefetchPages(source, upcoming)
			}
		}
	}

	Column(modifier = Modifier.fillMaxSize().background(if (isNovelHtml) Color(0xFF0E0D15) else Color.Black)) {
		if (!state.isFullscreen) {
			Row(
				modifier = Modifier.fillMaxWidth().background(YoMiTsuColors.Midnight.copy(alpha = 0.92f)).padding(horizontal = 12.dp, vertical = 8.dp),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				IconButton(onClick = { state.activeChapter = null }) { Icon(DesktopIcons.Back, "Close", tint = YoMiTsuColors.TextPrimary) }
				Text(
					chapter.title?.ifBlank { null } ?: "Chapter ${chapter.numberString() ?: "?"}",
					fontWeight = FontWeight.Bold,
					color = YoMiTsuColors.TextPrimary,
					modifier = Modifier.weight(1f),
					maxLines = 1,
				)
				if (isNovelHtml) {
					OutlinedButton(onClick = { novelFontSize = (novelFontSize - 2).coerceAtLeast(12) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
						Text("A-", color = YoMiTsuColors.TextPrimary, fontSize = 11.sp)
					}
					OutlinedButton(onClick = { novelFontSize = (novelFontSize + 2).coerceAtMost(28) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
						Text("A+", color = YoMiTsuColors.TextPrimary, fontSize = 11.sp)
					}
				} else if (!isVideo) {
					if (isManhuarm) {
						OutlinedButton(
							onClick = { showManhuarmGear = !showManhuarmGear },
							contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
						) {
							Text("⚙ Style", color = accent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
						}
					}
					Text(
						if (state.readerPages.isEmpty()) "0 / 0" else "${state.readerPageIndex + 1} / ${state.readerPages.size}",
						fontSize = 12.sp,
						color = accent,
						fontWeight = FontWeight.Bold,
					)
				}
				Text(if (isVideo) "Select Server • Esc Back" else "←/→ Space • F Fullscreen • Esc", fontSize = 11.sp, color = YoMiTsuColors.TextMuted)
				IconButton(onClick = onToggleFullscreen) { Icon(DesktopIcons.Fullscreen, "Fullscreen", tint = YoMiTsuColors.TextPrimary) }
			}
		}

		Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
			when {
				state.isLoadingPages -> CircularProgressIndicator(color = accent)
				state.readerError != null -> Text(state.readerError!!, color = YoMiTsuColors.Sakura)
				isVideo -> {
					val streams = state.readerPages.filterNot { it.url.startsWith("dl:") }
					val downloads = state.readerPages.filter { it.url.startsWith("dl:") }
					val safeServerIdx = state.selectedVideoServerIndex.coerceIn(0, (streams.size - 1).coerceAtLeast(0))
					val selectedStream = streams.getOrNull(safeServerIdx)
					var serverMenuOpen by remember { mutableStateOf(false) }
					LazyColumn(
						contentPadding = PaddingValues(20.dp),
						verticalArrangement = Arrangement.spacedBy(10.dp),
						modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
					) {
						item {
							Row(
								modifier = Modifier.fillMaxWidth(),
								verticalAlignment = Alignment.CenterVertically,
								horizontalArrangement = Arrangement.spacedBy(10.dp),
							) {
								Text("Streaming Servers (${streams.size})", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = accent)
								Spacer(Modifier.weight(1f))
								if (streams.isNotEmpty() && selectedStream != null) {
									Box {
										OutlinedButton(
											onClick = { serverMenuOpen = true },
											border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
											shape = RoundedCornerShape(10.dp),
											contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
										) {
											Text(
												text = formatDesktopServerLabel(selectedStream, safeServerIdx),
												fontSize = 12.sp,
												color = YoMiTsuColors.TextPrimary,
												maxLines = 1,
												overflow = TextOverflow.Ellipsis,
											)
											Text(" ▾", fontSize = 12.sp, color = accent)
										}
										DropdownMenu(
											expanded = serverMenuOpen,
											onDismissRequest = { serverMenuOpen = false },
											containerColor = Color(0xFF171426),
										) {
											DropdownMenuItem(
												text = { Text("Select Video Server", color = YoMiTsuColors.TextMuted, fontSize = 11.5.sp) },
												onClick = { serverMenuOpen = false },
												enabled = false,
											)
											streams.forEachIndexed { idx, srv ->
												val lbl = formatDesktopServerLabel(srv, idx)
												DropdownMenuItem(
													text = {
														Text(
															text = lbl,
															color = if (idx == safeServerIdx) accent else YoMiTsuColors.TextPrimary,
															fontWeight = if (idx == safeServerIdx) FontWeight.Bold else FontWeight.Normal,
															fontSize = 12.5.sp,
														)
													},
													onClick = {
														state.selectedVideoServerIndex = idx
														serverMenuOpen = false
														openWithVideoPlayer(srv.url, DesktopParserBridge.refererForSource(source))
													},
												)
											}
										}
									}
									Button(
										onClick = { openWithVideoPlayer(selectedStream.url, DesktopParserBridge.refererForSource(source)) },
										colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = YoMiTsuColors.Obsidian),
										shape = RoundedCornerShape(10.dp),
										contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
									) {
										Text("Play", fontSize = 12.sp, fontWeight = FontWeight.Bold)
									}
								}
							}
						}
						items(streams.size, key = { streams[it].id }, contentType = { "stream_server" }) { idx ->
							val srv = streams[idx]
							val isSelected = idx == safeServerIdx
							Surface(
								shape = RoundedCornerShape(12.dp),
								color = if (isSelected) accent.copy(alpha = 0.14f) else YoMiTsuColors.Card,
								border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) accent else YoMiTsuColors.Border),
								modifier = Modifier.fillMaxWidth().clickable {
									state.selectedVideoServerIndex = idx
									openWithVideoPlayer(srv.url, DesktopParserBridge.refererForSource(source))
								},
							) {
								Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
									Icon(DesktopIcons.Play, "Play", tint = accent, modifier = Modifier.size(18.dp))
									Column(Modifier.weight(1f)) {
										Text(formatDesktopServerLabel(srv, idx), fontWeight = FontWeight.SemiBold, color = YoMiTsuColors.TextPrimary, fontSize = 13.sp)
										Text(srv.url, fontSize = 10.5.sp, color = YoMiTsuColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
									}
									Text("Watch →", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
								}
							}
						}
						if (downloads.isNotEmpty()) {
							item {
								Spacer(Modifier.height(10.dp))
								Text("Downloads (${downloads.size})", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = YoMiTsuColors.Emerald)
							}
							items(downloads, key = { it.id }, contentType = { "download_link" }) { dl ->
								val cleanUrl = dl.url.removePrefix("dl:")
								Surface(
									shape = RoundedCornerShape(12.dp),
									color = YoMiTsuColors.Card,
									border = BorderStroke(1.dp, YoMiTsuColors.Emerald.copy(alpha = 0.4f)),
									modifier = Modifier.fillMaxWidth().clickable { openExternalUrl(cleanUrl) },
								) {
									Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
										Text(dl.preview?.ifBlank { null } ?: "Download", fontWeight = FontWeight.SemiBold, color = YoMiTsuColors.TextPrimary, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
										Text("Download →", color = YoMiTsuColors.Emerald, fontSize = 12.sp, fontWeight = FontWeight.Bold)
									}
								}
							}
						}
					}
				}
				isNovelHtml -> {
					LazyColumn(
						contentPadding = PaddingValues(horizontal = 48.dp, vertical = 28.dp),
						verticalArrangement = Arrangement.spacedBy(14.dp),
						modifier = Modifier.fillMaxSize().widthIn(max = 820.dp),
					) {
						items(novelParagraphs, contentType = { "paragraph" }) { para ->
							Text(
								text = para,
								fontSize = novelFontSize.sp,
								lineHeight = (novelFontSize * 1.65f).sp,
								color = Color(0xFFEAE6F7),
							)
						}
					}
				}
				resolvedUrl != null -> NetworkCoverImage(
					resolvedUrl,
					"Page ${state.readerPageIndex + 1}",
					remember(source.name) { DesktopParserBridge.refererForSource(source) },
					Modifier.fillMaxSize(),
					ContentScale.Fit,
				)
				else -> Text("No content loaded. Press Esc to return.", color = YoMiTsuColors.TextSecondary)
			}
			if (!isVideo && !isNovelHtml) {
				Row(modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
					OutlinedButton(onClick = { state.prevReaderPage() }, enabled = state.readerPageIndex > 0) {
						Icon(DesktopIcons.Back, "Prev", tint = Color.White, modifier = Modifier.size(16.dp))
						Text(" Prev", color = Color.White)
					}
					Button(
						onClick = { state.nextReaderPage() },
						enabled = state.readerPageIndex < state.readerPages.lastIndex,
						colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = YoMiTsuColors.Obsidian),
					) {
						Text("Next ")
						Icon(DesktopIcons.Next, "Next", modifier = Modifier.size(16.dp))
					}
				}
			}
			// Strictly Manhuarm-only floating gear drawer (never mounted on any other source).
			if (isManhuarm && showManhuarmGear) {
				var fontDropOpen by remember { mutableStateOf(false) }
				val fontOpt = io.github.yomitsuapp.desktop.parsers.DesktopManhuarmStylePrefs.FONTS
					.firstOrNull { it.id == manhuarmStyle.fontId }
					?: io.github.yomitsuapp.desktop.parsers.DesktopManhuarmStylePrefs.FONTS.first()
				Surface(
					shape = RoundedCornerShape(16.dp),
					color = Color(0xF5141221),
					border = BorderStroke(1.dp, Color(0x44C4A7E7)),
					shadowElevation = 18.dp,
					modifier = Modifier
						.align(Alignment.TopEnd)
						.padding(16.dp)
						.width(290.dp)
						.heightIn(max = 560.dp),
				) {
					LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
						item {
							Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
								Text("Manhuarm Reader", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
								Text("Close", color = Color(0xFFC4A7E7), fontSize = 11.5.sp, modifier = Modifier.clickable { showManhuarmGear = false })
							}
						}
						item {
							Text("Page Width • ${manhuarmStyle.pageWidthPercent}%", color = Color(0xFFEDE9FE), fontSize = 11.5.sp)
							Slider(
								value = manhuarmStyle.pageWidthPercent.toFloat(),
								onValueChange = { v -> io.github.yomitsuapp.desktop.parsers.DesktopManhuarmStylePrefs.update { it.copy(pageWidthPercent = v.toInt()) } },
								valueRange = 10f..200f,
							)
						}
						item {
							Text("Button Visibility", color = Color(0xFFEDE9FE), fontSize = 11.5.sp)
							OutlinedButton(
								onClick = {
									val opts = io.github.yomitsuapp.desktop.parsers.DesktopManhuarmStylePrefs.BUTTON_VIS_OPTIONS
									val next = opts[(opts.indexOf(manhuarmStyle.buttonVisibility) + 1) % opts.size]
									io.github.yomitsuapp.desktop.parsers.DesktopManhuarmStylePrefs.update { it.copy(buttonVisibility = next) }
								},
								modifier = Modifier.fillMaxWidth(),
							) { Text(manhuarmStyle.buttonVisibility, color = Color.White, fontSize = 11.5.sp) }
						}
						item {
							Text("Auto Scroll • ${manhuarmStyle.autoScrollSpeedPxPerSec} px/s", color = Color(0xFFEDE9FE), fontSize = 11.5.sp)
							Button(
								onClick = { io.github.yomitsuapp.desktop.parsers.DesktopManhuarmStylePrefs.update { it.copy(autoScrollEnabled = !it.autoScrollEnabled) } },
								modifier = Modifier.fillMaxWidth(),
							) { Text(if (manhuarmStyle.autoScrollEnabled) "On" else "Off", fontSize = 11.5.sp) }
							Slider(
								value = manhuarmStyle.autoScrollSpeedPxPerSec.toFloat(),
								onValueChange = { v -> io.github.yomitsuapp.desktop.parsers.DesktopManhuarmStylePrefs.update { it.copy(autoScrollSpeedPxPerSec = v.toInt()) } },
								valueRange = 10f..200f,
							)
						}
						item {
							Text("Text Size • ${manhuarmStyle.textSizePercent}%", color = Color(0xFFEDE9FE), fontSize = 11.5.sp)
							Slider(
								value = manhuarmStyle.textSizePercent.toFloat(),
								onValueChange = { v -> io.github.yomitsuapp.desktop.parsers.DesktopManhuarmStylePrefs.update { it.copy(textSizePercent = v.toInt()) } },
								valueRange = 50f..200f,
							)
						}
						item {
							Text("Original Style", color = Color(0xFFEDE9FE), fontSize = 11.5.sp)
							Button(
								onClick = { io.github.yomitsuapp.desktop.parsers.DesktopManhuarmStylePrefs.update { it.copy(originalStyleEnabled = !it.originalStyleEnabled) } },
								modifier = Modifier.fillMaxWidth(),
							) { Text(if (manhuarmStyle.originalStyleEnabled) "On" else "Off", fontSize = 11.5.sp) }
						}
						item {
							Text("Font (${io.github.yomitsuapp.desktop.parsers.DesktopManhuarmStylePrefs.FONTS.size})", color = Color(0xFFEDE9FE), fontSize = 11.5.sp)
							Box {
								OutlinedButton(onClick = { fontDropOpen = true }, modifier = Modifier.fillMaxWidth()) {
									Text(fontOpt.displayName, color = Color.White, fontSize = 11.5.sp)
								}
								DropdownMenu(expanded = fontDropOpen, onDismissRequest = { fontDropOpen = false }) {
									io.github.yomitsuapp.desktop.parsers.DesktopManhuarmStylePrefs.FONTS.forEach { opt ->
										DropdownMenuItem(
											text = { Text(opt.displayName) },
											onClick = {
												fontDropOpen = false
												io.github.yomitsuapp.desktop.parsers.DesktopManhuarmStylePrefs.update { it.copy(fontId = opt.id) }
											},
										)
									}
								}
							}
						}
						item {
							Text("Text Color", color = Color(0xFFEDE9FE), fontSize = 11.5.sp)
							Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
								io.github.yomitsuapp.desktop.parsers.DesktopManhuarmStylePrefs.TEXT_COLOR_SWATCHES.forEach { hex ->
									val col = runCatching { Color(java.awt.Color.decode(hex).rgb or (0xFF shl 24)) }.getOrDefault(Color.White)
									val sel = hex.equals(manhuarmStyle.textColorHex, ignoreCase = true)
									Box(
										modifier = Modifier
											.size(22.dp)
											.clip(CircleShape)
											.background(col)
											.border(if (sel) 2.dp else 1.dp, if (sel) Color(0xFF2CE6C8) else Color(0x66FFFFFF), CircleShape)
											.clickable { io.github.yomitsuapp.desktop.parsers.DesktopManhuarmStylePrefs.update { it.copy(textColorHex = hex) } },
									)
								}
							}
						}
						item {
							Text("Outline Color", color = Color(0xFFEDE9FE), fontSize = 11.5.sp)
							Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
								io.github.yomitsuapp.desktop.parsers.DesktopManhuarmStylePrefs.OUTLINE_COLOR_SWATCHES.forEach { hex ->
									val col = runCatching { Color(java.awt.Color.decode(hex).rgb or (0xFF shl 24)) }.getOrDefault(Color.White)
									val sel = hex.equals(manhuarmStyle.outlineColorHex, ignoreCase = true)
									Box(
										modifier = Modifier
											.size(22.dp)
											.clip(CircleShape)
											.background(col)
											.border(if (sel) 2.dp else 1.dp, if (sel) Color(0xFF2CE6C8) else Color(0x66FFFFFF), CircleShape)
											.clickable { io.github.yomitsuapp.desktop.parsers.DesktopManhuarmStylePrefs.update { it.copy(outlineColorHex = hex) } },
									)
								}
							}
						}
						item {
							Text("Case", color = Color(0xFFEDE9FE), fontSize = 11.5.sp)
							OutlinedButton(
								onClick = {
									val opts = io.github.yomitsuapp.desktop.parsers.DesktopManhuarmStylePrefs.CASE_OPTIONS
									val next = opts[(opts.indexOf(manhuarmStyle.textCase) + 1) % opts.size]
									io.github.yomitsuapp.desktop.parsers.DesktopManhuarmStylePrefs.update { it.copy(textCase = next) }
								},
								modifier = Modifier.fillMaxWidth(),
							) { Text(manhuarmStyle.textCase, color = Color.White, fontSize = 11.5.sp) }
						}
					}
				}
			}
		}
	}
}

@Composable
private fun LibraryPanel(state: DesktopAppState) {
	val accent = Color(state.activeWorld.accentHex)
	val filtered = state.library.filter { state.activeWorld == DesktopWorld.MAIN || it.worldId == state.activeWorld.id }
	if (filtered.isEmpty()) {
		Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
			Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
				Icon(DesktopIcons.Library, null, tint = accent, modifier = Modifier.size(34.dp))
				Text("Your ${state.activeWorld.shortLabel} library is empty", fontWeight = FontWeight.Bold, color = YoMiTsuColors.TextPrimary)
				Text("Tap + Library on any series in Explore to bookmark it here.", fontSize = 12.5.sp, color = YoMiTsuColors.TextMuted)
			}
		}
		return
	}
	val overlayTitle = state.prefs.cardTitlePosition == "overlay"
	val gridGap = if (state.prefs.cardGridSpacing == "compact") 2.dp else 10.dp
	LazyVerticalGrid(
		columns = GridCells.Adaptive(minSize = 152.dp),
		contentPadding = PaddingValues(16.dp),
		horizontalArrangement = Arrangement.spacedBy(gridGap),
		verticalArrangement = Arrangement.spacedBy(gridGap),
	) {
		items(filtered, key = { "${it.sourceName}_${it.id}" }) { entry ->
			Surface(
				shape = RoundedCornerShape(12.dp),
				color = YoMiTsuColors.Card,
				border = BorderStroke(1.dp, YoMiTsuColors.Border),
				modifier = Modifier.clickable { openExternalUrl(entry.publicUrl) },
			) {
				if (overlayTitle) {
					Box(modifier = Modifier.fillMaxWidth().aspectRatio(0.72f)) {
						NetworkCoverImage(entry.coverUrl, entry.title, null, Modifier.fillMaxSize())
						Box(
							modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter)
								.background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE60B0E17))))
								.padding(horizontal = 8.dp, vertical = 8.dp),
						) {
							Text(entry.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
						}
					}
				} else {
					Column {
						NetworkCoverImage(entry.coverUrl, entry.title, null, Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)))
						Text(entry.title, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = YoMiTsuColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp))
					}
				}
			}
		}
	}
}

@Composable
private fun DesktopFlameBadge(isFire: Boolean, sizeDp: Int) {
	val resName = if (isFire) "/badges/ic_badge_fire.png" else "/badges/ic_badge_dark_fire.png"
	val bitmap = remember(resName) { loadBadgeBitmapCached(resName) }
	if (bitmap != null) {
		Image(
			bitmap = bitmap,
			contentDescription = if (isFire) "Working source" else "Not working source",
			modifier = Modifier.size(sizeDp.dp),
		)
	} else {
		Box(
			modifier = Modifier
				.size(sizeDp.dp)
				.clip(CircleShape)
				.background(if (isFire) Color(0xFFEA580C) else Color(0xFF374151)),
		)
	}
}

private val badgeBitmapCache = java.util.concurrent.ConcurrentHashMap<String, ImageBitmap>()

private fun loadBadgeBitmapCached(resourcePath: String): ImageBitmap? =
	badgeBitmapCache.getOrPut(resourcePath) {
		val bytes = object {}.javaClass.getResourceAsStream(resourcePath)?.use { it.readBytes() } ?: return null
		runCatching {
			org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap()
		}.getOrNull() ?: return null
	}

@Composable
private fun SourcesPanel(state: DesktopAppState) {
	val regVersion by ConfigurableSourceRegistryLoader.versionFlow.collectAsState()
	val healthMap by io.github.yomitsuapp.desktop.parsers.DesktopSourceHealthStore.statuses.collectAsState()
	val sources = remember(state.activeWorld, state.registryGeneration, regVersion, healthMap, state.prefs.hideNsfwSources) {
		DesktopParserBridge.sourcesForWorld(state.activeWorld, includeNsfw = !state.prefs.hideNsfwSources)
			.sortedBy { io.github.yomitsuapp.desktop.parsers.DesktopSourceHealthStore.sortRank(it.name) }
	}
	val customEntries by state.customWebsiteManager.entries.collectAsState()
	val worldCustom = remember(customEntries, state.activeWorld) {
		val domain = state.activeWorld.mediaDomain
		customEntries.filter { it.worldId == state.activeWorld.id || (domain != null && it.mediaDomain == domain) }
	}
	val accent = Color(state.activeWorld.accentHex)

	Column(modifier = Modifier.fillMaxSize()) {
		if (state.activeWorld != DesktopWorld.TRACKER) {
			Surface(
				shape = RoundedCornerShape(14.dp),
				color = YoMiTsuColors.Card,
				border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
				modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
			) {
				Row(
					modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(12.dp),
				) {
						Column(modifier = Modifier.weight(1f)) {
							Text("${state.activeWorld.title} Sources (${sources.size})", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = YoMiTsuColors.TextPrimary)
							val analyzing = worldCustom.firstOrNull { it.stage == ProfileStage.PROFILING || it.stage == ProfileStage.AI_INFERRING }
							val failed = worldCustom.firstOrNull { it.stage == ProfileStage.FAILED || it.stage == ProfileStage.NEEDS_VERIFICATION }
							when {
								analyzing != null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
									CircularProgressIndicator(Modifier.size(11.dp), strokeWidth = 1.6.dp, color = Color(0xFFF5C542))
									Text("Analyzing ${analyzing.displayName}… ${analyzing.statusText}", fontSize = 11.5.sp, color = Color(0xFFF5C542), maxLines = 1, overflow = TextOverflow.Ellipsis)
								}
								failed != null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
									Text("${failed.displayName}: ${failed.statusText}", fontSize = 11.sp, color = Color(0xFFFF8A9B), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
									Text(
										"Re-scan",
										fontSize = 11.sp,
										fontWeight = FontWeight.Bold,
										color = Color(0xFF2CE6C8),
										modifier = Modifier.clickable { state.customWebsiteManager.reprofile(failed.id) },
									)
									Text(
										"Browser",
										fontSize = 11.sp,
										fontWeight = FontWeight.Bold,
										color = Color(0xFFC4A7E7),
										modifier = Modifier.clickable { openExternalUrl(failed.baseUrl) },
									)
								}
								else -> {
									val activeHint = if (worldCustom.isNotEmpty()) "${worldCustom.size} custom website(s) • ${worldCustom.count { it.stage == ProfileStage.READY }} ready"
										else "Add any website URL to auto-profile and browse inside ${state.activeWorld.shortLabel}."
									Text(activeHint, fontSize = 11.5.sp, color = YoMiTsuColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
								}
							}
						}
					Button(
						onClick = { state.showCustomWebsiteDialog = true },
						colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2CE6C8), contentColor = YoMiTsuColors.Obsidian),
						shape = RoundedCornerShape(10.dp),
						contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
					) {
						Text("+ Add Source", fontSize = 12.sp, fontWeight = FontWeight.Bold)
					}
				}
			}
		}

		LazyVerticalGrid(
			columns = GridCells.Adaptive(minSize = 240.dp),
			contentPadding = PaddingValues(16.dp),
			horizontalArrangement = Arrangement.spacedBy(10.dp),
			verticalArrangement = Arrangement.spacedBy(10.dp),
			modifier = Modifier.weight(1f),
		) {
			items(sources, key = { it.name }) { src ->
				Surface(
					shape = RoundedCornerShape(14.dp),
					color = YoMiTsuColors.Card,
					border = BorderStroke(1.dp, if (src.isBroken) YoMiTsuColors.Sakura.copy(alpha = 0.35f) else YoMiTsuColors.Border),
					modifier = Modifier.clickable {
						state.catalogRequestId++
						state.isLoadingCatalog = false
						state.catalogError = null
						state.catalogItems = emptyList()
						state.catalogLoadedForSource = null
						state.selectedSource = src
						state.activeTab = DesktopTab.EXPLORE
					},
				) {
					Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
						val srcHealth = healthMap[src.name.uppercase()]
						Box(modifier = Modifier.size(38.dp)) {
							Box(
								modifier = Modifier.size(34.dp).align(Alignment.CenterStart).clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.2f)),
								contentAlignment = Alignment.Center,
							) {
								Text(src.title.take(1).uppercase(), fontWeight = FontWeight.Black, color = accent)
							}
							if (srcHealth != null) {
								val isFire = srcHealth == io.github.yomitsuapp.parsers.health.SourceHealthStatus.FIRE
								Box(modifier = Modifier.align(Alignment.TopEnd)) {
									DesktopFlameBadge(isFire = isFire, sizeDp = 18)
								}
							}
						}
						Column(modifier = Modifier.weight(1f)) {
							Text(src.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = YoMiTsuColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
							Text("${src.mediaDomain.title} • ${src.locale.uppercase()}${if (src.isBroken) " • Broken" else ""}", fontSize = 11.sp, color = YoMiTsuColors.TextMuted)
						}
					}
				}
			}
		}
	}
}

@Composable
private fun TrackerHubPanel(state: DesktopAppState) {
	LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
		item {
			Text("YoMiTsu Tracker • 7 Live Services", fontSize = 20.sp, fontWeight = FontWeight.Black, color = YoMiTsuColors.TextPrimary)
			Text("Open any connected tracker platform directly from your desktop workspace.", fontSize = 12.5.sp, color = YoMiTsuColors.TextSecondary)
		}
		items(YOMITSU_TRACKERS) { tracker ->
			val col = Color(tracker.accentHex)
			Surface(
				shape = RoundedCornerShape(16.dp),
				color = YoMiTsuColors.Card,
				border = BorderStroke(1.dp, col.copy(alpha = 0.45f)),
				modifier = Modifier.fillMaxWidth().clickable { openExternalUrl(tracker.url) },
			) {
				Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
					Box(Modifier.size(40.dp).clip(CircleShape).background(col.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
						Text(tracker.name.take(1), color = col, fontWeight = FontWeight.Black, fontSize = 18.sp)
					}
					Column(Modifier.weight(1f)) {
						Text(tracker.name, fontWeight = FontWeight.Bold, color = YoMiTsuColors.TextPrimary)
						Text(tracker.subtitle, fontSize = 12.sp, color = YoMiTsuColors.TextSecondary)
					}
					Text("Open →", color = col, fontWeight = FontWeight.Bold, fontSize = 12.sp)
				}
			}
		}
	}
}

@Composable
private fun SettingsStudioPanel(state: DesktopAppState) {
	val scope = rememberCoroutineScope()
	val accent = Color(state.activeWorld.accentHex)
	val splash = state.prefs.splash

	LazyColumn(
		contentPadding = PaddingValues(16.dp),
		verticalArrangement = Arrangement.spacedBy(16.dp),
		modifier = Modifier.fillMaxSize(),
	) {
		item {
			Surface(shape = RoundedCornerShape(18.dp), color = YoMiTsuColors.Card, border = BorderStroke(1.dp, YoMiTsuColors.Border)) {
				Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
					Text("Card Appearance (Kotatsu Style)", fontWeight = FontWeight.Bold, color = YoMiTsuColors.TextPrimary)
					Text("Default keeps rounded 12dp covers with titles below (max 2 lines) and spaced grid gaps.", fontSize = 12.sp, color = YoMiTsuColors.TextSecondary)
					Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						val belowSelected = state.prefs.cardTitlePosition != "overlay"
						FilterChip(
							selected = belowSelected,
							onClick = { state.persistPrefs(state.prefs.copy(cardTitlePosition = "below")) },
							label = { Text("Below Cover", fontSize = 12.sp) },
						)
						FilterChip(
							selected = !belowSelected,
							onClick = { state.persistPrefs(state.prefs.copy(cardTitlePosition = "overlay")) },
							label = { Text("Overlaid on Cover", fontSize = 12.sp) },
						)
					}
					Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						val spacedSelected = state.prefs.cardGridSpacing != "compact"
						FilterChip(
							selected = spacedSelected,
							onClick = { state.persistPrefs(state.prefs.copy(cardGridSpacing = "spaced")) },
							label = { Text("Spaced (Kotatsu)", fontSize = 12.sp) },
						)
						FilterChip(
							selected = !spacedSelected,
							onClick = { state.persistPrefs(state.prefs.copy(cardGridSpacing = "compact")) },
							label = { Text("Compact (No Gap)", fontSize = 12.sp) },
						)
					}
					SettingSwitchRow("Enable YoMiTsu AI Assistant", state.prefs.enableAiAssistant, accent) {
						state.persistPrefs(state.prefs.copy(enableAiAssistant = it))
					}
					SettingSwitchRow("Hide 18+ / NSFW Sources", state.prefs.hideNsfwSources, accent) { hidden ->
						state.persistPrefs(state.prefs.copy(hideNsfwSources = hidden))
						state.catalogLoadedForSource = null
						val allowed = DesktopParserBridge.sourcesForWorld(state.activeWorld, includeNsfw = !hidden)
						if (state.selectedSource != null && allowed.none { it.name == state.selectedSource?.name }) {
							state.selectedSource = allowed.firstOrNull { !it.isBroken } ?: allowed.firstOrNull()
						}
					}
				}
			}
		}

		// Source Repositories (JSON API)
		item {
			var repoUrls by remember(state.registryGeneration) { mutableStateOf(state.registrySyncManager.loadRepositoryUrls()) }
			var newRepoUrl by remember { mutableStateOf("") }
			var jsonFilePath by remember { mutableStateOf("") }
			var pasteJsonText by remember { mutableStateOf("") }
			var repoMessage by remember { mutableStateOf(state.registryStatusText) }
			var syncing by remember { mutableStateOf(false) }

			Surface(shape = RoundedCornerShape(18.dp), color = YoMiTsuColors.Card, border = BorderStroke(1.dp, YoMiTsuColors.Border)) {
				Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
					Text("Source Repositories (JSON API)", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = YoMiTsuColors.TextPrimary)
					Text("Optional remote JSON manifests & local .json imports merged cleanly alongside built-in sources.", fontSize = 12.sp, color = YoMiTsuColors.TextSecondary)
					repoUrls.forEach { url ->
						Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
							Text(url, fontSize = 11.5.sp, color = YoMiTsuColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
							OutlinedButton(
								onClick = {
									state.registrySyncManager.removeRepositoryUrl(url)
									repoUrls = state.registrySyncManager.loadRepositoryUrls()
									state.registryGeneration++
									repoMessage = "Removed $url"
								},
								contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
							) { Text("Remove", fontSize = 11.sp, color = YoMiTsuColors.Sakura) }
						}
					}
					Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
						OutlinedTextField(
							value = newRepoUrl,
							onValueChange = { newRepoUrl = it },
							label = { Text("https://.../sources.json", fontSize = 11.5.sp) },
							singleLine = true,
							modifier = Modifier.weight(1f),
						)
						Button(
							onClick = {
								if (state.registrySyncManager.addRepositoryUrl(newRepoUrl)) {
									repoUrls = state.registrySyncManager.loadRepositoryUrls()
									newRepoUrl = ""
									repoMessage = "Added repository URL."
								} else {
									repoMessage = "Enter a valid http(s) URL."
								}
							},
							colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = YoMiTsuColors.Obsidian),
						) { Text("Add", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
						OutlinedButton(
							enabled = !syncing,
							onClick = {
								syncing = true
								scope.launch {
									val before = ConfigurableSourceRegistryLoader.version
									val results = state.registrySyncManager.syncAllNow()
									syncing = false
									if (ConfigurableSourceRegistryLoader.version != before) state.registryGeneration++
									repoMessage = results.joinToString(" • ") { it.message }.ifBlank { "No repositories configured." }
									state.registryStatusText = repoMessage
								}
							},
						) { Text(if (syncing) "Syncing..." else "Sync Now", fontSize = 12.sp, color = accent) }
					}
					Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
						OutlinedTextField(
							value = jsonFilePath,
							onValueChange = { jsonFilePath = it },
							label = { Text("Local .json path (optional)", fontSize = 11.5.sp) },
							singleLine = true,
							modifier = Modifier.weight(1f),
						)
						OutlinedButton(onClick = {
							val f = File(jsonFilePath.trim())
							if (!f.exists() || !f.isFile) {
								repoMessage = "File not found: ${f.path}"
							} else {
								val status = state.registrySyncManager.importLocalManifestJson(f.readText(Charsets.UTF_8))
								repoMessage = status.message
								if (status.ok) state.registryGeneration++
							}
						}) { Text("Import .json", fontSize = 12.sp, color = YoMiTsuColors.TextPrimary) }
					}
					OutlinedTextField(
						value = pasteJsonText,
						onValueChange = { pasteJsonText = it },
						label = { Text("Paste manifest JSON", fontSize = 11.5.sp) },
						maxLines = 3,
						modifier = Modifier.fillMaxWidth(),
					)
					Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						OutlinedButton(
							enabled = pasteJsonText.isNotBlank(),
							onClick = {
								val status = state.registrySyncManager.importLocalManifestJson(pasteJsonText)
								repoMessage = status.message
								if (status.ok) {
									pasteJsonText = ""
									state.registryGeneration++
								}
							},
						) { Text("Import Pasted JSON", fontSize = 12.sp, color = YoMiTsuColors.TextPrimary) }
					}
					repoMessage?.let { Text(it, fontSize = 11.5.sp, color = YoMiTsuColors.Emerald) }
				}
			}
		}

		item {
			Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
				Column {
					Text("Splash Screen Studio", fontSize = 20.sp, fontWeight = FontWeight.Black, color = YoMiTsuColors.TextPrimary)
					Text("15 animated 3D/4D cyber-cat launch presets synced across Desktop & Android", fontSize = 12.5.sp, color = YoMiTsuColors.TextSecondary)
				}
				Button(
					onClick = { state.showSplash = true },
					colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = YoMiTsuColors.Obsidian),
				) { Text("Preview Now", fontWeight = FontWeight.Bold) }
			}
		}

		item {
			Surface(shape = RoundedCornerShape(18.dp), color = YoMiTsuColors.Card, border = BorderStroke(1.dp, YoMiTsuColors.Border)) {
				Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
					Text("Duration: ${splash.durationSeconds}s", fontWeight = FontWeight.SemiBold, color = YoMiTsuColors.TextPrimary)
					Slider(
						value = splash.durationSeconds.toFloat(),
						onValueChange = { state.persistPrefs(state.prefs.copy(splash = splash.copy(durationSeconds = it.toInt().coerceIn(6, 10)))) },
						valueRange = 6f..10f,
						steps = 3,
						colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
					)
					SettingSwitchRow("Play splash on launch", splash.playOnLaunch, accent) {
						state.persistPrefs(state.prefs.copy(splash = splash.copy(playOnLaunch = it)))
					}
					SettingSwitchRow("Ambient particles", splash.showParticles, accent) {
						state.persistPrefs(state.prefs.copy(splash = splash.copy(showParticles = it)))
					}
					SettingSwitchRow("Purple cosmic glow", splash.showPurpleGlow, accent) {
						state.persistPrefs(state.prefs.copy(splash = splash.copy(showPurpleGlow = it)))
					}
					SettingSwitchRow("Kinetic YoMiTsu title & captions", splash.showTitleTagline, accent) {
						state.persistPrefs(state.prefs.copy(splash = splash.copy(showTitleTagline = it)))
					}
					SettingSwitchRow("Reduce motion", splash.reduceMotion, accent) {
						state.persistPrefs(state.prefs.copy(splash = splash.copy(reduceMotion = it)))
					}
				}
			}
		}

		item {
			Text("Choose 3D Cyber-Cat Preset", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = YoMiTsuColors.TextPrimary)
		}

		item {
			Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
				DesktopSplashCatalog.presets.chunked(3).forEach { rowPresets ->
					Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
						rowPresets.forEach { preset ->
							val selected = splash.presetId == preset.id
							val locked = preset.id in SPONSOR_EXCLUSIVE_SPLASH_IDS && !state.prefs.sponsorVerified
							Surface(
								shape = RoundedCornerShape(14.dp),
								color = YoMiTsuColors.Card,
								border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Color(preset.accentHex) else YoMiTsuColors.Border),
								modifier = Modifier.weight(1f).clickable {
									if (locked) {
										openExternalUrl(YOMITSU_SPONSORS_URL)
									} else {
										state.persistPrefs(state.prefs.copy(splash = splash.copy(presetId = preset.id)))
									}
								},
							) {
								Column {
									Box(modifier = Modifier.fillMaxWidth().height(124.dp)) {
										DesktopCyberCatMiniPreview(preset, Modifier.fillMaxSize())
										if (selected) {
											Box(
												Modifier.align(Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(8.dp)).background(Color(preset.accentHex)).padding(horizontal = 6.dp, vertical = 2.dp),
											) {
												Text("ACTIVE", fontSize = 9.sp, fontWeight = FontWeight.Black, color = Color.Black)
											}
										} else if (locked) {
											Box(
												Modifier.align(Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(8.dp)).background(YoMiTsuColors.Gold).padding(horizontal = 6.dp, vertical = 2.dp),
											) {
												Text("SPONSOR", fontSize = 9.sp, fontWeight = FontWeight.Black, color = Color.Black)
											}
										}
									}
									Column(Modifier.padding(9.dp)) {
										Text(preset.title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = YoMiTsuColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
										Text(preset.ambientMode, fontSize = 10.sp, color = YoMiTsuColors.TextMuted)
									}
								}
							}
						}
						repeat(3 - rowPresets.size) { Spacer(Modifier.weight(1f)) }
					}
				}
			}
		}

		// Sponsor Hub
		item {
			Surface(shape = RoundedCornerShape(18.dp), color = YoMiTsuColors.Card, border = BorderStroke(1.dp, YoMiTsuColors.Sakura.copy(alpha = 0.45f))) {
				Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
					Text("Support & GitHub Sponsors", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = YoMiTsuColors.TextPrimary)
					Text("Verify your public GitHub username token-free via sponsors.json to unlock Sponsor-Exclusive 3D Cyber-Cat presets.", fontSize = 12.sp, color = YoMiTsuColors.TextSecondary)
					Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
						OutlinedTextField(
							value = state.sponsorInput,
							onValueChange = { state.sponsorInput = it },
							label = { Text("GitHub username", fontSize = 11.5.sp) },
							singleLine = true,
							modifier = Modifier.weight(1f),
						)
						Button(
							onClick = {
								scope.launch {
									val res = DesktopParserBridge.verifyPublicSponsor(state.sponsorInput)
									res.onSuccess { tier ->
										if (tier != null) {
											state.persistPrefs(state.prefs.copy(sponsorUsername = state.sponsorInput.trim(), sponsorVerified = true, sponsorTier = tier))
											state.sponsorMessage = "Verified sponsor ($tier)!"
										} else {
											state.sponsorMessage = "Not found in public sponsors.json yet."
										}
									}.onFailure { state.sponsorMessage = "Verification failed: ${it.message}" }
								}
							},
							colors = ButtonDefaults.buttonColors(containerColor = YoMiTsuColors.Sakura, contentColor = YoMiTsuColors.Obsidian),
						) { Text("Verify", fontWeight = FontWeight.Bold) }
					}
					state.sponsorMessage?.let { Text(it, fontSize = 12.sp, color = YoMiTsuColors.Emerald) }
					Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						Button(onClick = { openExternalUrl(YOMITSU_SPONSORS_URL) }, colors = ButtonDefaults.buttonColors(containerColor = YoMiTsuColors.Sakura, contentColor = YoMiTsuColors.Obsidian)) {
							Text("Become a Sponsor", fontWeight = FontWeight.Bold, fontSize = 12.sp)
						}
						OutlinedButton(onClick = { openExternalUrl(YOMITSU_TELEGRAM_URL) }) {
							Text("Join Telegram", color = YoMiTsuColors.TelegramBlue, fontSize = 12.sp)
						}
					}
				}
			}
		}

		// Cross-Device Portable Backup & WebDAV Sync
		item {
			var webDavUrl by remember { mutableStateOf(state.prefs.webDavUrl) }
			var webDavUser by remember { mutableStateOf(state.prefs.webDavUser) }
			var webDavPass by remember { mutableStateOf("") }
			var syncMessage by remember { mutableStateOf<String?>(null) }

			Surface(shape = RoundedCornerShape(18.dp), color = YoMiTsuColors.Card, border = BorderStroke(1.dp, YoMiTsuColors.Border)) {
				Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
					Text("Cross-Device Portable Backup & WebDAV Sync", fontWeight = FontWeight.Bold, color = YoMiTsuColors.TextPrimary)
					Text("Compatible with Android, Desktop & iPadOS/iOS (yomitsu-portable-backup-v1, latest timestamp wins).", fontSize = 12.sp, color = YoMiTsuColors.TextSecondary)
					Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						Button(onClick = {
							val outFile = DesktopPortableSync.exportZip(state.library.toList(), state.history.toList(), state.prefs)
							syncMessage = "Exported ${outFile.name} to ${outFile.parent}"
						}, colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = YoMiTsuColors.Obsidian)) {
							Text("Export Backup (.zip)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
						}
						OutlinedButton(onClick = {
							val latest = DesktopPortableSync.backupsDir.listFiles { f -> f.extension == "zip" || f.extension == "json" }
								?.maxByOrNull { it.lastModified() }
							if (latest == null) {
								syncMessage = "No backup found in ${DesktopPortableSync.backupsDir.absolutePath}"
							} else {
								runCatching { DesktopPortableSync.importFile(latest) }.onSuccess { imported ->
									val local = PortableBackupBundle(
										favorites = state.library.toList(),
										history = state.history.toList(),
										splashPresetId = state.prefs.splash.presetId,
										reduceMotion = state.prefs.splash.reduceMotion,
									)
									val merged = DesktopPortableSync.merge(local, imported)
									state.library.clear(); state.library.addAll(merged.favorites)
									state.history.clear(); state.history.addAll(merged.history)
									syncMessage = "Merged ${latest.name} (${merged.favorites.size} library, ${merged.history.size} history)"
								}.onFailure { syncMessage = "Import failed: ${it.message}" }
							}
						}) { Text("Import / Merge Latest", color = YoMiTsuColors.TextPrimary, fontSize = 12.sp) }
					}
					OutlinedTextField(
						value = webDavUrl,
						onValueChange = { webDavUrl = it },
						label = { Text("WebDAV Server URL (optional)", fontSize = 12.sp) },
						singleLine = true,
						modifier = Modifier.fillMaxWidth(),
						colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent, unfocusedBorderColor = YoMiTsuColors.Border, focusedTextColor = YoMiTsuColors.TextPrimary, unfocusedTextColor = YoMiTsuColors.TextPrimary),
					)
					Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						OutlinedTextField(value = webDavUser, onValueChange = { webDavUser = it }, label = { Text("Username", fontSize = 12.sp) }, singleLine = true, modifier = Modifier.weight(1f), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent, unfocusedBorderColor = YoMiTsuColors.Border, focusedTextColor = YoMiTsuColors.TextPrimary, unfocusedTextColor = YoMiTsuColors.TextPrimary))
						OutlinedTextField(value = webDavPass, onValueChange = { webDavPass = it }, label = { Text("Password", fontSize = 12.sp) }, singleLine = true, modifier = Modifier.weight(1f), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent, unfocusedBorderColor = YoMiTsuColors.Border, focusedTextColor = YoMiTsuColors.TextPrimary, unfocusedTextColor = YoMiTsuColors.TextPrimary))
					}
					Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						OutlinedButton(onClick = {
							state.persistPrefs(state.prefs.copy(webDavUrl = webDavUrl.trim(), webDavUser = webDavUser.trim()))
							syncMessage = "Saved WebDAV endpoint locally"
						}) { Text("Save WebDAV", color = YoMiTsuColors.TextSecondary, fontSize = 12.sp) }
						Button(onClick = {
							state.persistPrefs(state.prefs.copy(webDavUrl = webDavUrl.trim(), webDavUser = webDavUser.trim()))
							scope.launch {
								syncMessage = "Syncing with WebDAV..."
								val local = PortableBackupBundle(
									favorites = state.library.toList(),
									history = state.history.toList(),
									splashPresetId = state.prefs.splash.presetId,
									reduceMotion = state.prefs.splash.reduceMotion,
									prefsUpdatedAtMs = System.currentTimeMillis(),
								)
								val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
									DesktopPortableSync.syncWithWebDav(DesktopWebDavConfig(webDavUrl, webDavUser, webDavPass), local)
								}
								res.onSuccess { merged ->
									state.library.clear(); state.library.addAll(merged.favorites)
									state.history.clear(); state.history.addAll(merged.history)
									syncMessage = "WebDAV synced (${merged.favorites.size} library, ${merged.history.size} history)"
								}.onFailure { syncMessage = "Sync failed: ${it.message}" }
							}
						}, colors = ButtonDefaults.buttonColors(containerColor = YoMiTsuColors.Emerald, contentColor = YoMiTsuColors.Obsidian)) {
							Text("Sync WebDAV", fontWeight = FontWeight.Bold, fontSize = 12.sp)
						}
					}
					syncMessage?.let { Text(it, fontSize = 12.sp, color = YoMiTsuColors.Emerald) }
				}
			}
		}

		// About & Updates
		item {
			Surface(shape = RoundedCornerShape(18.dp), color = YoMiTsuColors.Card, border = BorderStroke(1.dp, YoMiTsuColors.Border)) {
				Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
					Text("About YoMiTsu Desktop v$YOMITSU_VERSION", fontWeight = FontWeight.Bold, color = YoMiTsuColors.TextPrimary)
					Text("${DesktopParserBridge.allSources.size} JVM sources loaded • ${state.updateStatusText}", fontSize = 12.sp, color = YoMiTsuColors.TextSecondary)
					Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						OutlinedButton(onClick = {
							scope.launch {
								state.updateStatusText = "Checking GitHub Releases..."
								DesktopParserBridge.checkLatestRelease()
									.onSuccess { (tag, _) -> state.updateStatusText = "Latest release: $tag" }
									.onFailure { state.updateStatusText = "Check failed (${it.message})" }
							}
						}) { Text("Check Updates", color = accent, fontSize = 12.sp) }
						OutlinedButton(onClick = { openExternalUrl(YOMITSU_REPO_URL) }) { Text("GitHub Repo", color = YoMiTsuColors.TextSecondary, fontSize = 12.sp) }
						OutlinedButton(onClick = { openExternalUrl(YOMITSU_WEBSITE_URL) }) { Text("Website", color = YoMiTsuColors.TextSecondary, fontSize = 12.sp) }
					}
				}
			}
		}
	}
}

@Composable
private fun PortalSwitcherOverlay(
	state: DesktopAppState,
	worldCounts: Map<DesktopWorld, Int>,
	onDismiss: () -> Unit,
) {
	Box(
		modifier = Modifier
			.fillMaxSize()
			.background(YoMiTsuColors.Obsidian.copy(alpha = 0.94f))
			.clickable(onClick = onDismiss)
			.padding(28.dp),
	) {
		Column(
			modifier = Modifier.fillMaxSize().widthIn(max = 1080.dp).align(Alignment.Center),
			verticalArrangement = Arrangement.spacedBy(18.dp),
		) {
			Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
				Column {
					Text("YOMITSU MULTIVERSE PORTAL", fontSize = 11.sp, fontWeight = FontWeight.Black, color = YoMiTsuColors.Secondary, letterSpacing = 1.6.sp)
					Text("Choose Your Isolated World", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color.White)
				}
				IconButton(onClick = onDismiss) { Icon(DesktopIcons.Close, "Close", tint = Color.White) }
			}
			LazyVerticalGrid(
				columns = GridCells.Adaptive(minSize = 220.dp),
				horizontalArrangement = Arrangement.spacedBy(14.dp),
				verticalArrangement = Arrangement.spacedBy(14.dp),
			) {
				items(DesktopWorld.entries, key = { it.id }) { world ->
					val wColor = Color(world.accentHex)
					val portal = remember(world.portalResource) { world.portalResource?.let { DesktopResourceImages.load(it) } }
					val avatar = remember(world.avatarResource) { DesktopResourceImages.load(world.avatarResource) }
					Surface(
						shape = RoundedCornerShape(20.dp),
						color = YoMiTsuColors.Card,
						border = BorderStroke(if (state.activeWorld == world) 2.dp else 1.dp, wColor.copy(alpha = if (state.activeWorld == world) 0.95f else 0.45f)),
						modifier = Modifier.height(210.dp).clickable { state.switchWorld(world) },
					) {
						Box(Modifier.fillMaxSize()) {
							if (portal != null) {
								Image(portal, world.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
							} else {
								Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(world.bgTopHex), wColor.copy(alpha = 0.25f)))))
							}
							Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, YoMiTsuColors.Obsidian.copy(alpha = 0.92f)))))
							Column(Modifier.align(Alignment.BottomStart).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
								Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
									if (avatar != null) Image(avatar, null, Modifier.size(28.dp).clip(CircleShape), contentScale = ContentScale.Crop)
									Text(world.title, fontWeight = FontWeight.Black, fontSize = 15.sp, color = Color.White, maxLines = 1)
								}
								Text(world.badge, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = wColor)
								Text(
									if (world == DesktopWorld.TRACKER) "MAL • AniList • Kitsu • ComicK • +3" else "${sourceCountLabel(worldCounts[world] ?: 0)} isolated",
									fontSize = 11.sp,
									color = YoMiTsuColors.TextSecondary,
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
private fun SettingSwitchRow(label: String, checked: Boolean, accent: Color, onCheckedChange: (Boolean) -> Unit) {
	Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
		Text(label, fontSize = 13.sp, color = YoMiTsuColors.TextPrimary)
		Switch(
			checked = checked,
			onCheckedChange = onCheckedChange,
			colors = SwitchDefaults.colors(checkedThumbColor = YoMiTsuColors.Obsidian, checkedTrackColor = accent),
		)
	}
}

@Composable
private fun PillActionButton(icon: ImageVector, label: String, containerColor: Color, contentColor: Color, onClick: () -> Unit) {
	Surface(
		shape = RoundedCornerShape(12.dp),
		color = containerColor,
		border = BorderStroke(1.dp, contentColor.copy(alpha = 0.35f)),
		modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
	) {
		Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
			Icon(icon, label, tint = contentColor, modifier = Modifier.size(16.dp))
			Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = contentColor, maxLines = 1)
		}
	}
}

@Composable
private fun NetworkCoverImage(
	url: String?,
	title: String,
	referer: String?,
	modifier: Modifier = Modifier,
	contentScale: ContentScale = ContentScale.Crop,
) {
	val bitmap by produceState<ImageBitmap?>(initialValue = null, url) {
		if (!url.isNullOrBlank()) {
			val bytes = DesktopParserBridge.fetchImageBytes(url, referer)
			value = bytes?.let { DesktopResourceImages.decodeBytes(it) }
		}
	}
	Box(modifier = modifier.background(YoMiTsuColors.CardElevated), contentAlignment = Alignment.Center) {
		if (bitmap != null) {
			Image(bitmap!!, title, contentScale = contentScale, modifier = Modifier.fillMaxSize())
		} else {
			Text(title.take(2).uppercase(), fontWeight = FontWeight.Black, fontSize = 14.sp, color = YoMiTsuColors.TextMuted)
		}
	}
}

private fun sourceCountLabel(count: Int): String = if (count == 1) "1 source" else "$count sources"

private fun tabIcon(tab: DesktopTab): ImageVector = when (tab) {
	DesktopTab.HOME -> DesktopIcons.History
	DesktopTab.EXPLORE -> DesktopIcons.Explore
	DesktopTab.LIBRARY -> DesktopIcons.Library
	DesktopTab.SOURCES -> DesktopIcons.Sources
	DesktopTab.SETTINGS -> DesktopIcons.Settings
}

@Composable
private fun DesktopTranslationBanner(state: DesktopAppState) {
	val source = state.selectedSource ?: return
	val sample = state.selectedSeries?.title ?: state.catalogItems.firstOrNull()?.title
	val detected = DesktopTranslationRegistry.detectLanguage(
		sourceLocale = source.locale,
		targetLang = state.prefs.preferredTranslateLang,
		sampleText = sample,
	) ?: return
	val scope = rememberCoroutineScope()
	var busy by remember { mutableStateOf(false) }
	var dismissed by remember(source.name) { mutableStateOf(false) }
	if (dismissed) return
	val srcName = TranslateLanguageOption.displayNameFor(detected)
	val tgtOpt = TranslateLanguageOption.fromCode(state.prefs.preferredTranslateLang)

	Surface(
		shape = RoundedCornerShape(12.dp),
		color = Color(0xF0161324),
		border = BorderStroke(1.dp, Color(0x668B5CF6)),
		modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
	) {
		Row(
			modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(8.dp),
		) {
			Text(
				text = when {
					busy -> "Translating $srcName → ${tgtOpt.displayName}..."
					state.bannerTranslated -> "Translated $srcName → ${tgtOpt.displayName}"
					else -> "Translate $srcName to ${tgtOpt.displayName}?"
				},
				color = YoMiTsuColors.TextPrimary,
				fontSize = 12.sp,
				fontWeight = FontWeight.SemiBold,
				modifier = Modifier.weight(1f),
			)
			Button(
				enabled = !busy,
				onClick = {
					if (state.bannerTranslated) {
						state.bannerTranslated = false
						state.translatedTitles = emptyMap()
					} else {
						val inputs = buildList {
							state.selectedSeries?.title?.let(::add)
							state.selectedSeriesDetails?.description?.toString()?.let(::add)
							state.catalogItems.take(40).forEach { add(it.title) }
						}.distinct()
						if (inputs.isNotEmpty()) {
							busy = true
							scope.launch {
								val map = DesktopTranslationRegistry.activeProvider.translateBatch(inputs, detected, tgtOpt.code)
								state.translatedTitles = state.translatedTitles + map
								state.bannerTranslated = true
								busy = false
							}
						}
					}
				},
				colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6), contentColor = Color.White),
				contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
				modifier = Modifier.height(30.dp),
			) { Text(if (state.bannerTranslated) "Original" else "Translate", fontSize = 11.sp) }
			OutlinedButton(
				onClick = { dismissed = true },
				contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
				modifier = Modifier.height(30.dp),
			) { Text("✕", fontSize = 11.sp, color = YoMiTsuColors.TextSecondary) }
		}
	}
}

@Composable
private fun DesktopAiChatOverlay(
	state: DesktopAppState,
	onDismiss: () -> Unit,
) {
	var assistant by remember { mutableStateOf<YoMiTsuAiAssistant?>(null) }
	val scope = rememberCoroutineScope()
	var activeJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
	val history = remember { mutableStateListOf<AiChatMessage>() }
	val display = remember {
		mutableStateListOf(
			Pair(false, "Hi! I'm YoMiTsu AI (zero API keys needed). Tap \"Summarize this page\" or ask anything about what you're viewing."),
		)
	}
	var input by remember { mutableStateOf("") }
	var loading by remember { mutableStateOf(false) }

	LaunchedEffect(Unit) {
		assistant = withContext(Dispatchers.IO) { YoMiTsuAiAssistant() }
	}
	DisposableEffect(Unit) {
		onDispose {
			activeJob?.cancel()
			activeJob = null
		}
	}

	fun dismissCleanly() {
		activeJob?.cancel()
		activeJob = null
		onDismiss()
	}

	suspend fun ensureAssistant(): YoMiTsuAiAssistant =
		assistant ?: withContext(Dispatchers.IO) { YoMiTsuAiAssistant() }.also { assistant = it }

	val ctx = AiScreenContext(
		panelName = state.activeWorld.title,
		screenName = state.activeTab.name,
		seriesTitle = state.selectedSeries?.title,
		altTitle = state.selectedSeries?.altTitles?.firstOrNull(),
		sourceName = state.selectedSource?.title,
		pageUrl = state.selectedSeries?.publicUrl,
		synopsis = state.selectedSeriesDetails?.description?.toString(),
		chapterOrEpisodeTitle = state.activeChapter?.title,
	)

	Box(
		modifier = Modifier
			.fillMaxSize()
			.background(Color.Black.copy(alpha = 0.55f))
			.clickable(onClick = ::dismissCleanly),
		contentAlignment = Alignment.BottomEnd,
	) {
		Surface(
			shape = RoundedCornerShape(18.dp),
			color = Color(0xFF12101E),
			border = BorderStroke(1.dp, Color(state.activeWorld.accentHex).copy(alpha = 0.7f)),
			shadowElevation = 18.dp,
			modifier = Modifier
				.padding(20.dp)
				.width(420.dp)
				.height(500.dp)
				.clickable(enabled = false) {},
		) {
			Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
				Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
					Column {
						Text("YoMiTsu AI", fontWeight = FontWeight.Black, fontSize = 16.sp, color = Color.White)
						Text("${ctx.panelName} • ${ctx.seriesTitle ?: ctx.screenName}", fontSize = 11.sp, color = Color(0xFFC4A7E7), maxLines = 1, overflow = TextOverflow.Ellipsis)
					}
					OutlinedButton(onClick = ::dismissCleanly, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)) {
						Text("Close", fontSize = 11.sp, color = Color(0xFFC4A7E7))
					}
				}
				Button(
					enabled = !loading,
					onClick = {
						display += true to "Summarize this page"
						loading = true
						activeJob?.cancel()
						activeJob = scope.launch {
							val res = withTimeoutOrNull(30_000L) {
								withContext(Dispatchers.IO) { ensureAssistant().summarizePage(ctx) }
							}
							loading = false
							if (res == null) {
								display += false to "YoMiTsu AI timed out after 30s. Please try again."
							} else {
								res.onSuccess {
									display += false to it.text
									history += AiChatMessage("user", "Summarize this page")
									history += AiChatMessage("assistant", it.text)
								}.onFailure {
									display += false to (it.message ?: "Unable to reach YoMiTsu AI right now.")
								}
							}
						}
					},
					colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6).copy(alpha = 0.25f), contentColor = Color(0xFFEDE9FE)),
					contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
				) { Text("✦ Summarize this page", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }

				LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
					items(display) { (isUser, text) ->
						Row(Modifier.fillMaxWidth(), horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start) {
							Surface(
								shape = RoundedCornerShape(12.dp),
								color = if (isUser) Color(0xFF8B5CF6) else Color(0xFF1F1A33),
								modifier = Modifier.widthIn(max = 310.dp),
							) {
								Text(text, color = Color.White, fontSize = 12.5.sp, modifier = Modifier.padding(10.dp))
							}
						}
					}
					if (loading) {
						item {
							Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
								CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFFC4A7E7))
								Text("Thinking...", color = Color(0xFFC4A7E7), fontSize = 11.5.sp)
							}
						}
					}
				}

				Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
					OutlinedTextField(
						value = input,
						onValueChange = { input = it },
						placeholder = { Text("Ask anything...", fontSize = 12.sp) },
						singleLine = true,
						modifier = Modifier.weight(1f),
						colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
					)
					Button(
						enabled = !loading && input.isNotBlank(),
						onClick = {
							val q = input.trim()
							input = ""
							display += true to q
							loading = true
							activeJob?.cancel()
							activeJob = scope.launch {
								val histSnapshot = history.toList()
								val res = withTimeoutOrNull(30_000L) {
									withContext(Dispatchers.IO) { ensureAssistant().chat(ctx, histSnapshot, q) }
								}
								loading = false
								if (res == null) {
									display += false to "YoMiTsu AI timed out after 30s. Please try again."
								} else {
									res.onSuccess {
										display += false to it.text
										history += AiChatMessage("user", q)
										history += AiChatMessage("assistant", it.text)
									}.onFailure {
										display += false to (it.message ?: "Unable to reach YoMiTsu AI right now.")
									}
								}
							}
						},
						colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6), contentColor = Color.White),
					) { Text("Send", fontWeight = FontWeight.Bold) }
				}
			}
		}
	}
}

private val DESKTOP_SERVER_PLACEHOLDERS = setOf(
	"select video server", "select server", "choose server", "choose video server",
	"select player", "choose player", "select mirror", "pick server", "-- select --",
)

/**
 * Preserves the exact website server label verbatim (`Hardsub English Dailymotion AX`, etc.)
 * and falls back to host naming only when the source page provided no usable label.
 */
internal fun formatDesktopServerLabel(page: MangaPage, index: Int): String {
	val cleaned = page.preview?.replace(Regex("\\s+"), " ")?.trim()
	if (!cleaned.isNullOrEmpty() &&
		!cleaned.startsWith("http", ignoreCase = true) &&
		cleaned.lowercase() !in DESKTOP_SERVER_PLACEHOLDERS
	) {
		return cleaned
	}
	val lower = page.url.lowercase()
	return when {
		lower.contains("dailymotion") -> "Dailymotion"
		lower.contains("ok.ru") || lower.contains("odnoklassniki") -> "Ok.ru"
		lower.contains("odysee") -> "Odysee"
		lower.contains("dtube") -> "Dtube"
		lower.contains("rumble") -> "Rumble"
		lower.contains("dood") -> "DoodStream"
		lower.contains("streamtape") -> "StreamTape"
		lower.contains("vidhide") -> "VidHide"
		lower.contains("mixdrop") -> "MixDrop"
		lower.contains("mp4upload") -> "MP4Upload"
		lower.contains("streamwish") -> "StreamWish"
		lower.contains("voe.") -> "VOE"
		else -> page.url.removePrefix("https://").removePrefix("http://")
			.substringBefore('/').removePrefix("www.").substringBefore('.')
			.replaceFirstChar { it.uppercase() }.ifBlank { "Server ${index + 1}" }
	}
}

@Composable
private fun DesktopCustomWebsiteOverlay(
	state: DesktopAppState,
	onDismiss: () -> Unit,
) {
	val entries by state.customWebsiteManager.entries.collectAsState()
	val activeDomain = state.activeWorld.mediaDomain ?: MediaDomain.COMIC
	val worldEntries = entries.filter { it.worldId == state.activeWorld.id || it.mediaDomain == activeDomain }
	var urlInput by remember { mutableStateOf("") }
	var nameInput by remember { mutableStateOf("") }
	var isNsfw by remember { mutableStateOf(false) }
	var errorMsg by remember { mutableStateOf<String?>(null) }
	var editingEntry by remember { mutableStateOf<DesktopCustomWebsiteEntry?>(null) }

	Box(
		modifier = Modifier
			.fillMaxSize()
			.background(Color.Black.copy(alpha = 0.62f))
			.clickable(onClick = onDismiss),
		contentAlignment = Alignment.Center,
	) {
		Surface(
			shape = RoundedCornerShape(20.dp),
			color = Color(0xFF12101E),
			border = BorderStroke(1.2.dp, Color(0xFF2CE6C8).copy(alpha = 0.65f)),
			shadowElevation = 20.dp,
			modifier = Modifier
				.widthIn(min = 420.dp, max = 560.dp)
				.padding(20.dp)
				.clickable(enabled = false) {},
		) {
			Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
				Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
					Column {
						Text("Add Custom Website", fontWeight = FontWeight.Black, fontSize = 18.sp, color = Color.White)
						Text("Auto-bound to ${state.activeWorld.title} (${activeDomain.name})", fontSize = 11.5.sp, color = Color(0xFF2CE6C8))
					}
					OutlinedButton(onClick = onDismiss, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)) {
						Text("Close", fontSize = 11.sp, color = YoMiTsuColors.TextSecondary)
					}
				}
				OutlinedTextField(
					value = urlInput,
					onValueChange = { urlInput = it; errorMsg = null },
					label = { Text("Website URL (required)", fontSize = 12.sp) },
					placeholder = { Text("https://example.com", fontSize = 12.sp) },
					singleLine = true,
					modifier = Modifier.fillMaxWidth(),
				)
				OutlinedTextField(
					value = nameInput,
					onValueChange = { nameInput = it },
					label = { Text("Display Name (optional)", fontSize = 12.sp) },
					singleLine = true,
					modifier = Modifier.fillMaxWidth(),
				)
				SettingSwitchRow("18+ / NSFW content", isNsfw, Color(0xFF2CE6C8)) { isNsfw = it }
				errorMsg?.let { Text(it, color = YoMiTsuColors.Sakura, fontSize = 11.5.sp) }
				Button(
					onClick = {
						val id = state.customWebsiteManager.addAndProfile(
							rawUrl = urlInput,
							mediaDomain = activeDomain,
							worldId = state.activeWorld.id,
							displayName = nameInput.takeIf { it.isNotBlank() },
							isNsfw = isNsfw,
						)
						if (id == null) {
							errorMsg = "Enter a valid http(s) website URL."
						} else {
							onDismiss()
						}
					},
					colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6), contentColor = Color.White),
					modifier = Modifier.fillMaxWidth(),
				) { Text("Analyze & Add Source", fontWeight = FontWeight.Bold) }

				editingEntry?.let { entry ->
					val base = entry.toLegadoRule()
					var cardSel by remember(entry.id) { mutableStateOf(base?.ruleSearch?.itemList.orEmpty()) }
					var tocSel by remember(entry.id) { mutableStateOf(base?.ruleToc?.container.orEmpty()) }
					var contentSel by remember(entry.id) { mutableStateOf(base?.ruleContent?.content.orEmpty()) }
					Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFF1B1730), border = BorderStroke(1.dp, Color(0xFF2CE6C8).copy(alpha = 0.55f))) {
						Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
							Text("Fix Selectors • ${entry.displayName}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2CE6C8))
							OutlinedTextField(value = cardSel, onValueChange = { cardSel = it }, label = { Text("Card selector", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
							OutlinedTextField(value = tocSel, onValueChange = { tocSel = it }, label = { Text("TOC container", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
							OutlinedTextField(value = contentSel, onValueChange = { contentSel = it }, label = { Text("Content selector", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
							Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
								Button(onClick = {
									state.customWebsiteManager.updateSelectors(entry.id, cardSel, tocSel, contentSel)
									editingEntry = null
									state.registryGeneration++
								}) { Text("Save", fontSize = 11.sp) }
								OutlinedButton(onClick = { editingEntry = null }) { Text("Cancel", fontSize = 11.sp) }
							}
						}
					}
				}

				if (worldEntries.isNotEmpty()) {
					LazyColumn(modifier = Modifier.fillMaxWidth().height(200.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
						items(worldEntries, key = { it.id }) { item ->
							val badgeColor = when (item.stage) {
								ProfileStage.READY -> Color(0xFF2ECC71)
								ProfileStage.PROFILING, ProfileStage.AI_INFERRING -> Color(0xFFF5C542)
								ProfileStage.NEEDS_VERIFICATION -> Color(0xFF38BDF8)
								ProfileStage.FAILED -> Color(0xFFFF6B81)
							}
							Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFF1A162D), border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f))) {
								Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
									Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
										Column(Modifier.weight(1f)) {
											Text(item.displayName, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
											Text(item.baseUrl, fontSize = 10.5.sp, color = YoMiTsuColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
										}
										Text(item.stage.name, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = badgeColor)
									}
									Text(item.statusText, fontSize = 11.sp, color = YoMiTsuColors.TextSecondary)
									Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
										OutlinedButton(onClick = { openExternalUrl(item.baseUrl) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) { Text("Browser", fontSize = 10.5.sp) }
										OutlinedButton(onClick = { editingEntry = item }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) { Text("Fix Selectors", fontSize = 10.5.sp) }
										OutlinedButton(onClick = { state.customWebsiteManager.reprofile(item.id) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) { Text("Re-scan", fontSize = 10.5.sp) }
										OutlinedButton(onClick = { state.customWebsiteManager.remove(item.id); state.registryGeneration++ }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) { Text("Remove", fontSize = 10.5.sp, color = YoMiTsuColors.Sakura) }
									}
								}
							}
						}
					}
				}
			}
		}
	}
}
