package io.github.yomitsuapp.yomitsu.details.ui.related

import android.os.Bundle
import io.github.yomitsuapp.yomitsu.core.model.mediaDomain
import io.github.yomitsuapp.yomitsu.core.model.parcelable.ParcelableManga
import io.github.yomitsuapp.yomitsu.core.model.relatedHeadingResId
import io.github.yomitsuapp.yomitsu.core.nav.AppRouter
import io.github.yomitsuapp.yomitsu.core.ui.FragmentContainerActivity
import io.github.yomitsuapp.yomitsu.core.util.ext.getParcelableExtraCompat

class RelatedMangaActivity : FragmentContainerActivity(RelatedListFragment::class.java) {

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		val seed = intent?.getParcelableExtraCompat<ParcelableManga>(AppRouter.KEY_MANGA)?.manga
		if (seed != null) {
			title = getString(seed.mediaDomain.relatedHeadingResId())
		}
	}
}
