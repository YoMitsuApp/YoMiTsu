package io.github.yomitsuapp.desktop.ui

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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.yomitsuapp.desktop.model.DesktopSplashConfig
import io.github.yomitsuapp.desktop.model.DesktopSplashPreset
import io.github.yomitsuapp.desktop.model.EyeBounds
import kotlinx.coroutines.isActive
import org.jetbrains.skia.Image as SkiaImage
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private val WordmarkLetters = listOf('Y', 'o', 'M', 'i', 'T', 's', 'u')

object DesktopResourceImages {
	private val cache = ConcurrentHashMap<String, ImageBitmap>()

	fun load(path: String): ImageBitmap? {
		cache[path]?.let { return it }
		val bytes = Thread.currentThread().contextClassLoader.getResourceAsStream(path)?.use { it.readBytes() }
			?: DesktopResourceImages::class.java.classLoader.getResourceAsStream(path)?.use { it.readBytes() }
			?: return null
		return runCatching {
			SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap().also { cache[path] = it }
		}.getOrNull()
	}

	fun decodeBytes(bytes: ByteArray): ImageBitmap? = runCatching {
		SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
	}.getOrNull()
}

@Composable
fun DesktopSplashOverlay(
	preset: DesktopSplashPreset,
	config: DesktopSplashConfig,
	onFinished: () -> Unit,
	renderAtTimeSec: Float? = null,
) {
	val totalMs = remember(config.durationSeconds, config.reduceMotion) {
		if (config.reduceMotion) 1400 else (config.durationSeconds.coerceIn(6, 10) * 1000)
	}
	val elapsedMs = remember(preset.id, totalMs) { Animatable(0f) }
	val exitAlpha = remember(preset.id) { Animatable(1f) }
	var skipped by remember(preset.id) { mutableStateOf(false) }

	val primaryBmp = remember(preset.imageResource) { DesktopResourceImages.load(preset.imageResource) }
	val secondaryBmp = remember(preset.secondaryImageResource) {
		preset.secondaryImageResource?.let { DesktopResourceImages.load(it) }
	}

	LaunchedEffect(preset.id, totalMs, renderAtTimeSec) {
		if (renderAtTimeSec != null) return@LaunchedEffect
		elapsedMs.animateTo(
			targetValue = totalMs.toFloat(),
			animationSpec = tween(durationMillis = totalMs, easing = LinearEasing),
		)
		if (!skipped) {
			exitAlpha.animateTo(0f, animationSpec = tween(durationMillis = 320, easing = LinearEasing))
			onFinished()
		}
	}

	val tSec = renderAtTimeSec ?: (elapsedMs.value / 1000f)
	val progress = ((tSec * 1000f) / totalMs.toFloat()).coerceIn(0f, 1f)
	val beatIndex = when {
		progress < 0.38f -> 0
		progress < 0.68f -> 1
		else -> 2
	}
	val accent = Color(preset.accentHex)
	val secondary = Color(preset.secondaryHex)
	val bgTop = Color(preset.bgTopHex)
	val bgBottom = Color(preset.bgBottomHex)
	val skipHintAlpha = (0.38f + 0.24f * sin(tSec * 2.2f)).coerceIn(0.24f, 0.78f)
	val motionScale = if (config.reduceMotion) 0.15f else 1f
	val density = LocalDensity.current.density

	Box(
		modifier = Modifier
			.fillMaxSize()
			.alpha(exitAlpha.value)
			.background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
			.clickable(
				interactionSource = remember { MutableInteractionSource() },
				indication = null,
				onClick = {
					if (!skipped) {
						skipped = true
						onFinished()
					}
				},
			),
	) {
		val floatY = sin(tSec * 1.45f) * 10f * motionScale
		val rotY = sin(tSec * 0.85f) * 4.2f * motionScale
		val rotX = cos(tSec * 0.72f) * 2.5f * motionScale
		val zoom = 1.02f + (0.04f * sin(progress * PI).toFloat()) * motionScale

		val hasSwitch = secondaryBmp != null
		val switchT = if (hasSwitch) smoothstep(((progress - 0.42f) / 0.12f).coerceIn(0f, 1f)) else 0f
		val blinkClose = if (config.reduceMotion) 0f else computeNaturalBlink(tSec)

		// Desktop widescreen framing: soft ambient blurred backdrop behind centered portrait hero
		if (primaryBmp != null) {
			Image(
				bitmap = primaryBmp,
				contentDescription = null,
				contentScale = ContentScale.Crop,
				modifier = Modifier.fillMaxSize().alpha(0.26f),
			)
		}
		Box(
			modifier = Modifier
				.fillMaxSize()
				.background(
					Brush.radialGradient(
						listOf(Color.Transparent, bgBottom.copy(alpha = 0.78f), bgBottom.copy(alpha = 0.96f)),
					),
				),
		)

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
			contentAlignment = Alignment.Center,
		) {
			if (primaryBmp != null) {
				Image(
					bitmap = primaryBmp,
					contentDescription = preset.title,
					contentScale = ContentScale.Fit,
					modifier = Modifier
						.fillMaxSize()
						.alpha(if (hasSwitch) (1f - switchT).coerceIn(0f, 1f) else 1f),
				)
			}
			if (secondaryBmp != null && switchT > 0.01f) {
				Image(
					bitmap = secondaryBmp,
					contentDescription = preset.title,
					contentScale = ContentScale.Fit,
					modifier = Modifier
						.fillMaxSize()
						.alpha(switchT.coerceIn(0f, 1f)),
				)
			}
			if (blinkClose > 0.02f && primaryBmp != null) {
				Canvas(modifier = Modifier.fillMaxSize()) {
					drawFitNaturalEyelids(
						imgW = primaryBmp.width.toFloat(),
						imgH = primaryBmp.height.toFloat(),
						leftEye = preset.leftEye,
						rightEye = preset.rightEye,
						blinkClose = blinkClose,
						lidColor = Color(preset.eyelidHex),
						rimColor = secondary.copy(alpha = 0.28f),
					)
				}
			}
		}

		// Ambient glow, vignette, sparkle burst & particles
		Canvas(modifier = Modifier.fillMaxSize()) {
			val w = size.width
			val h = size.height
			if (config.showPurpleGlow) {
				val pulse = 0.18f + 0.08f * sin(tSec * 2.0f)
				drawCircle(
					brush = Brush.radialGradient(
						colors = listOf(accent.copy(alpha = pulse), Color.Transparent),
						center = Offset(w * 0.5f, h * 0.44f),
						radius = minOf(w, h) * 0.65f,
					),
					radius = minOf(w, h) * 0.65f,
					center = Offset(w * 0.5f, h * 0.44f),
				)
			}
			drawRect(
				brush = Brush.verticalGradient(
					0.0f to bgTop.copy(alpha = 0.35f),
					0.24f to Color.Transparent,
					0.62f to Color.Transparent,
					0.88f to bgBottom.copy(alpha = 0.88f),
					1.0f to bgBottom.copy(alpha = 0.97f),
				),
			)
			// Smooth horizontal vignette blending portrait hero edges seamlessly into widescreen #07060E
			drawRect(
				brush = Brush.horizontalGradient(
					0.0f to bgBottom.copy(alpha = 0.96f),
					0.24f to bgBottom.copy(alpha = 0.62f),
					0.36f to Color.Transparent,
					0.64f to Color.Transparent,
					0.76f to bgBottom.copy(alpha = 0.62f),
					1.0f to bgBottom.copy(alpha = 0.96f),
				),
			)
			if (hasSwitch && progress in 0.41f..0.58f) {
				val bt = ((progress - 0.41f) / 0.17f).coerceIn(0f, 1f)
				val alpha = (1f - bt) * 0.9f
				val origin = Offset(w * 0.48f, h * 0.52f)
				for (i in 0 until 18) {
					val ang = (i * 20f + bt * 32f) * PI / 180.0
					val dist = minOf(w, h) * (0.04f + bt * 0.36f)
					drawCircle(
						color = (if (i % 2 == 0) secondary else YoMiTsuColors.Cyan).copy(alpha = alpha),
						radius = 4f + (1f - bt) * 6f,
						center = Offset(
							origin.x + (cos(ang) * dist).toFloat(),
							origin.y + (sin(ang) * dist * 0.82f).toFloat(),
						),
					)
				}
			}
			if (config.showParticles && !config.reduceMotion) {
				drawAmbientParticles(preset.ambientMode, w, h, tSec, accent, secondary)
			}
		}

		// Kinetic Shimmering Typography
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
					reduceMotion = config.reduceMotion || renderAtTimeSec != null,
				)
				AnimatedContent(
					targetState = preset.beatCaptions.getOrElse(beatIndex) { "Track • Read • Watch • Enjoy" },
					transitionSpec = {
						(fadeIn(tween(340)) + slideInVertically { it / 2 }) togetherWith
							(fadeOut(tween(240)) + slideOutVertically { -it / 2 })
					},
					label = "desktopBeatCaption",
				) { caption ->
					Text(
						text = caption,
						color = secondary.copy(alpha = 0.95f),
						fontSize = 14.sp,
						fontWeight = FontWeight.SemiBold,
						letterSpacing = 1.1.sp,
					)
				}
			}
		}

		// Progress bar & Click / Esc skip hint
		Column(
			modifier = Modifier
				.align(Alignment.BottomCenter)
				.padding(bottom = 30.dp)
				.alpha(skipHintAlpha),
			horizontalAlignment = Alignment.CenterHorizontally,
		) {
			Text(
				text = "Click anywhere or press Esc to skip",
				color = Color(0xFFB5A8D1),
				fontSize = 11.5.sp,
				fontWeight = FontWeight.Medium,
			)
			Spacer(Modifier.height(8.dp))
			Box(
				modifier = Modifier
					.clip(RoundedCornerShape(99.dp))
					.background(Color(0x33FFFFFF)),
			) {
				Canvas(modifier = Modifier.height(4.dp).width(220.dp)) {
					drawRoundRect(
						brush = Brush.horizontalGradient(listOf(accent, secondary, YoMiTsuColors.Cyan)),
						size = Size(size.width * progress, size.height),
						cornerRadius = CornerRadius(size.height, size.height),
					)
				}
			}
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
		colors = listOf(Color.White, secondary, YoMiTsuColors.Cyan, Color.White, accent),
		start = Offset(shimmerShift, 0f),
		end = Offset(shimmerShift + 240f, 84f),
	)
	Row(
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(3.dp),
	) {
		WordmarkLetters.forEachIndexed { idx, ch ->
			val threshold = 0.03f + idx * 0.028f
			val entered = progress >= threshold || reduceMotion
			val letterAlpha by animateFloatAsState(if (entered) 1f else 0f, tween(220), label = "dlA$idx")
			val letterScale by animateFloatAsState(
				if (entered) 1f else 0.35f,
				spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessMediumLow),
				label = "dlS$idx",
			)
			val waveY = if (reduceMotion) 0f else sin(tSec * 2.5f + idx * 0.55f) * 4.5f
			Text(
				text = ch.toString(),
				style = TextStyle(
					brush = shimmerBrush,
					fontSize = 42.sp,
					fontWeight = FontWeight.Black,
					letterSpacing = 1.8.sp,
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

@Composable
fun DesktopCyberCatMiniPreview(
	preset: DesktopSplashPreset,
	modifier: Modifier = Modifier,
) {
	val bmp = remember(preset.imageResource) { DesktopResourceImages.load(preset.imageResource) }
	var tSec by remember(preset.id) { mutableFloatStateOf(0f) }

	LaunchedEffect(preset.id) {
		val start = withFrameNanos { it }
		while (isActive) {
			val now = withFrameNanos { it }
			tSec = ((now - start) / 1_000_000_000f) % 8.0f
		}
	}

	Box(modifier = modifier.background(Color(preset.bgTopHex))) {
		if (bmp != null) {
			Image(
				bitmap = bmp,
				contentDescription = preset.title,
				contentScale = ContentScale.Crop,
				modifier = Modifier.fillMaxSize().graphicsLayer {
					scaleX = 1.04f + 0.02f * sin(tSec * 1.4f)
					scaleY = 1.04f + 0.02f * sin(tSec * 1.4f)
				},
			)
		}
		Canvas(modifier = Modifier.fillMaxSize()) {
			drawAmbientParticles(
				preset.ambientMode,
				size.width,
				size.height,
				tSec,
				Color(preset.accentHex),
				Color(preset.secondaryHex),
				mini = true,
			)
		}
	}
}

private fun computeNaturalBlink(tSec: Float): Float {
	val cyc = tSec % 5.8f
	fun pulse(start: Float, dur: Float): Float {
		if (cyc < start || cyc > start + dur) return 0f
		return sin(((cyc - start) / dur) * PI).toFloat()
	}
	return maxOf(pulse(1.9f, 0.21f), pulse(4.4f, 0.19f), pulse(4.68f, 0.18f))
}

private fun DrawScope.drawFitNaturalEyelids(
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
	val scale = minOf(viewW / imgW, viewH / imgH)
	val scaledW = imgW * scale
	val scaledH = imgH * scale
	val offsetX = (viewW - scaledW) * 0.5f
	val offsetY = (viewH - scaledH) * 0.5f
	for (eye in listOf(leftEye, rightEye)) {
		val cx = offsetX + eye.cx * scaledW
		val cy = offsetY + (eye.cy + 0.008f) * scaledH
		val ew = eye.width * scaledW * 1.02f
		val eh = eye.height * scaledH * 1.02f
		val upperH = (eh * 0.90f * blinkClose).coerceAtLeast(0f)
		val lowerH = (eh * 0.24f * blinkClose).coerceAtLeast(0f)
		if (upperH > 1.5f) {
			drawOval(
				brush = Brush.radialGradient(
					0.0f to lidColor.copy(alpha = (0.96f * blinkClose).coerceIn(0f, 0.98f)),
					0.62f to lidColor.copy(alpha = (0.82f * blinkClose).coerceIn(0f, 0.90f)),
					1.0f to Color.Transparent,
					center = Offset(cx, cy - eh * 0.44f + upperH * 0.42f),
					radius = max(ew * 0.56f, upperH * 0.95f),
				),
				topLeft = Offset(cx - ew * 0.54f, cy - eh * 0.48f),
				size = Size(ew * 1.08f, upperH * 1.15f),
			)
		}
		if (lowerH > 1.5f) {
			drawOval(
				brush = Brush.radialGradient(
					0.0f to lidColor.copy(alpha = (0.88f * blinkClose).coerceIn(0f, 0.92f)),
					0.65f to lidColor.copy(alpha = (0.62f * blinkClose).coerceIn(0f, 0.72f)),
					1.0f to Color.Transparent,
					center = Offset(cx, cy + eh * 0.48f - lowerH * 0.4f),
					radius = ew * 0.50f,
				),
				topLeft = Offset(cx - ew * 0.46f, cy + eh * 0.48f - lowerH),
				size = Size(ew * 0.92f, lowerH * 1.08f),
			)
		}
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

private fun DrawScope.drawAmbientParticles(
	mode: String,
	w: Float,
	h: Float,
	tSec: Float,
	accent: Color,
	secondary: Color,
	mini: Boolean = false,
) {
	val n = if (mini) 8 else 28
	when (mode) {
		"rain_cyan", "rain_violet" -> {
			val streakColor = if (mode == "rain_cyan") YoMiTsuColors.Cyan else secondary
			for (i in 0 until n) {
				val rx = ((i * 0.13f + 0.05f) % 1f) * w
				val ry = ((i * 0.19f + tSec * 0.95f) % 1f) * h
				drawLine(
					color = streakColor.copy(alpha = if (mini) 0.28f else 0.36f),
					start = Offset(rx, ry),
					end = Offset(rx - w * 0.015f, ry + h * 0.048f),
					strokeWidth = if (mini) 1.5f else 2.2f,
				)
			}
		}
		"sakura" -> {
			for (i in 0 until n) {
				val px = w * (((i * 0.17f + tSec * 0.05f) % 1f))
				val py = h * (((i * 0.23f + tSec * 0.11f) % 1f))
				drawOval(
					color = YoMiTsuColors.Sakura.copy(alpha = 0.48f),
					topLeft = Offset(px, py),
					size = Size(if (mini) 5f else 12f, if (mini) 3f else 6f),
				)
			}
		}
		"snow_gold", "snow_frost" -> {
			val col = if (mode == "snow_gold") Color(0xFFFCD34D) else Color(0xFFD8F3FF)
			for (i in 0 until n) {
				val sx = w * (((i * 0.15f + sin(tSec * 0.7f + i) * 0.03f) + 1f) % 1f)
				val sy = h * (((i * 0.21f + tSec * (0.045f + (i % 3) * 0.015f)) % 1f))
				drawCircle(
					color = col.copy(alpha = 0.3f + 0.4f * abs(sin(tSec * 1.6f + i))),
					radius = if (mini) 2.2f else (3f + (i % 3) * 2f),
					center = Offset(sx, sy),
				)
			}
		}
		"amoled" -> {
			for (i in 0 until (if (mini) 4 else 12)) {
				val x = w * (((i * 0.23f) % 0.9f) + 0.05f)
				val y = h * (1f - ((i * 0.31f + tSec * 0.035f) % 1f))
				drawCircle(
					color = secondary.copy(alpha = 0.2f + 0.32f * abs(sin(tSec * 1.5f + i))),
					radius = if (mini) 1.5f else 2.8f,
					center = Offset(x, y),
				)
			}
		}
		else -> {
			for (i in 0 until n) {
				val x = w * (((i * 0.173f) % 0.94f + 0.03f) + sin(tSec * 0.45f + i) * 0.02f).coerceIn(0.03f, 0.97f)
				val y = h * (1f - ((i * 0.29f + tSec * (0.04f + (i % 3) * 0.014f)) % 1f))
				val alpha = 0.22f + 0.44f * abs(sin(tSec * 1.8f + i * 0.9f))
				val col = when {
					i % 5 == 0 -> YoMiTsuColors.Cyan
					i % 2 == 0 -> secondary
					else -> accent
				}
				drawCircle(
					color = col.copy(alpha = alpha),
					radius = minOf(w, h) * (if (mini) 0.016f else (0.0035f + (i % 3) * 0.002f)),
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
