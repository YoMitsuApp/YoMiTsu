package io.github.yomitsuapp.yomitsu.settings.appearance

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.Fragment
import dagger.hilt.android.AndroidEntryPoint
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.startup.CyberCatMiniPreview
import io.github.yomitsuapp.yomitsu.core.startup.StartupAnimationConfig
import io.github.yomitsuapp.yomitsu.core.startup.StartupAnimationCatalog
import io.github.yomitsuapp.yomitsu.core.startup.StartupAnimationEntry
import io.github.yomitsuapp.yomitsu.core.startup.StartupAnimationOverlay
import io.github.yomitsuapp.yomitsu.core.startup.StartupAnimationPrefs
import javax.inject.Inject
import kotlin.math.roundToInt

private val StudioBg = Color(0xFF07060E)
private val StudioCard = Color(0xFF120F21)
private val StudioCardAlt = Color(0xFF1C1633)
private val StudioPurple = Color(0xFF8B5CF6)
private val StudioViolet = Color(0xFFC084FC)
private val StudioMuted = Color(0xFFA79BC2)

@AndroidEntryPoint
class StartupAnimationPickerFragment : Fragment() {

	@Inject
	lateinit var startupPrefs: StartupAnimationPrefs

	override fun onCreateView(
		inflater: LayoutInflater,
		container: ViewGroup?,
		savedInstanceState: Bundle?,
	): View = ComposeView(requireContext()).apply {
		setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
		setContent {
			MaterialTheme {
				SplashScreenStudioScreen(startupPrefs)
			}
		}
	}

	override fun onResume() {
		super.onResume()
		activity?.title = "Splash Screen Studio"
	}
}

@Composable
private fun SplashScreenStudioScreen(prefs: StartupAnimationPrefs) {
	val config by prefs.config.collectAsState()
	val activeEntry = remember(config.selectedAnimationId) {
		StartupAnimationCatalog.findById(config.selectedAnimationId)
	}
	var previewEntry by remember { mutableStateOf<StartupAnimationEntry?>(null) }

	Box(modifier = Modifier.fillMaxSize()) {
		Surface(modifier = Modifier.fillMaxSize(), color = StudioBg) {
			LazyVerticalGrid(
				columns = GridCells.Fixed(2),
				contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 36.dp),
				horizontalArrangement = Arrangement.spacedBy(10.dp),
				verticalArrangement = Arrangement.spacedBy(12.dp),
			) {
				// Active hero card with live animated preview & Preview Splash button
				item(span = { GridItemSpan(2) }) {
					Column(
						modifier = Modifier
							.fillMaxWidth()
							.clip(RoundedCornerShape(24.dp))
							.background(Brush.linearGradient(listOf(StudioCardAlt, StudioCard, Color(0xFF231345))))
							.border(1.2.dp, StudioPurple.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
							.padding(16.dp),
						verticalArrangement = Arrangement.spacedBy(12.dp),
					) {
						Row(verticalAlignment = Alignment.CenterVertically) {
							Box(
								modifier = Modifier
									.size(72.dp)
									.clip(RoundedCornerShape(18.dp))
									.border(1.5.dp, StudioViolet, RoundedCornerShape(18.dp)),
							) {
								CyberCatMiniPreview(entry = activeEntry, modifier = Modifier.fillMaxSize())
							}
							Spacer(Modifier.width(12.dp))
							Column(modifier = Modifier.weight(1f)) {
								Text(
									text = if (config.splashEnabled) "ACTIVE • ${config.durationSeconds}S SPLASH" else "DISABLED",
									color = StudioViolet,
									fontSize = 10.sp,
									fontWeight = FontWeight.ExtraBold,
									letterSpacing = 1.sp,
								)
								Text(
									text = activeEntry.title,
									color = Color.White,
									fontSize = 17.5.sp,
									fontWeight = FontWeight.ExtraBold,
								)
								Text(
									text = activeEntry.subtitle,
									color = StudioMuted,
									fontSize = 11.5.sp,
									maxLines = 2,
									overflow = TextOverflow.Ellipsis,
								)
							}
						}
						Button(
							onClick = { previewEntry = activeEntry },
							colors = ButtonDefaults.buttonColors(containerColor = StudioPurple, contentColor = Color.White),
							shape = RoundedCornerShape(14.dp),
							modifier = Modifier.fillMaxWidth().height(46.dp),
						) {
							Icon(
								painter = painterResource(R.drawable.ic_play),
								contentDescription = null,
								modifier = Modifier.size(18.dp),
							)
							Spacer(Modifier.width(8.dp))
							Text("Preview Splash (${config.durationSeconds}s)", fontWeight = FontWeight.Bold)
						}
					}
				}

				// Enable toggle + 6s–10s Duration Slider
				item(span = { GridItemSpan(2) }) {
					Column(
						modifier = Modifier
							.fillMaxWidth()
							.clip(RoundedCornerShape(20.dp))
							.background(StudioCard)
							.border(1.dp, StudioPurple.copy(alpha = 0.28f), RoundedCornerShape(20.dp))
							.padding(14.dp),
						verticalArrangement = Arrangement.spacedBy(10.dp),
					) {
						StudioToggle(
							title = "Enable Splash Screen",
							subtitle = "Zero-delay overlay while app initializes in parallel underneath",
							checked = config.splashEnabled,
							onCheckedChange = { prefs.setSplashEnabled(it) },
						)
						Column {
							Row(
								modifier = Modifier.fillMaxWidth(),
								horizontalArrangement = Arrangement.SpaceBetween,
								verticalAlignment = Alignment.CenterVertically,
							) {
								Text("Splash Duration", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
								Text(
									text = "${config.durationSeconds} seconds • Tap anywhere to skip",
									color = StudioViolet,
									fontSize = 11.5.sp,
									fontWeight = FontWeight.SemiBold,
								)
							}
							Slider(
								value = config.durationSeconds.toFloat(),
								onValueChange = { prefs.setDurationSeconds(it.roundToInt()) },
								valueRange = StartupAnimationConfig.MIN_DURATION_SECONDS.toFloat()..StartupAnimationConfig.MAX_DURATION_SECONDS.toFloat(),
								steps = 3, // 6, 7, 8, 9, 10
								colors = SliderDefaults.colors(
									thumbColor = StudioViolet,
									activeTrackColor = StudioPurple,
									inactiveTrackColor = StudioCardAlt,
								),
							)
						}
					}
				}

				item(span = { GridItemSpan(2) }) {
					Text(
						text = "10 Dark-Purple Cyber-Cat Presets",
						color = Color.White,
						fontSize = 14.5.sp,
						fontWeight = FontWeight.Bold,
						modifier = Modifier.padding(top = 4.dp),
					)
				}

				items(StartupAnimationCatalog.entries, key = { it.id }) { entry ->
					SplashPresetCard(
						entry = entry,
						isSelected = entry.id == config.selectedAnimationId,
						onSelect = { prefs.setSelectedAnimation(entry.id) },
						onPreview = { previewEntry = entry },
					)
				}

				item(span = { GridItemSpan(2) }) {
					Column(
						modifier = Modifier
							.fillMaxWidth()
							.padding(top = 8.dp)
							.clip(RoundedCornerShape(20.dp))
							.background(StudioCard)
							.border(1.dp, StudioPurple.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
							.padding(14.dp),
						verticalArrangement = Arrangement.spacedBy(8.dp),
					) {
						Text("Display Options", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
						StudioToggle("Show Title & Tagline", "Reveal YoMiTsu • Track • Read • Watch • Enjoy", config.showTitleTagline) {
							prefs.setShowTitleTagline(it)
						}
						StudioToggle("Purple Ambient Glow", "Soft violet radial aura behind cyber-cat", config.showPurpleGlow) {
							prefs.setShowPurpleGlow(it)
						}
						StudioToggle("Violet Sparkles & Dust", "Floating midnight cosmos particles", config.showParticles) {
							prefs.setShowParticles(it)
						}
						StudioToggle("Cold-Start Only", "Skip splash when returning from background", config.coldStartOnly) {
							prefs.setColdStartOnly(it)
						}
						StudioToggle("Reduce Motion", "Shorter calm fade for accessibility", config.reduceMotion) {
							prefs.setReduceMotion(it)
						}
						StudioToggle("Battery-Saver Auto-Disable", "Instant jump into app in power saving mode", config.autoDisableBatterySaver) {
							prefs.setAutoDisableBatterySaver(it)
						}
					}
				}
			}
		}

		val running = previewEntry
		if (running != null) {
			StartupAnimationOverlay(
				animation = running,
				config = config,
				onFinished = { previewEntry = null },
			)
		}
	}
}

@Composable
private fun SplashPresetCard(
	entry: StartupAnimationEntry,
	isSelected: Boolean,
	onSelect: () -> Unit,
	onPreview: () -> Unit,
) {
	val borderColor by animateColorAsState(
		targetValue = if (isSelected) StudioViolet else StudioPurple.copy(alpha = 0.22f),
		label = "splashBorder",
	)
	Column(
		modifier = Modifier
			.fillMaxWidth()
			.clip(RoundedCornerShape(18.dp))
			.background(if (isSelected) StudioCardAlt else StudioCard)
			.border(if (isSelected) 2.dp else 1.dp, borderColor, RoundedCornerShape(18.dp))
			.clickable(onClick = onSelect)
			.padding(10.dp),
		verticalArrangement = Arrangement.spacedBy(8.dp),
	) {
		Box(
			modifier = Modifier
				.fillMaxWidth()
				.height(104.dp)
				.clip(RoundedCornerShape(12.dp))
				.border(1.dp, Color(entry.accentHex).copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
		) {
			CyberCatMiniPreview(entry = entry, modifier = Modifier.fillMaxSize())
			if (isSelected) {
				Box(
					modifier = Modifier
						.align(Alignment.TopEnd)
						.padding(6.dp)
						.size(22.dp)
						.clip(CircleShape)
						.background(StudioPurple)
						.border(1.dp, Color.White, CircleShape),
					contentAlignment = Alignment.Center,
				) {
					Text("✓", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
				}
			}
			if (entry.isDefault) {
				Box(
					modifier = Modifier
						.align(Alignment.TopStart)
						.padding(6.dp)
						.clip(RoundedCornerShape(6.dp))
						.background(Color(0xCC0D0A1A))
						.padding(horizontal = 6.dp, vertical = 2.dp),
				) {
					Text("DEFAULT", color = StudioViolet, fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold)
				}
			}
		}
		Text(
			text = entry.title,
			color = if (isSelected) Color.White else Color(0xFFE0D9F2),
			fontSize = 12.5.sp,
			fontWeight = FontWeight.Bold,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
		)
		Text(
			text = entry.subtitle,
			color = StudioMuted,
			fontSize = 10.5.sp,
			maxLines = 2,
			overflow = TextOverflow.Ellipsis,
			lineHeight = 13.5.sp,
		)
		Box(
			modifier = Modifier
				.align(Alignment.End)
				.clip(RoundedCornerShape(8.dp))
				.background(StudioPurple.copy(alpha = 0.28f))
				.clickable(onClick = onPreview)
				.padding(horizontal = 10.dp, vertical = 4.dp),
		) {
			Text("Preview", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
		}
	}
}

@Composable
private fun StudioToggle(
	title: String,
	subtitle: String,
	checked: Boolean,
	onCheckedChange: (Boolean) -> Unit,
) {
	Row(
		modifier = Modifier
			.fillMaxWidth()
			.clip(RoundedCornerShape(12.dp))
			.background(StudioBg.copy(alpha = 0.45f))
			.padding(horizontal = 12.dp, vertical = 8.dp),
		verticalAlignment = Alignment.CenterVertically,
	) {
		Column(modifier = Modifier.weight(1f)) {
			Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
			Text(subtitle, color = StudioMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
		}
		Spacer(Modifier.width(8.dp))
		Switch(
			checked = checked,
			onCheckedChange = onCheckedChange,
			colors = SwitchDefaults.colors(
				checkedThumbColor = Color.White,
				checkedTrackColor = StudioPurple,
				uncheckedTrackColor = StudioCardAlt,
			),
		)
	}
}
