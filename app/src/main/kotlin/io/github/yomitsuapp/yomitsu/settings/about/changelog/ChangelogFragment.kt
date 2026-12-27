package io.github.yomitsuapp.yomitsu.settings.about.changelog

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.Fragment
import dagger.hilt.android.AndroidEntryPoint
import io.github.yomitsuapp.yomitsu.R

private val ClBg = Color(0xFF0D0D12)
private val ClCard = Color(0xFF161324)
private val ClCardAlt = Color(0xFF1E1A30)
private val ClPurple = Color(0xFF8B5CF6)
private val ClLavender = Color(0xFFC4A7E7)
private val ClSakura = Color(0xFFF472B6)
private val ClGreen = Color(0xFF34D399)
private val ClSky = Color(0xFF38BDF8)
private val ClMuted = Color(0xFFA59BBA)

private enum class ChangeBadge(val label: String, val color: Color) {
	NEW("NEW", ClPurple),
	IMPROVED("IMPROVED", ClSky),
	FIXED("FIXED", ClGreen),
}

private data class ChangeBullet(val badge: ChangeBadge, val text: String)

private data class ReleaseCard(
	val version: String,
	val codename: String,
	val date: String,
	val iconRes: Int,
	val highlights: List<ChangeBullet>,
)

private val Releases = listOf(
	ReleaseCard(
		version = "v${io.github.yomitsuapp.yomitsu.BuildConfig.VERSION_NAME}",
		codename = "Auto-Screenshot Reporter, CI & Security",
		date = "2026-12-27",
		iconRes = R.drawable.ic_emblem_main,
		highlights = listOf(
			ChangeBullet(ChangeBadge.NEW, "In-App Auto-Screenshot GitHub Issue Reporter (ReportIssueBottomSheet + GitHubIssueReporter): automatic PixelCopy capture, sensitive-token redaction, gallery attach, duplicate +1 detection, and inline screenshot upload."),
			ChangeBullet(ChangeBadge.NEW, "Automatic 'Report Broken Source' button inside catalog/list error states and the Watch Screen error overlay, routing parsers to YoMitsuApp/yomitsu-parsers and app bugs to YoMitsuApp/YoMiTsu."),
			ChangeBullet(ChangeBadge.NEW, "'Report Bug / Broken Source' added across Root Settings, all 6 Panel Settings hubs, Tracker menu & About screen."),
			ChangeBullet(ChangeBadge.IMPROVED, "Standardized release APK naming (YoMiTsu-android-v5.0.5.apk) with cross-platform naming convention prepared for upcoming Kotlin Multiplatform builds."),
			ChangeBullet(ChangeBadge.FIXED, "Patched all 13 Dependabot alerts in web/package-lock.json (undici 7.30.5 & sharp 0.35.6)."),
			ChangeBullet(ChangeBadge.FIXED, "Fixed GitHub Actions CI workflows across YoMiTsu and yomitsu-parsers (YoMiTsuMediaDomainTest, Robolectric cache, non-interactive 20-min Sync Upstream Parsers timeout & verify_ci.sh)."),
		),
	),
	ReleaseCard(
		version = "v5.0.4",
		codename = "Nav Ambience & 37 Icon Animations",
		date = "2026-12-27",
		iconRes = R.drawable.ic_emblem_main,
		highlights = listOf(
			ChangeBullet(ChangeBadge.NEW, "Independent bottom-nav ambient animations across all 8 panels: localized 96dp snowfall & snow cap, left-to-right neon circuit border/bridge, and hopping Jade Rabbit."),
			ChangeBullet(ChangeBadge.NEW, "3 separate ON/OFF toggles in Settings → Appearance → Navigation Animations and every World Panel's Settings (instant reactive apply, zero restart)."),
			ChangeBullet(ChangeBadge.NEW, "37 static-square Kotatsu-style startup animations paired 1-to-1 with all 37 black-cat launcher icons (zero outer square bounce, inner elements animate, single clean cold-start handoff)."),
			ChangeBullet(ChangeBadge.IMPROVED, "Watch screen server dropdown now displays real website <option> server labels (e.g., Hardsub English Dailymotion AX) extracted directly by yomitsu-parsers."),
			ChangeBullet(ChangeBadge.IMPROVED, "Deferred non-critical cold-start network work by 1500ms and reduced glass backdrop overdraw for locked 60/120fps startup and scrolling."),
			ChangeBullet(ChangeBadge.FIXED, "Centered the last card in YoMiTsu Tracker Portal, formatted MangaBaka & tracker ratings to 1 decimal place (e.g., 66.7%), and fixed Tracker signed-in count."),
			ChangeBullet(ChangeBadge.FIXED, "Removed OS splash double static-logo flash and cleaned up obsolete Flutter-era scripts."),
		),
	),
	ReleaseCard(
		version = "v5.0.2",
		codename = "Matrix Live, Modular Streaming & HD Brand",
		date = "2026-12-27",
		iconRes = R.drawable.ic_emblem_main,
		highlights = listOf(
			ChangeBullet(ChangeBadge.NEW, "Pure-Kotlin Matrix (matrix.org) live public panel/series/episode rooms + Private Chats & Invites tab with bottom-pinned imePadding() composer."),
			ChangeBullet(ChangeBadge.NEW, "One-time game-style illustrated Global & Per-Panel onboarding cards + automatic cold-start GitHub Release in-app APK updater."),
			ChangeBullet(ChangeBadge.NEW, "Upgraded 29 modular YoMiTsu streaming parsers (KissKH JSON API + Base64 AnimeShinobi mirror decoder + download link extraction)."),
			ChangeBullet(ChangeBadge.NEW, "Watch Screen episode view mode switcher (Compact, List, Button, Icon), quick server pills, download mirror picker & live Matrix room button."),
			ChangeBullet(ChangeBadge.NEW, "Full multi-nav YoMiTsu Tracker panel shell (Home, Feed, Portal, Sources, History + detached Discussion) across all 7 trackers."),
			ChangeBullet(ChangeBadge.NEW, "Privacy-safe Telegram live install, 24h health heartbeat & next-launch crash reporter via BuildConfig secrets."),
			ChangeBullet(ChangeBadge.IMPROVED, "Detached top bar brand lockup, HD non-star YoMiTsu emblem, HD empty/error artwork, YoMiTsu Heroes/Emblems avatars & frosted glass 3-dot menus."),
			ChangeBullet(ChangeBadge.IMPROVED, "Dynamic BuildConfig.VERSION_NAME everywhere, real MediaWiki character portraits + 7 categorized lore cards & SQLite per-panel Statistics filtering."),
			ChangeBullet(ChangeBadge.FIXED, "Portal Octagon right-edge clipping, Settings single-tap back-navigation & exact YoMiTsu One Novel creator links."),
		),
	),
	ReleaseCard(
		version = "v5.0.1",
		codename = "Multi-World Glass Portal",
		date = "2026-12-27",
		iconRes = R.drawable.ic_emblem_main,
		highlights = listOf(
			ChangeBullet(ChangeBadge.NEW, "7 full-res AI character illustrations bundled in drawable-nodpi across the Sliding Portal & frosted glass backdrops."),
			ChangeBullet(ChangeBadge.NEW, "Customizable Portal shapes (Circle, Rectangle, Diamond, Hexagon, Octagon) & Logo/Brand Color Studio (presets + RGB/Hex)."),
			ChangeBullet(ChangeBadge.NEW, "Exact 5-slot always-visible bottom bar + detached circular Discussion button (Main: History, Wiki, Portal, Statistics, Settings; Worlds: History, Updates, Portal, Sources, Settings)."),
			ChangeBullet(ChangeBadge.NEW, "Context-aware Portal self-replacement card (active world becomes YoMiTsu Main Panel) & YoMiTsu One Novel support pills + custom sources."),
			ChangeBullet(ChangeBadge.NEW, "RPG Codex Wiki Explorer (+ Add Wiki + live MediaWiki search + game-like character sheet) & Global Statistics panel dropdown."),
			ChangeBullet(ChangeBadge.NEW, "Redesigned Watch Screen (embedded Media3 player, Server dropdown, Lights Off toggle, in-app browser Downloads, Episode List & threaded Comments)."),
			ChangeBullet(ChangeBadge.NEW, "Global + Track button on Series Detail Pages & live 7-tracker hub (MAL, ComicK, AniList, Kitsu, Shikimori, MangaBaka, Hardcover)."),
			ChangeBullet(ChangeBadge.IMPROVED, "Seamless auto-appending chapter reader in YoMiTsu Novel & non-destructive Comic (General / Hentai 18+) & Anime (General / 18+) source splits."),
			ChangeBullet(ChangeBadge.FIXED, "Top bars and bottom navigation bars never auto-hide on scroll; cold-start boots instantly into responsive Global History with zero blocking popups."),
		),
	),
	ReleaseCard(
		version = "v5.0.0",
		codename = "Midnight Neko",
		date = "2026-12-27",
		iconRes = R.drawable.ic_neko_digital_neko,
		highlights = listOf(
			ChangeBullet(ChangeBadge.NEW, "37 selectable black-cat app icons across 6 categories with favorites, recents, live preview & locked persistence."),
			ChangeBullet(ChangeBadge.NEW, "Startup Animation Studio with 12 pure-Kotlin Canvas launch choreographies, icon pairing, speed control & persistence modes."),
			ChangeBullet(ChangeBadge.NEW, "Floating Capsule default navigation bar + Navigation Style selector (Floating Capsule, Sticky, Auto-Hide, Translucent Frosted)."),
			ChangeBullet(ChangeBadge.NEW, "Main YoMiTsu Hub landing screen (Global History, Statistics, Discussion, Settings) + center 6-Portal parallax switcher."),
			ChangeBullet(ChangeBadge.NEW, "Cloned per-panel settings (PanelSettingsDelegate) with isolated preferences for Comic, Novel, Anime, Donghua, Drama & Tracking."),
			ChangeBullet(ChangeBadge.IMPROVED, "Midnight Neko dark-purple palette (#0D0D12 / #161324 / #8B5CF6 / #C4A7E7 / #F472B6), glowing filter pills & black-cat avatars."),
			ChangeBullet(ChangeBadge.IMPROVED, "Automated 6-hour upstream parser sync workflow in YoMitsuApp/yomitsu-parsers preserving all custom YoMiTsu sources."),
			ChangeBullet(ChangeBadge.FIXED, "Global Discussion wired to YoMitsuApp/yomitsu-discussion + OAuth & Discord badge bridge (resolving unreachable community.yomitsu.app)."),
			ChangeBullet(ChangeBadge.FIXED, "About screen separates Discord Community & Telegram Group cleanly and labels Content sources (Comic • Novel • Video)."),
		),
	),
	ReleaseCard(
		version = "v4.0.0",
		codename = "Pure Kotlin Migration",
		date = "2026-12-26",
		iconRes = R.drawable.ic_neko_midnight_reader,
		highlights = listOf(
			ChangeBullet(ChangeBadge.NEW, "100% pure-Kotlin native Android codebase preserving full Kotatsu-Redo reader, Room DB, downloads & trackers."),
			ChangeBullet(ChangeBadge.NEW, "Unified 1,200+ upstream comic parsers with 17 custom Novel, Anime, Donghua & Drama parsers in YoMitsuApp/yomitsu-parsers."),
			ChangeBullet(ChangeBadge.NEW, "Native Media3 / ExoPlayer VideoPlayerActivity, Chrome Custom Tabs PKCE OAuth & unlimited nested comment replies."),
			ChangeBullet(ChangeBadge.FIXED, "Fixed FastScroller crash with FragmentContainerView & detachRecyclerView NullPointerException on tab switching."),
		),
	),
	ReleaseCard(
		version = "v3.5.5",
		codename = "Legacy Flutter Archive",
		date = "2026-12-26",
		iconRes = R.drawable.ic_neko_moonlight_dream,
		highlights = listOf(
			ChangeBullet(ChangeBadge.IMPROVED, "Preserved full Flutter v3.5.5+20 history safely on branch origin/legacy-flutter-v3."),
			ChangeBullet(ChangeBadge.FIXED, "Rotated Telegram community invite link and added Kotatsu-Redo chapter sheet & immersive HUD baselines."),
		),
	),
)

@AndroidEntryPoint
class ChangelogFragment : Fragment() {

	override fun onCreateView(
		inflater: LayoutInflater,
		container: ViewGroup?,
		savedInstanceState: Bundle?,
	): View = ComposeView(requireContext()).apply {
		setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
		setContent {
			MaterialTheme {
				IllustratedChangelogScreen()
			}
		}
	}

	override fun onResume() {
		super.onResume()
		activity?.setTitle(R.string.changelog)
	}
}

@Composable
private fun IllustratedChangelogScreen() {
	Surface(modifier = Modifier.fillMaxSize(), color = ClBg) {
		LazyColumn(
			contentPadding = PaddingValues(16.dp),
			verticalArrangement = Arrangement.spacedBy(14.dp),
		) {
			item {
				Row(
					modifier = Modifier
						.fillMaxWidth()
						.clip(RoundedCornerShape(24.dp))
						.background(Brush.linearGradient(listOf(ClCardAlt, ClCard, Color(0xFF241642))))
						.border(1.dp, ClPurple.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
						.padding(16.dp),
					verticalAlignment = Alignment.CenterVertically,
				) {
					Image(
						painter = painterResource(R.drawable.yomitsu_neko_brand),
						contentDescription = "YoMiTsu",
						contentScale = ContentScale.Crop,
						modifier = Modifier
							.size(60.dp)
							.clip(RoundedCornerShape(16.dp)),
					)
					Spacer(Modifier.width(12.dp))
					Column {
						Text("WHAT'S NEW IN YOMITSU", color = ClSakura, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
						Text("Illustrated Release Notes", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
						Text("Midnight Neko • Track • Read • Watch • Enjoy", color = ClLavender, fontSize = 11.sp)
					}
				}
			}

			items(Releases, key = { it.version }) { release ->
				Column(
					modifier = Modifier
						.fillMaxWidth()
						.clip(RoundedCornerShape(22.dp))
						.background(ClCard)
						.border(1.dp, ClPurple.copy(alpha = 0.30f), RoundedCornerShape(22.dp))
						.padding(16.dp),
					verticalArrangement = Arrangement.spacedBy(10.dp),
				) {
					Row(verticalAlignment = Alignment.CenterVertically) {
						Image(
							painter = painterResource(release.iconRes),
							contentDescription = release.codename,
							contentScale = ContentScale.Crop,
							modifier = Modifier
								.size(46.dp)
								.clip(RoundedCornerShape(14.dp))
								.border(1.dp, ClPurple.copy(alpha = 0.6f), RoundedCornerShape(14.dp)),
						)
						Spacer(Modifier.width(12.dp))
						Column(modifier = Modifier.weight(1f)) {
							Text(
								text = "${release.version} — ${release.codename}",
								color = Color.White,
								fontSize = 16.sp,
								fontWeight = FontWeight.Bold,
							)
							Text(release.date, color = ClMuted, fontSize = 11.sp)
						}
					}

					release.highlights.forEach { bullet ->
						Row(
							verticalAlignment = Alignment.Top,
							horizontalArrangement = Arrangement.spacedBy(8.dp),
						) {
							Box(
								modifier = Modifier
									.padding(top = 2.dp)
									.clip(RoundedCornerShape(6.dp))
									.background(bullet.badge.color.copy(alpha = 0.22f))
									.border(1.dp, bullet.badge.color.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
									.padding(horizontal = 6.dp, vertical = 2.dp),
							) {
								Text(
									text = bullet.badge.label,
									color = Color.White,
									fontSize = 9.sp,
									fontWeight = FontWeight.Bold,
								)
							}
							Text(
								text = bullet.text,
								color = Color(0xFFEAE4F5),
								fontSize = 12.sp,
								lineHeight = 17.sp,
								modifier = Modifier.weight(1f),
							)
						}
					}
				}
			}
			item { Spacer(Modifier.height(16.dp)) }
		}
	}
}
