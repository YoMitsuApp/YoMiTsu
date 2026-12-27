package io.github.yomitsuapp.yomitsu.scrobbling.common.ui.unified

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.activity.viewModels
import androidx.core.view.MenuProvider
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.chip.Chip
import dagger.hilt.android.AndroidEntryPoint
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.exceptions.resolve.SnackbarErrorObserver
import io.github.yomitsuapp.yomitsu.core.nav.router
import io.github.yomitsuapp.yomitsu.core.prefs.MediaPanelStore
import io.github.yomitsuapp.yomitsu.core.theme.BrandThemeManager
import io.github.yomitsuapp.yomitsu.core.ui.BaseActivity
import io.github.yomitsuapp.yomitsu.core.ui.list.OnListItemClickListener
import io.github.yomitsuapp.yomitsu.core.ui.theme.GlassViewBackdrop
import io.github.yomitsuapp.yomitsu.core.util.ext.consumeAllSystemBarsInsets
import io.github.yomitsuapp.yomitsu.core.util.ext.observe
import io.github.yomitsuapp.yomitsu.core.util.ext.observeEvent
import io.github.yomitsuapp.yomitsu.core.util.ext.showOrHide
import io.github.yomitsuapp.yomitsu.core.util.ext.systemBarsInsets
import io.github.yomitsuapp.yomitsu.databinding.ActivityUnifiedScrobblingBinding
import io.github.yomitsuapp.yomitsu.list.ui.adapter.TypedListSpacingDecoration
import io.github.yomitsuapp.yomitsu.scrobbling.common.domain.model.ScrobblerService
import javax.inject.Inject

/**
 * YoMiTsu Tracker Hub over `portal_yomitsu_tracker.png` glass backdrop.
 * Lists all 7 live external tracker sources (`MAL`, `ComicK`, `AniList`, `Kitsu`, `Shikimori`,
 * `MangaBaka`, `Hardcover`) for real-time account sync and displays globally tracked series.
 */
@AndroidEntryPoint
class UnifiedScrobblingActivity : BaseActivity<ActivityUnifiedScrobblingBinding>(),
	OnListItemClickListener<UnifiedScrobblingItem> {

	@Inject
	lateinit var brandThemeManager: BrandThemeManager

	@Inject
	lateinit var mediaPanelStore: MediaPanelStore

	private val viewModel: UnifiedScrobblingViewModel by viewModels()

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		setContentView(ActivityUnifiedScrobblingBinding.inflate(layoutInflater))
		val palette = brandThemeManager.getPanelPalette(BrandThemeManager.PANEL_TRACKER)
		GlassViewBackdrop.attachToActivityContent(this, R.drawable.portal_yomitsu_tracker, palette.primaryHex.toInt(), scrimAlpha = 200)
		viewBinding.root.setBackgroundColor(Color.TRANSPARENT)
		viewBinding.recyclerView.setBackgroundColor(Color.TRANSPARENT)

		title = "YoMiTsu Tracker"
		setDisplayHomeAsUp(isEnabled = true, showUpAsClose = false)
		populateLiveTrackerSourcePills()

		addMenuProvider(
			object : MenuProvider {
				override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
					val ascending = viewModel.isAscending.value
					val item = menu.add(
						Menu.NONE,
						MENU_SORT,
						0,
						if (ascending) R.string.sort_order_asc else R.string.sort_order_desc,
					)
					item.setIcon(if (ascending) R.drawable.ic_sort_asc else R.drawable.ic_sort_desc)
					item.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
				}

				override fun onMenuItemSelected(menuItem: MenuItem): Boolean = when (menuItem.itemId) {
					MENU_SORT -> {
						viewModel.toggleSortOrder()
						true
					}

					else -> false
				}
			},
		)

		val listAdapter = UnifiedScrobblingAdapter(this)
		with(viewBinding.recyclerView) {
			adapter = listAdapter
			setHasFixedSize(true)
			addItemDecoration(TypedListSpacingDecoration(context, false))
		}

		viewModel.content.observe(this, listAdapter)
		viewModel.isAscending.observe(this) {
			invalidateMenu()
		}
		viewModel.isLoading.observe(this) { isLoading ->
			viewBinding.progressBar.showOrHide(isLoading)
		}
		viewModel.onError.observeEvent(this, SnackbarErrorObserver(viewBinding.recyclerView, null))
	}

	private fun populateLiveTrackerSourcePills() {
		val container = viewBinding.trackerSourcesContainer
		container.removeAllViews()
		val d = resources.displayMetrics.density
		val liveServices = listOf(
			ScrobblerService.MAL to 0xFF2E51A2L,
			ScrobblerService.COMICK to 0xFF9D4EDDL,
			ScrobblerService.ANILIST to 0xFF38BDF8L,
			ScrobblerService.KITSU to 0xFFFF6B4AL,
			ScrobblerService.SHIKIMORI to 0xFF2ECC71L,
			ScrobblerService.MANGABAKA to 0xFFF5C542L,
			ScrobblerService.HARDCOVER to 0xFFF472B6L,
		)
		liveServices.forEach { (service, colorHex) ->
			val chip = Chip(this).apply {
				text = getString(service.titleResId)
				setChipIconResource(service.iconResId)
				isChipIconVisible = true
				setTextColor(Color.WHITE)
				chipBackgroundColor = ColorStateList.valueOf(Color.argb(195, 14, 16, 26))
				chipStrokeColor = ColorStateList.valueOf(colorHex.toInt())
				chipStrokeWidth = 1.3f * d
				layoutParams = LinearLayout.LayoutParams(
					ViewGroup.LayoutParams.WRAP_CONTENT,
					ViewGroup.LayoutParams.WRAP_CONTENT,
				).apply { marginEnd = (8 * d).toInt() }
				setOnClickListener {
					router.openScrobblerSettings(service)
				}
			}
			container.addView(chip)
		}
	}

	override fun onApplyWindowInsets(v: View, insets: WindowInsetsCompat): WindowInsetsCompat {
		val barsInsets = insets.systemBarsInsets
		val basePadding = v.resources.getDimensionPixelOffset(R.dimen.list_spacing_normal)
		viewBinding.appbar.updatePadding(
			top = barsInsets.top,
			left = barsInsets.left,
			right = barsInsets.right,
		)
		viewBinding.recyclerView.setPadding(
			barsInsets.left + basePadding,
			basePadding,
			barsInsets.right + basePadding,
			barsInsets.bottom + basePadding,
		)
		return insets.consumeAllSystemBarsInsets()
	}

	override fun onItemClick(item: UnifiedScrobblingItem, view: View) {
		router.openDetails(item.mangaId)
	}

	companion object {
		private const val MENU_SORT = 1001
	}
}
