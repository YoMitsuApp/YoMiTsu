package io.github.yomitsuapp.yomitsu.settings.panel

import android.content.Intent
import android.os.Bundle
import androidx.core.os.bundleOf
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import androidx.preference.SeekBarPreference
import androidx.preference.SwitchPreferenceCompat
import dagger.hilt.android.AndroidEntryPoint
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.model.MediaWorld
import io.github.yomitsuapp.yomitsu.core.prefs.MediaPanelStore
import io.github.yomitsuapp.yomitsu.core.ui.BasePreferenceFragment
import io.github.yomitsuapp.yomitsu.settings.reader.ReaderTapGridConfigActivity
import javax.inject.Inject

/**
 * Native Kotatsu-Redo style `PreferenceFragmentCompat` cloned and tailored exclusively for a
 * single [MediaWorld]. Every preference is persisted under a world-prefixed key
 * (`comic_*`, `novel_*`, `one_novel_*`, `anime_*`, `donghua_*`, `drama_*`) so worlds never collide.
 */
@AndroidEntryPoint
class PanelSettingsFragment : BasePreferenceFragment(R.string.settings) {

	@Inject
	lateinit var mediaPanelStore: MediaPanelStore

	private val world: MediaWorld by lazy {
		MediaWorld.fromId(arguments?.getString(ARG_WORLD_ID)) ?: MediaWorld.COMIC
	}

	override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
		val ctx = requireContext()
		val screen = preferenceManager.createPreferenceScreen(ctx)
		screen.title = "${world.headerTitle} Settings"
		when (world) {
			MediaWorld.COMIC -> populateComicPreferences(screen)
			MediaWorld.NOVEL, MediaWorld.ONE_NOVEL -> populateNovelPreferences(screen)
			MediaWorld.ANIME, MediaWorld.DONGHUA, MediaWorld.DRAMA -> populateVideoPreferences(screen)
		}
		preferenceScreen = screen
	}

	override fun onResume() {
		super.onResume()
		activity?.title = "${world.headerTitle} Settings"
		view?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
		listView?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
		activity?.findViewById<android.view.ViewGroup>(android.R.id.content)?.let { content ->
			io.github.yomitsuapp.yomitsu.core.ui.theme.GlassViewBackdrop.attach(
				content,
				world.illustrationRes,
				world.accentHex.toInt(),
				scrimAlpha = 195,
			)
		}
	}

	private fun key(suffix: String): String = "${world.prefPrefix}$suffix"

	private fun populateComicPreferences(screen: PreferenceScreen) {
		val ctx = requireContext()
		val readerCat = PreferenceCategory(ctx).apply { title = "Comic Reader" }
		screen.addPreference(readerCat)
		readerCat.addPreference(
			listPref(key("reading_mode"), "Default reading mode", arrayOf("Webtoon", "RTL", "LTR", "Vertical"), "Webtoon"),
		)
		readerCat.addPreference(
			listPref(key("scale_mode"), "Scale mode", arrayOf("Fit width", "Fit height", "Fit screen", "Original"), "Fit width"),
		)
		readerCat.addPreference(switchPref(key("auto_crop"), "Auto border-crop", "Trim blank white/black page margins automatically", false))
		readerCat.addPreference(switchPref(key("webtoon_gaps"), "Webtoon page gaps", "Keep subtle spacing between vertical strips", false))
		readerCat.addPreference(
			Preference(ctx).apply {
				key = key("tap_zones")
				title = "3×3 Tap-zone editor"
				summary = "Customize reader tap actions for ${world.shortLabel}"
				icon = ctx.getDrawable(R.drawable.ic_grid)
				setOnPreferenceClickListener {
					startActivity(Intent(ctx, ReaderTapGridConfigActivity::class.java))
					true
				}
			},
		)
		readerCat.addPreference(switchPref(key("volume_paging"), "Volume-key paging", "Turn comic pages with hardware volume buttons", false))
		readerCat.addPreference(switchPref(key("auto_next_chapter"), "Seamless auto-next chapter", "Continue scrolling into the next chapter automatically", true))
		readerCat.addPreference(
			listPref(key("preload_buffer"), "Preload pages buffer", arrayOf("3 pages", "5 pages", "8 pages", "12 pages"), "5 pages"),
		)

		val extraCat = PreferenceCategory(ctx).apply { title = "Translation & Visibility" }
		screen.addPreference(extraCat)
		extraCat.addPreference(
			listPref(key("translator_lang"), "Live Comic Translator target", arrayOf("English", "Japanese", "Korean", "Chinese", "Spanish", "Indonesian"), "English"),
		)
		extraCat.addPreference(
			switchPref(key("show_18plus"), "Comic 18+ section visibility", "Allow switching to 18+ comic sources (subject to global Hide 18+)", mediaPanelStore.comicShow18Plus.value).apply {
				setOnPreferenceChangeListener { _, newValue ->
					mediaPanelStore.setComicShow18Plus(newValue == true)
					true
				}
			},
		)
	}

	private fun populateNovelPreferences(screen: PreferenceScreen) {
		val ctx = requireContext()
		val typeCat = PreferenceCategory(ctx).apply { title = "${world.shortLabel} Typography & Theme" }
		screen.addPreference(typeCat)
		typeCat.addPreference(
			listPref(key("font_family"), "Font family", arrayOf("Serif", "Sans", "Mono", "Bookerly", "Custom Imported"), "Serif"),
		)
		typeCat.addPreference(
			Preference(ctx).apply {
				key = key("font_import")
				title = "Import custom font (.ttf / .otf)"
				summary = "Use your own local typeface inside ${world.shortLabel}"
				icon = ctx.getDrawable(R.drawable.ic_book_page)
			},
		)
		typeCat.addPreference(
			SeekBarPreference(ctx).apply {
				key = key("font_size")
				title = "Font size (sp)"
				min = 12
				max = 32
				setDefaultValue(18)
				showSeekBarValue = true
			},
		)
		typeCat.addPreference(
			SeekBarPreference(ctx).apply {
				key = key("line_spacing")
				title = "Line spacing (%)"
				min = 110
				max = 220
				setDefaultValue(150)
				showSeekBarValue = true
			},
		)
		typeCat.addPreference(
			SeekBarPreference(ctx).apply {
				key = key("horiz_margins")
				title = "Horizontal margins (dp)"
				min = 8
				max = 48
				setDefaultValue(20)
				showSeekBarValue = true
			},
		)
		typeCat.addPreference(
			listPref(key("reader_theme"), "Reader theme", arrayOf("Paper", "Sepia", "Dark", "AMOLED"), "Dark"),
		)
		typeCat.addPreference(
			listPref(key("page_mode"), "Scroll vs. Paged mode", arrayOf("Continuous Scroll", "Paged Horizontal"), "Continuous Scroll"),
		)

		val toolsCat = PreferenceCategory(ctx).apply { title = "TTS, Translation & Export" }
		screen.addPreference(toolsCat)
		toolsCat.addPreference(listPref(key("tts_voice"), "TTS voice", arrayOf("System Default", "Neural", "Calm"), "System Default"))
		toolsCat.addPreference(listPref(key("tts_speed"), "TTS speed", arrayOf("0.75x", "1.0x", "1.25x", "1.5x", "2.0x"), "1.0x"))
		toolsCat.addPreference(listPref(key("tts_pitch"), "TTS pitch", arrayOf("0.8x", "1.0x", "1.2x"), "1.0x"))
		toolsCat.addPreference(listPref(key("translator_lang"), "Live Google Translator target", arrayOf("English", "Spanish", "French", "German", "Indonesian", "Hindi"), "English"))
		toolsCat.addPreference(switchPref(key("bilingual_mode"), "Bilingual mode", "Display original and translated paragraphs side by side", false))
		toolsCat.addPreference(listPref(key("epub_export"), ".epub export options", arrayOf("Include covers & CSS", "Text only (Compact)"), "Include covers & CSS"))
	}

	private fun populateVideoPreferences(screen: PreferenceScreen) {
		val ctx = requireContext()
		val playCat = PreferenceCategory(ctx).apply { title = "${world.shortLabel} Playback (Media3)" }
		screen.addPreference(playCat)
		playCat.addPreference(listPref(key("video_quality"), "Default video resolution", arrayOf("1080p", "720p", "480p", "Auto"), "Auto"))
		playCat.addPreference(listPref(key("playback_speed"), "Default playback speed", arrayOf("0.75x", "1.0x", "1.25x", "1.5x", "2.0x"), "1.0x"))
		playCat.addPreference(listPref(key("double_tap_seek"), "Double-tap seek duration", arrayOf("5s", "10s", "15s"), "10s"))
		playCat.addPreference(switchPref(key("auto_next_episode"), "Auto-play next episode", "Start the next episode automatically when current finishes", true))
		playCat.addPreference(listPref(key("decoder_pref"), "Hardware / Software decoder", arrayOf("Auto (Hardware first)", "Hardware only", "Software fallback"), "Auto (Hardware first)"))

		val subCat = PreferenceCategory(ctx).apply { title = "Subtitles, Storage & External Player" }
		screen.addPreference(subCat)
		subCat.addPreference(listPref(key("sub_size"), "Subtitle size", arrayOf("Small", "Normal", "Large", "Extra Large"), "Normal"))
		subCat.addPreference(listPref(key("sub_color"), "Subtitle color", arrayOf("White", "Yellow", "Cyan"), "White"))
		subCat.addPreference(listPref(key("sub_bg"), "Subtitle background styling", arrayOf("None (Outlined)", "Semi-transparent box", "Solid black box"), "None (Outlined)"))
		subCat.addPreference(
			Preference(ctx).apply {
				key = key("download_dir")
				title = "Direct storage download directory"
				summary = "Movies/YoMiTsu/${world.id}"
				icon = ctx.getDrawable(R.drawable.ic_download)
			},
		)
		subCat.addPreference(listPref(key("external_player"), "External player fallback", arrayOf("Built-in Media3", "MPV", "VLC", "MX Player"), "Built-in Media3"))
	}

	private fun listPref(prefKey: String, title: String, entries: Array<String>, default: String): ListPreference =
		ListPreference(requireContext()).apply {
			key = prefKey
			this.title = title
			this.entries = entries
			this.entryValues = entries
			setDefaultValue(default)
			summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
		}

	private fun switchPref(prefKey: String, title: String, summary: String, default: Boolean): SwitchPreferenceCompat =
		SwitchPreferenceCompat(requireContext()).apply {
			key = prefKey
			this.title = title
			this.summary = summary
			setDefaultValue(default)
		}

	companion object {
		const val ARG_WORLD_ID = "arg_world_id"

		fun newInstance(world: MediaWorld): PanelSettingsFragment =
			PanelSettingsFragment().apply {
				arguments = bundleOf(ARG_WORLD_ID to world.id)
			}
	}
}
