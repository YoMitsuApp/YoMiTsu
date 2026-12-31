/**
 * YoMiTsu Private Admin-Only Telegram Telemetry Relay (Cloudflare Worker)
 *
 * Environment bindings (configured via `wrangler secret put` and `wrangler.toml`):
 *   - KV namespace binding: YOMITSU_STATS
 *   - Secret: TELEGRAM_BOT_TOKEN (never embedded in client APKs/desktop binaries)
 *   - Secret: TELEGRAM_PRIVATE_CHAT_ID (your private admin-only channel/group ID)
 *   - Secret: REPORT_SECRET (bearer token authenticating manual POST /report calls)
 *
 * Endpoints:
 *   - POST /install   : Deduplicates by anonymous UUIDv4 `installId`, sends immediate HTML alert.
 *   - POST /heartbeat : Updates lastSeenAt, platform, version, and panel usage counts.
 *   - POST /report    : Authenticated via `Authorization: Bearer <REPORT_SECRET>`; sends 12h report.
 *   - GET  /health    : Returns `{ ok: true }` (no secrets or user data).
 *
 * Cron Trigger (`0 */12 * * *`): Sends the 12-hour analytics report automatically.
 */

const DAY_MS = 24 * 60 * 60 * 1000;
const HALF_DAY_MS = 12 * 60 * 60 * 1000;
const ACTIVE_7D_MS = 7 * DAY_MS;
const INACTIVE_14D_MS = 14 * DAY_MS;
const INDEX_KEY = "install_index_v1";

function escHtml(input) {
	return String(input ?? "")
		.replace(/&/g, "&amp;")
		.replace(/</g, "&lt;")
		.replace(/>/g, "&gt;");
}

function isValidUuid(id) {
	return typeof id === "string" && /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(id.trim());
}

function jsonResponse(obj, status = 200) {
	return new Response(JSON.stringify(obj), {
		status,
		headers: {
			"content-type": "application/json; charset=utf-8",
			"access-control-allow-origin": "*",
			"access-control-allow-methods": "GET, POST, OPTIONS",
			"access-control-allow-headers": "content-type, authorization",
		},
	});
}

async function sendTelegramHtml(env, html) {
	if (!env.TELEGRAM_BOT_TOKEN || !env.TELEGRAM_PRIVATE_CHAT_ID) {
		return { ok: false, skipped: "missing_secrets" };
	}
	const resp = await fetch(`https://api.telegram.org/bot${env.TELEGRAM_BOT_TOKEN}/sendMessage`, {
		method: "POST",
		headers: { "content-type": "application/json" },
		body: JSON.stringify({
			chat_id: env.TELEGRAM_PRIVATE_CHAT_ID,
			text: html,
			parse_mode: "HTML",
			disable_web_page_preview: true,
		}),
	});
	return { ok: resp.ok, status: resp.status };
}

async function loadIndex(env) {
	const raw = await env.YOMITSU_STATS.get(INDEX_KEY, "json");
	return Array.isArray(raw) ? raw : [];
}

async function saveIndex(env, ids) {
	await env.YOMITSU_STATS.put(INDEX_KEY, JSON.stringify(ids));
}

async function handleInstall(request, env) {
	let body;
	try {
		body = await request.json();
	} catch {
		return jsonResponse({ ok: false, error: "invalid_json" }, 400);
	}
	const installId = String(body.installId || "").trim().toLowerCase();
	if (!isValidUuid(installId)) {
		return jsonResponse({ ok: false, error: "invalid_install_id" }, 400);
	}

	const key = `install:${installId}`;
	const existing = await env.YOMITSU_STATS.get(key, "json");
	const now = Date.now();
	const country = (request.cf && request.cf.country) || String(body.country || "ZZ").toUpperCase().slice(0, 8);
	const record = {
		installId,
		platform: String(body.platform || "Unknown").slice(0, 32),
		osVersion: String(body.osVersion || "unknown").slice(0, 48),
		deviceModel: String(body.deviceModel || "unknown").slice(0, 64),
		appVersion: String(body.appVersion || "unknown").slice(0, 32),
		locale: String(body.locale || "unknown").slice(0, 32),
		timezone: String(body.timezone || "UTC").slice(0, 64),
		country,
		topPanel: String(body.topPanel || "Comic").slice(0, 32),
		firstSeenAt: existing ? existing.firstSeenAt : now,
		lastSeenAt: now,
		panelHits: (existing && existing.panelHits) || {},
	};

	await env.YOMITSU_STATS.put(key, JSON.stringify(record));

	if (!existing) {
		const idx = await loadIndex(env);
		if (!idx.includes(installId)) {
			idx.push(installId);
			await saveIndex(env, idx);
		}
		const shortId = installId.slice(0, 8);
		const html = [
			"<b>✨ New YoMiTsu Installation</b>",
			`<b>ID:</b> <code>#${escHtml(shortId)}</code>`,
			`<b>Platform:</b> ${escHtml(record.platform)} (${escHtml(record.osVersion)})`,
			`<b>Version:</b> <code>v${escHtml(record.appVersion)}</code>`,
			`<b>Device:</b> ${escHtml(record.deviceModel)}`,
			`<b>Region / Locale:</b> ${escHtml(record.country)} • ${escHtml(record.locale)}`,
			`<b>Total Installs:</b> ${idx.length}`,
			`<b>Time (UTC):</b> ${new Date(now).toISOString()}`,
		].join("\n");
		await sendTelegramHtml(env, html);
		return jsonResponse({ ok: true, deduplicated: false, totalInstalls: idx.length });
	}

	return jsonResponse({ ok: true, deduplicated: true });
}

async function handleHeartbeat(request, env) {
	let body;
	try {
		body = await request.json();
	} catch {
		return jsonResponse({ ok: false, error: "invalid_json" }, 400);
	}
	const installId = String(body.installId || "").trim().toLowerCase();
	if (!isValidUuid(installId)) {
		return jsonResponse({ ok: false, error: "invalid_install_id" }, 400);
	}
	const key = `install:${installId}`;
	const now = Date.now();
	const existing = (await env.YOMITSU_STATS.get(key, "json")) || {
		installId,
		firstSeenAt: now,
		panelHits: {},
	};
	const panel = String(body.topPanel || existing.topPanel || "Comic").slice(0, 32);
	const panelHits = Object.assign({}, existing.panelHits || {});
	panelHits[panel] = (Number(panelHits[panel]) || 0) + 1;

	const country = (request.cf && request.cf.country) || existing.country || String(body.country || "ZZ").toUpperCase().slice(0, 8);
	const updated = {
		installId,
		platform: String(body.platform || existing.platform || "Unknown").slice(0, 32),
		osVersion: String(body.osVersion || existing.osVersion || "unknown").slice(0, 48),
		deviceModel: String(body.deviceModel || existing.deviceModel || "unknown").slice(0, 64),
		appVersion: String(body.appVersion || existing.appVersion || "unknown").slice(0, 32),
		locale: String(body.locale || existing.locale || "unknown").slice(0, 32),
		timezone: String(body.timezone || existing.timezone || "UTC").slice(0, 64),
		country,
		topPanel: panel,
		firstSeenAt: existing.firstSeenAt || now,
		lastSeenAt: now,
		panelHits,
	};
	await env.YOMITSU_STATS.put(key, JSON.stringify(updated));
	const idx = await loadIndex(env);
	if (!idx.includes(installId)) {
		idx.push(installId);
		await saveIndex(env, idx);
	}
	return jsonResponse({ ok: true, lastSeenAt: now });
}

export function build12HourReportHtml(records, nowMs = Date.now(), targetVersion = "5.3.6") {
	let active12h = 0;
	let dau24h = 0;
	let wau7d = 0;
	let new12h = 0;
	let inactive14d = 0;
	let latestVerCount = 0;
	let olderVerCount = 0;

	const byPlatform = {};
	const byPanel = {};
	const byRegion = {};

	for (const rec of records) {
		const last = Number(rec.lastSeenAt || 0);
		const first = Number(rec.firstSeenAt || 0);
		const ageMs = nowMs - last;
		if (ageMs <= HALF_DAY_MS) active12h++;
		if (ageMs <= DAY_MS) dau24h++;
		if (ageMs <= ACTIVE_7D_MS) wau7d++;
		if (nowMs - first <= HALF_DAY_MS) new12h++;
		if (ageMs > INACTIVE_14D_MS) inactive14d++;

		const ver = String(rec.appVersion || "unknown").replace(/^v/i, "");
		if (ver === targetVersion) latestVerCount++;
		else olderVerCount++;

		const plat = String(rec.platform || "Unknown");
		byPlatform[plat] = (byPlatform[plat] || 0) + 1;

		const panel = String(rec.topPanel || "Unknown");
		byPanel[panel] = (byPanel[panel] || 0) + 1;

		const region = String(rec.country || rec.timezone || "ZZ");
		byRegion[region] = (byRegion[region] || 0) + 1;
	}

	const formatTop = (map, limit = 6) => {
		const entries = Object.entries(map).sort((a, b) => b[1] - a[1]).slice(0, limit);
		return entries.length
			? entries.map(([k, v]) => `  • ${escHtml(k)}: <b>${v}</b>`).join("\n")
			: "  • None yet";
	};

	return [
		"<b>📊 YoMiTsu 12-Hour Analytics Report</b>",
		`<i>Generated: ${new Date(nowMs).toISOString()}</i>`,
		"",
		`<b>Total Active Installs (7d):</b> ${wau7d}`,
		`<b>All-Time Installs:</b> ${records.length}`,
		`<b>12h Delta:</b> +${new12h} New / -${inactive14d} Inactive (&gt;14d)`,
		"",
		"<b>Active Users</b>",
		`  • 12h Active: <b>${active12h}</b>`,
		`  • 24h DAU: <b>${dau24h}</b>`,
		`  • 7d WAU: <b>${wau7d}</b>`,
		"",
		"<b>Version Adoption</b>",
		`  • v${escHtml(targetVersion)}: <b>${latestVerCount}</b>`,
		`  • Older versions: <b>${olderVerCount}</b>`,
		"",
		"<b>Platform &amp; OS Breakdown</b>",
		formatTop(byPlatform),
		"",
		"<b>Top Panels</b>",
		formatTop(byPanel),
		"",
		"<b>Top Regions / Timezones</b>",
		formatTop(byRegion),
	].join("\n");
}

async function generateAndSendReport(env) {
	const ids = await loadIndex(env);
	const records = [];
	for (const id of ids) {
		const rec = await env.YOMITSU_STATS.get(`install:${id}`, "json");
		if (rec) records.push(rec);
	}
	const html = build12HourReportHtml(records, Date.now(), env.TARGET_VERSION || "5.3.6");
	const tg = await sendTelegramHtml(env, html);
	return { ok: true, count: records.length, telegram: tg };
}

export default {
	async fetch(request, env) {
		if (request.method === "OPTIONS") {
			return jsonResponse({ ok: true });
		}
		const url = new URL(request.url);
		if (url.pathname === "/health" && request.method === "GET") {
			return jsonResponse({ ok: true, service: "yomitsu-telemetry-relay" });
		}
		if (url.pathname === "/install" && request.method === "POST") {
			return handleInstall(request, env);
		}
		if (url.pathname === "/heartbeat" && request.method === "POST") {
			return handleHeartbeat(request, env);
		}
		if (url.pathname === "/report" && request.method === "POST") {
			const auth = request.headers.get("authorization") || "";
			const expected = env.REPORT_SECRET ? `Bearer ${env.REPORT_SECRET}` : "";
			if (!expected || auth !== expected) {
				return jsonResponse({ ok: false, error: "unauthorized" }, 401);
			}
			return jsonResponse(await generateAndSendReport(env));
		}
		return jsonResponse({ ok: false, error: "not_found" }, 404);
	},

	async scheduled(_event, env, ctx) {
		ctx.waitUntil(generateAndSendReport(env));
	},
};
