package io.github.yomitsuapp.yomitsu.core.startup

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Single Kotatsu-style static-square startup animation overlay supporting all 37 app icons.
 *
 * The outer rounded-square frame stays 100% stationary at the center of the screen (zero bounce,
 * zoom, rotation, or drift). Only inner artwork effects animate inside the clipped icon square.
 */
@Composable
fun StartupAnimationOverlay(
	animation: StartupAnimationEntry,
	config: StartupAnimationConfig,
	onFinished: () -> Unit,
) {
	val progress = remember(animation.id) { Animatable(0f) }
	val exitAlpha = remember(animation.id) { Animatable(1f) }
	val accent = remember(animation.accentHex) { Color(animation.accentHex) }
	val secondary = remember(animation.secondaryHex) { Color(animation.secondaryHex) }
	val effectiveDuration = remember(animation.baseDurationMs, config.speedMultiplier, config.reduceMotion) {
		val scaled = (animation.baseDurationMs / config.speedMultiplier.coerceIn(0.5f, 2.0f)).toInt()
		if (config.reduceMotion) 320 else scaled.coerceIn(600, 1400)
	}

	LaunchedEffect(animation.id, effectiveDuration) {
		if (config.playChime) {
			runCatching {
				val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 20)
				tg.startTone(ToneGenerator.TONE_PROP_BEEP, 80)
				delay(100)
				tg.release()
			}
		}
		progress.animateTo(
			targetValue = 1f,
			animationSpec = tween(durationMillis = effectiveDuration, easing = FastOutSlowInEasing),
		)
		delay(if (config.reduceMotion) 60L else 90L)
		exitAlpha.animateTo(0f, animationSpec = tween(durationMillis = 190, easing = LinearEasing))
		onFinished()
	}

	val p = progress.value
	val titleAlpha = ((p - 0.18f) / 0.45f).coerceIn(0f, 1f)
	val squareShape = remember { RoundedCornerShape(34.dp) }

	Box(
		modifier = Modifier
			.fillMaxSize()
			.alpha(exitAlpha.value)
			.background(Color(0xFF0D0D12))
			.clickable(
				interactionSource = remember { MutableInteractionSource() },
				indication = null,
				onClick = onFinished,
			),
		contentAlignment = Alignment.Center,
	) {
		// Soft static ambient radial glow behind the stationary square (never scales/moves the square)
		if (config.showPurpleGlow) {
			Canvas(modifier = Modifier.fillMaxSize()) {
				val glowRadius = size.minDimension * 0.42f
				val pulseAlpha = 0.16f + 0.12f * sin(p * PI).toFloat()
				drawCircle(
					brush = Brush.radialGradient(
						colors = listOf(
							accent.copy(alpha = pulseAlpha),
							secondary.copy(alpha = pulseAlpha * 0.35f),
							Color.Transparent,
						),
						center = Offset(size.width / 2f, size.height * 0.46f),
						radius = glowRadius,
					),
					radius = glowRadius,
					center = Offset(size.width / 2f, size.height * 0.46f),
				)
			}
		}

		Column(
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.Center,
		) {
			// 100% STATIONARY rounded-square icon frame — ONLY inner contents animate!
			Box(
				modifier = Modifier
					.size(154.dp)
					.clip(squareShape)
					.background(Color(0xFF14121F))
					.border(
						width = 1.6.dp,
						brush = Brush.linearGradient(
							listOf(
								accent.copy(alpha = 0.45f + 0.45f * sin(p * PI).toFloat()),
								secondary.copy(alpha = 0.35f + 0.45f * sin(p * PI).toFloat()),
							),
						),
						shape = squareShape,
					),
				contentAlignment = Alignment.Center,
			) {
				Image(
					painter = painterResource(animation.previewIconRes),
					contentDescription = animation.title,
					contentScale = ContentScale.Crop,
					modifier = Modifier.fillMaxSize(),
				)
				// Inner per-icon bespoke vector motion clipped strictly inside the stationary rounded square
				if (!config.reduceMotion) {
					Canvas(modifier = Modifier.fillMaxSize()) {
						drawInnerIconMotion(animation.id, p, accent, secondary)
						if (config.showParticles) {
							drawInnerSparkles(p, accent, secondary, sakura = animation.id in SAKURA_IDS)
						}
					}
				}
			}

			if (config.showTitleTagline) {
				Spacer(Modifier.height(22.dp))
				Text(
					text = "YoMiTsu",
					color = Color.White,
					fontSize = 30.sp,
					fontWeight = FontWeight.ExtraBold,
					letterSpacing = 1.4.sp,
					modifier = Modifier.alpha(titleAlpha),
				)
				Spacer(Modifier.height(4.dp))
				Text(
					text = "Track • Read • Watch • Enjoy",
					color = Color(0xFFC4A7E7),
					fontSize = 12.5.sp,
					fontWeight = FontWeight.Medium,
					letterSpacing = 1.0.sp,
					modifier = Modifier.alpha(titleAlpha * 0.9f),
				)
			}
		}
	}
}

private val SAKURA_IDS = setOf(
	"digital_neko", "yomitsu_crest", "sakura_reader", "moonlight_dream", "sakura_crescent", "blossom_orbit", "neon_neko",
)

private fun DrawScope.drawInnerIconMotion(id: String, p: Float, accent: Color, secondary: Color) {
	val w = size.width
	val h = size.height
	val cx = w * 0.5f
	val cy = h * 0.5f
	val pulse = sin(p * PI).toFloat()
	val blink = if (p in 0.44f..0.54f) 1f - abs((p - 0.49f) / 0.05f) else 0f

	when (id) {
		"digital_neko" -> {
			// Laptop screen glow + blinking cat eyes + warm lantern pulse
			drawGlow(Offset(w * 0.62f, h * 0.72f), w * 0.34f, accent, 0.24f * pulse)
			drawGlow(Offset(w * 0.78f, h * 0.26f), w * 0.16f, Color(0xFFFDE68A), 0.34f * pulse)
			drawBlinkEyes(Offset(w * 0.46f, h * 0.50f), w * 0.14f, blink, Color(0xFF141020))
			drawFloatingPetals(p, secondary, 4)
		}
		"yomitsu_crest" -> {
			// Rotating sakura ring & pulsing paw glow
			rotate(p * 360f, pivot = Offset(cx, cy)) {
				drawArc(
					color = secondary.copy(alpha = 0.75f * pulse),
					startAngle = 0f,
					sweepAngle = 190f,
					useCenter = false,
					topLeft = Offset(w * 0.14f, h * 0.14f),
					size = Size(w * 0.72f, h * 0.72f),
					style = Stroke(width = w * 0.025f, cap = StrokeCap.Round),
				)
			}
			drawGlow(Offset(cx, cy * 1.05f), w * 0.26f, accent, 0.32f * pulse)
		}
		"laptop_peek" -> {
			// Blinking peeking eyes + rising laptop glow + subtle diagonal shine
			drawGlow(Offset(cx, h * 0.72f), w * 0.38f, secondary, 0.26f * pulse)
			drawBlinkEyes(Offset(cx, h * 0.46f), w * 0.16f, blink, Color(0xFF12101C))
			drawDiagonalSweep(p, secondary.copy(alpha = 0.28f))
		}
		"portal_neko" -> {
			// Swirling concentric portal arcs & floating glowing shards
			for (i in 0..2) {
				val rad = w * (0.24f + i * 0.12f)
				val dir = if (i % 2 == 0) 1f else -1f
				drawArc(
					color = if (i % 2 == 0) accent.copy(alpha = 0.6f * pulse) else secondary.copy(alpha = 0.5f * pulse),
					startAngle = p * 260f * dir + i * 65f,
					sweepAngle = 140f,
					useCenter = false,
					topLeft = Offset(cx - rad, cy - rad),
					size = Size(rad * 2f, rad * 2f),
					style = Stroke(width = w * 0.02f, cap = StrokeCap.Round),
				)
			}
		}
		"cozy_laptop" -> {
			// Soft laptop shimmer, rising steam wisps & warm heart
			drawGlow(Offset(w * 0.46f, h * 0.64f), w * 0.30f, accent, 0.25f * pulse)
			drawSteamWisps(Offset(w * 0.78f, h * 0.58f), p, secondary)
			drawFloatingHeart(Offset(w * 0.72f, h * 0.28f - p * h * 0.12f), w * 0.07f, Color(0xFFF472B6), pulse)
		}
		"midnight_reader" -> {
			// Fluttering book pages glow + warm mug steam
			drawGlow(Offset(w * 0.44f, h * 0.68f), w * 0.34f, accent, 0.26f * pulse)
			drawPageFlipArc(Offset(w * 0.44f, h * 0.70f), w * 0.28f, p, Color(0xFFE9DDFF))
			drawSteamWisps(Offset(w * 0.78f, h * 0.56f), p, Color(0xFFFDE68A))
		}
		"manga_companion" -> {
			// Soft breathing aura + floating Zzz
			drawGlow(Offset(cx, h * 0.52f), w * 0.34f, accent, 0.20f * pulse)
			drawZzz(Offset(w * 0.68f, h * 0.36f), p, secondary)
		}
		"scholar_neko" -> {
			// Glowing stylus sweep arc + sparkling ink dot
			val t = (p * 1.4f).coerceIn(0f, 1f)
			val sx = w * (0.30f + t * 0.38f)
			val sy = h * (0.66f - sin(t * PI).toFloat() * 0.08f)
			drawGlow(Offset(sx, sy), w * 0.14f, secondary, 0.45f * pulse)
			drawCircle(Color.White.copy(alpha = 0.85f * pulse), radius = w * 0.018f, center = Offset(sx, sy))
		}
		"bookmark_cat" -> {
			// Peek glint over the box rim & glowing paw print
			drawBlinkEyes(Offset(cx, h * 0.44f), w * 0.14f, blink, Color(0xFF141122))
			drawGlow(Offset(w * 0.46f, h * 0.72f), w * 0.22f, secondary, 0.34f * pulse)
		}
		"sakura_reader" -> {
			// Drifting pink cherry blossom petals over glowing book pages
			drawFloatingPetals(p, Color(0xFFF472B6), 7)
			drawGlow(Offset(cx, h * 0.70f), w * 0.32f, secondary, 0.22f * pulse)
		}
		"library_neko" -> {
			// Warm reading light beam over open book + floating dust motes
			drawGlow(Offset(cx, h * 0.62f), w * 0.36f, secondary, 0.28f * pulse)
			drawDiagonalSweep(p, Color(0xFFFDE68A).copy(alpha = 0.22f))
		}
		"book_heart" -> {
			// Pulsing floating heart drifting gently upward
			drawFloatingHeart(Offset(w * 0.68f, h * 0.32f - p * h * 0.10f), w * 0.085f, Color(0xFFF472B6), 0.35f + 0.65f * pulse)
			drawGlow(Offset(cx, h * 0.68f), w * 0.32f, accent, 0.20f * pulse)
		}
		"book_nap" -> {
			// Peaceful starry glow + floating Zzz
			drawZzz(Offset(w * 0.66f, h * 0.34f), p, secondary)
			drawGlow(Offset(cx, h * 0.60f), w * 0.30f, accent, 0.22f * pulse)
		}
		"melody_books" -> {
			// Rising floating music notes
			drawMusicNotes(Offset(w * 0.64f, h * 0.50f), p, secondary)
			drawMusicNotes(Offset(w * 0.32f, h * 0.46f), (p + 0.45f) % 1f, accent)
		}
		"night_streamer" -> {
			// Play button pulse + glowing headset ear ring
			drawGlow(Offset(w * 0.68f, h * 0.72f), w * 0.28f, secondary, 0.34f * pulse)
			drawCircle(
				color = secondary.copy(alpha = 0.6f * pulse),
				radius = w * (0.09f + p * 0.14f),
				center = Offset(w * 0.66f, h * 0.74f),
				style = Stroke(width = w * 0.015f),
			)
		}
		"cinematic_neko" -> {
			// CRT horizontal scanline sweep down the retro TV screen
			val scanY = h * (0.28f + p * 0.46f)
			drawRect(
				color = secondary.copy(alpha = 0.35f * pulse),
				topLeft = Offset(w * 0.16f, scanY),
				size = Size(w * 0.68f, h * 0.035f),
			)
			drawGlow(Offset(w * 0.50f, h * 0.14f), w * 0.08f, accent, 0.55f * pulse)
		}
		"drama_night" -> {
			// Sweeping velvet stage spotlight beam
			val spotX = w * (0.22f + p * 0.56f)
			drawGlow(Offset(spotX, h * 0.48f), w * 0.32f, secondary, 0.28f * pulse)
		}
		"gamer_neko" -> {
			// Glowing controller face button pulses + floating heart
			val b = sin(p * PI * 3f).toFloat().coerceAtLeast(0f)
			drawGlow(Offset(w * 0.62f, h * 0.68f), w * 0.14f, secondary, 0.45f * b)
			drawFloatingHeart(Offset(w * 0.80f, h * 0.38f - p * h * 0.14f), w * 0.065f, Color(0xFFF472B6), pulse)
		}
		"audio_neko" -> {
			// Animated neon equalizer bars inside bottom half
			val bars = 9
			val bw = w * 0.035f
			val gap = w * 0.065f
			val startX = cx - (bars - 1) * gap * 0.5f
			for (i in 0 until bars) {
				val amp = (0.3f + 0.7f * abs(sin((p * 6f + i * 0.65f)).toFloat())) * h * 0.16f
				val bx = startX + i * gap - bw * 0.5f
				drawRoundRect(
					color = if (i % 2 == 0) accent.copy(alpha = 0.75f * pulse) else secondary.copy(alpha = 0.78f * pulse),
					topLeft = Offset(bx, h * 0.76f - amp),
					size = Size(bw, amp * 2f * 0.65f),
					cornerRadius = CornerRadius(bw, bw),
				)
			}
		}
		"popcorn_neko" -> {
			// Bouncing popcorn sparkles & soda fizz bubbles
			for (i in 0..5) {
				val fx = w * (0.28f + i * 0.10f)
				val fy = h * (0.64f - ((p + i * 0.14f) % 1f) * 0.36f)
				drawCircle(secondary.copy(alpha = 0.65f * pulse), radius = w * 0.018f, center = Offset(fx, fy))
			}
		}
		"clapper_neko" -> {
			// Crisp white cinema clapper flash diagonal
			drawDiagonalSweep(p, Color.White.copy(alpha = 0.36f * pulse))
			drawGlow(Offset(cx, h * 0.56f), w * 0.28f, secondary, 0.28f * pulse)
		}
		"lo_fi_neko" -> {
			// Subtle warm beat wave + laptop glow
			drawGlow(Offset(w * 0.60f, h * 0.72f), w * 0.32f, secondary, 0.26f * pulse)
			drawMusicNotes(Offset(w * 0.36f, h * 0.34f), p, accent)
		}
		"pocket_neko" -> {
			// Smartphone screen glow ripple
			val r = w * (0.08f + p * 0.26f)
			drawCircle(
				color = secondary.copy(alpha = (1f - p) * 0.65f),
				radius = r,
				center = Offset(w * 0.56f, h * 0.64f),
				style = Stroke(width = w * 0.016f),
			)
		}
		"tablet_companion" -> {
			// Diagonal tablet shimmer sweep + floating heart
			drawDiagonalSweep(p, secondary.copy(alpha = 0.34f))
			drawFloatingHeart(Offset(w * 0.68f, h * 0.26f - p * h * 0.08f), w * 0.065f, Color(0xFFF472B6), pulse)
		}
		"beanbag_neko" -> {
			// Cozy phone glow & subtle breathing ring
			drawGlow(Offset(w * 0.58f, h * 0.62f), w * 0.26f, accent, 0.28f * pulse)
		}
		"paw_phone" -> {
			// Pulsing paw emblem glow & sparkle dots
			drawGlow(Offset(cx, h * 0.66f), w * 0.24f, secondary, 0.38f * pulse)
			drawBlinkEyes(Offset(cx, h * 0.36f), w * 0.14f, blink, Color(0xFF141122))
		}
		"hoodie_scroll" -> {
			// Vertical upward reading scroll shimmer
			val sy = h * (0.78f - p * 0.34f)
			drawRoundRect(
				color = secondary.copy(alpha = 0.30f * pulse),
				topLeft = Offset(w * 0.36f, sy),
				size = Size(w * 0.28f, h * 0.05f),
				cornerRadius = CornerRadius(8f, 8f),
			)
		}
		"stylus_neko" -> {
			// Luminous stylus sketch arc across the tablet
			val sx = w * (0.28f + p * 0.44f)
			val sy = h * (0.74f - sin(p * PI).toFloat() * 0.12f)
			drawGlow(Offset(sx, sy), w * 0.16f, accent, 0.48f * pulse)
			drawCircle(Color.White.copy(alpha = 0.9f * pulse), radius = w * 0.02f, center = Offset(sx, sy))
		}
		"moonlight_dream" -> {
			// Crescent moon sheen + drifting pink petals
			drawArc(
				color = secondary.copy(alpha = 0.58f * pulse),
				startAngle = 110f,
				sweepAngle = 210f * p,
				useCenter = false,
				topLeft = Offset(w * 0.14f, h * 0.14f),
				size = Size(w * 0.72f, h * 0.72f),
				style = Stroke(width = w * 0.024f, cap = StrokeCap.Round),
			)
			drawFloatingPetals(p, Color(0xFFF472B6), 5)
		}
		"shrine_neko" -> {
			// Full moon halo glow behind the Torii gate
			drawGlow(Offset(cx, h * 0.36f), w * 0.36f, Color(0xFFFDE68A), 0.26f * pulse)
			drawFloatingPetals(p, Color(0xFFF472B6), 4)
		}
		"window_neko" -> {
			// Twinkling window stars, gentle curtain shimmer & hot mug steam
			drawGlow(Offset(w * 0.32f, h * 0.28f), w * 0.22f, Color(0xFFC4A7E7), 0.32f * pulse)
			drawGlow(Offset(w * 0.68f, h * 0.28f), w * 0.22f, secondary, 0.30f * (1f - abs(p - 0.5f) * 2f))
			drawSteamWisps(Offset(w * 0.76f, h * 0.58f), p, Color(0xFFFDE68A))
		}
		"cloud_dream" -> {
			// Twinkling hanging stars & dreamy lavender pulse
			drawGlow(Offset(cx, h * 0.64f), w * 0.36f, accent, 0.24f * pulse)
			drawTwinkleStar(Offset(w * 0.22f, h * 0.26f), w * 0.055f, secondary, pulse)
			drawTwinkleStar(Offset(w * 0.78f, h * 0.32f), w * 0.045f, Color.White, 1f - abs(p - 0.5f) * 2f)
		}
		"pagoda_moon" -> {
			// Moon halo + horizontal water reflection ripple
			drawGlow(Offset(w * 0.66f, h * 0.24f), w * 0.26f, secondary, 0.30f * pulse)
			val rippleY = h * (0.76f + (p * 0.10f))
			drawLine(
				color = secondary.copy(alpha = 0.45f * pulse),
				start = Offset(w * 0.20f, rippleY),
				end = Offset(w * 0.80f, rippleY),
				strokeWidth = w * 0.012f,
				cap = StrokeCap.Round,
			)
		}
		"sakura_crescent" -> {
			// Orbiting cherry blossoms around crescent arc
			drawFloatingPetals(p, Color(0xFFF472B6), 6)
			drawGlow(Offset(w * 0.38f, h * 0.44f), w * 0.28f, secondary, 0.22f * pulse)
		}
		"blossom_orbit" -> {
			// Swirling sakura moon wreath arc
			rotate(p * 280f, pivot = Offset(cx, cy)) {
				drawArc(
					color = Color(0xFFF472B6).copy(alpha = 0.55f * pulse),
					startAngle = 40f,
					sweepAngle = 220f,
					useCenter = false,
					topLeft = Offset(w * 0.12f, h * 0.12f),
					size = Size(w * 0.76f, h * 0.76f),
					style = Stroke(width = w * 0.022f, cap = StrokeCap.Round),
				)
			}
		}
		"neon_neko" -> {
			// Neon cat silhouette glow & pulsing play triangle
			drawGlow(Offset(cx, h * 0.52f), w * 0.32f, accent, 0.34f * pulse)
			drawFloatingPetals(p, secondary, 3)
		}
		"silent_night" -> {
			// Guiding star twinkle & soft cat-ear rim glow
			drawTwinkleStar(Offset(w * 0.68f, h * 0.64f), w * 0.09f, secondary, 0.3f + 0.7f * pulse)
			drawGlow(Offset(cx, h * 0.40f), w * 0.30f, accent, 0.22f * pulse)
		}
		else -> {
			drawDiagonalSweep(p, secondary.copy(alpha = 0.26f))
		}
	}
}

private fun DrawScope.drawGlow(center: Offset, radius: Float, color: Color, alpha: Float) {
	if (alpha <= 0.01f) return
	drawCircle(
		brush = Brush.radialGradient(
			colors = listOf(color.copy(alpha = alpha.coerceIn(0f, 1f)), Color.Transparent),
			center = center,
			radius = radius,
		),
		radius = radius,
		center = center,
	)
}

private fun DrawScope.drawBlinkEyes(center: Offset, span: Float, blink: Float, lidColor: Color) {
	if (blink <= 0.05f) return
	val h = span * 0.42f * blink
	drawRoundRect(
		color = lidColor.copy(alpha = 0.86f),
		topLeft = Offset(center.x - span, center.y - h * 0.5f),
		size = Size(span * 0.65f, h),
		cornerRadius = CornerRadius(h, h),
	)
	drawRoundRect(
		color = lidColor.copy(alpha = 0.86f),
		topLeft = Offset(center.x + span * 0.35f, center.y - h * 0.5f),
		size = Size(span * 0.65f, h),
		cornerRadius = CornerRadius(h, h),
	)
}

private fun DrawScope.drawDiagonalSweep(p: Float, color: Color) {
	val offset = (p * 1.6f - 0.3f) * size.width
	val path = Path().apply {
		moveTo(offset - size.width * 0.14f, 0f)
		lineTo(offset + size.width * 0.04f, 0f)
		lineTo(offset - size.width * 0.22f, size.height)
		lineTo(offset - size.width * 0.40f, size.height)
		close()
	}
	drawPath(path, color)
}

private fun DrawScope.drawFloatingPetals(p: Float, color: Color, count: Int) {
	for (i in 0 until count) {
		val x = size.width * ((i * 0.21f + p * 0.38f + sin(p * 4f + i).toFloat() * 0.05f) % 1f)
		val y = size.height * ((i * 0.19f + p * 0.85f) % 1f)
		val rx = size.width * 0.032f
		rotate(p * 120f + i * 35f, pivot = Offset(x, y)) {
			drawOval(
				color = color.copy(alpha = 0.65f * sin(p * PI).toFloat()),
				topLeft = Offset(x - rx, y - rx * 0.55f),
				size = Size(rx * 2f, rx * 1.1f),
			)
		}
	}
}

private fun DrawScope.drawSteamWisps(origin: Offset, p: Float, color: Color) {
	for (i in 0..1) {
		val t = (p + i * 0.45f) % 1f
		val path = Path().apply {
			val bx = origin.x + i * size.width * 0.05f
			val by = origin.y - t * size.height * 0.14f
			moveTo(bx, by)
			cubicTo(bx - size.width * 0.03f, by - size.height * 0.06f, bx + size.width * 0.03f, by - size.height * 0.12f, bx, by - size.height * 0.18f)
		}
		drawPath(path, color = color.copy(alpha = (1f - t) * 0.52f), style = Stroke(width = size.width * 0.016f, cap = StrokeCap.Round))
	}
}

private fun DrawScope.drawPageFlipArc(center: Offset, radius: Float, p: Float, color: Color) {
	val sweep = (p * 140f).coerceIn(0f, 140f)
	drawArc(
		color = color.copy(alpha = 0.55f * sin(p * PI).toFloat()),
		startAngle = 200f,
		sweepAngle = sweep,
		useCenter = false,
		topLeft = Offset(center.x - radius, center.y - radius),
		size = Size(radius * 2f, radius * 2f),
		style = Stroke(width = size.width * 0.018f, cap = StrokeCap.Round),
	)
}

private fun DrawScope.drawFloatingHeart(center: Offset, s: Float, color: Color, alpha: Float) {
	if (alpha <= 0.02f) return
	val path = Path().apply {
		moveTo(center.x, center.y + s * 0.55f)
		cubicTo(center.x - s * 1.15f, center.y - s * 0.15f, center.x - s * 0.55f, center.y - s * 0.95f, center.x, center.y - s * 0.35f)
		cubicTo(center.x + s * 0.55f, center.y - s * 0.95f, center.x + s * 1.15f, center.y - s * 0.15f, center.x, center.y + s * 0.55f)
		close()
	}
	drawPath(path, color.copy(alpha = (alpha * 0.88f).coerceIn(0f, 1f)))
}

private fun DrawScope.drawZzz(origin: Offset, p: Float, color: Color) {
	for (i in 0..2) {
		val t = (p + i * 0.25f) % 1f
		val zx = origin.x + i * size.width * 0.065f
		val zy = origin.y - t * size.height * 0.16f
		val zs = size.width * (0.026f + i * 0.010f)
		val path = Path().apply {
			moveTo(zx, zy)
			lineTo(zx + zs, zy)
			lineTo(zx, zy + zs)
			lineTo(zx + zs, zy + zs)
		}
		drawPath(path, color = color.copy(alpha = (1f - t) * 0.78f), style = Stroke(width = size.width * 0.014f, cap = StrokeCap.Round))
	}
}

private fun DrawScope.drawMusicNotes(origin: Offset, p: Float, color: Color) {
	val nx = origin.x + sin(p * PI * 2f).toFloat() * size.width * 0.04f
	val ny = origin.y - p * size.height * 0.22f
	val alpha = (sin(p * PI).toFloat() * 0.85f).coerceIn(0f, 1f)
	val r = size.width * 0.024f
	drawCircle(color.copy(alpha = alpha), radius = r, center = Offset(nx, ny))
	drawLine(
		color.copy(alpha = alpha),
		start = Offset(nx + r * 0.8f, ny),
		end = Offset(nx + r * 0.8f, ny - r * 3.2f),
		strokeWidth = size.width * 0.014f,
		cap = StrokeCap.Round,
	)
	drawLine(
		color.copy(alpha = alpha),
		start = Offset(nx + r * 0.8f, ny - r * 3.2f),
		end = Offset(nx + r * 2.5f, ny - r * 2.3f),
		strokeWidth = size.width * 0.014f,
		cap = StrokeCap.Round,
	)
}

private fun DrawScope.drawTwinkleStar(center: Offset, radius: Float, color: Color, pulse: Float) {
	val r = radius * (0.65f + 0.35f * pulse)
	val path = Path().apply {
		moveTo(center.x, center.y - r)
		lineTo(center.x + r * 0.26f, center.y - r * 0.26f)
		lineTo(center.x + r, center.y)
		lineTo(center.x + r * 0.26f, center.y + r * 0.26f)
		lineTo(center.x, center.y + r)
		lineTo(center.x - r * 0.26f, center.y + r * 0.26f)
		lineTo(center.x - r, center.y)
		lineTo(center.x - r * 0.26f, center.y - r * 0.26f)
		close()
	}
	drawPath(path, color.copy(alpha = (0.35f + 0.6f * pulse).coerceIn(0f, 1f)))
}

private fun DrawScope.drawInnerSparkles(p: Float, accent: Color, secondary: Color, sakura: Boolean) {
	val pulse = sin(p * PI).toFloat()
	for (i in 0..5) {
		val x = size.width * ((0.18f + i * 0.14f + sin(p * 3f + i).toFloat() * 0.04f).coerceIn(0.08f, 0.92f))
		val y = size.height * ((0.22f + (i * 0.23f) % 0.62f - p * 0.14f).coerceIn(0.08f, 0.92f))
		val c = if (sakura && i % 2 == 0) Color(0xFFF472B6) else if (i % 2 == 0) secondary else accent
		drawCircle(c.copy(alpha = 0.55f * pulse), radius = size.width * (0.010f + (i % 2) * 0.006f), center = Offset(x, y))
	}
}
