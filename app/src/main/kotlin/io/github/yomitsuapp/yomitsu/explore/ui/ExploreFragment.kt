package io.github.yomitsuapp.yomitsu.explore.ui

import android.content.DialogInterface
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.appcompat.view.ActionMode
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dagger.hilt.android.AndroidEntryPoint
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.exceptions.resolve.SnackbarErrorObserver
import io.github.yomitsuapp.yomitsu.core.model.LocalMangaSource
import io.github.yomitsuapp.yomitsu.core.model.MediaWorld
import io.github.yomitsuapp.yomitsu.core.ui.widgets.GlowingPillStyle
import io.github.yomitsuapp.yomitsu.core.nav.router
import io.github.yomitsuapp.yomitsu.core.parser.external.ExternalMangaSource
import io.github.yomitsuapp.yomitsu.core.ui.BaseFragment
import io.github.yomitsuapp.yomitsu.core.ui.dialog.BigButtonsAlertDialog
import io.github.yomitsuapp.yomitsu.core.ui.list.ListSelectionController
import io.github.yomitsuapp.yomitsu.core.ui.list.OnListItemClickListener
import io.github.yomitsuapp.yomitsu.core.ui.util.RecyclerViewOwner
import io.github.yomitsuapp.yomitsu.core.ui.util.ReversibleActionObserver
import io.github.yomitsuapp.yomitsu.core.ui.util.SpanSizeResolver
import io.github.yomitsuapp.yomitsu.core.util.ext.addMenuProvider
import io.github.yomitsuapp.yomitsu.core.util.ext.consumeAllSystemBarsInsets
import io.github.yomitsuapp.yomitsu.core.util.ext.findAppCompatDelegate
import io.github.yomitsuapp.yomitsu.core.util.ext.observe
import io.github.yomitsuapp.yomitsu.core.util.ext.observeEvent
import io.github.yomitsuapp.yomitsu.core.util.ext.systemBarsInsets
import io.github.yomitsuapp.yomitsu.databinding.FragmentExploreBinding
import io.github.yomitsuapp.yomitsu.explore.ui.adapter.ExploreAdapter
import io.github.yomitsuapp.yomitsu.explore.ui.preset.SourcePresetListActivity
import io.github.yomitsuapp.yomitsu.explore.ui.adapter.ExploreListEventListener
import io.github.yomitsuapp.yomitsu.explore.ui.model.MangaSourceItem
import io.github.yomitsuapp.yomitsu.list.ui.adapter.TypedListSpacingDecoration
import io.github.yomitsuapp.yomitsu.list.ui.model.ListHeader
import io.github.yomitsuapp.parsers.model.Manga
import io.github.yomitsuapp.parsers.model.ParserMangaSource
import io.github.yomitsuapp.yomitsu.settings.sources.catalog.SourcesCatalogSection

@AndroidEntryPoint
class ExploreFragment :
	BaseFragment<FragmentExploreBinding>(),
	RecyclerViewOwner,
	ExploreListEventListener,
	OnListItemClickListener<MangaSourceItem>, ListSelectionController.Callback {

	private val viewModel by viewModels<ExploreViewModel>()
	private var exploreAdapter: ExploreAdapter? = null
	private var sourceSelectionController: ListSelectionController? = null

	override val recyclerView: RecyclerView?
		get() = viewBinding?.recyclerView

	override fun onCreateViewBinding(inflater: LayoutInflater, container: ViewGroup?): FragmentExploreBinding {
		return FragmentExploreBinding.inflate(inflater, container, false)
	}

	override fun onViewBindingCreated(binding: FragmentExploreBinding, savedInstanceState: Bundle?) {
		super.onViewBindingCreated(binding, savedInstanceState)
		exploreAdapter = ExploreAdapter(this, this) { manga, view ->
			router.openDetails(manga)
		}
		sourceSelectionController = ListSelectionController(
			appCompatDelegate = checkNotNull(findAppCompatDelegate()),
			decoration = SourceSelectionDecoration(binding.root.context),
			registryOwner = this,
			callback = this,
		)
		with(binding.recyclerView) {
			adapter = exploreAdapter
			setHasFixedSize(true)
			SpanSizeResolver(this, resources.getDimensionPixelSize(R.dimen.explore_grid_width)).attach()
			addItemDecoration(TypedListSpacingDecoration(context, false))
			checkNotNull(sourceSelectionController).attachToRecyclerView(this)
		}
		addMenuProvider(ExploreMenuProvider(requireContext(), router))
		binding.mediaPanelSwitcher.onDomainSelected = viewModel::selectDomain
		viewModel.activeDomain.observe(viewLifecycleOwner, binding.mediaPanelSwitcher::setSelectedDomain)
		viewModel.activeWorld.observe(viewLifecycleOwner) { world ->
			binding.mediaPanelSwitcher.isVisible = world == null
			val isComic = world == MediaWorld.COMIC || (world == null && viewModel.activeDomain.value == io.github.yomitsuapp.parsers.model.MediaDomain.COMIC)
			val isAnime = world == MediaWorld.ANIME
			val isOneNovel = world == MediaWorld.ONE_NOVEL
			binding.comicTierChips.isVisible = isComic || isAnime
			binding.oneNovelSourcesScroll.isVisible = isOneNovel
			binding.fabAddSources.isVisible = isOneNovel
			if (isComic) {
				binding.chipComicGeneral.text = "Manga / Manhwa / Manhua"
				binding.chipComic18plus.text = "Hentai 18+"
			} else if (isAnime) {
				binding.chipComicGeneral.text = "General"
				binding.chipComic18plus.text = "18+"
			}
			if (world != null) {
				io.github.yomitsuapp.yomitsu.core.ui.theme.GlassViewBackdrop.attach(
					binding.root,
					world.illustrationRes,
					world.accentHex.toInt(),
					scrimAlpha = 205,
				)
			}
		}
		binding.chipComic18plus.isVisible = !viewModel.isNsfwContentDisabled
		binding.chipComicGeneral.setOnClickListener {
			if (viewModel.activeWorld.value == MediaWorld.ANIME) {
				viewModel.setAnimeShow18Plus(false)
			} else {
				viewModel.setComicShow18Plus(false)
			}
		}
		binding.chipComic18plus.setOnClickListener {
			if (viewModel.activeWorld.value == MediaWorld.ANIME) {
				viewModel.setAnimeShow18Plus(true)
			} else {
				viewModel.setComicShow18Plus(true)
			}
		}
		viewModel.comicShow18Plus.observe(viewLifecycleOwner) { show18Plus ->
			if (viewModel.activeWorld.value != MediaWorld.ANIME) {
				val safe18 = show18Plus && !viewModel.isNsfwContentDisabled
				binding.chipComicGeneral.isChecked = !safe18
				binding.chipComic18plus.isChecked = safe18
				GlowingPillStyle.applyToChip(binding.chipComicGeneral, "Manga / Manhwa / Manhua", !safe18)
				GlowingPillStyle.applyToChip(binding.chipComic18plus, "Hentai 18+", safe18)
			}
		}
		viewModel.animeShow18Plus.observe(viewLifecycleOwner) { show18Plus ->
			if (viewModel.activeWorld.value == MediaWorld.ANIME) {
				val safe18 = show18Plus && !viewModel.isNsfwContentDisabled
				binding.chipComicGeneral.isChecked = !safe18
				binding.chipComic18plus.isChecked = safe18
				GlowingPillStyle.applyToChip(binding.chipComicGeneral, "General", !safe18)
				GlowingPillStyle.applyToChip(binding.chipComic18plus, "18+", safe18)
			}
		}
		// YoMiTsu One Novel built-in YouTube, Dailymotion, Patreon, BuyMeACoffee + custom sources
		viewModel.customOneNovelSources.observe(viewLifecycleOwner) { customList ->
			val container = binding.oneNovelSourcesContainer
			container.removeAllViews()
			val d = resources.displayMetrics.density
			val builtins = listOf(
				Triple("YouTube", "https://www.youtube.com/channel/UCYbxMgm7-zuEc5Y58L3KbLA/", 0xFFFF4D5EL),
				Triple("Dailymotion", "https://www.dailymotion.com/user/ONENOVEL", 0xFF38BDF8L),
				Triple("Patreon", "https://www.patreon.com/cw/Shadow_Knight_AK", 0xFFFB923CL),
				Triple("BuyMeACoffee", "https://buymeacoffee.com/shadow_knight_ak", 0xFFF5C542L),
			)
			val followedChip = com.google.android.material.chip.Chip(requireContext()).apply {
				text = "Followed Authors"
				setTextColor(android.graphics.Color.parseColor("#0A0A10"))
				chipBackgroundColor = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#F5C542"))
				layoutParams = android.widget.LinearLayout.LayoutParams(
					ViewGroup.LayoutParams.WRAP_CONTENT,
					ViewGroup.LayoutParams.WRAP_CONTENT,
				).apply { marginEnd = (8 * d).toInt() }
				setOnClickListener {
					startActivity(android.content.Intent(requireContext(), io.github.yomitsuapp.yomitsu.onenovel.ui.FollowedAuthorsActivity::class.java))
				}
			}
			container.addView(followedChip)
			val all = builtins + customList.map { Triple(it.first, it.second, 0xFF2CE6C8L) }
			all.forEach { (name, url, color) ->
				val chip = com.google.android.material.chip.Chip(requireContext()).apply {
					text = name
					setTextColor(android.graphics.Color.WHITE)
					chipBackgroundColor = android.content.res.ColorStateList.valueOf(android.graphics.Color.argb(195, 14, 16, 26))
					chipStrokeColor = android.content.res.ColorStateList.valueOf(color.toInt())
					chipStrokeWidth = 1.3f * d
					layoutParams = android.widget.LinearLayout.LayoutParams(
						ViewGroup.LayoutParams.WRAP_CONTENT,
						ViewGroup.LayoutParams.WRAP_CONTENT,
					).apply { marginEnd = (8 * d).toInt() }
					setOnClickListener {
						startActivity(io.github.yomitsuapp.yomitsu.core.nav.AppRouter.browserIntent(requireContext(), url, null, name))
					}
				}
				container.addView(chip)
			}
		}
		binding.fabAddSources.setOnClickListener {
			val ctx = requireContext()
			val form = android.widget.LinearLayout(ctx).apply {
				orientation = android.widget.LinearLayout.VERTICAL
				val pad = (20 * resources.displayMetrics.density).toInt()
				setPadding(pad, pad / 2, pad, 0)
			}
			val nameInput = android.widget.EditText(ctx).apply { hint = "Source Name (e.g. MTL World)" }
			val urlInput = android.widget.EditText(ctx).apply { hint = "https://example.com" }
			form.addView(nameInput)
			form.addView(urlInput)
			com.google.android.material.dialog.MaterialAlertDialogBuilder(ctx)
				.setTitle("+ Add Custom Source")
				.setView(form)
				.setPositiveButton("Add") { _, _ ->
					viewModel.addCustomOneNovelSource(nameInput.text.toString(), urlInput.text.toString())
				}
				.setNegativeButton(android.R.string.cancel, null)
				.show()
		}
		viewModel.content.observe(viewLifecycleOwner, checkNotNull(exploreAdapter))
		viewModel.onError.observeEvent(viewLifecycleOwner, SnackbarErrorObserver(binding.recyclerView, this))
		viewModel.onOpenManga.observeEvent(viewLifecycleOwner, ::onOpenManga)
		viewModel.onActionDone.observeEvent(viewLifecycleOwner, ReversibleActionObserver(binding.recyclerView))
		viewModel.isGrid.observe(viewLifecycleOwner, ::onGridModeChanged)
		viewModel.onShowSuggestionsTip.observeEvent(viewLifecycleOwner) {
			showSuggestionsTip()
		}
	}

	override fun onApplyWindowInsets(v: View, insets: WindowInsetsCompat): WindowInsetsCompat {
		val barsInsets = insets.systemBarsInsets
		val basePadding = v.resources.getDimensionPixelOffset(R.dimen.list_spacing_normal)
		viewBinding?.recyclerView?.setPadding(
			/* left = */ barsInsets.left + basePadding,
			/* top = */ basePadding,
			/* right = */ barsInsets.right + basePadding,
			/* bottom = */ barsInsets.bottom + basePadding,
		)
		return insets.consumeAllSystemBarsInsets()
	}

	override fun onDestroyView() {
		super.onDestroyView()
		sourceSelectionController = null
		exploreAdapter = null
	}

	override fun onListHeaderClick(item: ListHeader, view: View) {
		if (item.payload == R.id.nav_suggestions) {
			router.openSuggestions()
		} else if (viewModel.isAllSourcesEnabled.value) {
			router.openManageSources()
		} else {
			router.openSourcesCatalog()
		}
	}

	override fun onClick(v: View) {
		when (v.id) {
			R.id.button_local -> router.openList(LocalMangaSource, null, null)
			R.id.button_bookmarks -> router.openBookmarks()
			R.id.button_more -> router.openSuggestions()
			R.id.button_downloads -> router.openDownloads()
			R.id.button_books_novels -> router.openSourcesCatalog(SourcesCatalogSection.BOOKS_NOVELS)
			R.id.button_catalogues -> router.openOpdsCatalogues()
			R.id.button_random -> viewModel.openRandom()
			R.id.button_wrap -> router.showWrapAnnouncement()
			R.id.button_presets -> startActivity(
				Intent(requireContext(), SourcePresetListActivity::class.java),
			)
			R.id.button_presets_dropdown -> showPresetsPopup(v)
		}
	}

	private fun showPresetsPopup(anchor: View) {
		val presets = viewModel.presets.value
		val world = viewModel.activeWorld.value
		val activeId = viewModel.activePresetId
		io.github.yomitsuapp.yomitsu.core.ui.menu.GlassMenuDialog.show(
			context = requireContext(),
			title = "Source Presets",
			subtitle = "Switch curated source groups",
			illustrationRes = world?.illustrationRes ?: R.drawable.portal_comic,
			accentHex = world?.accentHex ?: 0xFF9D4EDDL,
			secondaryHex = world?.secondaryHex ?: 0xFFF5C542L,
			actions = listOf(
				io.github.yomitsuapp.yomitsu.core.ui.menu.GlassMenuAction(
					label = getString(R.string.default_sources),
					selected = activeId == 0L,
					onClick = { viewModel.setActivePreset(0L) },
				),
			) + presets.map { preset ->
				io.github.yomitsuapp.yomitsu.core.ui.menu.GlassMenuAction(
					label = preset.title,
					selected = activeId == preset.id,
					onClick = {
						if (activeId == preset.id) viewModel.setActivePreset(0L)
						else viewModel.setActivePreset(preset.id)
					},
				)
			},
		)
	}

	override fun onItemClick(item: MangaSourceItem, view: View) {
		if (sourceSelectionController?.onItemClick(item.id) == true) {
			return
		}
		router.openList(item.source, null, null)
	}

	override fun onItemLongClick(item: MangaSourceItem, view: View): Boolean {
		return sourceSelectionController?.onItemLongClick(view, item.id) == true
	}

	override fun onItemContextClick(item: MangaSourceItem, view: View): Boolean {
		return sourceSelectionController?.onItemContextClick(view, item.id) == true
	}

	override fun onRetryClick(error: Throwable) = Unit

	override fun onEmptyActionClick() = router.openSourcesCatalog()

	override fun onSelectionChanged(controller: ListSelectionController, count: Int) {
		viewBinding?.recyclerView?.invalidateItemDecorations()
	}

	override fun onCreateActionMode(
		controller: ListSelectionController,
		menuInflater: MenuInflater,
		menu: Menu
	): Boolean {
		menuInflater.inflate(R.menu.mode_source, menu)
		return true
	}

	override fun onPrepareActionMode(controller: ListSelectionController, mode: ActionMode?, menu: Menu): Boolean {
		val selectedSources = viewModel.sourcesSnapshot(controller.peekCheckedIds())
		val isSingleSelection = selectedSources.size == 1
		menu.findItem(R.id.action_settings).isVisible = isSingleSelection
		menu.findItem(R.id.action_shortcut).isVisible = isSingleSelection
		menu.findItem(R.id.action_pin).isVisible = selectedSources.all { !it.isPinned }
		menu.findItem(R.id.action_unpin).isVisible = selectedSources.all { it.isPinned }
		menu.findItem(R.id.action_disable)?.isVisible = !viewModel.isAllSourcesEnabled.value &&
			selectedSources.all { it.mangaSource is ParserMangaSource }
		menu.findItem(R.id.action_delete)?.isVisible = selectedSources.all { it.mangaSource is ExternalMangaSource }
		return super.onPrepareActionMode(controller, mode, menu)
	}

	override fun onActionItemClicked(controller: ListSelectionController, mode: ActionMode?, item: MenuItem): Boolean {
		val selectedSources = viewModel.sourcesSnapshot(controller.peekCheckedIds())
		if (selectedSources.isEmpty()) {
			return false
		}
		when (item.itemId) {
			R.id.action_settings -> {
				val source = selectedSources.singleOrNull() ?: return false
				router.openSourceSettings(source)
				mode?.finish()
			}

			R.id.action_disable -> {
				viewModel.disableSources(selectedSources)
				mode?.finish()
			}

			R.id.action_delete -> {
				selectedSources.forEach {
					(it.mangaSource as? ExternalMangaSource)?.let { uninstallExternalSource(it) }
				}
				mode?.finish()
			}

			R.id.action_shortcut -> {
				val source = selectedSources.singleOrNull() ?: return false
				viewModel.requestPinShortcut(source)
				mode?.finish()
			}

			R.id.action_pin -> {
				viewModel.setSourcesPinned(selectedSources, isPinned = true)
				mode?.finish()
			}

			R.id.action_unpin -> {
				viewModel.setSourcesPinned(selectedSources, isPinned = false)
				mode?.finish()
			}

			else -> return false
		}
		return true
	}

	private fun onOpenManga(manga: Manga) {
		router.openDetails(manga)
	}

	private fun onGridModeChanged(isGrid: Boolean) {
		requireViewBinding().recyclerView.layoutManager = if (isGrid) {
			GridLayoutManager(requireContext(), 4).also { lm ->
				lm.spanSizeLookup = ExploreGridSpanSizeLookup(checkNotNull(exploreAdapter), lm)
			}
		} else {
			LinearLayoutManager(requireContext())
		}
	}

	private fun showSuggestionsTip() {
		val listener = DialogInterface.OnClickListener { _, which ->
			viewModel.respondSuggestionTip(which == DialogInterface.BUTTON_POSITIVE)
		}
		BigButtonsAlertDialog.Builder(requireContext())
			.setIcon(R.drawable.ic_suggestion)
			.setTitle(R.string.suggestions_enable_prompt)
			.setPositiveButton(R.string.enable, listener)
			.setNegativeButton(R.string.no_thanks, listener)
			.create()
			.show()
	}

	private fun uninstallExternalSource(source: ExternalMangaSource) {
		val uri = Uri.fromParts("package", source.packageName, null)
		val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
			Intent.ACTION_DELETE
		} else {
			@Suppress("DEPRECATION")
			Intent.ACTION_UNINSTALL_PACKAGE
		}
		context?.startActivity(Intent(action, uri))
	}
}
