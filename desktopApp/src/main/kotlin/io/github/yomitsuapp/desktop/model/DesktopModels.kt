package io.github.yomitsuapp.desktop.model

import io.github.yomitsuapp.parsers.model.MediaDomain
import java.io.File
import java.util.Properties

const val YOMITSU_VERSION = "5.3.5"
const val YOMITSU_TELEGRAM_URL = "https://t.me/+ZmskPRQo9RFmMTI1"
const val YOMITSU_SPONSORS_URL = "https://github.com/sponsors/OneShadowAK"
const val YOMITSU_WEBSITE_URL = "https://oneshadowak.github.io/"
const val YOMITSU_REPO_URL = "https://github.com/YoMitsuApp/YoMiTsu"
const val YOMITSU_PUBLIC_SPONSORS_JSON = "https://raw.githubusercontent.com/YoMitsuApp/.github/main/sponsors.json"
const val YOMITSU_LATEST_RELEASE_API = "https://api.github.com/repos/YoMitsuApp/YoMiTsu/releases/latest"

val SPONSOR_EXCLUSIVE_SPLASH_IDS = setOf("royal_velvet_cape", "santa_cyber_cat")

enum class DesktopWorld(
	val id: String,
	val title: String,
	val shortLabel: String,
	val badge: String,
	val description: String,
	val accentHex: Long,
	val secondaryHex: Long,
	val bgTopHex: Long,
	val bgBottomHex: Long,
	val avatarResource: String,
	val portalResource: String?,
	val mediaDomain: MediaDomain?,
) {
	MAIN(
		id = "main",
		title = "YoMiTsu",
		shortLabel = "Main",
		badge = "GLOBAL COMMAND HUB",
		description = "Unified cross-world overview, global history, quick launch & live source health.",
		accentHex = 0xFF8B5CF6,
		secondaryHex = 0xFFC4A7E7,
		bgTopHex = 0xFF120D22,
		bgBottomHex = 0xFF07060E,
		avatarResource = "avatars/avatar_main_neko.png",
		portalResource = null,
		mediaDomain = null,
	),
	ONE_NOVEL(
		id = "one_novel",
		title = "YoMiTsu One Novel",
		shortLabel = "One Novel",
		badge = "ORIGINALS • TRANSLATED",
		description = "Translated novels, originals & curated releases from One Novel and MTL World.",
		accentHex = 0xFFF5C542,
		secondaryHex = 0xFFFDE68A,
		bgTopHex = 0xFF1F180A,
		bgBottomHex = 0xFF07060E,
		avatarResource = "avatars/avatar_hd_one_novel.png",
		portalResource = "portals/portal_one_novel.jpg",
		mediaDomain = MediaDomain.NOVEL,
	),
	NOVEL(
		id = "novel",
		title = "YoMiTsu Novel",
		shortLabel = "Novel",
		badge = "WEB NOVELS • READER",
		description = "Web novels, light novels & distraction-free desktop reading layout.",
		accentHex = 0xFF2CE6C8,
		secondaryHex = 0xFF38BDF8,
		bgTopHex = 0xFF0B1C24,
		bgBottomHex = 0xFF07060E,
		avatarResource = "avatars/avatar_hd_novel.png",
		portalResource = "portals/portal_novel.jpg",
		mediaDomain = MediaDomain.NOVEL,
	),
	COMIC(
		id = "comic",
		title = "YoMiTsu Comic",
		shortLabel = "Comic",
		badge = "MANGA • MANHWA • 18+",
		description = "Full-resolution desktop manga, manhwa & manhua reading with keyboard shortcuts.",
		accentHex = 0xFF9D4EDD,
		secondaryHex = 0xFFC77DFF,
		bgTopHex = 0xFF140B24,
		bgBottomHex = 0xFF07060E,
		avatarResource = "avatars/avatar_hd_comic.png",
		portalResource = "portals/portal_comic.jpg",
		mediaDomain = MediaDomain.COMIC,
	),
	ANIME(
		id = "anime",
		title = "YoMiTsu Anime",
		shortLabel = "Anime",
		badge = "SIMULCASTS • SERIES",
		description = "Japanese animation catalogs, episode lists & external player handoff.",
		accentHex = 0xFFFF4D5E,
		secondaryHex = 0xFFF5C542,
		bgTopHex = 0xFF220E14,
		bgBottomHex = 0xFF07060E,
		avatarResource = "avatars/avatar_hd_anime.png",
		portalResource = "portals/portal_anime.jpg",
		mediaDomain = MediaDomain.ANIME,
	),
	DONGHUA(
		id = "donghua",
		title = "YoMiTsu Donghua",
		shortLabel = "Donghua",
		badge = "3D / 2D • HD",
		description = "Chinese cultivation epics, 3D animation feeds & multi-server episode discovery.",
		accentHex = 0xFF2ECC71,
		secondaryHex = 0xFFF5C542,
		bgTopHex = 0xFF0D2016,
		bgBottomHex = 0xFF07060E,
		avatarResource = "avatars/avatar_hd_donghua.png",
		portalResource = "portals/portal_donghua.jpg",
		mediaDomain = MediaDomain.DONGHUA,
	),
	DRAMA(
		id = "drama",
		title = "YoMiTsu Drama",
		shortLabel = "Drama",
		badge = "ASIAN SERIES",
		description = "Live-action series, historical dramas & subtitled episode directories.",
		accentHex = 0xFFE63946,
		secondaryHex = 0xFFF59E0B,
		bgTopHex = 0xFF241010,
		bgBottomHex = 0xFF07060E,
		avatarResource = "avatars/avatar_hd_drama.png",
		portalResource = "portals/portal_drama.jpg",
		mediaDomain = MediaDomain.DRAMA,
	),
	TRACKER(
		id = "tracker",
		title = "YoMiTsu Tracker",
		shortLabel = "Tracker",
		badge = "7 LIVE TRACKERS",
		description = "Unified links & progress dashboard for MAL, AniList, Kitsu, Shikimori, ComicK, MangaBaka & Hardcover.",
		accentHex = 0xFF38BDF8,
		secondaryHex = 0xFFF5C542,
		bgTopHex = 0xFF0A1A26,
		bgBottomHex = 0xFF07060E,
		avatarResource = "avatars/avatar_hd_tracker.png",
		portalResource = "portals/portal_yomitsu_tracker.jpg",
		mediaDomain = null,
	),
	;

	val isVideoWorld: Boolean get() = this == ANIME || this == DONGHUA || this == DRAMA

	companion object {
		fun fromId(id: String?): DesktopWorld =
			entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: MAIN
	}
}

enum class DesktopTab(val label: String) {
	HOME("History"),
	EXPLORE("Explore"),
	LIBRARY("Library"),
	SOURCES("Sources"),
	SETTINGS("Settings"),
}

data class EyeBounds(
	val cx: Float,
	val cy: Float,
	val width: Float,
	val height: Float,
)

data class DesktopSplashPreset(
	val id: String,
	val title: String,
	val subtitle: String,
	val accentHex: Long,
	val secondaryHex: Long,
	val bgTopHex: Long = 0xFF07060E,
	val bgBottomHex: Long = 0xFF0D0A1A,
	val imageResource: String,
	val secondaryImageResource: String? = null,
	val leftEye: EyeBounds = DEFAULT_LEFT_EYE,
	val rightEye: EyeBounds = DEFAULT_RIGHT_EYE,
	val eyelidHex: Long = 0xFF14111E,
	val beatCaptions: List<String>,
	val isSponsorExclusive: Boolean = false,
	val isLightweight: Boolean = false,
	val ambientMode: String = "cosmos",
) {
	companion object {
		val DEFAULT_LEFT_EYE = EyeBounds(cx = 0.405f, cy = 0.375f, width = 0.086f, height = 0.062f)
		val DEFAULT_RIGHT_EYE = EyeBounds(cx = 0.592f, cy = 0.374f, width = 0.118f, height = 0.066f)
	}
}

object DesktopSplashCatalog {
	val presets: List<DesktopSplashPreset> = listOf(
		DesktopSplashPreset(
			id = "book_to_phone",
			title = "Book-to-Phone Switch",
			subtitle = "Signature cyber-vest cat reads a glowing tome, blinks, then switches to a phone",
			accentHex = 0xFF8B5CF6,
			secondaryHex = 0xFFC084FC,
			imageResource = "splash/splash_cybercat_01_book.webp",
			secondaryImageResource = "splash/splash_cybercat_01_phone.webp",
			beatCaptions = listOf("Opening the archive...", "Wait — switching to YoMiTsu!", "Track • Read • Watch • Enjoy"),
			ambientMode = "cosmos",
		),
		DesktopSplashPreset(
			id = "santa_cyber_cat",
			title = "Santa Cyber-Cat Holiday",
			subtitle = "Sponsor-exclusive velvet Santa coat with golden snow bokeh & purple phone glow",
			accentHex = 0xFFEF4444,
			secondaryHex = 0xFFFBBF24,
			imageResource = "splash/splash_cybercat_02_santa_switch.webp",
			beatCaptions = listOf("Delivering holiday chapters...", "Cozy winter night scrolling...", "Thank you, YoMiTsu Sponsor!"),
			isSponsorExclusive = true,
			ambientMode = "snow_gold",
		),
		DesktopSplashPreset(
			id = "santa_cozy_laptop",
			title = "Santa Cozy Laptop",
			subtitle = "Festive red fur-trimmed Santa coat catching warm amber laptop glow in deep space",
			accentHex = 0xFFDC2626,
			secondaryHex = 0xFFF59E0B,
			imageResource = "splash/splash_cybercat_03_santa_laptop.webp",
			beatCaptions = listOf("Warming up the cozy desk...", "Syncing winter releases...", "Track • Read • Watch • Enjoy"),
			ambientMode = "snow_gold",
		),
		DesktopSplashPreset(
			id = "neon_streetwear_hoodie",
			title = "Neon Streetwear Cyan",
			subtitle = "Cyan-rimmed midnight cyber lighting with drifting neo-city rain streaks",
			accentHex = 0xFF06B6D4,
			secondaryHex = 0xFFA855F7,
			imageResource = "splash/splash_cybercat_04_hoodie.webp",
			beatCaptions = listOf("Tuning into midnight beats...", "Loading neon streams...", "Track • Read • Watch • Enjoy"),
			ambientMode = "rain_cyan",
		),
		DesktopSplashPreset(
			id = "arcane_mage_cloak",
			title = "Arcane Violet Mage",
			subtitle = "Starry violet wizard hat & rune cloak levitating beside a glowing spellbook",
			accentHex = 0xFFA855F7,
			secondaryHex = 0xFFD8B4FE,
			imageResource = "splash/splash_cybercat_05_mage.webp",
			leftEye = EyeBounds(cx = 0.352f, cy = 0.415f, width = 0.104f, height = 0.068f),
			rightEye = EyeBounds(cx = 0.584f, cy = 0.416f, width = 0.120f, height = 0.070f),
			beatCaptions = listOf("Casting the reading spell...", "Conjuring 8 realms...", "Track • Read • Watch • Enjoy"),
			ambientMode = "arcane",
		),
		DesktopSplashPreset(
			id = "midnight_samurai_kimono",
			title = "Midnight Samurai Kimono",
			subtitle = "Floral amethyst kimono reading an ancient scroll beneath drifting sakura petals",
			accentHex = 0xFFEC4899,
			secondaryHex = 0xFFC084FC,
			imageResource = "splash/splash_cybercat_06_samurai.webp",
			leftEye = EyeBounds(cx = 0.342f, cy = 0.366f, width = 0.104f, height = 0.064f),
			rightEye = EyeBounds(cx = 0.568f, cy = 0.370f, width = 0.122f, height = 0.068f),
			beatCaptions = listOf("Unfurling the ancient scroll...", "Sakura petals in motion...", "Track • Read • Watch • Enjoy"),
			ambientMode = "sakura",
		),
		DesktopSplashPreset(
			id = "cosmic_space_cadet",
			title = "Cosmic Space-Cadet",
			subtitle = "Star-dusted deep-cyan nebula aura hovering beside floating cosmic tomes",
			accentHex = 0xFF38BDF8,
			secondaryHex = 0xFFC084FC,
			imageResource = "splash/splash_cybercat_07_space.webp",
			beatCaptions = listOf("Entering low-orbit cosmos...", "Scanning distant worlds...", "Track • Read • Watch • Enjoy"),
			ambientMode = "starlight",
		),
		DesktopSplashPreset(
			id = "winter_knit_frost",
			title = "Winter Frost Edition",
			subtitle = "Crisp glacier bokeh and crystalline winter glow across obsidian midnight fur",
			accentHex = 0xFF7DD3FC,
			secondaryHex = 0xFFC4B5FD,
			imageResource = "splash/splash_cybercat_08_beanie.webp",
			beatCaptions = listOf("Curling up out of the snow...", "Warming up your library...", "Track • Read • Watch • Enjoy"),
			ambientMode = "snow_frost",
		),
		DesktopSplashPreset(
			id = "cyber_detective_coat",
			title = "Cyber-Detective Trench",
			subtitle = "Neon-piped midnight trench coat inspecting fresh leads on a glowing slate",
			accentHex = 0xFF8B5CF6,
			secondaryHex = 0xFF38BDF8,
			imageResource = "splash/splash_cybercat_09_detective.webp",
			beatCaptions = listOf("Scanning fresh clues...", "Checking latest chapters...", "Track • Read • Watch • Enjoy"),
			ambientMode = "cosmos",
		),
		DesktopSplashPreset(
			id = "donghua_celestial_robes",
			title = "Donghua Celestial Robes",
			subtitle = "Gold-embroidered violet cultivation robes ringed by orbiting spirit scrolls",
			accentHex = 0xFFF59E0B,
			secondaryHex = 0xFFC084FC,
			imageResource = "splash/splash_cybercat_10_celestial.webp",
			beatCaptions = listOf("Gathering spirit energy...", "Opening the Jade Scroll...", "Track • Read • Watch • Enjoy"),
			ambientMode = "gold_spirit",
		),
		DesktopSplashPreset(
			id = "royal_velvet_cape",
			title = "Royal Velvet Cape & Crown",
			subtitle = "Sponsor-exclusive sovereign purple velvet cape & amethyst-jeweled silver crown",
			accentHex = 0xFFA855F7,
			secondaryHex = 0xFFFBBF24,
			imageResource = "splash/splash_cybercat_11_royal.webp",
			beatCaptions = listOf("Royal archive awakening...", "Honoring our Supporters...", "Thank you, YoMiTsu Sponsor!"),
			isSponsorExclusive = true,
			ambientMode = "gold_spirit",
		),
		DesktopSplashPreset(
			id = "pro_gamer_tech_vest",
			title = "Pro-Gamer Tech-Vest",
			subtitle = "Studio headphones & glowing purple gaming laptop inside a deep nebula void",
			accentHex = 0xFF9333EA,
			secondaryHex = 0xFFC084FC,
			imageResource = "splash/splash_cybercat_12_gamer.webp",
			beatCaptions = listOf("Spinning up night session...", "Queueing episodes & chapters...", "Track • Read • Watch • Enjoy"),
			ambientMode = "cosmos",
		),
		DesktopSplashPreset(
			id = "neo_tokyo_raincoat",
			title = "Neo-Tokyo Cyber Raincoat",
			subtitle = "Translucent glowing raincoat drifting above blurred neon skyline rain",
			accentHex = 0xFF7C3AED,
			secondaryHex = 0xFFD8B4FE,
			imageResource = "splash/splash_cybercat_13_raincoat.webp",
			beatCaptions = listOf("Rain tapping midnight glass...", "Neo-Tokyo stream ready...", "Track • Read • Watch • Enjoy"),
			ambientMode = "rain_violet",
		),
		DesktopSplashPreset(
			id = "starlight_academy_blazer",
			title = "Starlight Academy Blazer",
			subtitle = "Silver-trimmed violet academy blazer framed by floating arcane grimoires",
			accentHex = 0xFF8B5CF6,
			secondaryHex = 0xFFC4B5FD,
			imageResource = "splash/splash_cybercat_14_academy.webp",
			beatCaptions = listOf("Arriving at Starlight Hall...", "Pulling your reading list...", "Track • Read • Watch • Enjoy"),
			ambientMode = "arcane",
		),
		DesktopSplashPreset(
			id = "pure_amoled_obsidian",
			title = "Pure AMOLED Obsidian",
			subtitle = "True #000000 OLED void spotlighting only glowing purple fur rims & eyes",
			accentHex = 0xFF8B5CF6,
			secondaryHex = 0xFFC084FC,
			bgTopHex = 0xFF000000,
			bgBottomHex = 0xFF000000,
			imageResource = "splash/splash_cybercat_15_amoled.webp",
			beatCaptions = listOf("True obsidian mode...", "Awakening silently...", "Track • Read • Watch • Enjoy"),
			isLightweight = true,
			ambientMode = "amoled",
		),
	)

	val defaultPreset: DesktopSplashPreset = presets.first()

	fun findById(id: String?): DesktopSplashPreset =
		presets.firstOrNull { it.id == id } ?: defaultPreset
}

data class DesktopSplashConfig(
	val presetId: String = "book_to_phone",
	val durationSeconds: Int = 7,
	val showParticles: Boolean = true,
	val showPurpleGlow: Boolean = true,
	val showTitleTagline: Boolean = true,
	val reduceMotion: Boolean = false,
	val playOnLaunch: Boolean = true,
)

data class DesktopPrefsState(
	val splash: DesktopSplashConfig = DesktopSplashConfig(),
	val lastWorldId: String = DesktopWorld.MAIN.id,
	val cardTitlePosition: String = "below",
	val cardGridSpacing: String = "spaced",
	val enableAiAssistant: Boolean = true,
	val hideNsfwSources: Boolean = false,
	val preferredTranslateLang: String = "en",
	val sponsorUsername: String = "",
	val sponsorVerified: Boolean = false,
	val sponsorTier: String = "",
	val webDavUrl: String = "",
	val webDavUser: String = "",
)

object DesktopPaths {
	val dataDir: File by lazy {
		val xdg = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
		val primary = if (xdg != null) File(xdg, "yomitsu") else File(System.getProperty("user.home"), ".local/share/yomitsu")
		val legacy = File(System.getProperty("user.home"), ".yomitsu")
		val target = if (!primary.exists() && legacy.exists()) legacy else primary
		runCatching { target.mkdirs() }
		target
	}
}

object DesktopPrefsStore {
	private val file = File(DesktopPaths.dataDir, "desktop-prefs.properties")

	fun load(): DesktopPrefsState = runCatching {
		if (!file.exists()) return@runCatching DesktopPrefsState()
		val props = Properties().apply { file.inputStream().use(::load) }
		DesktopPrefsState(
			splash = DesktopSplashConfig(
				presetId = props.getProperty("splash.presetId", "book_to_phone"),
				durationSeconds = props.getProperty("splash.durationSeconds", "7").toIntOrNull()?.coerceIn(6, 10) ?: 7,
				showParticles = props.getProperty("splash.showParticles", "true").toBoolean(),
				showPurpleGlow = props.getProperty("splash.showPurpleGlow", "true").toBoolean(),
				showTitleTagline = props.getProperty("splash.showTitleTagline", "true").toBoolean(),
				reduceMotion = props.getProperty("splash.reduceMotion", "false").toBoolean(),
				playOnLaunch = props.getProperty("splash.playOnLaunch", "true").toBoolean(),
			),
			lastWorldId = props.getProperty("world.lastId", DesktopWorld.MAIN.id),
			cardTitlePosition = props.getProperty("appearance.cardTitlePosition", "below"),
			cardGridSpacing = props.getProperty("appearance.cardGridSpacing", "spaced"),
			enableAiAssistant = props.getProperty("appearance.enableAiAssistant", "true").toBoolean(),
			hideNsfwSources = props.getProperty("content.hideNsfwSources", "false").toBoolean(),
			preferredTranslateLang = props.getProperty("translation.targetLang", "en"),
			sponsorUsername = props.getProperty("sponsor.username", ""),
			sponsorVerified = props.getProperty("sponsor.verified", "false").toBoolean(),
			sponsorTier = props.getProperty("sponsor.tier", ""),
			webDavUrl = props.getProperty("sync.webDavUrl", ""),
			webDavUser = props.getProperty("sync.webDavUser", ""),
		)
	}.getOrDefault(DesktopPrefsState())

	fun save(state: DesktopPrefsState) {
		runCatching {
			file.parentFile?.mkdirs()
			val props = Properties().apply {
				setProperty("splash.presetId", state.splash.presetId)
				setProperty("splash.durationSeconds", state.splash.durationSeconds.toString())
				setProperty("splash.showParticles", state.splash.showParticles.toString())
				setProperty("splash.showPurpleGlow", state.splash.showPurpleGlow.toString())
				setProperty("splash.showTitleTagline", state.splash.showTitleTagline.toString())
				setProperty("splash.reduceMotion", state.splash.reduceMotion.toString())
				setProperty("splash.playOnLaunch", state.splash.playOnLaunch.toString())
				setProperty("world.lastId", state.lastWorldId)
				setProperty("appearance.cardTitlePosition", state.cardTitlePosition)
				setProperty("appearance.cardGridSpacing", state.cardGridSpacing)
				setProperty("appearance.enableAiAssistant", state.enableAiAssistant.toString())
				setProperty("content.hideNsfwSources", state.hideNsfwSources.toString())
				setProperty("translation.targetLang", state.preferredTranslateLang)
				setProperty("sponsor.username", state.sponsorUsername)
				setProperty("sponsor.verified", state.sponsorVerified.toString())
				setProperty("sponsor.tier", state.sponsorTier)
				setProperty("sync.webDavUrl", state.webDavUrl)
				setProperty("sync.webDavUser", state.webDavUser)
			}
			file.outputStream().use { props.store(it, "YoMiTsu Desktop Preferences") }
		}
	}
}

data class TrackerService(
	val name: String,
	val subtitle: String,
	val url: String,
	val accentHex: Long,
)

val YOMITSU_TRACKERS = listOf(
	TrackerService("MyAnimeList", "Anime & Manga tracking", "https://myanimelist.net", 0xFF2E51A2),
	TrackerService("AniList", "Modern anime, manga & social stats", "https://anilist.co", 0xFF02A9FF),
	TrackerService("Kitsu", "Discovery & episode tracking", "https://kitsu.app", 0xFFFD755C),
	TrackerService("Shikimori", "Rich catalog & community ratings", "https://shikimori.one", 0xFF475569),
	TrackerService("ComicK", "Comics & manhwa progress", "https://comick.io", 0xFF8B5CF6),
	TrackerService("MangaBaka", "Cross-source manga list sync", "https://mangabaka.dev", 0xFF22C55E),
	TrackerService("Hardcover", "Light novel & book library", "https://hardcover.app", 0xFFF5C542),
)

data class SavedSeriesEntry(
	val id: Long,
	val sourceName: String,
	val sourceTitle: String,
	val worldId: String,
	val title: String,
	val url: String,
	val publicUrl: String,
	val coverUrl: String?,
	val lastChapterTitle: String? = null,
	val timestampMs: Long = System.currentTimeMillis(),
)

object DesktopStateStore {
	private val stateFile = File(DesktopPaths.dataDir, "desktop-state.json")

	fun load(): Pair<List<SavedSeriesEntry>, List<SavedSeriesEntry>> = runCatching {
		if (!stateFile.exists()) return@runCatching emptyList<SavedSeriesEntry>() to emptyList()
		val root = org.json.JSONObject(stateFile.readText(Charsets.UTF_8))
		fun parseArray(key: String): List<SavedSeriesEntry> {
			val arr = root.optJSONArray(key) ?: return emptyList()
			return (0 until arr.length()).mapNotNull { i ->
				val o = arr.optJSONObject(i) ?: return@mapNotNull null
				SavedSeriesEntry(
					id = o.optLong("id", 0L),
					sourceName = o.optString("sourceName"),
					sourceTitle = o.optString("sourceTitle"),
					worldId = o.optString("worldId", DesktopWorld.MAIN.id),
					title = o.optString("title"),
					url = o.optString("url"),
					publicUrl = o.optString("publicUrl"),
					coverUrl = o.optString("coverUrl").takeIf { it.isNotBlank() },
					lastChapterTitle = o.optString("lastChapterTitle").takeIf { it.isNotBlank() },
					timestampMs = o.optLong("timestampMs", 0L),
				)
			}
		}
		parseArray("library") to parseArray("history")
	}.getOrDefault(emptyList<SavedSeriesEntry>() to emptyList())

	fun save(library: List<SavedSeriesEntry>, history: List<SavedSeriesEntry>) {
		runCatching {
			stateFile.parentFile?.mkdirs()
			fun encodeArray(list: List<SavedSeriesEntry>): org.json.JSONArray {
				val arr = org.json.JSONArray()
				for (e in list) {
					arr.put(
						org.json.JSONObject()
							.put("id", e.id)
							.put("sourceName", e.sourceName)
							.put("sourceTitle", e.sourceTitle)
							.put("worldId", e.worldId)
							.put("title", e.title)
							.put("url", e.url)
							.put("publicUrl", e.publicUrl)
							.put("coverUrl", e.coverUrl ?: "")
							.put("lastChapterTitle", e.lastChapterTitle ?: "")
							.put("timestampMs", e.timestampMs),
					)
				}
				return arr
			}
			val root = org.json.JSONObject()
				.put("library", encodeArray(library))
				.put("history", encodeArray(history))
			stateFile.writeText(root.toString(), Charsets.UTF_8)
		}
	}
}
