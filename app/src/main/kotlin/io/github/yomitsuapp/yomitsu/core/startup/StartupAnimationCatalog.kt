package io.github.yomitsuapp.yomitsu.core.startup

import androidx.annotation.DrawableRes
import io.github.yomitsuapp.yomitsu.R

data class StartupAnimationEntry(
	val id: String,
	val title: String,
	val subtitle: String,
	val accentHex: Long,
	val secondaryHex: Long,
	val bgTopHex: Long = 0xFF07060E,
	val bgBottomHex: Long = 0xFF0D0A1A,
	@DrawableRes val previewIconRes: Int = R.drawable.ic_neko_digital_neko,
	val isDefault: Boolean = false,
	val isLightweight: Boolean = false,
)

/**
 * 10 smooth dark-purple cyber-cat animated splash screen presets (`6–10s`, configurable).
 *
 * Strict mascot rules: sleek obsidian-black cyber-cat with pointed ears, glowing violet eyes,
 * and slender tail — NO glasses/visors and NO signal wave signs above the ears.
 */
object StartupAnimationCatalog {

	val entries: List<StartupAnimationEntry> = listOf(
		StartupAnimationEntry(
			id = "book_to_phone",
			title = "Book-to-Phone Switch",
			subtitle = "Reads a glowing book, glances side-to-side, snaps it shut & pulls out a phone",
			accentHex = 0xFF8B5CF6,
			secondaryHex = 0xFFC084FC,
			isDefault = true,
		),
		StartupAnimationEntry(
			id = "hologram_manga_scroll",
			title = "Hologram Manga Scroll",
			subtitle = "Floating translucent violet manga panels drifting past the cyber-cat",
			accentHex = 0xFFA855F7,
			secondaryHex = 0xFFC084FC,
		),
		StartupAnimationEntry(
			id = "midnight_neon_torii",
			title = "Midnight Neon Torii",
			subtitle = "Glowing violet Torii gate under moonlight behind the perched cyber-cat",
			accentHex = 0xFF8B5CF6,
			secondaryHex = 0xFFA855F7,
		),
		StartupAnimationEntry(
			id = "starlight_archive",
			title = "Starlight Archive",
			subtitle = "Constellation library shelves & rising violet stardust sparkles",
			accentHex = 0xFF7C3AED,
			secondaryHex = 0xFFC084FC,
		),
		StartupAnimationEntry(
			id = "amethyst_sakura_drift",
			title = "Amethyst Sakura Drift",
			subtitle = "Luminous amethyst-violet petals floating across the obsidian cosmos",
			accentHex = 0xFFA855F7,
			secondaryHex = 0xFFD8B4FE,
		),
		StartupAnimationEntry(
			id = "abyssal_cat_emblem",
			title = "Abyssal Cat Emblem",
			subtitle = "Spinning arcane violet crest revealing the obsidian cyber-cat silhouette",
			accentHex = 0xFF8B5CF6,
			secondaryHex = 0xFFC084FC,
			isLightweight = true,
		),
		StartupAnimationEntry(
			id = "eight_world_portal",
			title = "8-World Portal Spin",
			subtitle = "Eight glowing violet orbital nodes circling the YoMiTsu cyber-cat core",
			accentHex = 0xFF9333EA,
			secondaryHex = 0xFFC084FC,
		),
		StartupAnimationEntry(
			id = "rainy_neo_rooftop",
			title = "Rainy Neo-Rooftop",
			subtitle = "Diagonal neon-purple rain streaks over a midnight rooftop skyline",
			accentHex = 0xFF7C3AED,
			secondaryHex = 0xFFA855F7,
		),
		StartupAnimationEntry(
			id = "celestial_spirit_scroll",
			title = "Celestial Spirit Scroll",
			subtitle = "Unfurling violet spirit ribbons orbiting smoothly around the reading cat",
			accentHex = 0xFF8B5CF6,
			secondaryHex = 0xFFD8B4FE,
		),
		StartupAnimationEntry(
			id = "pure_amoled_obsidian",
			title = "Pure AMOLED Obsidian",
			subtitle = "True #000000 backdrop with subtle breathing violet eyes & tail sweep",
			accentHex = 0xFF8B5CF6,
			secondaryHex = 0xFFC084FC,
			bgTopHex = 0xFF000000,
			bgBottomHex = 0xFF030207,
			isLightweight = true,
		),
	)

	val defaultAnimation: StartupAnimationEntry = entries.first()

	fun findById(id: String?): StartupAnimationEntry {
		if (id.isNullOrBlank()) return defaultAnimation
		entries.firstOrNull { it.id == id }?.let { return it }
		// Gracefully migrate legacy v5.0.0–v5.0.5 icon-animation IDs onto the 10 cyber-cat presets
		val mapped = when {
			"torii" in id || "shrine" in id || "pagoda" in id -> "midnight_neon_torii"
			"sakura" in id || "blossom" in id -> "amethyst_sakura_drift"
			"portal" in id -> "eight_world_portal"
			"library" in id || "scholar" in id || "archive" in id -> "starlight_archive"
			"manga" in id || "hoodie" in id -> "hologram_manga_scroll"
			"crest" in id || "emblem" in id -> "abyssal_cat_emblem"
			"window" in id || "rain" in id || "neon" in id -> "rainy_neo_rooftop"
			"silent" in id || "cloud" in id || "moonlight" in id -> "pure_amoled_obsidian"
			"melody" in id || "lo_fi" in id || "audio" in id -> "celestial_spirit_scroll"
			else -> "book_to_phone"
		}
		return entries.firstOrNull { it.id == mapped } ?: defaultAnimation
	}
}
