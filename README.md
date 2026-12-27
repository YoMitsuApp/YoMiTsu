# YoMiTsu (`v5.0.5` — Pure Kotlin Native Android)

<p align="center">
  <img src="https://raw.githubusercontent.com/YoMitsuApp/YoMiTsu/main/assets/app_icon.png" width="136" alt="YoMiTsu Midnight Neko Logo" />
</p>

<p align="center">
  <strong>Track • Read • Watch • Discuss • Report</strong><br />
  Unified pure-Kotlin native Android platform for <b>Comics, Novels, Anime, Donghua, Dramas &amp; Tracking</b> (GPL-3.0).
</p>

<p align="center">
  <a href="https://github.com/YoMitsuApp/YoMiTsu/releases/download/v5.0.5/YoMiTsu-android-v5.0.5.apk"><img src="https://img.shields.io/badge/Download-YoMiTsu--android--v5.0.5.apk-22D3EE?style=for-the-badge&logo=android&logoColor=05060B" alt="Download YoMiTsu APK" /></a>
  <a href="https://oneshadowak.github.io"><img src="https://img.shields.io/badge/Official%20Website-oneshadowak.github.io-8B5CF6?style=for-the-badge&logo=googlechrome&logoColor=white" alt="Official Website" /></a>
  <a href="https://github.com/YoMitsuApp/yomitsu-parsers"><img src="https://img.shields.io/badge/Parsers-yomitsu--parsers-F5C542?style=for-the-badge&logo=github&logoColor=05060B" alt="Parsers Repo" /></a>
  <a href="https://github.com/YoMitsuApp/YoMiTsu/issues/new"><img src="https://img.shields.io/badge/Report%20Bug-YoMiTsu-EF4444?style=for-the-badge&logo=github&logoColor=white" alt="Report Bug" /></a>
  <a href="https://github.com/YoMitsuApp/yomitsu-parsers/issues/new"><img src="https://img.shields.io/badge/Report%20Source-yomitsu--parsers-F97316?style=for-the-badge&logo=github&logoColor=white" alt="Report Source" /></a>
  <a href="https://github.com/YoMitsuApp/YoMiTsu/releases"><img src="https://img.shields.io/badge/Releases%20%26%20Changelog-v5.0.5-10B981?style=for-the-badge" alt="Releases & Changelog" /></a>
</p>

---

## Highlights (`v5.0.5`)

- **In-App Auto-Screenshot GitHub Issue Reporter:**
  - Automatic **`Report Broken Source`** button inside catalog/list error states and the Watch Screen error overlay (routes to [`YoMitsuApp/yomitsu-parsers`](https://github.com/YoMitsuApp/yomitsu-parsers)).
  - **`Report Bug / Broken Source`** added across Root Settings, all 6 Panel Settings hubs, Tracker Menu, and About screen.
  - Captures active window screenshots via `PixelCopy` (with `Canvas` fallback), lets users preview/toggle/replace from gallery, redacts sensitive auth headers/tokens, checks open issues to post `+1` comments instead of duplicates, and uploads screenshots inline to `issue-screenshots`.
- **Standardized Cross-Platform Release Naming (`v5.0.5+`):**
  - **Android:** `YoMiTsu-android-v5.0.5.apk`
  - **Windows (Upcoming KMP):** `YoMiTsu-windows-v<version>.msi` / `.exe`
  - **Linux (Upcoming KMP):** `YoMiTsu-linux-v<version>.AppImage`
  - **macOS (Upcoming KMP):** `YoMiTsu-macos-v<version>.dmg`
  - **iOS / iPadOS (Upcoming KMP):** `YoMiTsu-ios-v<version>.ipa`
- **Independent Bottom-Nav Ambient Animations (`NavAmbientOverlayView`):** Localized `96dp` snowfall & snow caps, left-to-right neon circuit border/bridge, and hopping White Jade Rabbit across all 8 panels — each independently toggleable.
- **37 Static-Square Icon Startup Animations:** 1-to-1 paired animations inside a stationary rounded-square frame (`0.76s–0.86s`, tap-to-skip, zero double static-logo flash).
- **Real Watch Server Names (`Media3` + `yomitsu-parsers`):** Preserves exact website `<option>` server labels (including protocol-relative `//ok.ru` normalization and unwrapped stream inheritance).
- **8-Panel Isolated Architecture & 7-Service Tracker:** `Main`, `One Novel`, `Novel`, `Comic`, `Anime`, `Donghua`, `Drama`, and `YoMiTsu Tracker` (`AniList`, `MyAnimeList`, `Kitsu`, `Shikimori`, `ComicK`, `MangaBaka`, `Hardcover`).
- **Security & CI Hygiene:** All 13 Dependabot alerts in `web/package-lock.json` patched (`undici 7.30.5`, `sharp 0.35.6`), hardened GitHub Actions workflows with `concurrency`/`timeout-minutes`, Robolectric caching, and local `./scripts/verify_ci.sh`.

---

## Live Screenshots

| Main Panel & Nav Ambience | Portal Carousel | YoMiTsu Tracker | Navigation Toggles |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/main_panel.png" width="190" /> | <img src="docs/screenshots/portal_carousel.png" width="190" /> | <img src="docs/screenshots/tracker_home.png" width="190" /> | <img src="docs/screenshots/nav_animations_settings.png" width="190" /> |

| Watch Screen | Real Server Dropdown | 37 Icon Startup Studio | Static-Square Preview |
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

- **[Kotatsu](https://github.com/KotatsuApp/Kotatsu) & [Kotatsu-Redo](https://github.com/kotatsu-redo/Kotatsu-Redo)** — Core native Kotlin manga/comic reader architecture, library database, and UI foundation.
- **[Mihon](https://github.com/mihonapp/mihon) & [Tachiyomi](https://github.com/tachiyomiorg/tachiyomi)** — Modular source catalog & reader paradigm.
- **[Aniyomi](https://github.com/aniyomiorg/aniyomi) & [CloudStream](https://github.com/recloudstream/cloudstream)** — Multi-server video streaming & extractor concepts.
- **[AndroidX Media3 (ExoPlayer)](https://github.com/androidx/media)** — Native HLS/MP4 playback engine.
- **[Trixnity](https://gitlab.com/trixnity/trixnity)** — Native Kotlin Matrix SDK design inspiration for live community chat.

---

## Build & Local CI Check
```bash
./scripts/verify_ci.sh
./gradlew assembleRelease --no-daemon --no-parallel --max-workers=1 -Dorg.gradle.jvmargs="-Xmx3584m -XX:MaxMetaspaceSize=768m"
# Output: app/build/outputs/apk/release/YoMiTsu-android-v5.0.5.apk
```

## License & Developer
- **Developer:** **Amit Kushwaha** ([`oneshadowak.github.io`](https://oneshadowak.github.io))
- **Telegram:** [YoMiTsu Community](https://t.me/+QL-ESawMITQ0M2I1)
- **License:** **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE).
