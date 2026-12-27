package io.github.yomitsuapp.yomitsu.core.ui.menu

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.findViewTreeSavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import io.github.yomitsuapp.yomitsu.R

data class GlassMenuAction(
	val label: String,
	val subtitle: String? = null,
	@DrawableRes val iconRes: Int? = null,
	val tintIcon: Boolean = true,
	val selected: Boolean = false,
	val destructive: Boolean = false,
	val onClick: () -> Unit,
)

/**
 * Reusable frosted glassmorphic card/pill overflow menu replacing plain Android `PopupMenu`s.
 * Layered cleanly over the active panel's character illustration with instant click callbacks.
 */
object GlassMenuDialog {

	fun show(
		context: Context,
		title: String,
		subtitle: String? = null,
		@DrawableRes illustrationRes: Int = R.drawable.portal_comic,
		accentHex: Long = 0xFF38BDF8L,
		secondaryHex: Long = 0xFFF5C542L,
		actions: List<GlassMenuAction>,
		gravity: Int = Gravity.TOP or Gravity.END,
	) {
		val dialog = Dialog(context)
		dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
		dialog.setCanceledOnTouchOutside(true)

		val composeView = ComposeView(context).apply {
			setContent {
				val accent = ComposeColor(accentHex)
				val secondary = ComposeColor(secondaryHex)
				val danger = ComposeColor(0xFFFF4D5E)

				Box(
					modifier = Modifier
						.fillMaxWidth()
						.padding(horizontal = 16.dp, vertical = 14.dp)
						.clip(RoundedCornerShape(24.dp))
						.background(ComposeColor(0xFF0A0B14))
						.border(1.2.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(24.dp)),
				) {
					Image(
						painter = painterResource(illustrationRes),
						contentDescription = null,
						contentScale = ContentScale.Crop,
						alpha = 0.28f,
						modifier = Modifier.matchParentSize(),
					)
					Box(
						modifier = Modifier
							.matchParentSize()
							.background(
								Brush.verticalGradient(
									colors = listOf(
										ComposeColor(0xFF0C0E18).copy(alpha = 0.72f),
										ComposeColor(0xFF090A12).copy(alpha = 0.90f),
										ComposeColor(0xFF08080F).copy(alpha = 0.96f),
									),
								),
							),
					)
					Column(
						modifier = Modifier
							.fillMaxWidth()
							.heightIn(max = 520.dp)
							.verticalScroll(rememberScrollState())
							.padding(14.dp),
						verticalArrangement = Arrangement.spacedBy(8.dp),
					) {
						Row(
							modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
							verticalAlignment = Alignment.CenterVertically,
						) {
							Column(modifier = Modifier.weight(1f)) {
								Text(
									text = title,
									color = ComposeColor.White,
									fontSize = 15.sp,
									fontWeight = FontWeight.ExtraBold,
								)
								if (!subtitle.isNullOrBlank()) {
									Text(
										text = subtitle,
										color = secondary,
										fontSize = 11.sp,
										fontWeight = FontWeight.Medium,
									)
								}
							}
							Box(
								modifier = Modifier
									.size(28.dp)
									.clip(CircleShape)
									.background(ComposeColor(0x88141728))
									.border(1.dp, ComposeColor.White.copy(alpha = 0.18f), CircleShape)
									.clickable { dialog.dismiss() },
								contentAlignment = Alignment.Center,
							) {
								Text("✕", color = ComposeColor.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
							}
						}

						Spacer(Modifier.height(2.dp))

						actions.forEach { action ->
							val itemTint = when {
								action.destructive -> danger
								action.selected -> secondary
								else -> accent
							}
							Row(
								modifier = Modifier
									.fillMaxWidth()
									.clip(RoundedCornerShape(16.dp))
									.background(
										if (action.selected) itemTint.copy(alpha = 0.22f)
										else if (action.destructive) danger.copy(alpha = 0.14f)
										else ComposeColor(0xAA121524),
									)
									.border(
										1.dp,
										if (action.selected || action.destructive) itemTint.copy(alpha = 0.72f)
										else ComposeColor.White.copy(alpha = 0.14f),
										RoundedCornerShape(16.dp),
									)
									.clickable {
										dialog.dismiss()
										action.onClick()
									}
									.padding(horizontal = 13.dp, vertical = 11.dp),
								verticalAlignment = Alignment.CenterVertically,
							) {
								if (action.iconRes != null) {
									if (action.tintIcon) {
										Icon(
											painter = painterResource(action.iconRes),
											contentDescription = action.label,
											tint = itemTint,
											modifier = Modifier.size(19.dp),
										)
									} else {
										Image(
											painter = painterResource(action.iconRes),
											contentDescription = action.label,
											contentScale = ContentScale.Crop,
											modifier = Modifier
												.size(22.dp)
												.clip(RoundedCornerShape(6.dp)),
										)
									}
									Spacer(Modifier.width(10.dp))
								}
								Column(modifier = Modifier.weight(1f)) {
									Text(
										text = action.label,
										color = if (action.destructive) ComposeColor(0xFFFF8A95) else ComposeColor.White,
										fontSize = 13.sp,
										fontWeight = FontWeight.Bold,
									)
									if (!action.subtitle.isNullOrBlank()) {
										Text(
											text = action.subtitle,
											color = ComposeColor(0xFFC8C1D8),
											fontSize = 10.sp,
										)
									}
								}
								if (action.selected) {
									Box(
										modifier = Modifier
											.clip(CircleShape)
											.background(itemTint.copy(alpha = 0.28f))
											.border(1.dp, itemTint, CircleShape)
											.padding(horizontal = 8.dp, vertical = 3.dp),
									) {
										Text("Active", color = ComposeColor.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
									}
								} else {
									Text("›", color = itemTint.copy(alpha = 0.85f), fontSize = 17.sp, fontWeight = FontWeight.Bold)
								}
							}
						}
					}
				}
			}
		}

		(context as? androidx.activity.ComponentActivity)?.let { host ->
			val decor = host.window.decorView
			composeView.setViewTreeLifecycleOwner(decor.findViewTreeLifecycleOwner() ?: host)
			composeView.setViewTreeSavedStateRegistryOwner(decor.findViewTreeSavedStateRegistryOwner() ?: host)
		}

		dialog.setContentView(composeView)
		dialog.window?.apply {
			setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
			setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
			setGravity(gravity)
			attributes = attributes.apply {
				y = (56 * context.resources.displayMetrics.density).toInt()
				dimAmount = 0.55f
			}
		}
		dialog.show()
	}
}
