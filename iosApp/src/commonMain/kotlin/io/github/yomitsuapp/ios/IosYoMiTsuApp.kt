package io.github.yomitsuapp.ios

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.yomitsuapp.parsers.kmp.KmpChapter
import io.github.yomitsuapp.parsers.kmp.KmpHttpBridge
import io.github.yomitsuapp.parsers.kmp.KmpLiveCatalogClient
import io.github.yomitsuapp.parsers.kmp.KmpMediaDomain
import io.github.yomitsuapp.parsers.kmp.KmpSeries
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val Obsidian = Color(0xFF07060E)
private val Midnight = Color(0xFF0D0D12)
private val Card = Color(0xFF181428)
private val Border = Color(0xFF2E264A)
private val Primary = Color(0xFF8B5CF6)
private val Secondary = Color(0xFFC4A7E7)
private val Sakura = Color(0xFFF472B6)
private val Cyan = Color(0xFF38BDF8)
private val TelegramBlue = Color(0xFF2AABEE)
private val TextPrimary = Color(0xFFF5F3FF)
private val TextSecondary = Color(0xFFB5A8D1)
private val TextMuted = Color(0xFF7D7298)

@Composable
fun YoMiTsuIosRoot() {
	var activeWorld by remember { mutableStateOf(IosWorld.MAIN) }
	var activeTab by remember { mutableStateOf(IosTab.HOME) }
	var activePresetId by remember { mutableStateOf(getIosPref("splash_preset", "book_to_phone")) }
	var showSplash by remember { mutableStateOf(true) }
	var showPortal by remember { mutableStateOf(false) }
	var searchQuery by remember { mutableStateOf("") }
	var seriesList by remember { mutableStateOf<List<KmpSeries>>(emptyList()) }
	var isLoading by remember { mutableStateOf(false) }
	var errorMsg by remember { mutableStateOf<String?>(null) }
	var selectedSeries by remember { mutableStateOf<KmpSeries?>(null) }
	var chapters by remember { mutableStateOf<List<KmpChapter>>(emptyList()) }
	val scope = rememberCoroutineScope()
	val accent = Color(activeWorld.accentHex)

	fun loadLiveExplore(world: IosWorld, query: String) {
		scope.launch {
			isLoading = true
			errorMsg = null
			val res = runCatching {
				when (world) {
					IosWorld.COMIC, IosWorld.MAIN -> KmpLiveCatalogClient.fetchMangaDexPopularOrSearch(query)
					IosWorld.ANIME -> KmpLiveCatalogClient.fetchAniListMedia(KmpMediaDomain.ANIME, query)
					IosWorld.DONGHUA -> KmpLiveCatalogClient.fetchAniListMedia(KmpMediaDomain.DONGHUA, query)
					IosWorld.NOVEL, IosWorld.ONE_NOVEL -> KmpLiveCatalogClient.fetchAniListMedia(KmpMediaDomain.NOVEL, query)
					else -> KmpLiveCatalogClient.fetchMangaDexPopularOrSearch(query)
				}
			}
			isLoading = false
			res.onSuccess { seriesList = it }.onFailure { errorMsg = it.message ?: "Network error" }
		}
	}

	LaunchedEffect(activeWorld, activeTab) {
		if (activeTab == IosTab.EXPLORE && seriesList.isEmpty() && !isLoading) {
			loadLiveExplore(activeWorld, searchQuery)
		}
	}

	MaterialTheme(
		colorScheme = darkColorScheme(
			primary = accent,
			background = Obsidian,
			surface = Midnight,
			surfaceVariant = Card,
			onBackground = TextPrimary,
			onSurface = TextPrimary,
		),
	) {
		Box(
			modifier = Modifier
				.fillMaxSize()
				.background(Brush.verticalGradient(listOf(Color(activeWorld.bgTopHex), Obsidian))),
		) {
			BoxWithConstraints(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
				val isCompact = maxWidth < 600.dp
				val isMedium = maxWidth in 600.dp..839.dp
				val isSplit = maxWidth >= 840.dp

				Row(modifier = Modifier.fillMaxSize()) {
					if (isSplit) {
						IosDrawer(activeWorld, activeTab, onWorld = { activeWorld = it; seriesList = emptyList(); selectedSeries = null }, onTab = { activeTab = it }, onPortal = { showPortal = true })
					} else if (isMedium) {
						IosNavRail(activeWorld, activeTab, onTab = { activeTab = it }, onPortal = { showPortal = true })
					}

					Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
						// Adaptive Header
						Row(
							modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(8.dp),
						) {
							val av = remember(activeWorld.avatarAsset) { IosImageDecoder.loadAsset(activeWorld.avatarAsset) }
							Row(
								verticalAlignment = Alignment.CenterVertically,
								horizontalArrangement = Arrangement.spacedBy(7.dp),
								modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Card).border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(14.dp)).clickable { showPortal = true }.padding(horizontal = 10.dp, vertical = 6.dp),
							) {
								if (av != null) Image(av, activeWorld.title, Modifier.size(24.dp).clip(CircleShape), contentScale = ContentScale.Crop)
								Text(if (isCompact) activeWorld.shortLabel else activeWorld.title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
							}
							OutlinedTextField(
								value = searchQuery,
								onValueChange = { searchQuery = it },
								singleLine = true,
								placeholder = { Text("Search ${activeWorld.shortLabel.lowercase()}...", fontSize = 12.sp, color = TextMuted) },
								shape = RoundedCornerShape(16.dp),
								modifier = Modifier.weight(1f).height(48.dp),
							)
							Button(
								onClick = { activeTab = IosTab.EXPLORE; loadLiveExplore(activeWorld, searchQuery) },
								colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Obsidian),
								contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
							) { Text("Go", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
						}

						Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
							AnimatedContent(
								targetState = Pair(activeWorld, activeTab),
								transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) },
								label = "iosWorldTab",
							) { (world, tab) ->
								when {
									world == IosWorld.TRACKER && tab != IosTab.SETTINGS -> IosTrackerView()
									tab == IosTab.HOME -> IosHomeView(world, onSwitchWorld = { activeWorld = it; seriesList = emptyList(); selectedSeries = null }, onExplore = { activeTab = IosTab.EXPLORE }, onPlaySplash = { showSplash = true })
									tab == IosTab.EXPLORE -> IosExploreView(
										world = world,
										items = seriesList,
										isLoading = isLoading,
										errorMsg = errorMsg,
										isSplit = isSplit,
										selected = selectedSeries,
										chapters = chapters,
										onSelect = { s ->
											selectedSeries = s
											chapters = emptyList()
											if (s.sourceName == "MANGADEX") {
												scope.launch {
													runCatching { KmpLiveCatalogClient.fetchMangaDexChapters(s.id) }
														.onSuccess { chapters = it }
												}
											}
										},
										onClearSelection = { selectedSeries = null },
										onRetry = { loadLiveExplore(world, searchQuery) },
									)
									tab == IosTab.SOURCES -> IosSourcesView(world)
									tab == IosTab.SETTINGS -> IosSettingsView(
										activePresetId = activePresetId,
										onSelectPreset = { id ->
											activePresetId = id
											setIosPref("splash_preset", id)
										},
										onPreviewSplash = { showSplash = true },
									)
								}
							}
						}

						if (isCompact) {
							IosBottomBar(activeWorld, activeTab, onTab = { activeTab = it }, onPortal = { showPortal = true })
						}
					}
				}
			}

			if (showPortal) {
				IosPortalOverlay(activeWorld, onSelect = { activeWorld = it; showPortal = false; seriesList = emptyList(); selectedSeries = null }, onClose = { showPortal = false })
			}

			if (showSplash) {
				val preset = IOS_SPLASH_PRESETS.firstOrNull { it.id == activePresetId } ?: IOS_SPLASH_PRESETS.first()
				IosSplashOverlay(preset = preset, onFinished = { showSplash = false })
			}
		}
	}
}

@Composable
private fun IosDrawer(activeWorld: IosWorld, activeTab: IosTab, onWorld: (IosWorld) -> Unit, onTab: (IosTab) -> Unit, onPortal: () -> Unit) {
	val neko = remember { IosImageDecoder.loadAsset("icons/yomitsu_digital_neko.png") }
	Surface(color = Midnight.copy(alpha = 0.96f), modifier = Modifier.width(230.dp).fillMaxHeight(), border = BorderStroke(1.dp, Border)) {
		Column(Modifier.fillMaxSize().padding(14.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.clickable(onClick = onPortal).padding(4.dp)) {
				if (neko != null) Image(neko, "YoMiTsu", Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)), contentScale = ContentScale.Crop)
				Column {
					Text("YoMiTsu", color = TextPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp)
					Text("iPadOS / iOS v$IOS_YOMITSU_VERSION", color = Secondary, fontSize = 10.5.sp)
				}
			}
			Spacer(Modifier.height(6.dp))
			IosTab.entries.forEach { tab ->
				val sel = tab == activeTab
				Row(
					modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(if (sel) Color(activeWorld.accentHex).copy(alpha = 0.2f) else Color.Transparent).clickable { onTab(tab) }.padding(horizontal = 12.dp, vertical = 9.dp),
				) {
					Text(tab.label, color = if (sel) TextPrimary else TextSecondary, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, fontSize = 13.sp)
				}
			}
			HorizontalDivider(color = Border, modifier = Modifier.padding(vertical = 6.dp))
			IosWorld.entries.forEach { w ->
				val sel = w == activeWorld
				val col = Color(w.accentHex)
				Row(
					modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (sel) col.copy(alpha = 0.16f) else Color.Transparent).clickable { onWorld(w) }.padding(horizontal = 10.dp, vertical = 7.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(8.dp),
				) {
					Box(Modifier.size(8.dp).clip(CircleShape).background(col))
					Text(w.shortLabel, color = if (sel) TextPrimary else TextSecondary, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
					if (w != IosWorld.TRACKER) Text(w.sources().size.toString(), color = TextMuted, fontSize = 10.5.sp)
				}
			}
			Spacer(Modifier.weight(1f))
			OutlinedButton(onClick = { openIosExternalUrl(IOS_SPONSORS_URL) }, modifier = Modifier.fillMaxWidth()) { Text("Sponsor YoMiTsu", color = Sakura, fontSize = 11.5.sp) }
			OutlinedButton(onClick = { openIosExternalUrl(IOS_TELEGRAM_URL) }, modifier = Modifier.fillMaxWidth()) { Text("Telegram Community", color = TelegramBlue, fontSize = 11.5.sp) }
		}
	}
}

@Composable
private fun IosNavRail(activeWorld: IosWorld, activeTab: IosTab, onTab: (IosTab) -> Unit, onPortal: () -> Unit) {
	val av = remember(activeWorld.avatarAsset) { IosImageDecoder.loadAsset(activeWorld.avatarAsset) }
	Surface(color = Midnight, modifier = Modifier.width(74.dp).fillMaxHeight(), border = BorderStroke(1.dp, Border)) {
		Column(Modifier.fillMaxSize().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
			Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onPortal)) {
				if (av != null) Image(av, "Worlds", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
			}
			IosTab.entries.forEach { tab ->
				val sel = tab == activeTab
				Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (sel) Color(activeWorld.accentHex).copy(alpha = 0.24f) else Color.Transparent).clickable { onTab(tab) }.padding(horizontal = 8.dp, vertical = 10.dp)) {
					Text(tab.label.take(4), color = if (sel) TextPrimary else TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
				}
			}
		}
	}
}

@Composable
private fun IosBottomBar(activeWorld: IosWorld, activeTab: IosTab, onTab: (IosTab) -> Unit, onPortal: () -> Unit) {
	val accent = Color(activeWorld.accentHex)
	Surface(color = Card.copy(alpha = 0.96f), shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, Border), modifier = Modifier.fillMaxWidth().padding(10.dp)) {
		Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
			listOf(IosTab.HOME, IosTab.EXPLORE).forEach { t ->
				Text(t.label, color = if (t == activeTab) accent else TextSecondary, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.clickable { onTab(t) }.padding(8.dp))
			}
			Box(Modifier.size(38.dp).clip(CircleShape).background(accent.copy(alpha = 0.24f)).border(1.5.dp, accent, CircleShape).clickable(onClick = onPortal), contentAlignment = Alignment.Center) {
				Text("◎", color = accent, fontSize = 18.sp, fontWeight = FontWeight.Black)
			}
			listOf(IosTab.SOURCES, IosTab.SETTINGS).forEach { t ->
				Text(t.label, color = if (t == activeTab) accent else TextSecondary, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.clickable { onTab(t) }.padding(8.dp))
			}
		}
	}
}

@Composable
private fun IosHomeView(world: IosWorld, onSwitchWorld: (IosWorld) -> Unit, onExplore: () -> Unit, onPlaySplash: () -> Unit) {
	val accent = Color(world.accentHex)
	val neko = remember { IosImageDecoder.loadAsset("icons/yomitsu_digital_neko.png") }
	LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
		item {
			Surface(shape = RoundedCornerShape(20.dp), color = Card, border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))) {
				Row(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.22f), Color.Transparent))).padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
					if (neko != null) Image(neko, "Digital Neko", Modifier.size(58.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
					Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
						Text(world.badge, color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
						Text(if (world == IosWorld.MAIN) "YoMiTsu iPhone & iPadOS" else world.title, color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Black)
						Text(world.description, color = TextSecondary, fontSize = 12.sp, maxLines = 2)
						Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
							Button(onClick = onExplore, colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Obsidian)) { Text("Explore Live", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
							OutlinedButton(onClick = onPlaySplash) { Text("3D Splash", color = TextPrimary, fontSize = 11.5.sp) }
						}
					}
				}
			}
		}
		item {
			Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
				IosWorld.entries.filter { it != IosWorld.MAIN }.forEach { w ->
					val portal = remember(w.portalAsset) { w.portalAsset?.let { IosImageDecoder.loadAsset(it) } }
					val wCol = Color(w.accentHex)
					Surface(shape = RoundedCornerShape(16.dp), color = Card, border = BorderStroke(1.dp, wCol.copy(alpha = 0.45f)), modifier = Modifier.width(156.dp).height(196.dp).clickable { onSwitchWorld(w) }) {
						Box(Modifier.fillMaxSize()) {
							if (portal != null) Image(portal, w.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
							Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Obsidian.copy(alpha = 0.94f)))))
							Column(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
								Text(w.shortLabel, color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp)
								Text(if (w == IosWorld.TRACKER) "7 Live Trackers" else iosSourceCountLabel(w.sources().size), color = wCol, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
							}
						}
					}
				}
			}
		}
	}
}

@Composable
private fun IosExploreView(
	world: IosWorld,
	items: List<KmpSeries>,
	isLoading: Boolean,
	errorMsg: String?,
	isSplit: Boolean,
	selected: KmpSeries?,
	chapters: List<KmpChapter>,
	onSelect: (KmpSeries) -> Unit,
	onClearSelection: () -> Unit,
	onRetry: () -> Unit,
) {
	val accent = Color(world.accentHex)
	Row(Modifier.fillMaxSize()) {
		Box(Modifier.weight(if (isSplit && selected != null) 0.56f else 1f).fillMaxHeight()) {
			when {
				isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = accent) }
				errorMsg != null -> Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
					Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
						Text(errorMsg, color = Sakura, fontSize = 12.sp)
						Button(onClick = onRetry, colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Obsidian)) { Text("Retry") }
					}
				}
				else -> LazyVerticalGrid(columns = GridCells.Adaptive(148.dp), contentPadding = PaddingValues(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
					items(items, key = { "${it.sourceName}_${it.id}" }) { s ->
						Surface(shape = RoundedCornerShape(14.dp), color = Card, border = BorderStroke(if (selected?.id == s.id) 2.dp else 1.dp, if (selected?.id == s.id) accent else Border), modifier = Modifier.clickable { onSelect(s) }) {
							Column {
								IosRemoteCover(s.coverUrl, s.title, Modifier.fillMaxWidth().aspectRatio(0.72f))
								Text(s.title, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(8.dp))
							}
						}
					}
				}
			}
		}
		if (isSplit && selected != null) {
			Box(Modifier.width(1.dp).fillMaxHeight().background(Border))
			Column(Modifier.weight(0.44f).fillMaxHeight().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
				Row(verticalAlignment = Alignment.CenterVertically) {
					Text(selected.title, color = TextPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp, modifier = Modifier.weight(1f), maxLines = 2)
					OutlinedButton(onClick = onClearSelection) { Text("Close", fontSize = 11.sp) }
				}
				if (!selected.description.isNullOrBlank()) Text(selected.description!!, color = TextSecondary, fontSize = 12.sp, maxLines = 5, overflow = TextOverflow.Ellipsis)
				Button(onClick = { openIosExternalUrl(selected.url) }, colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Obsidian)) { Text("Open in Browser", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
				LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
					items(chapters, key = { it.id }) { ch ->
						Surface(shape = RoundedCornerShape(10.dp), color = Card, border = BorderStroke(1.dp, Border), modifier = Modifier.fillMaxWidth().clickable { openIosExternalUrl(ch.url) }) {
							Text(ch.title, color = TextPrimary, fontSize = 12.sp, modifier = Modifier.padding(10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
						}
					}
				}
			}
		}
	}
}

@Composable
private fun IosSourcesView(world: IosWorld) {
	val list = remember(world) { world.sources() }
	val accent = Color(world.accentHex)
	LazyVerticalGrid(columns = GridCells.Adaptive(210.dp), contentPadding = PaddingValues(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
		items(list, key = { it.name }) { s ->
			Surface(shape = RoundedCornerShape(13.dp), color = Card, border = BorderStroke(1.dp, Border)) {
				Row(Modifier.padding(11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
					Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(accent.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
						Text(s.title.take(1).uppercase(), color = accent, fontWeight = FontWeight.Black)
					}
					Column(Modifier.weight(1f)) {
						Text(s.title, color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
						Text("${s.mediaDomain.title} • ${s.locale.uppercase()}${if (s.isBroken) " • Broken" else ""}", color = TextMuted, fontSize = 10.5.sp)
					}
				}
			}
		}
	}
}

@Composable
private fun IosTrackerView() {
	LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
		item { Text("YoMiTsu Tracker • 7 Live Services", color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Black) }
		items(IOS_TRACKERS) { t ->
			val col = Color(t.accentHex)
			Surface(shape = RoundedCornerShape(14.dp), color = Card, border = BorderStroke(1.dp, col.copy(alpha = 0.45f)), modifier = Modifier.fillMaxWidth().clickable { openIosExternalUrl(t.url) }) {
				Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
					Box(Modifier.size(36.dp).clip(CircleShape).background(col.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
						Text(t.name.take(1), color = col, fontWeight = FontWeight.Black)
					}
					Column(Modifier.weight(1f)) {
						Text(t.name, color = TextPrimary, fontWeight = FontWeight.Bold)
						Text(t.subtitle, color = TextSecondary, fontSize = 12.sp)
					}
					Text("Open →", color = col, fontWeight = FontWeight.Bold, fontSize = 12.sp)
				}
			}
		}
	}
}

@Composable
private fun IosSettingsView(activePresetId: String, onSelectPreset: (String) -> Unit, onPreviewSplash: () -> Unit) {
	LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
		item {
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
				Column {
					Text("Splash Screen Studio", color = TextPrimary, fontWeight = FontWeight.Black, fontSize = 19.sp)
					Text("15 3D/4D Cyber-Cat Presets • v$IOS_YOMITSU_VERSION", color = TextSecondary, fontSize = 12.sp)
				}
				Button(onClick = onPreviewSplash, colors = ButtonDefaults.buttonColors(containerColor = Primary, contentColor = Obsidian)) { Text("Preview", fontWeight = FontWeight.Bold) }
			}
		}
		item {
			Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
				IOS_SPLASH_PRESETS.chunked(3).forEach { row ->
					Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						row.forEach { p ->
							val img = remember(p.asset) { IosImageDecoder.loadAsset(p.asset) }
							val sel = p.id == activePresetId
							Surface(shape = RoundedCornerShape(12.dp), color = Card, border = BorderStroke(if (sel) 2.dp else 1.dp, if (sel) Color(p.accentHex) else Border), modifier = Modifier.weight(1f).clickable { onSelectPreset(p.id) }) {
								Column {
									if (img != null) Image(img, p.title, Modifier.fillMaxWidth().height(100.dp), contentScale = ContentScale.Crop)
									Text(p.title, color = TextPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(6.dp))
								}
							}
						}
					}
				}
			}
		}
		item {
			val scope = rememberCoroutineScope()
			var backupJson by remember { mutableStateOf("") }
			var webDavUrl by remember { mutableStateOf(IosPortableSyncStore.loadWebDavUrl()) }
			var webDavUser by remember { mutableStateOf(IosPortableSyncStore.loadWebDavUser()) }
			var webDavPass by remember { mutableStateOf("") }
			var syncStatus by remember { mutableStateOf<String?>(null) }

			Surface(shape = RoundedCornerShape(16.dp), color = Card, border = BorderStroke(1.dp, Border)) {
				Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
					Text("Cross-Device Portable Backup & WebDAV Sync", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
					Text("Compatible with Android & Desktop (yomitsu-portable-backup-v1, latest timestamp wins).", color = TextSecondary, fontSize = 11.5.sp)
					Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						Button(onClick = {
							backupJson = IosPortableSyncStore.exportJson(activePresetId)
							syncStatus = "Exported JSON snapshot (${backupJson.length} chars)"
						}, colors = ButtonDefaults.buttonColors(containerColor = Primary, contentColor = Obsidian)) {
							Text("Export JSON", fontWeight = FontWeight.Bold, fontSize = 12.sp)
						}
						OutlinedButton(onClick = {
							IosPortableSyncStore.importAndMergeJson(backupJson, activePresetId)
								.onSuccess { syncStatus = "Merged (${it.favorites.size} favs, ${it.history.size} history)" }
								.onFailure { syncStatus = "Import failed: ${it.message}" }
						}) { Text("Import / Merge", color = TextPrimary, fontSize = 12.sp) }
					}
					OutlinedTextField(value = backupJson, onValueChange = { backupJson = it }, label = { Text("Portable backup JSON", fontSize = 11.sp) }, maxLines = 4, modifier = Modifier.fillMaxWidth())
					OutlinedTextField(value = webDavUrl, onValueChange = { webDavUrl = it }, label = { Text("WebDAV URL (optional)", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
					Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						OutlinedTextField(value = webDavUser, onValueChange = { webDavUser = it }, label = { Text("User", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.weight(1f))
						OutlinedTextField(value = webDavPass, onValueChange = { webDavPass = it }, label = { Text("Pass", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.weight(1f))
					}
					Button(onClick = {
						IosPortableSyncStore.saveWebDavConfig(webDavUrl, webDavUser)
						scope.launch {
							syncStatus = "Syncing..."
							IosPortableSyncStore.syncWebDav(webDavUrl, webDavUser, webDavPass, activePresetId)
								.onSuccess { syncStatus = "Synced (${it.favorites.size} favs, ${it.history.size} history)" }
								.onFailure { syncStatus = "Sync failed: ${it.message}" }
						}
					}, colors = ButtonDefaults.buttonColors(containerColor = Secondary, contentColor = Obsidian)) {
						Text("Sync WebDAV", fontWeight = FontWeight.Bold, fontSize = 12.sp)
					}
					syncStatus?.let { Text(it, color = Secondary, fontSize = 11.5.sp) }
				}
			}
		}
		item {
			Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Button(onClick = { openIosExternalUrl(IOS_SPONSORS_URL) }, colors = ButtonDefaults.buttonColors(containerColor = Sakura, contentColor = Obsidian)) { Text("Sponsor", fontWeight = FontWeight.Bold) }
				OutlinedButton(onClick = { openIosExternalUrl(IOS_TELEGRAM_URL) }) { Text("Telegram", color = TelegramBlue) }
				OutlinedButton(onClick = { openIosExternalUrl(IOS_REPO_URL) }) { Text("GitHub", color = TextSecondary) }
				OutlinedButton(onClick = { openIosExternalUrl(IOS_WEBSITE_URL) }) { Text("Website", color = TextSecondary) }
			}
		}
	}
}

@Composable
private fun IosPortalOverlay(activeWorld: IosWorld, onSelect: (IosWorld) -> Unit, onClose: () -> Unit) {
	Box(Modifier.fillMaxSize().background(Obsidian.copy(alpha = 0.94f)).clickable(onClick = onClose).padding(22.dp)) {
		Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
				Text("Choose Your Isolated World", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
				OutlinedButton(onClick = onClose) { Text("Close", color = Color.White) }
			}
			LazyVerticalGrid(columns = GridCells.Adaptive(180.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
				items(IosWorld.entries, key = { it.id }) { w ->
					val portal = remember(w.portalAsset) { w.portalAsset?.let { IosImageDecoder.loadAsset(it) } }
					val wCol = Color(w.accentHex)
					Surface(shape = RoundedCornerShape(18.dp), color = Card, border = BorderStroke(if (w == activeWorld) 2.dp else 1.dp, wCol), modifier = Modifier.height(190.dp).clickable { onSelect(w) }) {
						Box(Modifier.fillMaxSize()) {
							if (portal != null) Image(portal, w.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
							Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Obsidian.copy(alpha = 0.92f)))))
							Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
								Text(w.title, color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp)
								Text(w.badge, color = wCol, fontSize = 10.sp, fontWeight = FontWeight.Bold)
							}
						}
					}
				}
			}
		}
	}
}

@Composable
private fun IosSplashOverlay(preset: IosSplashPreset, onFinished: () -> Unit) {
	val totalMs = 6500
	val elapsed = remember(preset.id) { Animatable(0f) }
	val bmp = remember(preset.asset) { IosImageDecoder.loadAsset(preset.asset) }
	val bmp2 = remember(preset.secondaryAsset) { preset.secondaryAsset?.let { IosImageDecoder.loadAsset(it) } }
	var skipped by remember(preset.id) { mutableStateOf(false) }

	LaunchedEffect(preset.id) {
		elapsed.animateTo(totalMs.toFloat(), tween(totalMs, easing = LinearEasing))
		if (!skipped) onFinished()
	}

	val tSec = elapsed.value / 1000f
	val progress = (elapsed.value / totalMs).coerceIn(0f, 1f)
	val accent = Color(preset.accentHex)
	val sec = Color(preset.secondaryHex)
	val beat = when { progress < 0.38f -> 0; progress < 0.68f -> 1; else -> 2 }
	val switchT = if (bmp2 != null) ((progress - 0.42f) / 0.12f).coerceIn(0f, 1f) else 0f

	Box(
		Modifier.fillMaxSize().background(Obsidian).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
			if (!skipped) { skipped = true; onFinished() }
		},
	) {
		if (bmp != null) Image(bmp, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().alpha(0.24f))
		Box(Modifier.fillMaxSize().graphicsLayer { translationY = sin(tSec * 1.4f) * 8f; rotationY = sin(tSec * 0.8f) * 3.5f; rotationX = cos(tSec * 0.7f) * 2.0f }, contentAlignment = Alignment.Center) {
			if (bmp != null) Image(bmp, preset.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().alpha(1f - switchT))
			if (bmp2 != null && switchT > 0.01f) Image(bmp2, preset.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().alpha(switchT))
		}
		Canvas(Modifier.fillMaxSize()) {
			drawRect(Brush.horizontalGradient(0f to Obsidian.copy(alpha = 0.96f), 0.25f to Obsidian.copy(alpha = 0.5f), 0.4f to Color.Transparent, 0.6f to Color.Transparent, 0.75f to Obsidian.copy(alpha = 0.5f), 1f to Obsidian.copy(alpha = 0.96f)))
			drawRect(Brush.verticalGradient(0f to Obsidian.copy(alpha = 0.3f), 0.65f to Color.Transparent, 1f to Obsidian.copy(alpha = 0.96f)))
			for (i in 0 until 20) {
				val x = size.width * (((i * 0.173f) % 0.92f + 0.04f))
				val y = size.height * (1f - ((i * 0.29f + tSec * 0.05f) % 1f))
				drawCircle((if (i % 3 == 0) Cyan else sec).copy(alpha = 0.22f + 0.4f * abs(sin(tSec * 1.8f + i))), radius = 3.5f, center = Offset(x, y))
			}
		}
		Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 52.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
			Text("YoMiTsu", style = TextStyle(brush = Brush.linearGradient(listOf(Color.White, sec, Cyan, accent)), fontSize = 40.sp, fontWeight = FontWeight.Black, letterSpacing = 1.6.sp))
			Text(preset.captions.getOrElse(beat) { "Track • Read • Watch • Enjoy" }, color = sec, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
			Spacer(Modifier.height(4.dp))
			Box(Modifier.clip(RoundedCornerShape(99.dp)).background(Color(0x33FFFFFF))) {
				Canvas(Modifier.width(190.dp).height(4.dp)) {
					drawRoundRect(Brush.horizontalGradient(listOf(accent, sec, Cyan)), size = Size(size.width * progress, size.height), cornerRadius = CornerRadius(size.height, size.height))
				}
			}
			Text("Tap anywhere to skip", color = TextMuted, fontSize = 11.sp)
		}
	}
}

@Composable
private fun IosRemoteCover(url: String?, title: String, modifier: Modifier = Modifier) {
	val bmp by produceState<ImageBitmap?>(null, url) {
		if (!url.isNullOrBlank()) {
			val bytes = KmpHttpBridge.getBytes(url, mapOf("User-Agent" to "YoMiTsu-iOS/5.2.0"))
			value = bytes?.let { IosImageDecoder.decode(it) }
		}
	}
	Box(modifier.background(Color(0xFF211B35)), contentAlignment = Alignment.Center) {
		if (bmp != null) Image(bmp!!, title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
		else Text(title.take(2).uppercase(), color = TextMuted, fontWeight = FontWeight.Black)
	}
}
