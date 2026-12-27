package io.github.yomitsuapp.yomitsu.list.ui.adapter

import io.github.yomitsuapp.yomitsu.core.reporter.findFragmentActivity
import android.view.View
import androidx.core.view.isVisible
import com.hannesdorfmann.adapterdelegates4.dsl.adapterDelegateViewBinding
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.reporter.IssueCategory
import io.github.yomitsuapp.yomitsu.core.reporter.IssueReportContext
import io.github.yomitsuapp.yomitsu.core.reporter.ReportIssueBottomSheet
import io.github.yomitsuapp.yomitsu.core.util.ext.getDisplayMessage
import io.github.yomitsuapp.yomitsu.core.util.ext.setTextAndVisible
import io.github.yomitsuapp.yomitsu.databinding.ItemErrorStateBinding
import io.github.yomitsuapp.yomitsu.list.ui.model.ErrorState
import io.github.yomitsuapp.yomitsu.list.ui.model.ListModel

fun errorStateListAD(
	listener: ListStateHolderListener?,
) = adapterDelegateViewBinding<ErrorState, ListModel, ItemErrorStateBinding>(
	{ inflater, parent -> ItemErrorStateBinding.inflate(inflater, parent, false) },
) {

	if (listener != null) {
		val onClickListener = View.OnClickListener { v ->
			when (v.id) {
				R.id.button_retry -> listener.onRetryClick(item.exception)
				R.id.button_secondary -> listener.onSecondaryErrorActionClick(item.exception)
			}
		}

		binding.buttonRetry.setOnClickListener(onClickListener)
		binding.buttonSecondary.setOnClickListener(onClickListener)
	}

	binding.buttonReportSource.setOnClickListener { v ->
		val activity = v.context.findFragmentActivity() ?: return@setOnClickListener
		val msg = item.exception.message ?: item.exception.getDisplayMessage(v.context.resources).toString()
		val httpCode = Regex("""\b(?:HTTP|code)\s*[:=]?\s*(\d{3})\b""", RegexOption.IGNORE_CASE)
			.find(msg)?.groupValues?.getOrNull(1)?.toIntOrNull()
		val sourceName = runCatching {
			val srcField = item.exception.javaClass.getMethod("getSource").invoke(item.exception)
			srcField?.toString()
		}.getOrNull()
		val url = runCatching {
			item.exception.javaClass.getMethod("getUrl").invoke(item.exception)?.toString()
		}.getOrNull()
		ReportIssueBottomSheet.captureAndShow(
			activity = activity,
			context = IssueReportContext(
				category = IssueCategory.BROKEN_SOURCE,
				panelName = activity.title?.toString()?.takeIf { it.isNotBlank() } ?: "YoMiTsu",
				sourceName = sourceName,
				sourceId = sourceName,
				sourceBaseUrl = url,
				httpStatus = httpCode,
				errorMessage = "${item.exception.javaClass.simpleName}: $msg",
			),
		)
	}

	bind {
		with(binding.textViewError) {
			text = item.exception.getDisplayMessage(context.resources)
			setCompoundDrawablesWithIntrinsicBounds(0, item.icon, 0, 0)
		}
		with(binding.buttonRetry) {
			isVisible = item.canRetry && listener != null
			setText(item.buttonText)
		}
		binding.buttonSecondary.setTextAndVisible(item.secondaryButtonText)
		binding.buttonReportSource.isVisible = true
	}
}
