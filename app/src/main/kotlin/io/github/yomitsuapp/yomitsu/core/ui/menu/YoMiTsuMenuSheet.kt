package io.github.yomitsuapp.yomitsu.core.ui.menu

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import dagger.hilt.android.AndroidEntryPoint
import io.github.yomitsuapp.yomitsu.BuildConfig
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.model.MediaWorld
import io.github.yomitsuapp.yomitsu.core.model.mediaWorld
import io.github.yomitsuapp.yomitsu.core.prefs.AppSettings
import io.github.yomitsuapp.yomitsu.core.prefs.ListMode
import io.github.yomitsuapp.yomitsu.core.prefs.MediaPanelStore
import io.github.yomitsuapp.yomitsu.core.theme.BrandThemeManager
import io.github.yomitsuapp.yomitsu.history.data.HistoryRepository
import io.github.yomitsuapp.yomitsu.list.domain.ListSortOrder
import io.github.yomitsuapp.yomitsu.scrobbling.common.ui.unified.UnifiedScrobblingActivity
import io.github.yomitsuapp.yomitsu.settings.SettingsActivity
import io.github.yomitsuapp.yomitsu.settings.appearance.BrandCustomizerActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Animated frosted glassmorphic 3-line Hamburger Menu sheet layered over the active panel's
 * high-resolution character illustration. Houses: Clear History, List Options (Card/Grid/Compact
 * Icon + Sort), Incognito Mode, Settings, Tracker Hub, and Brand Color / Portal Shape Customizer.
 */
@AndroidEntryPoint
class YoMiTsuMenuSheet : BottomSheetDialogFragment() {

	@Inject
	lateinit var settings: AppSettings

	@Inject
	lateinit var mediaPanelStore: MediaPanelStore

	@Inject
	lateinit var brandThemeManager: BrandThemeManager

	@Inject
	lateinit var historyRepository: HistoryRepository

	override fun onStart() {
		super.onStart()
		dialog?.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
		dialog?.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.setBackgroundColor(Color.TRANSPARENT)
	}

	override fun onCreateView(
		inflater: LayoutInflater,
		container: ViewGroup?,
		savedInstanceState: Bundle?,
	): View {
		val world = mediaPanelStore.activeWorld.value
		val palette = brandThemeManager.getEffectivePalette(world)
		val illustrationRes = brandThemeManager.getIllustrationForWorld(world)
		val panelTitle = world?.headerTitle ?: "YoMiTsu Main Panel"

		return ComposeView(requireContext()).apply {
			setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
			setContent {
				val accent = ComposeColor(palette.primaryHex)
				val secondary = ComposeColor(palette.secondaryHex)
				var incognito by remember { mutableStateOf(settings.isIncognitoModeEnabled) }
				var listMode by remember { mutableStateOf(settings.historyListMode) }
				var sortOrder by remember { mutableStateOf(settings.historySortOrder) }
				var confirmClear by remember { mutableStateOf(false) }

				Box(
					modifier = Modifier
						.fillMaxWidth()
						.padding(horizontal = 10.dp, vertical = 8.dp)
						.clip(RoundedCornerShape(28.dp))
						.background(ComposeColor(0xFF0A0A12))
						.border(1.2.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(28.dp)),
				) {
					Image(
						painter = painterResource(illustrationRes),
						contentDescription = null,
						contentScale = ContentScale.Crop,
						modifier = Modifier.matchParentSize(),
						alpha = 0.34f,
					)
					Box(
						modifier = Modifier
							.matchParentSize()
							.background(
								Brush.verticalGradient(
									colors = listOf(
										ComposeColor(0xFF0B0C16).copy(alpha = 0.62f),
										ComposeColor(0xFF0B0C16).copy(alpha = 0.88f),
										ComposeColor(0xFF08080F).copy(alpha = 0.96f),
									),
								),
							),
					)
					Column(
						modifier = Modifier
							.fillMaxWidth()
							.verticalScroll(rememberScrollState())
							.padding(horizontal = 16.dp, vertical = 14.dp),
						verticalArrangement = Arrangement.spacedBy(8.dp),
					) {
						// Header with panel emblem
						Row(
							modifier = Modifier.fillMaxWidth(),
							verticalAlignment = Alignment.CenterVertically,
						) {
							Image(
								painter = painterResource(world?.emblemRes ?: R.drawable.ic_emblem_main),
								contentDescription = panelTitle,
								contentScale = androidx.compose.ui.layout.ContentScale.Crop,
								modifier = Modifier
									.size(40.dp)
									.clip(androidx.compose.foundation.shape.CircleShape),
							)
							Spacer(Modifier.width(12.dp))
							Column(modifier = Modifier.weight(1f)) {
								Text(
									text = panelTitle,
									color = ComposeColor.White,
									fontSize = 17.sp,
									fontWeight = FontWeight.ExtraBold,
								)
								Text(
									text = if (world == null) "Global Command Menu • v${BuildConfig.VERSION_NAME}" else "Panel Menu • v${BuildConfig.VERSION_NAME} • Isolated",
									color = secondary,
									fontSize = 11.sp,
									fontWeight = FontWeight.Medium,
								)
							}
						}

						// List Options (Card / Grid / Compact Icon + Sort)
						GlassMenuCard(accent) {
							Text(
								text = "List Options",
								color = ComposeColor.White,
								fontSize = 13.sp,
								fontWeight = FontWeight.Bold,
							)
							Spacer(Modifier.height(8.dp))
							Row(
								modifier = Modifier.fillMaxWidth(),
								horizontalArrangement = Arrangement.spacedBy(8.dp),
							) {
								val modes = listOf(
									Triple(ListMode.LIST, "Card", R.drawable.ic_list),
									Triple(ListMode.GRID, "Grid", R.drawable.ic_grid),
									Triple(ListMode.DETAILED_LIST, "Compact", R.drawable.ic_list_detailed),
								)
								for ((mode, label, iconRes) in modes) {
									val selected = listMode == mode
									Row(
										modifier = Modifier
											.weight(1f)
											.clip(RoundedCornerShape(12.dp))
											.background(if (selected) accent.copy(alpha = 0.28f) else ComposeColor(0x55181A28))
											.border(
												1.dp,
												if (selected) accent else ComposeColor.White.copy(alpha = 0.16f),
												RoundedCornerShape(12.dp),
											)
											.clickable {
												listMode = mode
												settings.historyListMode = mode
											}
											.padding(vertical = 8.dp),
										horizontalArrangement = Arrangement.Center,
										verticalAlignment = Alignment.CenterVertically,
									) {
										Icon(
											painter = painterResource(iconRes),
											contentDescription = label,
											tint = if (selected) accent else ComposeColor(0xFFD5CEE4),
											modifier = Modifier.size(16.dp),
										)
										Spacer(Modifier.width(5.dp))
										Text(
											text = label,
											color = if (selected) ComposeColor.White else ComposeColor(0xFFD5CEE4),
											fontSize = 11.sp,
											fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
										)
									}
								}
							}
							Spacer(Modifier.height(8.dp))
							Row(
								modifier = Modifier.fillMaxWidth(),
								horizontalArrangement = Arrangement.spacedBy(8.dp),
							) {
								val sorts = listOf(
									ListSortOrder.NEWEST to "Newest",
									ListSortOrder.ALPHABETIC to "A–Z",
									ListSortOrder.UPDATED to "Updated",
								)
								for ((order, label) in sorts) {
									val selected = sortOrder == order
									Box(
										modifier = Modifier
											.weight(1f)
											.clip(RoundedCornerShape(10.dp))
											.background(if (selected) secondary.copy(alpha = 0.22f) else ComposeColor(0x44181A28))
											.border(
												1.dp,
												if (selected) secondary else ComposeColor.White.copy(alpha = 0.12f),
												RoundedCornerShape(10.dp),
											)
											.clickable {
												sortOrder = order
												settings.historySortOrder = order
											}
											.padding(vertical = 6.dp),
										contentAlignment = Alignment.Center,
									) {
										Text(
											text = label,
											color = if (selected) ComposeColor.White else ComposeColor(0xFFC8C1D8),
											fontSize = 11.sp,
											fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
										)
									}
								}
							}
						}

						// Incognito Mode Toggle
						GlassMenuCard(accent, onClick = {
							incognito = !incognito
							settings.isIncognitoModeEnabled = incognito
						}) {
							Row(
								modifier = Modifier.fillMaxWidth(),
								verticalAlignment = Alignment.CenterVertically,
							) {
								Icon(
									painter = painterResource(R.drawable.ic_incognito),
									contentDescription = null,
									tint = if (incognito) secondary else accent,
									modifier = Modifier.size(22.dp),
								)
								Spacer(Modifier.width(12.dp))
								Column(modifier = Modifier.weight(1f)) {
									Text("Incognito Mode", color = ComposeColor.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
									Text(
										if (incognito) "Active — pauses history logging" else "Off — recording reading & watch history",
										color = ComposeColor(0xFFC8C1D8),
										fontSize = 11.sp,
									)
								}
								Switch(
									checked = incognito,
									onCheckedChange = {
										incognito = it
										settings.isIncognitoModeEnabled = it
									},
									colors = SwitchDefaults.colors(
										checkedThumbColor = ComposeColor(0xFF0A0A10),
										checkedTrackColor = accent,
									),
								)
							}
						}

						// Clear History
						MenuActionRow(
							iconRes = R.drawable.ic_delete,
							title = if (world == null) "Clear History" else "Clear ${world.shortLabel} History",
							subtitle = if (world == null) "Remove all global history entries" else "Only clears items inside ${world.headerTitle}",
							accent = ComposeColor(0xFFFF4D5E),
							onClick = { confirmClear = true },
						)

						// Settings
						MenuActionRow(
							iconRes = R.drawable.ic_settings,
							title = if (world == null) "Settings" else "${world.shortLabel} Settings",
							subtitle = if (world == null) "All Kotatsu-Redo & global YoMiTsu controls" else "Cloned isolated settings for ${world.headerTitle}",
							accent = accent,
							onClick = {
								val intent = if (world != null) {
									SettingsActivity.newPanelIntent(requireContext(), world)
								} else {
									Intent(requireContext(), SettingsActivity::class.java)
								}
								startActivity(intent)
								dismissAllowingStateLoss()
							},
						)

						// Quick shortcuts: Logo/Brand Colors & Tracker
						Row(
							modifier = Modifier.fillMaxWidth(),
							horizontalArrangement = Arrangement.spacedBy(8.dp),
						) {
							Box(
								modifier = Modifier
									.weight(1f)
									.clip(RoundedCornerShape(14.dp))
									.background(ComposeColor(0xB3121420))
									.border(1.dp, secondary.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
									.clickable {
										startActivity(Intent(requireContext(), BrandCustomizerActivity::class.java))
										dismissAllowingStateLoss()
									}
									.padding(vertical = 10.dp, horizontal = 10.dp),
								contentAlignment = Alignment.Center,
							) {
								Text("Brand & Portal", color = ComposeColor.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
							}
							Box(
								modifier = Modifier
									.weight(1f)
									.clip(RoundedCornerShape(14.dp))
									.background(ComposeColor(0xB3121420))
									.border(1.dp, ComposeColor(0xFF38BDF8).copy(alpha = 0.45f), RoundedCornerShape(14.dp))
									.clickable {
										startActivity(Intent(requireContext(), UnifiedScrobblingActivity::class.java))
										dismissAllowingStateLoss()
									}
									.padding(vertical = 10.dp, horizontal = 10.dp),
								contentAlignment = Alignment.Center,
							) {
								Text("YoMiTsu Tracker", color = ComposeColor.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
							}
						}
					}
				}

				if (confirmClear) {
					AlertDialog(
						onDismissRequest = { confirmClear = false },
						containerColor = ComposeColor(0xFF141624),
						title = {
							Text(
								if (world == null) "Clear Global History?" else "Clear ${world.shortLabel} History?",
								color = ComposeColor.White,
							)
						},
						text = {
							Text(
								"This action removes saved progress entries for ${world?.headerTitle ?: "all panels"}.",
								color = ComposeColor(0xFFD0C9DF),
							)
						},
						confirmButton = {
							TextButton(
								onClick = {
									confirmClear = false
									viewLifecycleOwner.lifecycleScope.launch {
										withContext(Dispatchers.IO) {
											if (world == null) {
												historyRepository.clear()
											} else {
												val list = historyRepository.getList(0, 500)
												val ids = list.filter { it.mediaWorld == world }.map { it.id }.toSet()
												if (ids.isNotEmpty()) {
													historyRepository.delete(ids)
												}
											}
										}
										dismissAllowingStateLoss()
									}
								},
							) {
								Text("Clear", color = ComposeColor(0xFFFF4D5E), fontWeight = FontWeight.Bold)
							}
						},
						dismissButton = {
							TextButton(onClick = { confirmClear = false }) {
								Text("Cancel", color = ComposeColor(0xFFC8C1D8))
							}
						},
					)
				}
			}
		}
	}

	@Composable
	private fun GlassMenuCard(
		accent: ComposeColor,
		onClick: (() -> Unit)? = null,
		content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
	) {
		val base = Modifier
			.fillMaxWidth()
			.clip(RoundedCornerShape(16.dp))
			.background(ComposeColor(0xB3121420))
			.border(1.dp, accent.copy(alpha = 0.36f), RoundedCornerShape(16.dp))
			.let { if (onClick != null) it.clickable(onClick = onClick) else it }
			.padding(12.dp)
		Column(modifier = base, content = content)
	}

	@Composable
	private fun MenuActionRow(
		iconRes: Int,
		title: String,
		subtitle: String,
		accent: ComposeColor,
		onClick: () -> Unit,
	) {
		GlassMenuCard(accent, onClick = onClick) {
			Row(
				modifier = Modifier.fillMaxWidth(),
				verticalAlignment = Alignment.CenterVertically,
			) {
				Icon(
					painter = painterResource(iconRes),
					contentDescription = title,
					tint = accent,
					modifier = Modifier.size(22.dp),
				)
				Spacer(Modifier.width(12.dp))
				Column(modifier = Modifier.weight(1f)) {
					Text(title, color = ComposeColor.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
					Text(subtitle, color = ComposeColor(0xFFC8C1D8), fontSize = 11.sp)
				}
				Text("→", color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
			}
		}
	}

	companion object {
		private const val TAG = "YoMiTsuMenuSheet"

		fun show(fm: FragmentManager) {
			if (fm.findFragmentByTag(TAG) != null || fm.isStateSaved) return
			YoMiTsuMenuSheet().show(fm, TAG)
		}
	}
}
