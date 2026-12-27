package io.github.yomitsuapp.yomitsu.core.ui.theme

import android.app.Activity
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.theme.PortalShape
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hardware-accelerated polygon & geometric shape helper matching [PortalShape].
 */
fun PortalShape.toComposeShape(): Shape = when (this) {
	PortalShape.CIRCLE -> androidx.compose.foundation.shape.CircleShape
	PortalShape.RECTANGLE -> RoundedCornerShape(12.dp)
	PortalShape.DIAMOND -> polygonShape(sides = 4, rotationRad = -PI / 2.0)
	PortalShape.HEXAGON -> polygonShape(sides = 6, rotationRad = -PI / 2.0)
	PortalShape.OCTAGON -> polygonShape(sides = 8, rotationRad = -PI / 8.0)
}

private fun polygonShape(sides: Int, rotationRad: Double): Shape = GenericShape { size, _ ->
	val cx = size.width / 2f
	val cy = size.height / 2f
	val rx = size.width / 2f
	val ry = size.height / 2f
	for (i in 0 until sides) {
		val angle = rotationRad + (2.0 * PI * i / sides)
		val x = cx + (rx * cos(angle)).toFloat()
		val y = cy + (ry * sin(angle)).toFloat()
		if (i == 0) moveTo(x, y) else lineTo(x, y)
	}
	close()
}

/**
 * Universal frosted glass backdrop with high-resolution character illustration, soft blur on API 31+,
 * and obsidian contrast scrim so all settings, submenus, wiki, stats, and empty/error cards stay readable.
 */
@Composable
fun GlassIllustrationBackground(
	@DrawableRes illustrationRes: Int,
	accentColor: Color,
	modifier: Modifier = Modifier,
	scrimAlpha: Float = 0.72f,
	content: @Composable BoxScope.() -> Unit,
) {
	Box(modifier = modifier.fillMaxSize().background(Color(0xFF0A0A10))) {
		Image(
			painter = painterResource(illustrationRes),
			contentDescription = null,
			contentScale = ContentScale.Crop,
			modifier = Modifier
				.fillMaxSize()
				.let { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) it.blur(12.dp) else it },
		)
		Box(
			modifier = Modifier
				.fillMaxSize()
				.background(
					Brush.verticalGradient(
						colors = listOf(
							Color(0xFF0B0C14).copy(alpha = (scrimAlpha - 0.14f).coerceIn(0.45f, 0.90f)),
							accentColor.copy(alpha = 0.08f),
							Color(0xFF0A0A12).copy(alpha = scrimAlpha.coerceIn(0.58f, 0.94f)),
							Color(0xFF08080E).copy(alpha = (scrimAlpha + 0.16f).coerceIn(0.75f, 0.96f)),
						),
					),
				),
		)
		content()
	}
}

/**
 * Frosted translucent card with crisp 1dp luminous border for settings, menus, wiki, and discussion.
 */
@Composable
fun GlassCard(
	accentColor: Color,
	modifier: Modifier = Modifier,
	cornerRadius: Dp = 18.dp,
	fillAlpha: Float = 0.72f,
	borderAlpha: Float = 0.45f,
	contentPadding: Dp = 14.dp,
	content: @Composable ColumnScope.() -> Unit,
) {
	val shape = RoundedCornerShape(cornerRadius)
	Column(
		modifier = modifier
			.fillMaxWidth()
			.clip(shape)
			.background(Color(0xFF0F111A).copy(alpha = fillAlpha))
			.border(1.dp, accentColor.copy(alpha = borderAlpha), shape)
			.padding(contentPadding),
		content = content,
	)
}

/**
 * Sharp high-DPI vector empty/error state inside a glassmorphic card (replaces low-res placeholders).
 */
@Composable
fun GlassStateCard(
	title: String,
	message: String,
	accentColor: Color,
	isError: Boolean = false,
	actionLabel: String? = null,
	onAction: (() -> Unit)? = null,
	modifier: Modifier = Modifier,
) {
	GlassCard(
		accentColor = if (isError) Color(0xFFFF4D5E) else accentColor,
		modifier = modifier,
		cornerRadius = 22.dp,
		fillAlpha = 0.76f,
		borderAlpha = 0.55f,
		contentPadding = 22.dp,
	) {
		Column(
			modifier = Modifier.fillMaxWidth(),
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.spacedBy(8.dp),
		) {
			Box(
				modifier = Modifier
					.size(64.dp)
					.clip(RoundedCornerShape(18.dp))
					.background((if (isError) Color(0xFFFF4D5E) else accentColor).copy(alpha = 0.16f))
					.border(1.dp, (if (isError) Color(0xFFFF4D5E) else accentColor).copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
				contentAlignment = Alignment.Center,
			) {
				Icon(
					painter = painterResource(
						if (isError) R.drawable.ic_error_glass_compass else R.drawable.ic_empty_glass_scroll,
					),
					contentDescription = null,
					tint = if (isError) Color(0xFFFF6B7A) else accentColor,
					modifier = Modifier.size(34.dp),
				)
			}
			Spacer(Modifier.height(2.dp))
			Text(
				text = title,
				color = Color.White,
				fontSize = 16.sp,
				fontWeight = FontWeight.Bold,
				textAlign = TextAlign.Center,
			)
			Text(
				text = message,
				color = Color(0xFFD0C9DF),
				fontSize = 12.sp,
				textAlign = TextAlign.Center,
			)
			if (actionLabel != null && onAction != null) {
				Spacer(Modifier.height(4.dp))
				Button(
					onClick = onAction,
					shape = RoundedCornerShape(14.dp),
					colors = ButtonDefaults.buttonColors(
						containerColor = if (isError) Color(0xFFFF4D5E) else accentColor,
						contentColor = Color(0xFF0A0A10),
					),
				) {
					Text(actionLabel, fontWeight = FontWeight.Bold, fontSize = 12.sp)
				}
			}
		}
	}
}

/**
 * View-system helper: mounts a non-touch-intercepting blurred character illustration + glass scrim
 * behind an Activity or ViewGroup (e.g., SettingsActivity, PanelSettingsFragment, ExploreFragment).
 */
object GlassViewBackdrop {
	private const val TAG_BACKDROP = "yomitsu_glass_backdrop"

	fun attach(target: ViewGroup, @DrawableRes illustrationRes: Int, accentColor: Int, scrimAlpha: Int = 185) {
		val existing = target.findViewWithTag<FrameLayout>(TAG_BACKDROP)
		if (existing != null) {
			val img = existing.getChildAt(0) as? ImageView
			img?.setImageResource(illustrationRes)
			val scrim = existing.getChildAt(1)
			scrim?.background = buildScrim(accentColor, scrimAlpha)
			return
		}
		val ctx = target.context
		val container = FrameLayout(ctx).apply {
			tag = TAG_BACKDROP
			isClickable = false
			isFocusable = false
			importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
			layoutParams = ViewGroup.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT,
			)
		}
		val imageView = ImageView(ctx).apply {
			setImageResource(illustrationRes)
			scaleType = ImageView.ScaleType.CENTER_CROP
			isClickable = false
			isFocusable = false
			layoutParams = FrameLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT,
			)
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
				setRenderEffect(RenderEffect.createBlurEffect(22f, 22f, Shader.TileMode.CLAMP))
			}
		}
		val scrim = View(ctx).apply {
			isClickable = false
			isFocusable = false
			background = buildScrim(accentColor, scrimAlpha)
			layoutParams = FrameLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT,
			)
		}
		container.addView(imageView)
		container.addView(scrim)
		target.addView(container, 0)
	}

	fun attachToActivityContent(activity: Activity, @DrawableRes illustrationRes: Int, accentColor: Int, scrimAlpha: Int = 190) {
		val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
		attach(content, illustrationRes, accentColor, scrimAlpha)
	}

	fun glassPanelDrawable(accentColor: Int, radiusPx: Float, fillAlpha: Int = 192, strokePx: Int = 2): GradientDrawable =
		GradientDrawable().apply {
			shape = GradientDrawable.RECTANGLE
			cornerRadius = radiusPx
			setColor(android.graphics.Color.argb(fillAlpha, 15, 17, 26))
			val r = android.graphics.Color.red(accentColor)
			val g = android.graphics.Color.green(accentColor)
			val b = android.graphics.Color.blue(accentColor)
			setStroke(strokePx, android.graphics.Color.argb(128, r, g, b))
		}

	private fun buildScrim(accentColor: Int, alpha: Int): GradientDrawable {
		val r = android.graphics.Color.red(accentColor)
		val g = android.graphics.Color.green(accentColor)
		val b = android.graphics.Color.blue(accentColor)
		return GradientDrawable(
			GradientDrawable.Orientation.TOP_BOTTOM,
			intArrayOf(
				android.graphics.Color.argb((alpha - 25).coerceIn(110, 230), 10, 12, 20),
				android.graphics.Color.argb(alpha.coerceIn(140, 240), r / 5 + 8, g / 5 + 8, b / 5 + 14),
				android.graphics.Color.argb((alpha + 32).coerceIn(185, 248), 8, 8, 14),
			),
		)
	}
}
