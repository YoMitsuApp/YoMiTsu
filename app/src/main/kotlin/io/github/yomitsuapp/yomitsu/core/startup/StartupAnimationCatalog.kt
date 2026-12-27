package io.github.yomitsuapp.yomitsu.core.startup

import androidx.annotation.DrawableRes
import io.github.yomitsuapp.yomitsu.R

data class StartupAnimationEntry(
	val id: String,
	val title: String,
	val subtitle: String,
	val baseDurationMs: Int,
	val accentHex: Long,
	val secondaryHex: Long,
	@DrawableRes val previewIconRes: Int,
	val isLightweight: Boolean = false,
)

/**
 * 37 bespoke static-square Kotatsu-style launch animations paired 1-to-1 with every icon in
 * [io.github.yomitsuapp.yomitsu.core.icons.AppIconCatalog].
 *
 * The outer rounded-square frame stays 100% stationary — only inner artwork elements animate.
 */
object StartupAnimationCatalog {

	val entries: List<StartupAnimationEntry> = listOf(
		// Original (5)
		StartupAnimationEntry("digital_neko", "Digital Neko", "Blinking eyes, pulsing laptop & floating lantern", 840, 0xFF8B5CF6, 0xFFF472B6, R.drawable.ic_neko_digital_neko),
		StartupAnimationEntry("yomitsu_crest", "YoMiTsu Crest", "Orbiting sakura ring & glowing paw pulse", 780, 0xFFA855F7, 0xFFF472B6, R.drawable.ic_neko_yomitsu_crest, isLightweight = true),
		StartupAnimationEntry("laptop_peek", "Peek Neko", "Cat blinks, twitches ears & laptop glows", 820, 0xFF8B5CF6, 0xFFC4A7E7, R.drawable.ic_neko_laptop_peek),
		StartupAnimationEntry("portal_neko", "Portal Neko", "Swirling portal rings & floating comic shards", 860, 0xFF9333EA, 0xFF38BDF8, R.drawable.ic_neko_portal_neko),
		StartupAnimationEntry("cozy_laptop", "Cozy Laptop", "Screen shimmer, drifting steam & warm heart", 840, 0xFFC4A7E7, 0xFFF472B6, R.drawable.ic_neko_cozy_laptop),

		// Reader (9)
		StartupAnimationEntry("midnight_reader", "Midnight Reader", "Fluttering book pages & rising mug steam", 840, 0xFFA78BFA, 0xFFFDE68A, R.drawable.ic_neko_midnight_reader),
		StartupAnimationEntry("manga_companion", "Manga Companion", "Peaceful breathing glint & floating Zzz", 820, 0xFFA78BFA, 0xFFC4A7E7, R.drawable.ic_neko_manga_companion),
		StartupAnimationEntry("scholar_neko", "Scholar Neko", "Glowing stylus sweep & sparkle ink trail", 830, 0xFF8B5CF6, 0xFF38BDF8, R.drawable.ic_neko_scholar_neko),
		StartupAnimationEntry("bookmark_cat", "Bookmark Cat", "Soft peek glint & glowing box paw badge", 800, 0xFF9333EA, 0xFFC4A7E7, R.drawable.ic_neko_bookmark_cat),
		StartupAnimationEntry("sakura_reader", "Sakura Reader", "Sakura petals drifting across open pages", 860, 0xFFF472B6, 0xFFC4A7E7, R.drawable.ic_neko_sakura_reader),
		StartupAnimationEntry("library_neko", "Library Neko", "Warm lantern shelves glow & drifting dust", 850, 0xFF8B5CF6, 0xFFF5C542, R.drawable.ic_neko_library_neko),
		StartupAnimationEntry("book_heart", "Book Heart", "Soft floating heart pulses above favorite books", 820, 0xFFF472B6, 0xFFA855F7, R.drawable.ic_neko_book_heart),
		StartupAnimationEntry("book_nap", "Book Nap", "Cozy nap aura & twinkling quiet-night stars", 820, 0xFFA78BFA, 0xFFC4A7E7, R.drawable.ic_neko_book_nap),
		StartupAnimationEntry("melody_books", "Melody Books", "Floating music notes rising from tall stack", 840, 0xFF8B5CF6, 0xFF38BDF8, R.drawable.ic_neko_melody_books),

		// Streamer & Gaming (8)
		StartupAnimationEntry("night_streamer", "Night Streamer", "Pulsing play triangle & glowing headset halo", 820, 0xFF8B5CF6, 0xFF38BDF8, R.drawable.ic_neko_night_streamer),
		StartupAnimationEntry("cinematic_neko", "Cinematic Neko", "CRT scanline sweep & blinking antenna tip", 850, 0xFF7C3AED, 0xFFC4A7E7, R.drawable.ic_neko_cinematic_neko),
		StartupAnimationEntry("drama_night", "Drama Night", "Stage spotlight sweep across velvet curtains", 860, 0xFF9333EA, 0xFFF472B6, R.drawable.ic_neko_drama_night),
		StartupAnimationEntry("gamer_neko", "Gamer Neko", "Glowing controller buttons & floating pixel heart", 820, 0xFFA855F7, 0xFFF472B6, R.drawable.ic_neko_gamer_neko),
		StartupAnimationEntry("audio_neko", "Audio Neko", "Animated neon TTS equalizer bars & ear pulse", 800, 0xFF8B5CF6, 0xFF38BDF8, R.drawable.ic_neko_audio_neko, isLightweight = true),
		StartupAnimationEntry("popcorn_neko", "Popcorn Neko", "Bouncing popcorn sparkles & soda fizz bubbles", 830, 0xFFF472B6, 0xFFFDE68A, R.drawable.ic_neko_popcorn_neko),
		StartupAnimationEntry("clapper_neko", "Director Neko", "Clapperboard light snap & play flash", 790, 0xFF8B5CF6, 0xFF38BDF8, R.drawable.ic_neko_clapper_neko, isLightweight = true),
		StartupAnimationEntry("lo_fi_neko", "Lo-Fi Neko", "Gentle beat bars & warm laptop glow wave", 840, 0xFFA78BFA, 0xFF38BDF8, R.drawable.ic_neko_lo_fi_neko),

		// Mobile & Tablet (6)
		StartupAnimationEntry("pocket_neko", "Pocket Neko", "Screen glow pulse & floating music sparks", 810, 0xFF8B5CF6, 0xFF38BDF8, R.drawable.ic_neko_pocket_neko),
		StartupAnimationEntry("tablet_companion", "Tablet Companion", "Diagonal tablet shimmer & pulsing chat heart", 830, 0xFFC4A7E7, 0xFFF472B6, R.drawable.ic_neko_tablet_companion),
		StartupAnimationEntry("beanbag_neko", "Beanbag Neko", "Soft reading screen glow & cozy breathing", 820, 0xFFA78BFA, 0xFFC4A7E7, R.drawable.ic_neko_beanbag_neko),
		StartupAnimationEntry("paw_phone", "Paw Phone", "Glowing paw badge pulse & sparkle dots", 800, 0xFFA855F7, 0xFFF472B6, R.drawable.ic_neko_paw_phone, isLightweight = true),
		StartupAnimationEntry("hoodie_scroll", "Hoodie Neko", "Upward scroll light & soft eye gleam", 830, 0xFF8B5CF6, 0xFFC4A7E7, R.drawable.ic_neko_hoodie_scroll),
		StartupAnimationEntry("stylus_neko", "Stylus Neko", "Luminous stylus arc sweeping across tablet", 820, 0xFF38BDF8, 0xFFA855F7, R.drawable.ic_neko_stylus_neko),

		// Cozy & Japanese (7)
		StartupAnimationEntry("moonlight_dream", "Moonlight Dream", "Crescent moon shimmer & drifting sakura", 860, 0xFFC4A7E7, 0xFFFDE68A, R.drawable.ic_neko_moonlight_dream),
		StartupAnimationEntry("shrine_neko", "Shrine Neko", "Full-moon aura behind the torii silhouette", 860, 0xFFF472B6, 0xFFFDE68A, R.drawable.ic_neko_shrine_neko),
		StartupAnimationEntry("window_neko", "Window Neko", "Twinkling window lights, curtain sway & steam", 860, 0xFFA78BFA, 0xFFF5C542, R.drawable.ic_neko_window_neko),
		StartupAnimationEntry("cloud_dream", "Cloud Dream", "Hanging star twinkle & dreamy lavender aura", 850, 0xFFC4A7E7, 0xFF38BDF8, R.drawable.ic_neko_cloud_dream),
		StartupAnimationEntry("pagoda_moon", "Pagoda Moon", "Moonlit water ripple & glowing lantern beam", 860, 0xFFA78BFA, 0xFFFDE68A, R.drawable.ic_neko_pagoda_moon),
		StartupAnimationEntry("sakura_crescent", "Sakura Moon", "Orbiting cherry blossoms around crescent glow", 850, 0xFFF472B6, 0xFFC4A7E7, R.drawable.ic_neko_sakura_crescent),
		StartupAnimationEntry("blossom_orbit", "Blossom Orbit", "Swirling sakura moon wreath & floating petals", 860, 0xFFF472B6, 0xFFA855F7, R.drawable.ic_neko_blossom_orbit),

		// Minimal & Neon (2)
		StartupAnimationEntry("neon_neko", "Neon Neko", "Neon contour pulse & glowing play triangle", 770, 0xFF8B5CF6, 0xFFEC4899, R.drawable.ic_neko_neon_neko, isLightweight = true),
		StartupAnimationEntry("silent_night", "Silent Night", "Guiding star twinkle & soft ear-rim glow", 760, 0xFFA78BFA, 0xFF38BDF8, R.drawable.ic_neko_silent_night, isLightweight = true),
	)

	val defaultAnimation: StartupAnimationEntry = entries.first()

	fun findById(id: String?): StartupAnimationEntry {
		if (id.isNullOrBlank()) return defaultAnimation
		entries.firstOrNull { it.id == id }?.let { return it }
		// Gracefully map legacy v5.0.0 IDs onto their closest static-square counterpart
		val mapped = when (id) {
			"sakura_night" -> "sakura_crescent"
			"story_universe" -> "library_neko"
			"cozy_kotatsu" -> "window_neko"
			"purple_paw" -> "yomitsu_crest"
			else -> return defaultAnimation
		}
		return entries.firstOrNull { it.id == mapped } ?: defaultAnimation
	}
}
