/*
 * uBlock-compatible compact network/popup/redirect ad blocker.
 * Filter concepts referenced from https://github.com/gorhill/uBlock (GPL-3.0).
 * See NOTICE in repository root.
 */
package io.github.yomitsuapp.yomitsu.core.adblock

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI
import java.util.concurrent.ConcurrentHashMap

data class UBlockState(
	val enabled: Boolean = true,
	val blockPopups: Boolean = true,
	val redirectGuard: Boolean = true,
	val whitelistHosts: Set<String> = emptySet(),
)

/**
 * Shared uBlock-compatible ad blocker used by both YoMiTsu's embedded watch player WebView
 * (`VideoPlayerActivity`) and the in-app browser (`BrowserActivity` / `BrowserClient`).
 */
object UBlockAdBlockEngine {

	private const val PREFS_NAME = "yomitsu_ublock_prefs"
	private const val KEY_ENABLED = "enabled"
	private const val KEY_POPUPS = "block_popups"
	private const val KEY_REDIRECTS = "redirect_guard"
	private const val KEY_WHITELIST = "whitelist_hosts"

	@Volatile
	private var prefs: SharedPreferences? = null

	@Volatile
	private var rulesLoaded = false

	val DEFAULT_DOMAIN_RULES = listOf(
		"doubleclick.net", "googlesyndication.com", "googleadservices.com", "googletagmanager.com",
		"google-analytics.com", "adservice.google.com", "popads.net", "popcash.net", "adsterra.com",
		"propellerads.com", "monetag.com", "exoclick.com", "exosrv.com", "realsrv.com", "juicyads.com",
		"clickadu.com", "hilltopads.net", "a-ads.com", "coinzilla.com", "tsyndicate.com",
		"onclickalgo.com", "trafficjunky.com", "trafficjunky.net", "adcash.com", "admaven.com",
		"ad-maven.com", "highperformanceformat.com", "effectivegatecpm.com", "bet365.com", "1xbet.com",
		"taboola.com", "outbrain.com", "mgid.com", "coinhive.com", "crypto-loot.com",
	)

	val DEFAULT_PATH_RULES = listOf(
		"/ads/", "/adserver/", "/popunder", "/pop_under", "/vast.xml", "/vmap.xml",
		"/preroll", "/midroll", "/banner_ad", "/a-ads", "/clicktrack",
	)

	private val domainRules = ConcurrentHashMap.newKeySet<String>().apply {
		addAll(DEFAULT_DOMAIN_RULES)
	}
	private val pathRules = ConcurrentHashMap.newKeySet<String>().apply {
		addAll(DEFAULT_PATH_RULES)
	}
	private val blockedCountsByHost = ConcurrentHashMap<String, Int>()
	private val _state = MutableStateFlow(UBlockState())
	val state: StateFlow<UBlockState> = _state.asStateFlow()

	private val _totalBlockedFlow = MutableStateFlow(0)
	val totalBlockedFlow: StateFlow<Int> = _totalBlockedFlow.asStateFlow()

	fun ensureInitialized(context: Context) {
		val appCtx = context.applicationContext
		if (prefs == null) {
			synchronized(this) {
				if (prefs == null) {
					val sp = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
					prefs = sp
					_state.value = UBlockState(
						enabled = sp.getBoolean(KEY_ENABLED, true),
						blockPopups = sp.getBoolean(KEY_POPUPS, true),
						redirectGuard = sp.getBoolean(KEY_REDIRECTS, true),
						whitelistHosts = sp.getStringSet(KEY_WHITELIST, emptySet()).orEmpty().map { it.lowercase() }.toSet(),
					)
				}
			}
		}
		if (!rulesLoaded) {
			synchronized(this) {
				if (!rulesLoaded) {
					runCatching {
						appCtx.assets.open("ublock_rules.txt").bufferedReader().useLines { lines ->
							parseRulesInto(lines)
						}
					}
					rulesLoaded = true
				}
			}
		}
	}

	internal fun parseRulesInto(lines: Sequence<String>) {
		for (raw in lines) {
			val line = raw.trim().lowercase()
			if (line.isEmpty() || line.startsWith("!") || line.startsWith("[")) continue
			if (line.startsWith("||")) {
				val dom = line.removePrefix("||").substringBefore("^").substringBefore("/").substringBefore("$").trim()
				if (dom.contains('.')) domainRules.add(dom)
			} else if (line.startsWith("/") && line.length >= 4) {
				pathRules.add(line)
			}
		}
	}

	fun isSiteWhitelisted(pageUrl: String?): Boolean {
		val host = extractHost(pageUrl) ?: return false
		val wl = _state.value.whitelistHosts
		return wl.any { host == it || host.endsWith(".$it") }
	}

	fun toggleEnabled(): Boolean {
		val next = !_state.value.enabled
		updateState(_state.value.copy(enabled = next))
		return next
	}

	fun setBlockPopups(block: Boolean) {
		updateState(_state.value.copy(blockPopups = block))
	}

	fun setRedirectGuard(guard: Boolean) {
		updateState(_state.value.copy(redirectGuard = guard))
	}

	fun toggleWhitelist(pageUrl: String?): Boolean {
		val host = extractHost(pageUrl) ?: return false
		val current = _state.value.whitelistHosts.toMutableSet()
		val nowWhitelisted = if (current.contains(host)) {
			current.remove(host)
			false
		} else {
			current.add(host)
			true
		}
		updateState(_state.value.copy(whitelistHosts = current))
		return nowWhitelisted
	}

	private fun updateState(next: UBlockState) {
		_state.value = next
		prefs?.edit()
			?.putBoolean(KEY_ENABLED, next.enabled)
			?.putBoolean(KEY_POPUPS, next.blockPopups)
			?.putBoolean(KEY_REDIRECTS, next.redirectGuard)
			?.putStringSet(KEY_WHITELIST, next.whitelistHosts)
			?.apply()
	}

	fun resetCountForPage(pageUrl: String?) {
		val host = extractHost(pageUrl) ?: return
		blockedCountsByHost.remove(host)
		recomputeTotal()
	}

	fun getBlockedCount(pageUrl: String?): Int {
		val host = extractHost(pageUrl) ?: return 0
		return blockedCountsByHost[host] ?: 0
	}

	fun recordBlocked(pageUrl: String?) {
		val host = extractHost(pageUrl) ?: "_global_"
		blockedCountsByHost.compute(host) { _, old -> (old ?: 0) + 1 }
		recomputeTotal()
	}

	private fun recomputeTotal() {
		var sum = 0
		for (v in blockedCountsByHost.values) sum += v
		_totalBlockedFlow.value = sum
	}

	fun shouldBlockRequest(requestUrl: String, pageUrl: String? = null): Boolean {
		val s = _state.value
		if (!s.enabled || isSiteWhitelisted(pageUrl)) return false
		if (matchesAdRule(requestUrl)) {
			recordBlocked(pageUrl ?: requestUrl)
			return true
		}
		return false
	}

	fun isPopupBlocked(targetUrl: String, pageUrl: String? = null): Boolean {
		val s = _state.value
		if (!s.enabled || !s.blockPopups || isSiteWhitelisted(pageUrl)) return false
		if (targetUrl.isBlank()) return true
		val lower = targetUrl.lowercase()
		if (lower.startsWith("intent:") || lower.startsWith("market:") || lower.startsWith("about:blank")) return true
		if (matchesAdRule(lower)) {
			recordBlocked(pageUrl ?: targetUrl)
			return true
		}
		val pageHost = extractHost(pageUrl)
		val targetHost = extractHost(targetUrl)
		if (pageHost != null && targetHost != null && !isSameSite(pageHost, targetHost)) {
			// Block cross-origin new-window popups automatically unless user navigates intentionally
			recordBlocked(pageUrl)
			return true
		}
		return false
	}

	fun isRedirectBlocked(targetUrl: String, pageUrl: String? = null): Boolean {
		val s = _state.value
		if (!s.enabled || !s.redirectGuard || isSiteWhitelisted(pageUrl)) return false
		val lower = targetUrl.lowercase()
		if (lower.startsWith("intent:") || lower.startsWith("market:") || lower.startsWith("tel:") || lower.startsWith("mailto:")) {
			recordBlocked(pageUrl ?: targetUrl)
			return true
		}
		if (matchesAdRule(lower)) {
			recordBlocked(pageUrl ?: targetUrl)
			return true
		}
		return false
	}

	fun matchesAdRule(url: String): Boolean {
		if (url.isBlank()) return false
		val lower = url.lowercase()
		val host = extractHost(lower)
		if (host != null) {
			for (rule in domainRules) {
				if (host == rule || host.endsWith(".$rule")) return true
			}
		}
		for (p in pathRules) {
			if (lower.contains(p)) return true
		}
		return false
	}

	fun extractHost(url: String?): String? {
		if (url.isNullOrBlank()) return null
		return runCatching {
			URI(url).host?.lowercase()?.removePrefix("www.")?.takeIf { it.isNotBlank() }
		}.getOrNull()
	}

	private fun isSameSite(a: String, b: String): Boolean {
		if (a == b) return true
		val tailA = a.split('.').takeLast(2).joinToString(".")
		val tailB = b.split('.').takeLast(2).joinToString(".")
		return tailA == tailB
	}

	/** Cosmetic JS injected after page load to strip ad iframes, popunders, and disable `window.open` popups. */
	fun buildCosmeticScript(): String {
		val s = _state.value
		val popupPatch = if (s.enabled && s.blockPopups) {
			"window.open = function(){ return null; };"
		} else ""
		if (!s.enabled) return ""
		return """(function(){
			$popupPatch
			var sels = ['iframe[src*="a-ads"]','iframe[src*="popads"]','iframe[src*="adsterra"]','iframe[src*="exoclick"]','iframe[src*="doubleclick"]','iframe[src*="googlesyndication"]','iframe[src*="juicyads"]','iframe[src*="trafficjunky"]','iframe[src*="propeller"]','iframe[src*="banner"]','div[id*="ads-"]','div[class*="a-ads"]','div[class*="popunder"]','.ad-banner','.adsbox'];
			sels.forEach(function(s){try{document.querySelectorAll(s).forEach(function(e){e.remove();});}catch(err){}});
		})();""".trimIndent()
	}
}
