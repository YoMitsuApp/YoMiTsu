package io.github.yomitsuapp.yomitsu.core.model

import androidx.annotation.DrawableRes
import io.github.yomitsuapp.parsers.model.Manga
import io.github.yomitsuapp.parsers.model.MangaSource
import io.github.yomitsuapp.parsers.model.MediaDomain
import io.github.yomitsuapp.yomitsu.R

data class SupportPill(
	val label: String,
	val url: String,
	val colorHex: Long,
)

/**
 * Strict 6-world content isolation enum for YoMiTsu libraries, history, sources, updates, search,
 * discussions, and per-panel settings.
 */
enum class MediaWorld(
	val id: String,
	val prefPrefix: String,
	val title: String,
	val headerTitle: String,
	val shortLabel: String,
	val description: String,
	val accentHex: Long,
	val secondaryHex: Long,
	val bgTopHex: Long,
	val bgBottomHex: Long,
	val mediaDomain: MediaDomain,
	@DrawableRes val emblemRes: Int,
	@DrawableRes val illustrationRes: Int,
	val badgeText: String,
) {
	ONE_NOVEL(
		id = "one_novel",
		prefPrefix = "one_novel_",
		title = "YoMiTsu One Novel",
		headerTitle = "YoMiTsu One Novel",
		shortLabel = "One Novel",
		description = "This is exclusively for reading translated novels, comic, and subbed anime, donghua and drama from the Shadow Knight AK, MTL World, and One Novel.",
		accentHex = 0xFFF5C542,
		secondaryHex = 0xFFFDE68A,
		bgTopHex = 0xFF1F180A,
		bgBottomHex = 0xFF0A0A10,
		mediaDomain = MediaDomain.NOVEL,
		emblemRes = R.drawable.avatar_hd_one_novel,
		illustrationRes = R.drawable.portal_one_novel,
		badgeText = "ORIGINALS • TRANSLATED",
	),
	NOVEL(
		id = "novel",
		prefPrefix = "novel_",
		title = "YoMiTsu Novel",
		headerTitle = "YoMiTsu Novel",
		shortLabel = "Novel",
		description = "Golden Kirin (Qilin) • Web Novels, Light Novels & Continuous Auto-Appending Reader",
		accentHex = 0xFFF5C542,
		secondaryHex = 0xFFFDE68A,
		bgTopHex = 0xFF1F1707,
		bgBottomHex = 0xFF0A0A10,
		mediaDomain = MediaDomain.NOVEL,
		emblemRes = R.drawable.avatar_hd_novel,
		illustrationRes = R.drawable.portal_novel,
		badgeText = "GOLDEN KIRIN • QILIN",
	),
	COMIC(
		id = "comic",
		prefPrefix = "comic_",
		title = "YoMiTsu Comic",
		headerTitle = "YoMiTsu Comic",
		shortLabel = "Comic",
		description = "Azure Dragon (Qinglong) • Manga, Manhwa, Manhua & Live Bubble Translate",
		accentHex = 0xFF38BDF8,
		secondaryHex = 0xFF7DD3FC,
		bgTopHex = 0xFF081926,
		bgBottomHex = 0xFF070B14,
		mediaDomain = MediaDomain.COMIC,
		emblemRes = R.drawable.avatar_hd_comic,
		illustrationRes = R.drawable.portal_comic,
		badgeText = "AZURE DRAGON • QINGLONG",
	),
	ANIME(
		id = "anime",
		prefPrefix = "anime_",
		title = "YoMiTsu Anime",
		headerTitle = "YoMiTsu Anime",
		shortLabel = "Anime",
		description = "Vermilion Phoenix (Fenghuang) • Simulcasts, 18+ & uBlock Theater Player",
		accentHex = 0xFFFF4D5E,
		secondaryHex = 0xFFFB923C,
		bgTopHex = 0xFF240C11,
		bgBottomHex = 0xFF0A0910,
		mediaDomain = MediaDomain.ANIME,
		emblemRes = R.drawable.avatar_hd_anime,
		illustrationRes = R.drawable.portal_anime,
		badgeText = "VERMILION PHOENIX • FENGHUANG",
	),
	DONGHUA(
		id = "donghua",
		prefPrefix = "donghua_",
		title = "YoMiTsu Donghua",
		headerTitle = "YoMiTsu Donghua",
		shortLabel = "Donghua",
		description = "Imperial Dragon (Loong) • 3D/2D Cultivation Epics & Fast Multi-Server Streams",
		accentHex = 0xFF2ECC71,
		secondaryHex = 0xFFF5C542,
		bgTopHex = 0xFF0C1F15,
		bgBottomHex = 0xFF080D0B,
		mediaDomain = MediaDomain.DONGHUA,
		emblemRes = R.drawable.avatar_hd_donghua,
		illustrationRes = R.drawable.portal_donghua,
		badgeText = "IMPERIAL DRAGON • LOONG",
	),
	DRAMA(
		id = "drama",
		prefPrefix = "drama_",
		title = "YoMiTsu Drama",
		headerTitle = "YoMiTsu Drama",
		shortLabel = "Drama",
		description = "Celestial White Tiger (Baihu) • Asian Live-Action Series & Ad-Free Streams",
		accentHex = 0xFFE2E8F0,
		secondaryHex = 0xFFEF4444,
		bgTopHex = 0xFF171A24,
		bgBottomHex = 0xFF090A10,
		mediaDomain = MediaDomain.DRAMA,
		emblemRes = R.drawable.avatar_hd_drama,
		illustrationRes = R.drawable.portal_drama,
		badgeText = "WHITE TIGER • BAIHU",
	),
	;

	val isVideoWorld: Boolean
		get() = this == ANIME || this == DONGHUA || this == DRAMA

	companion object {
		val ONE_NOVEL_SUPPORT_PILLS = listOf(
			SupportPill("YouTube", "https://www.youtube.com/channel/UCYbxMgm7-zuEc5Y58L3KbLA/", 0xFFFF4D5E),
			SupportPill("Dailymotion", "https://www.dailymotion.com/user/ONENOVEL", 0xFF38BDF8),
			SupportPill("Patreon", "https://www.patreon.com/cw/Shadow_Knight_AK", 0xFFFB923C),
			SupportPill("BuyMeACoffee", "https://buymeacoffee.com/shadow_knight_ak", 0xFFF5C542),
			SupportPill("Discord", "https://discord.gg", 0xFF5865F2),
			SupportPill("Telegram", "https://t.me/+ZmskPRQo9RFmMTI1", 0xFF2AABEE),
		)

		fun fromId(id: String?): MediaWorld? =
			entries.firstOrNull { it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true) }

		fun fromDomain(domain: MediaDomain): MediaWorld = when (domain) {
			MediaDomain.COMIC -> COMIC
			MediaDomain.NOVEL -> NOVEL
			MediaDomain.ANIME -> ANIME
			MediaDomain.DONGHUA -> DONGHUA
			MediaDomain.DRAMA -> DRAMA
		}
	}
}

/**
 * The 7 interactive worlds displayed in the full-screen sliding Portal carousel
 * (6 content [MediaWorld]s + the unified YoMiTsu Tracker hub). Also supports the context-aware
 * replacement card ([MAIN_HOME]) when opened from inside a World Panel.
 */
enum class PortalWorld(
	val id: String,
	val title: String,
	val badge: String,
	val description: String,
	val accentHex: Long,
	val secondaryHex: Long,
	val bgTopHex: Long,
	val bgBottomHex: Long,
	val mediaWorld: MediaWorld?,
	@DrawableRes val emblemRes: Int,
	@DrawableRes val illustrationRes: Int,
	val enterButtonLabel: String,
) {
	ONE_NOVEL(
		id = MediaWorld.ONE_NOVEL.id,
		title = MediaWorld.ONE_NOVEL.title,
		badge = MediaWorld.ONE_NOVEL.badgeText,
		description = MediaWorld.ONE_NOVEL.description,
		accentHex = MediaWorld.ONE_NOVEL.accentHex,
		secondaryHex = MediaWorld.ONE_NOVEL.secondaryHex,
		bgTopHex = MediaWorld.ONE_NOVEL.bgTopHex,
		bgBottomHex = MediaWorld.ONE_NOVEL.bgBottomHex,
		mediaWorld = MediaWorld.ONE_NOVEL,
		emblemRes = MediaWorld.ONE_NOVEL.emblemRes,
		illustrationRes = MediaWorld.ONE_NOVEL.illustrationRes,
		enterButtonLabel = "Enter YoMiTsu One Novel",
	),
	NOVEL(
		id = MediaWorld.NOVEL.id,
		title = MediaWorld.NOVEL.title,
		badge = MediaWorld.NOVEL.badgeText,
		description = MediaWorld.NOVEL.description,
		accentHex = MediaWorld.NOVEL.accentHex,
		secondaryHex = MediaWorld.NOVEL.secondaryHex,
		bgTopHex = MediaWorld.NOVEL.bgTopHex,
		bgBottomHex = MediaWorld.NOVEL.bgBottomHex,
		mediaWorld = MediaWorld.NOVEL,
		emblemRes = MediaWorld.NOVEL.emblemRes,
		illustrationRes = MediaWorld.NOVEL.illustrationRes,
		enterButtonLabel = "Enter YoMiTsu Novel",
	),
	COMIC(
		id = MediaWorld.COMIC.id,
		title = MediaWorld.COMIC.title,
		badge = MediaWorld.COMIC.badgeText,
		description = MediaWorld.COMIC.description,
		accentHex = MediaWorld.COMIC.accentHex,
		secondaryHex = MediaWorld.COMIC.secondaryHex,
		bgTopHex = MediaWorld.COMIC.bgTopHex,
		bgBottomHex = MediaWorld.COMIC.bgBottomHex,
		mediaWorld = MediaWorld.COMIC,
		emblemRes = MediaWorld.COMIC.emblemRes,
		illustrationRes = MediaWorld.COMIC.illustrationRes,
		enterButtonLabel = "Enter YoMiTsu Comic",
	),
	ANIME(
		id = MediaWorld.ANIME.id,
		title = MediaWorld.ANIME.title,
		badge = MediaWorld.ANIME.badgeText,
		description = MediaWorld.ANIME.description,
		accentHex = MediaWorld.ANIME.accentHex,
		secondaryHex = MediaWorld.ANIME.secondaryHex,
		bgTopHex = MediaWorld.ANIME.bgTopHex,
		bgBottomHex = MediaWorld.ANIME.bgBottomHex,
		mediaWorld = MediaWorld.ANIME,
		emblemRes = MediaWorld.ANIME.emblemRes,
		illustrationRes = MediaWorld.ANIME.illustrationRes,
		enterButtonLabel = "Enter YoMiTsu Anime",
	),
	DONGHUA(
		id = MediaWorld.DONGHUA.id,
		title = MediaWorld.DONGHUA.title,
		badge = MediaWorld.DONGHUA.badgeText,
		description = MediaWorld.DONGHUA.description,
		accentHex = MediaWorld.DONGHUA.accentHex,
		secondaryHex = MediaWorld.DONGHUA.secondaryHex,
		bgTopHex = MediaWorld.DONGHUA.bgTopHex,
		bgBottomHex = MediaWorld.DONGHUA.bgBottomHex,
		mediaWorld = MediaWorld.DONGHUA,
		emblemRes = MediaWorld.DONGHUA.emblemRes,
		illustrationRes = MediaWorld.DONGHUA.illustrationRes,
		enterButtonLabel = "Enter YoMiTsu Donghua",
	),
	DRAMA(
		id = MediaWorld.DRAMA.id,
		title = MediaWorld.DRAMA.title,
		badge = MediaWorld.DRAMA.badgeText,
		description = MediaWorld.DRAMA.description,
		accentHex = MediaWorld.DRAMA.accentHex,
		secondaryHex = MediaWorld.DRAMA.secondaryHex,
		bgTopHex = MediaWorld.DRAMA.bgTopHex,
		bgBottomHex = MediaWorld.DRAMA.bgBottomHex,
		mediaWorld = MediaWorld.DRAMA,
		emblemRes = MediaWorld.DRAMA.emblemRes,
		illustrationRes = MediaWorld.DRAMA.illustrationRes,
		enterButtonLabel = "Enter YoMiTsu Drama",
	),
	TRACKER(
		id = "tracker",
		title = "YoMiTsu Tracker",
		badge = "7 LIVE TRACKERS",
		description = "MAL, ComicK, AniList, Kitsu, Shikimori, MangaBaka & Hardcover Hub",
		accentHex = 0xFF38BDF8,
		secondaryHex = 0xFFF5C542,
		bgTopHex = 0xFF0A1A26,
		bgBottomHex = 0xFF0A0A10,
		mediaWorld = null,
		emblemRes = R.drawable.avatar_hd_tracker,
		illustrationRes = R.drawable.portal_yomitsu_tracker,
		enterButtonLabel = "Enter YoMiTsu Tracker",
	),
	;

	companion object {
		val MAIN_PANEL_REPLACEMENT_ID = "main_panel"
	}
}

val MangaSource.mediaWorld: MediaWorld
	get() {
		val upper = name.uppercase()
		if (upper == "ONENOVEL" || upper.contains("ONENOVEL") || upper.contains("MTLWORLD") || upper.contains("SHADOWKNIGHT")) {
			return MediaWorld.ONE_NOVEL
		}
		return when (mediaDomain) {
			MediaDomain.NOVEL -> MediaWorld.NOVEL
			MediaDomain.ANIME -> MediaWorld.ANIME
			MediaDomain.DONGHUA -> MediaWorld.DONGHUA
			MediaDomain.DRAMA -> MediaWorld.DRAMA
			MediaDomain.COMIC -> MediaWorld.COMIC
		}
	}

val Manga.mediaWorld: MediaWorld
	get() {
		val fromSource = source.mediaWorld
		if (fromSource != MediaWorld.COMIC) return fromSource
		return if (isBookOrNovel()) MediaWorld.NOVEL else MediaWorld.COMIC
	}
