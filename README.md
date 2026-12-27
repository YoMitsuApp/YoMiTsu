# YoMiTsu (`v5.0.4` — Midnight Neko)

<p align="center">
  <img src="https://raw.githubusercontent.com/YoMitsuApp/YoMiTsu/main/assets/app_icon.png" width="144" alt="YoMiTsu Midnight Neko Logo" />
</p>

<p align="center">
  <strong>Track • Read • Watch • Enjoy</strong><br />
  Unified pure-Kotlin native Android platform for <b>Comics, Novels, Anime, Donghua, Dramas &amp; Tracking</b> (GPL-3.0).
</p>

---

## Highlights (`v5.0.4` — "Midnight Neko")

- **Independent Bottom-Nav Ambient Animations (`NavAmbientOverlayView`):** Hardware-accelerated, zero-allocation, touch-transparent overlay across **all 8 panels** with 3 independent ON/OFF switches in `Settings → Appearance → Navigation Animations` (and in every World Panel's settings):
  - **Localized snowfall & snow cap:** Gentle flakes strictly within a `96dp` band above the floating bottom nav bar, building a soft scalloped snow cap along the top rim of the pill and Discussion circle.
  - **Neon circuit border & bridge:** Glowing purple/cyan energy pulses sweeping left-to-right around the floating nav pill border and bridging across to the detached circular Discussion button.
  - **Hopping Jade Rabbit:** White rabbit silhouette hopping atop the nav bar (resting on the snow cap when enabled), pausing to twitch ears near the center Portal emblem, and leaping onto the Discussion circle.
- **37 Static-Square Icon Startup Animations (`Settings → Appearance → Startup Animation`):** Single crisp Kotatsu-style cold-start handoff (`0.75s–0.9s`, tap-to-skip, zero double static-logo flash). Every one of the 37 black-cat launcher icons is paired 1-to-1 with a stationary rounded-square launch animation whose **inner elements animate** (blinking eyes, fluttering pages, glowing screens, drifting petals, equalizer bars, spotlight sweeps, twinkle stars, steam wisps).
- **Real Watch Server Names (`yomitsu-parsers` + `VideoPlayerActivity`):** Extracts and displays exact website `<option>` server labels (such as `Hardsub English Dailymotion AX` or `All Sub Player Dood AX`) inside the server dropdown pill and modal menu instead of generic `"HLS Server 1"` labels.
- **8-Panel Isolated Architecture & Sliding Portal:**
  - **YoMiTsu Main Panel:** Global History, Character & Lore Wiki, Statistics, Settings & detached Matrix Discussion button.
  - **6 Isolated Media Worlds:** **One Novel**, **Novel**, **Comic** (`General` / `18+` filters), **Anime**, **Donghua**, and **Drama**, each with dedicated Hero emblems, palettes, and panel-scoped preferences.
  - **YoMiTsu Tracker:** Live public API discovery across **MyAnimeList**, **ComicK**, **AniList**, **Kitsu**, **Shikimori**, **MangaBaka**, and **Hardcover**, with 1-decimal rating formatting, accurate OAuth sign-in count, and instant `+ Track` sync.
- **37 Selectable Black-Cat App Icons (`Settings → Appearance → App Icon`):** Organized across *Original*, *Reader*, *Streamer & Gaming*, *Mobile & Tablet*, *Cozy & Japanese*, and *Minimal & Neon* with Material You monochrome support and locked `<activity-alias>` persistence.
- **100% Pure Kotlin Engine:** Full `Kotatsu-Redo` tile-decoded comic reader, Room database, CBZ offline downloads, background update workers, native `RecyclerView` novel reader + TTS, `Media3` (`ExoPlayer`) video player with in-player ad-blocked embed fallback, and Matrix live chat.
- **Dynamic Performance & Cold-Start Polish:** Defers non-critical startup network tasks (`1500ms` after first frame) for instant launch and smooth 60/120fps scrolling.

## Ecosystem & Links
- **Creator:** [OneShadowAK](https://oneshadowak.github.io)
- **Telegram Community:** [YoMiTsu Community](https://t.me/+QL-ESawMITQ0M2I1)
- **Content Sources (`Comic • Novel • Anime • Donghua • Drama`):** [YoMitsuApp/yomitsu-parsers](https://github.com/YoMitsuApp/yomitsu-parsers)
- **Discussion & Discord Bridge:** [YoMitsuApp/yomitsu-discussion](https://github.com/YoMitsuApp/yomitsu-discussion)
- **Legacy Flutter Archive:** [`legacy-flutter-v3`](https://github.com/YoMitsuApp/YoMiTsu/tree/legacy-flutter-v3)

## Build
```bash
# Requires JDK 17/21 and sibling ../yomitsu-parsers (auto-substituted via settings.gradle)
./gradlew assembleDebug --no-daemon --no-parallel --max-workers=1 -Dorg.gradle.jvmargs="-Xmx2560m -XX:MaxMetaspaceSize=768m"
./gradlew assembleRelease --no-daemon --no-parallel --max-workers=1 -Dorg.gradle.jvmargs="-Xmx2560m -XX:MaxMetaspaceSize=768m"
```

## License
Licensed under the **GNU General Public License v3.0 (GPL-3.0)**. See [LICENSE](LICENSE).
