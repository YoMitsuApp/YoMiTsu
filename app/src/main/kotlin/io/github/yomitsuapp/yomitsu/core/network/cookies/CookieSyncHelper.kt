package io.github.yomitsuapp.yomitsu.core.network.cookies

import android.webkit.CookieManager
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Flushes WebView [CookieManager] cookies into disk storage and mirrors cookies across sibling
 * subdomains (specifically `qidian.com`, `www.qidian.com`, `m.qidian.com`, `manhuarm.com`, and
 * `manhuarmmtl.com`) so [io.github.yomitsuapp.parsers.network.OkHttpWebClient] immediately sees
 * session/clearance cookies obtained after user-completed verification inside WebView.
 */
object CookieSyncHelper {

	fun flushForUrl(url: String?, cookieJar: MutableCookieJar? = null) {
		val cm = runCatching { CookieManager.getInstance() }.getOrNull() ?: return
		runCatching { cm.flush() }
		if (url.isNullOrBlank()) return
		val parsed = url.toHttpUrlOrNull() ?: return
		val host = parsed.host.lowercase()
		val targets = linkedSetOf(url)
		if (host.endsWith("qidian.com")) {
			targets += "https://qidian.com/"
			targets += "https://www.qidian.com/"
			targets += "https://m.qidian.com/"
			targets += "https://vipreader.qidian.com/"
		} else if (host.endsWith("manhuarm.com") || host.endsWith("manhuarmmtl.com")) {
			targets += "https://manhuarm.com/"
			targets += "https://manhuarmmtl.com/"
			targets += "https://cdn.manhuarmtl.com/"
		}
		if (cookieJar != null) {
			val collected = linkedMapOf<String, Cookie>()
			for (target in targets) {
				val httpUrl = target.toHttpUrlOrNull() ?: continue
				val raw = runCatching { cm.getCookie(target) }.getOrNull() ?: continue
				raw.split(';').forEach { part ->
					val trimmed = part.trim()
					if (trimmed.isNotEmpty()) {
						Cookie.parse(httpUrl, trimmed)?.let { c ->
							val mirrored = if (host.endsWith("qidian.com")) {
								Cookie.Builder()
									.name(c.name)
									.value(c.value)
									.domain("qidian.com")
									.path(c.path)
									.apply {
										if (c.secure) secure()
										if (c.httpOnly) httpOnly()
									}
									.build()
							} else {
								c
							}
							collected[mirrored.name] = mirrored
						}
					}
				}
			}
			if (collected.isNotEmpty()) {
				val list = collected.values.toList()
				for (target in targets) {
					val httpUrl = target.toHttpUrlOrNull() ?: continue
					runCatching {
						cookieJar.saveFromResponse(httpUrl, list)
					}
				}
			}
		}
		runCatching { cm.flush() }
	}
}
