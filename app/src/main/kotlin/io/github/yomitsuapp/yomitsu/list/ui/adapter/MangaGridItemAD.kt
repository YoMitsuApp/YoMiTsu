package io.github.yomitsuapp.yomitsu.list.ui.adapter

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import androidx.appcompat.R as appcompatR
import androidx.core.graphics.ColorUtils
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.preference.PreferenceManager
import com.hannesdorfmann.adapterdelegates4.dsl.adapterDelegateViewBinding
import io.github.yomitsuapp.yomitsu.core.prefs.AppSettings
import io.github.yomitsuapp.yomitsu.core.util.ext.getThemeColor
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.ui.list.AdapterDelegateClickListenerAdapter
import io.github.yomitsuapp.yomitsu.core.ui.list.OnListItemClickListener
import io.github.yomitsuapp.yomitsu.core.util.ext.setTooltipCompat
import io.github.yomitsuapp.yomitsu.databinding.ItemMangaGridBinding
import io.github.yomitsuapp.yomitsu.list.ui.ListModelDiffCallback.Companion.PAYLOAD_PROGRESS_CHANGED
import io.github.yomitsuapp.yomitsu.list.ui.model.ListModel
import io.github.yomitsuapp.yomitsu.list.ui.model.MangaGridModel
import io.github.yomitsuapp.yomitsu.list.ui.model.MangaListModel
import io.github.yomitsuapp.yomitsu.list.ui.size.ItemSizeResolver

// A separate overload rather than a defaulted parameter: callers pass the click listener as a trailing lambda,
// which would otherwise bind to the new last parameter.
fun mangaGridItemAD(
	sizeResolver: ItemSizeResolver,
	clickListener: OnListItemClickListener<MangaListModel>,
) = mangaGridItemAD(sizeResolver, clickListener, null)

fun mangaGridItemAD(
	sizeResolver: ItemSizeResolver,
	clickListener: OnListItemClickListener<MangaListModel>,
	onDismissClick: ((MangaListModel, View) -> Unit)?,
) = adapterDelegateViewBinding<MangaGridModel, ListModel, ItemMangaGridBinding>(
	{ inflater, parent -> ItemMangaGridBinding.inflate(inflater, parent, false) },
) {

	AdapterDelegateClickListenerAdapter(this, clickListener).attach(itemView)
	val prefs = PreferenceManager.getDefaultSharedPreferences(context)
	val isTitleOverCover = prefs.getString(AppSettings.KEY_CARD_TITLE_POSITION, AppSettings.CARD_TITLE_BELOW) ==
		AppSettings.CARD_TITLE_OVERLAY
	val isCompactSpacing = prefs.getString(AppSettings.KEY_CARD_GRID_SPACING, AppSettings.CARD_GRID_SPACED) ==
		AppSettings.CARD_GRID_COMPACT

	// Kotatsu-Redo default: title below the rounded 12dp cover (max 2 lines) with spaced 8dp gaps.
	// Appearance settings can switch to Overlaid on Cover and/or Compact (no gap).
	binding.textViewTitleOverlay.isVisible = isTitleOverCover
	binding.textViewTitle.isVisible = !isTitleOverCover
	binding.textViewTitle.maxLines = 2
	binding.textViewTitleOverlay.maxLines = 2
	val titleView = if (isTitleOverCover) {
		binding.textViewTitleOverlay.apply {
			setTextColor(Color.WHITE)
			setShadowLayer(3f, 0f, 1f, 0xB3000000.toInt())
		}
	} else {
		binding.textViewTitle
	}
	sizeResolver.attachToView(itemView, titleView, binding.progressView)
	// Opt-in: only Explore passes a callback. The button consumes its own touches, so the card's click
	// and long-press never see them.
	binding.buttonDismiss.isVisible = onDismissClick != null
	if (onDismissClick != null) {
		binding.buttonDismiss.setTooltipCompat(R.string.not_interested)
		binding.buttonDismiss.setOnClickListener { onDismissClick(item, it) }
	}

	binding.viewScrim.isVisible = isTitleOverCover
	val gridSpacing = context.resources.getDimensionPixelOffset(
		if (isCompactSpacing) R.dimen.manga_grid_spacing_tight else R.dimen.manga_grid_spacing,
	)
	itemView.updateLayoutParams<ViewGroup.MarginLayoutParams> {
		setMargins(0, 0, 0, 0)
	}
	itemView.setPadding(gridSpacing, gridSpacing, gridSpacing, if (isTitleOverCover && isCompactSpacing) 0 else gridSpacing)
	if (isTitleOverCover) {
		val darkAccent = ColorUtils.blendARGB(
			context.getThemeColor(appcompatR.attr.colorPrimary),
			Color.BLACK,
			SCRIM_DARKEN,
		)
		binding.viewScrim.background = GradientDrawable(
			GradientDrawable.Orientation.BOTTOM_TOP,
			intArrayOf(
				ColorUtils.setAlphaComponent(darkAccent, 0xF2),
				ColorUtils.setAlphaComponent(darkAccent, 0xC0),
				ColorUtils.setAlphaComponent(darkAccent, 0x00),
			),
		).apply {
			val radius = SCRIM_CORNER_RADIUS_DP * context.resources.displayMetrics.density
			cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, radius, radius, radius, radius)
		}
	}

	bind { payloads ->
		itemView.setTooltipCompat(item.getSummary(context))
		titleView.text = io.github.yomitsuapp.yomitsu.onenovel.translation.TranslatedTextOverlay.resolve(
			item.title,
			item.manga.source.name,
		)
		binding.progressView.setProgress(item.progress, PAYLOAD_PROGRESS_CHANGED in payloads)
		// The dismiss button takes the corner the progress ring would use
		if (onDismissClick != null) binding.progressView.isVisible = false
		with(binding.iconsView) {
			clearIcons()
			if (item.isPinned) addIcon(R.drawable.ic_pin_small)
			if (item.isSaved) addIcon(R.drawable.ic_storage)
			isVisible = iconsCount > 0
		}
		// Favourite moved out of the top-left icon strip and into the status cluster opposite it.
		binding.imageViewFavourite.isVisible = item.isFavorite
		binding.imageViewCover.setImageAsync(item.coverUrl, item.manga)
		binding.badge.number = item.counter
		binding.badge.isVisible = item.counter > 0
	}
}

private const val SCRIM_DARKEN = 0.78f
private const val SCRIM_CORNER_RADIUS_DP = 12f
