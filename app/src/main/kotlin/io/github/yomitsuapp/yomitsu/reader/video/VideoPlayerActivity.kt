package io.github.yomitsuapp.yomitsu.reader.video

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.TrackSelectionDialogBuilder
import dagger.hilt.android.AndroidEntryPoint
import io.github.yomitsuapp.parsers.model.Manga
import io.github.yomitsuapp.parsers.model.MangaChapter
import io.github.yomitsuapp.parsers.model.MangaPage
import io.github.yomitsuapp.yomitsu.BuildConfig
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.model.mediaWorld
import io.github.yomitsuapp.yomitsu.core.nav.AppRouter
import io.github.yomitsuapp.yomitsu.core.ui.menu.GlassMenuAction
import io.github.yomitsuapp.yomitsu.core.ui.menu.GlassMenuDialog
import io.github.yomitsuapp.yomitsu.discussion.ui.GlobalDiscussionActivity
import io.github.yomitsuapp.yomitsu.core.nav.MangaIntent
import io.github.yomitsuapp.yomitsu.core.nav.ReaderIntent
import io.github.yomitsuapp.yomitsu.core.parser.MangaDataRepository
import io.github.yomitsuapp.yomitsu.core.parser.MangaRepository
import io.github.yomitsuapp.yomitsu.core.ui.BaseFullscreenActivity
import io.github.yomitsuapp.yomitsu.core.ui.comments.ThreadedCommentItem
import io.github.yomitsuapp.yomitsu.core.ui.comments.ThreadedCommentsSection
import io.github.yomitsuapp.yomitsu.databinding.ActivityVideoPlayerBinding
import io.github.yomitsuapp.yomitsu.history.data.HistoryRepository
import io.github.yomitsuapp.yomitsu.reader.ui.ReaderState
import io.github.yomitsuapp.yomitsu.sourcescore.data.CommunityApi
import io.github.yomitsuapp.yomitsu.sourcescore.data.CommunitySettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

/**
 * Redesigned Watch Screen matching the YoMiTsu v5.0.1 reference layout:
 * - Top embedded Media3 (ExoPlayer) video player
 * - Server Selector Dropdown Pill + `Lights Off` theater dim toggle pill
 * - Download Pill Button opening all scraped download links inside in-app `BrowserActivity`
 * - `Auto-Play Next Episode` toggle switch + `Previous` / `Next Episode` pills
 * - Interactive Episode List with active episode highlight
 * - Shared Multi-User Threaded Comments (`Comments • N`, `✓ Top` / `New`, nested replies, spoiler eye)
 */
@AndroidEntryPoint
@OptIn(UnstableApi::class)
class VideoPlayerActivity : BaseFullscreenActivity<ActivityVideoPlayerBinding>() {

	@Inject
	lateinit var mangaRepositoryFactory: MangaRepository.Factory

	@Inject
	lateinit var mangaDataRepository: MangaDataRepository

	@Inject
	lateinit var historyRepository: HistoryRepository

	@Inject
	lateinit var communityApi: CommunityApi

	@Inject
	lateinit var communitySettings: CommunitySettings

	@Inject
	lateinit var appSettings: io.github.yomitsuapp.yomitsu.core.prefs.AppSettings

	private var aiFloatingButton: View? = null

	private var player: ExoPlayer? = null
	private var trackSelector: DefaultTrackSelector? = null
	private var selectedQualityHeight: Int = QUALITY_AUTO
	private var progressJob: Job? = null
	private var manga: Manga? = null
	private var allChapters: List<MangaChapter> = emptyList()
	private var currentChapter: MangaChapter? = null
	private var servers: List<MangaPage> = emptyList()
	private var downloadLinks: List<MangaPage> = emptyList()
	private var selectedServerIndex: Int = 0
	private var lightsOff: Boolean = false
	private var episodeViewMode: String = "icon" // compact | list | button | icon (4-col grid default)
	private var episodeRangeIndex: Int = 0
	private var sortEpisodesNewestFirst: Boolean = false
	private var browserModeSelected: Boolean = false
	private var shieldUpdater: ((Int, Boolean) -> Unit)? = null
	private var customFullscreenView: View? = null
	private val watchComments = mutableStateListOf<ThreadedCommentItem>()
	private val streamHttp by lazy {
		OkHttpClient.Builder()
			.connectTimeout(8, TimeUnit.SECONDS)
			.readTimeout(10, TimeUnit.SECONDS)
			.followRedirects(true)
			.build()
	}
	private val mobileChromeUa = EpisodeStreamResolver.DEFAULT_MOBILE_UA

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		io.github.yomitsuapp.yomitsu.core.adblock.UBlockAdBlockEngine.ensureInitialized(this)
		window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
		setContentView(ActivityVideoPlayerBinding.inflate(layoutInflater))

		viewBinding.buttonBack.setOnClickListener { finish() }
		initUBlockShieldAndToggle()
		viewBinding.buttonServer.apply {
			isSingleLine = true
			ellipsize = android.text.TextUtils.TruncateAt.MARQUEE
			marqueeRepeatLimit = -1
			isHorizontalFadingEdgeEnabled = true
			isSelected = true
		}
		viewBinding.buttonServer.setOnClickListener(::showServerMenu)
		viewBinding.buttonQuality.setOnClickListener { showQualityPicker() }
		viewBinding.buttonSubtitles.setOnClickListener { showSubtitlePicker() }
		viewBinding.buttonOpenBrowser.setOnClickListener { openCurrentInAppBrowser() }
		viewBinding.buttonOpenBrowserTop.setOnClickListener { openCurrentInAppBrowser() }
		viewBinding.buttonReportBrokenSource.setOnClickListener { reportPlaybackIssue() }
		viewBinding.buttonLightsOff.setOnClickListener { toggleLightsOff() }
		viewBinding.buttonDownload.setOnClickListener { openDownloadInAppBrowser() }
		viewBinding.buttonPrevEpisode.setOnClickListener { stepEpisode(-1) }
		viewBinding.buttonNextEpisode.setOnClickListener { stepEpisode(+1) }
		viewBinding.buttonOpenMatrixRoom.setOnClickListener {
			val m = manga ?: return@setOnClickListener
			val epLabel = currentChapter?.title ?: "Watch"
			startActivity(
				GlobalDiscussionActivity.newIntent(
					this,
					panelId = "series_${m.id}",
					roomTitle = "${m.title} • $epLabel",
				),
			)
		}
		renderEpisodeViewModePills()
		aiFloatingButton = io.github.yomitsuapp.yomitsu.ai.YoMiTsuAiSheetHost.attachFloatingButton(
			activity = this,
			settings = appSettings,
			bottomMarginDp = 76,
			endMarginDp = 12,
		) {
			val m = manga
			io.github.yomitsuapp.ai.AiScreenContext(
				panelName = m?.source?.name ?: "Watch",
				screenName = "Video Player",
				seriesTitle = m?.title,
				altTitle = m?.altTitles?.firstOrNull(),
				sourceName = m?.source?.name,
				pageUrl = m?.publicUrl,
				chapterOrEpisodeTitle = currentChapter?.title,
			)
		}

		systemUiController.setSystemUiVisible(true)
		initPlayer()
		initEmbedWebView()
		loadEpisode()
	}

	override fun onResume() {
		super.onResume()
		aiFloatingButton?.isVisible = appSettings.isAiAssistantEnabled
	}

	@SuppressLint("SetJavaScriptEnabled")
	private fun initEmbedWebView() {
		viewBinding.webViewEmbed.apply {
			setBackgroundColor(Color.BLACK)
			settings.apply {
				javaScriptEnabled = true
				domStorageEnabled = true
				mediaPlaybackRequiresUserGesture = false
				mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
				useWideViewPort = true
				loadWithOverviewMode = true
				userAgentString = mobileChromeUa
			}
			webViewClient = object : WebViewClient() {
				override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
					val url = request?.url?.toString().orEmpty()
					val pageUrl = servers.getOrNull(selectedServerIndex)?.url ?: currentChapter?.url
					if (url.isNotEmpty() && io.github.yomitsuapp.yomitsu.core.adblock.UBlockAdBlockEngine.shouldBlockRequest(url, pageUrl)) {
						val count = io.github.yomitsuapp.yomitsu.core.adblock.UBlockAdBlockEngine.getBlockedCount(pageUrl)
						val active = io.github.yomitsuapp.yomitsu.core.adblock.UBlockAdBlockEngine.state.value.enabled &&
							!io.github.yomitsuapp.yomitsu.core.adblock.UBlockAdBlockEngine.isSiteWhitelisted(pageUrl)
						view?.post { shieldUpdater?.invoke(count, active) }
						return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
					}
					return super.shouldInterceptRequest(view, request)
				}

				override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
					val url = request?.url?.toString().orEmpty()
					val pageUrl = servers.getOrNull(selectedServerIndex)?.url ?: currentChapter?.url
					if (url.isNotEmpty() && io.github.yomitsuapp.yomitsu.core.adblock.UBlockAdBlockEngine.isRedirectBlocked(url, pageUrl)) {
						val count = io.github.yomitsuapp.yomitsu.core.adblock.UBlockAdBlockEngine.getBlockedCount(pageUrl)
						view?.post { shieldUpdater?.invoke(count, true) }
						return true // block popups & ad redirects inside embedded player
					}
					return false
				}

				override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
					super.onPageStarted(view, url, favicon)
					val defuser = io.github.yomitsuapp.yomitsu.core.adblock.UBlockAdBlockEngine.buildEarlyDefuserScript()
					if (defuser.isNotEmpty() && !io.github.yomitsuapp.yomitsu.core.adblock.UBlockAdBlockEngine.isSiteWhitelisted(url)) {
						view?.evaluateJavascript(defuser, null)
					}
				}

				override fun onPageFinished(view: WebView?, url: String?) {
					viewBinding.progressLoading.isVisible = false
					val cosmetic = io.github.yomitsuapp.yomitsu.core.adblock.UBlockAdBlockEngine.buildCosmeticScript()
					if (cosmetic.isNotEmpty() && !io.github.yomitsuapp.yomitsu.core.adblock.UBlockAdBlockEngine.isSiteWhitelisted(url)) {
						view?.evaluateJavascript(cosmetic, null)
					}
				}
			}
			webChromeClient = object : WebChromeClient() {
				override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
					if (view == null) return
					customFullscreenView = view
					(window.decorView as? ViewGroup)?.addView(
						view,
						FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
					)
				}

				override fun onHideCustomView() {
					customFullscreenView?.let { v ->
						(window.decorView as? ViewGroup)?.removeView(v)
					}
					customFullscreenView = null
				}
			}
		}
	}

	override fun onApplyWindowInsets(v: View, insets: WindowInsetsCompat): WindowInsetsCompat {
		val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
		viewBinding.root.updatePadding(top = bars.top, bottom = bars.bottom)
		return insets
	}

	private fun initPlayer(referer: String? = null, origin: String? = null, userAgent: String = mobileChromeUa) {
		player?.release()
		val headers = buildMap {
			if (!referer.isNullOrBlank()) put("Referer", referer)
			if (!origin.isNullOrBlank()) put("Origin", origin)
		}
		val dataSourceFactory = DefaultHttpDataSource.Factory()
			.setUserAgent(userAgent)
			.setAllowCrossProtocolRedirects(true)
			.setDefaultRequestProperties(headers)
		val renderersFactory = DefaultRenderersFactory(this)
			.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
			.setEnableDecoderFallback(true)
		val selector = DefaultTrackSelector(this).also {
			applyQualityConstraint(it, selectedQualityHeight)
		}
		trackSelector = selector
		val exo = ExoPlayer.Builder(this, renderersFactory)
			.setTrackSelector(selector)
			.setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
			.build()
		exo.addListener(
			object : Player.Listener {
				override fun onPlaybackStateChanged(playbackState: Int) {
					viewBinding.progressLoading.isVisible = playbackState == Player.STATE_BUFFERING
					if (playbackState == Player.STATE_ENDED) {
						saveWatchProgress(force = true)
						if (viewBinding.switchAutoPlay.isChecked) {
							stepEpisode(+1)
						}
					}
				}

				override fun onPlayerError(error: PlaybackException) {
					// Seamlessly fall back to in-player ad-blocked embed WebView before showing an error card
					val curr = servers.getOrNull(selectedServerIndex)
					if (curr != null && curr.url.startsWith("http") && !EpisodeStreamResolver.isDirectMediaUrl(curr.url)) {
						loadInEmbedWebView(curr.url, referer)
					} else {
						viewBinding.progressLoading.isVisible = false
						showFallback(error.localizedMessage)
					}
				}
			},
		)
		player = exo
		viewBinding.playerView.player = exo
	}

	private fun applyQualityConstraint(selector: DefaultTrackSelector, targetHeight: Int) {
		val builder = selector.buildUponParameters()
		if (targetHeight == QUALITY_AUTO) {
			builder.clearVideoSizeConstraints()
				.setForceHighestSupportedBitrate(false)
		} else {
			val maxWidth = when (targetHeight) {
				2160 -> 3840
				1440 -> 2560
				1080 -> 1920
				720 -> 1280
				480 -> 854
				else -> 640
			}
			builder.setMinVideoSize(0, 0)
				.setMaxVideoSize(maxWidth, targetHeight)
				.setForceHighestSupportedBitrate(true)
		}
		selector.setParameters(builder)
		viewBinding.buttonQuality.text = qualityShortLabel(targetHeight)
	}

	private fun qualityShortLabel(height: Int): String = when (height) {
		QUALITY_AUTO -> getString(R.string.video_quality_auto)
		2160 -> "4K"
		1440 -> "2K"
		else -> "${height}p"
	}

	private fun showQualityPicker() {
		val availableHeights = buildSet {
			val groups = player?.currentTracks?.groups.orEmpty()
			for (group in groups) {
				if (group.type != C.TRACK_TYPE_VIDEO) continue
				for (i in 0 until group.length) {
					val h = group.getTrackFormat(i).height
					if (h > 0) add(h)
				}
			}
		}
		val options = listOf(
			QUALITY_AUTO to getString(R.string.video_quality_auto),
			2160 to "2160p (4K)",
			1440 to "1440p (2K)",
			1080 to "1080p",
			720 to "720p",
			480 to "480p",
			360 to "360p",
		)
		val world = manga?.mediaWorld
		GlassMenuDialog.show(
			context = this,
			title = getString(R.string.video_quality),
			subtitle = if (availableHeights.isEmpty()) "Set preferred stream resolution" else "Detected heights: ${availableHeights.sortedDescending().joinToString(" / ") { "${it}p" }}",
			illustrationRes = world?.illustrationRes ?: R.drawable.portal_donghua,
			accentHex = world?.accentHex ?: 0xFF38BDF8L,
			secondaryHex = world?.secondaryHex ?: 0xFFF5C542L,
			actions = options.map { (height, label) ->
				val sub = when {
					height == QUALITY_AUTO -> "Adaptive bitrate"
					height in availableHeights -> "Available in stream"
					availableHeights.isNotEmpty() && availableHeights.any { it <= height } -> "Caps up to ${height}p"
					availableHeights.isNotEmpty() -> "Exceeds stream max"
					else -> "Preferred max resolution"
				}
				GlassMenuAction(
					label = label,
					subtitle = sub,
					selected = selectedQualityHeight == height,
					onClick = {
						selectedQualityHeight = height
						trackSelector?.let { applyQualityConstraint(it, height) }
					},
				)
			},
		)
	}

	private fun loadEpisode() {
		val mangaIntent = MangaIntent(intent)
		val requestedChapterId = IntentCompat.getParcelableExtra(intent, ReaderIntent.EXTRA_STATE, ReaderState::class.java)
			?.chapterId?.takeIf { it != 0L }
		lifecycleScope.launch {
			viewBinding.progressLoading.isVisible = true
			viewBinding.fallbackPanel.isVisible = false
			val resolvedManga = withContext(Dispatchers.IO) {
				mangaIntent.manga ?: mangaDataRepository.findMangaById(mangaIntent.mangaId, withChapters = true)
			}
			if (resolvedManga == null) {
				showFallback(getString(R.string.video_playback_error))
				return@launch
			}
			val repo = mangaRepositoryFactory.create(resolvedManga.source)
			val detailed = withContext(Dispatchers.IO) {
				if (resolvedManga.chapters.isNullOrEmpty()) {
					runCatching { repo.getDetails(resolvedManga) }.getOrDefault(resolvedManga)
				} else {
					resolvedManga
				}
			}
			manga = detailed
			allChapters = detailed.chapters.orEmpty()
			val chapter = allChapters.firstOrNull { it.id == requestedChapterId } ?: allChapters.firstOrNull()
			if (chapter == null) {
				showFallback(getString(R.string.no_episodes))
				return@launch
			}
			bindWatchComments(detailed)
			playChapter(chapter)
		}
	}

	private fun playChapter(chapter: MangaChapter) {
		val detailed = manga ?: return
		val repo = mangaRepositoryFactory.create(detailed.source)
		currentChapter = chapter
		viewBinding.textViewSeriesTitle.text = detailed.title
		val epIdx = allChapters.indexOfFirst { it.id == chapter.id }.coerceAtLeast(0)
		viewBinding.textViewEpisodeTitle.text = chapter.title ?: getString(R.string.episode_d_of_d, epIdx + 1, allChapters.size)
		viewBinding.buttonPrevEpisode.isEnabled = epIdx > 0
		viewBinding.buttonNextEpisode.isEnabled = epIdx < allChapters.lastIndex
		renderEpisodesList()

		lifecycleScope.launch {
			viewBinding.progressLoading.isVisible = true
			viewBinding.fallbackPanel.isVisible = false
			val allPages = withContext(Dispatchers.IO) {
				runCatching { repo.getPages(chapter) }.getOrDefault(emptyList())
			}
			// Split extracted download links ("dl:" prefix from yomitsu-parsers) from streaming servers
			val dls = allPages.filter { it.url.startsWith("dl:") }.map { it.copy(url = it.url.removePrefix("dl:")) }
			val streams = allPages.filterNot { it.url.startsWith("dl:") }
			downloadLinks = dls
			servers = if (streams.isNotEmpty()) streams else allPages
			val hasDownload = downloadLinks.isNotEmpty() || servers.any { it.url.contains("download", true) || it.url.contains(".mp4", true) } || chapter.url.startsWith("http")
			viewBinding.buttonDownload.isVisible = hasDownload
			if (servers.isEmpty()) {
				showFallback(getString(R.string.video_playback_error))
				return@launch
			}
			val epLabel = chapter.title ?: "Episode ${epIdx + 1}"
			viewBinding.buttonWatchInBrowserCard.text = "Watch $epLabel in Browser (Secure AdBlock View)"
			viewBinding.buttonWatchInBrowserCard.setOnClickListener { openCurrentInAppBrowser() }
			autoConnectFastestServer()
			startProgressLoop()
		}
	}

	private fun initUBlockShieldAndToggle() {
		val (shieldView, updater) = io.github.yomitsuapp.yomitsu.core.adblock.UBlockShieldDialog.createShieldBadgeView(
			context = this,
			getPageUrl = { servers.getOrNull(selectedServerIndex)?.url ?: currentChapter?.url ?: manga?.publicUrl },
			onRefreshPage = {
				if (viewBinding.webViewEmbed.isVisible) {
					viewBinding.webViewEmbed.reload()
				} else {
					playServer(selectedServerIndex)
				}
			},
			onStateChanged = {
				val url = servers.getOrNull(selectedServerIndex)?.url ?: currentChapter?.url ?: manga?.publicUrl
				val active = io.github.yomitsuapp.yomitsu.core.adblock.UBlockAdBlockEngine.state.value.enabled &&
					!io.github.yomitsuapp.yomitsu.core.adblock.UBlockAdBlockEngine.isSiteWhitelisted(url)
				shieldUpdater?.invoke(io.github.yomitsuapp.yomitsu.core.adblock.UBlockAdBlockEngine.getBlockedCount(url), active)
			},
		)
		shieldUpdater = updater
		viewBinding.ublockShieldSlot.removeAllViews()
		viewBinding.ublockShieldSlot.addView(shieldView)

		val d = resources.displayMetrics.density
		viewBinding.toggleAppBrowser.background = GradientDrawable().apply {
			shape = GradientDrawable.RECTANGLE
			cornerRadius = 999f
			setColor(Color.parseColor("#181626"))
			setStroke((d * 1f).toInt().coerceAtLeast(1), Color.parseColor("#44406A"))
		}
		fun syncToggleUi() {
			viewBinding.toggleModeApp.background = if (!browserModeSelected) {
				GradientDrawable().apply {
					shape = GradientDrawable.RECTANGLE
					cornerRadius = 999f
					setColor(Color.parseColor("#6366F1"))
				}
			} else null
			viewBinding.toggleModeApp.setTextColor(if (!browserModeSelected) Color.WHITE else Color.parseColor("#C7C1D9"))

			viewBinding.toggleModeBrowser.background = if (browserModeSelected) {
				GradientDrawable().apply {
					shape = GradientDrawable.RECTANGLE
					cornerRadius = 999f
					setColor(Color.parseColor("#2CE6C8"))
				}
			} else null
			viewBinding.toggleModeBrowser.setTextColor(if (browserModeSelected) Color.parseColor("#0A0A10") else Color.parseColor("#C7C1D9"))

			viewBinding.buttonWatchInBrowserCard.isVisible = browserModeSelected
			if (browserModeSelected) {
				player?.pause()
			}
		}
		syncToggleUi()
		viewBinding.toggleModeApp.setOnClickListener {
			browserModeSelected = false
			syncToggleUi()
		}
		viewBinding.toggleModeBrowser.setOnClickListener {
			browserModeSelected = true
			syncToggleUi()
		}
	}

	private fun autoConnectFastestServer() {
		if (servers.isEmpty()) return
		val startMs = System.currentTimeMillis()
		val referer = currentChapter?.url?.let { u ->
			if (u.startsWith("http")) u else manga?.publicUrl
		} ?: manga?.publicUrl
		val probeCount = servers.size.coerceAtMost(4)
		lifecycleScope.launch {
			// Race the top 4 servers in parallel with tight OkHttp timeouts to play the fastest direct .m3u8/.mp4 immediately.
			val winner = withContext(Dispatchers.IO) {
				val sem = kotlinx.coroutines.sync.Semaphore(4)
				kotlinx.coroutines.coroutineScope {
					val deferreds = (0 until probeCount).map { idx ->
						val page = servers[idx]
						val label = serverDisplayName(idx, page)
						async {
							sem.withPermit {
								val t0 = System.currentTimeMillis()
								val res = runCatching {
									EpisodeStreamResolver.resolve(
										rawUrl = page.url,
										initialReferer = referer,
										userAgent = mobileChromeUa,
										client = streamHttp,
										serverLabel = label,
									)
								}.getOrNull()
								if (res != null) Triple(idx, res, (System.currentTimeMillis() - t0).coerceAtLeast(1L)) else null
							}
						}
					}
					deferreds.mapNotNull { it.await() }.minByOrNull { it.third }
				}
			}
			if (isFinishing || isDestroyed) return@launch
			if (winner != null) {
				val (idx, resolved, latencyMs) = winner
				selectedServerIndex = idx
				val finalLabel = EpisodeStreamResolver.resolveDisplayLabel(resolved.label ?: servers[idx].preview, resolved.url, idx)
				viewBinding.buttonServer.text = "$finalLabel ▾"
				showFastServerBanner(latencyMs, finalLabel, direct = true)
				playResolvedStream(resolved, referer)
			} else {
				val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
				showFastServerBanner(elapsed, serverDisplayName(0, servers[0]), direct = false)
				playServer(0)
			}
		}
	}

	private fun showFastServerBanner(latencyMs: Long, label: String, direct: Boolean) {
		val d = resources.displayMetrics.density
		viewBinding.fastServerBanner.isVisible = true
		viewBinding.fastServerBanner.background = GradientDrawable().apply {
			shape = GradientDrawable.RECTANGLE
			cornerRadius = 12f * d
			setColor(Color.parseColor(if (direct) "#0B3A26" else "#1E223A"))
			setStroke((d * 1f).toInt().coerceAtLeast(1), Color.parseColor(if (direct) "#2ECC71" else "#6366F1"))
		}
		viewBinding.textViewFastServerStatus.text = if (direct) {
			"● Fast Server Auto-Connected (${latencyMs}ms)"
		} else {
			"● Secure Stream Loaded (${latencyMs}ms)"
		}
		viewBinding.textViewFastServerTag.text = "Server: $label".take(28)
	}

	private fun playResolvedStream(resolved: ResolvedStream, referer: String?) {
		viewBinding.webViewEmbed.stopLoading()
		viewBinding.webViewEmbed.isVisible = false
		viewBinding.playerView.isVisible = true
		initPlayer(referer = resolved.referer ?: referer, origin = resolved.origin, userAgent = resolved.userAgent)
		val mediaItemBuilder = MediaItem.Builder().setUri(resolved.url)
		when (resolved.streamKind) {
			StreamKind.HLS -> mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
			StreamKind.DASH -> mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
			StreamKind.SMOOTH_STREAMING -> mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_SS)
			StreamKind.PROGRESSIVE -> Unit
		}
		player?.apply {
			setMediaItem(mediaItemBuilder.build())
			prepare()
			playWhenReady = !browserModeSelected
		}
	}

	private fun stepEpisode(delta: Int) {
		val current = currentChapter ?: return
		val idx = allChapters.indexOfFirst { it.id == current.id }
		val next = allChapters.getOrNull(idx + delta) ?: return
		playChapter(next)
	}

	private fun playServer(index: Int) {
		val page = servers.getOrNull(index) ?: return
		selectedServerIndex = index
		val serverLabel = serverDisplayName(index, page)
		viewBinding.buttonServer.text = "$serverLabel ▾"
		viewBinding.buttonServer.isSelected = true
		viewBinding.fallbackPanel.isVisible = false
		viewBinding.progressLoading.isVisible = true

		val referer = currentChapter?.url?.let { u ->
			if (u.startsWith("http")) u else manga?.publicUrl
		} ?: manga?.publicUrl

		lifecycleScope.launch {
			val resolved = withContext(Dispatchers.IO) {
				EpisodeStreamResolver.resolve(
					rawUrl = page.url,
					initialReferer = referer,
					userAgent = mobileChromeUa,
					client = streamHttp,
					serverLabel = serverLabel,
				)
			}
			if (isFinishing || isDestroyed || selectedServerIndex != index) return@launch
			if (resolved != null) {
				val finalLabel = EpisodeStreamResolver.resolveDisplayLabel(resolved.label ?: page.preview, resolved.url, index)
				viewBinding.buttonServer.text = "$finalLabel ▾"
				viewBinding.webViewEmbed.stopLoading()
				viewBinding.webViewEmbed.isVisible = false
				viewBinding.playerView.isVisible = true
				initPlayer(referer = resolved.referer ?: referer, origin = resolved.origin, userAgent = resolved.userAgent)
				val mediaItemBuilder = MediaItem.Builder().setUri(resolved.url)
				when (resolved.streamKind) {
					StreamKind.HLS -> mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
					StreamKind.DASH -> mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
					StreamKind.SMOOTH_STREAMING -> mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_SS)
					StreamKind.PROGRESSIVE -> Unit
				}
				player?.apply {
					setMediaItem(mediaItemBuilder.build())
					prepare()
					playWhenReady = true
				}
			} else if (page.url.startsWith("http")) {
				loadInEmbedWebView(page.url, referer)
			} else {
				viewBinding.progressLoading.isVisible = false
				showFallback("Stream unavailable on $serverLabel. Switch servers using the dropdown above.")
			}
		}
	}

	private fun loadInEmbedWebView(url: String, referer: String?) {
		player?.stop()
		viewBinding.playerView.isVisible = false
		viewBinding.fallbackPanel.isVisible = false
		viewBinding.webViewEmbed.isVisible = true
		viewBinding.progressLoading.isVisible = true
		val dmId = EpisodeStreamResolver.extractDailymotionVideoId(url)
		val targetUrl = if (dmId != null) "https://geo.dailymotion.com/player.html?video=$dmId" else url
		val headers = EpisodeStreamResolver.embedHeadersFor(targetUrl, referer)
		viewBinding.webViewEmbed.loadUrl(targetUrl, headers)
	}

	private fun serverDisplayName(idx: Int, page: MangaPage): String =
		EpisodeStreamResolver.resolveDisplayLabel(
			siteLabel = page.preview,
			url = page.url,
			index = idx,
		)

	private fun showServerMenu(anchor: View) {
		val world = manga?.mediaWorld
		GlassMenuDialog.show(
			context = this,
			title = "Select Streaming Server",
			subtitle = "${servers.size} mirror(s) available",
			illustrationRes = world?.illustrationRes ?: R.drawable.portal_donghua,
			accentHex = world?.accentHex ?: 0xFF2ECC71L,
			secondaryHex = world?.secondaryHex ?: 0xFFF5C542L,
			actions = servers.mapIndexed { idx, page ->
				GlassMenuAction(
					label = serverDisplayName(idx, page),
					subtitle = page.url.removePrefix("https://").substringBefore("/"),
					selected = idx == selectedServerIndex,
					onClick = { playServer(idx) },
				)
			},
		)
	}

	private fun renderEpisodeViewModePills() {
		val row = viewBinding.episodeViewModeContainer
		row.removeAllViews()
		val d = resources.displayMetrics.density
		fun dp(v: Int): Int = (v * d).toInt()
		val sortChip = TextView(this).apply {
			text = if (sortEpisodesNewestFirst) "↓ New" else "↑ Old"
			textSize = 10.5f
			setTypeface(typeface, Typeface.BOLD)
			setTextColor(Color.parseColor("#E5DEFF"))
			setPadding(dp(8), dp(4), dp(8), dp(4))
			background = GradientDrawable().apply {
				shape = GradientDrawable.RECTANGLE
				cornerRadius = 999f
				setColor(Color.parseColor("#252238"))
				setStroke(dp(1), Color.parseColor("#6366F1"))
			}
			layoutParams = LinearLayout.LayoutParams(
				ViewGroup.LayoutParams.WRAP_CONTENT,
				ViewGroup.LayoutParams.WRAP_CONTENT,
			).apply { marginEnd = dp(4) }
			setOnClickListener {
				sortEpisodesNewestFirst = !sortEpisodesNewestFirst
				episodeRangeIndex = 0
				renderEpisodeViewModePills()
				renderEpisodesList()
			}
		}
		row.addView(sortChip)
		val modes = listOf("compact" to "Cmp", "list" to "List", "button" to "Btn", "icon" to "Grid")
		modes.forEach { (id, label) ->
			val active = id == episodeViewMode
			val chip = TextView(this).apply {
				text = label
				textSize = 10.5f
				setTypeface(typeface, if (active) Typeface.BOLD else Typeface.NORMAL)
				setTextColor(if (active) Color.parseColor("#0A0A10") else Color.parseColor("#D0C9DF"))
				setPadding(dp(9), dp(4), dp(9), dp(4))
				background = GradientDrawable().apply {
					shape = GradientDrawable.RECTANGLE
					cornerRadius = 999f
					setColor(if (active) Color.parseColor("#38BDF8") else Color.parseColor("#181B2B"))
					setStroke(dp(1), if (active) Color.parseColor("#38BDF8") else Color.parseColor("#3A3D58"))
				}
				layoutParams = LinearLayout.LayoutParams(
					ViewGroup.LayoutParams.WRAP_CONTENT,
					ViewGroup.LayoutParams.WRAP_CONTENT,
				).apply { marginStart = dp(4) }
				setOnClickListener {
					episodeViewMode = id
					renderEpisodeViewModePills()
					renderEpisodesList()
				}
			}
			row.addView(chip)
		}
	}

	private fun toggleLightsOff() {
		lightsOff = !lightsOff
		viewBinding.watchScrollBody.alpha = if (lightsOff) 0.16f else 1.0f
		viewBinding.root.setBackgroundColor(if (lightsOff) Color.BLACK else Color.parseColor("#0D0D12"))
		viewBinding.buttonLightsOff.text = getString(if (lightsOff) R.string.lights_on else R.string.lights_off)
		viewBinding.buttonLightsOff.backgroundTintList = ColorStateList.valueOf(
			Color.parseColor(if (lightsOff) "#F5C542" else "#1E1C2E"),
		)
		viewBinding.buttonLightsOff.setTextColor(Color.parseColor(if (lightsOff) "#0A0A10" else "#FFFFFF"))
	}

	private fun renderEpisodesList() {
		val container = viewBinding.episodesListContainer
		container.removeAllViews()
		viewBinding.textViewEpisodesHeader.text = "Episodes (${allChapters.size})"
		val d = resources.displayMetrics.density
		fun dp(v: Int): Int = (v * d).toInt()
		val currentId = currentChapter?.id
		val accent = manga?.mediaWorld?.accentHex?.toInt() ?: Color.parseColor("#8B5CF6")
		val ordered = if (sortEpisodesNewestFirst) allChapters.reversed() else allChapters
		val chunkSize = 100
		val chunks = ordered.chunked(chunkSize)
		val rangeScroll = viewBinding.episodeRangeTabsScroll
		val rangeRow = viewBinding.episodeRangeTabsContainer
		if (chunks.size > 1) {
			rangeScroll.isVisible = true
			rangeRow.removeAllViews()
			// Auto-jump to chunk containing currently playing episode when chapter changes
			val activeIdx = ordered.indexOfFirst { it.id == currentId }
			if (activeIdx >= 0 && episodeRangeIndex >= chunks.size) {
				episodeRangeIndex = activeIdx / chunkSize
			}
			chunks.forEachIndexed { rIdx, slice ->
				val startNum = rIdx * chunkSize + 1
				val endNum = rIdx * chunkSize + slice.size
				val selected = rIdx == episodeRangeIndex.coerceIn(0, chunks.lastIndex)
				val tab = TextView(this).apply {
					text = "$startNum-$endNum"
					textSize = 11.5f
					setTypeface(typeface, if (selected) Typeface.BOLD else Typeface.NORMAL)
					setTextColor(if (selected) Color.WHITE else Color.parseColor("#B5AFC8"))
					setPadding(dp(12), dp(7), dp(12), dp(7))
					background = GradientDrawable().apply {
						shape = GradientDrawable.RECTANGLE
						cornerRadius = 10f * d
						setColor(if (selected) Color.parseColor("#2A2444") else Color.parseColor("#141522"))
						setStroke(dp(1), if (selected) accent else Color.parseColor("#2A2D42"))
					}
					layoutParams = LinearLayout.LayoutParams(
						ViewGroup.LayoutParams.WRAP_CONTENT,
						ViewGroup.LayoutParams.WRAP_CONTENT,
					).apply { marginEnd = dp(6) }
					setOnClickListener {
						episodeRangeIndex = rIdx
						renderEpisodesList()
					}
				}
				rangeRow.addView(tab)
			}
		} else {
			rangeScroll.isVisible = false
			episodeRangeIndex = 0
		}
		val items = chunks.getOrNull(episodeRangeIndex.coerceIn(0, (chunks.size - 1).coerceAtLeast(0))).orEmpty()
		when (episodeViewMode) {
			"button", "icon" -> {
				val cols = if (episodeViewMode == "icon") 4 else 3
				items.chunked(cols).forEach { chunk ->
					val rowLine = LinearLayout(this).apply {
						orientation = LinearLayout.HORIZONTAL
						layoutParams = LinearLayout.LayoutParams(
							ViewGroup.LayoutParams.MATCH_PARENT,
							ViewGroup.LayoutParams.WRAP_CONTENT,
						).apply { bottomMargin = dp(8) }
					}
					chunk.forEach { ch ->
						val active = ch.id == currentId
						val epNum = ch.title?.let { Regex("(\\d+)").find(it)?.groupValues?.getOrNull(1) } ?: "${items.indexOf(ch) + 1}"
						val btn = TextView(this).apply {
							text = if (episodeViewMode == "icon") "▶ $epNum" else (ch.title ?: "Ep $epNum").take(14)
							textSize = 11.5f
							gravity = Gravity.CENTER
							setTypeface(typeface, if (active) Typeface.BOLD else Typeface.NORMAL)
							setTextColor(if (active) Color.parseColor("#0A0A10") else Color.WHITE)
							setPadding(dp(8), dp(10), dp(8), dp(10))
							background = GradientDrawable().apply {
								shape = GradientDrawable.RECTANGLE
								cornerRadius = 12f * d
								setColor(if (active) accent else Color.parseColor("#181A2A"))
								setStroke(dp(1), if (active) accent else Color.parseColor("#2E3148"))
							}
							layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
								marginEnd = dp(6)
							}
							setOnClickListener { playChapter(ch) }
						}
						rowLine.addView(btn)
					}
					repeat(cols - chunk.size) {
						rowLine.addView(View(this).apply {
							layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
						})
					}
					container.addView(rowLine)
				}
			}
			"compact" -> {
				items.forEachIndexed { idx, ch ->
					val active = ch.id == currentId
					val row = TextView(this).apply {
						text = "${if (active) "▶ " else ""}${ch.title ?: "Episode ${idx + 1}"}"
						textSize = 12.5f
						setTypeface(typeface, if (active) Typeface.BOLD else Typeface.NORMAL)
						setTextColor(if (active) accent else Color.WHITE)
						setPadding(dp(12), dp(8), dp(12), dp(8))
						background = GradientDrawable().apply {
							shape = GradientDrawable.RECTANGLE
							cornerRadius = 10f * d
							setColor(if (active) Color.parseColor("#2A2644") else Color.parseColor("#131522"))
						}
						layoutParams = LinearLayout.LayoutParams(
							ViewGroup.LayoutParams.MATCH_PARENT,
							ViewGroup.LayoutParams.WRAP_CONTENT,
						).apply { bottomMargin = dp(4) }
						setOnClickListener { playChapter(ch) }
					}
					container.addView(row)
				}
			}
			else -> {
				items.forEachIndexed { idx, ch ->
					val active = ch.id == currentId
					val row = LinearLayout(this).apply {
						orientation = LinearLayout.HORIZONTAL
						gravity = Gravity.CENTER_VERTICAL
						setPadding(dp(14), dp(12), dp(14), dp(12))
						background = GradientDrawable().apply {
							shape = GradientDrawable.RECTANGLE
							cornerRadius = 14f * d
							setColor(if (active) Color.parseColor("#3B3560") else Color.parseColor("#161826"))
							setStroke(dp(1), if (active) accent else Color.parseColor("#2A2D42"))
						}
						layoutParams = LinearLayout.LayoutParams(
							ViewGroup.LayoutParams.MATCH_PARENT,
							ViewGroup.LayoutParams.WRAP_CONTENT,
						).apply { bottomMargin = dp(8) }
						setOnClickListener { playChapter(ch) }
					}
					val playIcon = TextView(this).apply {
						text = if (active) "▶" else "▷"
						textSize = 15f
						setTextColor(if (active) Color.WHITE else Color.parseColor("#B5AFC8"))
						layoutParams = LinearLayout.LayoutParams(dp(28), ViewGroup.LayoutParams.WRAP_CONTENT)
					}
					row.addView(playIcon)
					val titleTv = TextView(this).apply {
						text = ch.title ?: "Episode ${idx + 1}"
						textSize = 13.5f
						setTypeface(typeface, if (active) Typeface.BOLD else Typeface.NORMAL)
						setTextColor(Color.WHITE)
						layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
					}
					row.addView(titleTv)
					if (idx == items.lastIndex) {
						row.addView(
							TextView(this).apply {
								text = "NEW"
								textSize = 9.5f
								setTypeface(typeface, Typeface.BOLD)
								setTextColor(Color.parseColor("#0A0A10"))
								setPadding(dp(7), dp(2), dp(7), dp(2))
								background = GradientDrawable().apply {
									shape = GradientDrawable.RECTANGLE
									cornerRadius = 999f
									setColor(Color.parseColor("#2ECC71"))
								}
							},
						)
					}
					container.addView(row)
				}
			}
		}
	}

	private fun bindWatchComments(detailed: Manga) {
		val key = "watch_${detailed.id}"
		val accent = androidx.compose.ui.graphics.Color(detailed.mediaWorld.accentHex)
		watchComments.clear()
		watchComments.addAll(loadWatchComments(key))
		if (watchComments.isEmpty()) {
			watchComments.add(
				ThreadedCommentItem(
					id = "seed_${detailed.id}",
					authorTag = "@shadowknightak:matrix.org",
					body = "Discussing ${detailed.title}. Tap Reply to start a thread or Open Live Matrix Room above!",
					timestamp = "Pinned",
					upVotes = 3,
					avatarRes = R.drawable.ic_emblem_main,
				),
			)
		}
		// Opportunistically fetch real remote comments if community server is configured
		lifecycleScope.launch(Dispatchers.IO) {
			if (communitySettings.isEnabled) {
				runCatching {
					val remote = communityApi.fetchComments(workId = detailed.id.toString(), chapterId = null, sort = "top")
					val mapped = remote.comments.map { dto ->
						ThreadedCommentItem(
							id = dto.id,
							authorTag = dto.author.ifBlank { "Member" },
							body = dto.body,
							timestamp = dto.createdAt.take(10),
							upVotes = dto.up,
							downVotes = dto.down,
							isSpoiler = dto.isSpoiler,
							parentId = dto.parentId,
							fromRemote = true,
						)
					}
					if (mapped.isNotEmpty()) {
						withContext(Dispatchers.Main) {
							watchComments.clear()
							watchComments.addAll(mapped)
						}
					}
				}
			}
		}

		viewBinding.commentsComposeView.setContent {
			ThreadedCommentsSection(
				comments = watchComments.toList(),
				accentColor = accent,
				modifier = Modifier.padding(top = 6.dp),
				onSubmitComment = { body, isSpoiler, parentId ->
					val author = communitySettings.nickname?.let { "$it#yo" } ?: "Viewer#local"
					val item = ThreadedCommentItem(
						id = UUID.randomUUID().toString(),
						authorTag = author,
						body = body,
						timestamp = "Just now",
						isSpoiler = isSpoiler,
						parentId = parentId,
						avatarRes = R.drawable.avatar_hd_anime,
					)
					watchComments.add(item)
					saveWatchComment(key, item)
					if (communitySettings.isEnabled) {
						lifecycleScope.launch(Dispatchers.IO) {
							runCatching {
								communityApi.postComment(
									workId = detailed.id.toString(),
									body = body,
									parentId = parentId,
									chapterId = currentChapter?.id,
									isSpoiler = isSpoiler,
								)
							}
						}
					}
				},
				onVote = { id, delta ->
					val idx = watchComments.indexOfFirst { it.id == id }
					if (idx >= 0) {
						val old = watchComments[idx]
						watchComments[idx] = if (delta > 0) {
							old.copy(upVotes = old.upVotes + 1)
						} else {
							old.copy(downVotes = old.downVotes + 1)
						}
					}
				},
			)
		}
	}

	private fun loadWatchComments(key: String): List<ThreadedCommentItem> {
		val prefs = getSharedPreferences("yomitsu_watch_comments", Context.MODE_PRIVATE)
		return prefs.getStringSet(key, emptySet()).orEmpty().mapNotNull { raw ->
			val parts = raw.split("||")
			if (parts.size < 5) null else ThreadedCommentItem(
				id = parts[0],
				authorTag = parts[1],
				body = parts[2],
				timestamp = parts[3],
				isSpoiler = parts[4] == "1",
				parentId = parts.getOrNull(5)?.takeIf { it.isNotEmpty() },
			)
		}
	}

	private fun saveWatchComment(key: String, item: ThreadedCommentItem) {
		val prefs = getSharedPreferences("yomitsu_watch_comments", Context.MODE_PRIVATE)
		val set = prefs.getStringSet(key, emptySet()).orEmpty().toMutableSet()
		set.add("${item.id}||${item.authorTag}||${item.body}||${item.timestamp}||${if (item.isSpoiler) "1" else "0"}||${item.parentId.orEmpty()}")
		prefs.edit { putStringSet(key, set) }
	}

	private fun showSubtitlePicker() {
		val exo = player ?: return
		TrackSelectionDialogBuilder(this, getString(R.string.subtitles), exo, C.TRACK_TYPE_TEXT)
			.setAllowAdaptiveSelections(false)
			.setShowDisableOption(true)
			.build()
			.show()
	}

	private fun showFallback(message: String?) {
		viewBinding.textViewFallback.text = message ?: getString(R.string.video_playback_error)
		viewBinding.fallbackPanel.isVisible = true
	}

	private fun openCurrentInAppBrowser() {
		val target = servers.getOrNull(selectedServerIndex)?.url ?: currentChapter?.url ?: return
		startActivity(AppRouter.browserIntent(this, target, manga?.source, currentChapter?.title))
	}

	private fun reportPlaybackIssue() {
		val m = manga
		val srv = servers.getOrNull(selectedServerIndex)
		val srvName = srv?.let { serverDisplayName(selectedServerIndex, it) }
		io.github.yomitsuapp.yomitsu.core.reporter.ReportIssueBottomSheet.captureAndShow(
			activity = this,
			context = io.github.yomitsuapp.yomitsu.core.reporter.IssueReportContext(
				category = io.github.yomitsuapp.yomitsu.core.reporter.IssueCategory.BROKEN_SOURCE,
				panelName = m?.mediaWorld?.headerTitle ?: "Watch Screen",
				sourceName = m?.source?.name,
				sourceId = m?.source?.name,
				sourceBaseUrl = srv?.url ?: currentChapter?.url,
				seriesTitle = m?.title,
				seriesUrl = m?.publicUrl,
				chapterOrEpisode = currentChapter?.title,
				serverName = srvName,
				errorMessage = viewBinding.textViewFallback.text?.toString(),
			),
		)
	}

	private fun openDownloadInAppBrowser() {
		if (downloadLinks.size > 1) {
			val world = manga?.mediaWorld
			GlassMenuDialog.show(
				context = this,
				title = "Download Links",
				subtitle = "${downloadLinks.size} extracted mirror(s)",
				illustrationRes = world?.illustrationRes ?: R.drawable.portal_donghua,
				accentHex = 0xFF2ECC71L,
				secondaryHex = 0xFFF5C542L,
				actions = downloadLinks.mapIndexed { idx, dl ->
					GlassMenuAction(
						label = dl.preview?.takeIf { it.isNotBlank() && !it.startsWith("http", true) } ?: "Download Mirror ${idx + 1}",
						subtitle = dl.url.removePrefix("https://").removePrefix("http://").substringBefore("/"),
						iconRes = R.drawable.ic_download,
						onClick = { startActivity(AppRouter.browserIntent(this, dl.url, manga?.source, "Download")) },
					)
				},
			)
			return
		}
		val dl = downloadLinks.firstOrNull()?.url
			?: servers.firstOrNull { it.url.contains("download", true) || it.url.contains(".mp4", true) }?.url
			?: currentChapter?.url ?: return
		startActivity(AppRouter.browserIntent(this, dl, manga?.source, "Download"))
	}

	private fun startProgressLoop() {
		progressJob?.cancel()
		progressJob = lifecycleScope.launch {
			while (isActive) {
				delay(15_000L)
				if (player?.isPlaying == true) {
					saveWatchProgress(force = false)
				}
			}
		}
	}

	private fun saveWatchProgress(force: Boolean) {
		val m = manga ?: return
		val ch = currentChapter ?: return
		val chapters = m.chapters ?: return
		val idx = chapters.indexOfFirst { it.id == ch.id }.takeIf { it >= 0 } ?: 0
		val duration = player?.duration?.takeIf { it > 0L } ?: 1L
		val pos = player?.currentPosition?.coerceAtLeast(0L) ?: 0L
		val epFraction = (pos.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
		val overallPercent = ((idx + epFraction) / chapters.size.coerceAtLeast(1)).coerceIn(0f, 1f)
		lifecycleScope.launch(Dispatchers.IO) {
			runCatching {
				historyRepository.addOrUpdate(
					manga = m,
					chapterId = ch.id,
					page = (pos / 1000L).toInt(),
					scroll = 0,
					percent = overallPercent,
					force = force,
				)
			}
		}
	}

	override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
		val exo = player
		return when (keyCode) {
			android.view.KeyEvent.KEYCODE_SPACE -> {
				if (exo != null) {
					if (exo.isPlaying) exo.pause() else exo.play()
					true
				} else {
					super.onKeyDown(keyCode, event)
				}
			}
			android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> {
				if (exo != null) {
					val target = (exo.currentPosition + 10_000L).coerceAtMost(exo.duration.coerceAtLeast(0L))
					exo.seekTo(target)
					true
				} else {
					super.onKeyDown(keyCode, event)
				}
			}
			android.view.KeyEvent.KEYCODE_DPAD_LEFT -> {
				if (exo != null) {
					exo.seekTo((exo.currentPosition - 10_000L).coerceAtLeast(0L))
					true
				} else {
					super.onKeyDown(keyCode, event)
				}
			}
			android.view.KeyEvent.KEYCODE_F -> {
				toggleLightsOff()
				true
			}
			android.view.KeyEvent.KEYCODE_ESCAPE -> {
				if (lightsOff) {
					toggleLightsOff()
				} else {
					onBackPressedDispatcher.onBackPressed()
				}
				true
			}
			else -> super.onKeyDown(keyCode, event)
		}
	}

	override fun onPause() {
		saveWatchProgress(force = false)
		player?.pause()
		super.onPause()
	}

	override fun onDestroy() {
		progressJob?.cancel()
		player?.release()
		player = null
		runCatching {
			viewBinding.webViewEmbed.stopLoading()
			viewBinding.webViewEmbed.destroy()
		}
		super.onDestroy()
	}

	companion object {
		private const val QUALITY_AUTO = 0
	}
}
