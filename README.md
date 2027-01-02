<div align="center">
  <img src="https://raw.githubusercontent.com/YoMitsuApp/.github/main/assets/yomitsu-app-logo.png" width="136" height="136" alt="YoMiTsu Digital Neko App Logo" />
  <h1>YoMiTsu (ヨミツ) — <code>v5.4.1</code></h1>
  <h3><em>Read • Watch • Track • Discuss • Report — Pure Kotlin</em></h3>
  <p>Cross-platform multi-world app for <b>Comics, Novels, Anime, Donghua &amp; Dramas</b> (GPL-3.0) by <b>Amit Kushwaha</b>.</p>

  <p>
    <a href="https://github.com/YoMitsuApp/YoMiTsu/releases/download/v5.4.1/YoMiTsu-android-v5.4.1.apk"><img src="https://img.shields.io/badge/download-YoMiTsu--android--v5.4.1.apk-6e56cf?style=flat&logo=android&logoColor=white&labelColor=555555" alt="Download YoMiTsu-android-v5.4.1.apk" /></a>
    <a href="https://yomitsuapp.github.io"><img src="https://img.shields.io/badge/website-yomitsuapp.github.io-6e56cf?style=flat&logo=googlechrome&logoColor=white&labelColor=555555" alt="Official Website" /></a>
    <a href="https://github.com/sponsors/OneShadowAK"><img src="https://img.shields.io/badge/sponsor-OneShadowAK-b85d8e?style=flat&logo=githubsponsors&logoColor=white&labelColor=555555" alt="Sponsor on GitHub" /></a>
    <a href="https://github.com/YoMitsuApp/YoMiTsu/releases"><img src="https://img.shields.io/endpoint?url=https://raw.githubusercontent.com/YoMitsuApp/.github/main/stats/live-installs.json&style=flat" alt="Live Device Installs" /></a>
  </p>
  <p>
    <a href="https://github.com/YoMitsuApp/yomitsu-parsers"><img src="https://img.shields.io/badge/parsers-1%2C500%2B-7c6bb8?style=flat&logo=github&logoColor=white&labelColor=555555" alt="Parsers Repo" /></a>
    <a href="https://github.com/YoMitsuApp/yomitsu-parsers/issues/new"><img src="https://img.shields.io/badge/report source-yomitsu--parsers-d97706?style=flat&logo=github&logoColor=white&labelColor=555555" alt="Report Broken Source" /></a>
    <a href="https://github.com/YoMitsuApp/YoMiTsu/issues/new"><img src="https://img.shields.io/badge/report bug-YoMiTsu-c96a2b?style=flat&logo=github&logoColor=white&labelColor=555555" alt="Report App Bug" /></a>
    <a href="https://github.com/YoMitsuApp/YoMiTsu/releases/tag/v5.4.1"><img src="https://img.shields.io/badge/changelog-v5.4.1-3fb950?style=flat&logo=github&logoColor=white&labelColor=555555" alt="Changelog" /></a>
    <a href="https://github.com/YoMitsuApp/YoMiTsu/blob/main/LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-3fb950?style=flat&labelColor=555555" alt="GPL-3.0" /></a>
  </p>
</div>

---

## About

<b>YoMiTsu</b> is a fast, ad-free, pure-Kotlin reading, streaming, tracking, and community app built on top of the <b>Kotatsu-Redo</b> foundation — uniting 8 isolated media worlds (`Main`, `One Novel`, `Novel`, `Comic`, `Anime`, `Donghua`, `Drama`, `Tracker`) with native Media3 playback, Matrix live chat, 15 3D/4D animated Cyber-Cat splash screens, and instant broken-source reporting.

<p>
  <a href="https://github.com/topics/android"><img src="https://img.shields.io/badge/android-3b6ea5?style=flat" alt="android" /></a>
  <a href="https://github.com/topics/kotlin"><img src="https://img.shields.io/badge/kotlin-3b6ea5?style=flat" alt="kotlin" /></a>
  <a href="https://github.com/topics/jetpack-compose"><img src="https://img.shields.io/badge/jetpack--compose-3b6ea5?style=flat&labelColor=555555" alt="jetpack-compose" /></a>
  <a href="https://github.com/topics/kotlin-multiplatform"><img src="https://img.shields.io/badge/kotlin--multiplatform-3b6ea5?style=flat&labelColor=555555" alt="kotlin-multiplatform" /></a>
  <a href="https://github.com/topics/manga-reader"><img src="https://img.shields.io/badge/manga--reader-3b6ea5?style=flat&labelColor=555555" alt="manga-reader" /></a>
  <a href="https://github.com/topics/novel-reader"><img src="https://img.shields.io/badge/novel--reader-3b6ea5?style=flat&labelColor=555555" alt="novel-reader" /></a>
  <a href="https://github.com/topics/anime-streaming"><img src="https://img.shields.io/badge/anime--streaming-3b6ea5?style=flat&labelColor=555555" alt="anime-streaming" /></a>
  <a href="https://github.com/topics/donghua"><img src="https://img.shields.io/badge/donghua-3b6ea5?style=flat" alt="donghua" /></a>
  <a href="https://github.com/topics/media3"><img src="https://img.shields.io/badge/media3-3b6ea5?style=flat" alt="media3" /></a>
  <a href="https://github.com/topics/yomitsu"><img src="https://img.shields.io/badge/yomitsu-3b6ea5?style=flat" alt="yomitsu" /></a>
</p>

---

## Highlights (`v5.4.1`)
- **Instant Cold-Start Launch (< 400ms):** Converted heavy `BaseApp` and `MainActivity` singletons to `dagger.Lazy<T>`, deferred background workers/observers/registry sync past frame 1, and added a zero-black-screen native splash backdrop handing off seamlessly to the decoupled App Icon or 3D Cyber-Cat overlay.
- **Fast Progressive Free Google Novel Translator:** Multi-endpoint failover (`clients5` primary, `gtx`, `translate.google.com/m`), `Semaphore(4)` ~1,800-char chunking, strict `6s`/`8s` timeouts, visible-paragraphs-first streaming with scroll preservation, chapter-level JSON cache, and zero ML Kit download wait when Free Google Translate is selected.
- **Real-Time Multi-Bot Novel Crawlers & Full TOCs:** Added `NovelMultiBotCrawler` (`Semaphore(4)`) across 19 active Chinese & Traditional novel parsers (`17K`, `JJWXC`, `UURead`, `85Novel`, `UUKanshu`, `1QXS`, `CZBooks`, `TTKS`, `Shuqi`, `XiaoshuoTW`, `ReadNovel`, `XSW`, `SJKS88`, `Kadxyiliao`, `Fanqie`, `XSZJ`, `Zongheng`, `Twkan`, `GongziCP`) with dedicated/paginated TOC extraction and chronological deduplication.
- **Play Protect & Manifest Hardening:** Removed unused `QUERY_ALL_PACKAGES`, scoped `network_security_config.xml` cleartext solely to legacy HTTP mirror domains, enforced persistent v1/v2/v3 release signing (`REQUIRE_RELEASE_SIGNING=true` on tags + cert SHA-256 in `SHA256SUMS.txt`), and upgraded the in-app updater to `PackageInstaller.Session` with `USER_ACTION_NOT_REQUIRED`.

### Previous (`v5.3.9`)
- **Integrated uBlock Ad Blocker & Chrome-Style Red Shield (`🛡️ X`):** Bundled curated EasyList/EasyPrivacy/uBlock video-ad, popup, tracker & redirect rules inside `VideoPlayerActivity` and `BrowserActivity`/`BrowserClient` with live count badge, `ON/OFF` toggle, `Block Popups`, `Redirect Guard`, site whitelist & `Refresh Page`.
- **`APP | BROWSER` Sliding Toggle & Full Episode Lists:** Top toggle on Anime, Donghua & Drama Series Details and Video Player; removed 180-episode cap with 100-episode Range Tabs (`1-100`..`501-671`), 4-column Grid default, `Oldest`/`Newest` sort, and concurrent `Semaphore(4)` fastest-server auto-connect banner.
- **ML Kit Multi-Script Live Bubble Translate & Instant Manhuarm Fonts:** Real bundled ML Kit Text Recognition (`JA/ZH/KO/Latin`) with floating `Source → Target • Auto OCR Active` HUD & spinner; live `ABC` typeface previews, `Normal | UPPER CASE | lower case` segmented pills, and instant re-render keeping the 2.5h overlay JSON cache.
- **<=1.5s Turbo Funny Cat Splash & Mythical Beast Portal Themes:** 6 dragon-hoodie & cultivation cat presets launching in `<= 1.4s`, plus Azure Dragon (`Comic`), Golden Kirin (`Novel`), Vermilion Phoenix (`Anime`), Imperial Dragon (`Donghua`), and Celestial White Tiger (`Drama`) 60fps portals.
- **Qidian One-Novel De-Duplication & Infinite Pagination:** Qidian exists strictly under `Novel` on Android & Desktop, rotating across all 13 public categories with dynamic `pageNum` pagination.

### Previous (`v5.3.8`)
- **Global 24-Hour `Fire` / `Dark Fire` Source Health Badges:** 3-step `SourceHealthCheckBot` (`Catalog → Chapters/Episodes → Playable/Readable`), daily GitHub Actions workflow (`source-health-bot.yml` → `registry/source_health.json`), sticky permanent storage (`filesDir/source_health_registry.json`), corner Fire / Dark Fire icon badges, and automatic top/bottom sorting on Android & Desktop.
- **Private Admin-Only Telegram Telemetry Relay:** Ready-to-deploy Cloudflare Worker (`cloudflare-worker/telemetry-relay.js`) + backup 12h workflow (`telegram-analytics-report.yml`) + anonymous UUIDv4 clients (`InstallTelemetryManager` on Android, Desktop & iOS) using `TELEMETRY_RELAY_URL` (zero tokens embedded in client binaries; no-op when unset).
- **Manhuarm-Only Floating Gear (`⚙️`) & 15 Bundled Open-Source Fonts:** All 9 controls (`Page Width`, `Button Visibility`, `Auto Scroll`, `Text Size`, `Original Style`, `Font`, `Text Color`, `Outline Color`, `Case`), 15 bundled `.ttf` fonts, live re-rendering from `.ocr_raw` backups without re-downloading, and strict hiding on all non-Manhuarm sources.
- **Zero-Lag Loading, `2.5h` Session Temp Cache & Hard `60 MB` Cap:** Warm pooled `WebView` + JS `MutationObserver`, `Semaphore(3)` compositing, `SessionTempCacheManager` (`ON_STOP` purge + 2.5h TTL), `25 MB` Coil cap, `20 MB` OkHttp cap, hard `60 MB` LRU trimmer, and `SourceBackgroundSyncBot`.
- **Qidian Full Catalog & Free VIP Preview Preservation:** Added `/ajax/book/category` complete TOC fallback and preserved 100% of visible free preview paragraphs on VIP paywalled chapters. See complete **1,513-source** directory in [`SOURCES_V5_3_7.md`](./SOURCES_V5_3_7.md).

### Previous (`v5.3.5`)
- **Zero-Freeze `YoMiTsu AI` & `+ Add` Overlays (Android & Desktop):** Replaced full-screen overlay `ComposeView` + `ModalBottomSheet` hosts with clean translucent `AppCompatDialog` windows, moved client/disk initialization strictly onto `Dispatchers.IO`, added 30s timeouts + job cancellation on dismiss, and closed `+ Add` immediately on submit with a non-blocking `Analyzing…` status chip.
- **Manhuarm Blank Speech-Bubble Fix:** Added thread-safe `ManhuarmOverlayCache` keyed by canonical image URL and `(chapterUrl, pageIndex)`, waited up to 4s post-`onPageFinished` for JS overlays, overlap-matched floating overlay nodes against rendered chapter `<img>` rects, injected `cookieJar` into `ManhuarmBubbleCompositor`, replaced permanent empty-chapter caching with a 15s TTL, and drew optional `bgColor` rounded backdrops.
- **Full Qidian Chapter Content & SPA Custom Site Bot:** Mirrored `.qidian.com` / `vipreader.qidian.com` cookies, widened non-VIP hydration fallback to `< 600` chars / `< 4` paragraphs, step-scrolled until paragraph count stabilizes (respecting VIP paywalls), wired passive `OffscreenPageFetcher` + repeating `(<a> + <img> + title)` detection into `UniversalSiteProfiler`, exposed `ConfigurableSourceRegistryLoader.versionFlow`, and auto-enabled `CUSTOM_*` sources immediately.

### Previous (`v5.3.4`)
- **Exact Website Video Server Labels:** Preserves original site dropdown labels verbatim (e.g. `Hardsub English Dailymotion AX`, `All Sub Player Rumble AX`) across `StreamExtractor`, `EpisodeStreamResolver`, Android `VideoPlayerActivity`, and Desktop `DesktopReaderView`.
- **Universal "Add Custom Website" Engine (Android & Linux Desktop):** Compact `+ Add` button directly above `YoMiTsu AI` on every panel's `Sources` screen with 3-stage Legado-inspired profiling (`UniversalSiteProfiler`, `UniversalMediaParser`, and `Readability4J` novel / high-res comic / stream extraction).
- **Post-Captcha Synced Extractors:** Shared `ManhuarmOverlayParser` (`px` + `%` bubbles) across Android & Desktop (`Graphics2D`) and `QidianChapterExtractor` (`vite-plugin-ssr_pageContext`, `g_data`, `__INITIAL_STATE__`, `#j_chapterBox`) with `CookieSyncHelper` flushing while strictly respecting VIP paywalls.

### Previous (`v5.3.0`)
- **Strict Post-Splash Notification Gate (`MainPanelReadinessGate`):** `POST_NOTIFICATIONS` waits until `StartupAnimationOverlay` completely fades out, Main Panel is resumed, and a `350ms` settle delay finishes.
- **Google Play Protect First-Install Note:** Added verification dialog & inline note in `AppUpdateActivity` + step-by-step multi-device **How to Download & Install** guides.
- **Phase 3 iPadOS & iOS Universal (`iosArm64` / `iosSimulatorArm64`):** Added `yomitsu-parsers-kmp` (1,443 indexed sources + Darwin `NSURLSession` MangaDex/AniList) and Compose Multiplatform `iosApp` (`YoMiTsu-ios-ipados-v5.3.0.ipa`).
- **Desktop Polish:** Fixed `1 source` singular grammar and softened widescreen splash horizontal edges.

### Previous (`v5.1.0`)
- **Dynamic App-Icon-Synced OS Launch Logo:** `Digital Neko` default (`ic_splash_digital_neko`) + all 37 selectable App Icon aliases synced to matching `Theme.YoMiTsu.Splash.<Key>` themes.
- **Deferred Notification Prompt:** `POST_NOTIFICATIONS` waits until after the 3D cyber-cat splash completes or is skipped.
- **Full-Parity Compose Desktop App (`:desktopApp`):** Windows, macOS & Linux with animated 3D cyber-cat splash, 8 isolated worlds, responsive Rail/Drawer, Splash Studio, Sponsor Hub & live `:yomitsu-parsers` JVM engine.
- **Updated Telegram Community:** `https://t.me/+ZmskPRQo9RFmMTI1` synced across all 14 repositories.

### Previous (`v5.0.9`)

| Area | Details |
| :--- | :--- |
| **15 3D/4D Cyber-Cat Splash Screens** | Pixar/Blender-style volumetric obsidian cyber-cat presets (`720x1280` WebP, zero glasses/ear antennas, every device angled toward face) with 4D perspective tilt, pixel-locked eyelid blinking, book-to-phone burst switch &amp; 2 Sponsor-Exclusive outfits (token-free public verification) (`Royal Velvet Cape`, `Santa Cyber-Cat`). |
| **Zero-Black-Screen `0ms` Launch** | Frame-synchronized Android 12+ `SplashScreen.setKeepOnScreenCondition` handoff, `#07060E` obsidian backdrop, `Dispatchers.Default` bitmap pre-decoding &amp; `Choreographer` deferred warmups. |
| **Kinetic Splash Typography** | Staggered letter-by-letter spring entrance on `YoMiTsu`, continuous violet-to-cyan metallic shimmer sweep, hover-synced wave &amp; `AnimatedContent` beat-synced captions. |
| **GitHub Sponsors &amp; Feature Requests** | Non-intrusive `Support & Sponsor` hub (`Settings → Support & Sponsor` + top-bar `♡` icon), 100% direct payouts to `OneShadowAK`, Sponsor-Exclusive unlock verification &amp; priority feature/source requests routed to GitHub + Telegram `#sponsor-requests`. |
| **Native GitHub Sponsor &amp; Token-Free `sponsors.json`** | Native `♡ Sponsor` button + sidebar card across all 14 repos, token-free verification via `YoMitsuApp/.github/sponsors.json`, and automated Telegram `#announcements` release cards. |
| **8-Panel Unified Hub &amp; Detailed Changelog** | Isolated worlds for `Main`, `One Novel`, `Novel`, `Comic`, `Anime`, `Donghua`, `Drama`, and `Tracker`, plus full scrollable Markdown release notes &amp; universal auto-screenshot bug reporting. |

---

## Cross-Platform Release Naming &amp; KMP Roadmap

| Platform | Status | Standardized Release Asset |
| :--- | :--- | :--- |
| **Android** | Live (`v5.3.9`) | `YoMiTsu-android-v5.3.9.apk` |
| **Linux** | Live (`v5.3.9`) | `YoMiTsu-linux-x64-v5.3.9.deb` / `.tar.gz` |
| **Windows** | Live (`v5.3.9`) | `YoMiTsu-windows-x64-v5.3.9.msi` / `.zip` |
| **macOS** | Live (`v5.3.9`) | `YoMiTsu-macos-arm64-v5.3.9.dmg` / `.zip` |
| **iPadOS &amp; iOS** | Live (`v5.3.9`) | `YoMiTsu-ios-ipados-v5.3.9.ipa` / simulator `.app.zip` |

---

## How to Download &amp; Install on Every Device

<p>
  <a href="https://github.com/YoMitsuApp/YoMiTsu/releases/download/v5.3.9/YoMiTsu-android-v5.3.9.apk"><img src="https://img.shields.io/badge/android-v5.3.9_APK-6e56cf?style=flat&logo=android&logoColor=white&labelColor=555555" alt="Download Android APK" /></a>
  <a href="https://github.com/YoMitsuApp/YoMiTsu/releases/download/v5.3.9/YoMiTsu-windows-x64-v5.3.9.msi"><img src="https://img.shields.io/badge/windows-v5.3.9_MSI-3b6ea5?style=flat&logo=windows&logoColor=white&labelColor=555555" alt="Download Windows MSI" /></a>
  <a href="https://github.com/YoMitsuApp/YoMiTsu/releases/download/v5.3.9/YoMiTsu-macos-arm64-v5.3.9.dmg"><img src="https://img.shields.io/badge/macos-v5.3.9_DMG-475569?style=flat&logo=apple&logoColor=white&labelColor=555555" alt="Download macOS DMG" /></a>
  <a href="https://github.com/YoMitsuApp/YoMiTsu/releases/download/v5.3.9/YoMiTsu-linux-x64-v5.3.9.deb"><img src="https://img.shields.io/badge/linux-v5.3.9_DEB-d97706?style=flat&logo=linux&logoColor=white&labelColor=555555" alt="Download Linux DEB" /></a>
  <a href="https://github.com/YoMitsuApp/YoMiTsu/releases/download/v5.3.9/YoMiTsu-ios-ipados-v5.3.9.ipa"><img src="https://img.shields.io/badge/ios_%26_ipados-v5.3.9_IPA-6e56cf?style=flat&logo=apple&logoColor=white&labelColor=555555" alt="Download iOS/iPadOS IPA" /></a>
</p>

- **Android Phones, Tablets &amp; Foldables (`Android 8.0+`):** Download `YoMiTsu-android-v5.3.9.apk` from GitHub Releases (or track automatic updates via **Obtainium**). Tap the APK, allow *"Install unknown apps"* if prompted, and if **Google Play Protect** shows *"App scan recommended"* on first install, tap **Scan app** (~5 seconds) to verify our open-source release signature cleanly.
- **Windows (`Windows 10 / 11 x64`):** Download `YoMiTsu-windows-x64-v5.3.9.msi` (installer) or `YoMiTsu-windows-x64-v5.3.9.zip` (portable). Run the `.msi` (click *More info → Run anyway* if SmartScreen prompts on a newly signed release) and launch **YoMiTsu**.
- **macOS (`Apple Silicon arm64`):** Download `YoMiTsu-macos-arm64-v5.3.9.dmg` (or `.zip`), drag **YoMiTsu** into **Applications**, and on first launch Control-click → **Open** (or allow under *System Settings → Privacy &amp; Security*).
- **Linux (`x64 Debian / Ubuntu / Universal Tarball`):** On Debian/Ubuntu, install `YoMiTsu-linux-x64-v5.3.9.deb` via `sudo apt install ./YoMiTsu-linux-x64-v5.3.9.deb`. For any other distro, extract `YoMiTsu-linux-x64-v5.3.9.tar.gz` and run `./YoMiTsu/bin/YoMiTsu`.
- **iPadOS &amp; iOS (`iOS 16.0+ / iPadOS 16.0+`):** Download `YoMiTsu-ios-ipados-v5.3.9.ipa` (unsigned Universal binary supporting iPhone + iPad Split View &amp; Stage Manager) and sideload via **AltStore**, **SideStore**, **Sideloadly**, or **TrollStore**. (iOS/iPadOS uses `yomitsu-parsers-kmp` with all **1,513** indexed sources + live Darwin `NSURLSession` browsing for MangaDex &amp; AniList.)

---

## Live Screenshots

| Main Panel &amp; Nav Ambience | Portal Carousel | YoMiTsu Tracker | Navigation Toggles |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/main_panel.png" width="190" /> | <img src="docs/screenshots/portal_carousel.png" width="190" /> | <img src="docs/screenshots/tracker_home.png" width="190" /> | <img src="docs/screenshots/nav_animations_settings.png" width="190" /> |

| Watch Screen | Real Server Dropdown | 3D Splash Studio | Splash Preview |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/watch_page.png" width="190" /> | <img src="docs/screenshots/watch_servers.png" width="190" /> | <img src="docs/screenshots/startup_studio.png" width="190" /> | <img src="docs/screenshots/startup_preview.png" width="190" /> |

---

## Working Sources Directory

| Domain | Active Sources |
| :--- | :--- |
| **Novel (`MediaDomain.NOVEL`)** | `SonicMTL`, `ONE NOVEL`, `WTR-Lab`, `NovelHall`, `Novgo`, `NovelBuddy` |
| **Donghua (`MediaDomain.DONGHUA`)** | `AnimeXin`, `DonghuaStream`, `Donghua4K`, `AnimeKhor`, `LMAnime`, `ChikiAnimation`, `Anime4i`, `MyDonghua`, `NarulDonghua`, `WowTopix`, `DonghuaWorld`, `LuciferDonghua`, `DonghuaNation` |
| **Anime (`MediaDomain.ANIME`)** | `AniList Anime`, `HiAnime`, `AnimeCube`, `AnimeKill`, `AnimeLoads` |
| **Drama (`MediaDomain.DRAMA`)** | `KissKH`, `DramaCool`, `AsianC`, `AsianLoad`, `DramaNice`, `KissAsia`, `KissBae`, `KShow123`, `OneTouchTV`, `OnlyKDrama`, `DramaDex`, `DramaHQ`, `MKVDrama`, `DramaDay` |
| **Comic (`MediaDomain.COMIC`)** | 1,000+ upstream manga/manhwa/manhua sources split into `General` &amp; `18+` |

---

## Build &amp; Local CI Check

```bash
./scripts/verify_ci.sh
./gradlew assembleRelease --no-daemon --no-parallel --max-workers=1 -Dorg.gradle.jvmargs="-Xmx3584m -XX:MaxMetaspaceSize=768m"
# Output: app/build/outputs/apk/release/YoMiTsu-android-v5.3.0.apk
```

---

## Telegram Community Directory

<p>
  <a href="https://t.me/+ZmskPRQo9RFmMTI1"><img src="https://img.shields.io/badge/join-community-3b82b6?style=flat&logo=telegram&logoColor=white&labelColor=555555" alt="Telegram Community" /></a>
  <a href="https://t.me/+ZmskPRQo9RFmMTI1"><img src="https://img.shields.io/badge/%23-welcome%20(permanent)-6e56cf?style=flat&logo=telegram&logoColor=white&labelColor=555555" alt="Welcome" /></a>
  <a href="https://t.me/+ZmskPRQo9RFmMTI1"><img src="https://img.shields.io/badge/%23-announcements-3fb950?style=flat&logo=telegram&logoColor=white&labelColor=555555" alt="Announcements" /></a>
  <a href="https://t.me/+ZmskPRQo9RFmMTI1"><img src="https://img.shields.io/badge/%23-live%20installs-6e56cf?style=flat&logo=telegram&logoColor=white&labelColor=555555" alt="Live Installs" /></a>
  <a href="https://t.me/+ZmskPRQo9RFmMTI1"><img src="https://img.shields.io/badge/%23-sponsor%20requests-b85d8e?style=flat&logo=telegram&logoColor=white&labelColor=555555" alt="Sponsor Requests" /></a>
  <a href="https://t.me/+ZmskPRQo9RFmMTI1"><img src="https://img.shields.io/badge/%23-broken%20sources-d97706?style=flat&logo=telegram&logoColor=white&labelColor=555555" alt="Broken Sources" /></a>
  <a href="https://t.me/+ZmskPRQo9RFmMTI1"><img src="https://img.shields.io/badge/%23-rules-6e56cf?style=flat&logo=telegram&logoColor=white&labelColor=555555" alt="Rules" /></a>
</p>

---

## Upstream Credits &amp; Attribution

<p>
  <a href="https://github.com/KotatsuApp/Kotatsu"><img src="https://img.shields.io/badge/kotatsu-GitHub-475569?style=flat&logo=github&logoColor=white&labelColor=555555" alt="Kotatsu" /></a>
  <a href="https://github.com/kotatsu-redo/Kotatsu-Redo"><img src="https://img.shields.io/badge/kotatsu--redo-GitHub-6e56cf?style=flat&logo=github&logoColor=white&labelColor=555555" alt="Kotatsu-Redo" /></a>
  <a href="https://github.com/mihonapp/mihon"><img src="https://img.shields.io/badge/mihon-GitHub-3b6ea5?style=flat&logo=github&logoColor=white&labelColor=555555" alt="Mihon" /></a>
  <a href="https://github.com/tachiyomiorg/tachiyomi"><img src="https://img.shields.io/badge/tachiyomi-GitHub-475569?style=flat&logo=github&logoColor=white&labelColor=555555" alt="Tachiyomi" /></a>
  <a href="https://github.com/aniyomiorg/aniyomi"><img src="https://img.shields.io/badge/aniyomi-GitHub-6e56cf?style=flat&logo=github&logoColor=white&labelColor=555555" alt="Aniyomi" /></a>
  <a href="https://github.com/recloudstream/cloudstream"><img src="https://img.shields.io/badge/cloudstream-GitHub-7c6bb8?style=flat&logo=github&logoColor=white&labelColor=555555" alt="CloudStream" /></a>
  <a href="https://github.com/androidx/media"><img src="https://img.shields.io/badge/media3-AndroidX-3fb950?style=flat&logo=android&logoColor=white&labelColor=555555" alt="Media3" /></a>
  <a href="https://gitlab.com/trixnity/trixnity"><img src="https://img.shields.io/badge/trixnity-GitLab-c96a2b?style=flat&logo=gitlab&logoColor=white&labelColor=555555" alt="Trixnity" /></a>
</p>

---

## Developer, Sponsor &amp; License

<p>
  <a href="https://oneshadowak.github.io"><img src="https://img.shields.io/badge/developer-Amit%20Kushwaha-6e56cf?style=flat&logo=googlechrome&logoColor=white&labelColor=555555" alt="Amit Kushwaha" /></a>
  <a href="https://github.com/sponsors/OneShadowAK"><img src="https://img.shields.io/badge/sponsor-OneShadowAK-b85d8e?style=flat&logo=githubsponsors&logoColor=white&labelColor=555555" alt="Sponsor" /></a>
  <a href="https://t.me/+ZmskPRQo9RFmMTI1"><img src="https://img.shields.io/badge/telegram-community-3b82b6?style=flat&logo=telegram&logoColor=white&labelColor=555555" alt="Telegram Community" /></a>
  <a href="mailto:yomitsuapp@gmail.com"><img src="https://img.shields.io/badge/email-yomitsuapp%40gmail.com-d97706?style=flat&logo=gmail&logoColor=white&labelColor=555555" alt="Email" /></a>
  <a href="https://github.com/YoMitsuApp/YoMiTsu/blob/main/LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-3fb950?style=flat&labelColor=555555" alt="GPL-3.0" /></a>
</p>
