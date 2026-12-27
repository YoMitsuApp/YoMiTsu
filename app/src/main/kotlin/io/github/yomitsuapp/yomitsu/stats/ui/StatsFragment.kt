package io.github.yomitsuapp.yomitsu.stats.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import coil3.ImageLoader
import dagger.hilt.android.AndroidEntryPoint
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.model.MediaWorld
import io.github.yomitsuapp.yomitsu.core.nav.router
import io.github.yomitsuapp.yomitsu.core.theme.BrandThemeManager
import io.github.yomitsuapp.yomitsu.core.ui.theme.GlassIllustrationBackground
import io.github.yomitsuapp.yomitsu.stats.ui.compose.StatsScreenBento
import io.github.yomitsuapp.yomitsu.wrap.ui.common.LocalWrapCovers
import io.github.yomitsuapp.yomitsu.wrap.ui.common.WrapCovers
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Global Statistics screen preserving 100% of Kotatsu-Redo [StatsScreenBento] analytics,
 * wrapped in a glassmorphic character-illustrated backdrop with a Panel Selector Dropdown
 * (`All Panels`, `One Novel`, `Novel`, `Comic`, `Anime`, `Donghua`, `Drama`).
 */
@AndroidEntryPoint
class StatsFragment : Fragment() {

	private val viewModel: StatsViewModel by viewModels()

	@Inject
	lateinit var imageLoader: ImageLoader

	@Inject
	lateinit var brandThemeManager: BrandThemeManager

	override fun onCreateView(
		inflater: LayoutInflater,
		container: ViewGroup?,
		savedInstanceState: Bundle?,
	): View {
		val appContext = requireContext().applicationContext
		return ComposeView(requireContext()).apply {
			setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
			setContent {
				val state by viewModel.uiState.collectAsState()
				val covers = remember(imageLoader) { WrapCovers(appContext, imageLoader) }
				val palette = brandThemeManager.getPanelPalette(BrandThemeManager.PANEL_TRACKER)
				val accent = Color(palette.primaryHex)
				val secondary = Color(palette.secondaryHex)
				val panelOptions = remember {
					listOf(null to "All Panels") + MediaWorld.entries.map { it to it.shortLabel }
				}
				var selectedPanel by remember { mutableStateOf<MediaWorld?>(null) }
				var menuExpanded by remember { mutableStateOf(false) }

				GlassIllustrationBackground(
					illustrationRes = selectedPanel?.illustrationRes ?: R.drawable.portal_yomitsu_tracker,
					accentColor = Color(selectedPanel?.accentHex ?: palette.primaryHex),
					scrimAlpha = 0.80f,
				) {
					Column(modifier = Modifier.fillMaxSize()) {
						// Panel Selector Dropdown Bar
						Row(
							modifier = Modifier
								.fillMaxWidth()
								.padding(horizontal = 16.dp, vertical = 10.dp),
							horizontalArrangement = Arrangement.SpaceBetween,
							verticalAlignment = Alignment.CenterVertically,
						) {
							Column {
								Text(
									text = "GLOBAL STATISTICS",
									color = secondary,
									fontSize = 10.sp,
									fontWeight = FontWeight.Bold,
									letterSpacing = 1.2.sp,
								)
								Text(
									text = selectedPanel?.headerTitle ?: "All YoMiTsu Panels",
									color = Color.White,
									fontSize = 16.sp,
									fontWeight = FontWeight.ExtraBold,
								)
							}
							Box {
								Row(
									modifier = Modifier
										.clip(RoundedCornerShape(14.dp))
										.background(Color(0xCC121420))
										.border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
										.clickable { menuExpanded = true }
										.padding(horizontal = 14.dp, vertical = 8.dp),
									verticalAlignment = Alignment.CenterVertically,
								) {
									Text(
										text = "${selectedPanel?.shortLabel ?: "All Panels"} ▾",
										color = Color.White,
										fontSize = 12.sp,
										fontWeight = FontWeight.Bold,
									)
								}
								DropdownMenu(
									expanded = menuExpanded,
									onDismissRequest = { menuExpanded = false },
									modifier = Modifier.background(Color(0xFF141624)),
								) {
									panelOptions.forEach { (world, label) ->
										DropdownMenuItem(
											text = { Text(label, color = Color.White, fontSize = 13.sp) },
											onClick = {
												selectedPanel = world
												menuExpanded = false
												viewModel.refresh()
											},
										)
									}
								}
							}
						}

						Box(modifier = Modifier.weight(1f)) {
							CompositionLocalProvider(LocalWrapCovers provides covers) {
								StatsScreenBento(
									state = state,
									onRangeSelect = viewModel::selectRange,
									onAllCategoriesClick = viewModel::clearCategories,
									onCategoryToggle = { viewModel.toggleCategory(it.id) },
									onSeriesClick = { item ->
										viewLifecycleOwner.lifecycleScope.launch {
											viewModel.findManga(item.mangaId)?.let { manga ->
												router.showStatisticSheet(manga)
											}
										}
									},
									onWrapClick = { router.showWrapAnnouncement() },
									onBackClick = null,
									onSeedDebugClick = viewModel::seedDebugStats,
									onResetDebugClick = viewModel::clearStats,
									applyStatusBarsPadding = false,
								)
							}
						}
					}
				}
			}
		}
	}

	override fun onResume() {
		super.onResume()
		viewModel.refresh()
	}
}
