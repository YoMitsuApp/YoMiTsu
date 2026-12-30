package io.github.yomitsuapp.yomitsu.customsource

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import io.github.yomitsuapp.parsers.model.MediaDomain
import io.github.yomitsuapp.parsers.universal.ProfileStage
import io.github.yomitsuapp.yomitsu.core.nav.AppRouter

/**
 * Compact rounded-square `+ Add` button placed **directly above `YoMiTsu AI`** on panel Sources
 * screens across both Android and Desktop.
 */
@Composable
fun AddCustomSourceSquareButton(
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	accentColor: Color = Color(0xFF2CE6C8),
	secondaryColor: Color = Color(0xFF8B5CF6),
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
			.size(width = 50.dp, height = 40.dp)
			.semantics {
				role = Role.Button
				contentDescription = "Add Custom Website Source"
			},
	) {
		Column(
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.Center,
			modifier = Modifier.padding(horizontal = 2.dp),
		) {
			Text(
				text = "+",
				color = accentColor,
				fontSize = 13.sp,
				lineHeight = 13.sp,
				fontWeight = FontWeight.Black,
			)
			Text(
				text = "Add",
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddCustomWebsiteSheet(
	manager: CustomWebsiteManager,
	activeDomain: MediaDomain,
	activePanelId: String,
	activePanelLabel: String,
	onOpenBrowser: (url: String, title: String) -> Unit,
	onDismiss: () -> Unit,
) {
	manager.ensureLoaded()
	val allEntries by manager.entries.collectAsState()
	val panelEntries = allEntries.filter { it.panelId == activePanelId || it.mediaDomain == activeDomain }
	var urlInput by remember { mutableStateOf("") }
	var nameInput by remember { mutableStateOf("") }
	var isNsfw by remember { mutableStateOf(false) }
	var errorMsg by remember { mutableStateOf<String?>(null) }
	var editingEntry by remember { mutableStateOf<CustomWebsiteEntry?>(null) }
	val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

	ModalBottomSheet(
		onDismissRequest = onDismiss,
		sheetState = sheetState,
		containerColor = Color(0xFF12101E),
		contentColor = Color(0xFFF3EFFA),
	) {
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.heightIn(min = 320.dp, max = 600.dp)
				.imePadding()
				.padding(horizontal = 16.dp)
				.padding(bottom = 18.dp),
			verticalArrangement = Arrangement.spacedBy(10.dp),
		) {
			Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
				Column(Modifier.weight(1f)) {
					Text("Add Custom Website", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
					Text("Auto-bound to $activePanelLabel (${activeDomain.name})", fontSize = 12.sp, color = Color(0xFF2CE6C8))
				}
				Surface(
					shape = RoundedCornerShape(999.dp),
					color = Color(0xFF2A2444),
					border = BorderStroke(1.dp, Color(0xFF8B5CF6)),
				) {
					Text(
						text = activePanelLabel,
						fontSize = 11.sp,
						fontWeight = FontWeight.Bold,
						color = Color.White,
						modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
					)
				}
			}

			OutlinedTextField(
				value = urlInput,
				onValueChange = { urlInput = it; errorMsg = null },
				label = { Text("Website URL (required)", fontSize = 12.sp) },
				placeholder = { Text("https://example.com", fontSize = 12.sp) },
				singleLine = true,
				modifier = Modifier.fillMaxWidth(),
				colors = OutlinedTextFieldDefaults.colors(
					focusedBorderColor = Color(0xFF2CE6C8),
					unfocusedBorderColor = Color(0x44C4A7E7),
					focusedTextColor = Color.White,
					unfocusedTextColor = Color.White,
				),
			)

			OutlinedTextField(
				value = nameInput,
				onValueChange = { nameInput = it },
				label = { Text("Display Name (optional)", fontSize = 12.sp) },
				singleLine = true,
				modifier = Modifier.fillMaxWidth(),
				colors = OutlinedTextFieldDefaults.colors(
					focusedBorderColor = Color(0xFF8B5CF6),
					unfocusedBorderColor = Color(0x44C4A7E7),
					focusedTextColor = Color.White,
					unfocusedTextColor = Color.White,
				),
			)

			Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
				Text("18+ / NSFW content", color = Color(0xFFF3EFFA), fontSize = 13.sp)
				Switch(checked = isNsfw, onCheckedChange = { isNsfw = it })
			}

			errorMsg?.let { Text(it, color = Color(0xFFFF6B81), fontSize = 12.sp) }

			Button(
				onClick = {
					val id = manager.addAndProfile(
						rawUrl = urlInput,
						mediaDomain = activeDomain,
						panelId = activePanelId,
						displayName = nameInput.takeIf { it.isNotBlank() },
						isNsfw = isNsfw,
					)
					if (id == null) {
						errorMsg = "Please enter a valid http(s) website URL."
					} else {
						urlInput = ""
						nameInput = ""
						isNsfw = false
					}
				},
				colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6), contentColor = Color.White),
				modifier = Modifier.fillMaxWidth(),
			) {
				Text("Analyze & Add Source", fontWeight = FontWeight.Bold)
			}

			editingEntry?.let { entry ->
				val existingRule = entry.toLegadoRule()
				var cardSel by remember(entry.id) { mutableStateOf(existingRule?.ruleSearch?.itemList.orEmpty()) }
				var tocSel by remember(entry.id) { mutableStateOf(existingRule?.ruleToc?.container.orEmpty()) }
				var contentSel by remember(entry.id) { mutableStateOf(existingRule?.ruleContent?.content.orEmpty()) }
				Surface(
					shape = RoundedCornerShape(12.dp),
					color = Color(0xFF1B1730),
					border = BorderStroke(1.dp, Color(0xFF2CE6C8).copy(alpha = 0.6f)),
				) {
					Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
						Text("Fix Selectors • ${entry.displayName}", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF2CE6C8))
						OutlinedTextField(value = cardSel, onValueChange = { cardSel = it }, label = { Text("Card selector", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
						OutlinedTextField(value = tocSel, onValueChange = { tocSel = it }, label = { Text("Chapter/Episode list container", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
						OutlinedTextField(value = contentSel, onValueChange = { contentSel = it }, label = { Text("Content selector", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
						Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
							Button(onClick = {
								manager.updateSelectors(entry.id, cardSel, tocSel, contentSel)
								editingEntry = null
							}) { Text("Save", fontSize = 11.5.sp) }
							OutlinedButton(onClick = { editingEntry = null }) { Text("Cancel", fontSize = 11.5.sp) }
						}
					}
				}
			}

			if (panelEntries.isNotEmpty()) {
				Spacer(Modifier.height(2.dp))
				Text("Custom Sources (${panelEntries.size})", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFFC4A7E7))
				LazyColumn(
					modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
					verticalArrangement = Arrangement.spacedBy(8.dp),
					contentPadding = PaddingValues(vertical = 2.dp),
				) {
					items(panelEntries, key = { it.id }) { item ->
						val badgeColor = when (item.stage) {
							ProfileStage.READY -> Color(0xFF2ECC71)
							ProfileStage.PROFILING, ProfileStage.AI_INFERRING -> Color(0xFFF5C542)
							ProfileStage.NEEDS_VERIFICATION -> Color(0xFF38BDF8)
							ProfileStage.FAILED -> Color(0xFFFF6B81)
						}
						Surface(
							shape = RoundedCornerShape(12.dp),
							color = Color(0xFF1A162D),
							border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
						) {
							Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
								Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
									if (item.stage == ProfileStage.PROFILING || item.stage == ProfileStage.AI_INFERRING) {
										CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = badgeColor)
									}
									Column(Modifier.weight(1f)) {
										Text(item.displayName, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
										Text(item.baseUrl, fontSize = 10.5.sp, color = Color(0xFFA7A0BF), maxLines = 1, overflow = TextOverflow.Ellipsis)
									}
									Box(
										Modifier.background(badgeColor.copy(alpha = 0.2f), RoundedCornerShape(999.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
									) {
										Text(item.stage.name, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = badgeColor)
									}
								}
								Text(item.statusText, fontSize = 11.sp, color = Color(0xFFD8D2EE))
								Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
									OutlinedButton(onClick = { onOpenBrowser(item.baseUrl, item.displayName) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
										Text("Browser", fontSize = 10.5.sp)
									}
									OutlinedButton(onClick = { editingEntry = item }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
										Text("Fix Selectors", fontSize = 10.5.sp)
									}
									OutlinedButton(onClick = { manager.reprofile(item.id) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
										Text("Retry", fontSize = 10.5.sp)
									}
									OutlinedButton(onClick = { manager.remove(item.id) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
										Text("Remove", fontSize = 10.5.sp, color = Color(0xFFFF6B81))
									}
								}
							}
						}
					}
				}
			}
		}
	}
}

object CustomWebsiteSheetHost {
	fun show(
		activity: FragmentActivity,
		manager: CustomWebsiteManager,
		activeDomain: MediaDomain,
		activePanelId: String,
		activePanelLabel: String,
	) {
		val root = activity.findViewById<android.view.ViewGroup>(android.R.id.content) ?: return
		val tag = "yomitsu_custom_website_sheet"
		root.findViewWithTag<ComposeView>(tag)?.let { root.removeView(it) }
		val composeView = ComposeView(activity).apply {
			this.tag = tag
			setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
			setContent {
				MaterialTheme {
					var open by remember { mutableStateOf(true) }
					if (open) {
						AddCustomWebsiteSheet(
							manager = manager,
							activeDomain = activeDomain,
							activePanelId = activePanelId,
							activePanelLabel = activePanelLabel,
							onOpenBrowser = { url, title ->
								activity.startActivity(AppRouter.browserIntent(activity, url, null, title))
							},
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
}
