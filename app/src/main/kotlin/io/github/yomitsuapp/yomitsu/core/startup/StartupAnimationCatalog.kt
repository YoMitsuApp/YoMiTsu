package io.github.yomitsuapp.yomitsu.core.startup

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.sponsors.SponsorManager
import java.util.concurrent.ConcurrentHashMap

data class EyeBounds(
	val cx: Float,
	val cy: Float,
	val width: Float,
	val height: Float,
)

data class StartupAnimationEntry(
	val id: String,
	val title: String,
	val subtitle: String,
	val accentHex: Long,
	val secondaryHex: Long,
	val bgTopHex: Long = 0xFF07060E,
	val bgBottomHex: Long = 0xFF0D0A1A,
	@DrawableRes val drawableRes: Int,
	@DrawableRes val secondaryDrawableRes: Int? = null,
	val leftEye: EyeBounds = DEFAULT_LEFT_EYE,
	val rightEye: EyeBounds = DEFAULT_RIGHT_EYE,
	val eyelidHex: Long = 0xFF14111E,
	val beatCaptions: List<String> = listOf(
		"Summoning the cosmos...",
		"Syncing your 8 worlds...",
		"Track • Read • Watch • Enjoy",
	),
	val isDefault: Boolean = false,
	val isLightweight: Boolean = false,
	val isSponsorExclusive: Boolean = false,
	val ambientMode: String = "cosmos",
	val showEyelids: Boolean = true,
) {
	companion object {
		val DEFAULT_LEFT_EYE = EyeBounds(cx = 0.405f, cy = 0.375f, width = 0.086f, height = 0.062f)
		val DEFAULT_RIGHT_EYE = EyeBounds(cx = 0.592f, cy = 0.374f, width = 0.118f, height = 0.066f)
	}
}

/**
 * Process-local async pre-decode cache so the active 3D cyber-cat WebP frame renders in `0ms`
 * on cold start without blocking the main thread or flashing a black frame.
 */
object SplashBitmapCache {
	private val cache = ConcurrentHashMap<Int, Bitmap>()

	fun get(@DrawableRes resId: Int): Bitmap? = cache[resId]?.takeIf { !it.isRecycled }

	fun preloadSync(context: Context, entry: StartupAnimationEntry): Bitmap? =
		decodeAndStore(context, entry.drawableRes)

	fun preload(context: Context, entry: StartupAnimationEntry) {
		decodeAndStore(context, entry.drawableRes)
		entry.secondaryDrawableRes?.let { decodeAndStore(context, it) }
	}

	private fun decodeAndStore(context: Context, @DrawableRes resId: Int): Bitmap? {
		cache[resId]?.takeIf { !it.isRecycled }?.let { return it }
		return runCatching {
			val opts = BitmapFactory.Options().apply {
				inPreferredConfig = Bitmap.Config.ARGB_8888
				inScaled = false
			}
			BitmapFactory.decodeResource(context.resources, resId, opts)?.also { bmp ->
				cache[resId] = bmp
			}
		}.getOrNull()
	}
}

/**
 * 15 3D/4D Pixar-style dark-purple cyber-cat animated splash screen presets (`6–10s`, configurable).
 *
 * Strict mascot rules: volumetric obsidian-black fur, pointed ears, glossy purple eyes,
 * every device angled toward the cat's face — NO glasses/visors and NO ear signal antennas.
 */
object StartupAnimationCatalog {

	val entries: List<StartupAnimationEntry> = listOf(
		StartupAnimationEntry(
			id = "dragon_hoodie_speed",
			title = "Dragon Hoodie Turbo Cat",
			subtitle = "Comical anime cat in green dragon hoodie & tech goggles blasting through on a rocket scroll",
			accentHex = 0xFF38BDF8,
			secondaryHex = 0xFFC084FC,
			bgTopHex = 0xFF0A0D18,
			bgBottomHex = 0xFF0D0919,
			drawableRes = R.drawable.splash_v539_dragon_rocket,
			beatCaptions = listOf(
				"Hyper-speed loading... Hold on tight!",
				"Syncing 1,500+ worlds...",
				"Ready!",
			),
			isDefault = true,
			ambientMode = "cosmos",
			showEyelids = false,
		),
		StartupAnimationEntry(
			id = "dragon_sword_boost",
			title = "Dragon Sword Overdrive",
			subtitle = "Wide-eyed goggles cat riding a glowing rune blade straight into your library",
			accentHex = 0xFF22D3EE,
			secondaryHex = 0xFFA855F7,
			bgTopHex = 0xFF0A0D18,
			bgBottomHex = 0xFF0E091A,
			drawableRes = R.drawable.splash_v539_dragon_sword,
			beatCaptions = listOf(
				"Hyper-speed loading... Hold on tight!",
				"Igniting rune sword...",
				"Let's go!",
			),
			ambientMode = "cosmos",
			showEyelids = false,
		),
		StartupAnimationEntry(
			id = "boba_scroll_cat",
			title = "Boba & Jade Scroll Cat",
			subtitle = "Chill calico cultivation cat sipping boba tea beside a glowing jade scroll",
			accentHex = 0xFF2CE6C8,
			secondaryHex = 0xFFF5C542,
			bgTopHex = 0xFF0B111B,
			bgBottomHex = 0xFF0D0A18,
			drawableRes = R.drawable.splash_v539_boba_scroll,
			beatCaptions = listOf(
				"Summoning 1,500+ realms...",
				"Optimizing high-speed feeds...",
				"Ready to launch!",
			),
			ambientMode = "gold_spirit",
			showEyelids = false,
		),
		StartupAnimationEntry(
			id = "phone_surf_cat",
			title = "Turbo Phone Surfer",
			subtitle = "Headband cat surfing a blazing rune smartphone straight into YoMiTsu",
			accentHex = 0xFF38BDF8,
			secondaryHex = 0xFFF59E0B,
			bgTopHex = 0xFF080D16,
			bgBottomHex = 0xFF0B0A14,
			drawableRes = R.drawable.splash_v539_phone_surf,
			beatCaptions = listOf(
				"Hyper-speed loading...",
				"Catching latest chapters...",
				"99% Ready!",
			),
			ambientMode = "cosmos",
			showEyelids = false,
		),
		StartupAnimationEntry(
			id = "popcorn_tablet_cat",
			title = "Popcorn Tablet Cat",
			subtitle = "3D calico cat losing its mind over popping comic panels and buttery popcorn",
			accentHex = 0xFFC084FC,
			secondaryHex = 0xFFFBBF24,
			bgTopHex = 0xFF090D16,
			bgBottomHex = 0xFF100A1B,
			drawableRes = R.drawable.splash_v539_popcorn_tablet,
			beatCaptions = listOf(
				"Popping fresh chapters...",
				"Loading your shelf...",
				"Enjoy!",
			),
			ambientMode = "cosmos",
			showEyelids = false,
		),
		StartupAnimationEntry(
			id = "gamer_translate_cat",
			title = "Translating Gamer Cat",
			subtitle = "Headset cat furiously typing live bubble translations at max speed",
			accentHex = 0xFF38BDF8,
			secondaryHex = 0xFF8B5CF6,
			bgTopHex = 0xFF0A0D18,
			bgBottomHex = 0xFF0D0A1A,
			drawableRes = R.drawable.splash_v539_gamer_translate,
			beatCaptions = listOf(
				"Translating bubbles...",
				"Warming OCR engine...",
				"Ready!",
			),
			ambientMode = "rain_cyan",
			showEyelids = false,
		),
		StartupAnimationEntry(
			id = "book_to_phone",
			title = "Book-to-Phone Switch",
			subtitle = "Signature cyber-vest cat reads a glowing tome, blinks, then switches to a phone",
			accentHex = 0xFF8B5CF6,
			secondaryHex = 0xFFC084FC,
			drawableRes = R.drawable.splash_cybercat_01_book,
			secondaryDrawableRes = R.drawable.splash_cybercat_01_phone,
			beatCaptions = listOf(
				"Opening the archive...",
				"Wait — switching to YoMiTsu!",
				"Track • Read • Watch • Enjoy",
			),
			ambientMode = "cosmos",
		),
		StartupAnimationEntry(
			id = "santa_cyber_cat",
			title = "Santa Cyber-Cat Holiday",
			subtitle = "Sponsor-exclusive velvet Santa coat with golden snow bokeh & purple phone glow",
			accentHex = 0xFFEF4444,
			secondaryHex = 0xFFFBBF24,
			drawableRes = R.drawable.splash_cybercat_02_santa_switch,
			beatCaptions = listOf(
				"Delivering holiday chapters...",
				"Cozy winter night scrolling...",
				"Thank you, YoMiTsu Sponsor!",
			),
			isSponsorExclusive = true,
			ambientMode = "snow_gold",
		),
		StartupAnimationEntry(
			id = "santa_cozy_laptop",
			title = "Santa Cozy Laptop",
			subtitle = "Festive red fur-trimmed Santa coat catching warm amber laptop glow in deep space",
			accentHex = 0xFFDC2626,
			secondaryHex = 0xFFF59E0B,
			drawableRes = R.drawable.splash_cybercat_03_santa_laptop,
			beatCaptions = listOf(
				"Warming up the cozy desk...",
				"Syncing winter releases...",
				"Track • Read • Watch • Enjoy",
			),
			ambientMode = "snow_gold",
		),
		StartupAnimationEntry(
			id = "neon_streetwear_hoodie",
			title = "Neon Streetwear Cyan",
			subtitle = "Cyan-rimmed midnight cyber lighting with drifting neo-city rain streaks",
			accentHex = 0xFF06B6D4,
			secondaryHex = 0xFFA855F7,
			drawableRes = R.drawable.splash_cybercat_04_hoodie,
			beatCaptions = listOf(
				"Tuning into midnight beats...",
				"Loading neon streams...",
				"Track • Read • Watch • Enjoy",
			),
			ambientMode = "rain_cyan",
		),
		StartupAnimationEntry(
			id = "arcane_mage_cloak",
			title = "Arcane Violet Mage",
			subtitle = "Starry violet wizard hat & rune cloak levitating beside a glowing spellbook",
			accentHex = 0xFFA855F7,
			secondaryHex = 0xFFD8B4FE,
			drawableRes = R.drawable.splash_cybercat_05_mage,
			leftEye = EyeBounds(cx = 0.352f, cy = 0.415f, width = 0.104f, height = 0.068f),
			rightEye = EyeBounds(cx = 0.584f, cy = 0.416f, width = 0.120f, height = 0.070f),
			beatCaptions = listOf(
				"Casting the reading spell...",
				"Conjuring 8 realms...",
				"Track • Read • Watch • Enjoy",
			),
			ambientMode = "arcane",
		),
		StartupAnimationEntry(
			id = "midnight_samurai_kimono",
			title = "Midnight Samurai Kimono",
			subtitle = "Floral amethyst kimono reading an ancient scroll beneath drifting sakura petals",
			accentHex = 0xFFEC4899,
			secondaryHex = 0xFFC084FC,
			drawableRes = R.drawable.splash_cybercat_06_samurai,
			leftEye = EyeBounds(cx = 0.342f, cy = 0.366f, width = 0.104f, height = 0.064f),
			rightEye = EyeBounds(cx = 0.568f, cy = 0.370f, width = 0.122f, height = 0.068f),
			beatCaptions = listOf(
				"Unfurling the ancient scroll...",
				"Sakura petals in motion...",
				"Track • Read • Watch • Enjoy",
			),
			ambientMode = "sakura",
		),
		StartupAnimationEntry(
			id = "cosmic_space_cadet",
			title = "Cosmic Space-Cadet",
			subtitle = "Star-dusted deep-cyan nebula aura hovering beside floating cosmic tomes",
			accentHex = 0xFF38BDF8,
			secondaryHex = 0xFFC084FC,
			drawableRes = R.drawable.splash_cybercat_07_space,
			beatCaptions = listOf(
				"Entering low-orbit cosmos...",
				"Scanning distant worlds...",
				"Track • Read • Watch • Enjoy",
			),
			ambientMode = "starlight",
		),
		StartupAnimationEntry(
			id = "winter_knit_frost",
			title = "Winter Frost Edition",
			subtitle = "Crisp glacier bokeh and crystalline winter glow across obsidian midnight fur",
			accentHex = 0xFF7DD3FC,
			secondaryHex = 0xFFC4B5FD,
			drawableRes = R.drawable.splash_cybercat_08_beanie,
			beatCaptions = listOf(
				"Curling up out of the snow...",
				"Warming up your library...",
				"Track • Read • Watch • Enjoy",
			),
			ambientMode = "snow_frost",
		),
		StartupAnimationEntry(
			id = "cyber_detective_coat",
			title = "Cyber-Detective Trench",
			subtitle = "Neon-piped midnight trench coat inspecting fresh leads on a glowing slate",
			accentHex = 0xFF8B5CF6,
			secondaryHex = 0xFF38BDF8,
			drawableRes = R.drawable.splash_cybercat_09_detective,
			beatCaptions = listOf(
				"Scanning fresh clues...",
				"Checking latest chapters...",
				"Track • Read • Watch • Enjoy",
			),
			ambientMode = "cosmos",
		),
		StartupAnimationEntry(
			id = "donghua_celestial_robes",
			title = "Donghua Celestial Robes",
			subtitle = "Gold-embroidered violet cultivation robes ringed by orbiting spirit scrolls",
			accentHex = 0xFFF59E0B,
			secondaryHex = 0xFFC084FC,
			drawableRes = R.drawable.splash_cybercat_10_celestial,
			beatCaptions = listOf(
				"Gathering spirit energy...",
				"Opening the Jade Scroll...",
				"Track • Read • Watch • Enjoy",
			),
			ambientMode = "gold_spirit",
		),
		StartupAnimationEntry(
			id = "royal_velvet_cape",
			title = "Royal Velvet Cape & Crown",
			subtitle = "Sponsor-exclusive sovereign purple velvet cape & amethyst-jeweled silver crown",
			accentHex = 0xFFA855F7,
			secondaryHex = 0xFFFBBF24,
			drawableRes = R.drawable.splash_cybercat_11_royal,
			beatCaptions = listOf(
				"Royal archive awakening...",
				"Honoring our Supporters...",
				"Thank you, YoMiTsu Sponsor!",
			),
			isSponsorExclusive = true,
			ambientMode = "gold_spirit",
		),
		StartupAnimationEntry(
			id = "pro_gamer_tech_vest",
			title = "Pro-Gamer Tech-Vest",
			subtitle = "Studio headphones & glowing purple gaming laptop inside a deep nebula void",
			accentHex = 0xFF9333EA,
			secondaryHex = 0xFFC084FC,
			drawableRes = R.drawable.splash_cybercat_12_gamer,
			beatCaptions = listOf(
				"Spinning up night session...",
				"Queueing episodes & chapters...",
				"Track • Read • Watch • Enjoy",
			),
			ambientMode = "cosmos",
		),
		StartupAnimationEntry(
			id = "neo_tokyo_raincoat",
			title = "Neo-Tokyo Cyber Raincoat",
			subtitle = "Translucent glowing raincoat drifting above blurred neon skyline rain",
			accentHex = 0xFF7C3AED,
			secondaryHex = 0xFFD8B4FE,
			drawableRes = R.drawable.splash_cybercat_13_raincoat,
			beatCaptions = listOf(
				"Rain tapping midnight glass...",
				"Neo-Tokyo stream ready...",
				"Track • Read • Watch • Enjoy",
			),
			ambientMode = "rain_violet",
		),
		StartupAnimationEntry(
			id = "starlight_academy_blazer",
			title = "Starlight Academy Blazer",
			subtitle = "Silver-trimmed violet academy blazer framed by floating arcane grimoires",
			accentHex = 0xFF8B5CF6,
			secondaryHex = 0xFFC4B5FD,
			drawableRes = R.drawable.splash_cybercat_14_academy,
			beatCaptions = listOf(
				"Arriving at Starlight Hall...",
				"Pulling your reading list...",
				"Track • Read • Watch • Enjoy",
			),
			ambientMode = "arcane",
		),
		StartupAnimationEntry(
			id = "pure_amoled_obsidian",
			title = "Pure AMOLED Obsidian",
			subtitle = "True #000000 OLED void spotlighting only glowing purple fur rims & eyes",
			accentHex = 0xFF8B5CF6,
			secondaryHex = 0xFFC084FC,
			bgTopHex = 0xFF000000,
			bgBottomHex = 0xFF000000,
			drawableRes = R.drawable.splash_cybercat_15_amoled,
			beatCaptions = listOf(
				"True obsidian mode...",
				"Awakening silently...",
				"Track • Read • Watch • Enjoy",
			),
			isLightweight = true,
			ambientMode = "amoled",
		),
	)

	val defaultAnimation: StartupAnimationEntry = entries.first()

	fun findById(id: String?): StartupAnimationEntry {
		if (id.isNullOrBlank()) return defaultAnimation
		entries.firstOrNull { it.id == id }?.let { return it }
		// Gracefully migrate legacy v5.0.0–v5.0.6 preset IDs onto the 15 3D/4D cyber-cat presets
		val mapped = when {
			"santa" in id && "laptop" in id -> "santa_cozy_laptop"
			"santa" in id -> "santa_cyber_cat"
			"royal" in id || "crown" in id -> "royal_velvet_cape"
			"gamer" in id || "headset" in id -> "pro_gamer_tech_vest"
			"detective" in id || "trench" in id -> "cyber_detective_coat"
			"celestial" in id || "spirit" in id -> "donghua_celestial_robes"
			"academy" in id || "archive" in id || "library" in id -> "starlight_academy_blazer"
			"samurai" in id || "shrine" in id || "torii" in id || "sakura" in id -> "midnight_samurai_kimono"
			"mage" in id || "emblem" in id || "crest" in id -> "arcane_mage_cloak"
			"rain" in id || "window" in id -> "neo_tokyo_raincoat"
			"hoodie" in id || "manga" in id -> "neon_streetwear_hoodie"
			"space" in id || "portal" in id -> "cosmic_space_cadet"
			"beanie" in id || "winter" in id || "frost" in id -> "winter_knit_frost"
			"amoled" in id || "silent" in id || "moonlight" in id -> "pure_amoled_obsidian"
			else -> "dragon_hoodie_speed"
		}
		return entries.firstOrNull { it.id == mapped } ?: defaultAnimation
	}

	/**
	 * Safely returns an unlocked preset if the user selected a sponsor-exclusive outfit before
	 * sponsoring (or revoked verification).
	 */
	fun resolvePlayable(context: Context, id: String?): StartupAnimationEntry {
		val entry = findById(id)
		return if (entry.isSponsorExclusive && !SponsorManager.isSplashUnlocked(context, entry.id)) {
			defaultAnimation
		} else {
			entry
		}
	}
}
