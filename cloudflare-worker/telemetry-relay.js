/**
 * YoMiTsu Private Admin-Only Telegram Telemetry & Global Health Vote Relay (Cloudflare Worker)
 *
 * Environment bindings (configured via `wrangler secret put` and `wrangler.toml`):
 *   - KV namespace binding: YOMITSU_STATS
 *   - Secret: TELEGRAM_BOT_TOKEN (never embedded in client APKs/desktop binaries)
 *   - Secret: TELEGRAM_PRIVATE_CHAT_ID (your private admin-only channel/group ID)
 *   - Secret: REPORT_SECRET (bearer token authenticating manual POST /report calls)
 *   - Optional Var: TARGET_VERSION (defaults to "5.3.9")
 *
 * Endpoints:
 *   - POST /install      : Deduplicates strictly by anonymous UUIDv4 `installId`, maintains
 *                          the exact `active_installs` (30d) index, and sends an immediate
 *                          privacy-safe HTML alert (zero PII, zero IPs).
 *   - POST /heartbeat    : Updates lastSeenAt, platform, version, and panel usage counts.
 *   - POST /health-vote  : Stores a global Fire / Dark Fire override for a source ID so all
 *                          users see community status updates immediately without waiting 24h.
 *   - GET  /health-votes : Returns the manifest JSON of community Fire / Dark Fire overrides.
 *   - POST /report       : Authenticated via `Authorization: Bearer <REPORT_SECRET>`; sends 12h report.
 *   - GET  /health       : Returns `{ ok: true }` (no secrets or user data).
 *
 * Cron Trigger (every 12 hours, configured in wrangler.toml): Sends the 12-hour analytics report automatically.
 */

const DAY_MS = 24 * 60 * 60 * 1000;
const HALF_DAY_MS = 12 * 60 * 60 * 1000;
const ACTIVE_7D_MS = 7 * DAY_MS;
const ACTIVE_30D_MS = 30 * DAY_MS;
const INACTIVE_14D_MS = 14 * DAY_MS;
const INDEX_KEY = "install_index_v1";
const HEALTH_VOTES_KEY = "health_votes_v1";
const HEARTBEAT_MIN_WRITE_MS = 12 * 60 * 60 * 1000; // Coalesce KV writes per device (12h window)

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
	if (!Array.isArray(raw)) return [];
	return Array.from(new Set(raw.map((x) => String(x || "").trim().toLowerCase()).filter(isValidUuid)));
}

async function saveIndex(env, ids) {
	const deduped = Array.from(new Set(ids.map((x) => String(x || "").trim().toLowerCase()).filter(isValidUuid)));
	await env.YOMITSU_STATS.put(INDEX_KEY, JSON.stringify(deduped));
	return deduped;
}

async function loadAllRecords(env, ids) {
	const records = [];
	const seen = new Set();
	for (const id of ids) {
		if (seen.has(id)) continue;
		seen.add(id);
		const rec = await env.YOMITSU_STATS.get(`install:${id}`, "json");
		if (rec && rec.installId) records.push(rec);
	}
	return records;
}

function countActive30d(records, nowMs) {
	let active = 0;
	for (const rec of records) {
		if (nowMs - Number(rec.lastSeenAt || 0) <= ACTIVE_30D_MS) active++;
	}
	return active;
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

	const idx = await loadIndex(env);
	const updatedIdx = idx.includes(installId) ? idx : await saveIndex(env, [...idx, installId]);

	if (!existing) {
		const records = await loadAllRecords(env, updatedIdx);
		const activeInstalls = countActive30d(records, now);
		const shortId = installId.slice(0, 8);
		// Strictly non-PII technical metadata only (zero emails, names, or IP addresses).
		const html = [
			"<b>✨ New YoMiTsu Installation</b>",
			`<b>Anon ID:</b> <code>#${escHtml(shortId)}</code>`,
			`<b>Platform:</b> ${escHtml(record.platform)} (${escHtml(record.osVersion)})`,
			`<b>Version:</b> <code>v${escHtml(record.appVersion)}</code>`,
			`<b>Device:</b> ${escHtml(record.deviceModel)}`,
			`<b>Region:</b> ${escHtml(record.country)}`,
			`<b>Total Active Installations (30d):</b> <b>${activeInstalls}</b>`,
			`<b>All-Time Deduplicated Installs:</b> ${records.length}`,
			`<b>Time (UTC):</b> ${new Date(now).toISOString()}`,
		].join("\n");
		await sendTelegramHtml(env, html);
		return jsonResponse({
			ok: true,
			deduplicated: false,
			activeInstalls,
			totalInstalls: records.length,
		});
	}

	return jsonResponse({ ok: true, deduplicated: true, totalInstalls: updatedIdx.length });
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
	const appVersion = String(body.appVersion || existing.appVersion || "unknown").slice(0, 32);
	const panel = String(body.topPanel || existing.topPanel || "Comic").slice(0, 32);
	// Coalesce KV writes on Cloudflare's free tier: skip write if unchanged version/panel within 12h.
	if (
		existing.lastSeenAt &&
		existing.appVersion === appVersion &&
		existing.topPanel === panel &&
		now - Number(existing.lastSeenAt) < HEARTBEAT_MIN_WRITE_MS
	) {
		return jsonResponse({ ok: true, coalesced: true, lastSeenAt: existing.lastSeenAt });
	}
	const panelHits = Object.assign({}, existing.panelHits || {});
	panelHits[panel] = (Number(panelHits[panel]) || 0) + 1;

	const country = (request.cf && request.cf.country) || existing.country || String(body.country || "ZZ").toUpperCase().slice(0, 8);
	const updated = {
		installId,
		platform: String(body.platform || existing.platform || "Unknown").slice(0, 32),
		osVersion: String(body.osVersion || existing.osVersion || "unknown").slice(0, 48),
		deviceModel: String(body.deviceModel || existing.deviceModel || "unknown").slice(0, 64),
		appVersion,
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
		await saveIndex(env, [...idx, installId]);
	}
	return jsonResponse({ ok: true, coalesced: false, lastSeenAt: now });
}

async function handleHealthVote(request, env) {
	let body;
	try {
		body = await request.json();
	} catch {
		return jsonResponse({ ok: false, error: "invalid_json" }, 400);
	}
	const sourceId = String(body.sourceId || "").trim().toUpperCase().replace(/[^A-Z0-9_]/g, "");
	const status = String(body.status || "").trim().toUpperCase();
	if (!sourceId || sourceId.length > 64) {
		return jsonResponse({ ok: false, error: "invalid_source_id" }, 400);
	}
	if (status !== "FIRE" && status !== "DARK_FIRE") {
		return jsonResponse({ ok: false, error: "invalid_status" }, 400);
	}
	const panel = String(body.panel || "COMIC").trim().toUpperCase().slice(0, 24);
	const now = Date.now();
	const current = (await env.YOMITSU_STATS.get(HEALTH_VOTES_KEY, "json")) || {};
	current[sourceId] = {
		sourceId,
		panel,
		status,
		verifiedAtEpochMs: now,
		reason: "user_vote",
	};
	await env.YOMITSU_STATS.put(HEALTH_VOTES_KEY, JSON.stringify(current));
	return jsonResponse({ ok: true, sourceId, status, verifiedAtEpochMs: now });
}

async function handleGetHealthVotes(env) {
	const current = (await env.YOMITSU_STATS.get(HEALTH_VOTES_KEY, "json")) || {};
	const sources = Object.values(current).sort((a, b) => String(a.sourceId).localeCompare(String(b.sourceId)));
	return jsonResponse({
		version: 1,
		generatedAtEpochMs: Date.now(),
		totalCount: sources.length,
		fireCount: sources.filter((s) => s.status === "FIRE").length,
		darkFireCount: sources.filter((s) => s.status === "DARK_FIRE").length,
		sources,
	});
}

export function build12HourReportHtml(records, nowMs = Date.now(), targetVersion = "5.3.9") {
	let active12h = 0;
	let dau24h = 0;
	let wau7d = 0;
	let active30d = 0;
	let new12h = 0;
	let inactive14d = 0;
	let latestVerCount = 0;
	let olderVerCount = 0;

	const byPlatform = {};
	const byPanel = {};
	const byRegion = {};
	const seenIds = new Set();

	for (const rec of records) {
		const id = String(rec.installId || "").toLowerCase();
		if (id && seenIds.has(id)) continue;
		if (id) seenIds.add(id);

		const last = Number(rec.lastSeenAt || 0);
		const first = Number(rec.firstSeenAt || 0);
		const ageMs = nowMs - last;
		if (ageMs <= HALF_DAY_MS) active12h++;
		if (ageMs <= DAY_MS) dau24h++;
		if (ageMs <= ACTIVE_7D_MS) wau7d++;
		if (ageMs <= ACTIVE_30D_MS) active30d++;
		if (nowMs - first <= HALF_DAY_MS) new12h++;
		if (ageMs > INACTIVE_14D_MS) inactive14d++;

		const ver = String(rec.appVersion || "unknown").replace(/^v/i, "");
		if (ver === targetVersion) latestVerCount++;
		else olderVerCount++;

		const plat = String(rec.platform || "Unknown");
		byPlatform[plat] = (byPlatform[plat] || 0) + 1;

		const panel = String(rec.topPanel || "Unknown");
		byPanel[panel] = (byPanel[panel] || 0) + 1;

		const region = String(rec.country || "ZZ");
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
		`<b>Active Installations (30d exact UUIDv4):</b> ${active30d}`,
		`<b>All-Time Deduplicated Installs:</b> ${seenIds.size || records.length}`,
		`<b>12h Delta:</b> +${new12h} New / ${inactive14d} Inactive (&gt;14d)`,
		"",
		"<b>Active Users</b>",
		`  • 12h Active: <b>${active12h}</b>`,
		`  • 24h DAU: <b>${dau24h}</b>`,
		`  • 7d WAU: <b>${wau7d}</b>`,
		`  • 30d Active: <b>${active30d}</b>`,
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
		"<b>Top Regions</b>",
		formatTop(byRegion),
	].join("\n");
}

async function generateAndSendReport(env) {
	const ids = await loadIndex(env);
	const records = await loadAllRecords(env, ids);
	const html = build12HourReportHtml(records, Date.now(), env.TARGET_VERSION || "5.3.9");
	const tg = await sendTelegramHtml(env, html);
	return {
		ok: true,
		activeInstalls: countActive30d(records, Date.now()),
		totalInstalls: records.length,
		telegram: tg,
	};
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
		if (url.pathname === "/health-vote" && request.method === "POST") {
			return handleHealthVote(request, env);
		}
		if (url.pathname === "/health-votes" && request.method === "GET") {
			return handleGetHealthVotes(env);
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
