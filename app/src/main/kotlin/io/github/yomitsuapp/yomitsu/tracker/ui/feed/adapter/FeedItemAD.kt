package io.github.yomitsuapp.yomitsu.tracker.ui.feed.adapter

import androidx.core.content.ContextCompat
import com.hannesdorfmann.adapterdelegates4.dsl.adapterDelegateViewBinding
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.model.isStreamingDomain
import io.github.yomitsuapp.yomitsu.core.model.mediaDomain
import io.github.yomitsuapp.yomitsu.core.ui.list.OnListItemClickListener
import io.github.yomitsuapp.yomitsu.core.util.ext.drawableStart
import io.github.yomitsuapp.yomitsu.core.util.ext.getQuantityStringSafe
import io.github.yomitsuapp.yomitsu.databinding.ItemFeedBinding
import io.github.yomitsuapp.yomitsu.list.ui.model.ListModel
import io.github.yomitsuapp.yomitsu.tracker.ui.feed.model.FeedItem

fun feedItemAD(
	clickListener: OnListItemClickListener<FeedItem>,
) = adapterDelegateViewBinding<FeedItem, ListModel, ItemFeedBinding>(
	{ inflater, parent -> ItemFeedBinding.inflate(inflater, parent, false) },
) {
	val indicatorNew = ContextCompat.getDrawable(context, R.drawable.ic_new)

	itemView.setOnClickListener {
		clickListener.onItemClick(item, it)
	}

	bind {
		binding.imageViewCover.setImageAsync(item.imageUrl, item.manga.source)
		binding.textViewTitle.text = item.title
		val pluralRes = if (item.manga.source.isStreamingDomain()) {
			R.plurals.new_episodes
		} else {
			R.plurals.new_chapters
		}
		binding.textViewSummary.text = context.resources.getQuantityStringSafe(
			pluralRes,
			item.count,
			item.count,
		)
		binding.textViewSummary.drawableStart = if (item.isNew) {
			indicatorNew
		} else {
			null
		}
	}
}
