package io.github.yomitsuapp.yomitsu.list.ui.adapter

import com.hannesdorfmann.adapterdelegates4.dsl.adapterDelegateViewBinding
import io.github.yomitsuapp.yomitsu.core.reporter.IssueCategory
import io.github.yomitsuapp.yomitsu.core.reporter.IssueReportContext
import io.github.yomitsuapp.yomitsu.core.reporter.ReportIssueBottomSheet
import io.github.yomitsuapp.yomitsu.core.reporter.findFragmentActivity
import io.github.yomitsuapp.yomitsu.core.util.ext.getDisplayMessage
import io.github.yomitsuapp.yomitsu.databinding.ItemErrorFooterBinding
import io.github.yomitsuapp.yomitsu.list.ui.model.ErrorFooter
import io.github.yomitsuapp.yomitsu.list.ui.model.ListModel

fun errorFooterAD(
	listener: ListStateHolderListener?,
) = adapterDelegateViewBinding<ErrorFooter, ListModel, ItemErrorFooterBinding>(
	{ inflater, parent -> ItemErrorFooterBinding.inflate(inflater, parent, false) },
) {

	if (listener != null) {
		binding.root.setOnClickListener {
			listener.onRetryClick(item.exception)
		}
	}

	binding.buttonReportSource.setOnClickListener { v ->
		val fa = v.context.findFragmentActivity() ?: return@setOnClickListener
		val msg = item.exception.message ?: item.exception.getDisplayMessage(v.context.resources).toString()
		val httpCode = Regex("""\b(?:HTTP|code)\s*[:=]?\s*(\d{3})\b""", RegexOption.IGNORE_CASE)
			.find(msg)?.groupValues?.getOrNull(1)?.toIntOrNull()
		val sourceName = runCatching {
			item.exception.javaClass.getMethod("getSource").invoke(item.exception)?.toString()
		}.getOrNull()
		val url = runCatching {
			item.exception.javaClass.getMethod("getUrl").invoke(item.exception)?.toString()
		}.getOrNull()
		ReportIssueBottomSheet.captureAndShow(
			activity = fa,
			context = IssueReportContext(
				category = IssueCategory.BROKEN_SOURCE,
				panelName = fa.title?.toString()?.takeIf { it.isNotBlank() } ?: "YoMiTsu",
				sourceName = sourceName,
				sourceId = sourceName,
				sourceBaseUrl = url,
				httpStatus = httpCode,
				errorMessage = "${item.exception.javaClass.simpleName}: $msg",
			),
		)
	}

	bind {
		binding.textViewTitle.text = item.exception.getDisplayMessage(context.resources)
	}
}
