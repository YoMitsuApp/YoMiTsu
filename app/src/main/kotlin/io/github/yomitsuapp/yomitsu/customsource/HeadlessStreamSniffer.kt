package io.github.yomitsuapp.yomitsu.customsource

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import io.github.yomitsuapp.parsers.core.ExtractedStream
import io.github.yomitsuapp.parsers.core.StreamExtractor
import io.github.yomitsuapp.yomitsu.reader.video.EpisodeStreamResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Pooled single offscreen headless WebView stream sniffer for **Bot 3 (`Media & Stream Harvester`)**.
 * Intercepts `.m3u8` / `.mpd` / `.mp4` network requests via `shouldInterceptRequest`, blocks ad/tracker
 * hosts via [EpisodeStreamResolver.isAdUrl], and returns captured direct streams without bypassing
 * any anti-bot or challenge gates.
 */
class HeadlessStreamSniffer(private val appContext: Context) {

	private val mutex = Mutex()
	private var pooledWebView: WebView? = null

	@SuppressLint("SetJavaScriptEnabled")
	suspend fun sniffStreams(episodeUrl: String, maxWaitMs: Long = 8_000L): List<ExtractedStream> =
		mutex.withLock {
			val captured = CopyOnWriteArrayList<ExtractedStream>()
			val seen = hashSetOf<String>()
			withContext(Dispatchers.Main) {
				try {
					CookieManager.getInstance().setAcceptCookie(true)
					val wv = pooledWebView ?: WebView(appContext).apply {
						setBackgroundColor(Color.BLACK)
						settings.apply {
							javaScriptEnabled = true
							domStorageEnabled = true
							mediaPlaybackRequiresUserGesture = false
							loadsImagesAutomatically = false
							blockNetworkImage = true
							cacheMode = WebSettings.LOAD_DEFAULT
							mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
							userAgentString = EpisodeStreamResolver.DEFAULT_MOBILE_UA
						}
					}.also { pooledWebView = it }

					wv.webViewClient = object : WebViewClient() {
						override fun shouldInterceptRequest(
							view: WebView?,
							request: WebResourceRequest?,
						): WebResourceResponse? {
							val reqUrl = request?.url?.toString().orEmpty()
							if (reqUrl.isEmpty()) return null
							if (EpisodeStreamResolver.isAdUrl(reqUrl) || StreamExtractor.isAdOrTrackerUrl(reqUrl)) {
								return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
							}
							if (StreamExtractor.isDirectMediaUrl(reqUrl)) {
								synchronized(seen) {
									if (seen.add(reqUrl)) {
										val headers = request?.requestHeaders.orEmpty().ifEmpty {
											mapOf("Referer" to episodeUrl)
										}
										captured += ExtractedStream(
											url = reqUrl,
											label = StreamExtractor.formatHostLabel(reqUrl),
											isDirectMedia = true,
											headers = headers,
										)
									}
								}
							}
							return super.shouldInterceptRequest(view, request)
						}
					}
					wv.loadUrl(episodeUrl, mapOf("Referer" to episodeUrl))
					val deadline = System.currentTimeMillis() + maxWaitMs
					while (System.currentTimeMillis() < deadline && captured.isEmpty()) {
						delay(300L)
					}
					wv.stopLoading()
					wv.loadUrl("about:blank")
				} catch (_: Throwable) {
					// Fail gracefully on headless/WebView-less environments
				}
			}
			captured.toList()
		}

	fun release() {
		runCatching {
			pooledWebView?.stopLoading()
			pooledWebView?.destroy()
			pooledWebView = null
		}
	}
}
