package io.github.yomitsuapp.yomitsu.core.reporter

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.PixelCopy
import androidx.core.content.edit
import androidx.core.graphics.scale
import io.github.yomitsuapp.yomitsu.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/**
 * End-to-end in-app GitHub Issue Reporter supporting:
 * - Automatic screenshot capture (`PixelCopy` on API 26+ with `Canvas` fallback)
 * - Automatic redaction of sensitive headers, cookies, and tokens
 * - Smart repository routing (`Broken Source / Parser` -> `YoMitsuApp/yomitsu-parsers`, else `YoMitsuApp/YoMiTsu`)
 * - Screenshot upload to an isolated `issue-screenshots` branch via GitHub Contents API
 * - Duplicate open-issue detection (posts a `+1` diagnostic comment instead of spam)
 * - Graceful pre-filled browser fallback when no GitHub token is configured or offline
 */
object GitHubIssueReporter {

	private const val ORG = "YoMitsuApp"
	private const val SCREENSHOT_BRANCH = "issue-screenshots"
	private const val PREFS_NAME = "yomitsu_github_reporter"
	private const val KEY_TOKEN = "github_token"
	private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

	private val http by lazy {
		OkHttpClient.Builder()
			.connectTimeout(12, TimeUnit.SECONDS)
			.readTimeout(20, TimeUnit.SECONDS)
			.writeTimeout(25, TimeUnit.SECONDS)
			.build()
	}

	private val SECRET_REGEXES = listOf(
		Regex("""(?i)(authorization\s*:\s*)(?:bearer|token|basic)\s+[^\s,;]+"""),
		Regex("""(?i)(cookie\s*:\s*)[^\r\n]+"""),
		Regex("""(?i)(token|api[_-]?key|password|secret)=([^&\s]+)"""),
		Regex("""\b(?:ghp|gho|ghu|ghs|ghr)_[A-Za-z0-9]{20,}\b"""),
		Regex("""\bgithub_pat_[A-Za-z0-9_]{20,}\b"""),
	)

	fun maskSensitive(raw: String?): String {
		if (raw.isNullOrBlank()) return ""
		var out = raw
		out = SECRET_REGEXES[0].replace(out, "$1[REDACTED]")
		out = SECRET_REGEXES[1].replace(out, "$1[REDACTED]")
		out = SECRET_REGEXES[2].replace(out, "$1=[REDACTED]")
		out = SECRET_REGEXES[3].replace(out, "[REDACTED_TOKEN]")
		out = SECRET_REGEXES[4].replace(out, "[REDACTED_TOKEN]")
		return out
	}

	fun getStoredToken(context: Context): String {
		val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
		val saved = prefs.getString(KEY_TOKEN, null)?.trim().orEmpty()
		if (saved.isNotEmpty()) return saved
		return BuildConfig.GITHUB_ISSUE_TOKEN.trim()
	}

	fun saveUserToken(context: Context, token: String?) {
		val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
		prefs.edit {
			if (token.isNullOrBlank()) remove(KEY_TOKEN) else putString(KEY_TOKEN, token.trim())
		}
	}

	fun hasAuthToken(context: Context): Boolean = getStoredToken(context).isNotEmpty()

	suspend fun captureActiveWindow(activity: Activity): Bitmap? {
		val window = activity.window ?: return null
		val decor = window.decorView
		if (decor.width <= 0 || decor.height <= 0) return null

		val rawBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
			withTimeoutOrNull(1500L) {
				suspendCancellableCoroutine { cont ->
					val dest = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
					try {
						PixelCopy.request(
							window,
							dest,
							{ result ->
								if (cont.isActive) {
									if (result == PixelCopy.SUCCESS) cont.resume(dest) else {
										dest.recycle()
										cont.resume(null)
									}
								}
							},
							Handler(Looper.getMainLooper()),
						)
					} catch (_: Throwable) {
						dest.recycle()
						if (cont.isActive) cont.resume(null)
					}
				}
			}
		} else {
			null
		} ?: runCatching {
			val fallback = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
			val canvas = Canvas(fallback)
			decor.draw(canvas)
			fallback
		}.getOrNull()

		return rawBitmap?.let(::downscaleForReport)
	}

	fun downscaleForReport(src: Bitmap, maxWidth: Int = 720): Bitmap {
		if (src.width <= maxWidth) return src
		val ratio = maxWidth.toFloat() / src.width.toFloat()
		val targetH = (src.height * ratio).roundToInt().coerceAtLeast(1)
		return src.scale(maxWidth, targetH, filter = true)
	}

	fun buildTitle(context: IssueReportContext): String = when (context.category) {
		IssueCategory.BROKEN_SOURCE -> {
			val src = context.sourceName?.takeIf { it.isNotBlank() } ?: context.panelName
			val detail = context.httpStatus?.let { "HTTP $it" }
				?: context.errorMessage?.lineSequence()?.firstOrNull()?.take(48)
				?: "Failed to load"
			"[Broken Source] $src — $detail"
		}
		else -> {
			val prefix = "[${context.category.label}]"
			val summary = context.errorMessage?.lineSequence()?.firstOrNull()?.take(54)
				?: context.seriesTitle?.take(48)
				?: context.panelName
			"$prefix $summary"
		}
	}

	fun buildMarkdownBody(
		reportContext: IssueReportContext,
		userDescription: String,
		screenshotUrl: String? = null,
		screenshotUrls: List<String> = emptyList(),
	): String = buildString {
		val allShots = buildList {
			if (!screenshotUrl.isNullOrBlank()) add(screenshotUrl)
			screenshotUrls.filter { it.isNotBlank() && it != screenshotUrl }.forEach(::add)
		}
		appendLine("### Summary")
		appendLine(maskSensitive(userDescription.trim().ifBlank { "No additional details provided." }))
		appendLine()
		if (allShots.isNotEmpty()) {
			appendLine(if (allShots.size == 1) "### Screenshot" else "### Screenshots")
			allShots.forEachIndexed { idx, shotUrl ->
				appendLine("![App Screenshot ${idx + 1}]($shotUrl)")
			}
			appendLine()
		}
		appendLine("### Diagnostics")
		appendLine("- **App Version:** `v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})`")
		appendLine("- **Device:** `${Build.MANUFACTURER} ${Build.MODEL}` (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
		appendLine("- **Category:** `${reportContext.category.label}`")
		appendLine("- **Panel:** `${reportContext.panelName}`")
		reportContext.sourceName?.takeIf { it.isNotBlank() }?.let { appendLine("- **Source:** `$it`" + (reportContext.sourceId?.let { id -> " (`$id`)" } ?: "")) }
		reportContext.sourceBaseUrl?.takeIf { it.isNotBlank() }?.let { appendLine("- **Base URL:** ${maskSensitive(it)}") }
		reportContext.seriesTitle?.takeIf { it.isNotBlank() }?.let { appendLine("- **Series:** `$it`") }
		reportContext.seriesUrl?.takeIf { it.isNotBlank() }?.let { appendLine("- **Series URL:** ${maskSensitive(it)}") }
		reportContext.chapterOrEpisode?.takeIf { it.isNotBlank() }?.let { appendLine("- **Chapter / Episode:** `$it`") }
		reportContext.serverName?.takeIf { it.isNotBlank() }?.let { appendLine("- **Server:** `$it`") }
		reportContext.httpStatus?.let { appendLine("- **HTTP Status:** `$it`") }
		appendLine("- **Signature:** `${reportContext.computedSignature()}`")
		reportContext.errorMessage?.takeIf { it.isNotBlank() }?.let {
			appendLine()
			appendLine("### Error Log")
			appendLine("```text")
			appendLine(maskSensitive(it).take(1600))
			appendLine("```")
		}
	}

	fun buildFallbackNewIssueUrl(reportContext: IssueReportContext, userDescription: String): String {
		val repo = reportContext.category.targetRepo
		val title = URLEncoder.encode(buildTitle(reportContext), "UTF-8")
		val body = URLEncoder.encode(buildMarkdownBody(reportContext, userDescription).take(5500), "UTF-8")
		return "https://github.com/$ORG/$repo/issues/new?title=$title&body=$body"
	}

	suspend fun submitReport(
		context: Context,
		reportContext: IssueReportContext,
		userDescription: String,
		screenshot: Bitmap?,
	): IssueSubmitResult = submitReport(
		context = context,
		reportContext = reportContext,
		userDescription = userDescription,
		screenshots = listOfNotNull(screenshot),
	)

	suspend fun submitReport(
		context: Context,
		reportContext: IssueReportContext,
		userDescription: String,
		screenshots: List<Bitmap>,
	): IssueSubmitResult = withContext(Dispatchers.IO) {
		val repo = reportContext.category.targetRepo
		val token = getStoredToken(context)
		if (token.isEmpty()) {
			return@withContext IssueSubmitResult.OpenedBrowserFallback(
				newIssueUrl = buildFallbackNewIssueUrl(reportContext, userDescription),
				repoName = "$ORG/$repo",
				reason = "No GitHub token configured — opening pre-filled GitHub issue form.",
			)
		}

		// 1. Optional screenshot uploads to isolated `issue-screenshots` branch
		val screenshotUrls = screenshots.take(4).mapNotNull { bmp ->
			runCatching { uploadScreenshot(repo, token, bmp) }.getOrNull()
		}

		// 2. Duplicate protection: comment `+1` on matching open issue instead of creating spam
		val sig = reportContext.computedSignature()
		val existing = runCatching { findMatchingOpenIssue(repo, token, reportContext, sig) }.getOrNull()
		if (existing != null) {
			val commentBody = buildString {
				appendLine("**+1 Reproduction Report** (`v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})` • `${Build.MODEL}`)")
				appendLine()
				append(buildMarkdownBody(reportContext, userDescription, screenshotUrls = screenshotUrls))
			}
			val posted = runCatching { postIssueComment(repo, token, existing.first, commentBody) }.getOrDefault(false)
			if (posted) {
				return@withContext IssueSubmitResult.CommentedExisting(
					issueNumber = existing.first,
					htmlUrl = existing.second,
					repoName = "$ORG/$repo",
					screenshotUploaded = screenshotUrls.isNotEmpty(),
				)
			}
		}

		// 3. Create new issue on target repo
		val payload = JSONObject().apply {
			put("title", buildTitle(reportContext))
			put("body", buildMarkdownBody(reportContext, userDescription, screenshotUrls = screenshotUrls))
			val labels = JSONArray()
			reportContext.category.defaultLabels.forEach { labels.put(it) }
			put("labels", labels)
		}
		val req = Request.Builder()
			.url("https://api.github.com/repos/$ORG/$repo/issues")
			.header("Authorization", "Bearer $token")
			.header("Accept", "application/vnd.github+json")
			.header("User-Agent", "YoMiTsu/${BuildConfig.VERSION_NAME}")
			.post(payload.toString().toRequestBody(JSON_MEDIA))
			.build()

		runCatching {
			http.newCall(req).execute().use { resp ->
				val text = resp.body?.string().orEmpty()
				if (!resp.isSuccessful) {
					if (resp.code == 401 || resp.code == 403) {
						return@withContext IssueSubmitResult.OpenedBrowserFallback(
							newIssueUrl = buildFallbackNewIssueUrl(reportContext, userDescription),
							repoName = "$ORG/$repo",
							reason = "GitHub API returned HTTP ${resp.code}; opening pre-filled issue form instead.",
						)
					}
					return@withContext IssueSubmitResult.Failed("GitHub API error HTTP ${resp.code}: ${text.take(180)}")
				}
				val obj = JSONObject(text)
				val issueNum = obj.optInt("number", 0)
				val htmlUrl = obj.optString("html_url", "https://github.com/$ORG/$repo/issues")
				if (reportContext.category == IssueCategory.BROKEN_SOURCE) {
					runCatching {
						io.github.yomitsuapp.yomitsu.core.telemetry.TelegramTelemetryNotifier.sendBrokenSourceAlert(
							sourceName = reportContext.sourceName,
							panelName = reportContext.panelName,
							errorSummary = reportContext.errorMessage ?: userDescription,
							issueUrl = htmlUrl,
						)
					}
				}
				IssueSubmitResult.Created(
					issueNumber = issueNum,
					htmlUrl = htmlUrl,
					repoName = "$ORG/$repo",
					screenshotUploaded = screenshotUrls.isNotEmpty(),
				)
			}
		}.getOrElse { err ->
			IssueSubmitResult.OpenedBrowserFallback(
				newIssueUrl = buildFallbackNewIssueUrl(reportContext, userDescription),
				repoName = "$ORG/$repo",
				reason = err.localizedMessage ?: "Network unavailable — opening pre-filled form.",
			)
		}
	}

	private fun ensureScreenshotBranch(repo: String, token: String): Boolean {
		val checkReq = Request.Builder()
			.url("https://api.github.com/repos/$ORG/$repo/git/ref/heads/$SCREENSHOT_BRANCH")
			.header("Authorization", "Bearer $token")
			.header("Accept", "application/vnd.github+json")
			.header("User-Agent", "YoMiTsu/${BuildConfig.VERSION_NAME}")
			.get()
			.build()
		val exists = http.newCall(checkReq).execute().use { it.isSuccessful }
		if (exists) return true

		val repoReq = Request.Builder()
			.url("https://api.github.com/repos/$ORG/$repo")
			.header("Authorization", "Bearer $token")
			.header("Accept", "application/vnd.github+json")
			.header("User-Agent", "YoMiTsu/${BuildConfig.VERSION_NAME}")
			.get()
			.build()
		val defaultBranch = http.newCall(repoReq).execute().use { resp ->
			if (!resp.isSuccessful) return false
			JSONObject(resp.body?.string().orEmpty()).optString("default_branch", "main")
		}
		val headReq = Request.Builder()
			.url("https://api.github.com/repos/$ORG/$repo/git/ref/heads/$defaultBranch")
			.header("Authorization", "Bearer $token")
			.header("Accept", "application/vnd.github+json")
			.header("User-Agent", "YoMiTsu/${BuildConfig.VERSION_NAME}")
			.get()
			.build()
		val sha = http.newCall(headReq).execute().use { resp ->
			if (!resp.isSuccessful) return false
			JSONObject(resp.body?.string().orEmpty()).optJSONObject("object")?.optString("sha")
		} ?: return false

		val createPayload = JSONObject().apply {
			put("ref", "refs/heads/$SCREENSHOT_BRANCH")
			put("sha", sha)
		}
		val createReq = Request.Builder()
			.url("https://api.github.com/repos/$ORG/$repo/git/refs")
			.header("Authorization", "Bearer $token")
			.header("Accept", "application/vnd.github+json")
			.header("User-Agent", "YoMiTsu/${BuildConfig.VERSION_NAME}")
			.post(createPayload.toString().toRequestBody(JSON_MEDIA))
			.build()
		return http.newCall(createReq).execute().use { it.isSuccessful || it.code == 422 }
	}

	private fun uploadScreenshot(repo: String, token: String, bitmap: Bitmap): String? {
		if (!ensureScreenshotBranch(repo, token)) return null
		val baos = ByteArrayOutputStream()
		bitmap.compress(Bitmap.CompressFormat.JPEG, 76, baos)
		val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
		val path = "screenshots/${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(6)}.jpg"
		val payload = JSONObject().apply {
			put("message", "chore(reporter): attach issue screenshot")
			put("content", encoded)
			put("branch", SCREENSHOT_BRANCH)
		}
		val req = Request.Builder()
			.url("https://api.github.com/repos/$ORG/$repo/contents/$path")
			.header("Authorization", "Bearer $token")
			.header("Accept", "application/vnd.github+json")
			.header("User-Agent", "YoMiTsu/${BuildConfig.VERSION_NAME}")
			.put(payload.toString().toRequestBody(JSON_MEDIA))
			.build()
		return http.newCall(req).execute().use { resp ->
			if (!resp.isSuccessful) null
			else "https://raw.githubusercontent.com/$ORG/$repo/$SCREENSHOT_BRANCH/$path"
		}
	}

	private fun findMatchingOpenIssue(
		repo: String,
		token: String,
		reportContext: IssueReportContext,
		sig: String,
	): Pair<Int, String>? {
		if (sig.isBlank() || sig.length < 4) return null
		val req = Request.Builder()
			.url("https://api.github.com/repos/$ORG/$repo/issues?state=open&per_page=40")
			.header("Authorization", "Bearer $token")
			.header("Accept", "application/vnd.github+json")
			.header("User-Agent", "YoMiTsu/${BuildConfig.VERSION_NAME}")
			.get()
			.build()
		return http.newCall(req).execute().use { resp ->
			if (!resp.isSuccessful) return null
			val arr = JSONArray(resp.body?.string().orEmpty())
			val srcNeedle = reportContext.sourceId?.takeIf { it.isNotBlank() }?.lowercase()
				?: reportContext.sourceName?.takeIf { it.isNotBlank() }?.lowercase()
			for (i in 0 until arr.length()) {
				val o = arr.optJSONObject(i) ?: continue
				if (o.has("pull_request")) continue
				val title = o.optString("title").lowercase()
				val body = o.optString("body").lowercase()
				val sigMatch = body.contains("`$sig`".lowercase())
				val srcMatch = reportContext.category == IssueCategory.BROKEN_SOURCE &&
					!srcNeedle.isNullOrBlank() && title.contains(srcNeedle)
				if (sigMatch || srcMatch) {
					return o.optInt("number") to o.optString("html_url")
				}
			}
			null
		}
	}

	private fun postIssueComment(repo: String, token: String, issueNumber: Int, body: String): Boolean {
		val payload = JSONObject().put("body", body)
		val req = Request.Builder()
			.url("https://api.github.com/repos/$ORG/$repo/issues/$issueNumber/comments")
			.header("Authorization", "Bearer $token")
			.header("Accept", "application/vnd.github+json")
			.header("User-Agent", "YoMiTsu/${BuildConfig.VERSION_NAME}")
			.post(payload.toString().toRequestBody(JSON_MEDIA))
			.build()
		return http.newCall(req).execute().use { it.isSuccessful }
	}
}
