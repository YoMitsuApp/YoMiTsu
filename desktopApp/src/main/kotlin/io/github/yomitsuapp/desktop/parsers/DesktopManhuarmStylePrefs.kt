package io.github.yomitsuapp.desktop.parsers

import io.github.yomitsuapp.desktop.model.DesktopPaths
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.awt.Font
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class DesktopManhuarmFont(val id: String, val displayName: String, val resourceFile: String)

data class DesktopManhuarmStyle(
	val pageWidthPercent: Int = 100,
	val buttonVisibility: String = "Auto-Hide",
	val autoScrollEnabled: Boolean = false,
	val autoScrollSpeedPxPerSec: Int = 60,
	val textSizePercent: Int = 100,
	val originalStyleEnabled: Boolean = true,
	val fontId: String = "anime_ace_alt",
	val textColorHex: String = "#0E0E0E",
	val outlineColorHex: String = "#FFFFFF",
	val textCase: String = "Normal",
)

object DesktopManhuarmStylePrefs {

	val FONTS: List<DesktopManhuarmFont> = listOf(
		DesktopManhuarmFont("anime_ace_alt", "Anime Ace (OFL Alt)", "anime_ace_alt.ttf"),
		DesktopManhuarmFont("bangers", "Bangers", "bangers.ttf"),
		DesktopManhuarmFont("architects_daughter", "Architects Daughter", "architects_daughter.ttf"),
		DesktopManhuarmFont("patrick_hand", "Patrick Hand", "patrick_hand.ttf"),
		DesktopManhuarmFont("permanent_marker", "Permanent Marker", "permanent_marker.ttf"),
		DesktopManhuarmFont("indie_flower", "Indie Flower", "indie_flower.ttf"),
		DesktopManhuarmFont("shadows_into_light", "Shadows Into Light", "shadows_into_light.ttf"),
		DesktopManhuarmFont("kalam", "Kalam", "kalam.ttf"),
		DesktopManhuarmFont("caveat", "Caveat", "caveat.ttf"),
		DesktopManhuarmFont("luckiest_guy", "Luckiest Guy", "luckiest_guy.ttf"),
		DesktopManhuarmFont("boogaloo", "Boogaloo", "boogaloo.ttf"),
		DesktopManhuarmFont("fredoka", "Fredoka", "fredoka.ttf"),
		DesktopManhuarmFont("gloria_hallelujah", "Gloria Hallelujah", "gloria_hallelujah.ttf"),
		DesktopManhuarmFont("comic_relief", "Comic Relief", "comic_relief.ttf"),
		DesktopManhuarmFont("noto_sans", "Noto Sans", "noto_sans.ttf"),
	)

	val BUTTON_VIS_OPTIONS = listOf("Auto-Hide", "Always Show", "Always Hide")
	val CASE_OPTIONS = listOf("Normal", "UPPERCASE", "lowercase", "Title Case")
	val TEXT_COLOR_SWATCHES = listOf("#0E0E0E", "#FFFFFF", "#FDE047", "#38BDF8", "#F472B6", "#4ADE80", "#FB923C")
	val OUTLINE_COLOR_SWATCHES = listOf("#FFFFFF", "#000000", "#1E1B4B", "#7F1D1D", "#064E3B", "#312E81")

	private val file: File get() = File(DesktopPaths.dataDir, "manhuarm_style_prefs.json")
	private val _style = MutableStateFlow(load())
	val style: StateFlow<DesktopManhuarmStyle> = _style.asStateFlow()
	private val baseFonts = ConcurrentHashMap<String, Font>()

	fun update(transform: (DesktopManhuarmStyle) -> DesktopManhuarmStyle) {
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

	fun resolveFont(fontId: String, sizePt: Float, bold: Boolean = false, italic: Boolean = false): Font {
		val opt = FONTS.firstOrNull { it.id == fontId } ?: FONTS.first()
		val base = baseFonts.getOrPut(opt.id) {
			runCatching {
				DesktopManhuarmStylePrefs::class.java.getResourceAsStream("/fonts/${opt.resourceFile}")?.use { stream ->
					Font.createFont(Font.TRUETYPE_FONT, stream)
				}
			}.getOrNull() ?: Font("SansSerif", Font.BOLD, 14)
		}
		val styleFlag = (if (bold) Font.BOLD else 0) or (if (italic) Font.ITALIC else 0)
		return base.deriveFont(styleFlag, sizePt)
	}

	fun applyCase(text: String, mode: String): String = when (mode) {
		"UPPERCASE" -> text.uppercase()
		"lowercase" -> text.lowercase()
		"Title Case" -> text.lowercase().replace(Regex("""\b([a-z])""")) { m -> m.groupValues[1].uppercase() }
		else -> text
	}

	private fun load(): DesktopManhuarmStyle = runCatching {
		if (!file.exists()) return@runCatching DesktopManhuarmStyle()
		val o = JSONObject(file.readText(Charsets.UTF_8))
		DesktopManhuarmStyle(
			pageWidthPercent = o.optInt("pageWidthPercent", 100).coerceIn(10, 200),
			buttonVisibility = o.optString("buttonVisibility", "Auto-Hide"),
			autoScrollEnabled = o.optBoolean("autoScrollEnabled", false),
			autoScrollSpeedPxPerSec = o.optInt("autoScrollSpeedPxPerSec", 60).coerceIn(10, 200),
			textSizePercent = o.optInt("textSizePercent", 100).coerceIn(50, 200),
			originalStyleEnabled = o.optBoolean("originalStyleEnabled", true),
			fontId = o.optString("fontId", "anime_ace_alt"),
			textColorHex = o.optString("textColorHex", "#0E0E0E"),
			outlineColorHex = o.optString("outlineColorHex", "#FFFFFF"),
			textCase = o.optString("textCase", "Normal"),
		)
	}.getOrDefault(DesktopManhuarmStyle())

	private fun save(s: DesktopManhuarmStyle) {
		runCatching {
			file.parentFile?.mkdirs()
			file.writeText(
				JSONObject()
					.put("pageWidthPercent", s.pageWidthPercent)
					.put("buttonVisibility", s.buttonVisibility)
					.put("autoScrollEnabled", s.autoScrollEnabled)
					.put("autoScrollSpeedPxPerSec", s.autoScrollSpeedPxPerSec)
					.put("textSizePercent", s.textSizePercent)
					.put("originalStyleEnabled", s.originalStyleEnabled)
					.put("fontId", s.fontId)
					.put("textColorHex", s.textColorHex)
					.put("outlineColorHex", s.outlineColorHex)
					.put("textCase", s.textCase)
					.toString(),
				Charsets.UTF_8,
			)
		}
	}
}
