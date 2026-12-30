package io.github.yomitsuapp.ios

import io.github.yomitsuapp.parsers.kmp.KmpMediaDomain
import io.github.yomitsuapp.parsers.kmp.KmpSource
import io.github.yomitsuapp.parsers.kmp.YoMiTsuKmpSources

const val IOS_YOMITSU_VERSION = "5.3.4"
const val IOS_TELEGRAM_URL = "https://t.me/+ZmskPRQo9RFmMTI1"
const val IOS_SPONSORS_URL = "https://github.com/sponsors/OneShadowAK"
const val IOS_REPO_URL = "https://github.com/YoMitsuApp/YoMiTsu"
const val IOS_WEBSITE_URL = "https://oneshadowak.github.io/"

enum class IosWorld(
	val id: String,
	val title: String,
	val shortLabel: String,
	val badge: String,
	val description: String,
	val accentHex: Long,
	val secondaryHex: Long,
	val bgTopHex: Long,
	val avatarAsset: String,
	val portalAsset: String?,
	val domain: KmpMediaDomain?,
) {
	MAIN("main", "YoMiTsu", "Main", "GLOBAL COMMAND HUB", "Unified cross-world hub for iPhone & iPadOS.", 0xFF8B5CF6, 0xFFC4A7E7, 0xFF120D22, "avatars/avatar_main_neko.png", null, null),
	ONE_NOVEL("one_novel", "YoMiTsu One Novel", "One Novel", "ORIGINALS • TRANSLATED", "Translated novels & curated releases.", 0xFFF5C542, 0xFFFDE68A, 0xFF1F180A, "avatars/avatar_hd_one_novel.png", "portals/portal_one_novel.jpg", KmpMediaDomain.NOVEL),
	NOVEL("novel", "YoMiTsu Novel", "Novel", "WEB NOVELS • READER", "Web novels & distraction-free reading.", 0xFF2CE6C8, 0xFF38BDF8, 0xFF0B1C24, "avatars/avatar_hd_novel.png", "portals/portal_novel.jpg", KmpMediaDomain.NOVEL),
	COMIC("comic", "YoMiTsu Comic", "Comic", "MANGA • MANHWA • 18+", "Manga, manhwa & manhua with live MangaDex API.", 0xFF9D4EDD, 0xFFC77DFF, 0xFF140B24, "avatars/avatar_hd_comic.png", "portals/portal_comic.jpg", KmpMediaDomain.COMIC),
	ANIME("anime", "YoMiTsu Anime", "Anime", "SIMULCASTS • SERIES", "Japanese animation powered by live AniList GraphQL.", 0xFFFF4D5E, 0xFFF5C542, 0xFF220E14, "avatars/avatar_hd_anime.png", "portals/portal_anime.jpg", KmpMediaDomain.ANIME),
	DONGHUA("donghua", "YoMiTsu Donghua", "Donghua", "3D / 2D • HD", "Chinese animation powered by live AniList GraphQL.", 0xFF2ECC71, 0xFFF5C542, 0xFF0D2016, "avatars/avatar_hd_donghua.png", "portals/portal_donghua.jpg", KmpMediaDomain.DONGHUA),
	DRAMA("drama", "YoMiTsu Drama", "Drama", "ASIAN SERIES", "Asian live-action series directory.", 0xFFE63946, 0xFFF59E0B, 0xFF241010, "avatars/avatar_hd_drama.png", "portals/portal_drama.jpg", KmpMediaDomain.DRAMA),
	TRACKER("tracker", "YoMiTsu Tracker", "Tracker", "7 LIVE TRACKERS", "MAL, AniList, Kitsu, Shikimori, ComicK, MangaBaka & Hardcover.", 0xFF38BDF8, 0xFFF5C542, 0xFF0A1A26, "avatars/avatar_hd_tracker.png", "portals/portal_yomitsu_tracker.jpg", null),
	;

	fun sources(): List<KmpSource> = when (this) {
		MAIN, TRACKER -> YoMiTsuKmpSources.all
		ONE_NOVEL -> YoMiTsuKmpSources.all.filter { it.isOneNovel }.ifEmpty { YoMiTsuKmpSources.all.filter { it.mediaDomain == KmpMediaDomain.NOVEL } }
		else -> YoMiTsuKmpSources.all.filter { it.mediaDomain == domain }
	}
}

enum class IosTab(val label: String) {
	HOME("History"),
	EXPLORE("Explore"),
	SOURCES("Sources"),
	SETTINGS("Settings"),
}

data class IosSplashPreset(
	val id: String,
	val title: String,
	val asset: String,
	val secondaryAsset: String? = null,
	val accentHex: Long,
	val secondaryHex: Long,
	val captions: List<String>,
	val sponsorOnly: Boolean = false,
)

val IOS_SPLASH_PRESETS = listOf(
	IosSplashPreset("book_to_phone", "Book-to-Phone Switch", "splash/splash_cybercat_01_book.webp", "splash/splash_cybercat_01_phone.webp", 0xFF8B5CF6, 0xFFC084FC, listOf("Opening the archive...", "Wait — switching to YoMiTsu!", "Track • Read • Watch • Enjoy")),
	IosSplashPreset("santa_cyber_cat", "Santa Cyber-Cat Holiday", "splash/splash_cybercat_02_santa_switch.webp", null, 0xFFEF4444, 0xFFFBBF24, listOf("Delivering holiday chapters...", "Cozy winter night scrolling...", "Thank you, YoMiTsu Sponsor!"), sponsorOnly = true),
	IosSplashPreset("santa_cozy_laptop", "Santa Cozy Laptop", "splash/splash_cybercat_03_santa_laptop.webp", null, 0xFFDC2626, 0xFFF59E0B, listOf("Warming up the cozy desk...", "Syncing winter releases...", "Track • Read • Watch • Enjoy")),
	IosSplashPreset("neon_streetwear_hoodie", "Neon Streetwear Cyan", "splash/splash_cybercat_04_hoodie.webp", null, 0xFF06B6D4, 0xFFA855F7, listOf("Tuning into midnight beats...", "Loading neon streams...", "Track • Read • Watch • Enjoy")),
	IosSplashPreset("arcane_mage_cloak", "Arcane Violet Mage", "splash/splash_cybercat_05_mage.webp", null, 0xFFA855F7, 0xFFD8B4FE, listOf("Casting the reading spell...", "Conjuring 8 realms...", "Track • Read • Watch • Enjoy")),
	IosSplashPreset("midnight_samurai_kimono", "Midnight Samurai Kimono", "splash/splash_cybercat_06_samurai.webp", null, 0xFFEC4899, 0xFFC084FC, listOf("Unfurling the ancient scroll...", "Sakura petals in motion...", "Track • Read • Watch • Enjoy")),
	IosSplashPreset("cosmic_space_cadet", "Cosmic Space-Cadet", "splash/splash_cybercat_07_space.webp", null, 0xFF38BDF8, 0xFFC084FC, listOf("Entering low-orbit cosmos...", "Scanning distant worlds...", "Track • Read • Watch • Enjoy")),
	IosSplashPreset("winter_knit_frost", "Winter Frost Edition", "splash/splash_cybercat_08_beanie.webp", null, 0xFF7DD3FC, 0xFFC4B5FD, listOf("Curling up out of the snow...", "Warming up your library...", "Track • Read • Watch • Enjoy")),
	IosSplashPreset("cyber_detective_coat", "Cyber-Detective Trench", "splash/splash_cybercat_09_detective.webp", null, 0xFF8B5CF6, 0xFF38BDF8, listOf("Scanning fresh clues...", "Checking latest chapters...", "Track • Read • Watch • Enjoy")),
	IosSplashPreset("donghua_celestial_robes", "Donghua Celestial Robes", "splash/splash_cybercat_10_celestial.webp", null, 0xFFF59E0B, 0xFFC084FC, listOf("Gathering spirit energy...", "Opening the Jade Scroll...", "Track • Read • Watch • Enjoy")),
	IosSplashPreset("royal_velvet_cape", "Royal Velvet Cape & Crown", "splash/splash_cybercat_11_royal.webp", null, 0xFFA855F7, 0xFFFBBF24, listOf("Royal archive awakening...", "Honoring our Supporters...", "Thank you, YoMiTsu Sponsor!"), sponsorOnly = true),
	IosSplashPreset("pro_gamer_tech_vest", "Pro-Gamer Tech-Vest", "splash/splash_cybercat_12_gamer.webp", null, 0xFF9333EA, 0xFFC084FC, listOf("Spinning up night session...", "Queueing episodes & chapters...", "Track • Read • Watch • Enjoy")),
	IosSplashPreset("neo_tokyo_raincoat", "Neo-Tokyo Cyber Raincoat", "splash/splash_cybercat_13_raincoat.webp", null, 0xFF7C3AED, 0xFFD8B4FE, listOf("Rain tapping midnight glass...", "Neo-Tokyo stream ready...", "Track • Read • Watch • Enjoy")),
	IosSplashPreset("starlight_academy_blazer", "Starlight Academy Blazer", "splash/splash_cybercat_14_academy.webp", null, 0xFF8B5CF6, 0xFFC4B5FD, listOf("Arriving at Starlight Hall...", "Pulling your reading list...", "Track • Read • Watch • Enjoy")),
	IosSplashPreset("pure_amoled_obsidian", "Pure AMOLED Obsidian", "splash/splash_cybercat_15_amoled.webp", null, 0xFF8B5CF6, 0xFFC084FC, listOf("True obsidian mode...", "Awakening silently...", "Track • Read • Watch • Enjoy")),
)

data class IosTrackerLink(val name: String, val subtitle: String, val url: String, val accentHex: Long)

val IOS_TRACKERS = listOf(
	IosTrackerLink("MyAnimeList", "Anime & Manga tracking", "https://myanimelist.net", 0xFF2E51A2),
	IosTrackerLink("AniList", "Modern anime, manga & stats", "https://anilist.co", 0xFF02A9FF),
	IosTrackerLink("Kitsu", "Discovery & episode tracking", "https://kitsu.app", 0xFFFD755C),
	IosTrackerLink("Shikimori", "Rich catalog & ratings", "https://shikimori.one", 0xFF475569),
	IosTrackerLink("ComicK", "Comics & manhwa progress", "https://comick.io", 0xFF8B5CF6),
	IosTrackerLink("MangaBaka", "Cross-source manga sync", "https://mangabaka.dev", 0xFF22C55E),
	IosTrackerLink("Hardcover", "Light novel & book library", "https://hardcover.app", 0xFFF5C542),
)

fun iosSourceCountLabel(count: Int): String = if (count == 1) "1 source" else "$count sources"
