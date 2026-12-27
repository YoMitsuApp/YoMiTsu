package io.github.yomitsuapp.yomitsu.core.startup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val ObsidianTop = Color(0xFF07060E)
private val ObsidianBottom = Color(0xFF0D0A1A)
private val FurBlack = Color(0xFF0B0914)
private val FurHighlight = Color(0xFF1A142E)
private val InnerEarViolet = Color(0xFF6D28D9)
private val EyeGlowViolet = Color(0xFFC084FC)
private val AccentPurple = Color(0xFF8B5CF6)
private val AccentBright = Color(0xFFA855F7)

/**
 * Full-screen hardware-accelerated Dark-Purple Cyber-Cat Animated Splash Overlay (`6–10s`).
 *
 * Hosted directly inside `MainActivity` so Room DB, Hilt, and parser registries initialize in
 * parallel underneath at 0ms launch delay. Tap anywhere to skip instantly.
 */
@Composable
fun StartupAnimationOverlay(
	animation: StartupAnimationEntry,
	config: StartupAnimationConfig,
	onFinished: () -> Unit,
) {
	val totalMs = remember(config.durationSeconds, config.reduceMotion) {
		if (config.reduceMotion) 1200 else (config.durationSeconds.coerceIn(6, 10) * 1000)
	}
	val elapsedMs = remember(animation.id, totalMs) { Animatable(0f) }
	val exitAlpha = remember(animation.id) { Animatable(1f) }
	var skipped by remember(animation.id) { androidx.compose.runtime.mutableStateOf(false) }

	LaunchedEffect(animation.id, totalMs) {
		elapsedMs.animateTo(
			targetValue = totalMs.toFloat(),
			animationSpec = tween(durationMillis = totalMs, easing = LinearEasing),
		)
		if (!skipped) {
			exitAlpha.animateTo(0f, animationSpec = tween(durationMillis = 340, easing = LinearEasing))
			onFinished()
		}
	}

	val tSec = elapsedMs.value / 1000f
	val progress = (elapsedMs.value / totalMs.toFloat()).coerceIn(0f, 1f)
	val titleAlpha = ((progress - 0.04f) / 0.14f).coerceIn(0f, 1f)
	val skipHintAlpha = (0.35f + 0.25f * sin(tSec * 2.2f).toFloat()).coerceIn(0.2f, 0.7f)

	Box(
		modifier = Modifier
			.fillMaxSize()
			.alpha(exitAlpha.value)
			.background(
				Brush.verticalGradient(listOf(Color(animation.bgTopHex), Color(animation.bgBottomHex))),
			)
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
		CyberCatSplashCanvas(
			presetId = animation.id,
			accent = Color(animation.accentHex),
			secondary = Color(animation.secondaryHex),
			bgTop = Color(animation.bgTopHex),
			bgBottom = Color(animation.bgBottomHex),
			tSec = tSec,
			progress = progress,
			showGlow = config.showPurpleGlow,
			showParticles = config.showParticles && !config.reduceMotion,
			modifier = Modifier.fillMaxSize(),
		)

		if (config.showTitleTagline) {
			Column(
				modifier = Modifier
					.align(Alignment.BottomCenter)
					.padding(bottom = 78.dp)
					.alpha(titleAlpha),
				horizontalAlignment = Alignment.CenterHorizontally,
				verticalArrangement = Arrangement.spacedBy(4.dp),
			) {
				Text(
					text = "YoMiTsu",
					color = Color.White,
					fontSize = 32.sp,
					fontWeight = FontWeight.ExtraBold,
					letterSpacing = 2.sp,
				)
				Text(
					text = "Track • Read • Watch • Enjoy",
					color = Color(0xFFC084FC),
					fontSize = 13.sp,
					fontWeight = FontWeight.Medium,
					letterSpacing = 1.1.sp,
				)
			}
		}

		// Subtle bottom progress bar + tap-to-skip caption
		Column(
			modifier = Modifier
				.align(Alignment.BottomCenter)
				.padding(bottom = 32.dp)
				.alpha(skipHintAlpha),
			horizontalAlignment = Alignment.CenterHorizontally,
		) {
			Text(
				text = "Tap anywhere to skip",
				color = Color(0xFFA79BC2),
				fontSize = 11.sp,
				fontWeight = FontWeight.Medium,
			)
			Spacer(Modifier.height(6.dp))
			Box(
				modifier = Modifier
					.clip(RoundedCornerShape(99.dp))
					.background(Color(0x33FFFFFF)),
			) {
				Canvas(modifier = Modifier.height(3.dp).width(160.dp)) {
					drawRoundRect(
						color = Color(animation.secondaryHex),
						size = Size(size.width * progress, size.height),
						cornerRadius = CornerRadius(size.height, size.height),
					)
				}
			}
		}
	}
}

/**
 * Self-animating compact mini-preview used inside the 10-preset Splash Screen Studio grid.
 */
@Composable
fun CyberCatMiniPreview(
	entry: StartupAnimationEntry,
	modifier: Modifier = Modifier,
) {
	var tSec by remember(entry.id) { mutableFloatStateOf(0f) }
	LaunchedEffect(entry.id) {
		val start = withFrameNanos { it }
		while (isActive) {
			val now = withFrameNanos { it }
			tSec = ((now - start) / 1_000_000_000f) % 6.5f
		}
	}
	CyberCatSplashCanvas(
		presetId = entry.id,
		accent = Color(entry.accentHex),
		secondary = Color(entry.secondaryHex),
		bgTop = Color(entry.bgTopHex),
		bgBottom = Color(entry.bgBottomHex),
		tSec = tSec,
		progress = (tSec / 6.5f).coerceIn(0f, 1f),
		showGlow = true,
		showParticles = true,
		isMini = true,
		modifier = modifier,
	)
}

@Composable
fun CyberCatSplashCanvas(
	presetId: String,
	accent: Color,
	secondary: Color,
	bgTop: Color,
	bgBottom: Color,
	tSec: Float,
	progress: Float,
	showGlow: Boolean,
	showParticles: Boolean,
	isMini: Boolean = false,
	modifier: Modifier = Modifier,
) {
	Canvas(modifier = modifier) {
		val w = size.width
		val h = size.height
		val cx = w * 0.5f
		val cy = h * if (isMini) 0.52f else 0.44f
		val s = minOf(w, h) * if (isMini) 0.34f else 0.25f

		drawRect(brush = Brush.verticalGradient(listOf(bgTop, bgBottom)))

		if (showGlow) {
			val pulse = 0.22f + 0.08f * sin(tSec * 2.1f).toFloat()
			drawRadialGlow(Offset(cx, cy), s * 2.7f, accent, pulse)
		}

		// Preset-specific cosmic backdrop layer
		drawPresetBackdrop(presetId, cx, cy, s, w, h, tSec, progress, accent, secondary)

		if (showParticles) {
			drawVioletSparkles(w, h, tSec, accent, secondary, count = if (isMini) 10 else 22)
		}

		// Gentle floating bob shared by the cyber-cat across presets
		val bobY = sin(tSec * 1.9f).toFloat() * s * 0.09f

		if (presetId == "book_to_phone") {
			drawBookToPhoneStoryCat(
				cx = cx,
				cy = cy + bobY,
				s = s,
				tSec = tSec,
				progress = progress,
				accent = accent,
				secondary = secondary,
			)
		} else {
			drawCyberCatBase(
				cx = cx,
				cy = cy + bobY,
				s = s,
				tSec = tSec,
				accent = accent,
				secondary = secondary,
				eyeLookX = sin(tSec * 0.9f).toFloat() * 0.14f,
				smirk = (presetId == "abyssal_cat_emblem" || presetId == "amethyst_sakura_drift"),
				leanDeg = sin(tSec * 1.2f).toFloat() * 2.5f,
				showBookGlow = presetId == "starlight_archive" || presetId == "celestial_spirit_scroll",
			)
		}
	}
}

/**
 * Default funny 3-beat choreography ("Book-to-Phone Switch"):
 * - Beat 1 (`0.00–0.36`): Scholarly reading of a glowing open purple book.
 * - Beat 2 (`0.36–0.56`): Pause, mischievous left-right violet eye glance, snap book shut in a
 *   soft purple particle burst, pull out glowing dark-purple smartphone.
 * - Beat 3 (`0.56–1.00`): Lean back comfortably with happy smirk, paw swiping phone screen!
 */
private fun DrawScope.drawBookToPhoneStoryCat(
	cx: Float,
	cy: Float,
	s: Float,
	tSec: Float,
	progress: Float,
	accent: Color,
	secondary: Color,
) {
	fun smooth(x: Float): Float {
		val c = x.coerceIn(0f, 1f)
		return c * c * (3f - 2f * c)
	}

	val beat2 = ((progress - 0.36f) / 0.20f).coerceIn(0f, 1f)
	val beat3 = ((progress - 0.56f) / 0.44f).coerceIn(0f, 1f)

	// Mischievous side-to-side glance during Beat 2
	val eyeLookX = when {
		progress < 0.36f -> sin(tSec * 1.4f).toFloat() * 0.12f
		progress < 0.56f -> sin(beat2 * PI * 3f).toFloat() * 0.55f
		else -> 0f
	}
	val eyeLookY = when {
		progress < 0.36f -> 0.28f // looking down at book
		progress < 0.56f -> 0.0f // looking around mischievously
		else -> 0.24f // cozy eyes down on smartphone
	}
	val leanDeg = when {
		progress < 0.36f -> 4f + sin(tSec * 1.3f).toFloat() * 1.5f // leaning in scholarly
		progress < 0.56f -> 4f * (1f - smooth(beat2))
		else -> -8f * smooth((progress - 0.56f) / 0.14f) + sin(tSec * 1.5f).toFloat() * 1.6f // lounging back!
	}
	val smirk = progress >= 0.54f

	// Draw the sleek obsidian-black cyber-cat (NO glasses, NO ear signal waves)
	drawCyberCatBase(
		cx = cx,
		cy = cy,
		s = s,
		tSec = tSec,
		accent = accent,
		secondary = secondary,
		eyeLookX = eyeLookX,
		eyeLookY = eyeLookY,
		smirk = smirk,
		leanDeg = leanDeg,
		tailCurlBoost = if (progress >= 0.56f) 1.35f else 1.0f,
	)

	// Beat 1 & early Beat 2: Open glowing purple book snapping shut
	if (progress < 0.48f) {
		val closeT = smooth(((progress - 0.40f) / 0.08f).coerceIn(0f, 1f))
		val bookY = cy + s * (0.64f - closeT * 0.08f)
		val bookW = s * (1.24f * (1f - closeT * 0.65f))
		val bookH = s * 0.52f
		val bookAlpha = (1f - smooth(((progress - 0.44f) / 0.04f).coerceIn(0f, 1f))).coerceIn(0f, 1f)

		if (bookAlpha > 0.02f) {
			// Soft upward violet reading glow onto cat's chest & face
			drawRadialGlow(Offset(cx, bookY - s * 0.25f), s * 1.25f, secondary, 0.28f * bookAlpha)

			// Left & right open pages
			val leftPage = Path().apply {
				moveTo(cx, bookY + bookH * 0.25f)
				quadraticTo(cx - bookW * 0.35f, bookY + bookH * 0.08f, cx - bookW * 0.55f, bookY + bookH * 0.16f)
				lineTo(cx - bookW * 0.48f, bookY - bookH * 0.45f)
				quadraticTo(cx - bookW * 0.24f, bookY - bookH * 0.52f, cx, bookY - bookH * 0.35f)
				close()
			}
			val rightPage = Path().apply {
				moveTo(cx, bookY + bookH * 0.25f)
				quadraticTo(cx + bookW * 0.35f, bookY + bookH * 0.08f, cx + bookW * 0.55f, bookY + bookH * 0.16f)
				lineTo(cx + bookW * 0.48f, bookY - bookH * 0.45f)
				quadraticTo(cx + bookW * 0.24f, bookY - bookH * 0.52f, cx, bookY - bookH * 0.35f)
				close()
			}
			drawPath(leftPage, color = Color(0xFF1E1338).copy(alpha = bookAlpha))
			drawPath(rightPage, color = Color(0xFF28184C).copy(alpha = bookAlpha))
			drawPath(leftPage, color = secondary.copy(alpha = 0.8f * bookAlpha), style = Stroke(width = s * 0.032f, join = StrokeJoin.Round))
			drawPath(rightPage, color = secondary.copy(alpha = 0.8f * bookAlpha), style = Stroke(width = s * 0.032f, join = StrokeJoin.Round))

			// Glowing rune/text lines inside book
			for (i in 0..2) {
				val ly = bookY - bookH * (0.20f - i * 0.14f)
				drawLine(secondary.copy(alpha = 0.55f * bookAlpha), Offset(cx - bookW * 0.36f, ly), Offset(cx - bookW * 0.10f, ly + s * 0.02f), strokeWidth = s * 0.024f, cap = StrokeCap.Round)
				drawLine(accent.copy(alpha = 0.55f * bookAlpha), Offset(cx + bookW * 0.10f, ly + s * 0.02f), Offset(cx + bookW * 0.36f, ly), strokeWidth = s * 0.024f, cap = StrokeCap.Round)
			}
		}
	}

	// Book-snap purple particle burst (0.43 – 0.56)
	if (progress in 0.43f..0.58f) {
		val bt = ((progress - 0.43f) / 0.15f).coerceIn(0f, 1f)
		val alpha = (1f - bt) * 0.9f
		val origin = Offset(cx, cy + s * 0.42f)
		for (i in 0 until 12) {
			val ang = (i * 30f + bt * 20f) * PI / 180.0
			val dist = s * (0.15f + bt * 1.15f)
			val px = origin.x + (cos(ang) * dist).toFloat()
			val py = origin.y + (sin(ang) * dist * 0.72).toFloat()
			drawCircle(
				color = (if (i % 2 == 0) secondary else accent).copy(alpha = alpha),
				radius = s * (0.045f * (1f - bt * 0.5f)),
				center = Offset(px, py),
			)
		}
	}

	// Beat 2 end & Beat 3: Glowing dark-purple smartphone + swiping cat paw!
	if (progress >= 0.49f) {
		val pullT = smooth(((progress - 0.49f) / 0.11f).coerceIn(0f, 1f))
		val phoneW = s * 0.46f
		val phoneH = s * 0.78f
		val phoneX = cx + s * (0.10f - pullT * 0.10f)
		val phoneY = cy + s * (1.05f - pullT * 0.46f)

		// Soft purple screen light cast upward onto cat face & whiskers
		drawRadialGlow(Offset(phoneX, phoneY - s * 0.30f), s * 1.25f, secondary, 0.30f * pullT)

		rotate(degrees = -7f + sin(tSec * 1.6f).toFloat() * 1.8f, pivot = Offset(phoneX, phoneY)) {
			// Phone body
			drawRoundRect(
				color = Color(0xFF0E0B1E).copy(alpha = pullT),
				topLeft = Offset(phoneX - phoneW * 0.5f, phoneY - phoneH * 0.5f),
				size = Size(phoneW, phoneH),
				cornerRadius = CornerRadius(s * 0.09f, s * 0.09f),
			)
			drawRoundRect(
				color = secondary.copy(alpha = 0.9f * pullT),
				topLeft = Offset(phoneX - phoneW * 0.5f, phoneY - phoneH * 0.5f),
				size = Size(phoneW, phoneH),
				cornerRadius = CornerRadius(s * 0.09f, s * 0.09f),
				style = Stroke(width = s * 0.032f),
			)
			// Glowing scrolling feed inside smartphone
			val scroll = (beat3 * 5f) % 1f
			for (row in 0..3) {
				val ry = phoneY - phoneH * 0.34f + ((row * 0.24f - scroll * 0.24f + 0.96f) % 0.72f) * phoneH
				drawRoundRect(
					color = (if (row % 2 == 0) accent else secondary).copy(alpha = 0.45f * pullT),
					topLeft = Offset(phoneX - phoneW * 0.34f, ry),
					size = Size(phoneW * 0.68f, phoneH * 0.12f),
					cornerRadius = CornerRadius(s * 0.03f, s * 0.03f),
				)
			}
			// Play triangle glow hint inside phone
			val playPath = Path().apply {
				moveTo(phoneX - s * 0.06f, phoneY - s * 0.08f)
				lineTo(phoneX + s * 0.09f, phoneY)
				lineTo(phoneX - s * 0.06f, phoneY + s * 0.08f)
				close()
			}
			drawPath(playPath, color = Color.White.copy(alpha = 0.85f * pullT))

			// Swiping cute black paw across the smartphone
			val swipeY = phoneY + s * (0.14f - abs(sin(tSec * 3.1f).toFloat()) * 0.26f)
			val pawCenter = Offset(phoneX + phoneW * 0.28f, swipeY)
			drawCircle(FurBlack.copy(alpha = pullT), radius = s * 0.11f, center = pawCenter)
			drawCircle(secondary.copy(alpha = 0.6f * pullT), radius = s * 0.11f, center = pawCenter, style = Stroke(width = s * 0.02f))
			drawCircle(secondary.copy(alpha = 0.75f * pullT), radius = s * 0.038f, center = pawCenter + Offset(0f, s * 0.01f))
		}
	}
}

/**
 * Sleek dark-black cyber-cat silhouette with pointed cat ears, glowing violet eyes, cute whiskers,
 * and slender curving tail — STRICTLY NO glasses/visor and NO signal wave signs above ears.
 */
private fun DrawScope.drawCyberCatBase(
	cx: Float,
	cy: Float,
	s: Float,
	tSec: Float,
	accent: Color,
	secondary: Color,
	eyeLookX: Float = 0f,
	eyeLookY: Float = 0f,
	smirk: Boolean = false,
	leanDeg: Float = 0f,
	tailCurlBoost: Float = 1.0f,
	showBookGlow: Boolean = false,
) {
	val earTwitch = if ((tSec % 3.2f) in 0.0f..0.24f) sin(((tSec % 3.2f) / 0.24f) * PI).toFloat() * 7f else 0f
	val blinkCycle = tSec % 3.8f
	val blinkClose = if (blinkCycle in 3.55f..3.76f) sin(((blinkCycle - 3.55f) / 0.21f) * PI).toFloat() else 0f

	// Slender sinusoidal black cat tail (behind body)
	val tailWave = sin(tSec * 2.4f).toFloat() * s * 0.26f * tailCurlBoost
	val tailPath = Path().apply {
		moveTo(cx + s * 0.36f, cy + s * 0.78f)
		cubicTo(
			cx + s * 1.15f, cy + s * 0.65f,
			cx + s * 1.18f + tailWave * 0.4f, cy - s * 0.10f,
			cx + s * 0.90f + tailWave, cy - s * 0.38f,
		)
	}
	drawPath(tailPath, color = FurBlack, style = Stroke(width = s * 0.13f, cap = StrokeCap.Round))
	drawPath(tailPath, color = accent.copy(alpha = 0.55f), style = Stroke(width = s * 0.032f, cap = StrokeCap.Round))

	rotate(degrees = leanDeg, pivot = Offset(cx, cy + s * 0.55f)) {
		// Torso silhouette
		val bodyPath = Path().apply {
			moveTo(cx - s * 0.46f, cy + s * 0.92f)
			quadraticTo(cx - s * 0.50f, cy + s * 0.30f, cx - s * 0.26f, cy + s * 0.16f)
			lineTo(cx + s * 0.26f, cy + s * 0.16f)
			quadraticTo(cx + s * 0.50f, cy + s * 0.30f, cx + s * 0.46f, cy + s * 0.92f)
			close()
		}
		drawPath(bodyPath, FurBlack)
		drawPath(bodyPath, color = accent.copy(alpha = 0.45f), style = Stroke(width = s * 0.025f))

		// Subtle sleek glowing purple collar trim
		drawLine(
			color = secondary.copy(alpha = 0.85f),
			start = Offset(cx - s * 0.28f, cy + s * 0.23f),
			end = Offset(cx + s * 0.28f, cy + s * 0.23f),
			strokeWidth = s * 0.04f,
			cap = StrokeCap.Round,
		)

		// Left pointed cat ear (no signal waves above!)
		rotate(degrees = -earTwitch, pivot = Offset(cx - s * 0.30f, cy - s * 0.42f)) {
			val leftEar = Path().apply {
				moveTo(cx - s * 0.48f, cy - s * 0.24f)
				lineTo(cx - s * 0.52f, cy - s * 0.86f)
				lineTo(cx - s * 0.10f, cy - s * 0.50f)
				close()
			}
			drawPath(leftEar, FurBlack)
			drawPath(leftEar, accent.copy(alpha = 0.72f), style = Stroke(width = s * 0.028f, join = StrokeJoin.Round))
			val innerLeft = Path().apply {
				moveTo(cx - s * 0.42f, cy - s * 0.34f)
				lineTo(cx - s * 0.44f, cy - s * 0.69f)
				lineTo(cx - s * 0.21f, cy - s * 0.47f)
				close()
			}
			drawPath(innerLeft, InnerEarViolet.copy(alpha = 0.75f))
		}

		// Right pointed cat ear (no signal waves above!)
		rotate(degrees = earTwitch * 0.5f, pivot = Offset(cx + s * 0.30f, cy - s * 0.42f)) {
			val rightEar = Path().apply {
				moveTo(cx + s * 0.48f, cy - s * 0.24f)
				lineTo(cx + s * 0.52f, cy - s * 0.86f)
				lineTo(cx + s * 0.10f, cy - s * 0.50f)
				close()
			}
			drawPath(rightEar, FurBlack)
			drawPath(rightEar, accent.copy(alpha = 0.72f), style = Stroke(width = s * 0.028f, join = StrokeJoin.Round))
			val innerRight = Path().apply {
				moveTo(cx + s * 0.42f, cy - s * 0.34f)
				lineTo(cx + s * 0.44f, cy - s * 0.69f)
				lineTo(cx + s * 0.21f, cy - s * 0.47f)
				close()
			}
			drawPath(innerRight, InnerEarViolet.copy(alpha = 0.75f))
		}

		// Sleek cat head oval
		drawOval(
			color = FurBlack,
			topLeft = Offset(cx - s * 0.54f, cy - s * 0.56f),
			size = Size(s * 1.08f, s * 0.84f),
		)
		drawOval(
			brush = Brush.verticalGradient(listOf(secondary.copy(alpha = 0.78f), accent.copy(alpha = 0.35f))),
			topLeft = Offset(cx - s * 0.54f, cy - s * 0.56f),
			size = Size(s * 1.08f, s * 0.84f),
			style = Stroke(width = s * 0.032f),
		)
		// Subtle forehead highlight tuft (pure fur, NOT glasses or waves)
		drawOval(
			color = FurHighlight,
			topLeft = Offset(cx - s * 0.24f, cy - s * 0.49f),
			size = Size(s * 0.48f, s * 0.16f),
		)

		// Expressive glowing violet eyes (NO glasses, NO visor!)
		val eyeOffsets = listOf(-s * 0.22f, s * 0.22f)
		val eyeBaseY = cy - s * 0.15f
		val eyeW = s * 0.21f
		val eyeH = (s * 0.23f * (1f - blinkClose * 0.9f)).coerceAtLeast(s * 0.025f)
		for (dx in eyeOffsets) {
			val ex = cx + dx
			drawRadialGlow(Offset(ex, eyeBaseY), s * 0.28f, EyeGlowViolet, 0.34f * (1f - blinkClose * 0.6f))
			drawOval(
				color = EyeGlowViolet,
				topLeft = Offset(ex - eyeW * 0.5f, eyeBaseY - eyeH * 0.5f),
				size = Size(eyeW, eyeH),
			)
			if (blinkClose < 0.65f) {
				// Inner deep-violet pupil shifting smoothly with glance
				val px = ex + eyeLookX * eyeW * 0.36f
				val py = eyeBaseY + eyeLookY * eyeH * 0.26f
				drawOval(
					color = Color(0xFF190A2E),
					topLeft = Offset(px - eyeW * 0.18f, py - eyeH * 0.36f),
					size = Size(eyeW * 0.36f, eyeH * 0.72f),
				)
				// Crisp white sparkle glint
				drawCircle(Color.White, radius = s * 0.034f, center = Offset(px - eyeW * 0.16f, py - eyeH * 0.22f))
			}
		}

		// Cute tiny violet nose
		val nose = Path().apply {
			moveTo(cx - s * 0.045f, cy + s * 0.02f)
			lineTo(cx + s * 0.045f, cy + s * 0.02f)
			lineTo(cx, cy + s * 0.07f)
			close()
		}
		drawPath(nose, secondary.copy(alpha = 0.85f))

		// Happy smirk / cute cat mouth
		val mouth = Path().apply {
			if (smirk) {
				moveTo(cx - s * 0.13f, cy + s * 0.11f)
				quadraticTo(cx - s * 0.04f, cy + s * 0.18f, cx, cy + s * 0.08f)
				quadraticTo(cx + s * 0.06f, cy + s * 0.20f, cx + s * 0.15f, cy + s * 0.08f)
			} else {
				moveTo(cx - s * 0.10f, cy + s * 0.11f)
				quadraticTo(cx - s * 0.05f, cy + s * 0.16f, cx, cy + s * 0.09f)
				quadraticTo(cx + s * 0.05f, cy + s * 0.16f, cx + s * 0.10f, cy + s * 0.11f)
			}
		}
		drawPath(mouth, secondary.copy(alpha = 0.9f), style = Stroke(width = s * 0.026f, cap = StrokeCap.Round))

		// Delicate glowing violet whiskers
		val whiskerAlpha = 0.42f
		drawLine(secondary.copy(alpha = whiskerAlpha), Offset(cx - s * 0.42f, cy + s * 0.03f), Offset(cx - s * 0.72f, cy - s * 0.02f), strokeWidth = s * 0.018f, cap = StrokeCap.Round)
		drawLine(secondary.copy(alpha = whiskerAlpha), Offset(cx - s * 0.42f, cy + s * 0.10f), Offset(cx - s * 0.70f, cy + s * 0.14f), strokeWidth = s * 0.018f, cap = StrokeCap.Round)
		drawLine(secondary.copy(alpha = whiskerAlpha), Offset(cx + s * 0.42f, cy + s * 0.03f), Offset(cx + s * 0.72f, cy - s * 0.02f), strokeWidth = s * 0.018f, cap = StrokeCap.Round)
		drawLine(secondary.copy(alpha = whiskerAlpha), Offset(cx + s * 0.42f, cy + s * 0.10f), Offset(cx + s * 0.70f, cy + s * 0.14f), strokeWidth = s * 0.018f, cap = StrokeCap.Round)

		if (showBookGlow) {
			drawRadialGlow(Offset(cx, cy + s * 0.52f), s * 0.95f, secondary, 0.25f)
		}
	}
}

private fun DrawScope.drawPresetBackdrop(
	presetId: String,
	cx: Float,
	cy: Float,
	s: Float,
	w: Float,
	h: Float,
	tSec: Float,
	progress: Float,
	accent: Color,
	secondary: Color,
) {
	when (presetId) {
		"hologram_manga_scroll" -> {
			for (i in 0..4) {
				val drift = ((tSec * 0.22f + i * 0.21f) % 1f)
				val px = w * (0.14f + i * 0.17f)
				val py = h * (0.85f - drift * 0.90f)
				drawRoundRect(
					color = accent.copy(alpha = 0.20f * sin(drift * PI).toFloat()),
					topLeft = Offset(px, py),
					size = Size(s * 0.48f, s * 0.68f),
					cornerRadius = CornerRadius(s * 0.05f, s * 0.05f),
					style = Stroke(width = s * 0.02f),
				)
			}
		}
		"midnight_neon_torii" -> {
			val tw = s * 2.1f
			val ty = cy - s * 0.65f
			drawLine(secondary.copy(alpha = 0.75f), Offset(cx - tw * 0.55f, ty), Offset(cx + tw * 0.55f, ty), strokeWidth = s * 0.08f, cap = StrokeCap.Round)
			drawLine(accent.copy(alpha = 0.65f), Offset(cx - tw * 0.42f, ty + s * 0.28f), Offset(cx + tw * 0.42f, ty + s * 0.28f), strokeWidth = s * 0.05f, cap = StrokeCap.Round)
			drawLine(accent.copy(alpha = 0.55f), Offset(cx - tw * 0.34f, ty), Offset(cx - tw * 0.38f, cy + s * 1.15f), strokeWidth = s * 0.06f)
			drawLine(accent.copy(alpha = 0.55f), Offset(cx + tw * 0.34f, ty), Offset(cx + tw * 0.38f, cy + s * 1.15f), strokeWidth = s * 0.06f)
			drawCircle(secondary.copy(alpha = 0.14f + 0.05f * sin(tSec * 1.5f).toFloat()), radius = s * 1.35f, center = Offset(cx, cy - s * 0.1f))
		}
		"starlight_archive" -> {
			for (i in 0..5) {
				val lx = cx + cos(i * 1.05 + tSec * 0.18).toFloat() * s * 1.65f
				val ly = cy + sin(i * 1.05 + tSec * 0.18).toFloat() * s * 1.15f
				drawLine(accent.copy(alpha = 0.24f), Offset(cx, cy), Offset(lx, ly), strokeWidth = s * 0.015f)
				drawCircle(secondary.copy(alpha = 0.75f), radius = s * 0.04f, center = Offset(lx, ly))
			}
		}
		"amethyst_sakura_drift" -> {
			for (i in 0..10) {
				val px = (w * ((i * 0.13f + tSec * 0.06f) % 1f))
				val py = (h * ((i * 0.19f + tSec * 0.11f) % 1f))
				rotate(tSec * 40f + i * 33f, pivot = Offset(px, py)) {
					drawOval(
						color = secondary.copy(alpha = 0.45f),
						topLeft = Offset(px - s * 0.07f, py - s * 0.035f),
						size = Size(s * 0.14f, s * 0.07f),
					)
				}
			}
		}
		"abyssal_cat_emblem" -> {
			rotate(tSec * 28f, pivot = Offset(cx, cy)) {
				val r = s * 1.48f
				drawArc(
					color = secondary.copy(alpha = 0.70f),
					startAngle = 0f,
					sweepAngle = 210f,
					useCenter = false,
					topLeft = Offset(cx - r, cy - r),
					size = Size(r * 2f, r * 2f),
					style = Stroke(width = s * 0.04f, cap = StrokeCap.Round),
				)
				drawArc(
					color = accent.copy(alpha = 0.55f),
					startAngle = 225f,
					sweepAngle = 100f,
					useCenter = false,
					topLeft = Offset(cx - r, cy - r),
					size = Size(r * 2f, r * 2f),
					style = Stroke(width = s * 0.028f, cap = StrokeCap.Round),
				)
			}
		}
		"eight_world_portal" -> {
			val r = s * 1.62f
			drawCircle(accent.copy(alpha = 0.30f), radius = r, center = Offset(cx, cy), style = Stroke(width = s * 0.022f))
			for (i in 0 until 8) {
				val ang = (i * 45f + tSec * 36f) * PI / 180.0
				val nx = cx + (cos(ang) * r).toFloat()
				val ny = cy + (sin(ang) * r).toFloat()
				drawRadialGlow(Offset(nx, ny), s * 0.22f, secondary, 0.5f)
				drawCircle(Color.White.copy(alpha = 0.9f), radius = s * 0.055f, center = Offset(nx, ny))
			}
		}
		"rainy_neo_rooftop" -> {
			for (i in 0..18) {
				val rx = ((i * 0.09f + 0.04f) % 1f) * w
				val ry = ((i * 0.17f + tSec * 0.85f) % 1f) * h
				drawLine(
					color = secondary.copy(alpha = 0.32f),
					start = Offset(rx, ry),
					end = Offset(rx - s * 0.08f, ry + s * 0.35f),
					strokeWidth = s * 0.015f,
					cap = StrokeCap.Round,
				)
			}
		}
		"celestial_spirit_scroll" -> {
			for (i in 0..2) {
				val rad = s * (1.28f + i * 0.26f)
				rotate(tSec * (22f + i * 9f) * if (i % 2 == 0) 1f else -1f, pivot = Offset(cx, cy)) {
					drawArc(
						color = (if (i == 1) secondary else accent).copy(alpha = 0.45f),
						startAngle = i * 50f,
						sweepAngle = 155f,
						useCenter = false,
						topLeft = Offset(cx - rad, cy - rad * 0.65f),
						size = Size(rad * 2f, rad * 1.3f),
						style = Stroke(width = s * 0.03f, cap = StrokeCap.Round),
					)
				}
			}
		}
		"pure_amoled_obsidian" -> {
			// Intentionally minimal #000000 canvas with subtle pulsing rim behind eyes
			drawRadialGlow(Offset(cx, cy - s * 0.15f), s * 1.4f, accent, 0.12f + 0.06f * sin(tSec * 1.6f).toFloat())
		}
	}
}

private fun DrawScope.drawVioletSparkles(w: Float, h: Float, tSec: Float, accent: Color, secondary: Color, count: Int) {
	for (i in 0 until count) {
		val x = w * (((i * 0.173f) % 0.94f + 0.03f) + sin(tSec * 0.4f + i).toFloat() * 0.025f).coerceIn(0.03f, 0.97f)
		val y = h * ((1f - ((i * 0.29f + tSec * (0.04f + (i % 3) * 0.015f)) % 1f)))
		val alpha = (0.22f + 0.48f * abs(sin(tSec * 1.9f + i * 0.9f).toFloat()))
		drawCircle(
			color = (if (i % 2 == 0) secondary else accent).copy(alpha = alpha),
			radius = minOf(w, h) * (0.004f + (i % 3) * 0.002f),
			center = Offset(x, y),
		)
	}
}

private fun DrawScope.drawRadialGlow(center: Offset, radius: Float, color: Color, alpha: Float) {
	if (alpha <= 0.01f || radius <= 1f) return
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
