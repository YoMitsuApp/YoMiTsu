package io.github.yomitsuapp.yomitsu.core.reporter

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

enum class IssueCategory(
	val label: String,
	val targetRepo: String,
	val defaultLabels: List<String>,
) {
	BROKEN_SOURCE(
		label = "Broken Source / Parser",
		targetRepo = "yomitsu-parsers",
		defaultLabels = listOf("broken-source", "auto-reported"),
	),
	APP_BUG(
		label = "App Bug / Crash",
		targetRepo = "YoMiTsu",
		defaultLabels = listOf("bug", "auto-reported"),
	),
	VIDEO_PLAYER(
		label = "Video Player / Streaming",
		targetRepo = "YoMiTsu",
		defaultLabels = listOf("video-player", "auto-reported"),
	),
	TRACKER_SYNC(
		label = "Tracker Sync",
		targetRepo = "YoMiTsu",
		defaultLabels = listOf("tracker", "auto-reported"),
	),
	FEATURE_REQUEST(
		label = "Feature Request",
		targetRepo = "YoMiTsu",
		defaultLabels = listOf("enhancement"),
	),
}

@Parcelize
data class IssueReportContext(
	val category: IssueCategory = IssueCategory.APP_BUG,
	val panelName: String = "YoMiTsu Main Panel",
	val sourceName: String? = null,
	val sourceId: String? = null,
	val sourceBaseUrl: String? = null,
	val seriesTitle: String? = null,
	val seriesUrl: String? = null,
	val chapterOrEpisode: String? = null,
	val serverName: String? = null,
	val httpStatus: Int? = null,
	val errorMessage: String? = null,
	val errorSignature: String = "",
) : Parcelable {

	fun computedSignature(): String {
		if (errorSignature.isNotBlank()) return errorSignature
		val parts = listOfNotNull(
			sourceId?.lowercase()?.takeIf { it.isNotBlank() } ?: sourceName?.lowercase()?.takeIf { it.isNotBlank() },
			httpStatus?.let { "http$it" },
			errorMessage?.lineSequence()?.firstOrNull()?.take(48)?.lowercase()?.replace(Regex("[^a-z0-9]+"), "-")?.trim('-'),
		)
		return parts.joinToString("|").ifBlank { category.name.lowercase() }
	}
}

sealed class IssueSubmitResult {
	data class Created(
		val issueNumber: Int,
		val htmlUrl: String,
		val repoName: String,
		val screenshotUploaded: Boolean,
	) : IssueSubmitResult()

	data class CommentedExisting(
		val issueNumber: Int,
		val htmlUrl: String,
		val repoName: String,
		val screenshotUploaded: Boolean,
	) : IssueSubmitResult()

	data class OpenedBrowserFallback(
		val newIssueUrl: String,
		val repoName: String,
		val reason: String,
	) : IssueSubmitResult()

	data class Failed(val message: String) : IssueSubmitResult()
}
