package io.github.yomitsuapp.yomitsu.reader.domain

import android.content.Context
import android.graphics.Typeface
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class ManhuarmFontOption(
	val id: String,
	val displayName: String,
	val assetFile: String,
)

enum class ManhuarmButtonVisibility(val label: String) {
	AUTO_HIDE("Auto-Hide"),
	ALWAYS_SHOW("Always Show"),
	ALWAYS_HIDE("Always Hide"),
}

enum class ManhuarmTextCase(val label: String) {
	NORMAL("Normal"),
	UPPERCASE("UPPERCASE"),
	LOWERCASE("lowercase"),
	TITLE_CASE("Title Case"),
}

data class ManhuarmReaderStyle(
	val pageWidthPercent: Int = 100,        // 10..200
	val buttonVisibility: ManhuarmButtonVisibility = ManhuarmButtonVisibility.AUTO_HIDE,
	val autoScrollEnabled: Boolean = false,
	val autoScrollSpeedPxPerSec: Int = 60,  // 10..200
	val textSizePercent: Int = 100,         // 50..200
	val originalStyleEnabled: Boolean = true,
	val fontId: String = "anime_ace_alt",
	val textColorHex: String = "#0E0E0E",
	val outlineColorHex: String = "#FFFFFF",
	val textCase: ManhuarmTextCase = ManhuarmTextCase.NORMAL,
)

/**
 * Persistent style preferences for the **Manhuarm-only** floating gear (`⚙️`) drawer matching
 * `manhuarm.com`'s reader controls (`Page Width`, `Button Visibility`, `Auto Scroll`, `Text Size`,
 * `Original Style`, `Font` [15 bundled open-source `.ttf` faces], `Text Color`, `Outline Color`, `Case`).
 */
@Singleton
class ManhuarmStylePrefs @Inject constructor(
	@ApplicationContext private val context: Context,
) {
	private val prefs by lazy { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
	private val _style = MutableStateFlow(load())
	val style: StateFlow<ManhuarmReaderStyle> = _style.asStateFlow()

	private val typefaceCache = ConcurrentHashMap<String, Typeface>()

	fun update(transform: (ManhuarmReaderStyle) -> ManhuarmReaderStyle) {
		val next = transform(_style.value).let {
			it.copy(
				pageWidthPercent = it.pageWidthPercent.coerceIn(10, 200),
				autoScrollSpeedPxPerSec = it.autoScrollSpeedPxPerSec.coerceIn(10, 200),
				textSizePercent = it.textSizePercent.coerceIn(50, 200),
			)
		}
		_style.value = next
		save(next)
	}

	fun resolveTypeface(fontId: String, bold: Boolean = false, italic: Boolean = false): Typeface {
		val opt = FONTS.firstOrNull { it.id == fontId } ?: FONTS.first()
		val base = typefaceCache.getOrPut(opt.id) {
			runCatching {
				Typeface.createFromAsset(context.assets, "fonts/${opt.assetFile}")
			}.getOrElse {
				Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
			}
		}
		val styleFlag = when {
			bold && italic -> Typeface.BOLD_ITALIC
			bold -> Typeface.BOLD
			italic -> Typeface.ITALIC
			else -> Typeface.NORMAL
		}
		return if (styleFlag == Typeface.NORMAL) base else Typeface.create(base, styleFlag)
	}

	private fun load(): ManhuarmReaderStyle = ManhuarmReaderStyle(
		pageWidthPercent = prefs.getInt("page_width", 100).coerceIn(10, 200),
		buttonVisibility = ManhuarmButtonVisibility.entries.firstOrNull {
			it.name == prefs.getString("btn_vis", ManhuarmButtonVisibility.AUTO_HIDE.name)
		} ?: ManhuarmButtonVisibility.AUTO_HIDE,
		autoScrollEnabled = prefs.getBoolean("auto_scroll_on", false),
		autoScrollSpeedPxPerSec = prefs.getInt("auto_scroll_px", 60).coerceIn(10, 200),
		textSizePercent = prefs.getInt("text_size", 100).coerceIn(50, 200),
		originalStyleEnabled = prefs.getBoolean("original_style", true),
		fontId = prefs.getString("font_id", "anime_ace_alt").orEmpty().ifBlank { "anime_ace_alt" },
		textColorHex = prefs.getString("text_color", "#0E0E0E").orEmpty().ifBlank { "#0E0E0E" },
		outlineColorHex = prefs.getString("outline_color", "#FFFFFF").orEmpty().ifBlank { "#FFFFFF" },
		textCase = ManhuarmTextCase.entries.firstOrNull {
			it.name == prefs.getString("text_case", ManhuarmTextCase.NORMAL.name)
		} ?: ManhuarmTextCase.NORMAL,
	)

	private fun save(s: ManhuarmReaderStyle) {
		prefs.edit()
			.putInt("page_width", s.pageWidthPercent)
			.putString("btn_vis", s.buttonVisibility.name)
			.putBoolean("auto_scroll_on", s.autoScrollEnabled)
			.putInt("auto_scroll_px", s.autoScrollSpeedPxPerSec)
			.putInt("text_size", s.textSizePercent)
			.putBoolean("original_style", s.originalStyleEnabled)
			.putString("font_id", s.fontId)
			.putString("text_color", s.textColorHex)
			.putString("outline_color", s.outlineColorHex)
			.putString("text_case", s.textCase.name)
			.apply()
	}

	companion object {
		private const val PREFS_NAME = "manhuarm_reader_style_prefs"

		/**
		 * 15 bundled open-source comic/manga `.ttf` fonts under `assets/fonts/` (Android) and
		 * `resources/fonts/` (Desktop). `Anime Ace` maps to bundled open-source `ComicNeue-Bold.ttf`
		 * because `manhuarm.com` gated direct font bundle inspection behind an interactive CAPTCHA.
		 */
		val FONTS: List<ManhuarmFontOption> = listOf(
			ManhuarmFontOption("anime_ace_alt", "Anime Ace (OFL Alt)", "anime_ace_alt.ttf"),
			ManhuarmFontOption("bangers", "Bangers", "bangers.ttf"),
			ManhuarmFontOption("architects_daughter", "Architects Daughter", "architects_daughter.ttf"),
			ManhuarmFontOption("patrick_hand", "Patrick Hand", "patrick_hand.ttf"),
			ManhuarmFontOption("permanent_marker", "Permanent Marker", "permanent_marker.ttf"),
			ManhuarmFontOption("indie_flower", "Indie Flower", "indie_flower.ttf"),
			ManhuarmFontOption("shadows_into_light", "Shadows Into Light", "shadows_into_light.ttf"),
			ManhuarmFontOption("kalam", "Kalam", "kalam.ttf"),
			ManhuarmFontOption("caveat", "Caveat", "caveat.ttf"),
			ManhuarmFontOption("luckiest_guy", "Luckiest Guy", "luckiest_guy.ttf"),
			ManhuarmFontOption("boogaloo", "Boogaloo", "boogaloo.ttf"),
			ManhuarmFontOption("fredoka", "Fredoka", "fredoka.ttf"),
			ManhuarmFontOption("gloria_hallelujah", "Gloria Hallelujah", "gloria_hallelujah.ttf"),
			ManhuarmFontOption("comic_relief", "Comic Relief", "comic_relief.ttf"),
			ManhuarmFontOption("noto_sans", "Noto Sans", "noto_sans.ttf"),
		)

		val TEXT_COLOR_SWATCHES = listOf("#0E0E0E", "#FFFFFF", "#1F2937", "#DC2626", "#2563EB", "#9333EA", "#059669", "#D97706")
		val OUTLINE_COLOR_SWATCHES = listOf("#FFFFFF", "#000000", "#FEF08A", "#BFDBFE", "#FBCFE8", "#A7F3D0")

		fun applyCase(text: String, mode: ManhuarmTextCase): String = when (mode) {
			ManhuarmTextCase.NORMAL -> text
			ManhuarmTextCase.UPPERCASE -> text.uppercase()
			ManhuarmTextCase.LOWERCASE -> text.lowercase()
			ManhuarmTextCase.TITLE_CASE -> text.lowercase().replace(Regex("""\b([a-z])""")) { m ->
				m.groupValues[1].uppercase()
			}
		}

		fun isManhuarmSource(sourceName: String?): Boolean =
			sourceName?.contains("MANHUARM", ignoreCase = true) == true
	}
}
