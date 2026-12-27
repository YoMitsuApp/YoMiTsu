package io.github.yomitsuapp.yomitsu.core.prefs

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.yomitsuapp.parsers.model.MediaDomain
import io.github.yomitsuapp.yomitsu.core.model.MediaWorld
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shared persisted selection for YoMiTsu's Home mode (`activeWorld == null`) vs. the 6 isolated
 * [MediaWorld] panels (`ONE_NOVEL`, `NOVEL`, `COMIC`, `ANIME`, `DONGHUA`, `DRAMA`).
 */
@Singleton
class MediaPanelStore @Inject constructor(
	@ApplicationContext context: Context,
) {
	private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

	// v5.0.3 Cold-Start Rule: ALWAYS boot into YoMiTsu Main Panel (activeWorld == null) on cold launch.
	// Active worlds are entered explicitly via Intent extras or Portal switching during the session.
	private val _activeWorld = MutableStateFlow<MediaWorld?>(null)
	val activeWorld: StateFlow<MediaWorld?> = _activeWorld.asStateFlow()

	private val _activeDomain = MutableStateFlow(loadDomain(KEY_ACTIVE_DOMAIN))
	val activeDomain: StateFlow<MediaDomain> = _activeDomain.asStateFlow()

	private val _comicShow18Plus = MutableStateFlow(prefs.getBoolean(KEY_COMIC_SHOW_18_PLUS, false))
	val comicShow18Plus: StateFlow<Boolean> = _comicShow18Plus.asStateFlow()

	private val _animeShow18Plus = MutableStateFlow(prefs.getBoolean(KEY_ANIME_SHOW_18_PLUS, false))
	val animeShow18Plus: StateFlow<Boolean> = _animeShow18Plus.asStateFlow()

	private val _historyCategoryFilter = MutableStateFlow(prefs.getString(KEY_HISTORY_CATEGORY, CATEGORY_ALL) ?: CATEGORY_ALL)
	val historyCategoryFilter: StateFlow<String> = _historyCategoryFilter.asStateFlow()

	private val _globalTrackedIds = MutableStateFlow(loadLongSet(KEY_GLOBAL_TRACKED_IDS))
	val globalTrackedIds: StateFlow<Set<Long>> = _globalTrackedIds.asStateFlow()

	private val _customOneNovelSources = MutableStateFlow(loadCustomSources())
	val customOneNovelSources: StateFlow<List<Pair<String, String>>> = _customOneNovelSources.asStateFlow()

	fun enterWorld(world: MediaWorld) {
		_activeWorld.value = world
		_activeDomain.value = world.mediaDomain
		prefs.edit {
			putString(KEY_ACTIVE_WORLD, world.id)
			putString(KEY_ACTIVE_DOMAIN, world.mediaDomain.name)
		}
	}

	fun returnHome() {
		if (_activeWorld.value == null) return
		_activeWorld.value = null
		prefs.edit { remove(KEY_ACTIVE_WORLD) }
	}

	fun select(domain: MediaDomain) {
		val world = MediaWorld.fromDomain(domain)
		_activeDomain.value = domain
		if (_activeWorld.value != null) {
			_activeWorld.value = world
		}
		prefs.edit {
			putString(KEY_ACTIVE_DOMAIN, domain.name)
			if (_activeWorld.value != null) {
				putString(KEY_ACTIVE_WORLD, world.id)
			}
		}
	}

	fun setComicShow18Plus(show: Boolean) {
		if (_comicShow18Plus.value == show) return
		_comicShow18Plus.value = show
		prefs.edit { putBoolean(KEY_COMIC_SHOW_18_PLUS, show) }
	}

	fun setAnimeShow18Plus(show: Boolean) {
		if (_animeShow18Plus.value == show) return
		_animeShow18Plus.value = show
		prefs.edit { putBoolean(KEY_ANIME_SHOW_18_PLUS, show) }
	}

	fun setHistoryCategoryFilter(category: String) {
		if (_historyCategoryFilter.value == category) return
		_historyCategoryFilter.value = category
		prefs.edit { putString(KEY_HISTORY_CATEGORY, category) }
	}

	fun toggleGlobalTrack(mangaId: Long): Boolean {
		val current = _globalTrackedIds.value.toMutableSet()
		val added = if (mangaId in current) {
			current.remove(mangaId)
			false
		} else {
			current.add(mangaId)
			true
		}
		_globalTrackedIds.value = current
		prefs.edit { putStringSet(KEY_GLOBAL_TRACKED_IDS, current.map { it.toString() }.toSet()) }
		return added
	}

	fun isGloballyTracked(mangaId: Long): Boolean = mangaId in _globalTrackedIds.value

	fun addCustomOneNovelSource(name: String, url: String) {
		val cleanedName = name.trim()
		val cleanedUrl = url.trim().let { if (it.startsWith("http")) it else "https://$it" }
		if (cleanedName.isEmpty() || cleanedUrl.length < 10) return
		val updated = _customOneNovelSources.value.toMutableList().apply {
			removeAll { it.second == cleanedUrl }
			add(cleanedName to cleanedUrl)
		}
		_customOneNovelSources.value = updated
		prefs.edit {
			putStringSet(KEY_CUSTOM_ONE_NOVEL_SOURCES, updated.map { "${it.first}||${it.second}" }.toSet())
		}
	}

	private fun loadLongSet(key: String): Set<Long> =
		prefs.getStringSet(key, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

	private fun loadCustomSources(): List<Pair<String, String>> =
		prefs.getStringSet(KEY_CUSTOM_ONE_NOVEL_SOURCES, emptySet()).orEmpty().mapNotNull { raw ->
			val idx = raw.indexOf("||")
			if (idx <= 0) null else raw.substring(0, idx) to raw.substring(idx + 2)
		}.sortedBy { it.first }

	private fun loadDomain(key: String): MediaDomain {
		val raw = prefs.getString(key, null) ?: return MediaDomain.COMIC
		return MediaDomain.entries.firstOrNull { it.name == raw } ?: MediaDomain.COMIC
	}

	private fun loadWorld(key: String): MediaWorld? {
		val raw = prefs.getString(key, null) ?: return null
		return MediaWorld.fromId(raw)
	}

	companion object {
		private const val PREFS_NAME = "yomitsu_panel_prefs"
		private const val KEY_ACTIVE_DOMAIN = "active_media_domain"
		private const val KEY_ACTIVE_WORLD = "active_media_world"
		private const val KEY_COMIC_SHOW_18_PLUS = "comic_panel_show_18_plus"
		private const val KEY_ANIME_SHOW_18_PLUS = "anime_panel_show_18_plus"
		private const val KEY_HISTORY_CATEGORY = "global_history_category"
		private const val KEY_GLOBAL_TRACKED_IDS = "global_tracked_manga_ids"
		private const val KEY_CUSTOM_ONE_NOVEL_SOURCES = "custom_one_novel_sources"
		const val CATEGORY_ALL = "ALL"
		const val CATEGORY_TRACKING = "TRACKING"
	}
}
