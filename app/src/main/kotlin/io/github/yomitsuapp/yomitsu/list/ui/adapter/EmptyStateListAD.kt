package io.github.yomitsuapp.yomitsu.list.ui.adapter

import androidx.core.view.isVisible
import com.hannesdorfmann.adapterdelegates4.dsl.adapterDelegateViewBinding
import io.github.yomitsuapp.yomitsu.core.reporter.IssueCategory
import io.github.yomitsuapp.yomitsu.core.reporter.IssueReportContext
import io.github.yomitsuapp.yomitsu.core.reporter.ReportIssueBottomSheet
import io.github.yomitsuapp.yomitsu.core.reporter.findFragmentActivity
import io.github.yomitsuapp.yomitsu.core.util.ext.setTextAndVisible
import io.github.yomitsuapp.yomitsu.databinding.ItemEmptyStateBinding
import io.github.yomitsuapp.yomitsu.list.ui.model.EmptyState
import io.github.yomitsuapp.yomitsu.list.ui.model.ListModel

fun emptyStateListAD(
	listener: ListStateHolderListener?,
) = adapterDelegateViewBinding<EmptyState, ListModel, ItemEmptyStateBinding>(
	{ inflater, parent -> ItemEmptyStateBinding.inflate(inflater, parent, false) },
) {

	if (listener != null) {
		binding.buttonRetry.setOnClickListener { listener.onEmptyActionClick() }
	}

	binding.buttonReportSource?.setOnClickListener { v ->
		val fa = v.context.findFragmentActivity() ?: return@setOnClickListener
		ReportIssueBottomSheet.captureAndShow(
			activity = fa,
			context = IssueReportContext(
				category = IssueCategory.BROKEN_SOURCE,
				panelName = item.panelName ?: fa.title?.toString()?.takeIf { it.isNotBlank() } ?: "YoMiTsu",
				sourceName = item.sourceName,
				sourceId = item.sourceId ?: item.sourceName,
				sourceBaseUrl = item.sourceBaseUrl,
				errorMessage = "Empty results returned on a valid source query.",
			),
		)
	}

	bind {
		if (item.icon == 0) {
			binding.icon.isVisible = false
			binding.icon.disposeImage()
		} else {
			binding.icon.isVisible = true
			binding.icon.setImageAsync(item.icon)
		}
		binding.textPrimary.setText(item.textPrimary)
		binding.textSecondary.setTextAndVisible(item.textSecondary)
		if (listener != null) {
			binding.buttonRetry.setTextAndVisible(item.actionStringRes)
		}
		binding.buttonReportSource?.isVisible = item.showReportSource
	}
}
