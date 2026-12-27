package io.github.yomitsuapp.yomitsu.settings.panel

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.preference.PreferenceManager
import dagger.hilt.android.AndroidEntryPoint
import io.github.yomitsuapp.yomitsu.BuildConfig
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.model.MediaWorld
import io.github.yomitsuapp.yomitsu.core.prefs.MediaPanelStore
import io.github.yomitsuapp.yomitsu.core.theme.BrandThemeManager
import io.github.yomitsuapp.yomitsu.core.ui.theme.GlassCard
import io.github.yomitsuapp.yomitsu.settings.AccountsSettingsFragment
import io.github.yomitsuapp.yomitsu.settings.AppearanceSettingsFragment
import io.github.yomitsuapp.yomitsu.settings.DownloadsSettingsFragment
import io.github.yomitsuapp.yomitsu.settings.NetworkSettingsFragment
import io.github.yomitsuapp.yomitsu.settings.NotificationsSettingsFragment
import io.github.yomitsuapp.yomitsu.settings.PrivacySettingsFragment
import io.github.yomitsuapp.yomitsu.settings.ReaderSettingsFragment
import io.github.yomitsuapp.yomitsu.settings.SettingsActivity
import io.github.yomitsuapp.yomitsu.settings.SuggestionsSettingsFragment
import io.github.yomitsuapp.yomitsu.settings.about.AboutSettingsFragment
import io.github.yomitsuapp.yomitsu.settings.appearance.BrandCustomizerActivity
import io.github.yomitsuapp.yomitsu.settings.reader.ReaderTapGridConfigActivity
import io.github.yomitsuapp.yomitsu.settings.sources.SourcesSettingsFragment
import io.github.yomitsuapp.yomitsu.settings.tracker.TrackerSettingsFragment
import io.github.yomitsuapp.yomitsu.settings.userdata.BackupsSettingsFragment
import io.github.yomitsuapp.yomitsu.sourcescore.ui.CommunitySettingsFragment
import javax.inject.Inject

/**
 * Interactive glassmorphic card/pill/button Settings hub tailored per [MediaWorld].
 * - Stores panel-specific preferences under `${world.prefPrefix}*` so worlds stay isolated.
 * - Includes full `Kotatsu-Redo` + global settings parity categories inside `YoMiTsu Comic`
 *   (and quick access to global settings across every world).
 */
@AndroidEntryPoint
class PanelSettingsFragment : Fragment() {

	@Inject
	lateinit var mediaPanelStore: MediaPanelStore

	@Inject
	lateinit var brandThemeManager: BrandThemeManager

	private val world: MediaWorld by lazy {
		MediaWorld.fromId(arguments?.getString(ARG_WORLD_ID)) ?: MediaWorld.COMIC
	}

	override fun onCreateView(
		inflater: LayoutInflater,
		container: ViewGroup?,
		savedInstanceState: Bundle?,
	): View = ComposeView(requireContext()).apply {
		setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
		val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
		val palette = brandThemeManager.getPanelPalette(world.id)
		setContent {
			PanelSettingsGlassScreen(
				world = world,
				prefs = prefs,
				mediaPanelStore = mediaPanelStore,
				accent = Color(palette.primaryHex),
				secondary = Color(palette.secondaryHex),
				onOpenTapZones = { startActivity(Intent(requireContext(), ReaderTapGridConfigActivity::class.java)) },
				onOpenBrandStudio = { startActivity(Intent(requireContext(), BrandCustomizerActivity::class.java)) },
				onOpenReporter = {
					io.github.yomitsuapp.yomitsu.core.reporter.ReportIssueBottomSheet.captureAndShow(
						activity = requireActivity(),
						context = io.github.yomitsuapp.yomitsu.core.reporter.IssueReportContext(
							category = io.github.yomitsuapp.yomitsu.core.reporter.IssueCategory.BROKEN_SOURCE,
							panelName = world.headerTitle,
						),
					)
				},
				onOpenCategory = { cls ->
					(activity as? SettingsActivity)?.openFragment(cls, null, isFromRoot = true)
				},
			)
		}
	}

	override fun onResume() {
		super.onResume()
		activity?.title = "${world.title} Settings"
	}

	companion object {
		const val ARG_WORLD_ID = "arg_world_id"

		fun newInstance(world: MediaWorld): PanelSettingsFragment =
			PanelSettingsFragment().apply {
				arguments = bundleOf(ARG_WORLD_ID to world.id)
			}
	}
}

@Composable
private fun PanelSettingsGlassScreen(
	world: MediaWorld,
	prefs: SharedPreferences,
	mediaPanelStore: MediaPanelStore,
	accent: Color,
	secondary: Color,
	onOpenTapZones: () -> Unit,
	onOpenBrandStudio: () -> Unit,
	onOpenReporter: () -> Unit,
	onOpenCategory: (Class<out Fragment>) -> Unit,
) {
	fun k(suffix: String) = "${world.prefPrefix}$suffix"

	LazyColumn(
		modifier = Modifier.fillMaxSize(),
		contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 48.dp),
		verticalArrangement = Arrangement.spacedBy(12.dp),
	) {
		// Hero Identity Header Card
		item(key = "hero_header") {
			GlassCard(accentColor = accent, cornerRadius = 22.dp) {
				Row(verticalAlignment = Alignment.CenterVertically) {
					Image(
						painter = painterResource(world.emblemRes),
						contentDescription = world.title,
						contentScale = ContentScale.Crop,
						modifier = Modifier
							.size(48.dp)
							.clip(CircleShape)
							.border(1.5.dp, secondary, CircleShape),
					)
					Spacer(Modifier.width(12.dp))
					Column(modifier = Modifier.weight(1f)) {
						Text(
							text = "${world.title.uppercase()} • v${BuildConfig.VERSION_NAME}",
							color = secondary,
							fontSize = 10.sp,
							fontWeight = FontWeight.ExtraBold,
							letterSpacing = 1.sp,
						)
						Text(
							text = if (world == MediaWorld.COMIC) {
								"Full Comic & Kotatsu-Redo Settings"
							} else {
								"Isolated Panel Preferences"
							},
							color = Color.White,
							fontSize = 16.sp,
							fontWeight = FontWeight.ExtraBold,
						)
						Text(
							text = "Changes here apply only to ${world.shortLabel}",
							color = Color(0xFFD0C9DF),
							fontSize = 11.sp,
						)
					}
				}
			}
		}

		// World-specific interactive cards
		when (world) {
			MediaWorld.COMIC -> {
				item(key = "comic_reader") {
					GlassCard(accentColor = accent) {
						SectionHeading("COMIC READER", secondary)
						OptionPillsRow(
							label = "Default reading mode",
							options = listOf("Webtoon", "RTL", "LTR", "Vertical"),
							prefKey = k("reading_mode"),
							defaultValue = "Webtoon",
							prefs = prefs,
							accent = accent,
						)
						Spacer(Modifier.height(10.dp))
						OptionPillsRow(
							label = "Scale mode",
							options = listOf("Fit width", "Fit height", "Fit screen", "Original"),
							prefKey = k("scale_mode"),
							defaultValue = "Fit width",
							prefs = prefs,
							accent = accent,
						)
						Spacer(Modifier.height(10.dp))
						OptionPillsRow(
							label = "Preload pages buffer",
							options = listOf("3 pages", "5 pages", "8 pages", "12 pages"),
							prefKey = k("preload_buffer"),
							defaultValue = "5 pages",
							prefs = prefs,
							accent = accent,
						)
						Spacer(Modifier.height(6.dp))
						GlassToggleRow(prefs, k("auto_crop"), "Auto border-crop", "Trim blank white/black page margins", false, accent)
						GlassToggleRow(prefs, k("webtoon_gaps"), "Webtoon page gaps", "Subtle spacing between vertical strips", false, accent)
						GlassToggleRow(prefs, k("volume_paging"), "Volume-key paging", "Turn pages with hardware volume keys", false, accent)
						GlassToggleRow(prefs, k("auto_next_chapter"), "Seamless auto-next chapter", "Continue scrolling into next chapter", true, accent)
						GlassActionRow(
							title = "3×3 Tap-zone editor",
							subtitle = "Customize tap actions for Comic reader",
							iconRes = R.drawable.ic_grid,
							accent = accent,
							onClick = onOpenTapZones,
						)
					}
				}
				item(key = "comic_translate") {
					GlassCard(accentColor = secondary) {
						SectionHeading("TRANSLATION & 18+ VISIBILITY", secondary)
						OptionPillsRow(
							label = "Live Comic Translator target",
							options = listOf("English", "Japanese", "Korean", "Chinese", "Spanish", "Indonesian"),
							prefKey = k("translator_lang"),
							defaultValue = "English",
							prefs = prefs,
							accent = secondary,
						)
						Spacer(Modifier.height(6.dp))
						var show18 by remember { mutableStateOf(mediaPanelStore.comicShow18Plus.value) }
						Row(
							modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
							verticalAlignment = Alignment.CenterVertically,
						) {
							Column(modifier = Modifier.weight(1f)) {
								Text("Comic 18+ section visibility", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
								Text("Subject to global Hide 18+ setting", color = Color(0xFFC0B9D2), fontSize = 11.sp)
							}
							Switch(
								checked = show18,
								onCheckedChange = {
									show18 = it
									mediaPanelStore.setComicShow18Plus(it)
									prefs.edit { putBoolean(k("show_18plus"), it) }
								},
								colors = SwitchDefaults.colors(checkedTrackColor = accent, checkedThumbColor = Color(0xFF0A0A10)),
							)
						}
					}
				}
			}

			MediaWorld.NOVEL, MediaWorld.ONE_NOVEL -> {
				item(key = "novel_typography") {
					GlassCard(accentColor = accent) {
						SectionHeading("${world.shortLabel.uppercase()} TYPOGRAPHY", secondary)
						OptionPillsRow("Font family", listOf("Serif", "Sans", "Mono", "Bookerly"), k("font_family"), "Serif", prefs, accent)
						Spacer(Modifier.height(10.dp))
						OptionPillsRow("Reader theme", listOf("Paper", "Sepia", "Dark", "AMOLED"), k("reader_theme"), "Dark", prefs, accent)
						Spacer(Modifier.height(10.dp))
						OptionPillsRow("Scroll vs. Paged", listOf("Continuous Scroll", "Paged Horizontal"), k("page_mode"), "Continuous Scroll", prefs, accent)
						Spacer(Modifier.height(8.dp))
						GlassSliderRow(prefs, k("font_size"), "Font size", 12f..32f, 18f, "sp", accent)
						GlassSliderRow(prefs, k("line_spacing"), "Line spacing", 110f..220f, 150f, "%", accent)
						GlassSliderRow(prefs, k("horiz_margins"), "Horizontal margins", 8f..48f, 20f, "dp", accent)
					}
				}
				item(key = "novel_tools") {
					GlassCard(accentColor = secondary) {
						SectionHeading("TTS, TRANSLATION & EXPORT", secondary)
						OptionPillsRow("TTS speed", listOf("0.75x", "1.0x", "1.25x", "1.5x", "2.0x"), k("tts_speed"), "1.0x", prefs, secondary)
						Spacer(Modifier.height(10.dp))
						OptionPillsRow("Translator target", listOf("English", "Spanish", "French", "German", "Indonesian", "Hindi"), k("translator_lang"), "English", prefs, secondary)
						Spacer(Modifier.height(6.dp))
						GlassToggleRow(prefs, k("bilingual_mode"), "Bilingual mode", "Original and translated paragraphs side by side", false, secondary)
						OptionPillsRow(".epub export", listOf("Include covers & CSS", "Text only"), k("epub_export"), "Include covers & CSS", prefs, secondary)
					}
				}
			}

			MediaWorld.ANIME, MediaWorld.DONGHUA, MediaWorld.DRAMA -> {
				item(key = "video_playback") {
					GlassCard(accentColor = accent) {
						SectionHeading("${world.shortLabel.uppercase()} PLAYBACK (MEDIA3)", secondary)
						OptionPillsRow("Default resolution", listOf("Auto", "1080p", "720p", "480p"), k("video_quality"), "Auto", prefs, accent)
						Spacer(Modifier.height(10.dp))
						OptionPillsRow("Playback speed", listOf("0.75x", "1.0x", "1.25x", "1.5x", "2.0x"), k("playback_speed"), "1.0x", prefs, accent)
						Spacer(Modifier.height(10.dp))
						OptionPillsRow("Double-tap seek", listOf("5s", "10s", "15s"), k("double_tap_seek"), "10s", prefs, accent)
						Spacer(Modifier.height(10.dp))
						OptionPillsRow("Decoder", listOf("Auto", "Hardware", "Software"), k("decoder_pref"), "Auto", prefs, accent)
						Spacer(Modifier.height(6.dp))
						GlassToggleRow(prefs, k("auto_next_episode"), "Auto-play next episode", "Start next episode automatically", true, accent)
					}
				}
				item(key = "video_subs") {
					GlassCard(accentColor = secondary) {
						SectionHeading("SUBTITLES & EXTERNAL PLAYER", secondary)
						OptionPillsRow("Subtitle size", listOf("Small", "Normal", "Large", "XL"), k("sub_size"), "Normal", prefs, secondary)
						Spacer(Modifier.height(10.dp))
						OptionPillsRow("Subtitle color", listOf("White", "Yellow", "Cyan"), k("sub_color"), "White", prefs, secondary)
						Spacer(Modifier.height(10.dp))
						OptionPillsRow("External player", listOf("Built-in Media3", "MPV", "VLC", "MX Player"), k("external_player"), "Built-in Media3", prefs, secondary)
					}
				}
			}
		}

		// Independent bottom-nav ambient animations shared reactively across all 8 panels
		item(key = "nav_ambient_animations") {
			GlassCard(accentColor = accent) {
				SectionHeading("NAVIGATION ANIMATIONS", secondary)
				GlassToggleRow(
					prefs,
					io.github.yomitsuapp.yomitsu.core.prefs.AppSettings.KEY_NAV_ANIM_SNOW,
					"Localized snowfall & snow cap",
					"Soft snow strictly within 96dp above the floating nav bar",
					true,
					accent,
				)
				GlassToggleRow(
					prefs,
					io.github.yomitsuapp.yomitsu.core.prefs.AppSettings.KEY_NAV_ANIM_CIRCUIT,
					"Neon circuit border & bridge",
					"Glowing pulses flowing left-to-right to the Discussion circle",
					true,
					accent,
				)
				GlassToggleRow(
					prefs,
					io.github.yomitsuapp.yomitsu.core.prefs.AppSettings.KEY_NAV_ANIM_RABBIT,
					"Hopping Jade Rabbit",
					"White rabbit hopping atop the nav bar & Discussion circle",
					true,
					accent,
				)
			}
		}

		// Full Kotatsu-Redo + Global Settings Parity Hub (highlighted in Comic & accessible across all panels)
		item(key = "global_parity_reading") {
			GlassCard(accentColor = accent) {
				SectionHeading(
					if (world == MediaWorld.COMIC) "FULL KOTATSU-REDO & GLOBAL SETTINGS" else "APPEARANCE & BRANDING",
					secondary,
				)
				GlassActionRow("Appearance", "Theme, list mode, language & icons", R.drawable.ic_appearance, accent) {
					onOpenCategory(AppearanceSettingsFragment::class.java)
				}
				GlassActionRow("Logo & Brand Studio", "Portal shape, colors & RGB/Hex", R.drawable.ic_emblem_main, secondary, tintIcon = false, onClick = onOpenBrandStudio)
				if (world == MediaWorld.COMIC) {
					GlassActionRow("Reader", "Global read mode, scale & controls", R.drawable.ic_book_page, accent) {
						onOpenCategory(ReaderSettingsFragment::class.java)
					}
					GlassActionRow("Sources", "Enable, disable & configure sources", R.drawable.ic_manga_source, accent) {
						onOpenCategory(SourcesSettingsFragment::class.java)
					}
					GlassActionRow("Suggestions", "Recommendations & filters", R.drawable.ic_suggestion, accent) {
						onOpenCategory(SuggestionsSettingsFragment::class.java)
					}
					GlassActionRow("New chapters & Updates", "Check frequency & tracker sources", R.drawable.ic_feed, accent) {
						onOpenCategory(TrackerSettingsFragment::class.java)
					}
				}
			}
		}

		item(key = "global_parity_data") {
			GlassCard(accentColor = secondary) {
				SectionHeading("DATA, NETWORK & SYSTEM", secondary)
				GlassActionRow("Downloads & Storage", "Save location, cache & storage usage", R.drawable.ic_download, accent) {
					onOpenCategory(DownloadsSettingsFragment::class.java)
				}
				GlassActionRow("Backup & Restore", "Local backups & periodic archive", R.drawable.ic_backup_restore, accent) {
					onOpenCategory(BackupsSettingsFragment::class.java)
				}
				GlassActionRow("Network & Proxy", "Mobile data, proxy & DNS-over-HTTPS", R.drawable.ic_web, accent) {
					onOpenCategory(NetworkSettingsFragment::class.java)
				}
				if (world == MediaWorld.COMIC) {
					GlassActionRow("Accounts & Sync", "Trackers, sync & Discord", R.drawable.ic_user, accent) {
						onOpenCategory(AccountsSettingsFragment::class.java)
					}
					GlassActionRow("Community", "Nickname, Hero avatars & comments", R.drawable.ic_comment, accent) {
						onOpenCategory(CommunitySettingsFragment::class.java)
					}
					GlassActionRow("Notifications", "Release alerts & channels", R.drawable.ic_notification, accent) {
						onOpenCategory(NotificationsSettingsFragment::class.java)
					}
					GlassActionRow("Privacy & Content", "Adult content, security & activity", R.drawable.ic_data_privacy, accent) {
						onOpenCategory(PrivacySettingsFragment::class.java)
					}
				}
				GlassActionRow(
					"Report Bug / Broken Source",
					"Auto-screenshot & route to GitHub (${world.shortLabel})",
					R.drawable.ic_alert_outline,
					Color(0xFFF5C542),
					onClick = onOpenReporter,
				)
				GlassActionRow("About YoMiTsu", "Version v${BuildConfig.VERSION_NAME}, updates & changelog", R.drawable.ic_info_outline, secondary) {
					onOpenCategory(AboutSettingsFragment::class.java)
				}
			}
		}
	}
}

@Composable
private fun SectionHeading(text: String, color: Color) {
	Text(
		text = text,
		color = color,
		fontSize = 10.5.sp,
		fontWeight = FontWeight.ExtraBold,
		letterSpacing = 1.1.sp,
		modifier = Modifier.padding(bottom = 8.dp),
	)
}

@Composable
private fun OptionPillsRow(
	label: String,
	options: List<String>,
	prefKey: String,
	defaultValue: String,
	prefs: SharedPreferences,
	accent: Color,
) {
	var selected by remember(prefKey) { mutableStateOf(prefs.getString(prefKey, defaultValue) ?: defaultValue) }
	Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
		Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
		Row(
			modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
			horizontalArrangement = Arrangement.spacedBy(6.dp),
		) {
			options.forEach { opt ->
				val active = opt == selected
				Box(
					modifier = Modifier
						.clip(CircleShape)
						.background(if (active) accent else Color(0xAA161826))
						.border(1.dp, if (active) accent else Color.White.copy(alpha = 0.16f), CircleShape)
						.clickable {
							selected = opt
							prefs.edit { putString(prefKey, opt) }
						}
						.padding(horizontal = 12.dp, vertical = 6.dp),
				) {
					Text(
						text = opt,
						color = if (active) Color(0xFF0A0A10) else Color(0xFFE0D9F0),
						fontSize = 11.5.sp,
						fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
					)
				}
			}
		}
	}
}

@Composable
private fun GlassToggleRow(
	prefs: SharedPreferences,
	prefKey: String,
	title: String,
	subtitle: String,
	defaultValue: Boolean,
	accent: Color,
) {
	var checked by remember(prefKey) { mutableStateOf(prefs.getBoolean(prefKey, defaultValue)) }
	Row(
		modifier = Modifier
			.fillMaxWidth()
			.clip(RoundedCornerShape(12.dp))
			.clickable {
				checked = !checked
				prefs.edit { putBoolean(prefKey, checked) }
			}
			.padding(vertical = 6.dp),
		verticalAlignment = Alignment.CenterVertically,
	) {
		Column(modifier = Modifier.weight(1f)) {
			Text(title, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
			Text(subtitle, color = Color(0xFFC0B9D2), fontSize = 11.sp)
		}
		Spacer(Modifier.width(8.dp))
		Switch(
			checked = checked,
			onCheckedChange = {
				checked = it
				prefs.edit { putBoolean(prefKey, it) }
			},
			colors = SwitchDefaults.colors(checkedTrackColor = accent, checkedThumbColor = Color(0xFF0A0A10)),
		)
	}
}

@Composable
private fun GlassSliderRow(
	prefs: SharedPreferences,
	prefKey: String,
	label: String,
	range: ClosedFloatingPointRange<Float>,
	defaultValue: Float,
	unit: String,
	accent: Color,
) {
	var value by remember(prefKey) { mutableFloatStateOf(prefs.getInt(prefKey, defaultValue.toInt()).toFloat().coerceIn(range)) }
	Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
		Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
			Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
			Text("${value.toInt()}$unit", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
		}
		Slider(
			value = value,
			onValueChange = { value = it },
			onValueChangeFinished = { prefs.edit { putInt(prefKey, value.toInt()) } },
			valueRange = range,
			colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
		)
	}
}

@Composable
private fun GlassActionRow(
	title: String,
	subtitle: String,
	iconRes: Int,
	accent: Color,
	tintIcon: Boolean = true,
	onClick: () -> Unit,
) {
	Row(
		modifier = Modifier
			.fillMaxWidth()
			.padding(vertical = 3.dp)
			.clip(RoundedCornerShape(14.dp))
			.background(Color(0x88151726))
			.border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
			.clickable(onClick = onClick)
			.padding(horizontal = 12.dp, vertical = 11.dp),
		verticalAlignment = Alignment.CenterVertically,
	) {
		if (tintIcon) {
			Icon(painterResource(iconRes), contentDescription = title, tint = accent, modifier = Modifier.size(22.dp))
		} else {
			Image(painterResource(iconRes), contentDescription = title, modifier = Modifier.size(24.dp).clip(CircleShape), contentScale = ContentScale.Crop)
		}
		Spacer(Modifier.width(12.dp))
		Column(modifier = Modifier.weight(1f)) {
			Text(title, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
			Text(subtitle, color = Color(0xFFBDB6D0), fontSize = 11.sp)
		}
		Text("›", color = accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
	}
}
