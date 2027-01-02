package io.github.yomitsuapp.yomitsu.details.ui

import android.app.assist.AssistContent
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.text.SpannedString
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.Toast
import androidx.activity.viewModels
import androidx.core.text.buildSpannedString
import androidx.core.text.inSpans
import androidx.core.text.method.LinkMovementMethodCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.core.view.updatePaddingRelative
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.transition.TransitionManager
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.allowRgb565
import coil3.request.crossfade
import coil3.request.lifecycle
import coil3.request.transformations
import coil3.size.Precision
import coil3.transform.RoundedCornersTransformation
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.chip.Chip
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.bookmarks.domain.Bookmark
import io.github.yomitsuapp.yomitsu.core.image.CoilMemoryCacheKey
import io.github.yomitsuapp.yomitsu.core.model.FavouriteCategory
import io.github.yomitsuapp.yomitsu.core.model.LocalMangaSource
import io.github.yomitsuapp.yomitsu.core.model.UnknownMangaSource
import io.github.yomitsuapp.yomitsu.core.model.getSummary
import io.github.yomitsuapp.yomitsu.core.model.getTitle
import io.github.yomitsuapp.yomitsu.core.model.isBookOrNovel
import io.github.yomitsuapp.yomitsu.core.model.isSingleFileBook
import io.github.yomitsuapp.yomitsu.core.db.MangaDatabase
import io.github.yomitsuapp.yomitsu.core.model.isStreamingDomain
import io.github.yomitsuapp.yomitsu.core.model.matchesRelatedSeed
import io.github.yomitsuapp.yomitsu.core.model.mediaDomain
import io.github.yomitsuapp.yomitsu.alerts.data.ReleaseAlertEntity
import io.github.yomitsuapp.yomitsu.alerts.work.ReleaseAlertWorker
import io.github.yomitsuapp.yomitsu.onenovel.data.FollowedAuthorEntity
import io.github.yomitsuapp.yomitsu.onenovel.translation.AutoTranslateBannerController
import io.github.yomitsuapp.yomitsu.onenovel.translation.NovelTranslationMode
import io.github.yomitsuapp.yomitsu.onenovel.translation.NovelTranslationService
import io.github.yomitsuapp.yomitsu.onenovel.translation.TranslatedTextOverlay
import io.github.yomitsuapp.yomitsu.onenovel.translation.TranslationLanguage
import io.github.yomitsuapp.yomitsu.ai.YoMiTsuAiSheetHost
import io.github.yomitsuapp.ai.AiScreenContext
import io.github.yomitsuapp.yomitsu.onenovel.work.AuthorReleaseCheckWorker
import io.github.yomitsuapp.parsers.model.MediaDomain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.github.yomitsuapp.yomitsu.core.model.relatedHeadingResId
import io.github.yomitsuapp.yomitsu.core.model.titleResId
import io.github.yomitsuapp.yomitsu.core.nav.ReaderIntent
import io.github.yomitsuapp.yomitsu.core.nav.router
import io.github.yomitsuapp.yomitsu.core.os.AppShortcutManager
import io.github.yomitsuapp.yomitsu.core.parser.favicon.faviconUri
import io.github.yomitsuapp.yomitsu.core.prefs.AppSettings
import io.github.yomitsuapp.yomitsu.core.prefs.MediaPanelStore
import io.github.yomitsuapp.yomitsu.core.ui.BaseActivity
import io.github.yomitsuapp.yomitsu.core.ui.BaseListAdapter
import io.github.yomitsuapp.yomitsu.core.ui.dialog.buildAlertDialog
import io.github.yomitsuapp.yomitsu.core.ui.image.FaviconDrawable
import io.github.yomitsuapp.yomitsu.core.ui.image.TextDrawable
import io.github.yomitsuapp.yomitsu.core.ui.image.TextViewTarget
import io.github.yomitsuapp.yomitsu.core.ui.list.OnListItemClickListener
import io.github.yomitsuapp.yomitsu.core.ui.sheet.BottomSheetCollapseCallback
import io.github.yomitsuapp.yomitsu.core.ui.util.MenuInvalidator
import io.github.yomitsuapp.yomitsu.core.ui.util.ReversibleActionObserver
import io.github.yomitsuapp.yomitsu.core.ui.widgets.ChipsView
import io.github.yomitsuapp.yomitsu.core.util.FileSize
import io.github.yomitsuapp.yomitsu.core.util.LocaleUtils
import io.github.yomitsuapp.yomitsu.core.util.ext.consume
import io.github.yomitsuapp.yomitsu.core.util.ext.copyToClipboard
import io.github.yomitsuapp.yomitsu.core.util.ext.drawableStart
import io.github.yomitsuapp.yomitsu.core.util.ext.end
import io.github.yomitsuapp.yomitsu.core.util.ext.enqueueWith
import io.github.yomitsuapp.yomitsu.core.util.ext.getQuantityStringSafe
import io.github.yomitsuapp.yomitsu.core.util.ext.isAnimationsEnabled
import io.github.yomitsuapp.yomitsu.core.util.ext.isTextTruncated
import io.github.yomitsuapp.yomitsu.core.util.ext.joinToStringWithLimit
import io.github.yomitsuapp.yomitsu.core.util.ext.mangaSourceExtra
import io.github.yomitsuapp.yomitsu.core.util.ext.observe
import io.github.yomitsuapp.yomitsu.core.util.ext.observeEvent
import io.github.yomitsuapp.yomitsu.core.util.ext.parentView
import io.github.yomitsuapp.yomitsu.core.util.ext.setTooltipCompat
import io.github.yomitsuapp.yomitsu.core.util.ext.start
import io.github.yomitsuapp.yomitsu.core.util.ext.textAndVisible
import io.github.yomitsuapp.yomitsu.core.util.ext.toUriOrNull
import io.github.yomitsuapp.yomitsu.databinding.ActivityDetailsBinding
import io.github.yomitsuapp.yomitsu.databinding.LayoutDetailsTableBinding
import io.github.yomitsuapp.yomitsu.details.data.MangaDetails
import io.github.yomitsuapp.yomitsu.details.data.ReadingTime
import io.github.yomitsuapp.yomitsu.details.service.MangaPrefetchService
import io.github.yomitsuapp.yomitsu.details.ui.model.ChapterListItem
import io.github.yomitsuapp.yomitsu.details.ui.model.HistoryInfo
import io.github.yomitsuapp.yomitsu.details.ui.scrobbling.ScrobblingItemDecoration
import io.github.yomitsuapp.yomitsu.details.ui.scrobbling.ScrollingInfoAdapter
import io.github.yomitsuapp.yomitsu.download.ui.worker.DownloadStartedObserver
import io.github.yomitsuapp.yomitsu.list.domain.ReadingProgress
import io.github.yomitsuapp.yomitsu.list.ui.adapter.ListItemType
import io.github.yomitsuapp.yomitsu.list.ui.adapter.mangaGridItemAD
import io.github.yomitsuapp.yomitsu.list.ui.model.ListModel
import io.github.yomitsuapp.yomitsu.list.ui.model.MangaListModel
import io.github.yomitsuapp.yomitsu.list.ui.size.StaticItemSizeResolver
import io.github.yomitsuapp.yomitsu.main.ui.owners.BottomSheetOwner
import io.github.yomitsuapp.parsers.model.ContentRating
import io.github.yomitsuapp.parsers.model.Manga
import io.github.yomitsuapp.parsers.model.MangaTag
import io.github.yomitsuapp.parsers.util.ifNullOrEmpty
import io.github.yomitsuapp.parsers.util.nullIfEmpty
import io.github.yomitsuapp.parsers.util.toTitleCase
import io.github.yomitsuapp.yomitsu.scrobbling.common.data.TrackingPendingStore
import io.github.yomitsuapp.yomitsu.scrobbling.common.domain.Scrobbler
import io.github.yomitsuapp.yomitsu.scrobbling.common.domain.model.ScrobblingInfo
import io.github.yomitsuapp.yomitsu.scrobbling.common.ui.pending.PendingTrackerMatchSheet
import javax.inject.Inject
import kotlin.math.roundToInt
import com.google.android.material.R as materialR
import io.github.yomitsuapp.yomitsu.sourcescore.ui.CommunityCommentsSheet
import io.github.yomitsuapp.yomitsu.sourcescore.ui.CommunityRatingDelegate
import io.github.yomitsuapp.yomitsu.sourcescore.ui.StarRowBinder
import io.github.yomitsuapp.yomitsu.sourcescore.ui.CommunityNameGate
import androidx.lifecycle.lifecycleScope
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import io.github.yomitsuapp.yomitsu.sourcescore.data.RatingResponse
import io.github.yomitsuapp.yomitsu.suggestions.data.SuggestionLog
import java.util.Locale

@AndroidEntryPoint
class DetailsActivity :
	BaseActivity<ActivityDetailsBinding>(),
	View.OnClickListener,
	View.OnLayoutChangeListener,
	ViewTreeObserver.OnDrawListener,
	ChipsView.OnChipClickListener,
	OnListItemClickListener<Bookmark>,
	SwipeRefreshLayout.OnRefreshListener,
	AuthorSpan.OnAuthorClickListener,
	BottomSheetOwner {

	@Inject
	lateinit var communityRating: CommunityRatingDelegate

	@Inject
	lateinit var communityNameGate: CommunityNameGate

	@Inject
	lateinit var shortcutManager: AppShortcutManager

	@Inject
	lateinit var coil: ImageLoader

	@Inject
	lateinit var settings: AppSettings

	@Inject
	lateinit var mediaPanelStore: MediaPanelStore

	@Inject
	lateinit var suggestionLog: SuggestionLog

	@Inject
	lateinit var trackingPendingStore: TrackingPendingStore

	@Inject
	lateinit var scrobblers: Set<@JvmSuppressWildcards Scrobbler>

	@Inject
	lateinit var mangaDatabase: MangaDatabase

	@Inject
	lateinit var authorCheckScheduler: AuthorReleaseCheckWorker.Scheduler

	@Inject
	lateinit var releaseAlertScheduler: ReleaseAlertWorker.Scheduler

	@Inject
	lateinit var novelTranslationService: NovelTranslationService

	@Inject
	lateinit var sourceHealthRegistryStore: io.github.yomitsuapp.yomitsu.core.health.SourceHealthRegistryStore

	private var pendingCheckedForMangaId: Long = 0L
	private var aiFloatingButton: View? = null
	private var translateBannerController: AutoTranslateBannerController? = null
	private var lastDetailsRaw: MangaDetails? = null

	private val viewModel: DetailsViewModel by viewModels()
	private lateinit var menuProvider: DetailsMenuProvider
	private lateinit var infoBinding: LayoutDetailsTableBinding
	private lateinit var coverBackgroundController: CoverBackgroundController

	override val bottomSheet: View?
		get() = viewBinding.containerBottomSheet

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		if (savedInstanceState == null) {
			// Only set by a tap on a suggestion notification; a recreated screen is not a second opening
			lifecycleScope.launch { suggestionLog.logOpenedFrom(intent) }
		}
		setContentView(ActivityDetailsBinding.inflate(layoutInflater))
		infoBinding = LayoutDetailsTableBinding.bind(viewBinding.root)
		coverBackgroundController = CoverBackgroundController(
			activity = this,
			viewBinding = viewBinding,
			infoBinding = infoBinding,
			coil = coil,
			settings = settings,
		).also { it.attach() }
		translateBannerController = viewBinding.translationBanner?.root?.let { bannerRoot ->
			AutoTranslateBannerController(
				root = bannerRoot,
				translationService = novelTranslationService,
				onTranslateRequested = { sourceKey, detectedLang, targetCode ->
					val d = lastDetailsRaw ?: return@AutoTranslateBannerController
					translateDetailsWithBanner(d, sourceKey, detectedLang, targetCode)
				},
				onShowOriginalRequested = {
					val d = lastDetailsRaw ?: return@AutoTranslateBannerController
					TranslatedTextOverlay.setSourceEnabled(d.toManga().source.name, false)
					viewBinding.textViewTitle.text = d.toManga().title
					viewBinding.textViewDescription.text = d.description.ifNullOrEmpty { getString(R.string.no_description) }
				},
			)
		}
		aiFloatingButton = YoMiTsuAiSheetHost.attachFloatingButton(
			activity = this,
			settings = settings,
			bottomMarginDp = 96,
			endMarginDp = 14,
		) {
			val d = lastDetailsRaw
			val m = d?.toManga() ?: viewModel.getMangaOrNull()
			AiScreenContext(
				panelName = m?.mediaDomain?.name ?: "Main",
				screenName = "Series Details",
				seriesTitle = m?.title,
				altTitle = m?.altTitles?.firstOrNull(),
				sourceName = m?.source?.getTitle(this),
				pageUrl = m?.publicUrl,
				synopsis = d?.description?.toString(),
			)
		}
		configureTransparentAppBar()
		setDisplayHomeAsUp(isEnabled = true, showUpAsClose = false)
		supportActionBar?.setDisplayShowTitleEnabled(false)
		viewBinding.chipFavorite.setOnClickListener(this)
		viewBinding.buttonGlobalTrack?.setOnClickListener {
			val manga = viewModel.getMangaOrNull() ?: return@setOnClickListener
			val added = mediaPanelStore.toggleGlobalTrack(manga.id)
			updateGlobalTrackButton(added)
			Toast.makeText(
				this,
				if (added) "Added to YoMiTsu Tracker" else "Removed from YoMiTsu Tracker",
				Toast.LENGTH_SHORT,
			).show()
		}
		viewBinding.buttonFollowAuthor?.setOnClickListener {
			val manga = viewModel.getMangaOrNull() ?: return@setOnClickListener
			val author = manga.authors.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: return@setOnClickListener
			val id = FollowedAuthorEntity.buildId(manga.source.name, author)
			lifecycleScope.launch {
				val dao = mangaDatabase.getFollowedAuthorsDao()
				val existing = withContext(Dispatchers.IO) { dao.findById(id) }
				if (existing != null) {
					withContext(Dispatchers.IO) { dao.deleteById(id) }
					updateFollowAuthorButton(false)
					Toast.makeText(this@DetailsActivity, "Unfollowed $author", Toast.LENGTH_SHORT).show()
				} else {
					val latestCh = manga.chapters?.lastOrNull()?.title.orEmpty()
					withContext(Dispatchers.IO) {
						dao.upsert(
							FollowedAuthorEntity(
								id = id,
								sourceName = manga.source.name,
								authorName = author,
								authorUrl = manga.publicUrl,
								latestBookTitle = manga.title,
								latestChapterTitle = latestCh,
								lastCheckedAt = System.currentTimeMillis(),
								notificationsEnabled = true,
								hasUnreadUpdate = false,
							),
						)
					}
					authorCheckScheduler.schedulePeriodic()
					updateFollowAuthorButton(true)
					Toast.makeText(this@DetailsActivity, "Following $author for new releases", Toast.LENGTH_SHORT).show()
				}
			}
		}
		viewBinding.buttonAlertRelease?.setOnClickListener {
			val manga = viewModel.getMangaOrNull() ?: return@setOnClickListener
			lifecycleScope.launch {
				val dao = mangaDatabase.getReleaseAlertsDao()
				val existing = withContext(Dispatchers.IO) { dao.findByMangaId(manga.id) }
				if (existing != null && existing.enabled) {
					withContext(Dispatchers.IO) { dao.deleteByMangaId(manga.id) }
					updateAlertReleaseButton(false)
					Snackbar.make(viewBinding.root, R.string.alert_release_disabled_msg, Snackbar.LENGTH_SHORT).show()
				} else {
					val latestCh = manga.chapters?.lastOrNull()
					withContext(Dispatchers.IO) {
						dao.upsert(
							ReleaseAlertEntity(
								mangaId = manga.id,
								sourceName = manga.source.name,
								mediaDomain = manga.mediaDomain.name,
								title = manga.title,
								url = manga.url,
								publicUrl = manga.publicUrl,
								coverUrl = manga.coverUrl,
								lastKnownChapterId = latestCh?.id ?: 0L,
								lastKnownChapterNumber = latestCh?.number ?: 0f,
								lastKnownChapterTitle = latestCh?.title.orEmpty(),
								lastCheckedAt = System.currentTimeMillis(),
								enabled = true,
							),
						)
					}
					releaseAlertScheduler.schedulePeriodic()
					updateAlertReleaseButton(true)
					Snackbar.make(viewBinding.root, R.string.alert_release_enabled_msg, Snackbar.LENGTH_LONG).show()
				}
			}
		}
		infoBinding.textViewLocal.setOnClickListener(this)
		infoBinding.textViewSource.setOnClickListener(this)
		viewBinding.imageViewCover.setOnClickListener(this)
		viewBinding.textViewTitle.setOnClickListener(this)
		viewBinding.buttonDescriptionMore.setOnClickListener(this)
		viewBinding.buttonScrobblingMore.setOnClickListener(this)
		viewBinding.buttonRelatedMore.setOnClickListener(this)
		viewModel.getMangaOrNull()?.let { manga ->
			viewBinding.textViewRelatedTitle.setText(manga.mediaDomain.relatedHeadingResId())
		}
		viewBinding.textViewDescription.addOnLayoutChangeListener(this)
		viewBinding.swipeRefreshLayout.setOnRefreshListener(this)
		viewBinding.textViewDescription.viewTreeObserver.addOnDrawListener(this)
		infoBinding.textViewAuthor.movementMethod = LinkMovementMethodCompat.getInstance()
		viewBinding.textViewDescription.movementMethod = LinkMovementMethodCompat.getInstance()
		viewBinding.chipsTags.onChipClickListener = this
		TitleScrollCoordinator(viewBinding.textViewTitle).attach(viewBinding.scrollView)
		if (settings.isDescriptionExpanded) {
			viewBinding.textViewDescription.maxLines = Int.MAX_VALUE - 1
		}
		viewBinding.containerBottomSheet?.let { sheet ->
			sheet.setOnClickListener(this)
			sheet.addOnLayoutChangeListener(this)
			onBackPressedDispatcher.addCallback(BottomSheetCollapseCallback(sheet))
			BottomSheetBehavior.from(sheet).addBottomSheetCallback(
				DetailsBottomSheetCallback(viewBinding.swipeRefreshLayout, checkNotNull(viewBinding.navbarDim)),
			)
		}

		val appRouter = router
		viewModel.mangaDetails.filterNotNull().observe(this, ::onMangaUpdated)
		// Once per manga, not on every refresh of its details: each bind loads the rating again, and the
		// refreshes land while the first load is still out.
		viewModel.mangaDetails.filterNotNull().distinctUntilChangedBy { it.id }
			.observe(this) {
				bindCommunityRating(it.toManga())
				updateGlobalTrackButton(mediaPanelStore.isGloballyTracked(it.id))
			}
		viewModel.coverUrl.observe(this, ::loadCover)
		viewModel.onMangaRemoved.observeEvent(this, ::onMangaRemoved)
		viewModel.onError
			.filterNot { appRouter.isChapterPagesSheetShown() }
			.observeEvent(this, DetailsErrorObserver(this, viewModel, exceptionResolver))
		viewModel.onActionDone
			.filterNot { appRouter.isChapterPagesSheetShown() }
			.observeEvent(this, ReversibleActionObserver(viewBinding.scrollView))
		combine(viewModel.historyInfo, viewModel.isLoading, ::Pair).observe(this) {
			onHistoryChanged(it.first, it.second)
		}
		viewModel.isLoading.observe(this, ::onLoadingStateChanged)
		viewModel.scrobblingInfo.observe(this, ::onScrobblingInfoChanged)
		viewModel.localSize.observe(this, ::onLocalSizeChanged)
		viewModel.relatedManga.observe(this, ::onRelatedMangaChanged)
		viewModel.favouriteCategories.observe(this, ::onFavoritesChanged)
		val menuInvalidator = MenuInvalidator(this)
		viewModel.isStatsAvailable.observe(this, menuInvalidator)
		viewModel.remoteManga.observe(this, menuInvalidator)
		viewModel.tags.observe(this, ::onTagsChanged)
		viewModel.chapters.observe(this, PrefetchObserver(this))
		viewModel.onDownloadStarted
			.filterNot { appRouter.isChapterPagesSheetShown() }
			.observeEvent(this, DownloadStartedObserver(viewBinding.scrollView))
		menuProvider = DetailsMenuProvider(
			activity = this,
			viewModel = viewModel,
			snackbarHost = viewBinding.scrollView,
			appShortcutManager = shortcutManager,
		)
		addMenuProvider(menuProvider)
		lifecycleScope.launch {
			repeatOnLifecycle(Lifecycle.State.RESUMED) {
				trackingPendingStore.enqueued.collect { match ->
					if (viewModel.getMangaOrNull()?.id == match.mangaId) {
						checkPendingTrackerMatch(match.mangaId)
					}
				}
			}
		}
	}

	override fun onProvideAssistContent(outContent: AssistContent) {
		super.onProvideAssistContent(outContent)
		viewModel.getMangaOrNull()?.publicUrl?.toUriOrNull()?.let { outContent.webUri = it }
	}

	override fun isNsfwContent(): Flow<Boolean> = viewModel.manga.map { it?.contentRating == ContentRating.ADULT }

	override fun onClick(v: View) {
		when (v.id) {
			R.id.textView_source -> {
				val manga = viewModel.getMangaOrNull() ?: return
				router.openList(manga.source, null, null)
			}

			R.id.textView_local -> {
				val manga = viewModel.getMangaOrNull() ?: return
				router.showLocalInfoDialog(manga)
			}

			R.id.chip_favorite -> {
				val manga = viewModel.getMangaOrNull() ?: return
				router.showFavoriteDialog(manga)
			}

			R.id.imageView_cover -> {
				val manga = viewModel.getMangaOrNull() ?: return
				router.openImage(
					url = viewModel.coverUrl.value ?: return,
					source = manga.source,
					preview = CoilMemoryCacheKey.from(viewBinding.imageViewCover),
					anchor = v,
				)
			}

			R.id.button_description_more -> {
				val tv = viewBinding.textViewDescription
				if (tv.context.isAnimationsEnabled) {
					tv.parentView?.let {
						TransitionManager.beginDelayedTransition(it)
					}
				}
				if (tv.maxLines in 1 until Integer.MAX_VALUE) {
					tv.maxLines = Integer.MAX_VALUE
				} else {
					tv.maxLines = resources.getInteger(R.integer.details_description_lines)
				}
			}

			R.id.button_scrobbling_more -> {
				router.showScrobblingSelectorSheet(
					manga = viewModel.getMangaOrNull() ?: return,
					scrobblerService = viewModel.scrobblingInfo.value.firstOrNull()?.scrobbler,
				)
			}

			R.id.button_related_more -> {
				val manga = viewModel.getMangaOrNull() ?: return
				router.openRelated(manga)
			}

			R.id.textView_title -> {
				val manga = viewModel.getMangaOrNull() ?: return
				val title = manga.title.nullIfEmpty() ?: return
				buildAlertDialog(this) {
					setMessage(title)
					setNegativeButton(R.string.close, null)
					setPositiveButton(androidx.preference.R.string.copy) { _, _ ->
						val labelRes = if (manga.isBookOrNovel()) R.string.content_type_book else R.string.content_type_manga
						copyToClipboard(getString(labelRes), title)
					}
				}.show()
			}
		}
	}

	private fun updateGlobalTrackButton(isTracked: Boolean) {
		val btn = viewBinding.buttonGlobalTrack ?: return
		btn.text = getString(
			if (isTracked) R.string.tracked_global else R.string.track_global,
		)
		val bgColor = if (isTracked) Color.parseColor("#2ECC71") else Color.parseColor("#38BDF8")
		btn.backgroundTintList = android.content.res.ColorStateList.valueOf(bgColor)
	}

	private fun updateFollowAuthorButton(isFollowing: Boolean) {
		val btn = viewBinding.buttonFollowAuthor ?: return
		btn.text = getString(if (isFollowing) R.string.following_author_notify else R.string.follow_author_notify)
		val bgColor = if (isFollowing) Color.parseColor("#2ECC71") else Color.parseColor("#F5C542")
		btn.backgroundTintList = android.content.res.ColorStateList.valueOf(bgColor)
	}

	private fun refreshFollowAuthorState(manga: Manga) {
		val btn = viewBinding.buttonFollowAuthor ?: return
		val author = manga.authors.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
		val show = manga.mediaDomain == MediaDomain.NOVEL && author != null
		btn.isVisible = show
		if (!show || author == null) return
		val id = FollowedAuthorEntity.buildId(manga.source.name, author)
		lifecycleScope.launch {
			val existing = withContext(Dispatchers.IO) { mangaDatabase.getFollowedAuthorsDao().findById(id) }
			updateFollowAuthorButton(existing != null)
		}
	}

	private fun updateAlertReleaseButton(isEnabled: Boolean) {
		val btn = viewBinding.buttonAlertRelease ?: return
		btn.text = getString(if (isEnabled) R.string.alert_release_on else R.string.alert_release)
		btn.setIconResource(if (isEnabled) R.drawable.ic_bell_filled else R.drawable.ic_notification)
		if (isEnabled) {
			val purple = Color.parseColor("#8B5CF6")
			btn.backgroundTintList = android.content.res.ColorStateList.valueOf(purple)
			btn.setTextColor(Color.WHITE)
			btn.iconTint = android.content.res.ColorStateList.valueOf(Color.WHITE)
			btn.strokeWidth = 0
		} else {
			btn.backgroundTintList = android.content.res.ColorStateList.valueOf(Color.TRANSPARENT)
			val onSurface = com.google.android.material.color.MaterialColors.getColor(
				btn,
				com.google.android.material.R.attr.colorOnSurface,
				Color.WHITE,
			)
			btn.setTextColor(onSurface)
			btn.iconTint = android.content.res.ColorStateList.valueOf(onSurface)
			btn.strokeWidth = (resources.displayMetrics.density * 1f).toInt().coerceAtLeast(1)
		}
	}

	private fun bindHealthVoteButtons(manga: Manga) {
		val fireBtn = viewBinding.buttonVoteFire ?: return
		val darkBtn = viewBinding.buttonVoteDarkFire ?: return
		val current = sourceHealthRegistryStore.statusOf(manga.source.name)
		styleVoteButton(fireBtn, active = current == io.github.yomitsuapp.parsers.health.SourceHealthStatus.FIRE, activeColor = Color.parseColor("#EA580C"))
		styleVoteButton(darkBtn, active = current == io.github.yomitsuapp.parsers.health.SourceHealthStatus.DARK_FIRE, activeColor = Color.parseColor("#374151"))

		fireBtn.setOnClickListener {
			lifecycleScope.launch {
				val synced = sourceHealthRegistryStore.submitUserVote(
					sourceId = manga.source.name,
					panel = manga.mediaDomain.name,
					status = io.github.yomitsuapp.parsers.health.SourceHealthStatus.FIRE,
					seriesTitle = manga.title,
				)
				styleVoteButton(fireBtn, active = true, activeColor = Color.parseColor("#EA580C"))
				styleVoteButton(darkBtn, active = false, activeColor = Color.parseColor("#374151"))
				val srcLabel = manga.source.name
				val msg = if (synced) "Marked $srcLabel Working globally" else "Marked $srcLabel Working locally"
				Snackbar.make(viewBinding.root, msg, Snackbar.LENGTH_SHORT).show()
			}
		}
		darkBtn.setOnClickListener {
			lifecycleScope.launch {
				val synced = sourceHealthRegistryStore.submitUserVote(
					sourceId = manga.source.name,
					panel = manga.mediaDomain.name,
					status = io.github.yomitsuapp.parsers.health.SourceHealthStatus.DARK_FIRE,
					seriesTitle = manga.title,
				)
				styleVoteButton(fireBtn, active = false, activeColor = Color.parseColor("#EA580C"))
				styleVoteButton(darkBtn, active = true, activeColor = Color.parseColor("#374151"))
				val srcLabel = manga.source.name
				val msg = if (synced) "Marked $srcLabel Not Working globally" else "Marked $srcLabel Not Working locally"
				Snackbar.make(viewBinding.root, msg, Snackbar.LENGTH_SHORT).show()
			}
		}
	}

	private fun styleVoteButton(btn: com.google.android.material.button.MaterialButton, active: Boolean, activeColor: Int) {
		if (active) {
			btn.backgroundTintList = android.content.res.ColorStateList.valueOf(activeColor)
			btn.setTextColor(Color.WHITE)
			btn.strokeWidth = 0
		} else {
			btn.backgroundTintList = android.content.res.ColorStateList.valueOf(Color.TRANSPARENT)
			val onSurface = com.google.android.material.color.MaterialColors.getColor(
				btn,
				com.google.android.material.R.attr.colorOnSurface,
				Color.WHITE,
			)
			btn.setTextColor(onSurface)
			btn.strokeWidth = (resources.displayMetrics.density * 1f).toInt().coerceAtLeast(1)
		}
	}

	private var detailsBrowserMode = false

	private fun bindVideoAppBrowserToggle(manga: Manga, details: MangaDetails) {
		val isVideo = manga.mediaDomain == MediaDomain.ANIME ||
			manga.mediaDomain == MediaDomain.DONGHUA ||
			manga.mediaDomain == MediaDomain.DRAMA
		val container = viewBinding.videoModeContainer ?: return
		container.isVisible = isVideo
		if (!isVideo) return

		val toggleBg = viewBinding.detailsToggleAppBrowser ?: return
		val appBtn = viewBinding.detailsModeApp ?: return
		val browserBtn = viewBinding.detailsModeBrowser ?: return
		val cardBtn = viewBinding.buttonWatchInBrowserDetails ?: return
		val d = resources.displayMetrics.density

		toggleBg.background = android.graphics.drawable.GradientDrawable().apply {
			shape = android.graphics.drawable.GradientDrawable.RECTANGLE
			cornerRadius = 999f
			setColor(Color.parseColor("#181626"))
			setStroke((d * 1f).toInt().coerceAtLeast(1), Color.parseColor("#3B3558"))
		}

		fun syncMode() {
			appBtn.background = if (!detailsBrowserMode) {
				android.graphics.drawable.GradientDrawable().apply {
					shape = android.graphics.drawable.GradientDrawable.RECTANGLE
					cornerRadius = 999f
					setColor(Color.parseColor("#6366F1"))
				}
			} else null
			appBtn.setTextColor(if (!detailsBrowserMode) Color.WHITE else Color.parseColor("#C7C1D9"))

			browserBtn.background = if (detailsBrowserMode) {
				android.graphics.drawable.GradientDrawable().apply {
					shape = android.graphics.drawable.GradientDrawable.RECTANGLE
					cornerRadius = 999f
					setColor(Color.parseColor("#2CE6C8"))
				}
			} else null
			browserBtn.setTextColor(if (detailsBrowserMode) Color.parseColor("#0A0A10") else Color.parseColor("#C7C1D9"))

			val firstEp = details.chapters.values.flatten().firstOrNull()
			val epLabel = firstEp?.title?.takeIf { it.isNotBlank() } ?: "Episode 1"
			cardBtn.text = "Watch $epLabel in Browser (Secure AdBlock View)"
			cardBtn.isVisible = detailsBrowserMode
			cardBtn.setOnClickListener {
				val epUrl = firstEp?.url?.let { raw ->
					if (raw.startsWith("http", true)) raw else manga.publicUrl
				} ?: manga.publicUrl
				startActivity(io.github.yomitsuapp.yomitsu.core.nav.AppRouter.browserIntent(this, epUrl, manga.source, "${manga.title} • $epLabel"))
			}
		}

		syncMode()
		appBtn.setOnClickListener {
			detailsBrowserMode = false
			syncMode()
		}
		browserBtn.setOnClickListener {
			detailsBrowserMode = true
			syncMode()
		}
	}

	private fun refreshAlertReleaseState(manga: Manga) {
		val btn = viewBinding.buttonAlertRelease ?: return
		btn.isVisible = true
		lifecycleScope.launch {
			val existing = withContext(Dispatchers.IO) { mangaDatabase.getReleaseAlertsDao().findByMangaId(manga.id) }
			updateAlertReleaseButton(existing?.enabled == true)
		}
	}

	private fun translateDetailsWithBanner(
		details: MangaDetails,
		sourceKey: String,
		detectedLang: String,
		targetCode: String,
	) {
		val manga = details.toManga()
		val target = TranslationLanguage.fromCode(targetCode)
		val rawTitle = manga.title
		val rawDesc = details.description?.toString().orEmpty()
		val chapterTitles = details.chapters.values.flatten().take(120).mapNotNull { it.title?.takeIf { t -> t.isNotBlank() } }
		translateBannerController?.setTranslating(true)
		lifecycleScope.launch {
			val inputs = buildList {
				if (rawTitle.isNotBlank()) add(rawTitle)
				if (rawDesc.isNotBlank()) add(rawDesc)
				addAll(chapterTitles)
			}
			val translated = novelTranslationService.translateBatch(inputs, detectedLang, target)
			if (isFinishing || isDestroyed) return@launch
			TranslatedTextOverlay.putAll(translated)
			TranslatedTextOverlay.setSourceEnabled(sourceKey, true)
			translateBannerController?.setTranslating(false)
			val trTitle = translated[rawTitle]
			if (!trTitle.isNullOrBlank() && trTitle != rawTitle) {
				viewBinding.textViewTitle.text = trTitle
			}
			val trDesc = translated[rawDesc]
			if (!trDesc.isNullOrBlank() && trDesc != rawDesc) {
				viewBinding.textViewDescription.text = trDesc
			}
		}
	}

	private fun maybeTranslateNovelMetadata(manga: Manga, details: MangaDetails) {
		if (manga.mediaDomain != MediaDomain.NOVEL) return
		val mode = novelTranslationService.readerMode
		if (mode == NovelTranslationMode.ORIGINAL) return
		val rawTitle = manga.title
		val rawDesc = details.description?.toString().orEmpty()
		if (!novelTranslationService.containsCjk(rawTitle) && !novelTranslationService.containsCjk(rawDesc)) return
		lifecycleScope.launch {
			val trTitle = if (novelTranslationService.containsCjk(rawTitle)) {
				novelTranslationService.translateChinese(rawTitle)
			} else {
				rawTitle
			}
			val trDesc = if (novelTranslationService.containsCjk(rawDesc)) {
				novelTranslationService.translateChinese(rawDesc)
			} else {
				rawDesc
			}
			if (isFinishing || isDestroyed) return@launch
			if (trTitle != rawTitle) {
				viewBinding.textViewTitle.text = when (mode) {
					NovelTranslationMode.BILINGUAL -> "$trTitle\n$rawTitle"
					else -> trTitle
				}
			}
			if (trDesc.isNotBlank() && trDesc != rawDesc) {
				viewBinding.textViewDescription.text = when (mode) {
					NovelTranslationMode.BILINGUAL -> "$trDesc\n\n$rawDesc"
					else -> trDesc
				}
			}
		}
	}

	override fun onAuthorClick(author: String) {
		router.showAuthorDialog(author, viewModel.getMangaOrNull()?.source ?: return)
	}

	override fun onChipClick(chip: Chip, data: Any?) {
		val tag = data as? MangaTag ?: return
		router.showTagDialog(tag)
	}

	override fun onItemClick(item: Bookmark, view: View) {
		router.openReader(ReaderIntent.Builder(view.context).bookmark(item).incognito().build())
		Toast.makeText(view.context, R.string.incognito_mode, Toast.LENGTH_SHORT).show()
	}

	override fun onRefresh() {
		viewModel.reload()
	}

	override fun onDraw() {
		viewBinding.run {
			buttonDescriptionMore.isVisible = textViewDescription.maxLines == Int.MAX_VALUE ||
				textViewDescription.isTextTruncated
		}
	}

	override fun onLayoutChange(
		v: View?,
		left: Int,
		top: Int,
		right: Int,
		bottom: Int,
		oldLeft: Int,
		oldTop: Int,
		oldRight: Int,
		oldBottom: Int
	) {
		with(viewBinding) {
			containerBottomSheet?.let { sheet ->
				val peekHeight = BottomSheetBehavior.from(sheet).peekHeight
				if (scrollView.paddingBottom != peekHeight) {
					scrollView.updatePadding(bottom = peekHeight)
				}
			}
		}
	}

	override fun onApplyWindowInsets(v: View, insets: WindowInsetsCompat): WindowInsetsCompat {
		val typeMask = WindowInsetsCompat.Type.systemBars()
		val barsInsets = insets.getInsets(typeMask)
		if (viewBinding.cardChapters != null) {
			// landscape
			viewBinding.cardChapters?.updateLayoutParams<ViewGroup.MarginLayoutParams> {
				topMargin = barsInsets.top + resources.getDimensionPixelOffset(R.dimen.grid_spacing_outer)
				marginEnd = barsInsets.end(v) + resources.getDimensionPixelOffset(R.dimen.side_card_offset)
				bottomMargin = barsInsets.bottom + resources.getDimensionPixelOffset(R.dimen.side_card_offset)
			}
			viewBinding.scrollView.updatePaddingRelative(
				bottom = barsInsets.bottom,
				start = barsInsets.start(v),
			)
			viewBinding.appbar.updatePaddingRelative(
				start = barsInsets.start(v),
			)
			return insets.consume(v, typeMask, bottom = true, end = true)
		} else {
			viewBinding.navbarDim?.updateLayoutParams {
				height = barsInsets.bottom
			}
			return insets
		}
	}

	private fun onFavoritesChanged(categories: Set<FavouriteCategory>) {
		val chip = viewBinding.chipFavorite
		chip.setChipIconResource(if (categories.isEmpty()) R.drawable.ic_heart_outline else R.drawable.ic_heart)
		chip.text = if (categories.isEmpty()) {
			getString(R.string.add_to_favourites)
		} else {
			categories.joinToStringWithLimit(this, FAV_LABEL_LIMIT) { it.title }
		}
	}

	private fun onLocalSizeChanged(size: Long) {
		if (size == 0L) {
			infoBinding.textViewLocal.isVisible = false
			infoBinding.textViewLocalLabel.isVisible = false
		} else {
			infoBinding.textViewLocal.text = FileSize.BYTES.format(this, size)
			infoBinding.textViewLocal.isVisible = true
			infoBinding.textViewLocalLabel.isVisible = true
		}
	}

	private fun onRelatedMangaChanged(related: List<MangaListModel>) {
		val seed = viewModel.getMangaOrNull()
		if (seed != null) {
			viewBinding.textViewRelatedTitle.setText(seed.mediaDomain.relatedHeadingResId())
		}
		val filtered = if (seed != null) {
			related.filter { it.toMangaWithOverride().matchesRelatedSeed(seed) }
		} else {
			related
		}
		if (filtered.isEmpty()) {
			viewBinding.groupRelated.isVisible = false
			return
		}
		val rv = viewBinding.recyclerViewRelated

		@Suppress("UNCHECKED_CAST")
		val adapter = (rv.adapter as? BaseListAdapter<ListModel>) ?: BaseListAdapter<ListModel>()
			.addDelegate(
				ListItemType.MANGA_GRID,
				mangaGridItemAD(
					sizeResolver = StaticItemSizeResolver(resources.getDimensionPixelSize(R.dimen.smaller_grid_width)),
				) { item, view ->
					router.openDetails(item.toMangaWithOverride())
				},
			).also { rv.adapter = it }
		adapter.items = filtered
		viewBinding.groupRelated.isVisible = true
	}

	private fun onLoadingStateChanged(isLoading: Boolean) {
		viewBinding.swipeRefreshLayout.isRefreshing = isLoading
	}

	private fun onScrobblingInfoChanged(scrobblings: List<ScrobblingInfo>) {
		var adapter = viewBinding.recyclerViewScrobbling.adapter as? ScrollingInfoAdapter
		viewBinding.groupScrobbling.isGone = scrobblings.isEmpty()
		if (adapter != null) {
			adapter.items = scrobblings
		} else {
			adapter = ScrollingInfoAdapter(router)
			adapter.items = scrobblings
			viewBinding.recyclerViewScrobbling.adapter = adapter
			viewBinding.recyclerViewScrobbling.addItemDecoration(ScrobblingItemDecoration())
		}
	}

	override fun onResume() {
		super.onResume()
		aiFloatingButton?.isVisible = settings.isAiAssistantEnabled
		viewModel.getMangaOrNull()?.let { checkPendingTrackerMatch(it.id) }
	}

	private fun checkPendingTrackerMatch(mangaId: Long) {
		if (mangaId == 0L || pendingCheckedForMangaId == mangaId) return
		val enabledIds = scrobblers.filter { it.isEnabled }.mapTo(HashSet()) { it.scrobblerService.id }
		val pending = trackingPendingStore.peekForManga(mangaId).firstOrNull { it.serviceId in enabledIds } ?: return
		pendingCheckedForMangaId = mangaId
		PendingTrackerMatchSheet.show(supportFragmentManager, mangaId, pending.serviceId)
	}

	private fun onMangaUpdated(details: MangaDetails) {
		lastDetailsRaw = details
		val manga = details.toManga()
		viewBinding.textViewRelatedTitle.setText(manga.mediaDomain.relatedHeadingResId())
		refreshFollowAuthorState(manga)
		refreshAlertReleaseState(manga)
		bindHealthVoteButtons(manga)
		bindVideoAppBrowserToggle(manga, details)
		translateBannerController?.bind(
			sourceKey = manga.source.name,
			sourceLocale = details.getLocale()?.language,
			sampleText = listOfNotNull(manga.title, details.description?.toString()).joinToString(" "),
		)
		maybeTranslateNovelMetadata(manga, details)
		checkPendingTrackerMatch(manga.id)
		with(viewBinding) {
			textViewTitle.text = manga.title
			// Alternative titles are hidden here. Sources often carry a translation per language, so
			// this ran to several lines of text nobody reads before the header even reaches the
			// favourite button. They are still on the manga object for search and matching.
			textViewSubtitle.textAndVisible = null
			textViewNsfw16.isVisible = manga.contentRating == ContentRating.SUGGESTIVE
			textViewNsfw18.isVisible = manga.contentRating == ContentRating.ADULT
			textViewDescription.text = details.description.ifNullOrEmpty { getString(R.string.no_description) }
		}
		with(infoBinding) {
			val translation = details.getLocale()
			infoBinding.textViewTranslation.textAndVisible = translation?.getDisplayLanguage(translation)
				?.toTitleCase(translation)
			infoBinding.textViewTranslation.drawableStart = translation?.let {
				LocaleUtils.getEmojiFlag(it)
			}?.let {
				TextDrawable.compound(infoBinding.textViewTranslation, it)
			}
			infoBinding.textViewTranslationLabel.isVisible = infoBinding.textViewTranslation.isVisible
			textViewAuthor.textAndVisible = manga.getAuthorsString()
			textViewAuthorLabel.isVisible = textViewAuthor.isVisible
			if (manga.hasRating) {
				ratingBarRating.rating = manga.rating * ratingBarRating.numStars
				ratingBarRating.isVisible = true
				textViewRatingLabel.isVisible = true
			} else {
				ratingBarRating.isVisible = false
				textViewRatingLabel.isVisible = false
			}
			manga.state?.let { state ->
				textViewState.textAndVisible = resources.getString(state.titleResId)
				textViewStateLabel.isVisible = textViewState.isVisible
			} ?: run {
				textViewState.isVisible = false
				textViewStateLabel.isVisible = false
			}

			if (manga.source == LocalMangaSource || manga.source == UnknownMangaSource) {
				textViewSource.isVisible = false
				textViewSourceLabel.isVisible = false
			} else {
				textViewSource.textAndVisible = manga.source.getTitle(this@DetailsActivity)
				textViewSource.setTooltipCompat(manga.source.getSummary(this@DetailsActivity))
				textViewSourceLabel.isVisible = textViewSource.isVisible == true
			}
			val faviconPlaceholderFactory = FaviconDrawable.Factory(R.style.FaviconDrawable_Chip)
			ImageRequest.Builder(this@DetailsActivity)
				.data(manga.source.faviconUri())
				.lifecycle(this@DetailsActivity)
				.crossfade(false)
				.precision(Precision.EXACT)
				.size(resources.getDimensionPixelSize(materialR.dimen.m3_chip_icon_size))
				.target(TextViewTarget(textViewSource, Gravity.START))
				.placeholder(faviconPlaceholderFactory)
				.error(faviconPlaceholderFactory)
				.fallback(faviconPlaceholderFactory)
				.mangaSourceExtra(manga.source)
				.transformations(RoundedCornersTransformation(resources.getDimension(R.dimen.chip_icon_corner)))
				.allowRgb565(true)
				.enqueueWith(coil)
		}
		viewBinding.textViewRelatedTitle.setText(manga.mediaDomain.relatedHeadingResId())
		title = manga.title
		onHistoryChanged(viewModel.historyInfo.value, viewModel.isLoading.value)
		invalidateOptionsMenu()
	}

	private fun onMangaRemoved(manga: Manga) {
		Toast.makeText(
			this,
			getString(R.string._s_deleted_from_local_storage, manga.title),
			Toast.LENGTH_SHORT,
		).show()
		finishAfterTransition()
	}

	private fun onHistoryChanged(info: HistoryInfo, isLoading: Boolean) = with(infoBinding) {
		val manga = viewModel.getMangaOrNull()
		val isStreaming = manga?.source?.isStreamingDomain() == true
		val isBook = !isStreaming && manga?.isBookOrNovel() == true
		val isSingleBook = !isStreaming && manga?.isSingleFileBook() == true
		textViewAuthorLabel.setText(if (isStreaming) R.string.studio else R.string.author)
		textViewTranslationLabel.setText(if (isStreaming) R.string.translation_sub else R.string.translation)
		textViewChaptersLabel.setText(
			when {
				isStreaming -> R.string.episodes
				isSingleBook && info.totalChapters <= 1 -> R.string.book_format
				isBook -> R.string.book_parts
				else -> R.string.chapters
			},
		)
		textViewChapters.text = when {
			isLoading -> getString(R.string.loading_)
			isSingleBook && info.totalChapters <= 1 -> getString(R.string.single_book_file).withEstimatedTime(info.estimatedTime)
			info.currentChapter >= 0 -> getString(
				when {
					isStreaming -> R.string.episode_d_of_d
					isBook -> R.string.part_d_of_d
					else -> R.string.chapter_d_of_d
				},
				info.currentChapter + 1,
				info.totalChapters,
			).withEstimatedTime(info.estimatedTime)

			info.totalChapters == 0 -> getString(
				when {
					isStreaming -> R.string.no_episodes
					isBook -> R.string.no_book_parts
					else -> R.string.no_chapters
				},
			)
			info.totalChapters == -1 -> getString(R.string.error_occurred)
			isBook && info.totalChapters == 1 -> getString(R.string.single_book_file).withEstimatedTime(info.estimatedTime)
			else -> resources.getQuantityStringSafe(
				when {
					isStreaming -> R.plurals.episodes_count
					isBook -> R.plurals.book_parts
					else -> R.plurals.chapters
				},
				info.totalChapters,
				info.totalChapters,
			).withEstimatedTime(info.estimatedTime)
		}
		textViewProgress.textAndVisible = if (info.percent <= 0f) {
			null
		} else {
			val displayPercent = if (ReadingProgress.isCompleted(info.percent)) 100 else (info.percent * 100f).toInt()
			getString(R.string.percent_string_pattern, displayPercent.toString())
		}

		progress.setProgressCompat(
			(progress.max * info.percent.coerceIn(0f, 1f)).roundToInt(),
			true,
		)
		textViewProgressLabel.isVisible = info.history != null
		textViewProgress.isVisible = info.history != null
		progress.isVisible = info.history != null
	}

	private fun onTagsChanged(tags: Collection<ChipsView.ChipModel>) {
		viewBinding.chipsTags.isVisible = tags.isNotEmpty()
		viewBinding.chipsTags.setChips(tags)
	}

	private fun loadCover(imageUrl: String?) {
		viewBinding.imageViewCover.setImageAsync(imageUrl, viewModel.getMangaOrNull())
		loadCoverBackground(imageUrl)
	}

	override fun onDestroy() {
		if (::coverBackgroundController.isInitialized) {
			coverBackgroundController.detach()
		}
		super.onDestroy()
	}

	private fun loadCoverBackground(imageUrl: String?) {
		configureTransparentAppBar()
		coverBackgroundController.bindCover(imageUrl, viewModel.getMangaOrNull()?.source)
	}

	private fun configureTransparentAppBar() {
		viewBinding.appbar.setBackgroundColor(Color.TRANSPARENT)
		viewBinding.appbar.setStatusBarForegroundColor(Color.TRANSPARENT)
		viewBinding.toolbar.setBackgroundColor(Color.TRANSPARENT)
	}

	private fun String.withEstimatedTime(time: ReadingTime?): String {
		if (time == null) {
			return this
		}
		val timeFormatted = time.formatShort(resources)
		return getString(R.string.chapters_time_pattern, this, timeFormatted)
	}

	private fun Manga.getAuthorsString(): SpannedString? {
		if (authors.isEmpty()) {
			return null
		}
		return buildSpannedString {
			authors.forEach { a ->
				if (a.isNotEmpty()) {
					if (isNotEmpty()) {
						append(", ")
					}
					inSpans(AuthorSpan(this@DetailsActivity)) {
						append(a)
					}
				}
			}
		}.nullIfEmpty()
	}

	private class PrefetchObserver(
		private val context: Context,
	) : FlowCollector<List<ChapterListItem>?> {

		private var isCalled = false

		override suspend fun emit(value: List<ChapterListItem>?) {
			if (value.isNullOrEmpty()) {
				return
			}
			if (!isCalled) {
				isCalled = true
				val item = value.find { it.isCurrent } ?: value.first()
				MangaPrefetchService.prefetchPages(context, item.chapter)
			}
		}
	}

	companion object {

		private const val FAV_LABEL_LIMIT = 16
	}
	/**
	 * The one place the details screen touches the community feature.
	 *
	 * Silent by default: with the feature off, the views absent from this layout variant, or the
	 * server unreachable, the row simply does not appear. Nothing here may delay or break reading.
	 */
	private fun bindCommunityRating(manga: Manga) {
		val group = viewBinding.groupCommunityRating ?: return
		val stars = viewBinding.groupCommunityStars ?: return
		val loading = viewBinding.loadingIndicatorCommunity
		if (!communityRating.isAvailable) {
			group.isVisible = false
			// Nothing is being loaded, and nothing would ever come to hide it: it went on turning for good
			loading?.isVisible = false
			return
		}
		val binder = StarRowBinder(
			stars = listOf(
				viewBinding.buttonStar1,
				viewBinding.buttonStar2,
				viewBinding.buttonStar3,
				viewBinding.buttonStar4,
				viewBinding.buttonStar5,
			).mapNotNull { it },
			scope = lifecycleScope,
		) { value ->
			// A rating is published under the user's name, so there has to be one first.
			if (!communityNameGate.ensureNamed(supportFragmentManager)) return@StarRowBinder false
			val updated = communityRating.rate(manga, value)
			if (updated == null) {
				Snackbar.make(
					viewBinding.root,
					R.string.community_rating_failed,
					Snackbar.LENGTH_SHORT,
				).show()
			} else {
				showCommunityRating(updated)
			}
			true
		}

		// Up immediately, in its loading state. Waiting for the round trip meant the row appeared a
		// second or two after everything else and pushed the page around as it landed.
		binder.setEnabled(false)
		loading?.isVisible = true
		group.isVisible = false
		stars.isVisible = false

		// The score is the resting state; the stars are the editor. Five permanent star buttons took
		// a whole row across the screen for something you touch once.
		viewBinding.buttonCommunityRating?.setOnClickListener {
			stars.isVisible = !stars.isVisible
		}

		viewBinding.buttonCommunityComments?.setOnClickListener {
			// The work id is already known once the rating has loaded, so the sheet opens on the tap
			// rather than after a resolve. Only a tap that beats the load takes the slow path.
			val known = resolvedWorkId
			if (known != null) {
				CommunityCommentsSheet.show(supportFragmentManager, known)
				return@setOnClickListener
			}
			lifecycleScope.launch {
				val workId = communityRating.workId(manga)
				if (workId == null) {
					Snackbar.make(
						viewBinding.root,
						R.string.community_comments_unavailable,
						Snackbar.LENGTH_SHORT,
					).show()
				} else {
					resolvedWorkId = workId
					CommunityCommentsSheet.show(supportFragmentManager, workId)
				}
			}
		}
		lifecycleScope.launch {
			val rating = communityRating.load(manga)
			loading?.isVisible = false
			if (rating == null) {
				// Unresolvable or unreachable. The row collapses rather than sitting there broken.
				group.isVisible = false
				return@launch
			}
			resolvedWorkId = communityRating.workId(manga)
			binder.setRating(rating.mine?.toFloat() ?: 0f)
			binder.setEnabled(true)
			showCommunityRating(rating)
			group.isVisible = true
		}
	}

	/** Cached so the Comments button does not have to resolve the work before it can open. */
	private var resolvedWorkId: String? = null

	private fun showCommunityRating(rating: RatingResponse) {
		// The score, and nothing else. How many people voted is not what anyone came to find out.
		viewBinding.buttonCommunityRating?.text = if (rating.count == 0) {
			getString(R.string.community_rating_dash)
		} else {
			String.format(Locale.getDefault(), "%.1f", rating.average)
		}
	}

}
