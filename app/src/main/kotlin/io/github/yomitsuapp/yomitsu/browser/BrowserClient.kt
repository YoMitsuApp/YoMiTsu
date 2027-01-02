package io.github.yomitsuapp.yomitsu.browser

import android.graphics.Bitmap
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import io.github.yomitsuapp.yomitsu.core.adblock.UBlockAdBlockEngine
import io.github.yomitsuapp.yomitsu.core.network.cookies.CookieSyncHelper
import java.io.ByteArrayInputStream

open class BrowserClient(
	private val callback: BrowserCallback,
	private val onBlockedCountUpdated: ((Int, String?) -> Unit)? = null,
) : WebViewClient() {

	@Volatile
	private var activePageUrl: String? = null

	override fun shouldInterceptRequest(
		view: WebView?,
		request: WebResourceRequest?,
	): WebResourceResponse? {
		val url = request?.url?.toString().orEmpty()
		if (url.isNotEmpty() && UBlockAdBlockEngine.shouldBlockRequest(url, activePageUrl ?: url)) {
			val hostUrl = activePageUrl ?: url
			val count = UBlockAdBlockEngine.getBlockedCount(hostUrl)
			view?.post { onBlockedCountUpdated?.invoke(count, hostUrl) }
			return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
		}
		return super.shouldInterceptRequest(view, request)
	}

	override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
		val url = request?.url?.toString().orEmpty()
		if (url.isNotEmpty() && UBlockAdBlockEngine.isRedirectBlocked(url, activePageUrl ?: view?.url)) {
			val hostUrl = activePageUrl ?: view?.url
			val count = UBlockAdBlockEngine.getBlockedCount(hostUrl)
			view?.post { onBlockedCountUpdated?.invoke(count, hostUrl) }
			return true
		}
		return false
	}

	override fun onPageFinished(webView: WebView, url: String) {
		super.onPageFinished(webView, url)
		CookieSyncHelper.flushForUrl(url)
		val cosmetic = UBlockAdBlockEngine.buildCosmeticScript()
		if (cosmetic.isNotEmpty() && !UBlockAdBlockEngine.isSiteWhitelisted(url)) {
			runCatching { webView.evaluateJavascript(cosmetic, null) }
		}
		callback.onLoadingStateChanged(isLoading = false)
	}

	override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
		super.onPageStarted(view, url, favicon)
		activePageUrl = url
		if (url != null) {
			UBlockAdBlockEngine.resetCountForPage(url)
			view?.post { onBlockedCountUpdated?.invoke(0, url) }
			val defuser = UBlockAdBlockEngine.buildEarlyDefuserScript()
			if (defuser.isNotEmpty() && !UBlockAdBlockEngine.isSiteWhitelisted(url)) {
				runCatching { view?.evaluateJavascript(defuser, null) }
			}
		}
		callback.onLoadingStateChanged(isLoading = true)
	}

	override fun onPageCommitVisible(view: WebView, url: String) {
		super.onPageCommitVisible(view, url)
		callback.onTitleChanged(view.title.orEmpty(), url)
	}

	override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
		super.doUpdateVisitedHistory(view, url, isReload)
		callback.onHistoryChanged()
	}
}
