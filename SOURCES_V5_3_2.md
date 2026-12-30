# YoMiTsu v5.3.1 — Exhaustive Source Harvesting & Live Inspection Checklist

Sources harvested from all 5 `everythingmoe.com` sections (`donghua`, `anime`, `novel`, `drama`, `hentai`), `origin/legacy-flutter-v3` (243 sources), `https://manhuarm.com/`, and **100% of open source-bug issues** from `Kotatsu-Redo/kotatsu-parsers-redo` (12 open) & `Kotatsu-Redo/Kotatsu-Redo` (51 open).

Status legend: `[UNINSPECTED]` Pending live browser check · `[x]` Verified PASS · `[~]` CF-gated / Partial / Commercial / Needs manual WebView clearance · `[-]` Dead / NXDOMAIN / Parked / Compromised

## DONGHUA (`everythingmoe.com/section/donghua`) (16 harvested)

| Status | Name | URL | Kotlin Parser | CMS / Probe | Live Inspection Notes |
| --- | --- | --- | --- | --- | --- |
| [x] | Animekhor | `https://animekhor.org/` | `ANIMEKHOR` | CF_CHALLENGE | Live JVM PASS: list=20 ch=171 pages=13 |
| [x] | Animexin | `https://animexin.dev/` | `ANIMEXIN` | WP_THEMESIA | Browser + Live JVM PASS: list=30 ch=238 pages=3 |
| [x] | Lmanime | `https://lmanime.com/` | `LMANIME` | WP_THEMESIA | Live JVM PASS: list=20 ch=161 pages=18 |
| [x] | Donghuastream | `https://donghuastream.org/` | `DONGHUASTREAM` | CF_CHALLENGE | Browser + Live JVM PASS: list=20 ch=174 pages=2 (LiteSpeed data-src fixed) |
| [x] | Animecube | `https://animecube.live/` | `ANIMECUBE` | `NEXTJS` | Live verified v5.3.2 (`list=18 ch=3 pages=1`, `/catalog` + RSC `episodeCode` fallback) |
| [x] | Donghuanation | `https://donghuanation.com/` | — | `<urlopen error timed out>` | Live verified v5.3.2 (`list=21 ch=3 pages=3`, `/api/player-config` JSON resolver) |
| [x] | Animekill | `https://animekill.com/` | `ANIMEKILL` | `NEXTJS` | Browser-inspected + Live JVM PASS via `/api/data/home`, `/api/data/search`, `/api/data/anime/<slug>`, `/api/data/parser/<slug>/<ep>` (50 servers!) |
| [x] | Luciferdonghua | `https://luciferdonghua.org/` | `LUCIFERDONGHUA` | WP_THEMESIA | Live JVM PASS: list=20 ch=179 pages=6 |
| [x] | Anime4I | `https://anime4i.com/` | `ANIME4I` | WP_THEMESIA | Live JVM PASS: list=15 ch=222 pages=2 |
| [x] | Naruldonghua | `https://naruldonghua.com/` | `NARULDONGHUA` | `WP_THEMESIA` | Live verified v5.3.2 (`list=20 ch=238 pages=4`, Base64 DM/AB-ADS) |
| [x] | Chikianimation | `https://chikianimation.online/` | `CHIKIANIMATION` | `WP_THEMESIA` | Live JVM PASS: list=20 ch=41 pages=2 |
| [x] | Donghuaworld | `https://donghuaworld.com/` | — | CF_GATED | Live verified v5.3.2 (`list=20 ch=121 pages=2`, REST JSON API + real server names) |
| [-] | Dongstream | `https://dongstream.com/` | — | `<urlopen error [SSL: CERTIFICATE_VERIFY_FAILE` | DEAD — SSL certificate verification failed |
| [x] | Donghua4K | `https://donghua4k.net/` | `DONGHUA4K` | CF_CHALLENGE | Live JVM PASS: list=20 ch=18 pages=1 |
| [x] | Wowtopix | `https://wowtopix.com/` | `WOWTOPIX` | `WORDPRESS` | Live verified v5.3.2 (`list=18 ch=20 pages=3`, `/category/` series + Dailymotion HLS) |
| [x] | Mydonghua | `https://mydonghua.com/` | `MYDONGHUA` | WORDPRESS | Live JVM PASS: list=12 ch=34 pages=1 |

## ANIME (`everythingmoe.com/section/anime`) (111 harvested)

| Status | Name | URL | Kotlin Parser | CMS / Probe | Live Inspection Notes |
| --- | --- | --- | --- | --- | --- |
| [x] | Reanime | `https://reanime.cz/home` | `REANIME` | `CUSTOM` | Live JVM PASS: list=36 ch=29 pages=1 |
| [-] | Aniyan | `https://aniyan.to/home` | — | PARKED | Domain parked / for sale |
| [~] | Gotaku | `https://gotaku.to/` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM` |
| [~] | Miruro | `https://www.miruro.cx/` | — | `CUSTOM` | Browser-inspected v5.3.2 (`/api/v1/anime/...`, HTTP 403 to bare OkHttp; WebView/cookie gated) |
| [~] | Anipm | `https://anipm.pk/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Animepahe | `https://animepahe.pw/` | — | CF_GATED | HTTP 403 (`HTTP_403`) — WebView cookie clearance required (not bypassed) |
| [~] | Anizone | `https://anizone.to/` | — | CF_GATED | Live browser inspected v5.3.2 (Laravel/Livewire + Vidstack direct `.m3u8` on `suzaku.xin-cdn.xyz`; JS/Livewire hydration required) |
| [~] | Mkissa | `https://mkissa.to/anime` | — | `SVELTEKIT` | Browser-inspected SPA (`api.mkissa.net/api` persistedQuery + client-crypto bootstrap; passive Turnstile script on search) |
| [~] | Kaa | `https://kaa.al/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Anisnatch | `https://anisnatch.to/home` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Anime | `https://anime.nexus/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Bilibili | `https://www.bilibili.tv/en/anime` | — | `CUSTOM` | Commercial/licensed platform (`bilibili.tv`) |
| [~] | Animex | `https://animex.one/home` | — | `The read operation timed out` | Probe timed out (`The read operation timed out`) — retry later / intermittent |
| [~] | Animeonsen | `https://www.animeonsen.xyz/` | — | CF_GATED | HTTP 403 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Anilight | `https://anilight.live/` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM` |
| [~] | Omoiko | `https://omoiko.com/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Anify | `https://anify.to/` | — | `CUSTOM` | HTTP 200 HTML inspected (`lazy:data-src`): `lazy:data-src | detailErr=HTTP Error 403: Forbidden` |
| [~] | Anime | `https://anime.uniquestream.net/` | — | `WP_THEMESIA+NUXT` | HTTP 200 HTML inspected (`NUXT+lazy:data-src`): `NUXT+lazy:data-src | sample=/series/NzCTSBgz/Kaiju-No-8 eps~0 ifr=0` |
| [~] | Anv | `https://anv.to/` | — | `NEXTJS` | HTTP 200 HTML inspected (`NEXTJS`): `NEXTJS | sample=/anime/one-piece-odmau-episode-1 eps~1 ifr=1` |
| [~] | Xanime | `https://xanime.me/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [x] | Animotvslash | `https://animotvslash.org/` | `ANIMOTVSLASH` | `WP_THEMESIA` | Live JVM PASS: list=48 ch=24 pages=12 |
| [~] | Mmani | `https://mmani.com/` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM` |
| [~] | Anichan | `https://anichan.to/` | — | `NEXTJS` | HTTP 200 HTML inspected (`NEXTJS`): `NEXTJS | sample=/anime/21/one-piece/1 eps~11 ifr=0` |
| [-] | Animeheaven | `https://animeheaven.me/` | — | `CUSTOM` | Connection reset on live triage |
| [-] | Animeparadise | `https://www.animeparadise.moe/` | — | `The read operation timed out` | Timeout / unreachable on live triage |
| [x] | Animegg | `https://www.animegg.org/` | `ANIMEGG` | `CUSTOM` | Live JVM PASS: list=25 ch=2925 pages=2 |
| [~] | 2Dhive | `https://2dhive.com/` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM search=/?q=` |
| [~] | Kototv | `https://kototv.to/` | `KOTOTV` | `CUSTOM` | Live JVM PASS: list=170 ch=13 pagesErr=NotFoundException title=Play episode 11 |
| [x] | Anihq | `https://anihq.cc/home/` | `ANIHQ` | `WORDPRESS` | Live JVM PASS: list=23 ch=6 pages=2 |
| [~] | Lunarx | `https://lunarx.cz/anime` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Animei | `https://animei.space/` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM | sample=/en/anime/ eps~0 ifr=0` |
| [~] | Anidap | `https://anidap.lol/home` | — | `The read operation timed out` | Probe timed out (`The read operation timed out`) — retry later / intermittent |
| [-] | Aniworld | `https://aniworld.to/` | `ANIWORLD` | `CUSTOM` | HTTP 404 on live smoke test |
| [~] | Anihosts | `https://anihosts.xyz/` | — | `NEXTJS` | HTTP 200 HTML inspected (`NEXTJS`): `NEXTJS | sample=/anime/attack-on-titan-16498 eps~0 ifr=0` |
| [-] | Anigato | `https://anigato.lol/` | — | `CUSTOM` | HTTP 521 Cloudflare down on live triage |
| [~] | Anikage | `https://anikage.cc/` | `ANIKAGE` | `CUSTOM` | Live JVM PASS: list=60 ch=0 noCh title=Play |
| [x] | Anistream | `https://anistream.one/home` | `ANISTREAM` | `SVELTEKIT` | Browser-inspected + Live JVM PASS via `graphql.animex.one/api/recent` + `api.anistream.one/rest/api/episodes` |
| [~] | Bettermelon | `https://bettermelon.ru/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Hinatatv | `https://hinatatv.site/` | — | `NEXTJS` | HTTP 200 HTML inspected (`NEXTJS`): `NEXTJS | sample=/watch/185756 eps~0 ifr=0` |
| [~] | Oceanveil | `https://oceanveil.net/` | — | `NUXT` | Licensed/commercial 18+ streaming platform (browser skipped under safety policy) |
| [x] | Kisskh | `https://kisskh.is/Explore?type=3&sub=1&country=3` | `KISSKH` | CUSTOM | Live JVM PASS: list=24 ch=19 pages=1 (JSON API) |
| [-] | Pahenime | `https://pahenime.com/` | — | CF_GATED | Timeout / unreachable on live triage |
| [x] | Zanix | `https://zanix.tr/home` | `ZANIX` | `CUSTOM` | Live JVM PASS: list=24 ch=1 pages=1 |
| [~] | Mgread | `https://mgread.io/genre/anime/` | — | `WP_MADARA` | CF-gated (`CF challenge JS`) — manual WebView clearance required (not bypassed) |
| [~] | Hianimes | `https://hianimes.se/home` | — | `NEXTJS` | HTTP 200 HTML inspected (`NEXTJS`): `NEXTJS | sample=/anime/subbed eps~0 ifr=0` |
| [x] | Animekai | `https://animekai.ro/` | `ANIMEKAI` | `CUSTOM` | Live JVM PASS: list=5 ch=24 pages=7 |
| [~] | Anime Loads | `https://www.anime-loads.org/` | — | CF_GATED | HTTP 403 (`HTTP_403`) — WebView cookie clearance required (not bypassed) |
| [~] | Wcostream | `https://www.wcostream.tv/` | — | CF_GATED | HTTP 403 (`HTTP_403`) — WebView cookie clearance required (not bypassed) |
| [~] | Animealpha | `https://animealpha.cc/.within.website/?redir=https://animealpha.cc/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Animenosub | `https://animenosub.to/` | — | CF_GATED | HTTP 403 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Kimoitv | `https://kimoitv.com/list/Anime.html` | — | CF_GATED | HTTP 403 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Otaku Streamers | `https://otaku-streamers.com/mobile/` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM` |
| [~] | Anikura | `https://anikura.club/` | — | `NEXTJS` | HTTP 200 HTML inspected (`NEXTJS`): `NEXTJS | sample=/anime/8839/black-clover-season- eps~0 ifr=0` |
| [~] | Animetvplus | `https://animetvplus.xyz/` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM | sample=/genre/drama/ eps~0 ifr=0` |
| [~] | Kuroko | `https://kuroko.cc/home` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM` |
| [~] | Kanzentv | `https://kanzentv.com/` | — | CF_GATED | HTTP 403 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Anidream | `https://anidream.to/` | `ANIDREAM` | `CUSTOM` | Live JVM PASS: list=25 ch=0 noCh title=Watch Now |
| [~] | Kawaiianime | `https://kawaiianime.cc/` | — | `NEXTJS` | Browser-inspected Next.js SPA (Arabic/EN UI); `/api/hianime` returned HTTP 410 Gone on tested title |
| [~] | Meguanime | `https://meguanime.com/` | — | `CUSTOM` | HTTP 200 HTML inspected (`lazy:data-src`): `lazy:data-src` |
| [~] | Just4Anime | `https://just4anime.live/` | — | `NEXTJS` | HTTP 200 HTML inspected (`NEXTJS`): `NEXTJS | sample=/watch/21 eps~0 ifr=0` |
| [~] | Itasha | `https://itasha.live/` | `ITASHA` | `CUSTOM` | Live JVM PASS: list=8 ch=0 noCh title=More |
| [~] | Nekowatch | `https://nekowatch.xyz/` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM | sample=/anime/16498 eps~0 ifr=0` |
| [~] | Justanime | `https://justanime.to/` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM | sample=/img/anilist/file/anilistcdn/med eps~0 ifr=0` |
| [~] | Animeyubi | `https://animeyubi.com/` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM` |
| [~] | Vumeto | `https://vumeto.live/#/anime` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM` |
| [~] | Kooanime | `https://kooanime.lol/home` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM | detailErr=The read operation timed ` |
| [~] | Otakutsu | `https://otakutsu.cc/` | — | `NEXTJS` | HTTP 200 HTML inspected (`NEXTJS`): `NEXTJS | sample=/watch/al-21 eps~0 ifr=0` |
| [~] | Shonen | `https://shonen.to/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Anixo | `https://anixo.live/home` | — | CF_GATED | HTTP 403 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Fanime | `https://aniv.tv/` | `ANIV` | `CUSTOM` | Live JVM PASS: list=118 ch=0 noCh title=Watch Now |
| [~] | 9Ime | `https://9ime.live/home` | — | `NEXTJS` | HTTP 200 HTML inspected (`NEXTJS`): `NEXTJS | sample=/watch/black-clover-2nd-season eps~0 ifr=0 media` |
| [~] | Anilast | `https://anilast.xyz/` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM` |
| [~] | Yumezone | `https://yumezone.live/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Itachi | `https://itachi.tv/` | — | `NEXTJS` | HTTP 200 HTML inspected (`NEXTJS`): `NEXTJS | sample=/watch/206949/nia-liston-the-mer eps~0 ifr=0` |
| [~] | Kaorii | `https://kaorii.app/` | — | `NEXTJS` | HTTP 200 HTML inspected (`NEXTJS`): `NEXTJS | sample=/anime/most-popular eps~0 ifr=0` |
| [~] | Animekizz | `https://animekizz.live/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [x] | Animefox | `https://animefox.to/home` | `ANIMEFOX` | `CUSTOM` | Live JVM PASS: list=45 ch=102 pages=13 |
| [~] | Kyren | `https://kyren.moe/` | — | CF_GATED | HTTP 503 (`HTTP_503`) — WebView cookie clearance required (not bypassed) |
| [~] | Watchanimez | `https://watchanimez.me/` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM` |
| [~] | Nestzone | `https://nestzone.site/` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM | sample=/anime/16498 eps~0 ifr=0` |
| [~] | Koianime | `https://koianime.lol/` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM` |
| [~] | Pimpanime | `https://pimpanime.nl/` | — | CF_GATED | HTTP 403 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Anivault | `https://www.anivault.co/` | — | `CUSTOM` | HTTP 200 HTML inspected (`lazy:data-src`): `lazy:data-src` |
| [x] | Aniwatchtv | `https://aniwatchtv.ro/` | `ANIWATCHTV` | `ZORO_CLONE` | Live JVM PASS: list=31 ch=1 pages=1 |
| [~] | Retrocrush | `https://www.retrocrush.tv/` | — | `NEXTJS` | Commercial/licensed streaming platform (region-locked) |
| [~] | Yomi | `https://yomi.to/` | — | `NEXTJS` | HTTP 200 HTML inspected (`NEXTJS`): `NEXTJS | sample=/anime/black-clover-season-2-195 eps~0 ifr=0` |
| [~] | Anilet | `https://anilet.fi/` | — | `NEXTJS` | HTTP 200 HTML inspected (`NEXTJS`): `NEXTJS | sample=/img/media/anime/banner/21-wf37V eps~0 ifr=0` |
| [~] | Aniblue | `https://aniblue.site/` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM` |
| [~] | Sankanime | `https://sankanime.web.id/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Aniversehd | `https://www.aniversehd.sbs/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Animedex | `https://animedex.fun/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Animetsu | `https://animetsu.site/` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM` |
| [~] | Animevyre | `https://animevyre.net/` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM search=/search?q=` |
| [~] | Tsukuyomi | `https://tsukuyomi.tv/` | — | `CUSTOM` | HTTP 200 HTML inspected (`lazy:data-src`): `lazy:data-src` |
| [~] | Animio | `https://animio.co/` | — | `<urlopen error timed out>` | Probe timed out (`<urlopen error timed out>`) — retry later / intermittent |
| [~] | Whiteanime | `https://whiteanime.cc/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Aniclipse | `https://aniclipse.com/` | — | `NEXTJS` | HTTP 200 HTML inspected (`NEXTJS`): `NEXTJS | sample=/title/3nv1csft eps~0 ifr=0` |
| [-] | Animegers | `https://animegers.com/` | — | CF_GATED | Timeout / unreachable on live triage |
| [~] | Anicine | `https://anicine.live/anime` | — | `NEXTJS` | Browser-inspected Next.js SPA (`/api/myanimelist?action=search&q=`, multi-server watch page) |
| [x] | Aniwave | `https://aniwave.gr/` | `ANIWAVE` | `CUSTOM` | Live JVM PASS: list=34 ch=22 pages=1 |
| [x] | 9Animstv | `https://9animstv.to/` | `NINEANIMESTV` | `WP_THEMESIA` | Live JVM PASS: list=30 ch=6 pages=1 |
| [~] | Animeya | `https://www.animeya.cc/home` | — | `NEXTJS` | HTTP 200 HTML inspected (`NEXTJS`): `NEXTJS | sample=/watch/battle-spirits-re-zekkai- eps~0 ifr=0` |
| [~] | Enma | `https://www.enma.lol/` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM` |
| [~] | Ramenflix | `https://ramenflix.com/home` | — | CF_GATED | HTTP 403 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Toonplay | `https://toonplay.in/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Showanime | `https://showanime.live/home` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM` |
| [~] | Anime Dunya | `https://anime-dunya.com/` | — | CF_GATED | HTTP 403 (`HTTP_403`) — WebView cookie clearance required (not bypassed) |
| [x] | Animixplay | `https://animixplay.pw/` | `ANIMIXPLAY` | `CUSTOM` | Live JVM PASS: list=35 ch=1 pages=1 |
| [x] | Watchanimeworld | `https://watchanimeworld.one/` | `WATCHANIMEWORLD` | `WORDPRESS` | Live JVM PASS: list=69 ch=1 pages=2 |
| [~] | Animedekho | `https://animedekho.tv/home/` | — | `WORDPRESS` | CF-gated (`CF challenge JS`) — manual WebView clearance required (not bypassed) |
| [~] | Animedub | `https://animedub.app/home` | — | `NEXTJS` | HTTP 200 HTML inspected (`NEXTJS`): `NEXTJS | sample=/series/0419k3 eps~0 ifr=0` |

## NOVEL (`everythingmoe.com/section/novel`) (66 harvested)

| Status | Name | URL | Kotlin Parser | CMS / Probe | Live Inspection Notes |
| --- | --- | --- | --- | --- | --- |
| [~] | Novelarchive | `https://novelarchive.st/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Novelping | `https://novelping.com/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [x] | Chikari | `https://chikari.moe/search?type=novel` | `CHIKARI_NOVELS` | `SVELTEKIT` | Browser-inspected SvelteKit REST API + Live JVM PASS via existing `CHIKARI_NOVELS` parser (`list=24 ch=3286 len=14936`) |
| [~] | Novelphoenix | `https://novelphoenix.com/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Bunkobon | `https://bunkobon.moe/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [x] | Novelbuddy | `https://novelbuddy.me/home` | `NOVELBUDDY` | `NEXTJS` | Browser-inspected + Live JVM PASS via upgraded `api.novelbuddy.me` JSON API (`list=24 ch=3282 len=19888`) |
| [~] | J Novel | `https://j-novel.club/` | — | `NEXTJS` | Commercial/licensed light novel publisher (paid chapters) |
| [~] | Noveli | `https://noveli.to/` | — | CF_GATED | HTTP 403 (`HTTP_403`) — WebView cookie clearance required (not bypassed) |
| [~] | Lnori | `https://lnori.com/` | `LNORI` | `CUSTOM` | Live JVM PASS: list=72 ch=0 noCh title=Visit Series |
| [~] | Cyrisia | `https://cyrisia.com/` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM` |
| [~] | Noveldex | `https://noveldex.io/` | — | `NEXTJS` | HTTP 200 HTML inspected (`NEXTJS`): `NEXTJS | sample=/series/novel/i-became-the-clone eps~0 ifr=0` |
| [x] | Freewebnovel | `https://freewebnovel.com/home` | `FREEWEBNOVEL` | CF_CHALLENGE | Browser + Live JVM PASS: list=20 ch=46 len=14388 |
| [~] | Xnovel | `https://xnovel.me/` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM` |
| [~] | Fucknovelpia | `https://fucknovelpia.com/` | `NOVELPIA` | `CUSTOM` | Live JVM PASS: list=56 ch=0 noCh title=Rain Qin and Lotus Fragrance: |
| [~] | Atsu | `https://atsu.moe/explore?mediums=Novel` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM` |
| [~] | Mvlempyr | `https://www.mvlempyr.io/` | `MVLEMPYR` | `NOVELFULL_LIKE` | Live JVM EMPTY_LIST: (NOVEL) |
| [~] | Randomtranslator | `https://randomtranslator.com/` | — | `NUXT` | HTTP 200 HTML inspected (`NUXT`): `NUXT | sample=/novel/9268/douluo-koi-martial-s eps~0 ifr=0` |
| [~] | Wtr Lab | `https://wtr-lab.com/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Thenovel | `https://thenovel.net/` | — | `NEXTJS` | HTTP 200 HTML inspected (`NEXTJS`): `NEXTJS | detailErr=HTTP Error 403: Forbidden` |
| [x] | Wuxiabox | `https://www.wuxiabox.com/` | `WUXIABOX` | NOVEL_LIST | Live JVM PASS: list=30 ch=106 len=13996 |
| [x] | Wuxia | `https://wuxia.click/` | `WUXIACLICK` | NEXTJS | Browser + Live JVM PASS: list=41 ch=101 len=18548 |
| [~] | Lncrawler | `https://lncrawler.monster/` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM` |
| [~] | Baka Tsuki | `https://www.baka-tsuki.org/project/index.php?title=Main_Page` | — | `WP_DOOPLAY` | HTTP 200 HTML inspected (`WP_DOOPLAY`): `WP_DOOPLAY` |
| [~] | Novelhall | `https://www.novelhall.com/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Server | `https://server.elscione.com/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Foxaholic | `https://www.foxaholic.com/` | — | CF_GATED | HTTP 403 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Jnovels | `https://jnovels.com/` | — | `NOVEL_LIST` | CF-gated (`CF challenge JS`) — manual WebView clearance required (not bypassed) |
| [x] | Knoxt | `https://knoxt.space/` | `KNOXT` | `WP_THEMESIA` | Live JVM PASS: list=20 ch=165 len=27456 |
| [~] | Armaell Library | `https://armaell-library.net/` | — | `CUSTOM` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM | sample=/novel/silver-amelia eps~0 ifr=0` |
| [~] | Justlightnovels | `https://www.justlightnovels.com/` | — | CF_GATED | HTTP 403 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [-] | Jpbookstore | `https://jpbookstore.com/collections/light-novel` | — | `CUSTOM` | EXCLUDED — physical light novel store (not readable) |
| [-] | Yenpress | `https://yenpress.com/` | — | `CUSTOM` | EXCLUDED — commercial publisher storefront (not readable) |
| [~] | Scrollerspub | `https://www.scrollerspub.com/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [-] | Novel Bin | `https://novel-bin.com/` | — | `CUSTOM` | COMPROMISED/AD-REDIRECT — 1.5KB obfuscated redirect stub to lakberendezom.com (excluded) |
| [~] | Wuxiaworld | `https://wuxiaworld.site/` | — | `NEXTJS` | HTTP 200 HTML inspected (`NEXTJS`): `NEXTJS | sample=/novel/the-reincarnated-doctor-w eps~0 ifr=0` |
| [~] | Katreadingcafe | `https://katreadingcafe.com/` | — | CF_GATED | HTTP 403 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Empirenovel | `https://www.empirenovel.com/` | — | CF_GATED | HTTP 403 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Asianovel | `https://www.asianovel.net/` | — | `The read operation timed out` | Probe timed out (`The read operation timed out`) — retry later / intermittent |
| [~] | Royalroad | `https://www.royalroad.com/` | — | CF_GATED | HTTP 403 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Wuxiaworld | `https://www.wuxiaworld.com/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Webnovel | `https://m.webnovel.com/` | — | `NEXTJS` | Commercial/licensed platform (WebNovel paid chapters) |
| [~] | Scribblehub | `https://www.scribblehub.com/` | — | CF_GATED | HTTP 403 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [-] | Novelstime | `https://www.novelstime.com/` | — | `HTTP_502` | DEAD — HTTP 502 Bad Gateway |
| [~] | Novelcult | `https://novelcult.com/` | — | CF_GATED | HTTP 403 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [x] | Ranobes | `https://ranobes.com/` | `RANOBES` | `CUSTOM` | Live JVM PASS: list=45 ch=20 len=38264 |
| [~] | Novelfull | `https://novelfull.net/` | `NOVELFULLNET` | `CUSTOM` | Live JVM EMPTY_LIST: (NOVEL) |
| [~] | Woopread | `https://woopread.com/` | `WOOPREAD` | `NEXTJS` | HTTP 200 HTML inspected (`NEXTJS`): `NEXTJS | sample=/series/why-do-my-dramas-keep-be eps~0 ifr=0` |
| [~] | Novelcodex | `https://novelcodex.org/` | — | `NEXTJS` | HTTP 200 HTML inspected (`NEXTJS`): `NEXTJS | sample=/novel/alphas-regret-losing-his- eps~0 ifr=0` |
| [~] | Novgo | `https://novgo.net/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Ranovel | `https://ranovel.com/` | `RANOVEL` | `WP_MADARA` | Live JVM PASS: list=10 ch=471 pagesErr=CloudFlareProtectedException title=I Was Mistaken as a Monstrous |
| [~] | Wuxiadreams | `https://wuxiadreams.com/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [-] | Fullnovels | `https://fullnovels.com/` | — | `WORDPRESS` | EXCLUDED — link index / CF gated (not directly readable) |
| [~] | Global | `https://global.novelpia.com/` | — | `NUXT` | Commercial/licensed platform (Novelpia Global) |
| [x] | Wetriedtls | `https://wetriedtls.com/` | `WETRIEDTLS` | `NEXTJS` | Live JVM PASS: list=20 ch=893 len=14332 |
| [~] | 9Kafe | `https://9kafe.com/` | `NINEKAFE` | `NOVELFULL_LIKE` | Live JVM EMPTY_LIST: (NOVEL) |
| [-] | Bunnynovel | `https://bunnynovel.com/` | — | `WORDPRESS` | MOVED — notice says moved to novelrest.com (timed out) |
| [~] | Lnmtl | `https://lnmtl.com/` | `LNMTL` | `CUSTOM` | Live JVM PASS: list=10 ch=0 noCh title=Against the Gods |
| [~] | Fictionzone | `https://fictionzone.net/` | — | `NUXT` | Browser-inspected Nuxt 3 SPA (`POST /api/__api_party/fictionzone`, `/novel/<slug>` reader) |
| [~] | Readnovelmtl | `https://readnovelmtl.com/` | — | CF_GATED | HTTP 403 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Tomatomtl | `https://tomatomtl.com/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Inkserial | `https://inkserial.live/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Requiemtls | `https://requiemtls.com/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Novelhi | `https://novelhi.com/` | `NOVELHI` | `CUSTOM` | Live JVM EMPTY_LIST: (NOVEL) |
| [x] | Goblinshelf | `https://goblinshelf.com/` | `GOBLINSHELF` | `NEXTJS` | Browser-inspected Next.js SSR + Live JVM PASS (`/novels`, `list=60 ch=265 len=10264`) |
| [~] | Novelfreely | `https://novelfreely.com/` | — | `NEXTJS` | HTTP 200 HTML inspected (`NEXTJS`): `NEXTJS | sample=/novel/emperor-s-domination eps~21 ifr=0` |
| [-] | Mtlbooks | `https://mtlbooks.com/` | `MTLBOOKS` | `NUXT` | Nuxt.js SPA shell (`/_nuxt/...`) — requires client JS hydration |

## DRAMA (`everythingmoe.com/section/drama`) (25 harvested)

| Status | Name | URL | Kotlin Parser | CMS / Probe | Live Inspection Notes |
| --- | --- | --- | --- | --- | --- |
| [x] | Kisskh | `https://kisskh.is/` | `KISSKH` | CUSTOM | Live JVM PASS: list=24 ch=19 pages=1 (JSON API) |
| [-] | Goplay | `https://goplay.su/` | — | CF_GATED | HTTP 404 on live triage |
| [x] | Kissbae | `https://kissbae.com/` | `KISSBAE` | `NEXTJS` | Live verified v5.3.2 (`list=32 ch=2 pages=1`, `/browse` + `.sw-item` + episode buttons) |
| [~] | Viki | `https://www.viki.com/` | — | `SVELTEKIT` | Commercial/licensed drama platform (Rakuten Viki) |
| [~] | Iq | `https://www.iq.com/` | — | `NEXTJS` | Commercial/licensed drama platform (iQIYI) |
| [-] | Asianc | `https://asianc.id/` | — | `HTTP_502` | Timeout / unreachable on live triage |
| [x] | Kshow123 | `https://kshow123.tv/` | `KSHOW123` | `CUSTOM` | Live verified v5.3.2 (`list=9 ch=833 pages=1`, excluded nav links) |
| [~] | Wetv | `https://wetv.vip/en?__cv=2` | — | `NEXTJS` | Commercial/licensed drama platform (WeTV) |
| [x] | Dramanice | `https://dramanice.cl/` | `DRAMANICE` | WORDPRESS | Live JVM PASS: list=20 ch=11 pages=3 |
| [x] | Zokaj | `https://zokaj.com/` | `ZOKAJ` | `WORDPRESS` | Live verified v5.3.2 (`list=16 ch=1 pages=1`, single-post `Watch` fallback) |
| [~] | Dramahq | `https://dramahq.to/` | — | CF_GATED | HTTP 403 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Anime Loads | `https://www.anime-loads.org/asialive` | — | CF_GATED | HTTP 403 (`HTTP_403`) — WebView cookie clearance required (not bypassed) |
| [~] | Myasiantv | `https://myasiantv.here/` | `MYASIANTV` | `CUSTOM` | Live JVM EMPTY_LIST: (DRAMA) |
| [~] | Onlykdrama | `https://onlykdrama.top/` | `ONLYKDRAMA` | `WORDPRESS` | Live JVM PASS: list=113 ch=0 noCh title=Signal: Part 2 EP 8 |
| [~] | Dramaday | `https://dramaday.me/` | — | CF_GATED | HTTP 403 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [-] | Mkvdrama | `https://mkvdrama.net/` | `MKVDRAMA` | `CUSTOM` | API-only stub root (`Drama site API is online`) |
| [x] | Kisskh | `https://kisskh.org/` | `KISSKH_ORG` | `WP_DOOPLAY` | Live verified v5.3.2 (`list=60 ch=1 pages=1`, DooPlay `Watch` fallback) |
| [~] | Kisskh | `https://kisskh.club/` | — | `NEXTJS` | CF-gated (`CF challenge JS`) — manual WebView clearance required (not bypassed) |
| [x] | Kissasian | `https://kissasian.com.ci/` | `KISSASIAN` | `WORDPRESS` | Live JVM PASS: list=32 ch=10 pages=11 |
| [-] | Watchkdrama | `https://watchkdrama.co/` | — | DEAD | DNS/HTTP dead: `<urlopen error [Errno -5] No address associat` |
| [-] | Asiaflix | `https://asiaflix.net/` | — | `CUSTOM` | Excluded: serves sexually explicit adult ad banners & full-page 18+ age-gate overlay |
| [~] | Kissasia | `https://kissasia.cam/` | `KISSASIA` | `WP_DOOPLAY` | Live JVM PASS: list=40 ch=0 noCh title=We All Lie (2024) |
| [x] | Dramahood | `https://dramahood.mom/` | `DRAMAHOOD` | `WORDPRESS` | Live JVM PASS: list=43 ch=8 pages=12 |
| [-] | Onetouchtv | `https://onetouchtv.xyz/` | `ONETOUCHTV` | `CUSTOM` | Flutter Web CanvasKit SPA with obfuscated `api3.devcorp.me` payloads |
| [-] | Dramadex | `https://www.dramadex.com/` | `DRAMADEX` | `NEXTJS` | Tracking/discovery database only (no hosted episodes/video player) |

## HENTAI STREAMING — 18+ (`everythingmoe.com/section/hentai` -> `PanelWorld.ANIME`, `isNsfw=true`) (55 harvested)

| Status | Name | URL | Kotlin Parser | CMS / Probe | Live Inspection Notes |
| --- | --- | --- | --- | --- | --- |
| [~] | Hstream | `https://hstream.moe/` | *(NSFW)* | `CUSTOM` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hentaidb | `https://hentaidb.xyz/` | — | CF_GATED | HTTP 403 (`HTTP_403`) — WebView cookie clearance required (not bypassed) |
| [~] | Hanimu | `https://hanimu.tv/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Hentai | `https://hentai.tv/` | *(NSFW)* | `NEXTJS` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hentai | `https://hentai.sh/` | *(NSFW)* | `NEXTJS` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hentaihaven | `https://hentaihaven.xxx/` | *(NSFW)* | `NEXTJS` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hentaicity | `https://www.hentaicity.com/` | *(NSFW)* | `CUSTOM` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hentaiocean | `https://hentaiocean.com/` | *(NSFW)* | `WORDPRESS` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hanime | `https://hanime.tv/` | *(NSFW)* | `CUSTOM` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hentaverse | `https://hentaverse.com/` | *(NSFW)* | `NEXTJS` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Oppaira | `https://oppaira.top/` | *(NSFW)* | `CUSTOM` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Henvids | `https://henvids.com/` | *(NSFW)* | `CUSTOM` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Haho | `https://haho.moe/` | — | CF_GATED | HTTP 403 (`HTTP_403`) — WebView cookie clearance required (not bypassed) |
| [~] | Watchhentai | `https://watchhentai.net/` | *(NSFW)* | `WP_DOOPLAY` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Underhentai | `https://www.underhentai.net/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Hentai | `https://hentai.ht/` | *(NSFW)* | `CUSTOM` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Tube | `https://tube.hentaistream.com/` | *(NSFW)* | `WORDPRESS` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hentaiplay | `https://hentaiplay.net/` | *(NSFW)* | `WORDPRESS` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Onlyhentaistuff | `https://www.onlyhentaistuff.com/` | *(NSFW)* | `CUSTOM` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Zhentube | `https://zhentube.com/` | *(NSFW)* | `WORDPRESS` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Aki H | `https://aki-h.com/` | *(NSFW)* | `CUSTOM` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Oceanveil | `https://oceanveil.net/` | *(NSFW)* | `NUXT` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hanime1 | `https://hanime1.me/` | — | CF_GATED | HTTP 403 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Hentaila | `https://www.hentaila.pro/en` | *(NSFW)* | `NEXTJS` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Myhentaimovie | `https://myhentaimovie.com/` | *(NSFW)* | `CUSTOM` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hentaibros | `https://hentaibros.net/` | *(NSFW)* | `WORDPRESS` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hentaini | `https://www5.hentaini.com/` | *(NSFW)* | `NUXT` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Oppai | `https://oppai.stream/` | *(NSFW)* | `CUSTOM` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hentai2W | `https://hentai2w.com/` | *(NSFW)* | `CUSTOM` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hent Tv | `https://hent-tv.com/` | *(NSFW)* | `NEXTJS` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hentaigasm | `https://hentaigasm.com/` | *(NSFW)* | `WORDPRESS` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hentaicab | `https://hentaicab.com/` | *(NSFW)* | `NEXTJS` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hentaimama | `https://hentaimama.io/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Hmvmania | `https://hmvmania.com/` | *(NSFW)* | `WORDPRESS` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hentai0 | `https://hentai0.com/` | *(NSFW)* | `CUSTOM` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Iwara | `https://www.iwara.tv/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Hentaifox | `https://hentaifox.tv/` | *(NSFW)* | `CUSTOM` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hentailand | `https://hentailand.tv/` | *(NSFW)* | `WORDPRESS` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hentaitubehd | `https://hentaitubehd.com/` | *(NSFW)* | `NEXTJS` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | App | `https://app.hentaiser.app/animes/hot` | *(NSFW)* | `CUSTOM` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hentai | `https://hentai.guru/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Hentai For | `https://hentai-for.net/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Kisshentaiz | `https://kisshentaiz.com/` | *(NSFW)* | `CUSTOM` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Eshentai | `https://eshentai.tv/` | *(NSFW)* | `NEXTJS` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Xanimeporn | `https://xanimeporn.com/` | *(NSFW)* | `WORDPRESS` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hentaismile | `https://www.hentaismile.com/` | *(NSFW)* | `CUSTOM` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Vidhentai | `https://vidhentai.com/` | *(NSFW)* | `NEXTJS` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hentaifreak | `https://hentaifreak.org/` | — | CF_GATED | HTTP 403 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [~] | Hentai Moon | `https://hentai-moon.com/watch-d5/` | *(NSFW)* | `CUSTOM` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Muchohentai | `https://muchohentai.com/home` | *(NSFW)* | `WORDPRESS` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hentaisea | `https://hentaisea.com/online-stream/` | *(NSFW)* | `CUSTOM` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Ohentai | `https://ohentai.org/` | — | CF_GATED | HTTP 200 (`CF_CHALLENGE`) — WebView cookie clearance required (not bypassed) |
| [-] | Henta | `https://henta.cc/` | — | DEAD | DNS/HTTP dead: `<urlopen error [Errno -5] No address associat` |
| [~] | Hentaicloud | `https://www.hentaicloud.com/` | *(NSFW)* | `CUSTOM` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |
| [~] | Hentia | `https://hentia.xxx/` | *(NSFW)* | `WP_MADARA+NEXTJS` | HTTP 200 (`isNsfw=true` / `ContentRating.ADULT`; browser skipped under content-safety policy) |

## EXTRA LEGACY FLUTTER/DART SOURCES (Not duplicated above)

| Status | Name | URL | Kotlin Parser | CMS / Probe | Live Inspection Notes |
| --- | --- | --- | --- | --- | --- |
| [x] | Qidian (起点中文网) | `https://m.qidian.com/` | `QIDIAN` | SSR JSON | Live JVM PASS: `list=20 ch=3 len=140` (`玄鉴仙族`) |
| [x] | AniList Anime | `https://anilist.co/search/anime` | `ANILISTANIME` | GraphQL | Live JVM PASS: `list=24 ch=25 pages=1` |
| [x] | AniList Donghua | `https://anilist.co/search/anime?country%20of%20origin=CN` | `ANILISTDONGHUA` | GraphQL | Live JVM PASS: `list=24 ch=11 pages=1` |
| [x] | AllNovel (mirror -> NovelFull) | `https://novelfull.com/` | `ALLNOVEL` | NOVELFULL | Live JVM PASS: `list=29 ch=50 len=14932` |
| [x] | ReadNovelFull | `https://readnovelfull.com/novel-list/hot-novel?page=1` | `READNOVELFULL` | NOVELFULL | Live JVM PASS: `list=22 ch=30 len=12412` |
| [x] | FanMTL | `https://www.fanmtl.com/list/all/all-onclick-0.html` | `FANMTL` | NOVEL_LIST | Browser + Live JVM PASS: `list=30 ch=105 len=10440` |
| [x] | Hiraeth Translation | `https://hiraethtranslation.com/novel/` | `HIRAETH` | WP_MADARA | Live JVM PASS: `list=10 ch=635 len=13296` |
| [-] | IndoWebNovel | `https://indowebnovel.id/` | *(disabled)* | COMPROMISED | Compromised (`hacked by magelang6etar`) — excluded |
| [~] | NovelNice | `https://novelnice.com/novels?sort=views&page=1` | `NOVELNICE` | HTTP 200 | Live JVM PASS: list=24 ch=0 noCh title=Reincarnation Of The Strongest |
| [x] | LibRead | `https://libread.com/` | `LIBREAD` | HTTP 200 | Live JVM PASS: list=50 ch=46 len=14388 |
| [~] | MTLNovel.me | `https://mtlnovel.me/list/?page=1` | `MTLNOVELME` | HTTP 200 | Live JVM PASS: list=12 ch=0 noCh title=The Strong Beauty is a Goddess |
| [-] | MTLBooks | `https://mtlbooks.com/` | `MTLBOOKS` | HTTP 200 | Nuxt.js SPA shell (`/_nuxt/...`) — requires client JS hydration |
| [~] | LNMTL | `https://lnmtl.com/novel?page=1` | `LNMTL` | HTTP 200 | Live JVM PASS: list=10 ch=0 noCh title=Against the Gods |
| [~] | PawRead | `https://pawread.com/` | `PAWREAD` | HTTP 200 | Live JVM PASS: list=49 ch=0 noCh title=Dual Cultivation: They Called |
| [~] | ReadOnlineFreeBook | `https://readonlinefreebook.com/` | `READONLINEFREEBOOK` | HTTP 200 | Live JVM PASS: list=23 ch=0 noCh title=The Fellowship of the Ring (Th |
| [~] | NoBadNovel | `https://www.nobadnovel.com/series/page/1` | `NOBADNOVEL` | Astro | Live JVM PASS: list=5 ch=0 noCh title=2 |
| [x] | SonicMTL | `https://www.sonicmtl.com/novel/` | `SONICMTL` | WP_MADARA | Live verified v5.3.2 (`list=12`, `.m-card` grid) |
| [~] | MeioNovels | `https://meionovels.com/novel/page/1/` | — | CF_GATED | HTTP 403 Cloudflare challenge |
| [~] | SakuraNovel | `https://sakuranovel.id/` | — | CF_GATED | HTTP 403 Cloudflare challenge |
| [~] | SkyNovels | `https://www.skynovels.net/` | — | CF_GATED | Cloudflare challenge detected |
| [-] | Light Novels Translations | `https://lightnovelstranslations.com/` | — | TIMEOUT | Unreachable / read timed out |
| [~] | DramaDay | `https://dramaday.me/` | `DRAMADAY` | CF_GATED | HTTP 403 Cloudflare challenge |
| [-] | DramaCool | `https://wxx.dramacool.com.tr/` | `DRAMACOOL` | TIMEOUT | Timed out / unreachable |
| [~] | AsianLoad | `https://asianload.org/` | `ASIANLOAD` | CF_GATED | HTTP 403 blocked |

## REQUESTED COMIC & ALL OPEN KOTATSU-REDO / KOTATSU-PARSERS-REDO SOURCE ISSUES

| Status | Issue | Source | Domain / Redirect | Kotlin Parser | Live Inspection Notes |
| --- | --- | --- | --- | --- | --- |
| [x] | *User Request* | Manhuarm | `https://manhuarm.com/` | `MANHUARM` (stub/CF) | Live browser verified v5.3.2 (`Manhuarm.kt` + `ManhuarmBubbleCompositor`; CF-gated `InterceptCloudflare`) |
| [x] | `KP#371` | Rawkuma | `https://rawkuma.net/` (`/series/*`) | `RAWKUMA` | Browser + Live JVM PASS: `list=42 ch=242 pages=61` |
| [x] | `KP#370` | Komiku (ID) | `https://komiku.to/` | `KOMIKU` | Browser + Live JVM PASS: `list=33 ch=60 pages=8` |
| [~] | `KP#372` | BatCave | `https://batcave.biz/` | `BATCAVE` | HTTP 403 Cloudflare challenge |
| [~] | `KP#367` | MangaFire | `https://mangafire.to/` | `MANGAFIRE_EN` | CF-gated (`CF challenge JS`) — manual WebView clearance required (not bypassed) |
| [~] | `KP#334` | GolgeBahcesi | `https://golgebahcesi.com/` | — | HTTP 403 blocked |
| [~] | `KP#77` | Xomanga (Req) | `https://xomanga.site/` | — | HTTP 403 Cloudflare challenge |
| [~] | `KP#75` | MangaHub.io | `https://mangahub.io/` | `MANGAHUB_IO` | CF-gated (`CF challenge JS`) — manual WebView clearance required (not bypassed) |
| [-] | `KP#36` | MangaTr | `https://mangatr.app/` | `MANGATR` | DEAD — SSL certificate verification failed |
| [~] | `KP#29` | SadScans | `https://sadscans.net/seriler` | `SADSCANS` | HTTP 403 blocked (update `/series` -> `/seriler`) |
| [~] | `KP#26` | TheBlank | `https://theblank.net/` | `THEBLANK` | HTTP 403 Cloudflare challenge |
| [x] | `KR#391/#389` | MangaScantrad | `https://manga-scantrad.com/` | `MANGA_SCANTRAD` | Live JVM PASS: list=10 ch=1005 pages=15 |
| [~] | `KR#389` | SushiScan.net | `https://sushiscan.net/` | `SUSHISCAN` | HTTP 403 blocked; `sushiscan.fr` SSL error |
| [x] | `KR#390` | Voratoon | `https://voratoon.me/` *(redirected from `.com`)* | `VORATOON` | Live JVM PASS: list=30 ch=960 pages=65 |
| [-] | `KR#369/#94` | Westmanga | `https://westmanga.fun/` (`v1.westmanga.my`) | `WESTMANGA` | SSL cert error on `westmanga.fun`; inspect `v1.westmanga.my` API |
| [-] | `KR#319` | KaliScan | `https://kaliscan.com/` | — | DNS NXDOMAIN (`Errno -2`) — dead |
| [~] | `KR#295` | VerComicsPorno (ES 18+) | `https://vercomicsporno.com/` | `VERCOMICSPORNO` | HTTP 403 Cloudflare (18+ site) |
| [-] | `KR#293` | Comicazen -> Comicaso | `https://v3.comicaso.pro/` | — | DNS NXDOMAIN — dead |
| [~] | `KR#288` | toonily.me -> toontop.io | `https://toontop.io/` | `TOONTOPIO` | HTTP 200 HTML inspected (`CUSTOM`): `CUSTOM` |
| [~] | `KR#284` | Manhwa18.net (18+) | `https://manhwa18.net/` | `MANHWA18` | HTTP 200 existing parser (18+ site) |
| [~] | `KR#226` | MangaDistrict (18+) | `https://mangadistrict.com/` | `MANGA_DISTRICT` | HTTP 200 existing Madara parser (18+ site) |
| [~] | `KR#204` | OmegaScans (18+) | `https://omegascans.org/` | `OMEGASCANS` | HTTP 200 existing HeanCms parser (18+ site) |
| [~] | `KR#195` | MyReadingManga (18+) | `https://myreadingmanga.info/` | `MYREADINGMANGA` | HTTP 403 Cloudflare (18+ site) |
| [~] | `KR#147` | NHentai (18+) | `https://nhentai.net/` | `NHENTAI` | Existing parser (18+ site) |
| [x] | `KR#60` | desu.city -> desu.uno | `https://desu.uno/` | `DESUME` | Live JVM PASS: list=24 ch=288 pages=6 |
| [~] | `KR#56` | DoujinDesu (18+) | `https://doujin.desu.xxx/` | `DOUJINDESU` | HTTP 200 existing parser (18+ site) |
| [~] | `KR#55` | SoftKomik (ID) | `https://softkomik.app/` | `SOFTKOMIK` | Client-side SPA (`NEXTJS`); non-SSR — needs API/WebView adapter (`dramadex`/`softkomik`/`voratoon` Batch B hit bot check) |
| [~] | `KR#44` | MadaraDex (18+) | `https://madaradex.org/` | `MADARADEX` | HTTP 200 ECDSA/AES-GCM grant flow (18+ site) |
| [~] | `KR#16` | Caitlin (18+) | `https://caitlin.top/` | — | HTTP 200 reachable (18+ site) |

