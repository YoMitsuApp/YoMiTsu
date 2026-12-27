package io.github.yomitsuapp.yomitsu.reader.video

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
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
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
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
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

	private var player: ExoPlayer? = null
	private var progressJob: Job? = null
	private var manga: Manga? = null
	private var allChapters: List<MangaChapter> = emptyList()
	private var currentChapter: MangaChapter? = null
	private var servers: List<MangaPage> = emptyList()
	private var downloadLinks: List<MangaPage> = emptyList()
	private var selectedServerIndex: Int = 0
	private var lightsOff: Boolean = false
	private var episodeViewMode: String = "list" // compact | list | button | icon
	private val watchComments = mutableStateListOf<ThreadedCommentItem>()

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
		setContentView(ActivityVideoPlayerBinding.inflate(layoutInflater))

		viewBinding.buttonBack.setOnClickListener { finish() }
		viewBinding.buttonServer.setOnClickListener(::showServerMenu)
		viewBinding.buttonSubtitles.setOnClickListener { showSubtitlePicker() }
		viewBinding.buttonOpenBrowser.setOnClickListener { openCurrentInAppBrowser() }
		viewBinding.buttonOpenBrowserTop.setOnClickListener { openCurrentInAppBrowser() }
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

		systemUiController.setSystemUiVisible(true)
		initPlayer()
		loadEpisode()
	}

	override fun onApplyWindowInsets(v: View, insets: WindowInsetsCompat): WindowInsetsCompat {
		val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
		viewBinding.root.updatePadding(top = bars.top, bottom = bars.bottom)
		return insets
	}

	private fun initPlayer() {
		val dataSourceFactory = DefaultHttpDataSource.Factory()
			.setUserAgent("YoMiTsu/${BuildConfig.VERSION_NAME} (Android; Media3)")
			.setAllowCrossProtocolRedirects(true)
		val exo = ExoPlayer.Builder(this)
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
					viewBinding.progressLoading.isVisible = false
					showFallback(error.localizedMessage)
				}
			},
		)
		player = exo
		viewBinding.playerView.player = exo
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
			renderServerPills()
			val hasDownload = downloadLinks.isNotEmpty() || servers.any { it.url.contains("download", true) || it.url.contains(".mp4", true) } || chapter.url.startsWith("http")
			viewBinding.buttonDownload.isVisible = hasDownload
			if (servers.isEmpty()) {
				showFallback(getString(R.string.video_playback_error))
				return@launch
			}
			playServer(0)
			startProgressLoop()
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
		renderServerPills()
		viewBinding.fallbackPanel.isVisible = false
		viewBinding.progressLoading.isVisible = true

		val lower = page.url.lowercase()
		val looksDirect = lower.contains(".m3u8") || lower.contains(".mp4") || lower.contains(".mkv") || lower.contains(".webm")
		if (!looksDirect) {
			viewBinding.progressLoading.isVisible = false
			showFallback("Embed stream ($serverLabel). Tap Open in In-App Browser or switch servers.")
			return
		}
		player?.apply {
			setMediaItem(MediaItem.fromUri(page.url))
			prepare()
			playWhenReady = true
		}
	}

	private fun serverDisplayName(idx: Int, page: MangaPage): String = when {
		page.url.contains("dood", true) -> "All Sub Player Dood"
		page.url.contains("streamtape", true) -> "StreamTape HD"
		page.url.contains("vidhide", true) -> "VidHide Fast"
		page.url.contains(".m3u8", true) -> "HLS Server ${idx + 1}"
		page.url.contains(".mp4", true) -> "MP4 Server ${idx + 1}"
		else -> "Server ${idx + 1}"
	}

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

	private fun renderServerPills() {
		val row = viewBinding.serverPillsContainer
		row.removeAllViews()
		val d = resources.displayMetrics.density
		fun dp(v: Int): Int = (v * d).toInt()
		val accent = manga?.mediaWorld?.accentHex?.toInt() ?: Color.parseColor("#38BDF8")
		servers.forEachIndexed { idx, page ->
			val active = idx == selectedServerIndex
			val pill = TextView(this).apply {
				text = serverDisplayName(idx, page)
				textSize = 11f
				setTypeface(typeface, if (active) Typeface.BOLD else Typeface.NORMAL)
				setTextColor(if (active) Color.parseColor("#0A0A10") else Color.WHITE)
				setPadding(dp(12), dp(6), dp(12), dp(6))
				background = GradientDrawable().apply {
					shape = GradientDrawable.RECTANGLE
					cornerRadius = 999f
					setColor(if (active) accent else Color.parseColor("#181B2B"))
					setStroke(dp(1), if (active) accent else Color.parseColor("#3A3D58"))
				}
				layoutParams = LinearLayout.LayoutParams(
					ViewGroup.LayoutParams.WRAP_CONTENT,
					ViewGroup.LayoutParams.WRAP_CONTENT,
				).apply { marginEnd = dp(6) }
				setOnClickListener { playServer(idx) }
			}
			row.addView(pill)
		}
	}

	private fun renderEpisodeViewModePills() {
		val row = viewBinding.episodeViewModeContainer
		row.removeAllViews()
		val d = resources.displayMetrics.density
		fun dp(v: Int): Int = (v * d).toInt()
		val modes = listOf("compact" to "Cmp", "list" to "List", "button" to "Btn", "icon" to "Icon")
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
		val items = allChapters.take(180)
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
						label = "Download Mirror ${idx + 1}",
						subtitle = dl.url.removePrefix("https://").substringBefore("/"),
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

	override fun onPause() {
		saveWatchProgress(force = false)
		player?.pause()
		super.onPause()
	}

	override fun onDestroy() {
		progressJob?.cancel()
		player?.release()
		player = null
		super.onDestroy()
	}
}
