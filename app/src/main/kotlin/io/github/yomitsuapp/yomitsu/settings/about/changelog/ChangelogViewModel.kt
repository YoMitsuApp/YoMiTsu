package io.github.yomitsuapp.yomitsu.settings.about.changelog

import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.yomitsuapp.yomitsu.core.github.AppUpdateRepository
import io.github.yomitsuapp.yomitsu.core.github.ReleaseNotesEntry
import io.github.yomitsuapp.yomitsu.core.github.ReleaseNotesHelper
import io.github.yomitsuapp.yomitsu.core.ui.BaseViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

@HiltViewModel
class ChangelogViewModel @Inject constructor(
	private val appUpdateRepository: AppUpdateRepository,
) : BaseViewModel() {

	private val _releases = MutableStateFlow(ReleaseNotesHelper.bundledReleases)
	val releases = _releases.asStateFlow()

	private val _isRefreshing = MutableStateFlow(true)
	val isRefreshing = _isRefreshing.asStateFlow()

	init {
		refresh()
	}

	fun refresh() {
		launchLoadingJob(Dispatchers.Default) {
			_isRefreshing.value = true
			try {
				_releases.value = appUpdateRepository.getAllReleasesForChangelog()
			} finally {
				_isRefreshing.value = false
			}
		}
	}
}
