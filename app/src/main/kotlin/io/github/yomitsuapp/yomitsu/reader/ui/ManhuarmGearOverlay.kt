package io.github.yomitsuapp.yomitsu.reader.ui

import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import androidx.appcompat.app.AppCompatDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import io.github.yomitsuapp.yomitsu.reader.domain.ManhuarmButtonVisibility
import io.github.yomitsuapp.yomitsu.reader.domain.ManhuarmReaderStyle
import io.github.yomitsuapp.yomitsu.reader.domain.ManhuarmStylePrefs
import io.github.yomitsuapp.yomitsu.reader.domain.ManhuarmTextCase
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Floating gear (`⚙️`) drawer rendered **strictly when the active comic reader source is
 * `Manhuarm`**. Completely hidden/unmounted on every other source.
 *
 * Upgraded in `v5.3.9`:
 * - Inline scrollable Font selector showing every bundled `.ttf` typeface with live `"ABC"` preview.
 * - Segmented Case pills (`Normal` | `UPPER CASE` | `lower case`).
 * - Instant live style application (`Apply Live` + live tap updates, debounced slider updates)
 *   plus `Cancel` snapshot revert.
 */
object ManhuarmGearOverlayHost {

	private const val TAG = "yomitsu_manhuarm_gear_btn"
	private var activeDialog: AppCompatDialog? = null

	fun attach(
		activity: FragmentActivity,
		sourceName: String?,
		prefs: ManhuarmStylePrefs,
		onStyleChanged: (ManhuarmReaderStyle) -> Unit,
	): ComposeView? {
		val root = activity.findViewById<ViewGroup>(android.R.id.content) ?: return null
		root.findViewWithTag<View>(TAG)?.let { root.removeView(it) }
		if (!ManhuarmStylePrefs.isManhuarmSource(sourceName)) {
			return null
		}
		val density = activity.resources.displayMetrics.density
		val btnView = ComposeView(activity).apply {
			tag = TAG
			setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
			elevation = 24f * density
			setContent {
				MaterialTheme {
					Surface(
						onClick = { showDrawer(activity, prefs, onStyleChanged) },
						shape = RoundedCornerShape(12.dp),
						color = Color(0xEE181526),
						border = BorderStroke(1.2.dp, Color(0xFF8B5CF6).copy(alpha = 0.75f)),
						shadowElevation = 10.dp,
						modifier = Modifier.size(44.dp),
					) {
						Box(contentAlignment = Alignment.Center) {
							Text("⚙", fontSize = 20.sp, color = Color(0xFFE5DEFF))
						}
					}
				}
			}
		}
		val lp = android.widget.FrameLayout.LayoutParams(
			ViewGroup.LayoutParams.WRAP_CONTENT,
			ViewGroup.LayoutParams.WRAP_CONTENT,
		).apply {
			gravity = Gravity.TOP or Gravity.END
			topMargin = (88 * density).toInt()
			marginEnd = (14 * density).toInt()
		}
		root.addView(btnView, lp)
		return btnView
	}

	private fun showDrawer(
		activity: FragmentActivity,
		prefs: ManhuarmStylePrefs,
		onStyleChanged: (ManhuarmReaderStyle) -> Unit,
	) {
		if (activity.isFinishing || activity.isDestroyed) return
		runCatching { activeDialog?.dismiss() }
		val snapshot = prefs.style.value
		val dialog = AppCompatDialog(activity, android.R.style.Theme_Translucent_NoTitleBar).apply {
			requestWindowFeature(Window.FEATURE_NO_TITLE)
			setCanceledOnTouchOutside(true)
			setCancelable(true)
		}
		val view = ComposeView(activity).apply {
			setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
			setViewTreeLifecycleOwner(activity)
			setViewTreeSavedStateRegistryOwner(activity)
			setContent {
				MaterialTheme {
					val style by prefs.style.collectAsState()
					var sliderPending by remember { mutableStateOf(0) }
					LaunchedEffect(sliderPending) {
						if (sliderPending > 0) {
							delay(140L)
							onStyleChanged(prefs.style.value)
						}
					}
					ManhuarmGearDrawerCard(
						style = style,
						resolveFontFamily = { id ->
							remember(id) { FontFamily(prefs.resolveTypeface(id)) }
						},
						onInstantUpdate = { transform ->
							prefs.update(transform)
							onStyleChanged(prefs.style.value)
						},
						onSliderUpdate = { transform ->
							prefs.update(transform)
							sliderPending++
						},
						onApplyLive = {
							onStyleChanged(prefs.style.value)
							runCatching { dialog.dismiss() }
						},
						onCancel = {
							prefs.update { snapshot }
							onStyleChanged(snapshot)
							runCatching { dialog.dismiss() }
						},
					)
				}
			}
		}
		dialog.setContentView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
		dialog.window?.apply {
			setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
			setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
			decorView.setViewTreeLifecycleOwner(activity)
			decorView.setViewTreeSavedStateRegistryOwner(activity)
		}
		dialog.setOnDismissListener { if (activeDialog === dialog) activeDialog = null }
		activeDialog = dialog
		dialog.show()
	}
}

@Composable
private fun ManhuarmGearDrawerCard(
	style: ManhuarmReaderStyle,
	resolveFontFamily: @Composable (String) -> FontFamily,
	onInstantUpdate: ((ManhuarmReaderStyle) -> ManhuarmReaderStyle) -> Unit,
	onSliderUpdate: ((ManhuarmReaderStyle) -> ManhuarmReaderStyle) -> Unit,
	onApplyLive: () -> Unit,
	onCancel: () -> Unit,
) {
	val accent = Color(0xFF8B5CF6)
	val pillCases = listOf(
		ManhuarmTextCase.NORMAL to "Normal",
		ManhuarmTextCase.UPPERCASE to "UPPER CASE",
		ManhuarmTextCase.LOWERCASE to "lower case",
	)

	Box(
		modifier = Modifier
			.fillMaxSize()
			.background(Color.Black.copy(alpha = 0.48f))
			.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onApplyLive),
		contentAlignment = Alignment.Center,
	) {
		Surface(
			shape = RoundedCornerShape(20.dp),
			color = Color(0xF6161422),
			border = BorderStroke(1.dp, Color(0x44C4A7E7)),
			shadowElevation = 20.dp,
			modifier = Modifier
				.padding(horizontal = 18.dp, vertical = 42.dp)
				.fillMaxWidth()
				.heightIn(max = 720.dp)
				.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
		) {
			Column(
				modifier = Modifier
					.verticalScroll(rememberScrollState())
					.padding(16.dp),
				verticalArrangement = Arrangement.spacedBy(10.dp),
			) {
				// Header
				Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
					Text("⚙", fontSize = 18.sp, color = Color(0xFFC4B5FD))
					Spacer(Modifier.width(8.dp))
					Column(Modifier.weight(1f)) {
						Text("Manhuarm Text Settings", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
						Text("Live preview • updates instantly without reload", color = Color(0xFFA7A0BF), fontSize = 11.sp)
					}
				}

				// 1. Live Font Preview List (actual bundled .ttf typeface for every font!)
				Text("Font", color = Color(0xFFEDE9FE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
				Surface(
					shape = RoundedCornerShape(12.dp),
					color = Color(0xFF1F1D30),
					border = BorderStroke(1.dp, Color(0x33C4B5FD)),
					modifier = Modifier.fillMaxWidth(),
				) {
					Column(
						modifier = Modifier
							.heightIn(max = 220.dp)
							.verticalScroll(rememberScrollState()),
					) {
						ManhuarmStylePrefs.FONTS.forEachIndexed { idx, opt ->
							val selected = opt.id == style.fontId
							val ff = resolveFontFamily(opt.id)
							val sample = when (opt.id) {
								"anime_ace_alt" -> "ANIME ACE ABC"
								"bangers" -> "BANGERS ABC"
								"permanent_marker" -> "PERMANENT MARKER ABC"
								else -> "${opt.displayName} ABC"
							}
							Row(
								modifier = Modifier
									.fillMaxWidth()
									.background(if (selected) Color(0xFF312A52) else Color.Transparent)
									.clickable { onInstantUpdate { it.copy(fontId = opt.id) } }
									.padding(horizontal = 12.dp, vertical = 9.dp),
								horizontalArrangement = Arrangement.SpaceBetween,
								verticalAlignment = Alignment.CenterVertically,
							) {
								Text(
									text = opt.displayName,
									color = if (selected) Color.White else Color(0xFFCFC9E4),
									fontSize = 12.5.sp,
									fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
									maxLines = 1,
									overflow = TextOverflow.Ellipsis,
									modifier = Modifier.weight(0.46f),
								)
								Text(
									text = if (selected) "$sample  ✓" else sample,
									color = if (selected) Color.White else Color(0xFFDCD6EE),
									fontFamily = ff,
									fontSize = 13.sp,
									maxLines = 1,
									overflow = TextOverflow.Ellipsis,
									modifier = Modifier.weight(0.54f),
								)
							}
							if (idx < ManhuarmStylePrefs.FONTS.lastIndex) {
								Box(
									Modifier
										.fillMaxWidth()
										.height(0.5.dp)
										.background(Color(0x22FFFFFF)),
								)
							}
						}
					}
				}

				// 2. Segmented Case Pills: Normal | UPPER CASE | lower case
				Text("Case", color = Color(0xFFEDE9FE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
				Surface(
					shape = RoundedCornerShape(999.dp),
					color = Color(0xFF1D1B2C),
					border = BorderStroke(1.dp, Color(0x44C4B5FD)),
					modifier = Modifier.fillMaxWidth(),
				) {
					Row(modifier = Modifier.fillMaxWidth().padding(3.dp)) {
						pillCases.forEach { (mode, label) ->
							val active = style.textCase == mode
							Box(
								contentAlignment = Alignment.Center,
								modifier = Modifier
									.weight(1f)
									.clip(RoundedCornerShape(999.dp))
									.background(if (active) Color(0xFF6366F1) else Color.Transparent)
									.clickable { onInstantUpdate { it.copy(textCase = mode) } }
									.padding(vertical = 8.dp),
							) {
								Text(
									text = label,
									color = Color.White,
									fontSize = 11.5.sp,
									fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
									maxLines = 1,
								)
							}
						}
					}
				}

				// 3. Text Size (50..200%) with Fits-bubble badge
				Row(
					Modifier.fillMaxWidth(),
					horizontalArrangement = Arrangement.SpaceBetween,
					verticalAlignment = Alignment.CenterVertically,
				) {
					Text("Text Size", color = Color(0xFFEDE9FE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
					Surface(
						shape = RoundedCornerShape(999.dp),
						color = Color(0xFF28253D),
					) {
						Text(
							text = if (style.textSizePercent <= 100) "${style.textSizePercent}% (Fits bubble)" else "${style.textSizePercent}% (Large)",
							color = Color(0xFFD8D0F5),
							fontSize = 10.5.sp,
							modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
						)
					}
				}
				Slider(
					value = style.textSizePercent.toFloat(),
					onValueChange = { v -> onSliderUpdate { it.copy(textSizePercent = v.roundToInt()) } },
					valueRange = 50f..200f,
					colors = SliderDefaults.colors(thumbColor = Color(0xFF818CF8), activeTrackColor = Color(0xFF818CF8)),
				)

				// 4. Text Color & Outline Color rows
				Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
					Text("Text Color", color = Color(0xFFEDE9FE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(88.dp))
					ColorSwatchRow(ManhuarmStylePrefs.TEXT_COLOR_SWATCHES, style.textColorHex) { hex ->
						onInstantUpdate { it.copy(textColorHex = hex) }
					}
				}
				Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
					Text("Outline Color", color = Color(0xFFEDE9FE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(88.dp))
					ColorSwatchRow(ManhuarmStylePrefs.OUTLINE_COLOR_SWATCHES, style.outlineColorHex) { hex ->
						onInstantUpdate { it.copy(outlineColorHex = hex) }
					}
				}

				// 5. Compact Original Style / Auto Scroll / Button Visibility controls
				Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					OutlinedButton(
						onClick = { onInstantUpdate { it.copy(originalStyleEnabled = !it.originalStyleEnabled) } },
						modifier = Modifier.weight(1f),
					) {
						Text(
							if (style.originalStyleEnabled) "Orig Style: ON" else "Orig Style: OFF",
							color = if (style.originalStyleEnabled) Color(0xFF93C5FD) else Color(0xFFB5AFC8),
							fontSize = 11.sp,
							maxLines = 1,
						)
					}
					OutlinedButton(
						onClick = {
							val vals = ManhuarmButtonVisibility.entries
							val next = vals[(vals.indexOf(style.buttonVisibility) + 1) % vals.size]
							onInstantUpdate { it.copy(buttonVisibility = next) }
						},
						modifier = Modifier.weight(1f),
					) { Text(style.buttonVisibility.label, color = Color.White, fontSize = 11.sp, maxLines = 1) }
				}

				// Footer: Cancel | Apply Live
				Row(
					Modifier.fillMaxWidth(),
					horizontalArrangement = Arrangement.End,
					verticalAlignment = Alignment.CenterVertically,
				) {
					OutlinedButton(onClick = onCancel) {
						Text("Cancel", color = Color(0xFFD0C9DF), fontSize = 12.5.sp)
					}
					Spacer(Modifier.width(10.dp))
					Button(
						onClick = onApplyLive,
						colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1)),
						shape = RoundedCornerShape(999.dp),
					) {
						Text("Apply Live", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
					}
				}
			}
		}
	}
}

@Composable
private fun ColorSwatchRow(swatches: List<String>, selectedHex: String, onPick: (String) -> Unit) {
	Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
		swatches.forEach { hex ->
			val col = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.White)
			val isSelected = hex.equals(selectedHex, ignoreCase = true)
			val checkCol = if (hex.equals("#FFFFFF", true) || hex.equals("#FEF08A", true)) Color(0xFF111827) else Color.White
			Box(
				contentAlignment = Alignment.Center,
				modifier = Modifier
					.size(24.dp)
					.clip(CircleShape)
					.background(col)
					.border(if (isSelected) 2.2.dp else 1.dp, if (isSelected) Color(0xFF2CE6C8) else Color(0x66FFFFFF), CircleShape)
					.clickable { onPick(hex) },
			) {
				if (isSelected) {
					Text("✓", color = checkCol, fontSize = 11.sp, fontWeight = FontWeight.Black)
				}
			}
		}
	}
}
