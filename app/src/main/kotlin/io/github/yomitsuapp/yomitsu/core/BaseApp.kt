package io.github.yomitsuapp.yomitsu.core

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.WorkerThread
import androidx.appcompat.app.AppCompatDelegate
import androidx.hilt.work.HiltWorkerFactory
import androidx.preference.PreferenceManager
import androidx.room.InvalidationTracker
import androidx.work.Configuration
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import okhttp3.internal.platform.PlatformRegistry
import org.acra.ACRA
import org.acra.ReportField
import org.acra.config.dialog
import org.acra.data.StringFormat
import org.acra.ktx.initAcra
import org.conscrypt.Conscrypt
import io.github.yomitsuapp.yomitsu.BuildConfig
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.sourcescore.domain.DismissalConsent
import io.github.yomitsuapp.yomitsu.core.cache.SessionTempCacheManager
import io.github.yomitsuapp.yomitsu.core.db.MangaDatabase
import io.github.yomitsuapp.yomitsu.core.health.SourceHealthRegistryStore
import io.github.yomitsuapp.yomitsu.core.os.AppValidator
import io.github.yomitsuapp.yomitsu.core.os.RomCompat
import io.github.yomitsuapp.yomitsu.core.parser.bundle.ParsersUpdater
import io.github.yomitsuapp.yomitsu.core.parser.registry.RemoteRegistrySyncManager
import io.github.yomitsuapp.yomitsu.core.prefs.AppSettings
import io.github.yomitsuapp.yomitsu.core.telemetry.InstallTelemetryManager
import io.github.yomitsuapp.yomitsu.core.ui.CrashReportActivity
import io.github.yomitsuapp.yomitsu.core.startup.SplashBitmapCache
import io.github.yomitsuapp.yomitsu.core.startup.StartupAnimationCatalog
import io.github.yomitsuapp.yomitsu.core.startup.StartupAnimationPrefs
import io.github.yomitsuapp.yomitsu.core.util.SentryInitializer
import io.github.yomitsuapp.yomitsu.core.util.ext.processLifecycleScope
import io.github.yomitsuapp.yomitsu.local.data.LocalStorageChanges
import io.github.yomitsuapp.yomitsu.local.data.index.LocalMangaIndex
import io.github.yomitsuapp.yomitsu.local.domain.model.LocalManga
import io.github.yomitsuapp.parsers.util.suspendlazy.getOrNull
import io.github.yomitsuapp.yomitsu.settings.work.WorkScheduleManager
import java.security.Security
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Provider

@HiltAndroidApp
open class BaseApp : Application(), Configuration.Provider {

	@Inject
	lateinit var databaseObserversProvider: Provider<Set<@JvmSuppressWildcards InvalidationTracker.Observer>>

	@Inject
	lateinit var activityLifecycleCallbacksProvider: Provider<Set<@JvmSuppressWildcards ActivityLifecycleCallbacks>>

	@Inject
	lateinit var database: Provider<MangaDatabase>

	@Inject
	lateinit var settingsProvider: Lazy<AppSettings>

	@Inject
	lateinit var workerFactoryProvider: Provider<HiltWorkerFactory>

	@Inject
	lateinit var dismissalConsentProvider: Lazy<DismissalConsent>

	@Inject
	lateinit var appValidatorProvider: Lazy<AppValidator>

	@Inject
	lateinit var workScheduleManagerProvider: Lazy<WorkScheduleManager>

	@Inject
	lateinit var parsersUpdaterProvider: Lazy<ParsersUpdater>

	@Inject
	lateinit var remoteRegistrySyncManagerProvider: Provider<RemoteRegistrySyncManager>

	@Inject
	lateinit var customWebsiteManagerProvider: Provider<io.github.yomitsuapp.yomitsu.customsource.CustomWebsiteManager>

	@Inject
	lateinit var installTelemetryManagerProvider: Provider<InstallTelemetryManager>

	@Inject
	lateinit var sourceHealthRegistryStoreProvider: Provider<SourceHealthRegistryStore>

	@Inject
	lateinit var sessionTempCacheManagerProvider: Provider<SessionTempCacheManager>

	@Inject
	lateinit var captchaHandlerProvider: Provider<io.github.yomitsuapp.yomitsu.core.exceptions.resolve.CaptchaHandler>

	@Inject
	lateinit var startupAnimationPrefsProvider: Lazy<StartupAnimationPrefs>

	@Inject
	lateinit var localMangaIndexProvider: Provider<LocalMangaIndex>

	@Inject
	@LocalStorageChanges
	lateinit var localStorageChangesProvider: Provider<MutableSharedFlow<LocalManga?>>

	private val deferredStartupStarted = AtomicBoolean(false)
	private val mainHandler = Handler(Looper.getMainLooper())

	override val workManagerConfiguration: Configuration
		get() = Configuration.Builder()
			.setWorkerFactory(workerFactoryProvider.get())
			.build()

	@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
	override fun onCreate() {
		super.onCreate()
		PlatformRegistry.applicationContext = this // TODO replace with OkHttp.initialize
		if (ACRA.isACRASenderServiceProcess()) {
			return
		}
		// Ultra-lightweight main-thread setup only (< 15ms) so frame 1 renders with zero black screen.
		val nightMode = PreferenceManager.getDefaultSharedPreferences(this)
			.getString(AppSettings.KEY_THEME, null)?.toIntOrNull()
			?: AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
		AppCompatDelegate.setDefaultNightMode(nightMode)
		registerLightweightForegroundTracker()
		io.github.yomitsuapp.yomitsu.core.network.CloudFlareInterceptor.onClearanceVerifiedListener = { source ->
			runCatching { captchaHandlerProvider.get().onClearanceVerifiedAsync(source) }
		}
		// Safety fallback so headless launches (workers, receivers, widgets) still initialize promptly.
		mainHandler.postDelayed({ triggerDeferredStartup() }, 1_800L)
	}

	/**
	 * Schedules all heavy initialization (parsers, Hilt singletons, Room observers, WorkManager,
	 * Sentry, Conscrypt, icon/bitmap preload, telemetry, remote registry sync) off the cold-start
	 * critical path. Invoked from `MainActivity` immediately after frame 1 is queued.
	 */
	@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
	fun triggerDeferredStartup() {
		if (!deferredStartupStarted.compareAndSet(false, true)) return
		mainHandler.removeCallbacksAndMessages(null)
		// Lightweight main-thread registrations that must run on the UI looper, pushed past frame 1.
		mainHandler.post {
			runCatching { parsersUpdaterProvider.get().start(this) }
			runCatching {
				activityLifecycleCallbacksProvider.get().forEach {
					registerActivityLifecycleCallbacks(it)
				}
			}
			runCatching { sessionTempCacheManagerProvider.get().registerLifecycle() }
		}
		val boundedIo = Dispatchers.IO.limitedParallelism(3)
		processLifecycleScope.launch(Dispatchers.Default) {
			kotlinx.coroutines.delay(450L)
			runCatching { SentryInitializer.ensureInitialized(this@BaseApp, enableAnr = true) }
			if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
				runCatching { Security.insertProviderAt(Conscrypt.newProvider(), 1) }
			}
			runCatching {
				val prefs = startupAnimationPrefsProvider.get()
				if (prefs.config.value.cyberCatSplashEnabled) {
					val entry = StartupAnimationCatalog.resolvePlayable(
						this@BaseApp,
						prefs.config.value.selectedAnimationId,
					)
					SplashBitmapCache.preload(this@BaseApp, entry)
				}
			}
			runCatching {
				ACRA.errorReporter.putCustomData("isOriginalApp", appValidatorProvider.get().isOriginalApp.getOrNull().toString())
				ACRA.errorReporter.putCustomData("isMiui", RomCompat.isMiui.getOrNull().toString())
			}
			runCatching { SourceHealthRegistryStore.schedulePeriodic(this@BaseApp) }
			runCatching { workScheduleManagerProvider.get().init() }
			runCatching { dismissalConsentProvider.get().start() }
			kotlinx.coroutines.delay(900L)
			runCatching { setupDatabaseObservers() }
			runCatching { localStorageChangesProvider.get().collect(localMangaIndexProvider.get()) }
		}
		processLifecycleScope.launch(boundedIo) {
			kotlinx.coroutines.delay(450L)
			// Load persisted health badges & registries after frame 1, defer network calls further.
			runCatching { sourceHealthRegistryStoreProvider.get().ensureLoadedAsync() }
			runCatching { customWebsiteManagerProvider.get().ensureLoaded() }
			runCatching { remoteRegistrySyncManagerProvider.get().loadCachedOnStartup() }
			kotlinx.coroutines.delay(1_800L)
			runCatching { sourceHealthRegistryStoreProvider.get().syncRemoteManifest(force = false) }
			runCatching { installTelemetryManagerProvider.get().reportOnLaunch() }
			runCatching { remoteRegistrySyncManagerProvider.get().syncAllNow() }
		}
	}

	override fun attachBaseContext(base: Context) {
		super.attachBaseContext(base)
		if (ACRA.isACRASenderServiceProcess()) {
			return
		}
		if (BuildConfig.SENTRY_DSN.isEmpty()) {
			// No reporting endpoint configured for this build, so don't ask the user to send anything.
			return
		}
		initAcra {
			buildConfigClass = BuildConfig::class.java
			reportFormat = StringFormat.JSON
			// Reports are delivered by SentryReportSender, registered through
			// META-INF/services/org.acra.sender.ReportSenderFactory.
			reportContent = listOf(
				ReportField.PACKAGE_NAME,
				ReportField.INSTALLATION_ID,
				ReportField.APP_VERSION_CODE,
				ReportField.APP_VERSION_NAME,
				ReportField.ANDROID_VERSION,
				ReportField.PHONE_MODEL,
				ReportField.STACK_TRACE,
				ReportField.CRASH_CONFIGURATION,
				ReportField.CUSTOM_DATA,
				// Tells the sender whether this was a real crash or a Throwable.report() call, so the
				// two don't land in Sentry at the same severity.
				ReportField.IS_SILENT,
			)

			dialog {
				// CrashReportActivity draws the prompt; these are the fallback copy ACRA would use if it
				// ever fell back to its own dialog, and are kept in step with the layout's strings.
				reportDialogClass = CrashReportActivity::class.java
				text = getString(R.string.crash_text)
				title = getString(R.string.error_occurred)
				positiveButtonText = getString(R.string.send)
				negativeButtonText = getString(R.string.no_thanks)
				resIcon = R.drawable.ic_alert_outline
			}
		}
	}

	@WorkerThread
	private fun setupDatabaseObservers() {
		val tracker = database.get().invalidationTracker
		databaseObserversProvider.get().forEach {
			tracker.addObserver(it)
		}
	}

	private fun registerLightweightForegroundTracker() {
		registerActivityLifecycleCallbacks(
			object : io.github.yomitsuapp.yomitsu.core.ui.DefaultActivityLifecycleCallbacks {
				private var startedActivities = 0

				override fun onActivityStarted(activity: android.app.Activity) {
					startedActivities++
					io.github.yomitsuapp.yomitsu.core.exceptions.resolve.CaptchaHandler.isAppInForeground = startedActivities > 0
				}

				override fun onActivityStopped(activity: android.app.Activity) {
					startedActivities = (startedActivities - 1).coerceAtLeast(0)
					io.github.yomitsuapp.yomitsu.core.exceptions.resolve.CaptchaHandler.isAppInForeground = startedActivities > 0
				}
			},
		)
	}
}
