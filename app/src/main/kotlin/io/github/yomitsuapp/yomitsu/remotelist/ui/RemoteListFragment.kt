package io.github.yomitsuapp.yomitsu.remotelist.ui

import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import androidx.core.view.MenuProvider
import androidx.fragment.app.viewModels
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.model.getLocale
import io.github.yomitsuapp.yomitsu.core.model.getTitle
import io.github.yomitsuapp.yomitsu.core.nav.router
import io.github.yomitsuapp.yomitsu.core.ui.list.ListSelectionController
import io.github.yomitsuapp.yomitsu.core.ui.util.MenuInvalidator
import io.github.yomitsuapp.yomitsu.core.util.ext.addMenuProvider
import io.github.yomitsuapp.yomitsu.core.util.ext.getCauseUrl
import io.github.yomitsuapp.yomitsu.core.util.ext.isHttpUrl
import io.github.yomitsuapp.yomitsu.core.util.ext.observe
import io.github.yomitsuapp.yomitsu.core.util.ext.observeEvent
import io.github.yomitsuapp.yomitsu.core.util.ext.viewLifecycleScope
import io.github.yomitsuapp.yomitsu.core.util.ext.withArgs
import io.github.yomitsuapp.yomitsu.databinding.FragmentListBinding
import io.github.yomitsuapp.yomitsu.filter.ui.FilterCoordinator
import io.github.yomitsuapp.yomitsu.list.ui.MangaListFragment
import io.github.yomitsuapp.parsers.model.MangaSource
import io.github.yomitsuapp.yomitsu.search.domain.SearchKind
import io.github.yomitsuapp.yomitsu.onenovel.translation.AutoTranslateBannerController
import io.github.yomitsuapp.yomitsu.onenovel.translation.NovelTranslationService
import io.github.yomitsuapp.yomitsu.onenovel.translation.TranslatedTextOverlay
import io.github.yomitsuapp.yomitsu.onenovel.translation.TranslationLanguage
import io.github.yomitsuapp.parsers.model.ParserMangaSource
import javax.inject.Inject
import io.github.yomitsuapp.yomitsu.search.ui.MangaListActivity

@AndroidEntryPoint
class RemoteListFragment : MangaListFragment(), FilterCoordinator.Owner, View.OnClickListener {

    override val viewModel by viewModels<RemoteListViewModel>()

    @Inject
    lateinit var novelTranslationService: NovelTranslationService

    private var translateBannerController: AutoTranslateBannerController? = null

    override val filterCoordinator: FilterCoordinator
        get() = viewModel.filterCoordinator

    override fun onViewBindingCreated(binding: FragmentListBinding, savedInstanceState: Bundle?) {
        super.onViewBindingCreated(binding, savedInstanceState)
        addMenuProvider(RemoteListMenuProvider())
        translateBannerController = AutoTranslateBannerController(
            root = binding.translationBanner.root,
            translationService = novelTranslationService,
            onTranslateRequested = { sourceKey, detectedLang, targetCode ->
                val titles = (viewModel.content.value as? List<*>)
                    ?.mapNotNull { (it as? io.github.yomitsuapp.yomitsu.list.ui.model.MangaListModel)?.title }
                    ?.distinct()
                    .orEmpty()
                if (titles.isEmpty()) return@AutoTranslateBannerController
                translateBannerController?.setTranslating(true)
                viewLifecycleScope.launch {
                    val map = novelTranslationService.translateBatch(titles, detectedLang, TranslationLanguage.fromCode(targetCode))
                    TranslatedTextOverlay.putAll(map)
                    TranslatedTextOverlay.setSourceEnabled(sourceKey, true)
                    translateBannerController?.setTranslating(false)
                    binding.recyclerView.adapter?.notifyDataSetChanged()
                }
            },
            onShowOriginalRequested = {
                TranslatedTextOverlay.setSourceEnabled(viewModel.source.name, false)
                binding.recyclerView.adapter?.notifyDataSetChanged()
            },
        )
        viewModel.content.observe(viewLifecycleOwner) { items ->
            val srcLocale = viewModel.source.getLocale()?.language?.takeUnless { it == "und" }
            val sampleTitle = items.firstNotNullOfOrNull { (it as? io.github.yomitsuapp.yomitsu.list.ui.model.MangaListModel)?.title }
            translateBannerController?.bind(
                sourceKey = viewModel.source.name,
                sourceLocale = srcLocale,
                sampleText = sampleTitle,
            )
        }
        addMenuProvider(
            MangaSearchMenuProvider(filterCoordinator, viewModel) { isSearchMode ->
                (activity as? MangaListActivity)?.setFilterHeaderVisible(!isSearchMode)
            },
        )
        viewModel.isRandomLoading.observe(viewLifecycleOwner, MenuInvalidator(requireActivity()))
        viewModel.onOpenManga.observeEvent(viewLifecycleOwner) { router.openDetails(it) }
        viewModel.onSourceBroken.observeEvent(viewLifecycleOwner) { showSourceBrokenWarning() }
        viewModel.onCaptchaRequired.observeEvent(viewLifecycleOwner) { e ->
            viewLifecycleScope.launch {
                viewModel.setCaptchaResolving(true)
                try {
                    if (exceptionResolver.resolve(e, tryAutoResolve = true)) {
                        viewModel.onRetry()
                    }
                } finally {
                    viewModel.setCaptchaResolving(false)
                }
            }
        }
        filterCoordinator.observe().distinctUntilChangedBy { it.listFilter.isEmpty() }
            .drop(1)
            .observe(viewLifecycleOwner) {
                activity?.invalidateMenu()
            }
    }

    override fun onScrolledToEnd() {
        viewModel.loadNextPage()
    }

    override fun onCreateActionMode(
        controller: ListSelectionController,
        menuInflater: MenuInflater,
        menu: Menu
    ): Boolean {
        menuInflater.inflate(R.menu.mode_remote, menu)
        return super.onCreateActionMode(controller, menuInflater, menu)
    }

    override fun onFilterClick(view: View?) {
        router.showFilterSheet()
    }

    override fun onEmptyActionClick() {
        if (filterCoordinator.isFilterApplied) {
            filterCoordinator.reset()
        } else {
            openInBrowser(null) // should never be called
        }
    }

    override fun onFooterButtonClick() {
        val filter = filterCoordinator.snapshot().listFilter
        when {
            !filter.query.isNullOrEmpty() -> router.openSearch(filter.query.orEmpty(), SearchKind.SIMPLE)
            !filter.author.isNullOrEmpty() -> router.openSearch(filter.author.orEmpty(), SearchKind.AUTHOR)
            filter.tags.size == 1 -> router.openSearch(filter.tags.singleOrNull()?.title.orEmpty(), SearchKind.TAG)
        }
    }

    override fun onSecondaryErrorActionClick(error: Throwable) {
        openInBrowser(error.getCauseUrl())
    }

    override fun onClick(v: View?) = Unit // from Snackbar, do nothing

    private fun openInBrowser(url: String?) {
        if (url?.isHttpUrl() == true) {
            router.openBrowser(
                url = url,
                source = viewModel.source,
                title = viewModel.source.getTitle(requireContext()),
            )
        } else {
            Snackbar.make(requireViewBinding().recyclerView, R.string.operation_not_supported, Snackbar.LENGTH_SHORT)
                .show()
        }
    }

    private fun showSourceBrokenWarning() {
        val snackbar = Snackbar.make(
            viewBinding?.recyclerView ?: return,
            R.string.source_broken_warning,
            Snackbar.LENGTH_INDEFINITE,
        )
        snackbar.setAction(R.string.got_it, this)
        snackbar.show()
    }

    private inner class RemoteListMenuProvider : MenuProvider {

        override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
            menuInflater.inflate(R.menu.opt_list_remote, menu)
        }

        override fun onMenuItemSelected(menuItem: MenuItem): Boolean = when (menuItem.itemId) {
            R.id.action_source_settings -> {
                router.openSourceSettings(viewModel.source)
                true
            }

            R.id.action_random -> {
                viewModel.openRandom()
                true
            }

            R.id.action_filter -> {
                onFilterClick(null)
                true
            }

            R.id.action_filter_reset -> {
                filterCoordinator.reset()
                true
            }

            else -> false
        }

        override fun onPrepareMenu(menu: Menu) {
            super.onPrepareMenu(menu)
            menu.findItem(R.id.action_random)?.isEnabled = !viewModel.isRandomLoading.value
            menu.findItem(R.id.action_filter_reset)?.isVisible = filterCoordinator.isFilterApplied
        }
    }

    companion object {

        const val ARG_SOURCE = "provider"

        fun newInstance(source: MangaSource) = RemoteListFragment().withArgs(1) {
            putString(ARG_SOURCE, source.name)
        }
    }
}
