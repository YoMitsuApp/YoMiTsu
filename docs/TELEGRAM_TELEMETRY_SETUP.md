# Private Admin-Only Telegram Telemetry Setup Guide

YoMiTsu **never embeds raw Telegram bot tokens or private chat IDs** inside client binaries (`APK`, desktop installers, or `IPA`). Instead, clients send strictly anonymous installation & heartbeat counts to your serverless Cloudflare Worker relay (`cloudflare-worker/telemetry-relay.js`), which forwards alerts exclusively to your private admin-only Telegram channel.

## 1. Create Your Private Telegram Channel & Bot
1. Create a bot via `@BotFather` and copy `TELEGRAM_BOT_TOKEN`.
2. Create a **Private** Telegram channel (admin-only) and add your bot as an administrator with permission to post messages.
3. Send one test message in the channel, fetch `https://api.telegram.org/bot<TOKEN>/getUpdates`, and copy the negative channel ID (`-100...`) as `TELEGRAM_PRIVATE_CHAT_ID`.

## 2. Deploy the Cloudflare Worker Relay
```bash
cd cloudflare-worker
npx wrangler login
npx wrangler kv namespace create YOMITSU_STATS
# Paste the returned KV namespace ID into wrangler.toml

npx wrangler secret put TELEGRAM_BOT_TOKEN
npx wrangler secret put TELEGRAM_PRIVATE_CHAT_ID
npx wrangler secret put REPORT_SECRET    # generate a strong random bearer token

npx wrangler deploy
```

Note your deployed Worker URL (for example: `https://yomitsu-telemetry-relay.<subdomain>.workers.dev`).

## 3. Configure Client Build & Backup Cron Secrets
- **GitHub Actions Repository Secrets (`YoMitsuApp/YoMiTsu`):**
  - `TELEMETRY_RELAY_URL`: Your deployed Worker URL (injected at build time into `BuildConfig.TELEMETRY_RELAY_URL`; unset builds safely become a no-op).
  - `TELEMETRY_REPORT_SECRET`: Matches `REPORT_SECRET` for the backup 12-hour workflow `.github/workflows/telegram-analytics-report.yml`.
- **Local Android builds (`local.properties`):**
  ```properties
  telemetry_relay_url=https://yomitsu-telemetry-relay.<subdomain>.workers.dev
  ```
- **Desktop builds:** Set environment variable `TELEMETRY_RELAY_URL`.
- **iOS builds:** Set `TELEMETRY_RELAY_URL` in `iosApp/YoMiTsu/Info.plist` or Xcode build config.

## 4. Privacy Guarantees
- Each installation generates a random anonymous `UUIDv4` (`installId`) stored locally.
- Zero names, emails, IP addresses, library titles, search queries, or reading histories are ever transmitted.
- 12-hour reports contain aggregated counts only (active installs, 12h delta, 12h/24h/7d active users, platform/OS breakdown, version adoption, top panels, and top regions/timezones).
