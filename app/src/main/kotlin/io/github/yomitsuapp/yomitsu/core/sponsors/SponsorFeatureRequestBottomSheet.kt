package io.github.yomitsuapp.yomitsu.core.sponsors

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import io.github.yomitsuapp.yomitsu.BuildConfig
import io.github.yomitsuapp.yomitsu.core.reporter.GitHubIssueReporter
import io.github.yomitsuapp.yomitsu.core.telemetry.TelegramTelemetryNotifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Direct Feature & Source Request bottom sheet for GitHub Sponsors and community members.
 * Applies `sponsor-priority` label when verified, opens pre-filled GitHub issue if no token
 * is configured, and posts a priority notification card to Telegram `# Sponsor Requests`.
 */
class SponsorFeatureRequestBottomSheet : BottomSheetDialogFragment() {

	private var screenshotState = mutableStateOf<Bitmap?>(null)

	private val picker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
		uri ?: return@registerForActivityResult
		runCatching {
			requireContext().contentResolver.openInputStream(uri)?.use { s ->
				BitmapFactory.decodeStream(s)?.let {
					screenshotState.value = GitHubIssueReporter.downscaleForReport(it)
				}
			}
		}
	}

	override fun onCreateView(
		inflater: LayoutInflater,
		container: ViewGroup?,
		savedInstanceState: Bundle?,
	): View {
		val status = SponsorManager.read(requireContext())
		return ComposeView(requireContext()).apply {
			setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
			setContent {
				MaterialTheme {
					SponsorRequestContent(
						sponsorStatus = status,
						attachedImage = screenshotState.value,
						onPickImage = { picker.launch("image/*") },
						onRemoveImage = { screenshotState.value = null },
						onSubmit = { isSourceReq, title, details ->
							submitFeatureRequest(
								context = requireContext(),
								isSourceRequest = isSourceReq,
								title = title,
								details = details,
								status = status,
							)
						},
						onOpenUrl = { url ->
							runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
						},
						onDismiss = { dismissAllowingStateLoss() },
					)
				}
			}
		}
	}

	override fun onStart() {
		super.onStart()
		val sheet = (dialog as? BottomSheetDialog)?.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
		sheet?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
		sheet?.let {
			BottomSheetBehavior.from(it).apply {
				skipCollapsed = true
				state = BottomSheetBehavior.STATE_EXPANDED
			}
		}
	}

	companion object {
		private const val TAG = "SponsorFeatureRequestBottomSheet"

		fun show(activity: FragmentActivity) {
			if (activity.isFinishing || activity.isDestroyed) return
			if (activity.supportFragmentManager.findFragmentByTag(TAG) != null) return
			SponsorFeatureRequestBottomSheet().show(activity.supportFragmentManager, TAG)
		}

		private suspend fun submitFeatureRequest(
			context: android.content.Context,
			isSourceRequest: Boolean,
			title: String,
			details: String,
			status: SponsorStatus,
		): Pair<String, String?> = withContext(Dispatchers.IO) {
			val repo = if (isSourceRequest) "yomitsu-parsers" else "YoMiTsu"
			val prefix = if (isSourceRequest) "[Source Request]" else "[Feature Request]"
			val cleanTitle = "$prefix ${title.trim()}"
			val body = buildString {
				if (status.isVerified) {
					appendLine("> **Verified GitHub Sponsor** (`@${status.githubUsername}` • ${status.tierLabel})")
					appendLine()
				}
				appendLine("### Request Details")
				appendLine(GitHubIssueReporter.maskSensitive(details.trim()))
				appendLine()
				appendLine("### Environment")
				appendLine("- **App Version:** `v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})`")
				appendLine("- **Device:** `${Build.MANUFACTURER} ${Build.MODEL}` (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
			}

			val token = GitHubIssueReporter.getStoredToken(context)
			var issueUrl: String? = null
			var resultMsg: String

			if (token.isNotBlank()) {
				val labels = JSONArray().apply {
					put(if (isSourceRequest) "source-request" else "enhancement")
					if (status.isVerified) put("sponsor-priority")
				}
				val payload = JSONObject()
					.put("title", cleanTitle)
					.put("body", body)
					.put("labels", labels)
					.toString()
				val client = OkHttpClient.Builder().connectTimeout(12, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
				val req = Request.Builder()
					.url("https://api.github.com/repos/YoMitsuApp/$repo/issues")
					.header("Authorization", "Bearer $token")
					.header("Accept", "application/vnd.github+json")
					.header("User-Agent", "YoMiTsu/${BuildConfig.VERSION_NAME}")
					.post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
					.build()
				val resp = runCatching { client.newCall(req).execute() }.getOrNull()
				if (resp != null && resp.isSuccessful) {
					val obj = JSONObject(resp.body?.string().orEmpty())
					issueUrl = obj.optString("html_url")
					resultMsg = "Submitted Issue #${obj.optInt("number")} to YoMitsuApp/$repo!"
					resp.close()
				} else {
					resp?.close()
					issueUrl = buildNewIssueUrl(repo, cleanTitle, body, status.isVerified, isSourceRequest)
					resultMsg = "Opened pre-filled GitHub request form in browser."
				}
			} else {
				issueUrl = buildNewIssueUrl(repo, cleanTitle, body, status.isVerified, isSourceRequest)
				resultMsg = "Opened pre-filled GitHub request form in browser."
			}

			// Always notify dedicated Telegram `# Sponsor Requests` topic
			TelegramTelemetryNotifier.sendSponsorRequest(
				title = cleanTitle,
				targetRepo = repo,
				isSponsor = status.isVerified,
				username = status.githubUsername,
				description = details,
				issueUrl = issueUrl,
			)
			resultMsg to issueUrl
		}

		private fun buildNewIssueUrl(repo: String, title: String, body: String, isSponsor: Boolean, isSource: Boolean): String {
			val encTitle = URLEncoder.encode(title, "UTF-8")
			val encBody = URLEncoder.encode(body.take(4500), "UTF-8")
			val labels = buildList {
				add(if (isSource) "source-request" else "enhancement")
				if (isSponsor) add("sponsor-priority")
			}.joinToString(",")
			return "https://github.com/YoMitsuApp/$repo/issues/new?title=$encTitle&body=$encBody&labels=$labels"
		}
	}
}

@Composable
private fun SponsorRequestContent(
	sponsorStatus: SponsorStatus,
	attachedImage: Bitmap?,
	onPickImage: () -> Unit,
	onRemoveImage: () -> Unit,
	onSubmit: suspend (Boolean, String, String) -> Pair<String, String?>,
	onOpenUrl: (String) -> Unit,
	onDismiss: () -> Unit,
) {
	val scope = rememberCoroutineScope()
	var isSourceRequest by remember { mutableStateOf(false) }
	var title by remember { mutableStateOf("") }
	var details by remember { mutableStateOf("") }
	var submitting by remember { mutableStateOf(false) }
	var feedback by remember { mutableStateOf<Pair<String, String?>?>(null) }

	val purple = Color(0xFF8B5CF6)
	val violet = Color(0xFFC084FC)
	val gold = Color(0xFFF5C542)

	Column(
		modifier = Modifier
			.fillMaxWidth()
			.clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
			.background(Color(0xFF0D0A1A))
			.border(1.dp, violet.copy(alpha = 0.5f), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
			.navigationBarsPadding()
			.verticalScroll(rememberScrollState())
			.padding(18.dp),
		verticalArrangement = Arrangement.spacedBy(12.dp),
	) {
		Box(
			modifier = Modifier
				.align(Alignment.CenterHorizontally)
				.width(42.dp)
				.height(4.dp)
				.clip(CircleShape)
				.background(Color.White.copy(alpha = 0.25f)),
		)
		Row(verticalAlignment = Alignment.CenterVertically) {
			Column(modifier = Modifier.weight(1f)) {
				Text("Feature & Source Request", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
				Text(
					text = if (sponsorStatus.isVerified) "💜 Verified Sponsor Priority (@${sponsorStatus.githubUsername})" else "Sent to GitHub + #sponsor-requests",
					color = if (sponsorStatus.isVerified) gold else violet,
					fontSize = 11.5.sp,
					fontWeight = FontWeight.SemiBold,
				)
			}
			Text(
				text = "✕",
				color = Color(0xFFC4B9D6),
				fontSize = 18.sp,
				modifier = Modifier.clip(CircleShape).clickable(onClick = onDismiss).padding(8.dp),
			)
		}

		val fb = feedback
		if (fb != null) {
			Column(
				modifier = Modifier
					.fillMaxWidth()
					.clip(RoundedCornerShape(16.dp))
					.background(Color(0xFF171329))
					.border(1.dp, violet.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
					.padding(14.dp),
				verticalArrangement = Arrangement.spacedBy(8.dp),
			) {
				Text(fb.first, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
				fb.second?.let { url ->
					Button(onClick = { onOpenUrl(url) }, colors = ButtonDefaults.buttonColors(containerColor = purple), modifier = Modifier.fillMaxWidth()) {
						Text("Open on GitHub", fontWeight = FontWeight.Bold)
					}
				}
				OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
					Text("Done", color = violet)
				}
			}
			return@Column
		}

		Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
			listOf(false to "Feature Request", true to "Source / Parser").forEach { (srcFlag, label) ->
				val active = isSourceRequest == srcFlag
				Box(
					modifier = Modifier
						.weight(1f)
						.clip(RoundedCornerShape(12.dp))
						.background(if (active) purple else Color(0xFF1A162D))
						.border(1.dp, if (active) violet else Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
						.clickable { isSourceRequest = srcFlag }
						.padding(vertical = 10.dp),
					contentAlignment = Alignment.Center,
				) {
					Text(label, color = Color.White, fontSize = 12.5.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
				}
			}
		}

		OutlinedTextField(
			value = title,
			onValueChange = { title = it },
			singleLine = true,
			placeholder = { Text(if (isSourceRequest) "Source name & website URL..." else "Feature title...", color = Color(0xFF8C84A2), fontSize = 12.5.sp) },
			colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = violet, unfocusedBorderColor = Color.White.copy(alpha = 0.2f), focusedTextColor = Color.White, unfocusedTextColor = Color.White),
			modifier = Modifier.fillMaxWidth(),
		)

		OutlinedTextField(
			value = details,
			onValueChange = { details = it },
			minLines = 3,
			maxLines = 6,
			placeholder = { Text("Describe the feature or source behavior...", color = Color(0xFF8C84A2), fontSize = 12.5.sp) },
			colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = violet, unfocusedBorderColor = Color.White.copy(alpha = 0.2f), focusedTextColor = Color.White, unfocusedTextColor = Color.White),
			modifier = Modifier.fillMaxWidth(),
		)

		if (attachedImage != null) {
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
				Image(bitmap = attachedImage.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)))
				Text("Screenshot attached", color = Color(0xFFE0D9F2), fontSize = 12.sp, modifier = Modifier.weight(1f))
				Text("Remove", color = Color(0xFFFF8A80), fontSize = 12.sp, modifier = Modifier.clickable(onClick = onRemoveImage))
			}
		} else {
			OutlinedButton(onClick = onPickImage, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
				Text("Attach Optional Screenshot", color = violet, fontWeight = FontWeight.SemiBold)
			}
		}

		Button(
			enabled = !submitting && title.isNotBlank() && details.isNotBlank(),
			onClick = {
				submitting = true
				scope.launch {
					val res = onSubmit(isSourceRequest, title, details)
					submitting = false
					feedback = res
					res.second?.let { url ->
						if (res.first.startsWith("Opened")) onOpenUrl(url)
					}
				}
			},
			colors = ButtonDefaults.buttonColors(containerColor = purple, contentColor = Color.White),
			shape = RoundedCornerShape(14.dp),
			modifier = Modifier.fillMaxWidth().height(48.dp),
		) {
			if (submitting) {
				CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
				Spacer(Modifier.width(8.dp))
				Text("Sending Request…", fontWeight = FontWeight.Bold)
			} else {
				Text(if (sponsorStatus.isVerified) "Send Priority Request" else "Submit Request", fontWeight = FontWeight.ExtraBold)
			}
		}
	}
}
