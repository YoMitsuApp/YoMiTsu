package io.github.yomitsuapp.yomitsu.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import io.github.yomitsuapp.ai.AiChatMessage
import io.github.yomitsuapp.ai.AiScreenContext
import io.github.yomitsuapp.ai.YoMiTsuAiAssistant
import io.github.yomitsuapp.yomitsu.core.prefs.AppSettings
import kotlinx.coroutines.launch

/**
 * Compact rounded-square floating button labeled `YoMiTsu`, placed directly above the Discussion
 * circle button alongside the bottom nav bar (and mirrored as an overlay on Details, Reader,
 * TextReader, and VideoPlayer screens).
 */
@Composable
fun YoMiTsuAiSquareButton(
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	accentColor: Color = Color(0xFF8B5CF6),
	secondaryColor: Color = Color(0xFFC4A7E7),
) {
	Surface(
		onClick = onClick,
		shape = RoundedCornerShape(14.dp),
		color = Color(0xFF141122).copy(alpha = 0.94f),
		shadowElevation = 10.dp,
		border = BorderStroke(
			width = 1.4.dp,
			brush = Brush.linearGradient(listOf(accentColor, secondaryColor)),
		),
		modifier = modifier
			.size(width = 50.dp, height = 42.dp)
			.semantics {
				role = Role.Button
				contentDescription = "Open YoMiTsu AI Assistant"
			},
	) {
		Column(
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.Center,
			modifier = Modifier.padding(horizontal = 2.dp),
		) {
			Text(
				text = "✦",
				color = secondaryColor,
				fontSize = 11.sp,
				lineHeight = 11.sp,
				fontWeight = FontWeight.Bold,
			)
			Text(
				text = "YoMiTsu",
				color = Color.White,
				fontSize = 8.5.sp,
				lineHeight = 9.5.sp,
				fontWeight = FontWeight.ExtraBold,
				maxLines = 1,
				overflow = TextOverflow.Clip,
			)
		}
	}
}

private data class AiDisplayEntry(
	val isUser: Boolean,
	val text: String,
	val meta: String? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YoMiTsuAiChatModal(
	screenContext: AiScreenContext,
	onDismiss: () -> Unit,
) {
	val assistant = remember { YoMiTsuAiAssistant() }
	val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
	val scope = rememberCoroutineScope()
	val listState = rememberLazyListState()
	val chatHistory = remember { mutableStateListOf<AiChatMessage>() }
	val messages = remember {
		mutableStateListOf(
			AiDisplayEntry(
				isUser = false,
				text = buildString {
					append("Hi! I'm YoMiTsu AI (zero API keys needed). ")
					if (!screenContext.seriesTitle.isNullOrBlank()) {
						append("I see \"${screenContext.seriesTitle}\"")
						if (!screenContext.chapterOrEpisodeTitle.isNullOrBlank()) {
							append(" • ${screenContext.chapterOrEpisodeTitle}")
						}
						append(". Tap \"Summarize this page\" or ask me anything!")
					} else {
						append("You're on ${screenContext.panelName} › ${screenContext.screenName}. Ask me for recommendations, explanations, or quick summaries.")
					}
				},
			),
		)
	}
	var input by remember { mutableStateOf("") }
	var loading by remember { mutableStateOf(false) }

	LaunchedEffect(messages.size) {
		if (messages.isNotEmpty()) {
			listState.animateScrollToItem(messages.lastIndex)
		}
	}

	fun triggerSummarize() {
		if (loading) return
		messages += AiDisplayEntry(isUser = true, text = "Summarize this page")
		loading = true
		scope.launch {
			val res = assistant.summarizePage(screenContext)
			loading = false
			res.onSuccess { reply ->
				val webNote = if (reply.webSources.isNotEmpty()) {
					" • Grounded with ${reply.webSources.size} web source(s)"
				} else {
					""
				}
				messages += AiDisplayEntry(isUser = false, text = reply.text, meta = "${reply.providerUsed}$webNote")
				chatHistory += AiChatMessage("user", "Summarize this page")
				chatHistory += AiChatMessage("assistant", reply.text)
			}.onFailure { err ->
				messages += AiDisplayEntry(
					isUser = false,
					text = err.message ?: "Unable to reach YoMiTsu AI right now. Please try again.",
					meta = "offline",
				)
			}
		}
	}

	fun sendMessage() {
		val text = input.trim()
		if (text.isEmpty() || loading) return
		input = ""
		messages += AiDisplayEntry(isUser = true, text = text)
		loading = true
		scope.launch {
			val res = assistant.chat(screenContext, chatHistory.toList(), text)
			loading = false
			res.onSuccess { reply ->
				messages += AiDisplayEntry(isUser = false, text = reply.text, meta = reply.providerUsed)
				chatHistory += AiChatMessage("user", text)
				chatHistory += AiChatMessage("assistant", reply.text)
			}.onFailure { err ->
				messages += AiDisplayEntry(
					isUser = false,
					text = err.message ?: "Unable to reach YoMiTsu AI right now. Please try again.",
					meta = "offline",
				)
			}
		}
	}

	ModalBottomSheet(
		onDismissRequest = onDismiss,
		sheetState = sheetState,
		containerColor = Color(0xFF12101E),
		contentColor = Color(0xFFF3EFFA),
	) {
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.heightIn(min = 340.dp, max = 560.dp)
				.imePadding()
				.padding(horizontal = 16.dp)
				.padding(bottom = 16.dp),
		) {
			Row(
				modifier = Modifier.fillMaxWidth(),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.SpaceBetween,
			) {
				Column(modifier = Modifier.weight(1f)) {
					Text(
						text = "YoMiTsu AI",
						fontWeight = FontWeight.Bold,
						fontSize = 18.sp,
						color = Color.White,
					)
					Text(
						text = listOfNotNull(
							screenContext.panelName,
							screenContext.screenName,
							screenContext.seriesTitle?.take(36),
						).joinToString(" • "),
						fontSize = 12.sp,
						color = Color(0xFFC4A7E7),
						maxLines = 1,
						overflow = TextOverflow.Ellipsis,
					)
				}
				Text(
					text = "Close",
					color = Color(0xFFC4A7E7),
					fontSize = 13.sp,
					fontWeight = FontWeight.SemiBold,
					modifier = Modifier
						.clickable(onClick = onDismiss)
						.padding(8.dp),
				)
			}

			Spacer(Modifier.height(10.dp))

			// One-tap Summarize chip
			Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Surface(
					onClick = ::triggerSummarize,
					shape = RoundedCornerShape(10.dp),
					color = Color(0xFF8B5CF6).copy(alpha = 0.22f),
					border = BorderStroke(1.dp, Color(0xFF8B5CF6).copy(alpha = 0.72f)),
				) {
					Text(
						text = "✦ Summarize this page",
						color = Color(0xFFEDE9FE),
						fontSize = 12.5.sp,
						fontWeight = FontWeight.SemiBold,
						modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
					)
				}
			}

			Spacer(Modifier.height(10.dp))

			LazyColumn(
				state = listState,
				modifier = Modifier
					.weight(1f)
					.fillMaxWidth(),
				verticalArrangement = Arrangement.spacedBy(8.dp),
				contentPadding = PaddingValues(vertical = 4.dp),
			) {
				items(messages) { entry ->
					Row(
						modifier = Modifier.fillMaxWidth(),
						horizontalArrangement = if (entry.isUser) Arrangement.End else Arrangement.Start,
					) {
						Column(
							modifier = Modifier
								.widthIn(max = 310.dp)
								.background(
									color = if (entry.isUser) Color(0xFF8B5CF6) else Color(0xFF1F1A33),
									shape = RoundedCornerShape(14.dp),
								)
								.border(
									width = 1.dp,
									color = if (entry.isUser) Color.Transparent else Color(0x33C4A7E7),
									shape = RoundedCornerShape(14.dp),
								)
								.padding(horizontal = 12.dp, vertical = 9.dp),
						) {
							Text(
								text = entry.text,
								color = Color.White,
								fontSize = 13.5.sp,
								lineHeight = 19.sp,
							)
							if (!entry.meta.isNullOrBlank()) {
								Spacer(Modifier.height(4.dp))
								Text(
									text = entry.meta,
									color = Color(0xFFC4A7E7),
									fontSize = 10.sp,
								)
							}
						}
					}
				}
				if (loading) {
					item {
						Row(
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(8.dp),
							modifier = Modifier.padding(vertical = 6.dp),
						) {
							CircularProgressIndicator(
								modifier = Modifier.size(16.dp),
								strokeWidth = 2.dp,
								color = Color(0xFFC4A7E7),
							)
							Text(
								text = "Thinking with live context...",
								color = Color(0xFFC4A7E7),
								fontSize = 12.sp,
							)
						}
					}
				}
			}

			Spacer(Modifier.height(8.dp))

			Row(
				modifier = Modifier.fillMaxWidth(),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				OutlinedTextField(
					value = input,
					onValueChange = { input = it },
					placeholder = { Text("Ask about this page, lore, or recommendations...", fontSize = 12.5.sp) },
					singleLine = true,
					modifier = Modifier.weight(1f),
					colors = OutlinedTextFieldDefaults.colors(
						focusedBorderColor = Color(0xFF8B5CF6),
						unfocusedBorderColor = Color(0x44C4A7E7),
						focusedTextColor = Color.White,
						unfocusedTextColor = Color.White,
						focusedPlaceholderColor = Color(0x99C4A7E7),
						unfocusedPlaceholderColor = Color(0x88C4A7E7),
					),
				)
				Surface(
					onClick = ::sendMessage,
					shape = RoundedCornerShape(12.dp),
					color = Color(0xFF8B5CF6),
					modifier = Modifier.height(48.dp),
				) {
					Box(
						contentAlignment = Alignment.Center,
						modifier = Modifier.padding(horizontal = 16.dp),
					) {
						Text("Send", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
					}
				}
			}
		}
	}
}

/**
 * Helper to attach the YoMiTsu AI chat modal cleanly to any Android [FragmentActivity] (Details,
 * Reader, TextReader, VideoPlayer, or MainActivity) without adding extra Activity declarations.
 */
object YoMiTsuAiSheetHost {

	fun show(
		activity: FragmentActivity,
		contextProvider: () -> AiScreenContext,
	) {
		val root = activity.findViewById<android.view.ViewGroup>(android.R.id.content) ?: return
		val tag = "yomitsu_ai_modal_compose"
		root.findViewWithTag<ComposeView>(tag)?.let { root.removeView(it) }
		val composeView = ComposeView(activity).apply {
			this.tag = tag
			setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
			setContent {
				MaterialTheme {
					var open by remember { mutableStateOf(true) }
					if (open) {
						YoMiTsuAiChatModal(
							screenContext = remember { contextProvider() },
							onDismiss = {
								open = false
								post { root.removeView(this@apply) }
							},
						)
					}
				}
			}
		}
		root.addView(
			composeView,
			android.view.ViewGroup.LayoutParams(
				android.view.ViewGroup.LayoutParams.MATCH_PARENT,
				android.view.ViewGroup.LayoutParams.MATCH_PARENT,
			),
		)
	}

	/**
	 * Installs the floating rounded-square `YoMiTsu` AI button in the bottom-end overlay corner of
	 * secondary screens (`DetailsActivity`, `ReaderActivity`, `TextReaderActivity`, `VideoPlayerActivity`),
	 * immediately respecting `settings.isAiAssistantEnabled`.
	 */
	fun attachFloatingButton(
		activity: FragmentActivity,
		settings: AppSettings,
		bottomMarginDp: Int = 88,
		endMarginDp: Int = 14,
		contextProvider: () -> AiScreenContext,
	): ComposeView? {
		val root = activity.findViewById<android.view.ViewGroup>(android.R.id.content) ?: return null
		val tag = "yomitsu_ai_floating_btn"
		root.findViewWithTag<ComposeView>(tag)?.let { root.removeView(it) }
		val density = activity.resources.displayMetrics.density
		val composeView = ComposeView(activity).apply {
			this.tag = tag
			setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
			elevation = 24f * density
			visibility = if (settings.isAiAssistantEnabled) android.view.View.VISIBLE else android.view.View.GONE
			setContent {
				MaterialTheme {
					YoMiTsuAiSquareButton(
						onClick = { show(activity, contextProvider) },
					)
				}
			}
		}
		val lp = android.widget.FrameLayout.LayoutParams(
			android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
			android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
		).apply {
			gravity = android.view.Gravity.BOTTOM or android.view.Gravity.END
			bottomMargin = (bottomMarginDp * density).toInt()
			marginEnd = (endMarginDp * density).toInt()
		}
		root.addView(composeView, lp)
		return composeView
	}
}
