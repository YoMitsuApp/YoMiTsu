package io.github.yomitsuapp.yomitsu.core.reporter

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.core.content.IntentCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import io.github.yomitsuapp.yomitsu.BuildConfig
import kotlinx.coroutines.launch

/** Unwraps `ContextThemeWrapper` / nested `ContextWrapper` chains safely to reach the host [FragmentActivity]. */
fun Context.findFragmentActivity(): FragmentActivity? {
	var cur: Context? = this
	while (cur is ContextWrapper) {
		if (cur is FragmentActivity) return cur
		cur = cur.baseContext
	}
	return null
}

class ReportIssueBottomSheet : BottomSheetDialogFragment() {

	private val attachedBitmaps = mutableStateListOf<Bitmap>()

	private val galleryPicker = registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris: List<Uri> ->
		if (uris.isEmpty()) return@registerForActivityResult
		val resolver = requireContext().contentResolver
		uris.take(4).forEach { uri ->
			runCatching {
				resolver.openInputStream(uri)?.use { stream ->
					val bmp = BitmapFactory.decodeStream(stream)
					if (bmp != null && attachedBitmaps.size < 4) {
						attachedBitmaps.add(GitHubIssueReporter.downscaleForReport(bmp))
					}
				}
			}
		}
	}

	override fun onCreateView(
		inflater: LayoutInflater,
		container: ViewGroup?,
		savedInstanceState: Bundle?,
	): View {
		val initialContext = arguments?.let {
			IntentCompat.getParcelableExtra(Intent().putExtras(it), ARG_CONTEXT, IssueReportContext::class.java)
		} ?: IssueReportContext()
		if (attachedBitmaps.isEmpty() && pendingScreenshot != null) {
			attachedBitmaps.add(pendingScreenshot!!)
			pendingScreenshot = null
		}
		return ComposeView(requireContext()).apply {
			setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
			setContent {
				MaterialTheme {
					ReportIssueSheetContent(
						initialContext = initialContext,
						screenshots = attachedBitmaps,
						hasToken = GitHubIssueReporter.hasAuthToken(requireContext()),
						onPickFromGallery = { galleryPicker.launch("image/*") },
						onRemoveScreenshot = { idx ->
							if (idx in attachedBitmaps.indices) attachedBitmaps.removeAt(idx)
						},
						onSaveToken = { token -> GitHubIssueReporter.saveUserToken(requireContext(), token) },
						onSubmit = { ctx, desc, bmps ->
							GitHubIssueReporter.submitReport(requireContext(), ctx, desc, bmps)
						},
						onOpenUrl = { url ->
							runCatching {
								startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
							}
						},
						onDismiss = { dismissAllowingStateLoss() },
					)
				}
			}
		}
	}

	override fun onStart() {
		super.onStart()
		val bottomSheet = (dialog as? BottomSheetDialog)
			?.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
		bottomSheet?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
		bottomSheet?.let {
			BottomSheetBehavior.from(it).apply {
				skipCollapsed = true
				state = BottomSheetBehavior.STATE_EXPANDED
			}
		}
	}

	companion object {
		private const val ARG_CONTEXT = "arg_issue_context"
		private const val TAG = "ReportIssueBottomSheet"

		@Volatile
		private var pendingScreenshot: Bitmap? = null

		/**
		 * Automatically captures the current Activity window before opening the reporter sheet
		 * right over the failing screen (zero navigation away). Safely unwraps [ContextWrapper]
		 * contexts from RecyclerViews and fragments.
		 */
		fun captureAndShow(context: Context, reportContext: IssueReportContext) {
			val fa = context.findFragmentActivity() ?: return
			captureAndShow(fa as Activity, reportContext)
		}

		fun captureAndShow(activity: Activity, context: IssueReportContext) {
			val fa = (activity as? FragmentActivity) ?: activity.findFragmentActivity() ?: return
			if (fa.isFinishing || fa.isDestroyed) return
			fa.lifecycleScope.launch {
				val bmp = runCatching { GitHubIssueReporter.captureActiveWindow(fa) }.getOrNull()
				pendingScreenshot = bmp
				if (fa.isFinishing || fa.isDestroyed) return@launch
				val fm = fa.supportFragmentManager
				if (fm.findFragmentByTag(TAG) != null) return@launch
				runCatching {
					ReportIssueBottomSheet().apply {
						arguments = bundleOf(ARG_CONTEXT to context)
					}.showNow(fm, TAG)
				}.onFailure {
					runCatching {
						ReportIssueBottomSheet().apply {
							arguments = bundleOf(ARG_CONTEXT to context)
						}.show(fm, TAG)
					}
				}
			}
		}
	}
}

@Composable
private fun ReportIssueSheetContent(
	initialContext: IssueReportContext,
	screenshots: List<Bitmap>,
	hasToken: Boolean,
	onPickFromGallery: () -> Unit,
	onRemoveScreenshot: (Int) -> Unit,
	onSaveToken: (String?) -> Unit,
	onSubmit: suspend (IssueReportContext, String, List<Bitmap>) -> IssueSubmitResult,
	onOpenUrl: (String) -> Unit,
	onDismiss: () -> Unit,
) {
	val scope = rememberCoroutineScope()
	var selectedCategory by remember { mutableStateOf(initialContext.category) }
	var description by remember { mutableStateOf("") }
	var includeScreenshots by remember { mutableStateOf(true) }
	var showTokenInput by remember { mutableStateOf(false) }
	var tokenDraft by remember { mutableStateOf("") }
	var tokenSaved by remember { mutableStateOf(hasToken) }
	var submitting by remember { mutableStateOf(false) }
	var submitResult by remember { mutableStateOf<IssueSubmitResult?>(null) }

	val accent = if (selectedCategory == IssueCategory.BROKEN_SOURCE) Color(0xFFF5C542) else Color(0xFF8B5CF6)
	val effectiveContext = initialContext.copy(category = selectedCategory)

	Column(
		modifier = Modifier
			.fillMaxWidth()
			.clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
			.background(Color(0xFF0D0A1A))
			.border(1.dp, accent.copy(alpha = 0.50f), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
			.navigationBarsPadding()
			.verticalScroll(rememberScrollState())
			.padding(18.dp),
		verticalArrangement = Arrangement.spacedBy(12.dp),
	) {
		// Drag handle
		Box(
			modifier = Modifier
				.align(Alignment.CenterHorizontally)
				.width(42.dp)
				.height(4.dp)
				.clip(CircleShape)
				.background(Color.White.copy(alpha = 0.28f)),
		)

		Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
			Column(modifier = Modifier.weight(1f)) {
				Text(
					text = if (selectedCategory == IssueCategory.BROKEN_SOURCE) "Report Broken Source" else "Report Bug / Broken Source",
					color = Color.White,
					fontSize = 18.sp,
					fontWeight = FontWeight.ExtraBold,
				)
				Text(
					text = "Routes to YoMitsuApp/${selectedCategory.targetRepo} • v${BuildConfig.VERSION_NAME}",
					color = accent,
					fontSize = 11.5.sp,
					fontWeight = FontWeight.SemiBold,
				)
			}
			Text(
				text = "✕",
				color = Color(0xFFC4B9D6),
				fontSize = 18.sp,
				modifier = Modifier
					.clip(CircleShape)
					.clickable(onClick = onDismiss)
					.padding(8.dp),
			)
		}

		val res = submitResult
		if (res != null) {
			ResultCard(result = res, accent = accent, onOpenUrl = onOpenUrl, onDismiss = onDismiss)
			return@Column
		}

		// Category selector chips
		Row(
			modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
			horizontalArrangement = Arrangement.spacedBy(6.dp),
		) {
			IssueCategory.entries.forEach { cat ->
				val active = cat == selectedCategory
				Box(
					modifier = Modifier
						.clip(CircleShape)
						.background(if (active) accent else Color(0xFF1A162D))
						.border(1.dp, if (active) accent else Color.White.copy(alpha = 0.14f), CircleShape)
						.clickable { selectedCategory = cat }
						.padding(horizontal = 12.dp, vertical = 7.dp),
				) {
					Text(
						text = cat.label,
						color = if (active) Color(0xFF0A0A10) else Color(0xFFE0D9F0),
						fontSize = 11.5.sp,
						fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
					)
				}
			}
		}

		// Auto-captured Screenshot(s) Preview + Include toggle + Attach / Replace Image picker
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.clip(RoundedCornerShape(16.dp))
				.background(Color(0xFF151226))
				.border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
				.padding(12.dp),
			verticalArrangement = Arrangement.spacedBy(8.dp),
		) {
			Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
				Column(modifier = Modifier.weight(1f)) {
					Text(
						text = "Screenshots (${screenshots.size}/4)",
						color = Color.White,
						fontSize = 13.sp,
						fontWeight = FontWeight.Bold,
					)
					Text(
						text = if (screenshots.isNotEmpty()) "Auto-captured active screen — tokens masked" else "No screenshot attached yet",
						color = Color(0xFFB5AFC8),
						fontSize = 11.sp,
					)
				}
				Switch(
					checked = includeScreenshots && screenshots.isNotEmpty(),
					enabled = screenshots.isNotEmpty(),
					onCheckedChange = { includeScreenshots = it },
					colors = SwitchDefaults.colors(checkedTrackColor = accent, checkedThumbColor = Color(0xFF0A0A10)),
				)
			}
			if (screenshots.isNotEmpty() && includeScreenshots) {
				Row(
					modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
					horizontalArrangement = Arrangement.spacedBy(8.dp),
				) {
					screenshots.forEachIndexed { idx, bmp ->
						Box(
							modifier = Modifier
								.width(120.dp)
								.height(145.dp)
								.clip(RoundedCornerShape(12.dp))
								.background(Color.Black)
								.border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
						) {
							Image(
								bitmap = bmp.asImageBitmap(),
								contentDescription = "Screenshot ${idx + 1}",
								contentScale = ContentScale.Crop,
								modifier = Modifier.matchParentSize(),
							)
							Box(
								modifier = Modifier
									.align(Alignment.TopEnd)
									.padding(4.dp)
									.size(22.dp)
									.clip(CircleShape)
									.background(Color(0xCC0D0A1A))
									.clickable { onRemoveScreenshot(idx) },
								contentAlignment = Alignment.Center,
							) {
								Text("✕", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
							}
						}
					}
				}
			}
			OutlinedButton(
				onClick = onPickFromGallery,
				enabled = screenshots.size < 4,
				shape = RoundedCornerShape(12.dp),
				colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
				modifier = Modifier.fillMaxWidth(),
			) {
				Text(
					text = if (screenshots.isEmpty()) "Attach / Replace Image" else "Attach / Add More Images (${screenshots.size}/4)",
					fontSize = 12.sp,
					fontWeight = FontWeight.Bold,
				)
			}
		}

		// Pre-populated Diagnostics Summary
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.clip(RoundedCornerShape(14.dp))
				.background(Color(0xFF131022))
				.border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
				.padding(10.dp),
			verticalArrangement = Arrangement.spacedBy(3.dp),
		) {
			Text("AUTO-COLLECTED DIAGNOSTICS (Tokens Masked)", color = Color(0xFF9F96B5), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
			Text("Panel: ${effectiveContext.panelName}", color = Color(0xFFE5DFF4), fontSize = 11.5.sp)
			effectiveContext.sourceName?.takeIf { it.isNotBlank() }?.let {
				Text("Source: $it" + (effectiveContext.sourceId?.takeIf { id -> id != it }?.let { id -> " ($id)" } ?: ""), color = Color(0xFFE5DFF4), fontSize = 11.5.sp)
			}
			effectiveContext.sourceBaseUrl?.takeIf { it.isNotBlank() }?.let {
				Text("URL: ${GitHubIssueReporter.maskSensitive(it).take(120)}", color = Color(0xFFC4B9D6), fontSize = 11.sp, maxLines = 1)
			}
			effectiveContext.seriesTitle?.takeIf { it.isNotBlank() }?.let { Text("Series: $it", color = Color(0xFFE5DFF4), fontSize = 11.5.sp) }
			effectiveContext.chapterOrEpisode?.takeIf { it.isNotBlank() }?.let { Text("Chapter/Ep: $it", color = Color(0xFFE5DFF4), fontSize = 11.5.sp) }
			effectiveContext.serverName?.takeIf { it.isNotBlank() }?.let { Text("Server: $it", color = Color(0xFFE5DFF4), fontSize = 11.5.sp) }
			effectiveContext.httpStatus?.let { Text("HTTP Status: $it", color = Color(0xFFFFB74D), fontSize = 11.5.sp) }
			effectiveContext.errorMessage?.takeIf { it.isNotBlank() }?.let {
				Text("Error: ${GitHubIssueReporter.maskSensitive(it).take(160)}", color = Color(0xFFFF8A80), fontSize = 11.sp, maxLines = 3)
			}
		}

		OutlinedTextField(
			value = description,
			onValueChange = { description = it },
			placeholder = { Text("Describe what failed or steps to reproduce...", color = Color(0xFF8C84A2), fontSize = 12.5.sp) },
			minLines = 3,
			maxLines = 5,
			colors = OutlinedTextFieldDefaults.colors(
				focusedBorderColor = accent,
				unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
				focusedTextColor = Color.White,
				unfocusedTextColor = Color.White,
			),
			modifier = Modifier.fillMaxWidth(),
		)

		Row(
			modifier = Modifier.fillMaxWidth(),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.SpaceBetween,
		) {
			Text(
				text = if (tokenSaved) "Direct GitHub API submission enabled" else "Will open pre-filled GitHub Issue form",
				color = Color(0xFFB5AFC8),
				fontSize = 11.sp,
			)
			Text(
				text = if (tokenSaved) "Update Token" else "Add Token",
				color = accent,
				fontSize = 11.sp,
				fontWeight = FontWeight.Bold,
				modifier = Modifier.clickable { showTokenInput = !showTokenInput },
			)
		}
		if (showTokenInput) {
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				OutlinedTextField(
					value = tokenDraft,
					onValueChange = { tokenDraft = it },
					singleLine = true,
					placeholder = { Text("GitHub fine-grained token", fontSize = 11.5.sp, color = Color(0xFF8C84A2)) },
					colors = OutlinedTextFieldDefaults.colors(
						focusedBorderColor = accent,
						unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
						focusedTextColor = Color.White,
						unfocusedTextColor = Color.White,
					),
					modifier = Modifier.weight(1f),
				)
				Button(
					onClick = {
						onSaveToken(tokenDraft.ifBlank { null })
						tokenSaved = tokenDraft.isNotBlank()
						showTokenInput = false
					},
					colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF0A0A10)),
				) {
					Text("Save", fontWeight = FontWeight.Bold)
				}
			}
		}

		Button(
			enabled = !submitting,
			onClick = {
				submitting = true
				scope.launch {
					val res = onSubmit(
						effectiveContext,
						description,
						if (includeScreenshots) screenshots.toList() else emptyList(),
					)
					submitting = false
					submitResult = res
					if (res is IssueSubmitResult.OpenedBrowserFallback) {
						onOpenUrl(res.newIssueUrl)
					}
				}
			},
			colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF0A0A10)),
			shape = RoundedCornerShape(14.dp),
			modifier = Modifier.fillMaxWidth().height(48.dp),
		) {
			if (submitting) {
				CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color(0xFF0A0A10), strokeWidth = 2.dp)
				Spacer(Modifier.width(8.dp))
				Text("Submitting to GitHub...", fontWeight = FontWeight.Bold)
			} else {
				Text("Submit Report to ${selectedCategory.targetRepo}", fontWeight = FontWeight.ExtraBold)
			}
		}
	}
}

@Composable
private fun ResultCard(
	result: IssueSubmitResult,
	accent: Color,
	onOpenUrl: (String) -> Unit,
	onDismiss: () -> Unit,
) {
	val (heading, detail, url) = when (result) {
		is IssueSubmitResult.Created -> Triple(
			"Issue #${result.issueNumber} Created!",
			"Posted to ${result.repoName}${if (result.screenshotUploaded) " with screenshot(s) attached inline." else "."}",
			result.htmlUrl,
		)
		is IssueSubmitResult.CommentedExisting -> Triple(
			"+1 Added to Issue #${result.issueNumber}",
			"Matched an existing open report in ${result.repoName}${if (result.screenshotUploaded) " with screenshot(s) attached." else "."}",
			result.htmlUrl,
		)
		is IssueSubmitResult.OpenedBrowserFallback -> Triple(
			"Pre-Filled GitHub Issue Opened",
			"${result.reason}\nTarget: ${result.repoName}",
			result.newIssueUrl,
		)
		is IssueSubmitResult.Failed -> Triple(
			"Submission Failed",
			result.message,
			null,
		)
	}

	Column(
		modifier = Modifier
			.fillMaxWidth()
			.clip(RoundedCornerShape(16.dp))
			.background(Color(0xFF171329))
			.border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
			.padding(16.dp),
		verticalArrangement = Arrangement.spacedBy(8.dp),
	) {
		Text(heading, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
		Text(detail, color = Color(0xFFD0C9DF), fontSize = 12.5.sp)
		if (url != null) {
			Button(
				onClick = { onOpenUrl(url) },
				colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF0A0A10)),
				modifier = Modifier.fillMaxWidth(),
			) {
				Text("Open on GitHub", fontWeight = FontWeight.Bold)
			}
		}
		Button(
			onClick = onDismiss,
			colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25203C), contentColor = Color.White),
			modifier = Modifier.fillMaxWidth(),
		) {
			Text("Done")
		}
	}
}
