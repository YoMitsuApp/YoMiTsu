<div align="center">
  <img src="https://raw.githubusercontent.com/YoMitsuApp/YoMiTsu/main/assets/app_icon.png" width="136" height="136" alt="YoMiTsu Logo" />
  <h1>YoMiTsu (ヨミツ) — <code>v5.0.6</code></h1>
  <h3><em>Read • Watch • Track • Discuss • Report — Pure Kotlin</em></h3>
  <p>Unified pure-Kotlin native Android platform for <b>Comics, Novels, Anime, Donghua, Dramas &amp; Tracking</b> (GPL-3.0) by <b>Amit Kushwaha</b>.</p>
  <p>
    <a href="https://github.com/YoMitsuApp/YoMiTsu/releases/download/v5.0.6/YoMiTsu-android-v5.0.6.apk"><img src="https://img.shields.io/badge/Download-YoMiTsu--android--v5.0.6.apk-8B5CF6?style=for-the-badge&logo=android&logoColor=white" alt="Download YoMiTsu-android-v5.0.6.apk" /></a>
    <a href="https://oneshadowak.github.io"><img src="https://img.shields.io/badge/Official%20Website-oneshadowak.github.io-6D28D9?style=for-the-badge&logo=googlechrome&logoColor=white" alt="Official Website" /></a>
    <a href="https://github.com/YoMitsuApp/YoMiTsu"><img src="https://img.shields.io/badge/YoMiTsu%20App%20Repo-Kotlin-7C3AED?style=for-the-badge&logo=kotlin&logoColor=white" alt="YoMiTsu App Repo" /></a>
    <a href="https://github.com/YoMitsuApp/yomitsu-parsers"><img src="https://img.shields.io/badge/YoMiTsu%20Parsers%20Repo-1%2C200%2B-A855F7?style=for-the-badge&logo=github&logoColor=white" alt="YoMiTsu Parsers Repo" /></a>
    <a href="https://github.com/YoMitsuApp/yomitsu-parsers/issues/new"><img src="https://img.shields.io/badge/Report%20Broken%20Source-yomitsu--parsers-F5C542?style=for-the-badge&logo=github&logoColor=07060E" alt="Report Broken Source" /></a>
    <a href="https://github.com/YoMitsuApp/YoMiTsu/issues/new"><img src="https://img.shields.io/badge/Report%20App%20Bug-YoMiTsu-EF4444?style=for-the-badge&logo=github&logoColor=white" alt="Report App Bug" /></a>
    <a href="https://github.com/YoMitsuApp/YoMiTsu/releases"><img src="https://img.shields.io/badge/Releases%20%26%20Changelog-v5.0.6-10B981?style=for-the-badge&logo=github&logoColor=white" alt="Releases & Changelog" /></a>
  </p>
</div>

---

## Highlights (`v5.0.6`)

| Area | Details |
| :--- | :--- |
| **Detailed In-App Update Card & Changelog** | Fetches full categorized Markdown release notes from GitHub Releases API (`GET /releases/latest` & `/releases?per_page=10`) merged with bundled notes (`v5.0.6`–`v3.5.5`), rendering bold headings, colored badges, release dates, and `View on GitHub` buttons directly inside scrollable cards. |
| **10 Dark-Purple Cyber-Cat Animated Splash Screens (`6–10s`)** | Hardware-accelerated 60–120fps Canvas splash engine featuring the sleek black cyber-cat (glowing violet eyes, no glasses, no ear signal waves). Default funny **`Book-to-Phone Switch`** story animation + 9 obsidian-violet presets, configurable `6s–10s` duration slider, tap-to-skip, and `0ms` instant parallel launch. |
| **Universal In-Place Broken-Source Reporter** | Prominent **`Report Broken Source`** button on catalog errors, empty source queries, pagination footers, reader page errors, novel reader errors, series unavailable dialogs, Watch player errors, and Tracker empty/error states — opening `ReportIssueBottomSheet` directly over the active screen with auto-screenshot capture, multi-image attach/replace, token redaction, `+1` duplicate comments, and smart routing to `YoMitsuApp/yomitsu-parsers`. |
| **8-Panel Unified Hub** | Isolated worlds for **`Main`**, **`One Novel`**, **`Novel`**, **`Comic` (`General` / `18+`)**, **`Anime`**, **`Donghua`**, **`Drama`**, and **`YoMiTsu Tracker`**. |
| **Native Media3 Streaming & Real Server Labels** | Plays extracted HLS/MP4 streams with exact website `<option>` labels, `Lights Off`, `Auto-Play Next`, download mirror picker, and ad-blocked embed fallback. |
| **3 Independent Bottom-Nav Ambient Animations** | Toggleable localized `96dp` snowfall & snow caps, left-to-right neon circuit border/bridge, and hopping White Jade Rabbit across all 8 panels. |
| **7-Service Tracker Sync & Matrix Live Chat** | Live public discovery + OAuth sync for `AniList`, `MyAnimeList`, `Kitsu`, `Shikimori`, `ComicK`, `MangaBaka`, and `Hardcover`, plus Matrix (`matrix.org`) live panel/series/episode rooms. |

---

## Cross-Platform Release Naming & KMP Roadmap

| Platform | Status | Standardized Release Asset |
| :--- | :--- | :--- |
| **Android** | Live (`v5.0.6`) | `YoMiTsu-android-v5.0.6.apk` |
| **Windows** | Upcoming Kotlin Multiplatform | `YoMiTsu-windows-v<version>.msi` / `.exe` |
| **Linux** | Upcoming Kotlin Multiplatform | `YoMiTsu-linux-v<version>.AppImage` |
| **macOS** | Upcoming Kotlin Multiplatform | `YoMiTsu-macos-v<version>.dmg` |
| **iOS / iPadOS** | Upcoming Kotlin Multiplatform | `YoMiTsu-ios-v<version>.ipa` |

---

## Live Screenshots

| Main Panel & Nav Ambience | Portal Carousel | YoMiTsu Tracker | Navigation Toggles |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/main_panel.png" width="190" /> | <img src="docs/screenshots/portal_carousel.png" width="190" /> | <img src="docs/screenshots/tracker_home.png" width="190" /> | <img src="docs/screenshots/nav_animations_settings.png" width="190" /> |

| Watch Screen | Real Server Dropdown | Splash Studio | Splash Preview |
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
| **Comic (`MediaDomain.COMIC`)** | 1,000+ upstream manga/manhwa/manhua sources split into `General` & `18+` |

---

## Upstream Credits & Attribution

| Repository | Role & Inspiration |
| :--- | :--- |
| <a href="https://github.com/KotatsuApp/Kotatsu"><img src="https://img.shields.io/badge/Kotatsu-GitHub-181717?style=for-the-badge&logo=github&logoColor=white" alt="Kotatsu" /></a> | Core native Kotlin manga/comic reader architecture, library database, and UI foundation. |
| <a href="https://github.com/kotatsu-redo/Kotatsu-Redo"><img src="https://img.shields.io/badge/Kotatsu--Redo-GitHub-6D28D9?style=for-the-badge&logo=github&logoColor=white" alt="Kotatsu-Redo" /></a> | Continued community Kotlin improvements and reader/tracker architecture. |
| <a href="https://github.com/mihonapp/mihon"><img src="https://img.shields.io/badge/Mihon-GitHub-2563EB?style=for-the-badge&logo=github&logoColor=white" alt="Mihon" /></a> | Modular source catalog & modern Android manga reader paradigm. |
| <a href="https://github.com/tachiyomiorg/tachiyomi"><img src="https://img.shields.io/badge/Tachiyomi-GitHub-1E293B?style=for-the-badge&logo=github&logoColor=white" alt="Tachiyomi" /></a> | Foundational open-source extension and reader design heritage. |
| <a href="https://github.com/aniyomiorg/aniyomi"><img src="https://img.shields.io/badge/Aniyomi-GitHub-7C3AED?style=for-the-badge&logo=github&logoColor=white" alt="Aniyomi" /></a> | Multi-media episode playback and unified anime/manga experience. |
| <a href="https://github.com/recloudstream/cloudstream"><img src="https://img.shields.io/badge/CloudStream-GitHub-9333EA?style=for-the-badge&logo=github&logoColor=white" alt="CloudStream" /></a> | Multi-server video streaming and extractor concepts. |
| <a href="https://github.com/androidx/media"><img src="https://img.shields.io/badge/AndroidX%20Media3-GitHub-3DDC84?style=for-the-badge&logo=android&logoColor=07060E" alt="AndroidX Media3" /></a> | Native ExoPlayer HLS/MP4 video playback engine. |
| <a href="https://gitlab.com/trixnity/trixnity"><img src="https://img.shields.io/badge/Trixnity-GitLab-FC6D26?style=for-the-badge&logo=gitlab&logoColor=white" alt="Trixnity" /></a> | Native Kotlin Matrix SDK design inspiration for live community chat. |

---

## Build & Local CI Check

```bash
./scripts/verify_ci.sh
./gradlew assembleRelease --no-daemon --no-parallel --max-workers=1 -Dorg.gradle.jvmargs="-Xmx3584m -XX:MaxMetaspaceSize=768m"
# Output: app/build/outputs/apk/release/YoMiTsu-android-v5.0.6.apk
```

## Developer, Community & License

<p>
  <a href="https://oneshadowak.github.io"><img src="https://img.shields.io/badge/Developer-Amit%20Kushwaha-8B5CF6?style=for-the-badge&logo=googlechrome&logoColor=white" alt="Amit Kushwaha" /></a>
  <a href="https://t.me/+QL-ESawMITQ0M2I1"><img src="https://img.shields.io/badge/Telegram-YoMiTsu%20Community-2AABEE?style=for-the-badge&logo=telegram&logoColor=white" alt="Telegram Community" /></a>
  <a href="mailto:yomitsuapp@gmail.com"><img src="https://img.shields.io/badge/Email-yomitsuapp%40gmail.com-F5C542?style=for-the-badge&logo=gmail&logoColor=07060E" alt="Email" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-10B981?style=for-the-badge" alt="GPL-3.0" /></a>
</p>
