package io.github.yomitsuapp.yomitsu.core.theme

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.model.MediaWorld
import io.github.yomitsuapp.yomitsu.core.model.PortalWorld
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

enum class PortalShape(val id: String, val label: String) {
	CIRCLE("circle", "Circle (Round)"),
	RECTANGLE("rectangle", "Rectangle"),
	DIAMOND("diamond", "Diamond"),
	HEXAGON("hexagon", "Hexagon"),
	OCTAGON("octagon", "Octagon"),
	;

	companion object {
		fun fromId(id: String?): PortalShape =
			entries.firstOrNull { it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true) } ?: CIRCLE
	}
}

data class BrandPalette(
	val primaryHex: Long,
	val secondaryHex: Long,
	val bgTopHex: Long,
)

data class BrandPalettePreset(
	val id: String,
	val label: String,
	val palette: BrandPalette,
)

/**
 * Persists customizable multi-color logos, per-panel & global brand palettes,
 * curated character-illustration backdrops, and selectable Portal button shapes.
 */
@Singleton
class BrandThemeManager @Inject constructor(
	@ApplicationContext context: Context,
) {
	private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

	private val _portalShape = MutableStateFlow(PortalShape.fromId(prefs.getString(KEY_PORTAL_SHAPE, null)))
	val portalShape: StateFlow<PortalShape> = _portalShape.asStateFlow()

	private val _themeVersion = MutableStateFlow(0)
	val themeVersion: StateFlow<Int> = _themeVersion.asStateFlow()

	fun setPortalShape(shape: PortalShape) {
		if (_portalShape.value == shape) return
		_portalShape.value = shape
		prefs.edit { putString(KEY_PORTAL_SHAPE, shape.id) }
		_themeVersion.value += 1
	}

	fun getPanelPalette(panelId: String): BrandPalette {
		val defaults = defaultPaletteFor(panelId)
		val primary = prefs.getLong("${KEY_PRIMARY_PREFIX}${panelId}", defaults.primaryHex)
		val secondary = prefs.getLong("${KEY_SECONDARY_PREFIX}${panelId}", defaults.secondaryHex)
		val bgTop = prefs.getLong("${KEY_BG_PREFIX}${panelId}", defaults.bgTopHex)
		return BrandPalette(primaryHex = primary, secondaryHex = secondary, bgTopHex = bgTop)
	}

	fun getEffectivePalette(world: MediaWorld?): BrandPalette =
		getPanelPalette(world?.id ?: PANEL_MAIN)

	fun setPanelPalette(panelId: String, primaryHex: Long, secondaryHex: Long, bgTopHex: Long = deriveBgTop(primaryHex)) {
		prefs.edit {
			putLong("${KEY_PRIMARY_PREFIX}${panelId}", primaryHex)
			putLong("${KEY_SECONDARY_PREFIX}${panelId}", secondaryHex)
			putLong("${KEY_BG_PREFIX}${panelId}", bgTopHex)
		}
		_themeVersion.value += 1
	}

	fun resetPanelPalette(panelId: String) {
		prefs.edit {
			remove("${KEY_PRIMARY_PREFIX}${panelId}")
			remove("${KEY_SECONDARY_PREFIX}${panelId}")
			remove("${KEY_BG_PREFIX}${panelId}")
		}
		_themeVersion.value += 1
	}

	fun resetAllPalettes() {
		prefs.edit {
			for (id in ALL_PANEL_IDS) {
				remove("${KEY_PRIMARY_PREFIX}${id}")
				remove("${KEY_SECONDARY_PREFIX}${id}")
				remove("${KEY_BG_PREFIX}${id}")
			}
		}
		_themeVersion.value += 1
	}

	fun getMainBackdropIndex(): Int = prefs.getInt(KEY_MAIN_BACKDROP_IDX, 0).coerceIn(0, MAIN_BACKDROPS.lastIndex)

	fun cycleMainBackdrop(): Int {
		val next = (getMainBackdropIndex() + 1) % MAIN_BACKDROPS.size
		prefs.edit { putInt(KEY_MAIN_BACKDROP_IDX, next) }
		_themeVersion.value += 1
		return next
	}

	@DrawableRes
	fun getIllustrationForPanel(panelId: String?): Int = when (panelId) {
		MediaWorld.ONE_NOVEL.id -> R.drawable.portal_one_novel
		MediaWorld.NOVEL.id -> R.drawable.portal_novel
		MediaWorld.COMIC.id -> R.drawable.portal_comic
		MediaWorld.ANIME.id -> R.drawable.portal_anime
		MediaWorld.DONGHUA.id -> R.drawable.portal_donghua
		MediaWorld.DRAMA.id -> R.drawable.portal_drama
		PortalWorld.TRACKER.id -> R.drawable.portal_yomitsu_tracker
		"wiki", "stats" -> R.drawable.portal_yomitsu_tracker
		else -> MAIN_BACKDROPS[getMainBackdropIndex()]
	}

	@DrawableRes
	fun getIllustrationForWorld(world: MediaWorld?): Int = getIllustrationForPanel(world?.id)

	companion object {
		const val PANEL_MAIN = "main"
		const val PANEL_TRACKER = "tracker"
		private const val PREFS_NAME = "yomitsu_brand_theme_prefs"
		private const val KEY_PORTAL_SHAPE = "portal_shape"
		private const val KEY_PRIMARY_PREFIX = "palette_primary_"
		private const val KEY_SECONDARY_PREFIX = "palette_secondary_"
		private const val KEY_BG_PREFIX = "palette_bg_"
		private const val KEY_MAIN_BACKDROP_IDX = "main_backdrop_idx"

		val ALL_PANEL_IDS = listOf(
			PANEL_MAIN,
			MediaWorld.ONE_NOVEL.id,
			MediaWorld.NOVEL.id,
			MediaWorld.COMIC.id,
			MediaWorld.ANIME.id,
			MediaWorld.DONGHUA.id,
			MediaWorld.DRAMA.id,
			PANEL_TRACKER,
		)

		val MAIN_BACKDROPS = listOf(
			R.drawable.portal_yomitsu_tracker,
			R.drawable.portal_one_novel,
			R.drawable.portal_novel,
			R.drawable.portal_comic,
			R.drawable.portal_anime,
			R.drawable.portal_donghua,
			R.drawable.portal_drama,
		)

		val PRESETS = listOf(
			BrandPalettePreset("astral", "Astral Teal & Gold", BrandPalette(0xFF38BDF8L, 0xFFF5C542L, 0xFF0A1A26L)),
			BrandPalettePreset("royal_gold", "Royal Gold & Obsidian", BrandPalette(0xFFF5C542L, 0xFFFDE68AL, 0xFF1F180AL)),
			BrandPalettePreset("emerald_cyan", "Emerald-Cyan & Indigo", BrandPalette(0xFF2CE6C8L, 0xFF38BDF8L, 0xFF0B1C24L)),
			BrandPalettePreset("electric_violet", "Electric Violet & Void", BrandPalette(0xFF9D4EDDL, 0xFFC77DFFL, 0xFF140B24L)),
			BrandPalettePreset("crimson_flame", "Crimson Flame & Torii", BrandPalette(0xFFFF4D5EL, 0xFFF5C542L, 0xFF220E14L)),
			BrandPalettePreset("jade_emerald", "Jade Emerald & Celestial", BrandPalette(0xFF2ECC71L, 0xFFF5C542L, 0xFF0D2016L)),
			BrandPalettePreset("imperial_crimson", "Imperial Crimson & Amber", BrandPalette(0xFFE63946L, 0xFFF59E0BL, 0xFF241010L)),
			BrandPalettePreset("sakura_dusk", "Sakura Rose & Cyan", BrandPalette(0xFFF472B6L, 0xFF38BDF8L, 0xFF22101EL)),
		)

		fun defaultPaletteFor(panelId: String): BrandPalette = when (panelId) {
			MediaWorld.ONE_NOVEL.id -> BrandPalette(0xFFF5C542L, 0xFFFDE68AL, 0xFF1F180AL)
			MediaWorld.NOVEL.id -> BrandPalette(0xFF2CE6C8L, 0xFF38BDF8L, 0xFF0B1C24L)
			MediaWorld.COMIC.id -> BrandPalette(0xFF9D4EDDL, 0xFFC77DFFL, 0xFF140B24L)
			MediaWorld.ANIME.id -> BrandPalette(0xFFFF4D5EL, 0xFFF5C542L, 0xFF220E14L)
			MediaWorld.DONGHUA.id -> BrandPalette(0xFF2ECC71L, 0xFFF5C542L, 0xFF0D2016L)
			MediaWorld.DRAMA.id -> BrandPalette(0xFFE63946L, 0xFFF59E0BL, 0xFF241010L)
			PANEL_TRACKER -> BrandPalette(0xFF38BDF8L, 0xFFF5C542L, 0xFF0A1A26L)
			else -> BrandPalette(0xFF38BDF8L, 0xFFF5C542L, 0xFF0C1422L)
		}

		fun displayNameFor(panelId: String): String = when (panelId) {
			PANEL_MAIN -> "YoMiTsu Main Panel"
			MediaWorld.ONE_NOVEL.id -> "YoMiTsu One Novel"
			MediaWorld.NOVEL.id -> "YoMiTsu Novel"
			MediaWorld.COMIC.id -> "YoMiTsu Comic"
			MediaWorld.ANIME.id -> "YoMiTsu Anime"
			MediaWorld.DONGHUA.id -> "YoMiTsu Donghua"
			MediaWorld.DRAMA.id -> "YoMiTsu Drama"
			PANEL_TRACKER -> "YoMiTsu Tracker"
			else -> "YoMiTsu"
		}

		fun deriveBgTop(accentHex: Long): Long {
			val r = ((accentHex shr 16) and 0xFF) / 6
			val g = ((accentHex shr 8) and 0xFF) / 6
			val b = (accentHex and 0xFF) / 6
			return (0xFFL shl 24) or (r shl 16) or (g shl 8) or b
		}
	}
}
