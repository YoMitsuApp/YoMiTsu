package io.github.yomitsuapp.yomitsu.settings

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.viewModels
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePaddingRelative
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentFactory
import androidx.fragment.app.FragmentTransaction
import androidx.fragment.app.commit
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import com.google.android.material.appbar.AppBarLayout
import dagger.hilt.android.AndroidEntryPoint
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.backups.ui.periodical.PeriodicalBackupSettingsFragment
import io.github.yomitsuapp.yomitsu.core.model.MangaSource
import io.github.yomitsuapp.yomitsu.core.model.MediaWorld
import io.github.yomitsuapp.yomitsu.core.theme.BrandThemeManager
import io.github.yomitsuapp.yomitsu.core.ui.theme.GlassViewBackdrop
import io.github.yomitsuapp.yomitsu.settings.panel.PanelSettingsFragment
import javax.inject.Inject
import io.github.yomitsuapp.yomitsu.core.nav.AppRouter
import io.github.yomitsuapp.yomitsu.core.ui.BaseActivity
import io.github.yomitsuapp.yomitsu.core.util.ext.buildBundle
import io.github.yomitsuapp.yomitsu.core.util.ext.end
import io.github.yomitsuapp.yomitsu.core.util.ext.observe
import io.github.yomitsuapp.yomitsu.core.util.ext.observeEvent
import io.github.yomitsuapp.yomitsu.core.util.ext.start
import io.github.yomitsuapp.yomitsu.core.util.ext.textAndVisible
import io.github.yomitsuapp.yomitsu.databinding.ActivitySettingsBinding
import io.github.yomitsuapp.yomitsu.main.ui.owners.AppBarOwner
import io.github.yomitsuapp.yomitsu.reader.ui.erase.HiddenImagesFragment
import io.github.yomitsuapp.yomitsu.settings.about.AboutSettingsFragment
import io.github.yomitsuapp.yomitsu.settings.discord.DiscordSettingsFragment
import io.github.yomitsuapp.yomitsu.settings.search.SettingsItem
import io.github.yomitsuapp.yomitsu.settings.search.SettingsSearchFragment
import io.github.yomitsuapp.yomitsu.settings.search.SettingsSearchViewModel
import io.github.yomitsuapp.yomitsu.settings.sources.SourceSettingsFragment
import io.github.yomitsuapp.yomitsu.settings.sources.SourcesSettingsFragment
import io.github.yomitsuapp.yomitsu.settings.sources.manage.SourcesManageFragment
import io.github.yomitsuapp.yomitsu.settings.tracker.TrackerSettingsFragment
import io.github.yomitsuapp.yomitsu.settings.userdata.BackupsSettingsFragment

@AndroidEntryPoint
class SettingsActivity :
	BaseActivity<ActivitySettingsBinding>(),
	PreferenceFragmentCompat.OnPreferenceStartFragmentCallback,
	AppBarOwner {

	override val appBar: AppBarLayout
		get() = viewBinding.appbar

	private val isMasterDetails
		get() = viewBinding.containerMaster != null

	@Inject
	lateinit var brandThemeManager: BrandThemeManager

	private val viewModel: SettingsSearchViewModel by viewModels()

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		setContentView(ActivitySettingsBinding.inflate(layoutInflater))
		applyGlassBackdrop()
		setDisplayHomeAsUp(isEnabled = true, showUpAsClose = false)
		onBackPressedDispatcher.addCallback(
			this,
			object : androidx.activity.OnBackPressedCallback(true) {
				override fun handleOnBackPressed() {
					if (supportFragmentManager.backStackEntryCount > 0) {
						supportFragmentManager.popBackStack()
					} else {
						finish()
					}
				}
			},
		)
		val fm = supportFragmentManager
		val currentFragment = fm.findFragmentById(R.id.container)
		if (currentFragment == null || (isMasterDetails && currentFragment is RootSettingsFragment)) {
			openDefaultFragment()
		}
		if (isMasterDetails && fm.findFragmentById(R.id.container_master) == null) {
			supportFragmentManager.commit {
				setReorderingAllowed(true)
				replace(R.id.container_master, RootSettingsFragment())
			}
		}
		viewModel.isSearchActive.observe(this, ::toggleSearchMode)
		viewModel.onNavigateToPreference.observeEvent(this, ::navigateToPreference)
	}

	override fun onCreateOptionsMenu(menu: android.view.Menu): Boolean {
		menu.add(0, 9901, 100, "Support & Sponsor")
			.setIcon(R.drawable.ic_heart_outline)
			.setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_IF_ROOM)
		return super.onCreateOptionsMenu(menu)
	}

	override fun onOptionsItemSelected(item: android.view.MenuItem): Boolean {
		if (item.itemId == 9901) {
			startActivity(Intent(this, io.github.yomitsuapp.yomitsu.settings.about.SponsorHubActivity::class.java))
			return true
		}
		if (item.itemId == android.R.id.home) {
			if (supportFragmentManager.backStackEntryCount > 0) {
				supportFragmentManager.popBackStack()
			} else {
				finish()
			}
			return true
		}
		return super.onOptionsItemSelected(item)
	}

	private fun applyGlassBackdrop() {
		val panelId = intent.getStringExtra(EXTRA_PANEL_WORLD_ID)
		val palette = brandThemeManager.getPanelPalette(panelId ?: BrandThemeManager.PANEL_MAIN)
		val illus = brandThemeManager.getIllustrationForPanel(panelId)
		window.setBackgroundDrawableResource(android.R.color.transparent)
		viewBinding.root.setBackgroundColor(android.graphics.Color.TRANSPARENT)
		viewBinding.container.setBackgroundColor(android.graphics.Color.TRANSPARENT)
		viewBinding.containerMaster?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
		viewBinding.appbar.setBackgroundColor(android.graphics.Color.argb(170, 10, 12, 20))
		GlassViewBackdrop.attachToActivityContent(this, illus, palette.primaryHex.toInt(), scrimAlpha = 200)
	}

	override fun onApplyWindowInsets(v: View, insets: WindowInsetsCompat): WindowInsetsCompat {
		val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
		val isTablet = viewBinding.containerMaster != null
		viewBinding.appbar.updatePaddingRelative(
			start = bars.start(v),
			top = bars.top,
			end = if (isTablet) 0 else bars.end(v),
		)
		viewBinding.textViewHeader?.updateLayoutParams<ViewGroup.MarginLayoutParams> {
			marginEnd = bars.end(v)
			topMargin = bars.top
		}
		return insets
	}

	override fun onPreferenceStartFragment(
		caller: PreferenceFragmentCompat,
		pref: Preference,
	): Boolean {
		val fragmentName = pref.fragment ?: return false
		openFragment(
			fragmentClass = FragmentFactory.loadFragmentClass(classLoader, fragmentName),
			args = pref.peekExtras(),
			isFromRoot = caller is RootSettingsFragment,
		)
		return true
	}

	fun setSectionTitle(title: CharSequence?) {
		viewBinding.textViewHeader?.apply {
			textAndVisible = title
		} ?: setTitle(title ?: getString(R.string.settings))
	}

	fun openFragment(fragmentClass: Class<out Fragment>, args: Bundle?, isFromRoot: Boolean) {
		viewModel.discardSearch()
		val hasFragment = supportFragmentManager.findFragmentById(R.id.container) != null
		supportFragmentManager.commit {
			setReorderingAllowed(true)
			replace(R.id.container, fragmentClass, args)
			setTransition(FragmentTransaction.TRANSIT_FRAGMENT_OPEN)
			if (!isMasterDetails || (hasFragment && !isFromRoot)) {
				addToBackStack(null)
			}
		}
	}

	private fun toggleSearchMode(isEnabled: Boolean) {
		viewBinding.containerSearch.isVisible = isEnabled
		val searchFragment = supportFragmentManager.findFragmentById(R.id.container_search)
		if (searchFragment != null) {
			if (!isEnabled) {
				invalidateOptionsMenu()
				supportFragmentManager.commit {
					setReorderingAllowed(true)
					remove(searchFragment)
					setTransition(FragmentTransaction.TRANSIT_FRAGMENT_CLOSE)
				}
			}
		} else if (isEnabled) {
			supportFragmentManager.commit {
				setReorderingAllowed(true)
				add(R.id.container_search, SettingsSearchFragment::class.java, null)
				setTransition(FragmentTransaction.TRANSIT_FRAGMENT_OPEN)
			}
		}
	}

	private fun openDefaultFragment() {
		val panelWorld = intent?.getStringExtra(EXTRA_PANEL_WORLD_ID)?.let { MediaWorld.fromId(it) }
		val fragment = if (panelWorld != null) {
			PanelSettingsFragment.newInstance(panelWorld)
		} else when (intent?.action) {
			AppRouter.ACTION_READER -> ReaderSettingsFragment()
			AppRouter.ACTION_HIDDEN_IMAGES -> HiddenImagesFragment()
			AppRouter.ACTION_SUGGESTIONS -> SuggestionsSettingsFragment()
			AppRouter.ACTION_HISTORY -> BackupsSettingsFragment()
			AppRouter.ACTION_TRACKER -> TrackerSettingsFragment()
			AppRouter.ACTION_PERIODIC_BACKUP -> PeriodicalBackupSettingsFragment()
			AppRouter.ACTION_SOURCES -> SourcesSettingsFragment()
			AppRouter.ACTION_MANAGE_DISCORD -> DiscordSettingsFragment()
			AppRouter.ACTION_PROXY -> ProxySettingsFragment()
			AppRouter.ACTION_MANAGE_DOWNLOADS -> DownloadsSettingsFragment()
			AppRouter.ACTION_SOURCE -> SourceSettingsFragment.newInstance(
				MangaSource(intent.getStringExtra(AppRouter.KEY_SOURCE)),
			)

			AppRouter.ACTION_MANAGE_SOURCES -> SourcesManageFragment()
			AppRouter.ACTION_MANAGE_ACCOUNTS -> AccountsSettingsFragment()
			Intent.ACTION_VIEW -> {
				when (intent.data?.host) {
					HOST_ABOUT -> AboutSettingsFragment()
					HOST_SYNC_SETTINGS -> SyncSettingsFragment()
					else -> null
				}
			}

			else -> null
		} ?: if (isMasterDetails) ReaderSettingsFragment() else RootSettingsFragment()
		supportFragmentManager.commit {
			setReorderingAllowed(true)
			replace(R.id.container, fragment)
		}
	}

	private fun navigateToPreference(item: SettingsItem) {
		val args = buildBundle(1) {
			putString(ARG_PREF_KEY, item.key)
		}
		openFragment(item.fragmentClass, args, true)
	}

	companion object {
		private const val HOST_ABOUT = "about"
		private const val HOST_SYNC_SETTINGS = "sync-settings"
		const val ARG_PREF_KEY = "pref_key"
		const val EXTRA_PANEL_WORLD_ID = "extra_panel_world_id"

		fun newPanelIntent(context: android.content.Context, world: MediaWorld): Intent =
			Intent(context, SettingsActivity::class.java).putExtra(EXTRA_PANEL_WORLD_ID, world.id)
	}
}
