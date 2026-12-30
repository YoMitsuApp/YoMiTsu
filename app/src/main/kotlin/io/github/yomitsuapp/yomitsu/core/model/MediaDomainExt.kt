package io.github.yomitsuapp.yomitsu.core.model

import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.parsers.core.PanelWorld
import io.github.yomitsuapp.parsers.model.Manga
import io.github.yomitsuapp.parsers.model.MangaSource
import io.github.yomitsuapp.parsers.model.MediaDomain
import io.github.yomitsuapp.parsers.model.ParserMangaSource
import io.github.yomitsuapp.parsers.model.mediaDomain as contentMediaDomain

/**
 * Resolves the YoMiTsu [MediaDomain] (`COMIC`, `NOVEL`, `ANIME`, `DONGHUA`, `DRAMA`)
 * for any [MangaSource]. Upstream comic parsers and local archives default to [MediaDomain.COMIC].
 */
val MangaSource.mediaDomain: MediaDomain
	get() = when (this) {
		is MangaSourceInfo -> mangaSource.mediaDomain
		is ParserMangaSource -> this.contentType.contentMediaDomain
		else -> when (name.uppercase()) {
			"SONICMTL", "ONENOVEL", "WTRLAB", "NOVELHALL", "NOVGO", "NOVELBUDDY",
			"QIDIAN", "WUXIACLICK", "ALLNOVEL", "NOVELFULL", "READNOVELFULL", "NOVELNICE",
			"FREEWEBNOVEL", "LIBREAD", "FANMTL", "WUXIABOX", "MTLNOVELME", "MTLBOOKS",
			"LNMTL", "NOVELPIA", "PAWREAD", "READONLINEFREEBOOK", "HIRAETH", "NOBADNOVEL",
			"KNOXT", "RANOVEL", "NOVELFULLNET", "MVLEMPYR", "RANOBES", "LNORI", "NOVELHI", "NINEKAFE",
			"CHIKARI_NOVELS", "GOBLINSHELF", "WETRIEDTLS",
			-> MediaDomain.NOVEL
			"ANIMEXIN", "DONGHUASTREAM", "DONGHUAWORLD", "LUCIFERDONGHUA", "ANILISTDONGHUA",
			"DONGHUA4K", "ANIMEKHOR", "LMANIME", "CHIKIANIMATION", "ANIME4I", "MYDONGHUA",
			"NARULDONGHUA", "WOWTOPIX", "DONGHUANATION", "ANIMEKILL",
			-> MediaDomain.DONGHUA
			"ANILISTANIME", "HIANIME", "ANIMECUBE", "ANIMELOADS", "ANISTREAM",
			"ANIMOTVSLASH", "NINEANIMESTV", "ANIWATCHTV", "ZANIX", "WATCHANIMEWORLD",
			"ANIMEGG", "ANIMIXPLAY", "ANIWAVE", "KOTOTV", "ANIHQ", "ANIWORLD",
			"ANIMEFOX", "REANIME", "ANIV", "ANIDREAM", "ANIKAGE", "ANIMEKAI", "ITASHA",
			-> MediaDomain.ANIME
			"DRAMACOOL", "KISSKH", "KISSKH_ORG", "ASIANC", "ASIANLOAD", "MYASIANTV", "DRAMAHQ",
			"DRAMANICE", "KISSASIA", "KISSASIAN", "KISSBAE", "KSHOW123", "ONETOUCHTV",
			"ONLYKDRAMA", "DRAMADEX", "MKVDRAMA", "DRAMADAY", "GOPLAY", "DRAMAHOOD", "ZOKAJ",
			-> MediaDomain.DRAMA
			else -> MediaDomain.COMIC
		}
	}

val Manga.mediaDomain: MediaDomain
	get() = when {
		source.mediaDomain != MediaDomain.COMIC -> source.mediaDomain
		isBookOrNovel() -> MediaDomain.NOVEL
		else -> MediaDomain.COMIC
	}

fun MangaSource.isStreamingDomain(): Boolean = when (mediaDomain) {
	MediaDomain.ANIME, MediaDomain.DONGHUA, MediaDomain.DRAMA -> true
	MediaDomain.COMIC, MediaDomain.NOVEL -> false
}

fun Manga.isStreamingMedia(): Boolean = source.isStreamingDomain()

fun MediaDomain.displayLabel(): String = when (this) {
	MediaDomain.COMIC -> "Comics"
	MediaDomain.NOVEL -> "Novels"
	MediaDomain.ANIME -> "Anime"
	MediaDomain.DONGHUA -> "Donghua"
	MediaDomain.DRAMA -> "Dramas"
}

fun MediaDomain.relatedHeading(): String = PanelWorld.relatedHeadingForDomain(name)

fun MediaDomain.relatedHeadingResId(): Int = when (this) {
	MediaDomain.DONGHUA -> R.string.related_donghua
	MediaDomain.ANIME -> R.string.related_anime
	MediaDomain.NOVEL -> R.string.related_novel
	MediaDomain.DRAMA -> R.string.related_drama
	MediaDomain.COMIC -> R.string.related_comic
}

fun Manga.matchesRelatedSeed(seed: Manga): Boolean {
	val mySource = this.source.unwrap()
	val seedSource = seed.source.unwrap()
	return mySource.name.equals(seedSource.name, ignoreCase = true) &&
		this.id != seed.id &&
		this.mediaDomain == seed.mediaDomain
}
