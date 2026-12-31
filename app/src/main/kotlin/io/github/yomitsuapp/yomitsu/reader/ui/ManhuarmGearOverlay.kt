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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import kotlin.math.roundToInt

/**
 * Floating gear (`⚙️`) drawer rendered **strictly when the active comic reader source is
 * `Manhuarm`**. Completely hidden/unmounted on every other source.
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
			// Strictly hidden/unmounted for non-Manhuarm sources.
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
					ManhuarmGearDrawerCard(
						style = style,
						onUpdate = { transform ->
							prefs.update(transform)
							onStyleChanged(prefs.style.value)
						},
						onDismiss = { runCatching { dialog.dismiss() } },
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
	onUpdate: ((ManhuarmReaderStyle) -> ManhuarmReaderStyle) -> Unit,
	onDismiss: () -> Unit,
) {
	var fontMenuOpen by remember { mutableStateOf(false) }
	val selectedFont = ManhuarmStylePrefs.FONTS.firstOrNull { it.id == style.fontId } ?: ManhuarmStylePrefs.FONTS.first()
	val accent = Color(0xFF8B5CF6)

	Box(
		modifier = Modifier
			.fillMaxSize()
			.background(Color.Black.copy(alpha = 0.42f))
			.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
		contentAlignment = Alignment.CenterEnd,
	) {
		Surface(
			shape = RoundedCornerShape(18.dp),
			color = Color(0xF5141221),
			border = BorderStroke(1.dp, Color(0x44C4A7E7)),
			shadowElevation = 18.dp,
			modifier = Modifier
				.padding(end = 14.dp, top = 56.dp, bottom = 56.dp)
				.width(292.dp)
				.heightIn(max = 680.dp)
				.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
		) {
			Column(
				modifier = Modifier
					.verticalScroll(rememberScrollState())
					.padding(14.dp),
				verticalArrangement = Arrangement.spacedBy(10.dp),
			) {
				Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
					Text("Manhuarm Reader", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
					Text("Close", color = Color(0xFFC4A7E7), fontSize = 12.sp, modifier = Modifier.clickable(onClick = onDismiss).padding(4.dp))
				}

				// 1. Page Width (10..200%)
				Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
					Text("Page Width", color = Color(0xFFEDE9FE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
					Text("${style.pageWidthPercent}%", color = Color(0xFFC4A7E7), fontSize = 12.sp)
				}
				Slider(
					value = style.pageWidthPercent.toFloat(),
					onValueChange = { v -> onUpdate { it.copy(pageWidthPercent = v.roundToInt()) } },
					valueRange = 10f..200f,
					colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
				)

				// 2. Button Visibility
				Text("Button Visibility", color = Color(0xFFEDE9FE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
				OutlinedButton(
					onClick = {
						val values = ManhuarmButtonVisibility.entries
						val next = values[(values.indexOf(style.buttonVisibility) + 1) % values.size]
						onUpdate { it.copy(buttonVisibility = next) }
					},
					modifier = Modifier.fillMaxWidth(),
				) { Text(style.buttonVisibility.label, color = Color.White, fontSize = 12.sp) }

				// 3. Auto Scroll
				Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
					Text("Auto Scroll", color = Color(0xFFEDE9FE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
					Text("${style.autoScrollSpeedPxPerSec} px/s", color = Color(0xFFC4A7E7), fontSize = 12.sp)
				}
				Button(
					onClick = { onUpdate { it.copy(autoScrollEnabled = !it.autoScrollEnabled) } },
					colors = ButtonDefaults.buttonColors(containerColor = if (style.autoScrollEnabled) accent else Color(0xFF28223E)),
					modifier = Modifier.fillMaxWidth(),
				) { Text(if (style.autoScrollEnabled) "On" else "Off", color = Color.White, fontSize = 12.sp) }
				Slider(
					value = style.autoScrollSpeedPxPerSec.toFloat(),
					onValueChange = { v -> onUpdate { it.copy(autoScrollSpeedPxPerSec = v.roundToInt()) } },
					valueRange = 10f..200f,
					colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
				)

				// 4. Text Size (50..200%)
				Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
					Text("Text Size", color = Color(0xFFEDE9FE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
					Text("${style.textSizePercent}%", color = Color(0xFFC4A7E7), fontSize = 12.sp)
				}
				Slider(
					value = style.textSizePercent.toFloat(),
					onValueChange = { v -> onUpdate { it.copy(textSizePercent = v.roundToInt()) } },
					valueRange = 50f..200f,
					colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
				)
				Text(
					"100% fits each bubble. Above it, text may run past the bubble.",
					color = Color(0xFFA7A0BF),
					fontSize = 10.sp,
				)

				// 5. Original Style
				Text("Original Style", color = Color(0xFFEDE9FE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
				Button(
					onClick = { onUpdate { it.copy(originalStyleEnabled = !it.originalStyleEnabled) } },
					colors = ButtonDefaults.buttonColors(containerColor = if (style.originalStyleEnabled) Color(0xFF2563EB) else Color(0xFF28223E)),
					modifier = Modifier.fillMaxWidth(),
				) { Text(if (style.originalStyleEnabled) "On" else "Off", color = Color.White, fontSize = 12.sp) }
				Text(
					"Coloured text, bold, large and sound-effect lettering look like the original.",
					color = Color(0xFFA7A0BF),
					fontSize = 10.sp,
				)

				// 6. Font selector (all 15 bundled open-source .ttf fonts)
				Text("Font (${ManhuarmStylePrefs.FONTS.size})", color = Color(0xFFEDE9FE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
				Box {
					OutlinedButton(onClick = { fontMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
						Text(selectedFont.displayName, color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
					}
					DropdownMenu(expanded = fontMenuOpen, onDismissRequest = { fontMenuOpen = false }) {
						ManhuarmStylePrefs.FONTS.forEach { opt ->
							DropdownMenuItem(
								text = { Text(opt.displayName, fontWeight = if (opt.id == style.fontId) FontWeight.Bold else FontWeight.Normal) },
								onClick = {
									fontMenuOpen = false
									onUpdate { it.copy(fontId = opt.id) }
								},
							)
						}
					}
				}

				// 7. Text Color
				Text("Text Color", color = Color(0xFFEDE9FE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
				ColorSwatchRow(ManhuarmStylePrefs.TEXT_COLOR_SWATCHES, style.textColorHex) { hex ->
					onUpdate { it.copy(textColorHex = hex) }
				}

				// 8. Outline Color
				Text("Outline Color", color = Color(0xFFEDE9FE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
				ColorSwatchRow(ManhuarmStylePrefs.OUTLINE_COLOR_SWATCHES, style.outlineColorHex) { hex ->
					onUpdate { it.copy(outlineColorHex = hex) }
				}

				// 9. Case
				Text("Case", color = Color(0xFFEDE9FE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
				OutlinedButton(
					onClick = {
						val values = ManhuarmTextCase.entries
						val next = values[(values.indexOf(style.textCase) + 1) % values.size]
						onUpdate { it.copy(textCase = next) }
					},
					modifier = Modifier.fillMaxWidth(),
				) { Text(style.textCase.label, color = Color.White, fontSize = 12.sp) }

				Spacer(Modifier.height(2.dp))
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
			Box(
				modifier = Modifier
					.size(26.dp)
					.clip(CircleShape)
					.background(col)
					.border(if (isSelected) 2.5.dp else 1.dp, if (isSelected) Color(0xFF2CE6C8) else Color(0x66FFFFFF), CircleShape)
					.clickable { onPick(hex) },
			)
		}
	}
}
