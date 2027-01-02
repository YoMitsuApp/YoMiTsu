/*
 * uBlock Origin-strength network, VAST/VMAP video-ad, tracking-stripper, cosmetic CSS,
 * anti-adblock scriptlet & Element Zapper engine.
 * Filter concepts & lists referenced from https://github.com/gorhill/uBlock,
 * EasyList, EasyPrivacy, and Peter Lowe's Adserver list (GPL-3.0). See NOTICE.
 */
package io.github.yomitsuapp.yomitsu.core.adblock

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.Executors
import java.util.zip.GZIPInputStream

data class UBlockState(
	val enabled: Boolean = true,
	val blockPopups: Boolean = true,
	val redirectGuard: Boolean = true,
	val cosmeticFiltering: Boolean = true,
	val blockThirdPartyScripts: Boolean = false,
	val whitelistHosts: Set<String> = emptySet(),
)

data class BlockedLogEntry(
	val url: String,
	val host: String,
	val reason: String,
	val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * Shared uBlock Origin-strength blocker used by both `VideoPlayerActivity` and `BrowserActivity`.
 * Loads 107,000+ compiled EasyList/EasyPrivacy/Peter Lowe/uBlock filter rules from
 * `assets/ublock_lists.txt.gz` off the main thread for O(labels) domain suffix matching.
 */
object UBlockAdBlockEngine {

	private const val PREFS_NAME = "yomitsu_ublock_prefs"
	private const val KEY_ENABLED = "enabled"
	private const val KEY_POPUPS = "block_popups"
	private const val KEY_REDIRECTS = "redirect_guard"
	private const val KEY_COSMETIC = "cosmetic_filtering"
	private const val KEY_THIRD_PARTY_SCRIPTS = "block_third_party_scripts"
	private const val KEY_WHITELIST = "whitelist_hosts"
	private const val MAX_LOG_ENTRIES = 80

	private val loaderExecutor = Executors.newSingleThreadExecutor { r ->
		Thread(r, "uBlockFilterLoader").apply { isDaemon = true }
	}

	@Volatile
	private var prefs: SharedPreferences? = null

	@Volatile
	private var rulesLoaded = false

	@Volatile
	private var rulesLoading = false

	val DEFAULT_DOMAIN_RULES = listOf(
		"doubleclick.net", "googlesyndication.com", "googleadservices.com", "googletagmanager.com",
		"google-analytics.com", "adservice.google.com", "popads.net", "popcash.net", "adsterra.com",
		"propellerads.com", "monetag.com", "exoclick.com", "exosrv.com", "realsrv.com", "juicyads.com",
		"clickadu.com", "hilltopads.net", "a-ads.com", "coinzilla.com", "tsyndicate.com",
		"onclickalgo.com", "trafficjunky.com", "trafficjunky.net", "adcash.com", "admaven.com",
		"ad-maven.com", "highperformanceformat.com", "effectivegatecpm.com", "bet365.com", "1xbet.com",
		"taboola.com", "outbrain.com", "mgid.com", "coinhive.com", "crypto-loot.com",
		"imasdk.googleapis.com", "pubmatic.com", "openx.net", "rubiconproject.com", "criteo.com",
		"smartadserver.com", "adnxs.com", "scorecardresearch.com", "quantserve.com",
	)

	val DEFAULT_PATH_RULES = listOf(
		"/ads/", "/adserver/", "/popunder", "/pop_under", "/vast.xml", "/vmap.xml",
		"/vast/", "/vmap/", "/ima/", "/preroll", "/midroll", "/postroll",
		"/banner_ad", "/a-ads", "/clicktrack", "/pagead/", "/beacon/",
	)

	private val TRACKING_PARAMS = setOf(
		"utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "utm_id",
		"fbclid", "gclid", "gclsrc", "dclid", "msclkid", "ttclid", "twclid",
		"mc_eid", "yclid", "_ga", "_gl", "spm", "ref_src",
	)

	private val VIDEO_AD_REGEX = Regex("""(vast|vmap|preroll|midroll|postroll|imasdk|adtag|dai\.google|pagead)""", RegexOption.IGNORE_CASE)

	private val domainRules = ConcurrentHashMap.newKeySet<String>().apply {
		addAll(DEFAULT_DOMAIN_RULES)
	}
	private val exceptionDomains = ConcurrentHashMap.newKeySet<String>()
	private val pathRules = ConcurrentHashMap.newKeySet<String>().apply {
		addAll(DEFAULT_PATH_RULES)
	}
	private val cosmeticSelectors = ConcurrentHashMap.newKeySet<String>()
	private val blockedCountsByHost = ConcurrentHashMap<String, Int>()
	private val blockedLog = ConcurrentLinkedDeque<BlockedLogEntry>()

	private val _state = MutableStateFlow(UBlockState())
	val state: StateFlow<UBlockState> = _state.asStateFlow()

	private val _totalBlockedFlow = MutableStateFlow(0)
	val totalBlockedFlow: StateFlow<Int> = _totalBlockedFlow.asStateFlow()

	val loadedRuleCount: Int
		get() = domainRules.size + pathRules.size + cosmeticSelectors.size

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
						cosmeticFiltering = sp.getBoolean(KEY_COSMETIC, true),
						blockThirdPartyScripts = sp.getBoolean(KEY_THIRD_PARTY_SCRIPTS, false),
						whitelistHosts = sp.getStringSet(KEY_WHITELIST, emptySet()).orEmpty().map { it.lowercase() }.toSet(),
					)
				}
			}
		}
		if (!rulesLoaded && !rulesLoading) {
			synchronized(this) {
				if (!rulesLoaded && !rulesLoading) {
					rulesLoading = true
					// Load & compile 107k+ EasyList/EasyPrivacy/uBlock rules strictly off the main thread.
					loaderExecutor.execute {
						try {
							runCatching {
								appCtx.assets.open("ublock_lists.txt.gz").use { raw ->
									GZIPInputStream(raw).bufferedReader(Charsets.UTF_8).useLines { lines ->
										parseCompiledBundle(lines)
									}
								}
							}
							runCatching {
								appCtx.assets.open("ublock_rules.txt").bufferedReader().useLines { lines ->
									parseRulesInto(lines)
								}
							}
							rulesLoaded = true
						} finally {
							rulesLoading = false
						}
					}
				}
			}
		}
	}

	internal fun parseCompiledBundle(lines: Sequence<String>) {
		val newDomains = ArrayList<String>(110_000)
		val newExc = ArrayList<String>(2_000)
		val newPaths = ArrayList<String>(2_000)
		val newCos = ArrayList<String>(1_500)
		for (raw in lines) {
			if (raw.length < 3 || raw[0] == '!') continue
			when {
				raw.startsWith("D:") -> newDomains.add(raw.substring(2).trim().lowercase())
				raw.startsWith("E:") -> newExc.add(raw.substring(2).trim().lowercase())
				raw.startsWith("P:") -> newPaths.add(raw.substring(2).trim().lowercase())
				raw.startsWith("C:") -> newCos.add(raw.substring(2).trim())
			}
		}
		domainRules.addAll(newDomains)
		exceptionDomains.addAll(newExc)
		pathRules.addAll(newPaths)
		cosmeticSelectors.addAll(newCos)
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

	fun setBlockPopups(block: Boolean) = updateState(_state.value.copy(blockPopups = block))
	fun setRedirectGuard(guard: Boolean) = updateState(_state.value.copy(redirectGuard = guard))
	fun setCosmeticFiltering(enabled: Boolean) = updateState(_state.value.copy(cosmeticFiltering = enabled))
	fun setBlockThirdPartyScripts(enabled: Boolean) = updateState(_state.value.copy(blockThirdPartyScripts = enabled))

	fun toggleWhitelist(pageUrl: String?): Boolean {
		val host = extractHost(pageUrl) ?: return false
		val current = _state.value.whitelistHosts.toMutableSet()
		val nowWhitelisted = if (current.contains(host)) {
			current.remove(host); false
		} else {
			current.add(host); true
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
			?.putBoolean(KEY_COSMETIC, next.cosmeticFiltering)
			?.putBoolean(KEY_THIRD_PARTY_SCRIPTS, next.blockThirdPartyScripts)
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

	fun getRecentBlockedLog(): List<BlockedLogEntry> = blockedLog.toList()

	fun recordBlocked(pageUrl: String?, requestUrl: String? = null, reason: String = "Filter") {
		val host = extractHost(pageUrl) ?: "_global_"
		blockedCountsByHost.compute(host) { _, old -> (old ?: 0) + 1 }
		val reqUrl = requestUrl ?: pageUrl.orEmpty()
		if (reqUrl.isNotBlank()) {
			blockedLog.addFirst(BlockedLogEntry(reqUrl.take(180), extractHost(reqUrl) ?: host, reason))
			while (blockedLog.size > MAX_LOG_ENTRIES) blockedLog.pollLast()
		}
		recomputeTotal()
	}

	private fun recomputeTotal() {
		var sum = 0
		for (v in blockedCountsByHost.values) sum += v
		_totalBlockedFlow.value = sum
	}

	/** Strips tracking query parameters (`utm_*`, `fbclid`, `gclid`, etc.) cleanly. */
	fun stripTrackingParams(url: String): String = runCatching {
		if (!url.contains('?')) return@runCatching url
		val qIdx = url.indexOf('?')
		val hashIdx = url.indexOf('#', qIdx)
		val base = url.substring(0, qIdx)
		val query = if (hashIdx >= 0) url.substring(qIdx + 1, hashIdx) else url.substring(qIdx + 1)
		val hash = if (hashIdx >= 0) url.substring(hashIdx) else ""
		val kept = query.split('&').filter { part ->
			val k = part.substringBefore('=').lowercase()
			k.isNotEmpty() && k !in TRACKING_PARAMS && !k.startsWith("utm_")
		}
		if (kept.isEmpty()) base + hash else "$base?${kept.joinToString("&")}$hash"
	}.getOrDefault(url)

	fun shouldBlockRequest(requestUrl: String, pageUrl: String? = null): Boolean {
		val s = _state.value
		if (!s.enabled || isSiteWhitelisted(pageUrl)) return false
		val lower = requestUrl.lowercase()
		if (s.blockThirdPartyScripts && lower.contains(".js") && pageUrl != null) {
			val pHost = extractHost(pageUrl)
			val rHost = extractHost(lower)
			if (pHost != null && rHost != null && !isSameSite(pHost, rHost)) {
				recordBlocked(pageUrl, requestUrl, "3P Script")
				return true
			}
		}
		if (VIDEO_AD_REGEX.containsMatchIn(lower)) {
			recordBlocked(pageUrl ?: requestUrl, requestUrl, "Video Ad/VAST")
			return true
		}
		if (matchesAdRule(requestUrl)) {
			recordBlocked(pageUrl ?: requestUrl, requestUrl, "Filter List")
			return true
		}
		return false
	}

	fun isPopupBlocked(targetUrl: String, pageUrl: String? = null): Boolean {
		val s = _state.value
		if (!s.enabled || !s.blockPopups || isSiteWhitelisted(pageUrl)) return false
		if (targetUrl.isBlank()) return true
		val lower = targetUrl.lowercase()
		if (lower.startsWith("intent:") || lower.startsWith("market:") || lower.startsWith("about:blank")) {
			recordBlocked(pageUrl ?: targetUrl, targetUrl, "Popup Scheme")
			return true
		}
		if (matchesAdRule(lower)) {
			recordBlocked(pageUrl ?: targetUrl, targetUrl, "Popup Ad")
			return true
		}
		val pageHost = extractHost(pageUrl)
		val targetHost = extractHost(targetUrl)
		if (pageHost != null && targetHost != null && !isSameSite(pageHost, targetHost)) {
			recordBlocked(pageUrl, targetUrl, "Cross-Origin Popup")
			return true
		}
		return false
	}

	fun isRedirectBlocked(targetUrl: String, pageUrl: String? = null): Boolean {
		val s = _state.value
		if (!s.enabled || !s.redirectGuard || isSiteWhitelisted(pageUrl)) return false
		val lower = targetUrl.lowercase()
		if (lower.startsWith("intent:") || lower.startsWith("market:") || lower.startsWith("tel:") || lower.startsWith("mailto:")) {
			recordBlocked(pageUrl ?: targetUrl, targetUrl, "Hijack Scheme")
			return true
		}
		if (matchesAdRule(lower)) {
			recordBlocked(pageUrl ?: targetUrl, targetUrl, "Ad Redirect")
			return true
		}
		return false
	}

	/** O(labels) domain-suffix matcher across 107,000+ compiled rules + exception list + path rules. */
	fun matchesAdRule(url: String): Boolean {
		if (url.isBlank()) return false
		val lower = url.lowercase()
		val host = extractHost(lower)
		if (host != null) {
			if (matchesDomainSet(host, exceptionDomains)) return false
			if (matchesDomainSet(host, domainRules)) return true
		}
		for (p in pathRules) {
			if (lower.contains(p)) return true
		}
		return false
	}

	private fun matchesDomainSet(host: String, set: Set<String>): Boolean {
		if (host in set) return true
		var dot = host.indexOf('.')
		while (dot >= 0 && dot + 1 < host.length) {
			val suffix = host.substring(dot + 1)
			if (suffix in set) return true
			dot = host.indexOf('.', dot + 1)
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

	/** Early anti-adblock & popup-defuser scriptlets injected at `onPageStarted`. */
	fun buildEarlyDefuserScript(): String {
		val s = _state.value
		if (!s.enabled) return ""
		val popupPatch = if (s.blockPopups) {
			"try{Object.defineProperty(window,'open',{value:function(){return null;},writable:false,configurable:true});}catch(e){window.open=function(){return null;};}"
		} else ""
		return """(function(){
			$popupPatch
			try{if(navigator.sendBeacon){navigator.sendBeacon=function(){return true;};}}catch(e){}
			try{var nop=function(){};window.popns=nop;window.showPop=nop;window.BetterJsPop=undefined;window.adblock=false;window.canRunAds=true;window.isAdBlockActive=false;}catch(e){}
		})();""".trimIndent()
	}

	/** Cosmetic CSS hiding + click-hijack overlay removal injected after `DOMContentLoaded` / load. */
	fun buildCosmeticScript(): String {
		val s = _state.value
		if (!s.enabled) return ""
		val defuser = buildEarlyDefuserScript()
		if (!s.cosmeticFiltering) return defuser
		val extraSelectors = cosmeticSelectors.take(200).joinToString(",")
		val baseSelectors = "iframe[src*=\"a-ads\"],iframe[src*=\"popads\"],iframe[src*=\"adsterra\"],iframe[src*=\"exoclick\"],iframe[src*=\"doubleclick\"],iframe[src*=\"googlesyndication\"],iframe[src*=\"juicyads\"],iframe[src*=\"trafficjunky\"],iframe[src*=\"propeller\"],iframe[src*=\"monetag\"],iframe[src*=\"banner\"],div[id*=\"ads-\"],div[class*=\"a-ads\"],div[class*=\"popunder\"],.ad-banner,.adsbox,.adsbygoogle"
		val combinedCss = if (extraSelectors.isNotEmpty()) "$baseSelectors,$extraSelectors" else baseSelectors
		return """(function(){
			$defuser
			try{
				var st=document.getElementById('ym-ublock-cosmetic');
				if(!st){st=document.createElement('style');st.id='ym-ublock-cosmetic';(document.head||document.documentElement).appendChild(st);}
				st.textContent=${org.json.JSONObject.quote("$combinedCss{display:none!important;visibility:hidden!important;pointer-events:none!important;}")};
			}catch(e){}
			try{
				document.querySelectorAll('a[target="_blank"]').forEach(function(a){
					if(a.style && parseInt(a.style.zIndex||0,10)>=9999 && a.getBoundingClientRect().width>window.innerWidth*0.6){a.remove();}
				});
			}catch(e){}
		})();""".trimIndent()
	}

	/** Interactive Element Zapper script: tap any overlay/banner on the page to remove it instantly. */
	fun buildElementZapperScript(): String = """(function(){
		if(window.__ymZapperActive) return;
		window.__ymZapperActive = true;
		var handler = function(ev){
			ev.preventDefault(); ev.stopPropagation();
			if(ev.target && ev.target !== document.body && ev.target !== document.documentElement){
				ev.target.style.setProperty('display','none','important');
			}
			window.__ymZapperActive = false;
			document.removeEventListener('click', handler, true);
		};
		document.addEventListener('click', handler, true);
	})();""".trimIndent()
}
