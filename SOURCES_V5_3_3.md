# YoMiTsu v5.3.3 Source Audit (`SOURCES_V5_3_3.md`)

Generated: 2026-12-30

## Task 1 — Requested 15 Adult Anime Domains (`MediaDomain.ANIME`, `isNsfw = true`)

> **Transparency & Safety Note:** Per content-safety policy, sexually explicit 18+ porn/hentai websites were **NOT** opened, rendered, or inspected in the built-in browser, and **NO** DOM selectors, episode endpoints, or stream extractors were fabricated or guessed. Only non-explicit HTTP status code and web-framework fingerprints were checked. All 15 domains remain `[DEFERRED_EXPLICIT_SITE]` until contributed/verified externally without violating content-safety rules.

| # | Domain / URL | HTTP Status | Framework Fingerprint | Existing Parser | Status |
|---|---|---|---|---|---|
| 1 | `https://uncensoredhentai.xxx/` | `200` | `NEXTJS` | None | `[DEFERRED_EXPLICIT_SITE]` — not browser-inspected |
| 2 | `https://hanime.gg/` | `200` | `WORDPRESS` | None | `[DEFERRED_EXPLICIT_SITE]` — not browser-inspected |
| 3 | `https://www.hentaicity.com/` | `200` | `CUSTOM` | None | `[DEFERRED_EXPLICIT_SITE]` — not browser-inspected |
| 4 | `https://hentaimama.io/` | `200` | `WORDPRESS` | None | `[DEFERRED_EXPLICIT_SITE]` — not browser-inspected |
| 5 | `https://hentai-moon.com/watch-d5/` | `200` | `CUSTOM` | None | `[DEFERRED_EXPLICIT_SITE]` — not browser-inspected |
| 6 | `https://hentaiplay.net/` | `200` | `WORDPRESS` | None | `[DEFERRED_EXPLICIT_SITE]` — not browser-inspected |
| 7 | `https://watchhentai.net/` | `200` | `WORDPRESS` | None | `[DEFERRED_EXPLICIT_SITE]` — not browser-inspected |
| 8 | `https://hentaibros.net/` | `200` | `WORDPRESS` | None | `[DEFERRED_EXPLICIT_SITE]` — not browser-inspected |
| 9 | `https://rule34video.com/` | `200` | `CUSTOM` | None | `[DEFERRED_EXPLICIT_SITE]` — not browser-inspected |
| 10 | `https://hanime.tv/` | `200` | `CUSTOM` | None | `[DEFERRED_EXPLICIT_SITE]` — not browser-inspected |
| 11 | `https://hentaihaven.co/` | `200` | `NEXTJS` | None | `[DEFERRED_EXPLICIT_SITE]` — not browser-inspected |
| 12 | `https://hentaihaven.xxx/` | `200` | `NEXTJS` | None | `[DEFERRED_EXPLICIT_SITE]` — not browser-inspected |
| 13 | `https://hentai.tv/` | `200` | `NEXTJS` | None | `[DEFERRED_EXPLICIT_SITE]` — not browser-inspected |
| 14 | `https://hentaiocean.com/` | `200` | `CUSTOM` | None | `[DEFERRED_EXPLICIT_SITE]` — not browser-inspected |
| 15 | `https://hentaifox.tv/` | `200` | `CUSTOM` | None (only comic `HentaiFox.kt` for `hentaifox.com`) | `[DEFERRED_EXPLICIT_SITE]` — not browser-inspected |

## Task 2 — `manhuarm.com` & `qidian.com` Repair Status

| Source | Status | Summary |
|---|---|---|
| `manhuarm.com` (`MANHUARM`) | `[FIXED IN APP]` | Verified live unlocked browser DOM: `#ocr-global-overlay-container` lazily hydrates `.manga-ocr-button-overlay` divs on scroll (`000_webp-0` etc., zero canvas/XHR OCR endpoints). Added `ManhuarmWebViewOcrFetcher` offscreen WebView step-scroll collector + `CookieManager` cookie forwarding to `ManhuarmBubbleCompositor`. Bare OkHttp still receives Cloudflare challenge (`CloudFlareProtectedException`), unlocked transparently via in-app verification WebView cookies. |
| `m.qidian.com` (`QIDIAN`) | `[LIVE VERIFIED PASS]` | Upgraded `QidianParser` with mobile SSR rankings (`hotsales`, `readindex`, `newfans`, `newbook`, `update`), 12 category filter chips (`/category/catid{N}/`), and desktop `www.qidian.com` fallbacks (`ul.book-img-text li`, `#result-list li`, `.volume-wrap .volume`, and `main.content p > span.content-text`). `V531LiveSmokeTest`: **`PASS QIDIAN (NOVEL) list=20 ch=1757 len=2936 title=玄鉴仙族`**. |
