package io.github.yomitsuapp.yomitsu.main.ui

import android.Manifest
import android.app.BackgroundServiceStartNotAllowedException
import android.app.ServiceStartNotAllowedException
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Build
import android.os.Bundle
import android.view.Menu
import android.view.View
import android.view.ViewGroup.MarginLayoutParams
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import io.github.yomitsuapp.yomitsu.core.model.MediaWorld
import io.github.yomitsuapp.yomitsu.main.ui.portal.PortalOverlayActivity
import io.github.yomitsuapp.yomitsu.settings.SettingsActivity
import androidx.appcompat.view.ActionMode
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.Insets
import androidx.annotation.IdRes
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.MenuProvider
import io.github.yomitsuapp.yomitsu.core.icons.AppIconManager
import io.github.yomitsuapp.yomitsu.core.prefs.MediaPanelStore
import io.github.yomitsuapp.yomitsu.core.theme.BrandThemeManager
import io.github.yomitsuapp.yomitsu.core.ui.menu.YoMiTsuMenuSheet
import io.github.yomitsuapp.yomitsu.discussion.ui.GlobalDiscussionActivity
import kotlinx.coroutines.flow.combine
import io.github.yomitsuapp.yomitsu.core.github.AppUpdateRepository
import io.github.yomitsuapp.yomitsu.core.github.AppVersion
import io.github.yomitsuapp.yomitsu.core.github.AutoUpdateModalOverlay
import io.github.yomitsuapp.yomitsu.core.matrix.MatrixClient
import io.github.yomitsuapp.yomitsu.core.onboarding.GlobalOnboardingOverlay
import io.github.yomitsuapp.yomitsu.core.onboarding.OnboardingManager
import io.github.yomitsuapp.yomitsu.core.onboarding.PanelOnboardingBanner
import io.github.yomitsuapp.yomitsu.core.telemetry.AppHealthTelemetryManager
import io.github.yomitsuapp.yomitsu.core.ui.menu.GlassMenuAction
import io.github.yomitsuapp.yomitsu.core.ui.menu.GlassMenuDialog
import io.github.yomitsuapp.yomitsu.core.startup.StartupAnimationEntry
import io.github.yomitsuapp.yomitsu.core.startup.MainPanelReadinessGate
import io.github.yomitsuapp.yomitsu.core.startup.StartupAnimationOverlay
import io.github.yomitsuapp.yomitsu.core.startup.StartupAnimationPrefs
import io.github.yomitsuapp.yomitsu.settings.appearance.BrandCustomizerActivity
import io.github.yomitsuapp.yomitsu.scrobbling.common.ui.unified.UnifiedScrobblingActivity
import io.github.yomitsuapp.yomitsu.main.ui.portal.PortalSwitcherSheet
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.marginBottom
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import androidx.recyclerview.widget.ItemTouchHelper
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.appbar.AppBarLayout.LayoutParams.SCROLL_FLAG_ENTER_ALWAYS
import com.google.android.material.appbar.AppBarLayout.LayoutParams.SCROLL_FLAG_NO_SCROLL
import com.google.android.material.appbar.AppBarLayout.LayoutParams.SCROLL_FLAG_SCROLL
import com.google.android.material.appbar.AppBarLayout.LayoutParams.SCROLL_FLAG_SNAP
import com.google.android.material.search.SearchView
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.backups.ui.periodical.PeriodicalBackupService
import io.github.yomitsuapp.yomitsu.core.exceptions.resolve.SnackbarErrorObserver
import io.github.yomitsuapp.yomitsu.core.nav.router
import io.github.yomitsuapp.yomitsu.core.os.VoiceInputContract
import io.github.yomitsuapp.yomitsu.core.db.MangaDatabase
import io.github.yomitsuapp.yomitsu.core.prefs.AppSettings
import io.github.yomitsuapp.yomitsu.core.prefs.NavItem
import io.github.yomitsuapp.yomitsu.core.ui.BaseActivity
import io.github.yomitsuapp.yomitsu.core.ui.util.FadingAppbarMediator
import io.github.yomitsuapp.yomitsu.core.ui.util.MenuInvalidator
import io.github.yomitsuapp.yomitsu.core.ui.util.OptionsMenuBadgeHelper
import io.github.yomitsuapp.yomitsu.core.ui.widgets.FloatingBottomNavigationView
import io.github.yomitsuapp.yomitsu.core.ui.widgets.SlidingBottomNavigationView
import io.github.yomitsuapp.yomitsu.core.util.ext.consume
import io.github.yomitsuapp.yomitsu.core.util.ext.end
import io.github.yomitsuapp.yomitsu.core.util.ext.observe
import io.github.yomitsuapp.yomitsu.core.util.ext.observeEvent
import io.github.yomitsuapp.yomitsu.core.util.ext.printStackTraceDebug
import io.github.yomitsuapp.yomitsu.core.util.ext.start
import io.github.yomitsuapp.yomitsu.databinding.ActivityMainBinding
import io.github.yomitsuapp.yomitsu.details.service.MangaPrefetchService
import io.github.yomitsuapp.yomitsu.favourites.ui.container.FavouritesContainerFragment
import io.github.yomitsuapp.yomitsu.history.ui.HistoryListFragment
import io.github.yomitsuapp.yomitsu.local.ui.LocalIndexUpdateService
import io.github.yomitsuapp.yomitsu.local.ui.LocalStorageCleanupWorker
import io.github.yomitsuapp.yomitsu.main.ui.owners.AppBarOwner
import io.github.yomitsuapp.yomitsu.main.ui.owners.BottomNavOwner
import io.github.yomitsuapp.parsers.model.Manga
import io.github.yomitsuapp.yomitsu.remotelist.ui.MangaSearchMenuProvider
import io.github.yomitsuapp.yomitsu.search.ui.suggestion.SearchSuggestionItemCallback
import io.github.yomitsuapp.yomitsu.search.ui.suggestion.SearchSuggestionListenerImpl
import io.github.yomitsuapp.yomitsu.search.ui.suggestion.SearchSuggestionMenuProvider
import io.github.yomitsuapp.yomitsu.search.domain.ScreenSearchQuery
import io.github.yomitsuapp.yomitsu.search.ui.suggestion.SearchSuggestionScope
import io.github.yomitsuapp.yomitsu.search.ui.suggestion.SearchSuggestionViewModel
import io.github.yomitsuapp.yomitsu.search.ui.suggestion.adapter.SearchSuggestionAdapter
import javax.inject.Inject
import com.google.android.material.R as materialR
import io.github.yomitsuapp.parsers.util.runCatchingCancellable
import io.github.yomitsuapp.yomitsu.sourcescore.data.CommunityApi
import io.github.yomitsuapp.yomitsu.sourcescore.data.CommunitySettings
import io.github.yomitsuapp.yomitsu.sourcescore.ui.CommunityCommentsSheet
import io.github.yomitsuapp.yomitsu.sourcescore.ui.CommunityOnboardingDialog
import io.github.yomitsuapp.yomitsu.sourcescore.ui.avatar.CommunityAvatarSheet
import io.github.yomitsuapp.yomitsu.sourcescore.domain.CommunityCommentHistoryRepository
import io.github.yomitsuapp.yomitsu.sourcescore.domain.CommunityReplyNotifier
import io.github.yomitsuapp.yomitsu.sourcescore.domain.DonationReminder
import android.animation.ObjectAnimator
import android.view.animation.OvershootInterpolator
import androidx.core.animation.doOnEnd
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import io.github.yomitsuapp.yomitsu.sourcescore.ui.DonationReminderDialog
import io.github.yomitsuapp.yomitsu.sourcescore.ui.SourceScoreSyncWorker
import io.github.yomitsuapp.yomitsu.scrobbling.common.domain.Scrobbler
import io.github.yomitsuapp.yomitsu.scrobbling.common.domain.TrackerBackfillPlanner
import io.github.yomitsuapp.yomitsu.scrobbling.common.ui.backfill.TrackerBackfillPromptDialog
import io.github.yomitsuapp.yomitsu.wrap.domain.WrapAvailability
import io.github.yomitsuapp.yomitsu.wrap.ui.WrapPromoDialogFragment

@AndroidEntryPoint
class MainActivity : BaseActivity<ActivityMainBinding>(), AppBarOwner, BottomNavOwner,
	View.OnClickListener,
	SearchSuggestionItemCallback.SuggestionItemListener,
	MainNavigationDelegate.OnFragmentChangedListener,
	View.OnLayoutChangeListener,
	SearchView.TransitionListener {

	@Inject
	lateinit var communitySettings: CommunitySettings

	@Inject
	lateinit var communityApi: dagger.Lazy<CommunityApi>

	@Inject
	lateinit var sourceScoreSyncScheduler: dagger.Lazy<SourceScoreSyncWorker.Scheduler>

	@Inject
	lateinit var communityReplyNotifier: dagger.Lazy<CommunityReplyNotifier>

	@Inject
	lateinit var commentHistoryRepository: dagger.Lazy<CommunityCommentHistoryRepository>

	@Inject
	lateinit var donationReminder: dagger.Lazy<DonationReminder>

	@Inject
	lateinit var db: dagger.Lazy<MangaDatabase>

	@Inject
	lateinit var settings: AppSettings

	@Inject
	lateinit var scrobblers: dagger.Lazy<Set<@JvmSuppressWildcards Scrobbler>>

	@Inject
	lateinit var backfillPlanner: dagger.Lazy<TrackerBackfillPlanner>

	@Inject
	lateinit var appIconManager: AppIconManager

	@Inject
	lateinit var startupAnimationPrefs: StartupAnimationPrefs

	@Inject
	lateinit var mediaPanelStore: MediaPanelStore

	@Inject
	lateinit var brandThemeManager: BrandThemeManager

	@Inject
	lateinit var onboardingManager: OnboardingManager

	@Inject
	lateinit var appUpdateRepository: dagger.Lazy<AppUpdateRepository>

	@Inject
	lateinit var appHealthTelemetryManager: dagger.Lazy<AppHealthTelemetryManager>

	@Inject
	lateinit var matrixClient: dagger.Lazy<MatrixClient>

	@Inject
	lateinit var customWebsiteManager: dagger.Lazy<io.github.yomitsuapp.yomitsu.customsource.CustomWebsiteManager>

	private var pendingAppIconSplash: Boolean = false
	private var pendingStartupAnim: StartupAnimationEntry? = null
	private var pendingUpdateModal: AppVersion? = null
	private val mainPanelReadinessGate = MainPanelReadinessGate()
	private var pendingNotificationPromptJob: kotlinx.coroutines.Job? = null
	private var nativeSplashBackdrop: View? = null
	@Volatile
	private var isFirstSplashFrameDrawn: Boolean = false

	private val viewModel by viewModels<MainViewModel>()
	private val searchSuggestionViewModel by viewModels<SearchSuggestionViewModel>()

	@Inject
	lateinit var screenSearchQuery: ScreenSearchQuery

	/** Mirrors the filter of the screen currently shown, so the menu can be prepared synchronously. */
	private var activeScreenFilter: String = ""
	private val voiceInputLauncher = registerForActivityResult(VoiceInputContract()) { result ->
		if (result != null) {
			viewBinding.searchView.setText(result)
		}
	}
	private val portalLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
		val data = result.data ?: return@registerForActivityResult
		if (data.getBooleanExtra(PortalOverlayActivity.RESULT_RETURN_HOME, false)) {
			mediaPanelStore.returnHome()
			navigationDelegate.forceSelectTab(R.id.nav_history)
		} else if (data.hasExtra(PortalOverlayActivity.RESULT_WORLD_ID)) {
			navigationDelegate.forceSelectTab(R.id.nav_history)
		}
	}
	private lateinit var navigationDelegate: MainNavigationDelegate
	private lateinit var fadingAppbarMediator: FadingAppbarMediator
	private lateinit var myCommentsBadge: OptionsMenuBadgeHelper
	private var isCommunityEnabled: Boolean = false
	private var unreadRepliesCount: Int = 0
	private var lastSearchBarWidth: Int = 0

	/** How far up from the bottom the floating bar reaches, for the lists to keep clear of. */
	private var floatingNavCover = 0

	override val appBar: AppBarLayout
		get() = viewBinding.appbar

	override val bottomNav: SlidingBottomNavigationView?
		get() = viewBinding.bottomNav

	override fun onCreate(savedInstanceState: Bundle?) {
		val splashScreen = installSplashScreen()
		// Hand off OS splash immediately to our lightweight native splash backdrop (zero black screen wait).
		splashScreen.setKeepOnScreenCondition { false }
		splashScreen.setOnExitAnimationListener { splashViewProvider ->
			runCatching { splashViewProvider.iconView.alpha = 0f }
			runCatching { splashViewProvider.remove() }
		}
		super.onCreate(savedInstanceState)
		setContentView(ActivityMainBinding.inflate(layoutInflater))
		setSupportActionBar(viewBinding.searchBar)
		// What the floating bar covers reaches the lists as part of the bottom inset. See updateContainerBottomMargin
		ViewCompat.setOnApplyWindowInsetsListener(viewBinding.container) { _, insets -> insets.withFloatingNavCover() }

		// Decoupled cold-start splashes: show native backdrop IMMEDIATELY on frame 1 so there is zero black delay.
		pendingAppIconSplash = savedInstanceState == null && startupAnimationPrefs.shouldShowAppIconSplash(isFreshCreate = true)
		pendingStartupAnim = if (savedInstanceState == null) {
			startupAnimationPrefs.resolveForLaunch(
				isFreshCreate = true,
				pairedIconAnimationId = appIconManager.activeIcon.value.id,
			)
		} else null
		if (pendingAppIconSplash || pendingStartupAnim != null) {
			mainPanelReadinessGate.onSplashShown()
			attachNativeSplashBackdrop()
		} else {
			mainPanelReadinessGate.onSplashCompletelyDismissed()
		}

		viewBinding.fab?.setOnClickListener(this)
		viewBinding.navRail?.headerView?.findViewById<View>(R.id.railFab)?.setOnClickListener(this)
		(viewBinding.bottomNav as? FloatingBottomNavigationView)?.apply {
			setNavigationStyle(settings.navigationStyle)
			setOnContinueClickListener {
				viewModel.openLastReader()
			}
			setOnPortalSwitcherClickListener {
				val intent = PortalOverlayActivity.newIntent(this@MainActivity)
				portalLauncher.launch(intent)
				@Suppress("DEPRECATION")
				overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
			}
			setOnDiscussionClickListener {
				val panelId = mediaPanelStore.activeWorld.value?.id ?: BrandThemeManager.PANEL_MAIN
				startActivity(GlobalDiscussionActivity.newIntent(this@MainActivity, panelId))
			}
			setOnAiClickListener {
				val activeWorld = mediaPanelStore.activeWorld.value
				io.github.yomitsuapp.yomitsu.ai.YoMiTsuAiSheetHost.show(this@MainActivity) {
					io.github.yomitsuapp.ai.AiScreenContext(
						panelName = activeWorld?.title ?: "Main",
						screenName = viewBinding.textViewTitle?.text?.toString() ?: "Library",
					)
				}
			}
			setAiButtonVisible(settings.isAiAssistantEnabled)
			setOnAddSourceClickListener {
				val activeWorld = mediaPanelStore.activeWorld.value ?: io.github.yomitsuapp.yomitsu.core.model.MediaWorld.fromDomain(mediaPanelStore.activeDomain.value)
				io.github.yomitsuapp.yomitsu.customsource.CustomWebsiteSheetHost.show(
					activity = this@MainActivity,
					manager = customWebsiteManager.get(),
					activeDomain = activeWorld.mediaDomain,
					activePanelId = activeWorld.id,
					activePanelLabel = activeWorld.shortLabel,
				)
			}
			setOnAnchorBoundsChangedListener { pill, circle, portalX ->
				viewBinding.navAmbientOverlay?.updateAnchorWindowBounds(pill, circle, portalX)
			}
		}
		fadingAppbarMediator =
			FadingAppbarMediator(viewBinding.appbar, viewBinding.layoutSearch ?: viewBinding.searchBar)

		navigationDelegate = MainNavigationDelegate(
			navBar = checkNotNull(bottomNav ?: viewBinding.navRail),
			fragmentManager = supportFragmentManager,
			settings = settings,
		)
		navigationDelegate.onSettingsClick = {
			val activeWorld = mediaPanelStore.activeWorld.value
			val intent = if (activeWorld != null) {
				SettingsActivity.newPanelIntent(this, activeWorld)
			} else {
				Intent(this, SettingsActivity::class.java)
			}
			startActivity(intent)
		}
		navigationDelegate.addOnFragmentChangedListener(this)
		navigationDelegate.onCreate(this, savedInstanceState)
		viewBinding.textViewTitle?.let { tv ->
			navigationDelegate.observeTitle().observe(this) { tv.text = it }
		}

		myCommentsBadge = OptionsMenuBadgeHelper(viewBinding.searchBar, R.id.action_my_comments)
		isCommunityEnabled = communitySettings.isEnabled
		viewBinding.brandLockup?.setOnClickListener {
			portalLauncher.launch(PortalOverlayActivity.newIntent(this@MainActivity))
			@Suppress("DEPRECATION")
			overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
		}
		viewBinding.buttonHamburger?.setOnClickListener {
			YoMiTsuMenuSheet.show(supportFragmentManager)
		}
		viewBinding.buttonOverflowGlass?.setOnClickListener {
			showGlassTopOverflowMenu()
		}

		addMenuProvider(
			MainMenuProvider(
				context = this,
				router = router,
				viewModel = viewModel,
				isCommunityEnabled = { isCommunityEnabled },
				unreadRepliesCount = { unreadRepliesCount },
				canShowMyCommentsInBar = ::canShowMyCommentsInSearchBar,
				onMyCommentsMenuPrepared = { visible, shownInBar, unread ->
					viewBinding.searchBar.post {
						myCommentsBadge.setBadgeVisible(visible && shownInBar && unread > 0)
					}
				},
				onOpenHamburgerMenu = {
					YoMiTsuMenuSheet.show(supportFragmentManager)
				},
				hideBarActions = { viewBinding.topBarRow != null },
			),
		)
		communitySettings.observeEnabled().onEach { enabled ->
			if (isCommunityEnabled != enabled) {
				isCommunityEnabled = enabled
				invalidateOptionsMenu()
			}
		}.launchIn(lifecycleScope)
		viewBinding.searchBar.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
			if (viewBinding.topBarRow != null) {
				hideInlineSearchBarMenu()
			}
			val w = v.width
			if (w != lastSearchBarWidth) {
				lastSearchBarWidth = w
				if (isCommunityEnabled) {
					invalidateOptionsMenu()
				}
			}
		}

		// Push Compose splash composition and heavy BaseApp singletons strictly past frame 1 so the
		// native backdrop paints immediately with zero black-screen stall.
		window.decorView.post {
			if (isFinishing || isDestroyed) return@post
			renderMainOverlays()
			(application as? io.github.yomitsuapp.yomitsu.core.BaseApp)?.triggerDeferredStartup()
			if (!pendingAppIconSplash && pendingStartupAnim == null) {
				isFirstSplashFrameDrawn = true
			}
			lifecycleScope.launch {
				delay(600L)
				if (isFinishing || isDestroyed) return@launch
				runCatching { communityReplyNotifier.get().watchWhileOpen(this@MainActivity) }
				runCatching {
					commentHistoryRepository.get().observeUnreadRepliesCount().onEach { count ->
						if (unreadRepliesCount != count) {
							unreadRepliesCount = count
							invalidateOptionsMenu()
						}
					}.launchIn(lifecycleScope)
				}
				runCatching {
					io.github.yomitsuapp.yomitsu.customsource.CustomWebsiteSheetHost.attachStatusChip(
						activity = this@MainActivity,
						manager = customWebsiteManager.get(),
						onTap = {
							val activeWorld = mediaPanelStore.activeWorld.value ?: io.github.yomitsuapp.yomitsu.core.model.MediaWorld.fromDomain(mediaPanelStore.activeDomain.value)
							io.github.yomitsuapp.yomitsu.customsource.CustomWebsiteSheetHost.show(
								activity = this@MainActivity,
								manager = customWebsiteManager.get(),
								activeDomain = activeWorld.mediaDomain,
								activePanelId = activeWorld.id,
								activePanelLabel = activeWorld.shortLabel,
							)
						},
					)
				}
				delay(1200L)
				if (isFinishing || isDestroyed) return@launch
				runCatching { appHealthTelemetryManager.get().reportStartupTelemetryAsync() }
				runCatching { sourceScoreSyncScheduler.get().schedule() }
				val update = withContext(Dispatchers.IO) {
					runCatching { appUpdateRepository.get().fetchUpdate() }.getOrNull()
				}
				if (update != null && !isFinishing && !isDestroyed) {
					pendingUpdateModal = update
					renderMainOverlays()
				}
			}
		}

		if (savedInstanceState == null) {
			applyTargetWorldFromIntent(intent)
			openCommentsFromNotification(intent)
		}

		val exitCallback = ExitCallback(this, viewBinding.container)
		onBackPressedDispatcher.addCallback(exitCallback)
		onBackPressedDispatcher.addCallback(navigationDelegate)

		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !resources.getBoolean(R.bool.is_predictive_back_enabled)) {
			val legacySearchCallback = SearchViewLegacyBackCallback(viewBinding.searchView)
			viewBinding.searchView.addTransitionListener(legacySearchCallback)
			onBackPressedDispatcher.addCallback(legacySearchCallback)
		}

		if (savedInstanceState == null) {
			onFirstStart()
		}

		viewModel.onOpenReader.observeEvent(this, this::onOpenReader)
		viewModel.onError.observeEvent(this, SnackbarErrorObserver(viewBinding.container, null))
		viewModel.isLoading.observe(this, this::onLoadingStateChanged)
		viewModel.isResumeEnabled.observe(this, this::onResumeEnabledChanged)
		viewModel.feedCounter.observe(this, ::onFeedCounterChanged)
		viewModel.appUpdate.observe(this, MenuInvalidator(this))
		viewModel.isBottomNavPinned.observe(this, ::setNavbarPinned)
		settings.observe(AppSettings.KEY_FLOATING_NAV, AppSettings.KEY_NAV_STYLE).onEach {
			viewBinding.root.requestApplyInsets()
			setNavbarPinned(settings.isNavBarPinned)
		}.launchIn(lifecycleScope)
		// Reactively switch between YoMiTsu Main Panel (5 slots: History • Wiki • [Portal] • Statistics • Settings)
		// and isolated World Panels (5 slots: History • Updates • [Portal] • Sources • Settings)
		// plus the detached circular Discussion button beside the bar.
		lifecycleScope.launch {
			combine(
				mediaPanelStore.activeWorld,
				brandThemeManager.portalShape,
				brandThemeManager.themeVersion,
			) { world, shape, _ -> world to shape }.collect { (world, shape) ->
				val navItems = if (world == null) {
					listOf(NavItem.HISTORY, NavItem.WIKI, NavItem.STATS, NavItem.SETTINGS)
				} else {
					listOf(NavItem.HISTORY, NavItem.UPDATED, NavItem.SOURCES, NavItem.SETTINGS)
				}
				navigationDelegate.applyNavItems(navItems)
				val palette = brandThemeManager.getEffectivePalette(world)
				val emblemRes = world?.emblemRes ?: R.drawable.ic_emblem_main
				(viewBinding.bottomNav as? FloatingBottomNavigationView)?.setBrandAppearance(
					accentHex = palette.primaryHex,
					secondaryHex = palette.secondaryHex,
					portalShape = shape,
					emblemRes = emblemRes,
				)
				viewBinding.navAmbientOverlay?.setBrandColors(
					accent = palette.primaryHex.toInt(),
					secondary = palette.secondaryHex.toInt(),
				)
				viewBinding.searchBar.hint = if (world == null) {
					"Search all…"
				} else {
					"Search…"
				}
				updateHeaderEmblem(world, emblemRes)
				renderPanelOnboardingBanner(world)
			}
		}
		searchSuggestionViewModel.isIncognitoModeEnabled.observe(this, this::onIncognitoModeChanged)
		viewBinding.bottomNav?.addOnLayoutChangeListener(this)
		viewBinding.searchView.addTransitionListener(this)
		viewBinding.searchView.addTransitionListener(exitCallback)
		initSearch()
	}

	private fun updateHeaderEmblem(world: MediaWorld?, iconRes: Int) {
		val standaloneImg = viewBinding.imageViewPanelEmblem
		val standaloneTitle = viewBinding.textViewPanelBrand
		if (standaloneImg != null && standaloneTitle != null) {
			// Main Panel uses borderless yomitsu_logo_hd inside the circular pill so zero rounded-square edges clip
			standaloneImg.setImageResource(if (world == null) R.drawable.yomitsu_logo_hd else iconRes)
			standaloneImg.scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
			standaloneImg.clipToOutline = true
			standaloneImg.outlineProvider = object : android.view.ViewOutlineProvider() {
				override fun getOutline(view: View, outline: android.graphics.Outline) {
					outline.setOval(0, 0, view.width, view.height)
				}
			}
			standaloneImg.clearColorFilter()
			androidx.core.widget.ImageViewCompat.setImageTintList(standaloneImg, null)
			standaloneTitle.text = world?.shortLabel ?: "YoMiTsu"
			viewBinding.searchBar.navigationIcon = ContextCompat.getDrawable(this, R.drawable.ic_text_search)
			hideInlineSearchBarMenu()
			return
		}
		val px = (28f * resources.displayMetrics.density).toInt().coerceAtLeast(24)
		val raw = ContextCompat.getDrawable(this@MainActivity, iconRes) ?: return
		val bmp = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
		val canvas = android.graphics.Canvas(bmp)
		val clipPath = android.graphics.Path().apply {
			addRoundRect(0f, 0f, px.toFloat(), px.toFloat(), px * 0.28f, px * 0.28f, android.graphics.Path.Direction.CW)
		}
		canvas.clipPath(clipPath)
		raw.setBounds(0, 0, px, px)
		raw.draw(canvas)
		val iconDrawable = android.graphics.drawable.BitmapDrawable(resources, bmp)
		viewBinding.searchBar.navigationIcon = iconDrawable
		viewBinding.searchBar.setNavigationOnClickListener {
			portalLauncher.launch(PortalOverlayActivity.newIntent(this@MainActivity))
		}
	}

	override fun onPrepareOptionsMenu(menu: Menu): Boolean {
		val result = super.onPrepareOptionsMenu(menu)
		if (viewBinding.topBarRow != null) {
			hideInlineSearchBarMenu()
		}
		return result
	}

	private fun hideInlineSearchBarMenu() {
		viewBinding.searchBar.menu.clear()
		for (i in 0 until viewBinding.searchBar.childCount) {
			val child = viewBinding.searchBar.getChildAt(i)
			if (child is androidx.appcompat.widget.ActionMenuView) {
				child.visibility = View.GONE
			}
		}
	}

	private fun showGlassTopOverflowMenu() {
		val world = mediaPanelStore.activeWorld.value
		val palette = brandThemeManager.getEffectivePalette(world)
		val illus = brandThemeManager.getIllustrationForWorld(world)
		val panelName = world?.headerTitle ?: "YoMiTsu"
		val actions = buildList {
			add(
				GlassMenuAction(
					label = "List Options & View Mode",
					subtitle = "Card, Grid, Compact, Sort & Incognito",
					iconRes = R.drawable.ic_grid,
					onClick = { YoMiTsuMenuSheet.show(supportFragmentManager) },
				),
			)
			if (world == null) {
				add(
					GlassMenuAction(
						label = "Statistics",
						subtitle = "Per-panel reading & watching analytics",
						iconRes = R.drawable.ic_chart,
						onClick = { openNavTab(R.id.nav_stats) },
					),
				)
			}
			add(
				GlassMenuAction(
					label = "YoMiTsu Tracker",
					subtitle = "MAL, AniList, Kitsu, ComicK & more",
					iconRes = R.drawable.avatar_hd_tracker,
					tintIcon = false,
					onClick = { startActivity(Intent(this@MainActivity, UnifiedScrobblingActivity::class.java)) },
				),
			)
			add(
				GlassMenuAction(
					label = "Logo & Brand Studio",
					subtitle = "Portal shape, colors & RGB/Hex",
					iconRes = R.drawable.ic_emblem_main,
					tintIcon = false,
					onClick = { startActivity(Intent(this@MainActivity, BrandCustomizerActivity::class.java)) },
				),
			)
			add(
				GlassMenuAction(
					label = "Check for Updates",
					subtitle = "Current: v${io.github.yomitsuapp.yomitsu.BuildConfig.VERSION_NAME}",
					iconRes = R.drawable.ic_app_update,
					onClick = {
						lifecycleScope.launch {
							val latest = withContext(Dispatchers.IO) { runCatching { appUpdateRepository.get().fetchUpdate() }.getOrNull() }
							if (latest != null) {
								pendingUpdateModal = latest
								renderMainOverlays()
							} else {
								android.widget.Toast.makeText(
									this@MainActivity,
									"You are on the latest version (v${io.github.yomitsuapp.yomitsu.BuildConfig.VERSION_NAME})",
									android.widget.Toast.LENGTH_SHORT,
								).show()
							}
						}
					},
				),
			)
			add(
				GlassMenuAction(
					label = if (world == null) "Settings" else "${world.shortLabel} Settings",
					subtitle = if (world == null) "Global preferences & full controls" else "Scoped to ${world.headerTitle}",
					iconRes = R.drawable.ic_settings,
					onClick = {
						val intent = if (world != null) SettingsActivity.newPanelIntent(this@MainActivity, world)
						else Intent(this@MainActivity, SettingsActivity::class.java)
						startActivity(intent)
					},
				),
			)
		}
		GlassMenuDialog.show(
			context = this,
			title = "$panelName Options",
			subtitle = "v${io.github.yomitsuapp.yomitsu.BuildConfig.VERSION_NAME} • Instant apply",
			illustrationRes = illus,
			accentHex = palette.primaryHex,
			secondaryHex = palette.secondaryHex,
			actions = actions,
		)
	}

	private fun attachNativeSplashBackdrop() {
		val root = viewBinding.root as? android.view.ViewGroup ?: return
		if (nativeSplashBackdrop != null) return
		val density = resources.displayMetrics.density
		val container = android.widget.FrameLayout(this).apply {
			setBackgroundColor(android.graphics.Color.parseColor("#07060E"))
			elevation = 23f * density
			isClickable = true
			isFocusable = true
		}
		val anim = pendingStartupAnim
		if (anim != null && !pendingAppIconSplash) {
			val img = android.widget.ImageView(this).apply {
				scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
				setImageResource(anim.drawableRes)
			}
			container.addView(
				img,
				android.widget.FrameLayout.LayoutParams(
					android.view.ViewGroup.LayoutParams.MATCH_PARENT,
					android.view.ViewGroup.LayoutParams.MATCH_PARENT,
				),
			)
		} else {
			val sizePx = (132f * density).toInt()
			val img = android.widget.ImageView(this).apply {
				scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
				setImageResource(appIconManager.activeIcon.value.previewRes)
				clipToOutline = true
				outlineProvider = object : android.view.ViewOutlineProvider() {
					override fun getOutline(view: View, outline: android.graphics.Outline) {
						outline.setRoundRect(0, 0, view.width, view.height, 30f * density)
					}
				}
			}
			container.addView(
				img,
				android.widget.FrameLayout.LayoutParams(sizePx, sizePx, android.view.Gravity.CENTER),
			)
		}
		root.addView(
			container,
			android.view.ViewGroup.LayoutParams(
				android.view.ViewGroup.LayoutParams.MATCH_PARENT,
				android.view.ViewGroup.LayoutParams.MATCH_PARENT,
			),
		)
		nativeSplashBackdrop = container
	}

	private fun dismissNativeSplashBackdrop() {
		val view = nativeSplashBackdrop ?: return
		nativeSplashBackdrop = null
		view.animate()
			.alpha(0f)
			.setDuration(120L)
			.withEndAction {
				(view.parent as? android.view.ViewGroup)?.removeView(view)
			}
			.start()
	}

	private fun renderMainOverlays() {
		val host = viewBinding.overlayHostCompose ?: return
		val showIconSplash = pendingAppIconSplash
		val anim = if (!showIconSplash) pendingStartupAnim else null
		val showGlobalOnboarding = !showIconSplash && anim == null && !onboardingManager.globalCompleted.value
		val update = if (!showIconSplash && anim == null && !showGlobalOnboarding) pendingUpdateModal else null
		if (!showIconSplash && anim == null && !showGlobalOnboarding && update == null) {
			dismissNativeSplashBackdrop()
			host.visibility = View.GONE
			host.setContent {}
			return
		}
		host.visibility = View.VISIBLE
		host.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
		host.setContent {
			when {
				showIconSplash -> io.github.yomitsuapp.yomitsu.core.startup.AppIconSplashOverlay(
					icon = appIconManager.activeIcon.value,
					reduceMotion = startupAnimationPrefs.config.value.reduceMotion,
					onFirstFrameDrawn = {
						isFirstSplashFrameDrawn = true
						dismissNativeSplashBackdrop()
					},
					onFinished = {
						isFirstSplashFrameDrawn = true
						pendingAppIconSplash = false
						renderMainOverlays()
						if (pendingStartupAnim == null) {
							mainPanelReadinessGate.onSplashCompletelyDismissed()
							scheduleNotificationPromptIfReady()
						}
					},
				)
				anim != null -> StartupAnimationOverlay(
					animation = anim,
					config = startupAnimationPrefs.config.value,
					onFirstFrameDrawn = {
						isFirstSplashFrameDrawn = true
						dismissNativeSplashBackdrop()
					},
					onFinished = {
						isFirstSplashFrameDrawn = true
						pendingStartupAnim = null
						renderMainOverlays()
						mainPanelReadinessGate.onSplashCompletelyDismissed()
						scheduleNotificationPromptIfReady()
					},
				)
				showGlobalOnboarding -> GlobalOnboardingOverlay(
					initialUsername = matrixClient.get().getPreferredUsername(),
					onStartExploring = { chosenName ->
						if (!chosenName.isNullOrBlank()) {
							matrixClient.get().savePreferredUsername(chosenName)
							communitySettings.nickname = chosenName
						}
						onboardingManager.markGlobalCompleted()
						renderMainOverlays()
					},
					onSkipAsGuest = {
						onboardingManager.markGlobalCompleted()
						renderMainOverlays()
					},
				)
				update != null -> AutoUpdateModalOverlay(
					version = update,
					onDismiss = {
						pendingUpdateModal = null
						renderMainOverlays()
					},
				)
			}
		}
	}

	private fun renderPanelOnboardingBanner(world: MediaWorld?) {
		val slot = viewBinding.panelOnboardingSlot ?: return
		if (world == null || onboardingManager.isPanelCompleted(world.id)) {
			slot.visibility = View.GONE
			slot.setContent {}
			return
		}
		val tips = when (world) {
			MediaWorld.ONE_NOVEL -> listOf(
				"Direct links to YouTube, Dailymotion, Patreon & BuyMeACoffee in Sources",
				"Use + Add Sources to pin your custom translation portals",
			)
			MediaWorld.NOVEL -> listOf(
				"Continuous auto-appending chapter reader — scroll down to keep reading",
				"Use 3-dot glass menu for typography, TTS & instant switching",
			)
			MediaWorld.COMIC -> listOf(
				"Switch cleanly between Manga/Manhwa/Manhua and Hentai 18+ sources",
				"Full Kotatsu-Redo reader & settings isolated inside YoMiTsu Comic",
			)
			MediaWorld.ANIME -> listOf(
				"Top Video Player with Server Dropdown & Pills + Download links",
				"Switch Episode lists between Compact, List, Button & Icon views",
			)
			MediaWorld.DONGHUA -> listOf(
				"Multi-server native Media3 streaming with Lights Off theater mode",
				"Embedded live Matrix discussion below every episode list",
			)
			MediaWorld.DRAMA -> listOf(
				"Asian series with episode view switcher & Auto-Play Next Episode",
				"Tap Download to open extracted mirror links in the in-app browser",
			)
		}
		slot.visibility = View.VISIBLE
		slot.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
		slot.setContent {
			PanelOnboardingBanner(
				title = world.headerTitle,
				subtitle = world.badgeText,
				tips = tips,
				illustrationRes = world.illustrationRes,
				accentHex = world.accentHex,
				secondaryHex = world.secondaryHex,
				onDismiss = {
					onboardingManager.markPanelCompleted(world.id)
					renderPanelOnboardingBanner(world)
				},
			)
		}
	}

	fun openNavTab(@IdRes itemId: Int) {
		navigationDelegate.selectTab(itemId)
	}

	private fun showDonationReminderIfDue() {
		lifecycleScope.launch {
			if (shouldPromptExistingUserForAvatar()) {
				communitySettings.hasSeenAvatarPrompt = true
				withResumed {
					CommunityAvatarSheet.show(supportFragmentManager, CommunityAvatarSheet.MODE_PROMPT)
				}
			} else if (donationReminder.get().takeIfDue()) {
				withResumed { DonationReminderDialog.show(supportFragmentManager) }
			} else if (
				WrapAvailability.isAvailable() &&
				settings.wrapPopupSeenYear < WrapAvailability.WRAP_YEAR &&
				WrapAvailability.shouldShowPopup(
					settings.wrapPopupSeenYear,
					withContext(Dispatchers.IO) { db.get().getStatsDao().getEarliestSessionTimestamp() },
				)
			) {
				withResumed {
					settings.wrapPopupSeenYear = WrapAvailability.WRAP_YEAR
					WrapPromoDialogFragment.show(supportFragmentManager)
				}
			} else if (!settings.isBackfillPrompted) {
				val connected = scrobblers.get().filter { it.isConnected }
				if (connected.isNotEmpty()) {
					val count = withContext(Dispatchers.Default) {
						backfillPlanner.get().countUnlinkedLibraryItems(connected.map { it.scrobblerService })
					}
					if (count > 0) {
						withResumed {
							TrackerBackfillPromptDialog.show(
								supportFragmentManager,
								unlinkedCount = count,
								serviceId = if (connected.size == 1) connected.first().scrobblerService.id else -1,
							)
						}
					}
				}
			}
		}
	}

	override fun onPause() {
		mainPanelReadinessGate.onMainPanelPaused()
		pendingNotificationPromptJob?.cancel()
		pendingNotificationPromptJob = null
		viewBinding.navAmbientOverlay?.pause()
		super.onPause()
	}

	override fun onResume() {
		super.onResume()
		viewBinding.navAmbientOverlay?.resume()
		(viewBinding.bottomNav as? FloatingBottomNavigationView)?.setAiButtonVisible(settings.isAiAssistantEnabled)
		mainPanelReadinessGate.onMainPanelResumed()
		scheduleNotificationPromptIfReady()
		val enabled = communitySettings.isEnabled
		if (isCommunityEnabled != enabled) {
			isCommunityEnabled = enabled
		}
		invalidateOptionsMenu()
	}

	override fun onNewIntent(intent: Intent) {
		super.onNewIntent(intent)
		setIntent(intent)
		applyTargetWorldFromIntent(intent)
		openCommentsFromNotification(intent)
	}

	private fun applyTargetWorldFromIntent(intent: Intent?) {
		val targetId = intent?.getStringExtra(PortalOverlayActivity.EXTRA_TARGET_WORLD_ID) ?: return
		intent.removeExtra(PortalOverlayActivity.EXTRA_TARGET_WORLD_ID)
		if (targetId == PortalOverlayActivity.TARGET_MAIN_PANEL) {
			mediaPanelStore.returnHome()
			navigationDelegate.forceSelectTab(R.id.nav_history)
		} else {
			val world = MediaWorld.fromId(targetId)
			if (world != null) {
				mediaPanelStore.enterWorld(world)
				navigationDelegate.forceSelectTab(R.id.nav_history)
			}
		}
	}

	/**
	 * One-time avatar picker prompt for existing community users who already opted in before custom
	 * profile pictures existed. Checks the server first when registered so a restored account that
	 * already picked an avatar elsewhere is never prompted again.
	 */
	private suspend fun shouldPromptExistingUserForAvatar(): Boolean {
		if (!communitySettings.isEnabled) return false
		if (communitySettings.nickname.isNullOrEmpty()) return false
		if (communitySettings.avatar != null || communitySettings.hasSeenAvatarPrompt) return false
		if (communitySettings.isRegistered) {
			val remote = withContext(Dispatchers.Default) {
				runCatchingCancellable { communityApi.get().hello() }.getOrNull()
			}
			if (!remote?.effectiveAvatar.isNullOrEmpty()) {
				return false
			}
		}
		return communitySettings.avatar == null && !communitySettings.hasSeenAvatarPrompt
	}

	/** A tapped reply notification: open that thread over whatever screen is showing. */
	private fun openCommentsFromNotification(intent: Intent?) {
		if (intent?.action != CommunityReplyNotifier.ACTION_OPEN_COMMENTS) return
		if (!communitySettings.isEnabled) {
			intent.action = null
			return
		}
		val workId = intent.getStringExtra(CommunityReplyNotifier.EXTRA_WORK_ID) ?: return
		val chapterId = intent.getLongExtra(CommunityReplyNotifier.EXTRA_CHAPTER_ID, 0L).takeIf { it != 0L }
		CommunityCommentsSheet.show(
			fm = supportFragmentManager,
			workId = workId,
			chapterId = chapterId,
			focusCommentId = intent.getStringExtra(CommunityReplyNotifier.EXTRA_COMMENT_ID),
		)
		// Consumed: a configuration change re-delivers the same intent, which must not reopen the sheet.
		intent.action = null
	}

	private fun canShowMyCommentsInSearchBar(competingActionCount: Int): Boolean {
		val barWidth = viewBinding.searchBar.width
		if (barWidth <= 0) return competingActionCount <= 1
		val density = resources.displayMetrics.density
		// Reserve space for search icon (48dp), overflow (48dp), padding (16dp),
		// competing bar actions (48dp each), and the My comments button itself (48dp).
		val reservedDp = 48f + 48f + 16f + 48f + (competingActionCount * 48f)
		val remainingDp = (barWidth / density) - reservedDp
		return remainingDp >= 96f
	}

	override fun onRestoreInstanceState(savedInstanceState: Bundle) {
		super.onRestoreInstanceState(savedInstanceState)
		adjustSearchUI(viewBinding.searchView.isShowing)
		navigationDelegate.syncSelectedItem()
	}

	override fun onFragmentChanged(fragment: Fragment, fromUser: Boolean) {
		adjustFabVisibility(topFragment = fragment)
		adjustAppbar(topFragment = fragment)
		(viewBinding.bottomNav as? FloatingBottomNavigationView)?.setAddSourceButtonVisible(
			fragment is io.github.yomitsuapp.yomitsu.explore.ui.ExploreFragment,
		)
		// The search bar is shared by every section, so tell it which one it now belongs to: on History
		// and Favourites it narrows to that screen instead of suggesting across the whole library.
		searchSuggestionViewModel.setScope(
			when (fragment) {
				is HistoryListFragment -> SearchSuggestionScope.HISTORY
				is FavouritesContainerFragment -> SearchSuggestionScope.FAVOURITES
				else -> SearchSuggestionScope.ALL
			},
		)
		if (fromUser) {
			actionModeDelegate.finishActionMode()
			viewBinding.appbar.setExpanded(true)
		}
	}

	override fun addMenuProvider(provider: MenuProvider, owner: LifecycleOwner, state: Lifecycle.State) {
		if (provider !is MangaSearchMenuProvider) { // do not duplicate search menu item
			super.addMenuProvider(provider, owner, state)
		}
	}

	override fun onClick(v: View) {
		when (v.id) {
			R.id.fab, R.id.railFab -> viewModel.openLastReader()
		}
	}

	override fun onApplyWindowInsets(v: View, insets: WindowInsetsCompat): WindowInsetsCompat {
		val typeMask = WindowInsetsCompat.Type.systemBars()
		val barsInsets = insets.getInsets(typeMask)
		val searchBarDefaultMargin = resources.getDimensionPixelOffset(materialR.dimen.m3_searchbar_margin_horizontal)
		val topBarRow = viewBinding.topBarRow
		if (topBarRow != null) {
			val baseH = (10 * resources.displayMetrics.density).toInt()
			topBarRow.updatePadding(
				left = baseH + barsInsets.start(v),
				right = baseH + barsInsets.end(v),
			)
		} else {
			viewBinding.searchBar.updateLayoutParams<MarginLayoutParams> {
				marginEnd = searchBarDefaultMargin + barsInsets.end(v)
				marginStart = if (viewBinding.navRail != null) {
					searchBarDefaultMargin
				} else {
					searchBarDefaultMargin + barsInsets.start(v)
				}
			}
		}
		viewBinding.bottomNav?.let { nav ->
			val isFloating = settings.isFloatingNavBar
			if (isFloating) {
				// The Compose face draws and centres its own pill, including its horizontal padding,
				// so this view only has to span the width and clear the system bars.
				nav.updatePadding(left = barsInsets.left, right = barsInsets.right, bottom = 0)
				nav.updateLayoutParams<MarginLayoutParams> {
					marginStart = 0
					marginEnd = 0
					bottomMargin = barsInsets.bottom + resources.getDimensionPixelOffset(R.dimen.margin_small)
				}
				nav.elevation = 0f
			} else {
				nav.updatePadding(left = barsInsets.left, right = barsInsets.right, bottom = barsInsets.bottom)
				nav.updateLayoutParams<MarginLayoutParams> {
					marginStart = 0
					marginEnd = 0
					bottomMargin = 0
				}
				nav.elevation = 0f
			}
		}
		viewBinding.navRail?.updateLayoutParams<MarginLayoutParams> {
			marginStart = barsInsets.start(v)
			topMargin = barsInsets.top
			bottomMargin = barsInsets.bottom
		}
		updateContainerBottomMargin()
		return insets.consume(v, typeMask, start = viewBinding.navRail != null).also {
			handleSearchSuggestionsInsets(it)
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
		if (top != oldTop || bottom != oldBottom) {
			updateContainerBottomMargin()
		}
	}

	override fun onStateChanged(
		searchView: SearchView,
		previousState: SearchView.TransitionState,
		newState: SearchView.TransitionState,
	) {
		val wasOpened = previousState >= SearchView.TransitionState.SHOWING
		val isOpened = newState >= SearchView.TransitionState.SHOWING
		if (isOpened != wasOpened) {
			adjustSearchUI(isOpened)
		}
	}

	override fun onRemoveQuery(query: String) {
		searchSuggestionViewModel.deleteQuery(query)
	}

	override fun onSupportActionModeStarted(mode: ActionMode) {
		super.onSupportActionModeStarted(mode)
		adjustFabVisibility()
		bottomNav?.hide()
		(viewBinding.layoutSearch ?: viewBinding.searchBar).isInvisible = true
		updateContainerBottomMargin()
	}

	override fun onSupportActionModeFinished(mode: ActionMode) {
		super.onSupportActionModeFinished(mode)
		adjustFabVisibility()
		bottomNav?.show()
		(viewBinding.layoutSearch ?: viewBinding.searchBar).isInvisible = false
		updateContainerBottomMargin()
	}

	private fun onOpenReader(manga: Manga) {
		val fab = viewBinding.fab ?: viewBinding.navRail?.headerView
		router.openReader(manga, fab)
	}

	private fun onFeedCounterChanged(counter: Int) {
		navigationDelegate.setCounter(NavItem.FEED, counter)
	}

	private fun onIncognitoModeChanged(isIncognito: Boolean) {
		var options = viewBinding.searchView.getEditText().imeOptions
		options = if (isIncognito) {
			options or EditorInfoCompat.IME_FLAG_NO_PERSONALIZED_LEARNING
		} else {
			options and EditorInfoCompat.IME_FLAG_NO_PERSONALIZED_LEARNING.inv()
		}
		viewBinding.searchView.getEditText().imeOptions = options
		invalidateOptionsMenu()
	}

	private fun onLoadingStateChanged(isLoading: Boolean) {
		val fab = viewBinding.fab ?: viewBinding.navRail?.headerView ?: return
		fab.isEnabled = !isLoading
	}

	private fun onResumeEnabledChanged(isEnabled: Boolean) {
		adjustFabVisibility(isResumeEnabled = isEnabled)
	}

	private fun onFirstStart() = try {
		lifecycleScope.launch(Dispatchers.Main) { // not a default `Main.immediate` dispatcher
			withResumed {
				mainPanelReadinessGate.onMainPanelResumed()
				mainPanelReadinessGate.requestNotificationPromptWhenReady()
				scheduleNotificationPromptIfReady()
			}
			// Defer cleanup worker & background services until well past initial frame render.
			delay(1_400L)
			if (isFinishing || isDestroyed) return@launch
			withContext(Dispatchers.Default) {
				runCatching { LocalStorageCleanupWorker.enqueue(applicationContext) }
			}
			withResumed {
				runCatching { MangaPrefetchService.prefetchLast(this@MainActivity) }
				runCatching { startService(Intent(this@MainActivity, LocalIndexUpdateService::class.java)) }
				runCatching { startService(Intent(this@MainActivity, PeriodicalBackupService::class.java)) }
			}
		}
	} catch (e: IllegalStateException) {
		e.printStackTraceDebug()
	}

	private fun adjustAppbar(topFragment: Fragment) {
		if (topFragment is FavouritesContainerFragment) {
			viewBinding.appbar.fitsSystemWindows = true
			fadingAppbarMediator.bind()
		} else {
			viewBinding.appbar.fitsSystemWindows = false
			fadingAppbarMediator.unbind()
		}
	}

	private fun adjustFabVisibility(
		isResumeEnabled: Boolean = viewModel.isResumeEnabled.value,
		topFragment: Fragment? = navigationDelegate.primaryFragment,
		isSearchOpened: Boolean = viewBinding.searchView.isShowing,
	) {
		navigationDelegate.navRailHeader?.railFab?.isVisible = isResumeEnabled
		val shouldShowResume = isResumeEnabled &&
			!actionModeDelegate.isActionModeStarted &&
			!isSearchOpened &&
			topFragment is HistoryListFragment
		// The floating bar carries its own round continue button beside the pill, so the layout's
		// extended FAB stays hidden while that face is in use.
		val floatingNav = viewBinding.bottomNav as? FloatingBottomNavigationView
		val isComposeNav = floatingNav != null && settings.isFloatingNavBar
		floatingNav?.setContinueVisible(shouldShowResume && isComposeNav)
		val fab = viewBinding.fab ?: return
		if (shouldShowResume && !isComposeNav) {
			if (!fab.isVisible) {
				fab.show()
			}
		} else {
			if (fab.isVisible) {
				fab.hide()
			}
		}
	}

	private fun adjustSearchUI(isOpened: Boolean) {
		viewBinding.insetsHolder.updateLayoutParams<AppBarLayout.LayoutParams> {
			scrollFlags = SCROLL_FLAG_NO_SCROLL
		}
		adjustFabVisibility(isSearchOpened = isOpened)
		bottomNav?.showOrHide(!isOpened)
		updateContainerBottomMargin()
	}

	private fun scheduleNotificationPromptIfReady() {
		if (!mainPanelReadinessGate.isMainPanelReadyForPrompts ||
			!mainPanelReadinessGate.isNotificationPermissionPending ||
			mainPanelReadinessGate.hasRequestedNotificationPermission
		) {
			return
		}
		if (pendingNotificationPromptJob?.isActive == true) return
		pendingNotificationPromptJob = lifecycleScope.launch {
			delay(350L)
			withResumed {
				if (!isFinishing && !isDestroyed && mainPanelReadinessGate.consumeIfReadyForNotificationPrompt()) {
					requestNotificationsPermission()
				}
			}
		}
	}

	private fun requestNotificationsPermission() {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && ContextCompat.checkSelfPermission(
				this,
				Manifest.permission.POST_NOTIFICATIONS,
			) != PERMISSION_GRANTED
		) {
			ActivityCompat.requestPermissions(
				this,
				arrayOf(Manifest.permission.POST_NOTIFICATIONS),
				1,
			)
		}
	}

	private fun handleSearchSuggestionsInsets(insets: WindowInsetsCompat) {
		val typeMask = WindowInsetsCompat.Type.ime() or WindowInsetsCompat.Type.systemBars()
		val barsInsets = insets.getInsets(typeMask)
		viewBinding.recyclerViewSearch.setPadding(barsInsets.left, 0, barsInsets.right, barsInsets.bottom)
	}

	private fun initSearch() {
		val listener = SearchSuggestionListenerImpl(router, viewBinding.searchView, searchSuggestionViewModel)
		// Keep the collapsed bar showing the active filter, and offer a way out of it. The SearchView and
		// SearchBar hold their own text, so hiding the overlay does not carry the query across by itself.
		addMenuProvider(
			ScreenFilterMenuProvider(
				isFilterActive = { activeScreenFilter.isNotEmpty() },
				onClear = {
					viewBinding.searchView.setText("")
					// Dropping the mode clears that screen's filter, so this is the only call needed.
					searchSuggestionViewModel.setScoped(false)
				},
			),
		)
		screenSearchQuery.activeQuery.observe(this) { query ->
			activeScreenFilter = query
			viewBinding.searchBar.setText(query)
			invalidateOptionsMenu()
		}
		val adapter = SearchSuggestionAdapter(listener)
		viewBinding.searchView.toolbar.addMenuProvider(
			SearchSuggestionMenuProvider(this, voiceInputLauncher, searchSuggestionViewModel),
		)
		viewBinding.searchView.editText.addTextChangedListener(listener)
		viewBinding.recyclerViewSearch.adapter = adapter
		viewBinding.searchView.editText.setOnEditorActionListener(listener)

		viewBinding.searchView.observeState()
			.map { it >= SearchView.TransitionState.SHOWING }
			.distinctUntilChanged()
			.flatMapLatest { isShowing ->
				if (isShowing) {
					searchSuggestionViewModel.suggestion
				} else {
					emptyFlow()
				}
			}.observe(this, adapter)
		searchSuggestionViewModel.onError.observeEvent(
			this,
			SnackbarErrorObserver(viewBinding.recyclerViewSearch, null),
		)
		ItemTouchHelper(SearchSuggestionItemCallback(this))
			.attachToRecyclerView(viewBinding.recyclerViewSearch)
	}

	private fun setNavbarPinned(@Suppress("UNUSED_PARAMETER") isPinned: Boolean) {
		// v5.0.1 mandate: top bars and bottom nav bars NEVER auto-hide on scroll on any panel.
		val bottomNavBar = viewBinding.bottomNav
		bottomNavBar?.isPinned = true
		for (view in viewBinding.appbar.children) {
			val lp = view.layoutParams as? AppBarLayout.LayoutParams ?: continue
			val scrollFlags = lp.scrollFlags and SCROLL_FLAG_SCROLL.inv()
			if (scrollFlags != lp.scrollFlags) {
				lp.scrollFlags = scrollFlags
				view.layoutParams = lp
			}
		}
		updateContainerBottomMargin()
	}

	/**
	 * Keeps what is under a bar that stays up within reach. The old full-width bar takes its own strip, and the content stops
	 * above it. The floating one is over the content instead: the content moves up when the search bar scrolls away, and a
	 * margin would then open a blank strip right where the old bar used to be. There the room the bar covers goes to the
	 * lists as part of the bottom inset, so they go on under it and still stop above it at the end.
	 */
	private fun updateContainerBottomMargin() {
		val bottomNavBar = viewBinding.bottomNav ?: return
		val isFloating = settings.isFloatingNavBar
		val isUp = bottomNavBar.isPinned && bottomNavBar.isShownOrShowing
		val newMargin = if (isUp && !isFloating) bottomNavBar.height else 0
		with(viewBinding.container) {
			val params = layoutParams as MarginLayoutParams
			if (params.bottomMargin != newMargin) {
				params.bottomMargin = newMargin
				layoutParams = params
			}
		}
		val cover = if (isUp && isFloating) bottomNavBar.height + bottomNavBar.marginBottom else 0
		if (cover != floatingNavCover) {
			floatingNavCover = cover
			viewBinding.container.requestApplyInsets()
		}
	}

	/** See [updateContainerBottomMargin]. */
	private fun WindowInsetsCompat.withFloatingNavCover(): WindowInsetsCompat {
		val cover = floatingNavCover
		val navigationBars = getInsets(WindowInsetsCompat.Type.navigationBars())
		if (navigationBars.bottom >= cover) {
			return this
		}
		return WindowInsetsCompat.Builder(this)
			.setInsets(
				WindowInsetsCompat.Type.navigationBars(),
				Insets.of(navigationBars.left, navigationBars.top, navigationBars.right, cover),
			)
			.build()
	}

	private fun SearchView.observeState() = callbackFlow {
		val listener = SearchView.TransitionListener { _, _, state ->
			trySendBlocking(state)
		}
		addTransitionListener(listener)
		awaitClose { removeTransitionListener(listener) }
	}
}
