package io.github.yomitsuapp.yomitsu.core.github

import androidx.annotation.DrawableRes
import io.github.yomitsuapp.yomitsu.R

enum class ReleaseSectionKind(val displayTitle: String, val badgeLabel: String, val colorHex: Long) {
	NEW_FEATURES("New Features", "NEW", 0xFF8B5CF6),
	SOURCE_FIXES("Source & Parser Fixes", "SOURCES", 0xFFF5C542),
	BUG_FIXES("Bug Fixes", "FIXED", 0xFF34D399),
	SECURITY_PERF("Security & Performance", "SECURITY", 0xFF38BDF8),
	OTHER("Highlights", "INFO", 0xFFC4A7E7),
}

data class ReleaseSection(
	val title: String,
	val kind: ReleaseSectionKind,
	val items: List<String>,
)

data class ReleaseNotesEntry(
	val version: String,
	val tagName: String,
	val codename: String,
	val publishedDate: String,
	val htmlUrl: String,
	val sections: List<ReleaseSection>,
	val isFromGitHub: Boolean = false,
	@DrawableRes val iconRes: Int = R.drawable.ic_emblem_main,
)

/**
 * Parses Markdown GitHub release bodies into structured, categorized sections and provides rich
 * offline bundled notes for recent YoMiTsu releases so Update Cards and Changelog screens never
 * collapse to a raw URL.
 */
object ReleaseNotesHelper {

	private const val REPO_RELEASE_BASE = "https://github.com/YoMitsuApp/YoMiTsu/releases/tag/"
	private val HEADING_REGEX = Regex("""^#{1,4}\s+(.+?)\s*$""")
	private val BULLET_REGEX = Regex("""^\s*[-*•]\s+(.+?)\s*$""")
	private val NUMBERED_REGEX = Regex("""^\s*\d+\.\s+(.+?)\s*$""")
	private val URL_ONLY_REGEX = Regex("""^https?://\S+$""")
	private val MD_LINK_REGEX = Regex("""\[([^\]]+)]\(([^)]+)\)""")
	private val BOLD_CODE_STRIP = Regex("""\*\*([^*]+)\*\*|__([^_]+)__|`([^`]+)`""")

	fun normalizeVersionKey(raw: String): String = raw.trim().removePrefix("v").removePrefix("V")

	fun formatIsoDate(iso: String?): String {
		if (iso.isNullOrBlank()) return ""
		return iso.take(10)
	}

	fun cleanInlineMarkdown(raw: String): String {
		val unlinked = MD_LINK_REGEX.replace(raw) { it.groupValues[1] }
		return BOLD_CODE_STRIP.replace(unlinked) { m ->
			m.groupValues[1].ifEmpty { m.groupValues[2].ifEmpty { m.groupValues[3] } }
		}.trim()
	}

	fun classifySection(heading: String): ReleaseSectionKind {
		val h = heading.lowercase()
		return when {
			"source" in h || "parser" in h || "scraper" in h -> ReleaseSectionKind.SOURCE_FIXES
			"security" in h || "dependabot" in h || "perf" in h || "ci" in h || "speed" in h || "naming" in h -> ReleaseSectionKind.SECURITY_PERF
			"fix" in h || "bug" in h || "repair" in h -> ReleaseSectionKind.BUG_FIXES
			"new" in h || "feature" in h || "highlight" in h || "what's new" in h || "whats new" in h || "splash" in h || "upgrade" in h -> ReleaseSectionKind.NEW_FEATURES
			else -> ReleaseSectionKind.OTHER
		}
	}

	fun isMeaningfulReleaseBody(body: String?): Boolean {
		if (body.isNullOrBlank()) return false
		val lines = body.lines().map { it.trim() }.filter { it.isNotEmpty() }
		val useful = lines.filterNot { line ->
			URL_ONLY_REGEX.matches(line) ||
				line.startsWith("**Full Changelog**:", ignoreCase = true) ||
				line.startsWith("Full Changelog:", ignoreCase = true) ||
				line.startsWith("<!--")
		}
		if (useful.isEmpty()) return false
		val joined = useful.joinToString(" ") { cleanInlineMarkdown(it) }
		return joined.length >= 28 && !URL_ONLY_REGEX.matches(joined)
	}

	fun parseMarkdownSections(body: String?): List<ReleaseSection> {
		if (body.isNullOrBlank()) return emptyList()
		val sections = mutableListOf<ReleaseSection>()
		var currentTitle = "What's New"
		var currentKind = ReleaseSectionKind.NEW_FEATURES
		var currentItems = mutableListOf<String>()

		fun flush() {
			if (currentItems.isNotEmpty()) {
				sections += ReleaseSection(
					title = currentTitle,
					kind = currentKind,
					items = currentItems.toList(),
				)
				currentItems = mutableListOf()
			}
		}

		for (rawLine in body.lines()) {
			val line = rawLine.trim()
			if (line.isEmpty() || line.startsWith("<!--") || line == "---" || line == "***") continue
			if (line.startsWith("**Full Changelog**:", ignoreCase = true) || line.startsWith("Full Changelog:", ignoreCase = true)) continue
			if (URL_ONLY_REGEX.matches(line)) continue

			val headingMatch = HEADING_REGEX.matchEntire(line)
			if (headingMatch != null) {
				flush()
				val rawHeading = cleanInlineMarkdown(headingMatch.groupValues[1])
					.removePrefix("🚀").removePrefix("✨").removePrefix("🐛").removePrefix("🔒").trim()
				currentTitle = rawHeading.ifBlank { "Highlights" }
				currentKind = classifySection(currentTitle)
				continue
			}

			val bulletMatch = BULLET_REGEX.matchEntire(line) ?: NUMBERED_REGEX.matchEntire(line)
			if (bulletMatch != null) {
				val text = cleanInlineMarkdown(bulletMatch.groupValues[1])
				if (text.isNotBlank() && !URL_ONLY_REGEX.matches(text)) {
					currentItems += text
				}
				continue
			}

			// Ignore bare "YoMiTsu v5.0.5" title echoes, keep substantive prose lines
			val cleaned = cleanInlineMarkdown(line)
			if (cleaned.length >= 16 && !URL_ONLY_REGEX.matches(cleaned) && !cleaned.startsWith("SHA-256")) {
				currentItems += cleaned
			}
		}
		flush()
		return sections
	}

	fun resolveStructuredSections(version: String, githubBody: String?): List<ReleaseSection> {
		val parsed = if (isMeaningfulReleaseBody(githubBody)) parseMarkdownSections(githubBody) else emptyList()
		val bundled = findBundledByVersion(version)
		return when {
			parsed.isNotEmpty() && (parsed.sumOf { it.items.size } >= 3 || bundled == null) -> parsed
			bundled != null -> bundled.sections
			parsed.isNotEmpty() -> parsed
			else -> listOf(
				ReleaseSection(
					title = "Highlights",
					kind = ReleaseSectionKind.OTHER,
					items = listOf("Stability improvements, parser updates, and UI refinements."),
				),
			)
		}
	}

	fun findBundledByVersion(version: String): ReleaseNotesEntry? {
		val key = normalizeVersionKey(version)
		return bundledReleases.firstOrNull { normalizeVersionKey(it.version) == key }
	}

	fun mergeWithBundled(remote: List<ReleaseNotesEntry>): List<ReleaseNotesEntry> {
		val byKey = linkedMapOf<String, ReleaseNotesEntry>()
		for (r in remote) {
			val key = normalizeVersionKey(r.version)
			val bundled = findBundledByVersion(key)
			val mergedSections = if (r.sections.sumOf { it.items.size } >= 3 || bundled == null) {
				r.sections
			} else {
				bundled.sections
			}
			byKey[key] = r.copy(
				codename = if (r.codename.isNotBlank() && !r.codename.equals("YoMiTsu ${r.tagName}", true)) r.codename else bundled?.codename ?: r.codename,
				publishedDate = r.publishedDate.ifBlank { bundled?.publishedDate.orEmpty() },
				sections = mergedSections,
				iconRes = bundled?.iconRes ?: r.iconRes,
				isFromGitHub = true,
			)
		}
		for (b in bundledReleases) {
			val key = normalizeVersionKey(b.version)
			if (key !in byKey) {
				byKey[key] = b
			}
		}
		return byKey.values.sortedWith { a, b ->
			val va = runCatching { VersionId(normalizeVersionKey(a.version)) }.getOrNull()
			val vb = runCatching { VersionId(normalizeVersionKey(b.version)) }.getOrNull()
			when {
				va != null && vb != null -> vb.compareTo(va)
				else -> b.version.compareTo(a.version)
			}
		}
	}

	val bundledReleases: List<ReleaseNotesEntry> = listOf(
		ReleaseNotesEntry(
			version = "v5.4.1",
			tagName = "v5.4.1",
			codename = "Instant Launch, Progressive Free Novel Translator, Multi-Bot Novel Crawlers & Play Protect Hardening",
			publishedDate = "2027-01-02",
			htmlUrl = "${REPO_RELEASE_BASE}v5.4.1",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "Security & Performance",
					kind = ReleaseSectionKind.SECURITY_PERF,
					items = listOf(
						"Eliminated the cold-start black screen: converted heavy BaseApp & MainActivity singletons to dagger.Lazy<T>, deferred workers/observers/registry sync past frame 1, and added an instant native splash backdrop handing off seamlessly to the active App Icon or 3D Cyber-Cat overlay.",
						"Hardened Google Play Protect trust: removed unused QUERY_ALL_PACKAGES, scoped network_security_config.xml cleartext strictly to legacy HTTP mirror domains (kadxyiliao.com, neverssl.com, localhost), enforced persistent v1/v2/v3 release signing on tags with SHA-256 cert fingerprint logging, and upgraded the in-app updater to PackageInstaller.Session (USER_ACTION_NOT_REQUIRED on Android 12+).",
					),
				),
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"Rebuilt NovelTranslationService with multi-endpoint free Google Translate failover (clients5 primary, gtx, translate.google.com/m), Semaphore(4) ~1,800-char chunking, strict 6s/8s timeouts, visible-paragraphs-first progressive rendering preserving scroll position, chapter JSON cache, and zero ML Kit download wait.",
					),
				),
				ReleaseSection(
					title = "Source & Parser Fixes",
					kind = ReleaseSectionKind.SOURCE_FIXES,
					items = listOf(
						"Added NovelMultiBotCrawler (Semaphore(4)) across 19 active Chinese & Traditional novel parsers (including newly unlocked GongziCP JSON API) with dedicated/paginated TOC extraction, top preview-block deduplication, GB18030/UTF-8 decoding, and chronological ordering.",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.4.0",
			tagName = "v5.4.0",
			codename = "uBlock Origin Engine, Decoupled Splash & Dynamic Icons, Instant Comic Reader & 18 Chinese Novel Sources",
			publishedDate = "2027-01-02",
			htmlUrl = "${REPO_RELEASE_BASE}v5.4.0",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"Upgraded Ad Blocker to full uBlock Origin strength: 107,146 compiled EasyList, EasyPrivacy, Peter Lowe & uBlock domains + 2,000 exceptions + 2,000 path rules + 1,500 cosmetic selectors in assets/ublock_lists.txt.gz (862 KB), loaded off-main-thread with VAST/VMAP/IMA blocking, tracking-param stripping, early defusers, cosmetic CSS, Element Zapper, 3rd-party script toggle & blocked log.",
						"Added 18 new charset-aware (UTF-8 / GB18030 / GBK / GB2312) Chinese & Traditional novel parsers in yomitsu-parsers: 17K, JJWXC, UUReadTW, 85Novel, UUKanshu.cc, 1QXS, CZBooks, TTKS, Shuqi, XiaoshuoTW, ReadNovel, XSW.tw, SJKS88, Kadxyiliao, FanqieNovel, XSZJ, Zongheng & TWKan.",
						"Added full Novel Chapter Translator (NovelTranslatorSettingsDialog) with Free Google clients5 batching (default < 1s), Gemini, DeepSeek, ChatGPT/OpenAI, Groq, Custom OpenAI-compatible endpoints, cultivation/xianxia glossary prompting, bilingual mode, and downloadable/removable ML Kit offline packs.",
						"Expanded Qidian full catalog filters (17 genres, rankings, free books, word-count buckets, ongoing/finished) and collapsed Auto-Translate banner automatically once enabled.",
					),
				),
				ReleaseSection(
					title = "Bug Fixes",
					kind = ReleaseSectionKind.BUG_FIXES,
					items = listOf(
						"Fixed Comic Reader black-screen stall: Live Bubble Translate now starts OFF on every chapter open, PageLoader returns decoded images immediately without blocking on OCR, top HUD pill sits cleanly below Chapter subtitle with an explicit OFF toggle, and yomotsu's vertical tiling, multi-lobe clustering, clients5 batching, whole-word font fit & SFX halo guard were ported.",
						"Decoupled enable_app_icon_splash and enable_cyber_cat_splash independently, swapped themes_splash.xml to a transparent OS icon so disabling App Icon Splash skips the centered launch icon completely, fixed durationSeconds saving (1..10s) & slider steps, and updated preset header dynamically to 21 presets.",
						"Updated YoMiTsuNotificationIcon and all 17 notification builders to dynamically sync the active launcher icon (rounded full-color largeIcon + 7 monochrome cat silhouette vectors) and refresh live media notifications on icon change.",
						"Deferred OkHttpClient/SSLContext initialization inside ScrobblingModule.provideKitsuRepository() off the main thread to eliminate StrictMode startup lag.",
					),
				),
				ReleaseSection(
					title = "Security & Performance",
					kind = ReleaseSectionKind.SECURITY_PERF,
					items = listOf(
						"Fixed yomitsu-parsers Sync Upstream Parsers workflow to prune stale moved duplicate @MangaSourceParser files (Rawkuma, Komiku, Luvyaar) before syncing upstream.",
						"Resolved both high Dependabot alerts (#31, #32) by overriding ws to 8.23.4 in web/package.json (0 npm audit vulnerabilities).",
						"Fixed single-quote versionName regex in auto-sync-metadata.yml, removed release-note posting from DISCORD_COMMITS_WEBHOOK (#commit), and rewrote new-commit-discord.yml for compact multi-commit push summaries.",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.3.9",
			tagName = "v5.3.9",
			codename = "uBlock Shield, ML Kit Multi-Script OCR, Mythical Beast Portals & Turbo Splash",
			publishedDate = "2027-01-02",
			htmlUrl = "${REPO_RELEASE_BASE}v5.3.9",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"Integrated uBlock-compatible ad, popup, tracker & redirect blocker across VideoPlayerActivity and BrowserActivity with Chrome-style red shield badge (X blocked count), popup toggle, Redirect Guard, site whitelist, and Refresh.",
						"Added sliding APP | BROWSER mode toggle across Anime, Donghua & Drama Series Details and Video Player, offering Watch Episode in Browser (Secure AdBlock View).",
						"Upgraded Live Bubble Translate with bundled ML Kit Text Recognition (Japanese, Chinese, Korean & Latin), floating Source -> Target + Auto OCR Active top pill HUD, and live translating spinner overlay.",
						"Added 6 funny dragon-hoodie & cultivation cat splash presets capped at <= 1.5s instant launch, plus Mythical Beast portal themes (Azure Dragon Comic, Golden Kirin Novel, Vermilion Phoenix Anime, Imperial Dragon Donghua, Celestial White Tiger Drama) with smooth 60fps hardware rendering.",
					),
				),
				ReleaseSection(
					title = "Source & Parser Fixes",
					kind = ReleaseSectionKind.SOURCE_FIXES,
					items = listOf(
						"Removed duplicate Qidian entry from One Novel panel on Android & Desktop so Qidian lives strictly under Novel.",
						"Upgraded QidianMultiBotCrawler to rotate across all 13 public categories with dynamic pageNum pagination (no 20-series truncation).",
						"Removed the 180-episode UI cap on Donghua/Anime/Drama players, added 100-episode Range Tabs (1-100..501-671), 4-column Grid default, Sort Oldest/Newest, and concurrent Semaphore(4) fastest-server auto-connection with latency banner.",
						"Repaired DonghuaWorld pagination beyond 500 episodes, put live dramacool.com.tr mirror first, and added aniwatchtv.ro live fallback for HiAnime and AnimoTVSlash.",
					),
				),
				ReleaseSection(
					title = "Bug Fixes",
					kind = ReleaseSectionKind.BUG_FIXES,
					items = listOf(
						"Manhuarm floating gear drawer now displays live ABC typeface previews for all 15 bundled fonts, Normal | UPPER CASE | lower case segmented pills, Apply Live / Cancel snapshot buttons, and instant re-compositing without deleting the 2.5h overlay JSON cache.",
						"Deployed Cloudflare Telemetry Relay (yomitsu-telemetry-relay.yomitsu-app.workers.dev) with YOMITSU_STATS KV and dual-channel Discord release/changelog embeds (#release and #commit).",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.3.8",
			tagName = "v5.3.8",
			codename = "Instant Sources, YoMiTsu Notification Icon, Live Bubble Translate & Scale Hardening",
			publishedDate = "2027-01-02",
			htmlUrl = "${REPO_RELEASE_BASE}v5.3.8",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"Added **🌐 Live Bubble Translate** in `ReaderActivity` with 47 target languages, free Google Translate (`gtx`) + optional Gemini/Groq API keys, auto-clean interior fill, per-series glossary, and Apache-2.0 attribution (`kiritsuguxs/yomotsu`). Strictly skips `MANHUARM` to keep native overlays & floating `⚙️` drawer intact.",
						"Added chunked (`<= 3,800`-char) Discord Release & Changelog embeds in `auto-sync-metadata.yml` triggered on `v*` tag pushes.",
					),
				),
				ReleaseSection(
					title = "Stabilization & Fixes",
					kind = ReleaseSectionKind.SOURCE_FIXES,
					items = listOf(
						"Fixed panel Sources infinite loading/blank states across all 6 panels by emitting compiled + bundled sources synchronously on initial state in `ExploreViewModel` and `SourcesCatalogViewModel`.",
						"Generated crisp monochrome YoMiTsu `ic_stat_yomitsu` notification silhouette icon across all `NotificationCompat.Builder` calls, restricted Captcha alerts to foreground visits only, and auto-dismissed them on Cloudflare clearance.",
						"Upgraded `QidianMultiBotCrawler` with dynamic `pageNum` pagination across free/finish/ranking/category/search feeds and `m.qidian.com/majax/book/category` complete TOC fallback.",
					),
				),
				ReleaseSection(
					title = "Performance & Scale",
					kind = ReleaseSectionKind.SECURITY_PERF,
					items = listOf(
						"Manhuarm now extracts WebView overlays in parallel with image downloads (`Semaphore(4)`), caches overlay JSON in `SessionTempCacheManager` (2.5h TTL), and supports Chapter + 1 pre-warming.",
						"Throttled client telemetry heartbeats to 24h across Android/Desktop/iOS and added 12h KV write coalescing in `cloudflare-worker/telemetry-relay.js`.",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.3.7",
			tagName = "v5.3.7",
			codename = "Zero-ANR Performance, Illustrated Flame Badges & Voting, Manhuarm Adblock/Instant Gear, Qidian Multi-Bot & 15 Anime Bots",
			publishedDate = "2026-12-31",
			htmlUrl = "${REPO_RELEASE_BASE}v5.3.7",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"Illustrated Fire & Dark Fire badges (`ic_badge_fire.png`, `ic_badge_dark_fire.png`) on Android & Desktop plus compact **Mark Working** / **Not Working** global voting buttons on every Series Details screen (`POST /health-vote`).",
						"Added all 15 bundled adult Anime sources (`isNsfw = true`, `ContentRating.ADULT`, `MediaDomain.ANIME`) with `AnimeParallelSourceBot` (`1,513` total sources: `1,496` compiled + `17` bundled).",
						"Added `.github/workflows/auto-sync-metadata.yml` to regenerate `SOURCES_LATEST.md` and sync GitHub repo descriptions/topics and `yomitsuapp.github.io` automatically.",
					),
				),
				ReleaseSection(
					title = "Performance & Bug Fixes",
					kind = ReleaseSectionKind.SECURITY_PERF,
					items = listOf(
						"Eliminated ANRs via bounded `Dispatchers.IO.limitedParallelism(3)`, strict `4s` per-probe timeouts, lock-free `globalStatusSnapshot`, deferred cold-start syncs (`1.5s`), and `ExploreViewModel` `debounce(150ms)`.",
						"Upgraded `ManhuarmWebViewOcrFetcher` with ad/popunder blocking, popup blocking, off-domain redirect cancellation (`goBack()`), full-height `MutationObserver` bubble capture, and in-memory raw bitmap LRU caching for instant `<30ms` gear-drawer updates.",
						"Added `QidianMultiBotCrawler` (`Semaphore(4)`, `async`/`awaitAll`) for parallel public feed/TOC crawling without bypassing captchas or VIP paywalls, and fixed false `DARK_FIRE` markings in `SourceHealthCheckBot`.",
					),
				),
				ReleaseSection(
					title = "Privacy-Safe Telemetry",
					kind = ReleaseSectionKind.OTHER,
					items = listOf(
						"Upgraded `cloudflare-worker/telemetry-relay.js` with exact 30-day deduplicated active-install tracking (`UUIDv4` `installId`), non-PII immediate `POST /install` alerts, and shared `/health-vote` + `/health-votes` endpoints.",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.3.6",
			tagName = "v5.3.6",
			codename = "Global 24h Fire Badges, Admin Telemetry Relay, Manhuarm 15-Font Gear Drawer & 60 MB Cache Cap",
			publishedDate = "2026-12-31",
			htmlUrl = "${REPO_RELEASE_BASE}v5.3.6",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"Global 24-hour `SourceHealthCheckBot` (`FIRE` / `DARK_FIRE` badges) verified across Catalog, Chapters/Episodes, and Playable/Readable stages; sticky badges persist permanently in `filesDir/source_health_registry.json`, auto-sort `FIRE` to top and `DARK_FIRE` to bottom across Android and Desktop.",
						"Private admin-only Telegram install & 12-hour analytics relay (`cloudflare-worker/telemetry-relay.js`, backup workflow `.github/workflows/telegram-analytics-report.yml`) with zero tokens embedded in client binaries; clients report anonymous UUIDv4 installs and 6-hour heartbeats via `TELEMETRY_RELAY_URL` (no-op if unset).",
						"Manhuarm-only floating gear (`⚙️`) drawer on Android & Desktop with all 9 reader controls (`Page Width`, `Button Visibility`, `Auto Scroll`, `Text Size`, `Original Style`, `Font`, `Text Color`, `Outline Color`, `Case`) and 15 bundled open-source `.ttf` fonts; strictly hidden on all other sources and live re-renders without re-downloading images.",
					),
				),
				ReleaseSection(
					title = "Performance & Cache Cap",
					kind = ReleaseSectionKind.SECURITY_PERF,
					items = listOf(
						"Added warm pooled `ManhuarmWebViewOcrFetcher` using JS `MutationObserver` + `requestAnimationFrame` (~200–400ms typical, 2.5s max) and `Semaphore(3)` async compositing.",
						"Added `SessionTempCacheManager` (`cacheDir/yomitsu_session_tmp/`, 2.5h TTL + `ON_STOP` purge), capped Coil disk cache at `25 MB`, OkHttp cache at `20 MB`, and enforced a hard `60 MB` total cache LRU trimmer (never touching `filesDir`).",
						"Added `SourceBackgroundSyncBot` (`Semaphore(2)`) for upcoming chapter/episode prefetching into session temp cache.",
					),
				),
				ReleaseSection(
					title = "Source & Parser Fixes",
					kind = ReleaseSectionKind.SOURCE_FIXES,
					items = listOf(
						"Upgraded `QidianParser` with `/ajax/book/category` complete multi-volume TOC fallback and preserved 100% of visible free preview paragraphs on VIP paywalled chapters with a clear footer notice.",
						"Indexed all **1,498** built-in & bundled sources (`1,389` Comic, `51` Novel, `1` One Novel, `29` Anime, `8` Donghua, `20` Drama) in `SOURCES_V5_3_6.md`.",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.3.5",
			tagName = "v5.3.5",
			codename = "Zero-Freeze Overlays, Manhuarm Bubble Fix, Full Qidian Chapters & SPA Site Bot",
			publishedDate = "2026-12-31",
			htmlUrl = "${REPO_RELEASE_BASE}v5.3.5",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "Bug Fixes & Responsiveness",
					kind = ReleaseSectionKind.BUG_FIXES,
					items = listOf(
						"Eliminated UI freezes when opening or dismissing `YoMiTsu AI` and `+ Add` custom source dialogs on Android and Desktop by replacing full-screen overlay `ComposeView` + `ModalBottomSheet` hosts with clean `AppCompatDialog` windows, moving `OkHttpClient` and disk/registry init strictly onto `Dispatchers.IO`, adding 30s timeouts, and cancelling in-flight jobs on dismiss.",
						"Updated `+ Add` to validate and close immediately on submit while displaying a non-blocking `Analyzing…` status chip until background profiling completes.",
					),
				),
				ReleaseSection(
					title = "Source & Parser Fixes",
					kind = ReleaseSectionKind.SOURCE_FIXES,
					items = listOf(
						"Fixed Manhuarm blank speech bubbles end-to-end: added thread-safe `ManhuarmOverlayCache` keyed by canonical image URL (host/query stripped) and `(chapterUrl, pageIndex)`, waited up to 4s post-`onPageFinished` for JS overlays, overlap-matched floating overlay nodes against rendered chapter `<img>` rects, injected `cookieJar` into `ManhuarmBubbleCompositor`, replaced permanent empty-chapter caching with a 15s TTL, and rendered optional `bgColor` rounded backdrops.",
						"Fixed truncated Qidian chapters: added `vipreader.qidian.com` and `.qidian.com` cookie mirroring in `CookieSyncHelper` (plus `onPause`/`finish` flushes), widened non-VIP WebView hydration fallback to `< 600` chars or `< 4` paragraphs, compared extracted text length, and step-scrolled until paragraph count stabilizes while strictly respecting VIP paywalls.",
					),
				),
				ReleaseSection(
					title = "Custom Website Bot & Reactivity",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"Wired passive Android `OffscreenPageFetcher` into `UniversalSiteProfiler`, triggering JS rendering when static HTML returns `< 3` valid cards, added generic repeating `(<a> + <img> + title)` structural card detection, and improved relative URL / `data-lazy-src` / `srcset` extraction in `UniversalMediaParser`.",
						"Added `ConfigurableSourceRegistryLoader.versionFlow` and combined it inside `MangaSourcesRepository` while auto-enabling `CUSTOM_*` sources so new custom websites appear immediately inside every panel's Sources list without restarting.",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.3.4",
			tagName = "v5.3.4",
			codename = "Exact Server Labels, Post-Captcha Extractors & Universal Custom Websites",
			publishedDate = "2026-12-30",
			htmlUrl = "${REPO_RELEASE_BASE}v5.3.4",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"Added universal \"Add Custom Website\" background bot engine across Android and Linux Desktop (`+ Add` button directly above YoMiTsu AI on every panel's Sources screen, auto-bound to active MediaDomain).",
						"Implemented 3-stage Legado-inspired profiling (`UniversalSiteProfiler` with Semaphore(2), <= 4 KB DOM skeleton & optional AI refinement), `UniversalMediaParser`, and Readability4J novel extraction + high-res comic image filtering.",
						"Added Desktop Video Server DropdownMenu selector mirroring the exact website server list alongside direct playback buttons and `Sources` custom website management overlay.",
					),
				),
				ReleaseSection(
					title = "Source & Parser Fixes",
					kind = ReleaseSectionKind.SOURCE_FIXES,
					items = listOf(
						"Preserved exact website video server labels verbatim across `StreamExtractor`, `ConfigurableStreamingParsers`, `EpisodeStreamResolver`, `VideoPlayerActivity`, and Desktop `DesktopReaderView` (never overwriting labels like \"Hardsub English Dailymotion AX\" with generic host names).",
						"Upgraded Manhuarm (`manhuarm.com` / `manhuarmmtl.com`) post-captcha speech-bubble overlay compositing on both Android and Desktop (`DesktopManhuarmCompositor`) with shared `px` and `%` overlay parsing and `.ocr_done` cache verification.",
						"Upgraded Qidian (`qidian.com` / `m.qidian.com`) with `CookieSyncHelper` cookie flushing and `QidianChapterExtractor` supporting `vite-plugin-ssr_pageContext`, `g_data`, `__INITIAL_STATE__`, `#j_chapterBox`, and passive WebView hydration while respecting VIP paywalls.",
					),
				),
				ReleaseSection(
					title = "Bug Fixes & Alignment",
					kind = ReleaseSectionKind.BUG_FIXES,
					items = listOf(
						"Restored and hardened Desktop remote registry startup sync and non-cancelling catalog loading using `catalogRequestId` guards.",
						"Aligned `registry/sources.json` cleanly with the safe built-in `bundled_anime_registry.json` entries and added `Hide 18+ / NSFW Sources` + `Source Repositories (JSON API)` settings on Desktop.",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.3.3",
			tagName = "v5.3.3",
			codename = "Zero-Config Translation Banner, YoMiTsu AI & Dual Qidian/Manhuarm Engine",
			publishedDate = "2026-12-30",
			htmlUrl = "${REPO_RELEASE_BASE}v5.3.3",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"Upgraded YoMitsuApp/YoMiTsu-NovelTranslator with a zero-config pure-Kotlin translation SDK (Google gtx, Google clients5, MyMemory, optional Lingva/SimplyTranslate, plus offline ML Kit fallback).",
						"Added a Chrome-style top auto-translation banner across Catalog grids, Series Details (title, synopsis & chapter/episode list), Novel Reader (batch chapter body + Original toggle), and Comic Reader.",
						"Created YoMitsuApp/yomitsu-ai (keyless Pollinations AI + DuckDuckGo Lite web grounding) with a compact rounded-square YoMiTsu button placed directly above the Discussion button across all panels, details, readers, players, and Desktop.",
						"Added Enable YoMiTsu AI Assistant toggle in Settings -> Appearance to show or hide the floating AI button everywhere immediately.",
					),
				),
				ReleaseSection(
					title = "Source & Parser Fixes",
					kind = ReleaseSectionKind.SOURCE_FIXES,
					items = listOf(
						"Added ManhuarmWebViewOcrFetcher offscreen WebView step-scroll lazy-hydration fallback + CookieManager cookie forwarding to ManhuarmBubbleCompositor.",
						"Upgraded QidianParser with mobile SSR rankings & 12 category filter chips (/category/catid{N}/) plus desktop www.qidian.com fallbacks (clean span.content-text chapter extraction).",
						"Audited 15 requested adult Anime domains in SOURCES_V5_3_3.md with non-explicit HTTP 200 status and framework fingerprints only (deferred, zero fabricated selectors).",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.3.2",
			tagName = "v5.3.2",
			codename = "Kotatsu Cards, 4K Ad-Free Streaming, Scoped Episodes & CI Fixes",
			publishedDate = "2026-12-30",
			htmlUrl = "${REPO_RELEASE_BASE}v5.3.2",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"Kotatsu-Redo card layout is now the default across Android & Desktop: rounded 12dp covers, title below cover (max 2 lines), and spaced 8dp–10dp grid gaps.",
						"Added Appearance settings toggles for Card Title Position (Below Cover / Overlaid on Cover) and Card Grid Spacing (Spaced / Compact) on both Android and Desktop.",
						"Added in-player 4K Video Quality Selector (Auto, 2160p 4K, 1440p 2K, 1080p, 720p, 480p, 360p) backed by Media3 DefaultTrackSelector with live track height detection.",
						"Added Media3 DASH & SmoothStreaming support alongside HLS plus DefaultRenderersFactory decoder fallback and mpv/VLC referrer + 4K quality flags on Desktop.",
						"Upgraded YoMiTsu One Novel with live Qidian (multi-volume catalog, search & SSR reader), Follow Author alerts (Room v32 + 6h worker + management screen), and on-device Google ML Kit Translation (zh to 10 languages with Translated/Original/Bilingual toggle).",
						"Added universal Alert Release toggle on series detail pages across all 6 panels (Room v33 + ReleaseAlertWorker) and cross-panel Kotatsu-Redo date-grouped Feed with All Panels toggle, Mark All Read, episode/chapter plurals, and live unread tab badges.",
					),
				),
				ReleaseSection(
					title = "Source & Parser Fixes",
					kind = ReleaseSectionKind.SOURCE_FIXES,
					items = listOf(
						"Real server names in StreamExtractor, direct Dailymotion HLS .m3u8 resolution (fixing geo.dailymotion.com 403 Forbidden with proper Referer headers), and expanded ad/popunder filtering.",
						"Manhuarm speech-bubble compositing: live-verified Manhuarm.kt selectors + ManhuarmBubbleCompositor in PageLoader to draw readable dialogue onto blank OCR-cleaned CDN bubbles.",
						"Upgraded QidianParser, DonghuaWorldParser, DonghuaNationParser, WowTopixParser, AnimeCubeParser, SonicMtlParser, KissBaeParser, KShow123Parser, and ZokajParser; verified 14/14 Donghua sources pass end-to-end.",
						"Fixed cross-series episode leakage across streaming parsers by stripping sidebar/widget/related containers and resolving series-scoped episode containers sequentially.",
					),
				),
				ReleaseSection(
					title = "Bug Fixes & CI",
					kind = ReleaseSectionKind.BUG_FIXES,
					items = listOf(
						"Changed Read to Watch / Continue Watching / Watch Ep. X on Anime, Donghua, and Drama detail sheets, previews, and Desktop.",
						"Hardened Series Detail Related section with unwrapped MangaSourceInfo comparison, defensive filtering in DetailsActivity and RelatedListViewModel, and dynamic panel-specific header from initial bind.",
						"Fixed ReleaseNotesAndSplashTest version assertion for YoMiTsu v5.3.2 (resolving Android CI failure).",
						"Fixed yomitsu-parsers GitHub Actions workflows to scope --tests to the root :test task so :yomitsu-parsers-core:test no longer fails.",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.3.1",
			tagName = "v5.3.1",
			codename = "Modular Per-Panel Parsers, Live Source Fixes & Desktop Parity",
			publishedDate = "2026-12-30",
			htmlUrl = "${REPO_RELEASE_BASE}v5.3.1",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"Modular per-panel parser architecture: yomitsu-parsers-core plus yomitsu-sources-{comic,novel,anime,donghua,drama} synced with all 5 everythingmoe.com sections (incl. 55 NSFW-gated streaming entries), legacy Flutter sources, and Manhuarm.",
						"Expanded parser bundle to 1,496 parsers (+53 over 1,443) with 51 full end-to-end live-verified passes across Donghua (11), Anime (15), Drama (3+), Novel (16), and Comic open-issue fixes (5).",
						"Upgraded AnimeKill (Donghua JSON API, 50 servers), NovelBuddy (api.novelbuddy.me JSON API), AniStream, Chikari Novels, KnoxT, Ranobes, GoblinShelf, WeTriedTLS, KissAsian, DramaHood, and 15+ harvested Anime streaming sources.",
						"Linux/Desktop parity: persistent History/Library store, in-app Novel HTML text reader, Streaming server + Download Pill watch panel with mpv/vlc launch, and panel-scoped Related section.",
					),
				),
				ReleaseSection(
					title = "Source & Parser Fixes",
					kind = ReleaseSectionKind.SOURCE_FIXES,
					items = listOf(
						"Rewrote Rawkuma (KP#371, rawkuma.net Nuxt SPA), migrated Komiku (KP#370, komiku.to SvelteKit), fixed Voratoon (KR#390, 14.voratoon.com + voratoon.co), updated SadScans (KP#29, /seriler), and verified MangaScantrad & Desu.Me.",
						"Fixed DonghuaStream LiteSpeed data-src placeholders, KissAsia DooPlay/SBVP selectors, OnlyKDrama (onlykdrama.love), LibRead (/sort/most-popular), and added a-ads.com filtering to StreamExtractor.",
						"Added NovelChapterCleaner; excluded compromised indowebnovel.id and ad-redirect stub novel-bin.com; added CF-gated MANHUARM with manual WebView verification handoff.",
						"Completed SOURCES_V5_3_1.md exhaustive source audit with 0 [UNINSPECTED] rows.",
					),
				),
				ReleaseSection(
					title = "Bug Fixes & Performance",
					kind = ReleaseSectionKind.BUG_FIXES,
					items = listOf(
						"Fixed Series Detail Related section to dynamically display Related Donghua / Anime / Novel / Drama / Comic and strictly filter to the same source and panel.",
						"Added isAdult NSFW gating for adult anime streaming entries in MangaSource.isNsfw() without breaking parsers contract v3.",
						"Added bounded Coil 3 MemoryCache & 256 MB DiskCache on Android, byte-bounded Desktop cover cache, cached source referer lookup, reader page preloading, and Compose contentType keys.",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.3.0",
			tagName = "v5.3.0",
			codename = "KMP Extractors, Cross-Device Sync & Package Managers",
			publishedDate = "2026-12-28",
			htmlUrl = "${REPO_RELEASE_BASE}v5.3.0",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"Phase 4 KMP Extractor Engine (yomitsu-parsers-kmp:5.3.0) powered by Ksoup + Ktor with MangaDex page image resolver, Qidian SSR/OG extractor, Jikan v4 fallback & rule-driven HTML extractors covering all 1,443 sources.",
						"Cross-Device Portable Backup (YoMiTsu-backup-YYYYMMDD.zip / yomitsu-portable-backup-v1) & optional local-first WebDAV Sync with latest-timestamp-wins merge across Android, Desktop & iOS/iPadOS.",
						"Phase 5 AltStore/SideStore source feed (altstore-source.json) and Desktop package manager manifests (Arch AUR, Winget, Scoop, Homebrew Cask).",
					),
				),
				ReleaseSection(
					title = "Security & Performance",
					kind = ReleaseSectionKind.SECURITY_PERF,
					items = listOf(
						"Added ~/.konan & Gradle caching plus prebuilt XcodeGen 2.49.1 to ios-release.yml for faster macOS IPA builds.",
						"Synced the YoMiTsu Digital Neko App Logo & OneShadowAK avatar across all 14 repositories and launched yomitsuapp.github.io.",
					),
				),
				ReleaseSection(
					title = "Bug Fixes",
					kind = ReleaseSectionKind.BUG_FIXES,
					items = listOf(
						"Included the narrow-viewport Desktop CTA label polish (363d067) in v5.3.0 binaries while preserving MainPanelReadinessGate & Play Protect install guidance.",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.2.0",
			tagName = "v5.2.0",
			codename = "Post-Splash Gate, Multi-Device Guides & iPadOS/iOS Phase 3",
			publishedDate = "2026-12-28",
			htmlUrl = "${REPO_RELEASE_BASE}v5.2.0",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"Phase 3 iPadOS & iOS Universal support (iosArm64 & iosSimulatorArm64): added yomitsu-parsers-kmp (Darwin NSURLSession + 1,443 indexed sources + live MangaDex/AniList) and Compose Multiplatform iosApp (.ipa & simulator .app.zip).",
						"Added How to Download & Install guides (Android + Play Protect/Obtainium, Windows, macOS, Linux, iPadOS/iOS) across Org Overview, Repo, Profile & interactive tabbed Download Hub on oneshadowak.github.io.",
						"Added reassuring Google Play Protect verification dialog and inline note inside AppUpdateActivity before launching APK updates.",
					),
				),
				ReleaseSection(
					title = "Bug Fixes",
					kind = ReleaseSectionKind.BUG_FIXES,
					items = listOf(
						"Centralized MainPanelReadinessGate in MainActivity strictly blocking POST_NOTIFICATIONS until StartupAnimationOverlay fully exits, Main Panel is visibly resumed, and a 350ms settle delay finishes.",
						"Desktop polish: fixed '1 source' singular grammar and added smooth horizontal #07060E widescreen vignette edges around the portrait 3D cyber-cat splash.",
					),
				),
				ReleaseSection(
					title = "Security & Performance",
					kind = ReleaseSectionKind.SECURITY_PERF,
					items = listOf(
						"Additive KMP layout keeps Android :app, Room schemas, backup formats, :desktopApp & JVM :yomitsu-parsers extractors 100% untouched.",
						"Automated Android, Desktop (Linux/Windows/macOS) & iOS/iPadOS builds with unified SHA256SUMS.txt.",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.1.0",
			tagName = "v5.1.0",
			codename = "Dynamic App-Icon Splash Sync & Full-Parity Desktop App",
			publishedDate = "2026-12-28",
			htmlUrl = "${REPO_RELEASE_BASE}v5.1.0",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"Digital Neko is now the default Android 12+ OS launch icon (ic_splash_digital_neko) with safe-zone circular padding on #07060E.",
						"All 37 selectable App Icon launcher aliases now sync their own matching OS launch logo theme automatically (Theme.YoMiTsu.Splash.<Key>).",
						"Launched full-parity cross-platform Compose Desktop app (Linux, Windows & macOS) with 3D cyber-cat splash, 8 isolated worlds, responsive Rail/Drawer, Splash Studio, Sponsor Hub & live :yomitsu-parsers JVM catalog.",
						"Added desktop-release.yml GitHub Actions workflow packaging Linux (.tar.gz/.deb), Windows (.zip/.msi) and macOS (.zip/.dmg) releases alongside Android APK.",
					),
				),
				ReleaseSection(
					title = "Bug Fixes",
					kind = ReleaseSectionKind.BUG_FIXES,
					items = listOf(
						"Deferred Android 13+ POST_NOTIFICATIONS permission prompt until after StartupAnimationOverlay finishes or is skipped so the splash plays uninterrupted.",
						"Updated Telegram community invite link everywhere across Android, Desktop, automation configs, website & all 14 repositories to https://t.me/+ZmskPRQo9RFmMTI1.",
					),
				),
				ReleaseSection(
					title = "Security & Performance",
					kind = ReleaseSectionKind.SECURITY_PERF,
					items = listOf(
						"Android :app remains completely decoupled from :desktopApp with zero regressions to phone/tablet layouts, Room schemas, backup formats, or :yomitsu-parsers extractors.",
						"Standardized multi-platform release asset naming with unified SHA256SUMS.txt.",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.0.9",
			tagName = "v5.0.9",
			codename = "Adaptive Tablet / Pad & Foldable UI + Splash Polish",
			publishedDate = "2026-12-28",
			htmlUrl = "${REPO_RELEASE_BASE}v5.0.9",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"Adaptive Material 3 Navigation Rail (>= 600dp) & expanded 200dp side rail (>= 1024dp landscape pads); phone bottom nav unchanged.",
						"38% / 62% Master-Detail Details split-pane (>= 840dp), two-pane Settings (>= 600dp), and dynamic 3–4 / 5–7 column grids.",
						"Centered 680dp Novel reading column on tablets/pads plus resizeableActivity=true split-screen stability.",
						"Hardware keyboard shortcuts across Comic Reader, Novel Reader & Media3 Player (Left/Right, Space, F fullscreen/Lights Off, Esc back).",
					),
				),
				ReleaseSection(
					title = "Bug Fixes",
					kind = ReleaseSectionKind.BUG_FIXES,
					items = listOf(
						"Added padded 3D cyber-cat OS launch icon (ic_splash_cybercat_os) in themes_splash.xml for 0.0s–1.0s startup frames.",
						"Refined drawNaturalEyelids with soft radial fur-matched feathering & lower lash-line anchoring during blinks.",
					),
				),
				ReleaseSection(
					title = "Security & Performance",
					kind = ReleaseSectionKind.SECURITY_PERF,
					items = listOf(
						"Zero changes to yomitsu-parsers, Room DB schemas, or backup formats.",
						"Standardized APK naming: YoMiTsu-android-v5.0.9.apk (versionCode = 5009).",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.0.8",
			tagName = "v5.0.8",
			codename = "0ms Splash Frame Lock, Native Sponsor & Soft Flat Badges",
			publishedDate = "2026-12-28",
			htmlUrl = "${REPO_RELEASE_BASE}v5.0.8",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"Native GitHub Sponsor header button & right-sidebar card enabled across all YoMitsuApp & OneShadowAK repositories.",
						"Token-free public sponsor verification via YoMitsuApp/.github/sponsors.json (with optional read-only token fallback for private sponsors).",
						"Automated Telegram release announcements wired inside release.yml targeting #announcements (thread=9).",
						"Soft rounded style=flat badges across all 13 public ecosystem repositories.",
					),
				),
				ReleaseSection(
					title = "Source & Parser Fixes",
					kind = ReleaseSectionKind.SOURCE_FIXES,
					items = listOf(
						"Replaced inherited upstream FUNDING.yml links on yomitsu-discussion and Astra with OneShadowAK.",
					),
				),
				ReleaseSection(
					title = "Bug Fixes",
					kind = ReleaseSectionKind.BUG_FIXES,
					items = listOf(
						"Fixed 1.4s cold-launch dark backdrop delay by synchronously decoding only the active splash frame and gating OS splash exit on primaryBmp != null + first draw.",
					),
				),
				ReleaseSection(
					title = "Security & Performance",
					kind = ReleaseSectionKind.SECURITY_PERF,
					items = listOf(
						"Soft green live installs endpoint badge refreshed every 30 min via sync-live-stats.yml; zero secrets stored in repo.",
						"Standardized APK naming: YoMiTsu-android-v5.0.8.apk (versionCode = 5008).",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.0.7",
			tagName = "v5.0.7",
			codename = "3D Cyber-Cat Splashes, GitHub Sponsors & Live Sync",
			publishedDate = "2026-12-28",
			htmlUrl = "${REPO_RELEASE_BASE}v5.0.7",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"15 3D/4D AI-rendered dark-purple cyber-cat splash screens (6–10s configurable) with volumetric fur, natural periodic eye blinking, 3D tilt, and every device angled toward the cat's face (no glasses, no ear waves).",
						"Kinetic Splash Typography: staggered spring letter entrance on YoMiTsu, continuous violet-to-cyan shimmer sweep, and beat-synced AnimatedContent subtitles.",
						"GitHub Sponsors (OneShadowAK) Hub inside Settings, About & top-bar heart icon (♡) with Chrome Custom Tab checkout, Sponsor verification perks, and Direct Feature & Source Request bottom sheet.",
						"Permanent Telegram #welcome channel (auto-delete disabled) + dedicated topic routing (#live-installs, #sponsor-requests, #broken-sources, #rules, #announcements).",
						"Live Device Install Sync: anonymous salted UUID hash counter (opt-out in Privacy) + 30-min sync-live-stats.yml badge across all repos & website.",
					),
				),
				ReleaseSection(
					title = "Source & Parser Fixes",
					kind = ReleaseSectionKind.SOURCE_FIXES,
					items = listOf(
						"Broken source submissions now also route alert cards straight to Telegram #broken-sources.",
						"Release notifier updated to standardized YoMiTsu-android-v5.0.7.apk download links.",
					),
				),
				ReleaseSection(
					title = "Bug Fixes",
					kind = ReleaseSectionKind.BUG_FIXES,
					items = listOf(
						"Eliminated pre-splash black screen with frame-synchronized setKeepOnScreenCondition { !isFirstSplashFrameDrawn } handoff.",
						"Replaced flat vector cat with high-DPI 3D/4D cyber-cat artwork presets.",
					),
				),
				ReleaseSection(
					title = "Security & Performance",
					kind = ReleaseSectionKind.SECURITY_PERF,
					items = listOf(
						"Zero payment credentials ever touch YoMiTsu (Stripe Express runs inside GitHub Sponsors Chrome Custom Tabs).",
						"Async Dispatchers.Default pre-decoding of active 3D cyber-cat splash artwork and Choreographer frame-deferred warmups.",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.0.6",
			tagName = "v5.0.6",
			codename = "Detailed Changelog, Universal Reporter & Cyber-Cat Splash",
			publishedDate = "2026-12-28",
			htmlUrl = "${REPO_RELEASE_BASE}v5.0.6",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"Detailed In-App Update Notification Card: fetches full categorized Markdown release notes from GitHub Releases API (with offline bundled fallback) inside a scrollable card alongside Download & Update.",
						"Full Multi-Version Changelog Screen: merges live GitHub Releases history (per_page=10) with rich bundled notes for v5.0.6–v3.5.5, showing version badges, release dates, categorized bullets, and View on GitHub buttons.",
						"10 Smooth Dark-Purple Cyber-Cat Animated Splash Screens (6–10s configurable, zero lag): led by the default funny 'Book-to-Phone Switch' story animation in pure 60–120fps Canvas (no glasses, no ear signal waves).",
						"Splash Screen Studio (Settings → Appearance → Splash Screen): Enable toggle, Duration Slider (6–10s, default 7s, tap anywhere to skip), live animated 10-preset card grid, and instant Preview Splash button.",
					),
				),
				ReleaseSection(
					title = "Source & Parser Fixes",
					kind = ReleaseSectionKind.SOURCE_FIXES,
					items = listOf(
						"Universal 'Report Broken Source' button added across catalog errors, empty source queries, pagination footers, reader page load errors, text reader errors, series unavailable dialogs, Watch player errors, and Tracker empty/error states.",
						"In-place ReportIssueBottomSheet opening right over the active failing screen with automatic PixelCopy screenshot capture, multiple image attach/replace support, sensitive header/token redaction, and smart routing to YoMitsuApp/yomitsu-parsers.",
					),
				),
				ReleaseSection(
					title = "Bug Fixes",
					kind = ReleaseSectionKind.BUG_FIXES,
					items = listOf(
						"Fixed silent no-op when tapping 'Report Broken Source' inside RecyclerView/ContextThemeWrapper screens by unwrapping ContextWrapper chains to FragmentActivity.",
						"Fixed Update Notification Card and Changelog screen showing bare raw links instead of formatted What's New bullet points.",
					),
				),
				ReleaseSection(
					title = "Security & Performance",
					kind = ReleaseSectionKind.SECURITY_PERF,
					items = listOf(
						"Zero-delay launch architecture: Theme.YoMiTsu.Splash (#07060E) + setKeepOnScreenCondition { false } hosts the splash overlay inside MainActivity while Room DB and parser registry initialize in parallel underneath.",
						"Standardized APK output naming: YoMiTsu-android-v5.0.6.apk across Gradle, CI, READMEs, org profile, and website with individual rectangular for-the-badge button links.",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.0.5",
			tagName = "v5.0.5",
			codename = "Auto-Screenshot Reporter, CI & Security",
			publishedDate = "2026-12-27",
			htmlUrl = "${REPO_RELEASE_BASE}v5.0.5",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"In-App Auto-Screenshot GitHub Issue Reporter (ReportIssueBottomSheet + GitHubIssueReporter) with PixelCopy capture, token masking, duplicate +1 detection, and inline screenshot upload.",
						"Added 'Report Bug / Broken Source' across Root Settings, all 6 Panel Settings hubs, Tracker menu, and About screen.",
						"Standardized cross-platform release naming: YoMiTsu-android-v5.0.5.apk with upcoming KMP conventions.",
					),
				),
				ReleaseSection(
					title = "Source & Parser Fixes",
					kind = ReleaseSectionKind.SOURCE_FIXES,
					items = listOf(
						"Updated YoMiTsuMediaDomainTest in yomitsu-parsers to cover all 38 custom Novel, Donghua, Anime & Drama sources and removed stale MYASIANTV reference.",
						"Hardened 6-hour Sync Upstream Parsers workflow with non-interactive rebase safeguards and 20-minute timeout.",
					),
				),
				ReleaseSection(
					title = "Bug Fixes",
					kind = ReleaseSectionKind.BUG_FIXES,
					items = listOf(
						"Resolved duplicate report_issue preference key between pref_root.xml and pref_about.xml (renamed to about_report_issue) so SettingsLayoutTest passes.",
					),
				),
				ReleaseSection(
					title = "Security & Performance",
					kind = ReleaseSectionKind.SECURITY_PERF,
					items = listOf(
						"Patched all 13 Dependabot alerts on YoMitsuApp/YoMiTsu (0 open, 29 fixed) by upgrading wrangler to 4.177.0 (miniflare 5.20261217.1, undici 8.13.1, sharp 0.35.5).",
						"Hardened release.yml with concurrency, timeout-minutes, Robolectric ~/.m2 caching, test retry, and scripts/verify_ci.sh.",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.0.4",
			tagName = "v5.0.4",
			codename = "Nav Ambience & Icon Animations",
			publishedDate = "2026-12-27",
			htmlUrl = "${REPO_RELEASE_BASE}v5.0.4",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"Independent bottom-nav ambient animations across all 8 panels: localized 96dp snowfall & snow cap, left-to-right neon circuit border/bridge, and hopping Jade Rabbit.",
						"3 separate ON/OFF toggles in Settings → Appearance → Navigation Animations and every World Panel's Settings (instant reactive apply).",
						"37 static-square startup animations paired 1-to-1 with all 37 Midnight Neko launcher icons.",
					),
				),
				ReleaseSection(
					title = "Source & Parser Fixes",
					kind = ReleaseSectionKind.SOURCE_FIXES,
					items = listOf(
						"Watch screen server dropdown now displays real website <option> server labels extracted directly by yomitsu-parsers.",
						"Fixed protocol-relative //ok.ru embed URL normalization in YoMiTsuStreamingParsers.",
					),
				),
				ReleaseSection(
					title = "Bug Fixes",
					kind = ReleaseSectionKind.BUG_FIXES,
					items = listOf(
						"Centered the last card in YoMiTsu Tracker Portal, formatted MangaBaka & tracker ratings to 1 decimal place (e.g., 66.7%), and fixed Tracker signed-in count.",
						"Removed OS splash double static-logo flash and cleaned up obsolete Flutter-era scripts.",
					),
				),
				ReleaseSection(
					title = "Security & Performance",
					kind = ReleaseSectionKind.SECURITY_PERF,
					items = listOf(
						"Deferred non-critical cold-start network work by 1500ms and reduced glass backdrop overdraw for locked 60/120fps scrolling.",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.0.3",
			tagName = "v5.0.3",
			codename = "Portal Spacing, Hero Logos & Watch Fixes",
			publishedDate = "2026-12-27",
			htmlUrl = "${REPO_RELEASE_BASE}v5.0.3",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"Updated hero brand logos across Main Panel and all 7 isolated world panels.",
						"Expanded YoMiTsu Tracker sync hub and bottom-bar navigation polish.",
					),
				),
				ReleaseSection(
					title = "Source & Parser Fixes",
					kind = ReleaseSectionKind.SOURCE_FIXES,
					items = listOf(
						"Fixed Watch page stream resolution and embed fallback handling across streaming sources.",
					),
				),
				ReleaseSection(
					title = "Bug Fixes",
					kind = ReleaseSectionKind.BUG_FIXES,
					items = listOf(
						"Fixed Portal sliding cards sticking together on the left edge with symmetric 16dp spacing and centered snapping.",
						"Fixed cold-start landing reliably on YoMiTsu Main Panel and switching cleanly out of YoMiTsu Tracker.",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.0.2",
			tagName = "v5.0.2",
			codename = "Matrix Live, Modular Streaming & HD Brand",
			publishedDate = "2026-12-27",
			htmlUrl = "${REPO_RELEASE_BASE}v5.0.2",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"Pure-Kotlin Matrix (matrix.org) live public panel/series/episode rooms plus Private Chats & Invites.",
						"One-time illustrated Global & Per-Panel onboarding cards and cold-start GitHub Release in-app APK updater.",
						"Watch Screen episode view switcher (Compact, List, Button, Icon), quick server pills, download mirror picker & live Matrix room button.",
						"Full multi-nav YoMiTsu Tracker panel shell across all 7 tracker services.",
					),
				),
				ReleaseSection(
					title = "Source & Parser Fixes",
					kind = ReleaseSectionKind.SOURCE_FIXES,
					items = listOf(
						"Upgraded 29 modular YoMiTsu streaming parsers (KissKH JSON API + Base64 AnimeShinobi mirror decoder + download link extraction).",
					),
				),
				ReleaseSection(
					title = "Bug Fixes",
					kind = ReleaseSectionKind.BUG_FIXES,
					items = listOf(
						"Fixed Portal Octagon right-edge clipping, Settings single-tap back-navigation & YoMiTsu One Novel creator links.",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.0.1",
			tagName = "v5.0.1",
			codename = "Multi-World Glass Portal",
			publishedDate = "2026-12-27",
			htmlUrl = "${REPO_RELEASE_BASE}v5.0.1",
			iconRes = R.drawable.ic_emblem_main,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"7 full-res AI character illustrations bundled across the Sliding Portal & frosted glass backdrops.",
						"Customizable Portal shapes (Circle, Rectangle, Diamond, Hexagon, Octagon) & Logo/Brand Color Studio.",
						"RPG Codex Wiki Explorer (+ Add Wiki + live MediaWiki search + character sheet) & Global Statistics dropdown.",
						"Redesigned Watch Screen with embedded Media3 player, Server dropdown, Lights Off toggle & threaded Comments.",
					),
				),
				ReleaseSection(
					title = "Bug Fixes",
					kind = ReleaseSectionKind.BUG_FIXES,
					items = listOf(
						"Persistent always-visible top bars and bottom navigation bars with responsive cold-start Global History.",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v5.0.0",
			tagName = "v5.0.0",
			codename = "Midnight Neko",
			publishedDate = "2026-12-27",
			htmlUrl = "${REPO_RELEASE_BASE}v5.0.0",
			iconRes = R.drawable.ic_neko_digital_neko,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"37 selectable black-cat app icons across 6 categories with favorites, recents, live preview & locked persistence.",
						"Midnight Neko dark-purple palette (#0D0D12 / #161324 / #8B5CF6 / #C4A7E7 / #F472B6) & Floating Capsule nav bar.",
						"Cloned per-panel settings (PanelSettingsDelegate) with isolated preferences across all content worlds.",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v4.0.0",
			tagName = "v4.0.0",
			codename = "Pure Kotlin Migration",
			publishedDate = "2026-12-26",
			htmlUrl = "${REPO_RELEASE_BASE}v4.0.0",
			iconRes = R.drawable.ic_neko_midnight_reader,
			sections = listOf(
				ReleaseSection(
					title = "New Features",
					kind = ReleaseSectionKind.NEW_FEATURES,
					items = listOf(
						"100% pure-Kotlin native Android codebase preserving full Kotatsu-Redo reader, Room DB, downloads & trackers.",
						"Unified 1,200+ upstream comic parsers with custom Novel, Anime, Donghua & Drama parsers in YoMitsuApp/yomitsu-parsers.",
						"Native Media3 / ExoPlayer VideoPlayerActivity, Chrome Custom Tabs PKCE OAuth & unlimited nested comment replies.",
					),
				),
			),
		),
		ReleaseNotesEntry(
			version = "v3.5.5",
			tagName = "v3.5.5",
			codename = "Legacy Flutter Archive",
			publishedDate = "2026-12-26",
			htmlUrl = "${REPO_RELEASE_BASE}v3.5.5",
			iconRes = R.drawable.ic_neko_moonlight_dream,
			sections = listOf(
				ReleaseSection(
					title = "Highlights",
					kind = ReleaseSectionKind.OTHER,
					items = listOf(
						"Preserved full Flutter v3.5.5+20 history safely on branch origin/legacy-flutter-v3.",
						"Rotated Telegram community invite link and established Kotatsu-Redo chapter sheet & HUD baselines.",
					),
				),
			),
		),
	)
}
