package io.github.yomitsuapp.yomitsu.core.startup

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private val CyanGlow = Color(0xFF38BDF8)
private val WordmarkLetters = listOf('Y', 'o', 'M', 'i', 'T', 's', 'u')

@Composable
private fun rememberDecodedImageBitmap(@DrawableRes resId: Int): ImageBitmap? {
	val context = LocalContext.current
	val cached = remember(resId) { SplashBitmapCache.get(resId)?.asImageBitmap() }
	val state by produceState(initialValue = cached, resId) {
		if (value == null) {
			value = withContext(Dispatchers.Default) {
				SplashBitmapCache.get(resId)?.asImageBitmap() ?: runCatching {
					val opts = BitmapFactory.Options().apply {
						inPreferredConfig = Bitmap.Config.ARGB_8888
						inScaled = false
					}
					BitmapFactory.decodeResource(context.resources, resId, opts)?.asImageBitmap()
				}.getOrNull()
			}
		}
	}
	return state
}

/**
 * Full-screen hardware-accelerated **3D/4D Cyber-Cat Animated Splash Overlay** (`6–10s`).
 *
 * - Zero-black-screen launch: calls [onFirstFrameDrawn] as soon as the obsidian backdrop & active
 *   3D cat frame complete layout/draw so Android 12+ `SplashScreen` hands off seamlessly.
 * - Multi-layer 4D depth: subtle `rotationX`/`rotationY` perspective parallax, gentle floating hover,
 *   natural periodic eye blinking (every `2.2–3.5s` including occasional double-blinks),
 *   preset-specific ambient bokeh/rain/sakura/snow particles, and `book_to_phone` cross-fade + burst.
 * - Kinetic Typography: staggered letter-by-letter spring entrance on `YoMiTsu`, continuous
 *   violet-to-cyan metallic shimmer sweep, gentle wave sync, and `AnimatedContent` beat captions.
 */
@Composable
fun StartupAnimationOverlay(
	animation: StartupAnimationEntry,
	config: StartupAnimationConfig,
	onFirstFrameDrawn: () -> Unit = {},
	onFinished: () -> Unit,
) {
	val scope = rememberCoroutineScope()
	val totalMs = remember(config.durationSeconds, config.reduceMotion) {
		// v5.3.9 instant entry target: always <= 1500ms so the main dashboard launches immediately.
		if (config.reduceMotion) 850 else minOf(1400, (config.durationSeconds.coerceAtLeast(1) * 1000).coerceAtMost(1400))
	}
	val elapsedMs = remember(animation.id, totalMs) { Animatable(0f) }
	val exitAlpha = remember(animation.id) { Animatable(1f) }
	var skipped by remember(animation.id) { mutableStateOf(false) }
	var firstFrameSignaled by remember(animation.id) { mutableStateOf(false) }

	val primaryBmp = rememberDecodedImageBitmap(animation.drawableRes)
	val secondaryBmp = animation.secondaryDrawableRes?.let { rememberDecodedImageBitmap(it) }
	val hasPrimary = primaryBmp != null

	LaunchedEffect(animation.id, totalMs) {
		elapsedMs.animateTo(
			targetValue = totalMs.toFloat(),
			animationSpec = tween(durationMillis = totalMs, easing = LinearEasing),
		)
		if (!skipped) {
			exitAlpha.animateTo(0f, animationSpec = tween(durationMillis = 160, easing = LinearEasing))
			onFinished()
		}
	}

	val tSec = elapsedMs.value / 1000f
	val progress = (elapsedMs.value / totalMs.toFloat()).coerceIn(0f, 1f)
	val beatIndex = when {
		progress < 0.38f -> 0
		progress < 0.68f -> 1
		else -> 2
	}
	val accent = Color(animation.accentHex)
	val secondary = Color(animation.secondaryHex)
	val bgTop = Color(animation.bgTopHex)
	val bgBottom = Color(animation.bgBottomHex)
	val skipHintAlpha = (0.34f + 0.24f * sin(tSec * 2.2f).toFloat()).coerceIn(0.20f, 0.72f)
	val motionScale = if (config.reduceMotion) 0.15f else 1f
	val density = LocalDensity.current.density

	Box(
		modifier = Modifier
			.fillMaxSize()
			.alpha(exitAlpha.value)
			.background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
			.onGloballyPositioned {
				if (hasPrimary && !firstFrameSignaled) {
					firstFrameSignaled = true
					onFirstFrameDrawn()
				}
			}
			.drawWithContent {
				drawContent()
				if (hasPrimary && !firstFrameSignaled) {
					firstFrameSignaled = true
					onFirstFrameDrawn()
				}
			}
			.clickable(
				interactionSource = remember { MutableInteractionSource() },
				indication = null,
				onClick = {
					if (!skipped) {
						skipped = true
						scope.launch {
							exitAlpha.animateTo(0f, animationSpec = tween(durationMillis = 140, easing = LinearEasing))
							onFinished()
						}
					}
				},
			),
	) {
		// Layer 1: 4D Perspective 3D Cyber-Cat Hero + Natural Eyelid Blink + Book→Phone Morph
		val floatY = sin(tSec * 1.45f) * 14f * motionScale
		val rotY = sin(tSec * 0.85f) * 4.5f * motionScale
		val rotX = cos(tSec * 0.72f) * 2.8f * motionScale
		val zoom = 1.035f + (0.045f * sin(progress * PI).toFloat()) * motionScale

		// Cross-fade timing for Beat 2 book → phone switch on default preset
		val hasSwitch = secondaryBmp != null
		val switchT = if (hasSwitch) smoothstep(((progress - 0.42f) / 0.12f).coerceIn(0f, 1f)) else 0f
		val blinkClose = if (config.reduceMotion) 0f else computeNaturalBlink(tSec)

		Box(
			modifier = Modifier
				.fillMaxSize()
				.graphicsLayer {
					cameraDistance = 12f * density
					translationY = floatY
					rotationX = rotX
					rotationY = rotY
					scaleX = zoom
					scaleY = zoom
				},
		) {
			if (primaryBmp != null) {
				Image(
					bitmap = primaryBmp,
					contentDescription = animation.title,
					contentScale = ContentScale.Crop,
					modifier = Modifier
						.fillMaxSize()
						.alpha(if (hasSwitch) (1f - switchT).coerceIn(0f, 1f) else 1f),
				)
			}
			if (secondaryBmp != null && switchT > 0.01f) {
				Image(
					bitmap = secondaryBmp,
					contentDescription = animation.title,
					contentScale = ContentScale.Crop,
					modifier = Modifier
						.fillMaxSize()
						.alpha(switchT.coerceIn(0f, 1f)),
				)
			}

			// Exact Crop-mapped Natural Blinking Eyelids (fur-matched obsidian upper/lower lids)
			if (animation.showEyelids && blinkClose > 0.02f && primaryBmp != null) {
				Canvas(modifier = Modifier.fillMaxSize()) {
					drawNaturalEyelids(
						imgW = primaryBmp.width.toFloat(),
						imgH = primaryBmp.height.toFloat(),
						leftEye = animation.leftEye,
						rightEye = animation.rightEye,
						blinkClose = blinkClose,
						lidColor = Color(animation.eyelidHex),
						rimColor = secondary.copy(alpha = 0.25f),
					)
				}
			}
		}

		// Layer 2: Soft Ambient Purple Glow + Switch Particle Burst + Depth Atmospheric Particles
		Canvas(modifier = Modifier.fillMaxSize()) {
			val w = size.width
			val h = size.height

			if (config.showPurpleGlow) {
				val pulse = 0.16f + 0.07f * sin(tSec * 2.0f)
				drawCircle(
					brush = Brush.radialGradient(
						colors = listOf(accent.copy(alpha = pulse), Color.Transparent),
						center = Offset(w * 0.5f, h * 0.42f),
						radius = minOf(w, h) * 0.68f,
					),
					radius = minOf(w, h) * 0.68f,
					center = Offset(w * 0.5f, h * 0.42f),
				)
			}

			// Soft top/bottom vignette keeping kinetic title ultra-legible
			drawRect(
				brush = Brush.verticalGradient(
					0.0f to bgTop.copy(alpha = 0.42f),
					0.24f to Color.Transparent,
					0.62f to Color.Transparent,
					0.88f to bgBottom.copy(alpha = 0.86f),
					1.0f to bgBottom.copy(alpha = 0.96f),
				),
			)

			// Book-to-phone sparkle ring burst at Beat 2
			if (hasSwitch && progress in 0.41f..0.58f) {
				val bt = ((progress - 0.41f) / 0.17f).coerceIn(0f, 1f)
				val alpha = (1f - bt) * 0.88f
				val origin = Offset(w * 0.44f, h * 0.53f)
				for (i in 0 until 16) {
					val ang = (i * 22.5f + bt * 30f) * PI / 180.0
					val dist = minOf(w, h) * (0.04f + bt * 0.34f)
					val px = origin.x + (cos(ang) * dist).toFloat()
					val py = origin.y + (sin(ang) * dist * 0.82f).toFloat()
					drawCircle(
						color = (if (i % 2 == 0) secondary else CyanGlow).copy(alpha = alpha),
						radius = (5f + (1f - bt) * 7f) * density / 2.5f,
						center = Offset(px, py),
					)
				}
			}

			if (config.showParticles && !config.reduceMotion) {
				drawAmbientParticles(
					mode = animation.ambientMode,
					w = w,
					h = h,
					tSec = tSec,
					accent = accent,
					secondary = secondary,
				)
			}
		}

		// Layer 3: Kinetic Typography ("YoMiTsu" staggered spring + metallic shimmer + wave)
		if (config.showTitleTagline) {
			Column(
				modifier = Modifier
					.align(Alignment.BottomCenter)
					.padding(bottom = 86.dp),
				horizontalAlignment = Alignment.CenterHorizontally,
				verticalArrangement = Arrangement.spacedBy(8.dp),
			) {
				KineticYoMiTsuWordmark(
					tSec = tSec,
					progress = progress,
					accent = accent,
					secondary = secondary,
					reduceMotion = config.reduceMotion,
				)
				AnimatedContent(
					targetState = animation.beatCaptions.getOrElse(beatIndex) { "Track • Read • Watch • Enjoy" },
					transitionSpec = {
						(fadeIn(tween(340)) + slideInVertically { it / 2 }) togetherWith
							(fadeOut(tween(240)) + slideOutVertically { -it / 2 })
					},
					label = "splashBeatCaption",
				) { caption ->
					Text(
						text = caption,
						color = secondary.copy(alpha = 0.94f),
						fontSize = 13.5.sp,
						fontWeight = FontWeight.SemiBold,
						letterSpacing = 1.0.sp,
					)
				}
			}
		}

		// Layer 4: Fast glowing progress bar with live percentage & tap-to-skip hint
		Column(
			modifier = Modifier
				.align(Alignment.BottomCenter)
				.padding(bottom = 28.dp)
				.alpha((0.75f + 0.25f * skipHintAlpha).coerceIn(0.6f, 1f)),
			horizontalAlignment = Alignment.CenterHorizontally,
		) {
			Text(
				text = "Hyper-speed loading... ${(progress * 100f).toInt()}%",
				color = Color(0xFFE5DEFF),
				fontSize = 12.sp,
				fontWeight = FontWeight.Bold,
			)
			Spacer(Modifier.height(6.dp))
			Box(
				modifier = Modifier
					.clip(RoundedCornerShape(99.dp))
					.background(Color(0x33FFFFFF)),
			) {
				Canvas(modifier = Modifier.height(5.dp).width(210.dp)) {
					drawRoundRect(
						brush = Brush.horizontalGradient(listOf(CyanGlow, accent, secondary)),
						size = Size(size.width * progress, size.height),
						cornerRadius = CornerRadius(size.height, size.height),
					)
				}
			}
			Spacer(Modifier.height(4.dp))
			Text(
				text = "Tap anywhere to skip",
				color = Color(0x99B5A8D1),
				fontSize = 10.sp,
			)
		}
	}
}

@Composable
private fun KineticYoMiTsuWordmark(
	tSec: Float,
	progress: Float,
	accent: Color,
	secondary: Color,
	reduceMotion: Boolean,
) {
	val shimmerShift = ((tSec * 210f) % 620f) - 180f
	val shimmerBrush = Brush.linearGradient(
		colors = listOf(Color.White, secondary, CyanGlow, Color.White, accent),
		start = Offset(shimmerShift, 0f),
		end = Offset(shimmerShift + 220f, 80f),
	)

	Row(
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(2.dp),
	) {
		WordmarkLetters.forEachIndexed { idx, ch ->
			val threshold = 0.03f + idx * 0.028f
			val entered = progress >= threshold || reduceMotion
			val letterAlpha by animateFloatAsState(
				targetValue = if (entered) 1f else 0f,
				animationSpec = tween(220),
				label = "lA$idx",
			)
			val letterScale by animateFloatAsState(
				targetValue = if (entered) 1f else 0.35f,
				animationSpec = spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessMediumLow),
				label = "lS$idx",
			)
			val waveY = if (reduceMotion) 0f else sin(tSec * 2.5f + idx * 0.55f) * 4.5f
			Text(
				text = ch.toString(),
				style = TextStyle(
					brush = shimmerBrush,
					fontSize = 36.sp,
					fontWeight = FontWeight.Black,
					letterSpacing = 1.6.sp,
				),
				modifier = Modifier.graphicsLayer {
					alpha = letterAlpha
					scaleX = letterScale
					scaleY = letterScale
					translationY = waveY
				},
			)
		}
	}
}

/**
 * Self-animating compact 3D Cyber-Cat card preview for the 15-preset Splash Screen Studio grid.
 */
@Composable
fun CyberCatMiniPreview(
	entry: StartupAnimationEntry,
	modifier: Modifier = Modifier,
) {
	val bmp = rememberDecodedImageBitmap(entry.drawableRes)
	var tSec by remember(entry.id) { mutableFloatStateOf(0f) }
	val density = LocalDensity.current.density

	LaunchedEffect(entry.id) {
		val start = withFrameNanos { it }
		while (isActive) {
			val now = withFrameNanos { it }
			tSec = ((now - start) / 1_000_000_000f) % 8.0f
		}
	}

	val blinkClose = computeNaturalBlink(tSec)
	Box(
		modifier = modifier.background(Color(entry.bgTopHex)),
	) {
		if (bmp != null) {
			Box(
				modifier = Modifier
					.fillMaxSize()
					.graphicsLayer {
						cameraDistance = 10f * density
						scaleX = 1.05f + 0.025f * sin(tSec * 1.4f)
						scaleY = 1.05f + 0.025f * sin(tSec * 1.4f)
						rotationY = sin(tSec * 1.0f) * 4.2f
						rotationX = cos(tSec * 0.9f) * 2.4f
					},
			) {
				Image(
					bitmap = bmp,
					contentDescription = entry.title,
					contentScale = ContentScale.Crop,
					modifier = Modifier.fillMaxSize(),
				)
				if (blinkClose > 0.03f) {
					Canvas(modifier = Modifier.fillMaxSize()) {
						drawNaturalEyelids(
							imgW = bmp.width.toFloat(),
							imgH = bmp.height.toFloat(),
							leftEye = entry.leftEye,
							rightEye = entry.rightEye,
							blinkClose = blinkClose,
							lidColor = Color(entry.eyelidHex),
							rimColor = Color(entry.secondaryHex).copy(alpha = 0.2f),
						)
					}
				}
			}
		}
		Canvas(modifier = Modifier.fillMaxSize()) {
			drawAmbientParticles(
				mode = entry.ambientMode,
				w = size.width,
				h = size.height,
				tSec = tSec,
				accent = Color(entry.accentHex),
				secondary = Color(entry.secondaryHex),
				mini = true,
			)
		}
	}
}

/**
 * Natural organic blinking rhythm: single blink every `2.6s` plus occasional cute double-blink.
 */
private fun computeNaturalBlink(tSec: Float): Float {
	val cyc = tSec % 5.8f
	fun pulse(start: Float, dur: Float): Float {
		if (cyc < start || cyc > start + dur) return 0f
		return sin(((cyc - start) / dur) * PI).toFloat()
	}
	return maxOf(
		pulse(1.9f, 0.21f),
		pulse(4.4f, 0.19f),
		pulse(4.68f, 0.18f), // cute double-blink
	)
}

/**
 * Maps normalized image coordinates accurately through `ContentScale.Crop` so animated eyelids
 * stay pixel-locked onto the cyber-cat's eyes on every screen aspect ratio (phone, foldable, tablet).
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawNaturalEyelids(
	imgW: Float,
	imgH: Float,
	leftEye: EyeBounds,
	rightEye: EyeBounds,
	blinkClose: Float,
	lidColor: Color,
	rimColor: Color,
) {
	val viewW = size.width
	val viewH = size.height
	val scale = max(viewW / imgW, viewH / imgH)
	val scaledW = imgW * scale
	val scaledH = imgH * scale
	val offsetX = (viewW - scaledW) * 0.5f
	val offsetY = (viewH - scaledH) * 0.5f

	for (eye in listOf(leftEye, rightEye)) {
		val cx = offsetX + eye.cx * scaledW
		// Nudge Y anchor slightly down (+0.008) so upper lid tracks the natural lash line cleanly
		val cy = offsetY + (eye.cy + 0.008f) * scaledH
		val ew = eye.width * scaledW * 1.02f
		val eh = eye.height * scaledH * 1.02f
		val upperH = (eh * 0.90f * blinkClose).coerceAtLeast(0f)
		val lowerH = (eh * 0.24f * blinkClose).coerceAtLeast(0f)

		// Soft radial fur-feathered upper eyelid (eliminates flat hard bars on mid-blink frames)
		if (upperH > 1.5f) {
			val upperCenter = Offset(cx, cy - eh * 0.44f + upperH * 0.42f)
			val upperRadius = max(ew * 0.56f, upperH * 0.95f)
			drawOval(
				brush = Brush.radialGradient(
					0.0f to lidColor.copy(alpha = (0.96f * blinkClose).coerceIn(0f, 0.98f)),
					0.62f to lidColor.copy(alpha = (0.82f * blinkClose).coerceIn(0f, 0.90f)),
					1.0f to Color.Transparent,
					center = upperCenter,
					radius = upperRadius,
				),
				topLeft = Offset(cx - ew * 0.54f, cy - eh * 0.48f),
				size = Size(ew * 1.08f, upperH * 1.15f),
			)
		}
		// Soft feathered lower lid rise
		if (lowerH > 1.5f) {
			val lowerCenter = Offset(cx, cy + eh * 0.48f - lowerH * 0.4f)
			drawOval(
				brush = Brush.radialGradient(
					0.0f to lidColor.copy(alpha = (0.88f * blinkClose).coerceIn(0f, 0.92f)),
					0.65f to lidColor.copy(alpha = (0.62f * blinkClose).coerceIn(0f, 0.72f)),
					1.0f to Color.Transparent,
					center = lowerCenter,
					radius = ew * 0.50f,
				),
				topLeft = Offset(cx - ew * 0.46f, cy + eh * 0.48f - lowerH),
				size = Size(ew * 0.92f, lowerH * 1.08f),
			)
		}
		// Subtle curved lash sheen only at peak closure
		if (blinkClose > 0.78f) {
			drawLine(
				color = rimColor.copy(alpha = (blinkClose - 0.5f) * 0.75f),
				start = Offset(cx - ew * 0.30f, cy + eh * 0.12f),
				end = Offset(cx + ew * 0.30f, cy + eh * 0.12f),
				strokeWidth = ew * 0.03f,
			)
		}
	}
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawAmbientParticles(
	mode: String,
	w: Float,
	h: Float,
	tSec: Float,
	accent: Color,
	secondary: Color,
	mini: Boolean = false,
) {
	val n = if (mini) 8 else 24
	when (mode) {
		"rain_cyan", "rain_violet" -> {
			val streakColor = if (mode == "rain_cyan") CyanGlow else secondary
			for (i in 0 until n) {
				val rx = ((i * 0.13f + 0.05f) % 1f) * w
				val ry = ((i * 0.19f + tSec * 0.95f) % 1f) * h
				drawLine(
					color = streakColor.copy(alpha = if (mini) 0.28f else 0.35f),
					start = Offset(rx, ry),
					end = Offset(rx - w * 0.015f, ry + h * 0.048f),
					strokeWidth = if (mini) 1.5f else 2.6f,
				)
			}
		}
		"sakura" -> {
			for (i in 0 until n) {
				val px = w * (((i * 0.17f + tSec * 0.05f) % 1f))
				val py = h * (((i * 0.23f + tSec * 0.11f) % 1f))
				drawOval(
					color = Color(0xFFF472B6).copy(alpha = 0.45f),
					topLeft = Offset(px, py),
					size = Size(if (mini) 6f else 14f, if (mini) 3.5f else 7f),
				)
			}
		}
		"snow_gold", "snow_frost" -> {
			val col = if (mode == "snow_gold") Color(0xFFFCD34D) else Color(0xFFD8F3FF)
			for (i in 0 until n) {
				val sx = w * (((i * 0.15f + sin(tSec * 0.7f + i) * 0.03f) + 1f) % 1f)
				val sy = h * (((i * 0.21f + tSec * (0.045f + (i % 3) * 0.015f)) % 1f))
				drawCircle(
					color = col.copy(alpha = 0.28f + 0.38f * abs(sin(tSec * 1.6f + i))),
					radius = if (mini) 2.2f else (3.5f + (i % 3) * 2.2f),
					center = Offset(sx, sy),
				)
			}
		}
		"amoled" -> {
			for (i in 0 until (if (mini) 4 else 10)) {
				val x = w * (((i * 0.23f) % 0.9f) + 0.05f)
				val y = h * (1f - ((i * 0.31f + tSec * 0.035f) % 1f))
				drawCircle(
					color = secondary.copy(alpha = 0.18f + 0.32f * abs(sin(tSec * 1.5f + i))),
					radius = if (mini) 1.6f else 3.2f,
					center = Offset(x, y),
				)
			}
		}
		else -> {
			for (i in 0 until n) {
				val x = w * (((i * 0.173f) % 0.94f + 0.03f) + sin(tSec * 0.45f + i) * 0.02f).coerceIn(0.03f, 0.97f)
				val y = h * (1f - ((i * 0.29f + tSec * (0.04f + (i % 3) * 0.014f)) % 1f))
				val alpha = 0.20f + 0.45f * abs(sin(tSec * 1.8f + i * 0.9f))
				val col = when {
					i % 5 == 0 -> CyanGlow
					i % 2 == 0 -> secondary
					else -> accent
				}
				drawCircle(
					color = col.copy(alpha = alpha),
					radius = minOf(w, h) * (if (mini) 0.016f else (0.004f + (i % 3) * 0.002f)),
					center = Offset(x, y),
				)
			}
		}
	}
}

private fun smoothstep(x: Float): Float {
	val c = x.coerceIn(0f, 1f)
	return c * c * (3f - 2f * c)
}
