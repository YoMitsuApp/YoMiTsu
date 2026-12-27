package io.github.yomitsuapp.yomitsu.core.ui.widgets

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.preference.PreferenceManager
import io.github.yomitsuapp.yomitsu.core.prefs.AppSettings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Ultra-lightweight, hardware-accelerated, touch-transparent ambient overlay anchored above the
 * floating bottom navigation pill and detached circular Discussion button across all 8 panels.
 *
 * Uses strictly pre-allocated primitive `FloatArray` particle pools and reused `Path` / `Paint`
 * objects (zero per-frame heap allocations, `< 0.3ms` frame budget). Automatically pauses when the
 * host pauses, detaches, hides, or when all three independent toggles are turned off.
 */
class NavAmbientOverlayView @JvmOverloads constructor(
	context: Context,
	attrs: AttributeSet? = null,
) : View(context, attrs), SharedPreferences.OnSharedPreferenceChangeListener {

	private val density = resources.displayMetrics.density
	private fun dp(v: Float): Float = v * density

	private val prefs: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)

	private var snowEnabled = prefs.getBoolean(AppSettings.KEY_NAV_ANIM_SNOW, true)
	private var circuitEnabled = prefs.getBoolean(AppSettings.KEY_NAV_ANIM_CIRCUIT, true)
	private var rabbitEnabled = prefs.getBoolean(AppSettings.KEY_NAV_ANIM_RABBIT, true)
	private var isPaused = false
	private var isWindowVisible = true

	// Target bounds in WINDOW coordinates (converted to local canvas coords on measure/update)
	private val pillWindowRect = RectF()
	private val circleWindowRect = RectF()
	private var portalWindowX = 0f
	private var hasWindowBounds = false

	// Local canvas coordinates (updated without allocating)
	private val pillRect = RectF()
	private val circleRect = RectF()
	private val tmpWindowLoc = IntArray(2)
	private var lastWinLocX = Int.MIN_VALUE
	private var lastWinLocY = Int.MIN_VALUE
	private var portalLocalX = 0f
	private var hasLocalBounds = false

	// Brand colors (default midnight purple + cyan)
	private var accentColor = Color.parseColor("#8B5CF6")
	private var secondaryColor = Color.parseColor("#38BDF8")

	// Pre-allocated snowfall pools (strictly within 96dp band above nav bar)
	private val snowX = FloatArray(SNOW_COUNT)
	private val snowY = FloatArray(SNOW_COUNT)
	private val snowVy = FloatArray(SNOW_COUNT)
	private val snowVx = FloatArray(SNOW_COUNT)
	private val snowR = FloatArray(SNOW_COUNT)
	private val snowAlpha = FloatArray(SNOW_COUNT)
	private val snowPhase = FloatArray(SNOW_COUNT)
	private var snowSeeded = false

	// Accumulated rim snow-cap height buckets (dp-scaled pixels)
	private val pillCap = FloatArray(PILL_CAP_BUCKETS)
	private val circleCap = FloatArray(CIRCLE_CAP_BUCKETS)

	// Reused paths & measures for circuit border + bridge + pulses
	private val pillTopPath = Path()
	private val pillBotPath = Path()
	private val pillOutlinePath = Path()
	private val bridgePath = Path()
	private val circlePath = Path()
	private val pulsePath = Path()
	private val snowCapPath = Path()
	private val rabbitPath = Path()

	private val pillTopMeasure = PathMeasure()
	private val pillBotMeasure = PathMeasure()
	private val bridgeMeasure = PathMeasure()
	private val circleMeasure = PathMeasure()
	private var circuitDirty = true

	// Reused paints
	private val snowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		style = Paint.Style.FILL
		color = Color.WHITE
	}
	private val capPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		style = Paint.Style.FILL
		color = Color.argb(242, 248, 250, 255)
	}
	private val capShadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		style = Paint.Style.STROKE
		strokeCap = Paint.Cap.ROUND
		strokeWidth = dp(1.4f)
		color = Color.argb(145, 196, 222, 255)
	}
	private val circuitBasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		style = Paint.Style.STROKE
		strokeCap = Paint.Cap.ROUND
		strokeJoin = Paint.Join.ROUND
		strokeWidth = dp(1.3f)
	}
	private val circuitGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		style = Paint.Style.STROKE
		strokeCap = Paint.Cap.ROUND
		strokeJoin = Paint.Join.ROUND
		strokeWidth = dp(5.5f)
	}
	private val circuitMidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		style = Paint.Style.STROKE
		strokeCap = Paint.Cap.ROUND
		strokeJoin = Paint.Join.ROUND
		strokeWidth = dp(2.3f)
	}
	private val circuitCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		style = Paint.Style.STROKE
		strokeCap = Paint.Cap.ROUND
		strokeJoin = Paint.Join.ROUND
		strokeWidth = dp(1.1f)
		color = Color.argb(235, 240, 252, 255)
	}
	private val nodePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		style = Paint.Style.FILL
	}
	private val rabbitShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		style = Paint.Style.FILL
		color = Color.argb(72, 10, 12, 24)
	}
	private val rabbitBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		style = Paint.Style.FILL
		color = Color.argb(252, 250, 251, 255)
	}
	private val rabbitOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		style = Paint.Style.STROKE
		strokeWidth = dp(0.9f)
		color = Color.argb(110, 180, 196, 225)
	}
	private val rabbitEarPinkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		style = Paint.Style.FILL
		color = Color.argb(165, 244, 144, 188)
	}
	private val rabbitEyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		style = Paint.Style.FILL
		color = Color.argb(235, 38, 28, 56)
	}

	private var animTime = 0f
	private var lastFrameMs = 0L
	private val bridgePos = FloatArray(2)
	private val pillRightPos = FloatArray(2)

	init {
		isClickable = false
		isFocusable = false
		importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
		// Pre-seed a soft starter snow cap so snow looks cozy immediately on launch
		for (i in pillCap.indices) {
			val edge = i.toFloat() / (pillCap.size - 1).coerceAtLeast(1)
			val shoulder = sin(edge * PI).toFloat()
			pillCap[i] = dp(1.8f + shoulder * 2.4f)
		}
		for (i in circleCap.indices) {
			val edge = i.toFloat() / (circleCap.size - 1).coerceAtLeast(1)
			val crown = sin(edge * PI).toFloat()
			circleCap[i] = dp(1.5f + crown * 2.8f)
		}
		refreshColors()
	}

	override fun onTouchEvent(event: MotionEvent?): Boolean = false

	override fun onAttachedToWindow() {
		super.onAttachedToWindow()
		prefs.registerOnSharedPreferenceChangeListener(this)
		snowEnabled = prefs.getBoolean(AppSettings.KEY_NAV_ANIM_SNOW, true)
		circuitEnabled = prefs.getBoolean(AppSettings.KEY_NAV_ANIM_CIRCUIT, true)
		rabbitEnabled = prefs.getBoolean(AppSettings.KEY_NAV_ANIM_RABBIT, true)
		lastFrameMs = 0L
		scheduleNextIfActive()
	}

	override fun onDetachedFromWindow() {
		prefs.unregisterOnSharedPreferenceChangeListener(this)
		lastFrameMs = 0L
		super.onDetachedFromWindow()
	}

	override fun onWindowVisibilityChanged(visibility: Int) {
		super.onWindowVisibilityChanged(visibility)
		isWindowVisible = visibility == VISIBLE
		if (isWindowVisible) {
			lastFrameMs = 0L
			scheduleNextIfActive()
		}
	}

	override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
		when (key) {
			AppSettings.KEY_NAV_ANIM_SNOW -> snowEnabled = prefs.getBoolean(key, true)
			AppSettings.KEY_NAV_ANIM_CIRCUIT -> circuitEnabled = prefs.getBoolean(key, true)
			AppSettings.KEY_NAV_ANIM_RABBIT -> rabbitEnabled = prefs.getBoolean(key, true)
			else -> return
		}
		lastFrameMs = 0L
		if (anyEffectEnabled()) {
			scheduleNextIfActive()
		} else {
			invalidate()
		}
	}

	fun pause() {
		isPaused = true
		lastFrameMs = 0L
	}

	fun resume() {
		isPaused = false
		lastFrameMs = 0L
		scheduleNextIfActive()
	}

	fun setBrandColors(accent: Int, secondary: Int) {
		if (accentColor == accent && secondaryColor == secondary) return
		accentColor = accent
		secondaryColor = secondary
		refreshColors()
		invalidate()
	}

	private fun refreshColors() {
		circuitBasePaint.color = withAlpha(accentColor, 118)
		circuitGlowPaint.color = withAlpha(accentColor, 76)
		circuitMidPaint.color = withAlpha(secondaryColor, 228)
		nodePaint.color = withAlpha(secondaryColor, 235)
	}

	/**
	 * Supplies exact pill, detached Discussion circle, and Portal center-X in WINDOW coordinates.
	 */
	fun updateAnchorWindowBounds(pill: RectF, circle: RectF, portalX: Float) {
		if (pill.width() <= 0f || pill.height() <= 0f) return
		pillWindowRect.set(pill)
		circleWindowRect.set(circle)
		portalWindowX = portalX
		hasWindowBounds = true
		syncLocalBounds()
		scheduleNextIfActive()
	}

	/**
	 * Supplies exact pill, detached Discussion circle, and Portal center-X already in LOCAL coords.
	 */
	fun updateAnchorLocalBounds(pill: RectF, circle: RectF, portalX: Float) {
		if (pill.width() <= 0f || pill.height() <= 0f) return
		pillRect.set(pill)
		circleRect.set(circle)
		portalLocalX = portalX
		hasWindowBounds = false
		hasLocalBounds = true
		circuitDirty = true
		if (!snowSeeded) seedSnow()
		scheduleNextIfActive()
	}

	override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
		super.onLayout(changed, left, top, right, bottom)
		if (hasWindowBounds) {
			syncLocalBounds()
		} else if (!hasLocalBounds && width > 0 && height > 0) {
			applyFallbackBounds()
		}
	}

	private fun syncLocalBounds() {
		if (width <= 0 || height <= 0 || !hasWindowBounds) return
		getLocationInWindow(tmpWindowLoc)
		val ox = tmpWindowLoc[0].toFloat()
		val oy = tmpWindowLoc[1].toFloat()
		lastWinLocX = tmpWindowLoc[0]
		lastWinLocY = tmpWindowLoc[1]
		pillRect.set(
			pillWindowRect.left - ox,
			pillWindowRect.top - oy,
			pillWindowRect.right - ox,
			pillWindowRect.bottom - oy,
		)
		circleRect.set(
			circleWindowRect.left - ox,
			circleWindowRect.top - oy,
			circleWindowRect.right - ox,
			circleWindowRect.bottom - oy,
		)
		portalLocalX = portalWindowX - ox
		hasLocalBounds = true
		circuitDirty = true
		if (!snowSeeded) seedSnow()
	}

	private fun applyFallbackBounds() {
		val h = height.toFloat()
		val w = width.toFloat()
		val pillH = dp(56f)
		val circleD = dp(50f)
		val marginBottom = dp(10f)
		val marginSide = dp(12f)
		val gap = dp(8f)
		val right = w - marginSide
		circleRect.set(right - circleD, h - marginBottom - (pillH + circleD) / 2f, right, h - marginBottom - (pillH - circleD) / 2f)
		pillRect.set(marginSide, h - marginBottom - pillH, circleRect.left - gap, h - marginBottom)
		portalLocalX = pillRect.centerX()
		hasLocalBounds = true
		circuitDirty = true
		if (!snowSeeded) seedSnow()
	}

	private fun rebuildCircuitPaths() {
		val r = min(dp(28f), pillRect.height() / 2f)
		val inset = dp(0.6f)
		val pl = pillRect.left + inset
		val pt = pillRect.top + inset
		val pr = pillRect.right - inset
		val pb = pillRect.bottom - inset
		val pmY = (pt + pb) / 2f

		pillOutlinePath.reset()
		pillOutlinePath.addRoundRect(pl, pt, pr, pb, r, r, Path.Direction.CW)

		// Upper branch flowing LEFT -> RIGHT
		pillTopPath.reset()
		pillTopPath.moveTo(pl, pmY)
		pillTopPath.quadTo(pl, pt, pl + r, pt)
		pillTopPath.lineTo(pr - r, pt)
		pillTopPath.quadTo(pr, pt, pr, pmY)

		// Lower branch flowing LEFT -> RIGHT
		pillBotPath.reset()
		pillBotPath.moveTo(pl, pmY)
		pillBotPath.quadTo(pl, pb, pl + r, pb)
		pillBotPath.lineTo(pr - r, pb)
		pillBotPath.quadTo(pr, pb, pr, pmY)

		// Bridge connecting pill right edge -> detached Discussion circle left edge
		bridgePath.reset()
		if (circleRect.width() > 0f) {
			val cl = circleRect.left + inset
			val cMidY = circleRect.centerY()
			val midX = (pr + cl) * 0.5f
			bridgePath.moveTo(pr, pmY)
			bridgePath.lineTo(midX, pmY)
			bridgePath.lineTo(midX, cMidY)
			bridgePath.lineTo(cl, cMidY)
		}

		// Discussion circle outline starting from 9 o'clock (where bridge connects!)
		circlePath.reset()
		if (circleRect.width() > 0f) {
			circlePath.addArc(
				circleRect.left + inset,
				circleRect.top + inset,
				circleRect.right - inset,
				circleRect.bottom - inset,
				180f,
				360f,
			)
		}

		pillTopMeasure.setPath(pillTopPath, false)
		pillBotMeasure.setPath(pillBotPath, false)
		bridgeMeasure.setPath(bridgePath, false)
		circleMeasure.setPath(circlePath, false)
		circuitDirty = false
	}

	private fun seedSnow() {
		val bandTop = (min(pillRect.top, if (circleRect.width() > 0f) circleRect.top else pillRect.top) - dp(96f)).coerceAtLeast(0f)
		val bandBottom = pillRect.top.coerceAtLeast(bandTop + dp(24f))
		val minX = pillRect.left - dp(6f)
		val maxX = if (circleRect.width() > 0f) circleRect.right + dp(6f) else pillRect.right + dp(6f)
		val spanX = (maxX - minX).coerceAtLeast(dp(40f))
		for (i in 0 until SNOW_COUNT) {
			snowX[i] = minX + Random.nextFloat() * spanX
			snowY[i] = bandTop + Random.nextFloat() * (bandBottom - bandTop)
			snowVy[i] = dp(18f + Random.nextFloat() * 24f)
			snowVx[i] = dp(-6f + Random.nextFloat() * 12f)
			snowR[i] = dp(1.2f + Random.nextFloat() * 2.1f)
			snowAlpha[i] = 0.35f + Random.nextFloat() * 0.58f
			snowPhase[i] = Random.nextFloat() * (2f * PI.toFloat())
		}
		snowSeeded = true
	}

	private fun anyEffectEnabled(): Boolean = snowEnabled || circuitEnabled || rabbitEnabled

	private fun scheduleNextIfActive() {
		if (!isPaused && isWindowVisible && anyEffectEnabled() && isAttachedToWindow) {
			postInvalidateOnAnimation()
		}
	}

	override fun onDraw(canvas: Canvas) {
		super.onDraw(canvas)
		if (hasWindowBounds && width > 0 && height > 0) {
			// Guard against Compose AndroidView inset/layout timing shifts (zero allocations)
			getLocationInWindow(tmpWindowLoc)
			if (!hasLocalBounds || tmpWindowLoc[0] != lastWinLocX || tmpWindowLoc[1] != lastWinLocY) {
				syncLocalBounds()
			}
		} else if (!hasLocalBounds && width > 0 && height > 0) {
			applyFallbackBounds()
		}
		if (!hasLocalBounds || !anyEffectEnabled()) return
		if (circuitDirty) rebuildCircuitPaths()

		val now = SystemClock.uptimeMillis()
		val dt = if (lastFrameMs == 0L) 0.016f else ((now - lastFrameMs) / 1000f).coerceIn(0.001f, 0.05f)
		lastFrameMs = now
		animTime += dt

		if (snowEnabled) {
			updateAndDrawSnow(canvas, dt)
		}
		if (circuitEnabled) {
			drawNeonCircuit(canvas)
		}
		if (rabbitEnabled) {
			drawJadeRabbit(canvas)
		}

		scheduleNextIfActive()
	}

	private fun updateAndDrawSnow(canvas: Canvas, dt: Float) {
		val minX = pillRect.left - dp(6f)
		val hasCircle = circleRect.width() > 0f
		val maxX = if (hasCircle) circleRect.right + dp(6f) else pillRect.right + dp(6f)
		val spanX = (maxX - minX).coerceAtLeast(dp(40f))
		val refTop = min(pillRect.top, if (hasCircle) circleRect.top else pillRect.top)
		val bandTop = (refTop - dp(96f)).coerceAtLeast(0f)
		val fadeBand = dp(18f)

		// Gentle melt so caps stay soft and cozy without burying icons
		val minPillBase = dp(2.0f)
		val maxPillCap = dp(5.2f)
		for (i in pillCap.indices) {
			val edge = i.toFloat() / (pillCap.size - 1).coerceAtLeast(1)
			val targetBase = minPillBase + sin(edge * PI).toFloat() * dp(1.6f)
			pillCap[i] += (targetBase - pillCap[i]) * (dt * 0.25f)
		}
		for (i in circleCap.indices) {
			val edge = i.toFloat() / (circleCap.size - 1).coerceAtLeast(1)
			val targetBase = dp(1.6f) + sin(edge * PI).toFloat() * dp(2.0f)
			circleCap[i] += (targetBase - circleCap[i]) * (dt * 0.25f)
		}

		for (i in 0 until SNOW_COUNT) {
			snowPhase[i] += dt * 1.4f
			val sway = sin(snowPhase[i]) * dp(6f) * dt
			snowX[i] += snowVx[i] * dt + sway
			snowY[i] += snowVy[i] * dt

			if (snowX[i] < minX) snowX[i] = maxX
			else if (snowX[i] > maxX) snowX[i] = minX

			// Landing check strictly on pill top rim or Discussion circle crown
			val x = snowX[i]
			val y = snowY[i]
			val landedOnPill = x >= pillRect.left + dp(8f) && x <= pillRect.right - dp(8f) && y >= pillRect.top - dp(1f)
			val landedOnCircle = hasCircle && x >= circleRect.left + dp(4f) && x <= circleRect.right - dp(4f) && y >= circleRect.top - dp(1f)
			if (landedOnPill) {
				val frac = ((x - pillRect.left) / pillRect.width().coerceAtLeast(1f)).coerceIn(0f, 1f)
				val b = (frac * (pillCap.size - 1)).toInt()
				pillCap[b] = (pillCap[b] + dp(0.55f)).coerceAtMost(maxPillCap)
				respawnFlake(i, minX, spanX, bandTop)
				continue
			} else if (landedOnCircle) {
				val frac = ((x - circleRect.left) / circleRect.width().coerceAtLeast(1f)).coerceIn(0f, 1f)
				val b = (frac * (circleCap.size - 1)).toInt()
				circleCap[b] = (circleCap[b] + dp(0.65f)).coerceAtMost(dp(5.4f))
				respawnFlake(i, minX, spanX, bandTop)
				continue
			} else if (y > refTop + dp(4f)) {
				respawnFlake(i, minX, spanX, bandTop)
				continue
			}

			val topFade = ((y - bandTop) / fadeBand).coerceIn(0f, 1f)
			snowPaint.alpha = (snowAlpha[i] * topFade * 255f).toInt().coerceIn(0, 255)
			canvas.drawCircle(x, y, snowR[i], snowPaint)
		}

		// Draw soft scalloped snow cap along top rim of floating pill
		drawSnowCap(canvas, pillRect.left + dp(18f), pillRect.right - dp(18f), pillRect.top + dp(1.5f), pillCap)
		if (hasCircle) {
			drawSnowCap(canvas, circleRect.left + dp(7f), circleRect.right - dp(7f), circleRect.top + dp(2.0f), circleCap)
		}
	}

	private fun respawnFlake(i: Int, minX: Float, spanX: Float, bandTop: Float) {
		snowX[i] = minX + Random.nextFloat() * spanX
		snowY[i] = bandTop + Random.nextFloat() * dp(10f)
		snowVy[i] = dp(18f + Random.nextFloat() * 24f)
	}

	private fun drawSnowCap(canvas: Canvas, startX: Float, endX: Float, baseY: Float, buckets: FloatArray) {
		val count = buckets.size
		if (count < 2 || endX <= startX) return
		val step = (endX - startX) / (count - 1)
		snowCapPath.reset()
		snowCapPath.moveTo(startX, baseY + dp(1.5f))
		for (i in 0 until count) {
			val x = startX + i * step
			val taper = sin((i.toFloat() / (count - 1)) * PI).toFloat()
			val h = buckets[i] * (0.28f + 0.72f * taper)
			val y = baseY - h
			if (i == 0) {
				snowCapPath.lineTo(x, y)
			} else {
				val prevX = startX + (i - 1) * step
				val prevTaper = sin(((i - 1).toFloat() / (count - 1)) * PI).toFloat()
				val prevY = baseY - buckets[i - 1] * (0.28f + 0.72f * prevTaper)
				val midX = (prevX + x) * 0.5f
				snowCapPath.quadTo(prevX, prevY, midX, (prevY + y) * 0.5f)
			}
		}
		snowCapPath.lineTo(endX, baseY + dp(1.5f))
		// Gently scalloped underside hugging the nav rim
		snowCapPath.quadTo((startX + endX) * 0.5f, baseY + dp(0.6f), startX, baseY + dp(1.5f))
		snowCapPath.close()
		canvas.drawPath(snowCapPath, capPaint)
		canvas.drawPath(snowCapPath, capShadePaint)
	}

	private fun drawNeonCircuit(canvas: Canvas) {
		// Subtle static glowing outline hugging the pill, bridge, and Discussion circle
		canvas.drawPath(pillOutlinePath, circuitBasePaint)
		if (circleRect.width() > 0f) {
			canvas.drawPath(bridgePath, circuitBasePaint)
			canvas.drawPath(circlePath, circuitBasePaint)
		}

		// Left-to-right animated energy cycle (period = 2.6s)
		val cycle = (animTime / 2.6f) % 1f
		val topLen = pillTopMeasure.length
		val botLen = pillBotMeasure.length
		val brLen = bridgeMeasure.length
		val cirLen = circleMeasure.length

		val pillFrac = (cycle / 0.62f).coerceIn(0f, 1f)
		val segPill = topLen * 0.28f
		if (cycle < 0.72f && topLen > 0f) {
			val start = pillFrac * topLen - segPill * 0.5f
			drawPulseSegment(canvas, pillTopMeasure, start.coerceAtLeast(0f), (start + segPill).coerceAtMost(topLen))
			drawPulseSegment(canvas, pillBotMeasure, start.coerceAtLeast(0f), (start + segPill).coerceAtMost(botLen))
		}

		// Tiny second trailing harmonic pulse for cyberpunk richness
		val cycle2 = (cycle + 0.5f) % 1f
		if (cycle2 < 0.65f && topLen > 0f) {
			val p2 = (cycle2 / 0.62f).coerceIn(0f, 1f)
			val s2 = p2 * topLen - segPill * 0.35f
			drawPulseSegment(canvas, pillTopMeasure, s2.coerceAtLeast(0f), (s2 + segPill * 0.7f).coerceAtMost(topLen))
		}

		// Bridge pulse crossing left -> right from pill right shoulder into Discussion circle
		if (brLen > 0f && cycle in 0.48f..0.82f) {
			val bp = ((cycle - 0.48f) / 0.26f).coerceIn(0f, 1f)
			val bStart = (bp * brLen - dp(10f)).coerceAtLeast(0f)
			val bEnd = (bp * brLen + dp(12f)).coerceAtMost(brLen)
			drawPulseSegment(canvas, bridgeMeasure, bStart, bEnd)
			bridgeMeasure.getPosTan(bp * brLen, bridgePos, null)
			nodePaint.color = Color.argb(240, 232, 248, 255)
			canvas.drawCircle(bridgePos[0], bridgePos[1], dp(2.3f), nodePaint)
		}

		// PCB anchor dots at bridge endpoints
		if (brLen > 0f) {
			nodePaint.color = withAlpha(secondaryColor, 210)
			pillTopMeasure.getPosTan(topLen, pillRightPos, null)
			canvas.drawCircle(pillRightPos[0], pillRightPos[1], dp(2.1f), nodePaint)
			bridgeMeasure.getPosTan(brLen, bridgePos, null)
			canvas.drawCircle(bridgePos[0], bridgePos[1], dp(2.1f), nodePaint)
		}

		// Energy wraps smoothly around the Discussion circle once bridge pulse arrives
		if (cirLen > 0f && cycle >= 0.64f) {
			val cp = ((cycle - 0.64f) / 0.36f).coerceIn(0f, 1f)
			val cSeg = cirLen * 0.34f
			val cStart = (cp * cirLen - cSeg * 0.5f).coerceAtLeast(0f)
			val cEnd = (cStart + cSeg).coerceAtMost(cirLen)
			drawPulseSegment(canvas, circleMeasure, cStart, cEnd)
		}
	}

	private fun drawPulseSegment(canvas: Canvas, measure: PathMeasure, start: Float, end: Float) {
		if (end <= start) return
		pulsePath.reset()
		measure.getSegment(start, end, pulsePath, true)
		canvas.drawPath(pulsePath, circuitGlowPaint)
		canvas.drawPath(pulsePath, circuitMidPaint)
		canvas.drawPath(pulsePath, circuitCorePaint)
	}

	private fun drawJadeRabbit(canvas: Canvas) {
		val hasCircle = circleRect.width() > 0f
		val leftAnchor = pillRect.left + dp(26f)
		val centerAnchor = portalLocalX.coerceIn(leftAnchor + dp(24f), pillRect.right - dp(24f))
		val rightAnchor = pillRect.right - dp(24f)
		val circleAnchor = if (hasCircle) circleRect.centerX() else rightAnchor

		// 12-second expressive loop matching the sketch (hops onto pill, pauses at center Portal, leaps onto Discussion circle)
		val t = animTime % 12f
		var rx: Float
		var groundY: Float
		var hopArc = 0f
		var facingRight = true
		var earTwitch = 0f

		when {
			t < 3.0f -> {
				val f = t / 3.0f
				val sub = (f * 3f) % 1f
				rx = leftAnchor + (centerAnchor - leftAnchor) * f
				groundY = surfaceYAt(rx)
				hopArc = sin(sub * PI).toFloat() * dp(11f)
			}
			t < 4.5f -> {
				rx = centerAnchor
				groundY = surfaceYAt(rx)
				earTwitch = sin((t - 3.0f) * 16f) * 8f
			}
			t < 6.4f -> {
				val f = (t - 4.5f) / 1.9f
				val sub = (f * 2f) % 1f
				rx = centerAnchor + (rightAnchor - centerAnchor) * f
				groundY = surfaceYAt(rx)
				hopArc = sin(sub * PI).toFloat() * dp(10f)
			}
			t < 7.2f -> {
				// Graceful leap across the gap onto the Discussion circle!
				val f = (t - 6.4f) / 0.8f
				rx = rightAnchor + (circleAnchor - rightAnchor) * f
				groundY = pillRect.top + (circleRect.top - pillRect.top) * f - if (snowEnabled) dp(3.0f) else 0f
				hopArc = sin(f * PI).toFloat() * dp(18f)
			}
			t < 9.0f -> {
				// Perched atop the Discussion circle (as in sketch!)
				rx = circleAnchor
				groundY = surfaceYAt(rx)
				earTwitch = sin((t - 7.2f) * 12f) * 9f
			}
			t < 9.8f -> {
				facingRight = false
				val f = (t - 9.0f) / 0.8f
				rx = circleAnchor + (rightAnchor - circleAnchor) * f
				groundY = circleRect.top + (pillRect.top - circleRect.top) * f - if (snowEnabled) dp(3.0f) else 0f
				hopArc = sin(f * PI).toFloat() * dp(16f)
			}
			else -> {
				facingRight = false
				val f = (t - 9.8f) / 2.2f
				val sub = (f * 4f) % 1f
				rx = rightAnchor + (leftAnchor - rightAnchor) * f
				groundY = surfaceYAt(rx)
				hopArc = sin(sub * PI).toFloat() * dp(10f)
			}
		}

		// Ground shadow hugs snow/rim even while rabbit leaps
		val shadowScale = (1f - hopArc / dp(28f)).coerceIn(0.45f, 1f)
		canvas.drawOval(
			rx - dp(7.5f) * shadowScale,
			groundY - dp(1.4f),
			rx + dp(7.5f) * shadowScale,
			groundY + dp(1.6f),
			rabbitShadowPaint,
		)

		val ry = groundY - hopArc
		canvas.save()
		canvas.translate(rx, ry)
		if (!facingRight) {
			canvas.scale(-1f, 1f)
		}
		// Subtle squash & stretch during hops
		val stretchY = 1f + (hopArc / dp(36f)) * 0.22f
		val squashX = 1f / stretchY
		canvas.scale(squashX, stretchY)

		// Fluffy cotton tail
		canvas.drawCircle(-dp(7.2f), -dp(4.0f), dp(2.7f), rabbitBodyPaint)
		canvas.drawCircle(-dp(7.2f), -dp(4.0f), dp(2.7f), rabbitOutlinePaint)

		// Plump body silhouette (reused path)
		rabbitPath.reset()
		rabbitPath.addOval(-dp(6.5f), -dp(8.6f), dp(5.5f), dp(0.2f), Path.Direction.CW)
		canvas.drawPath(rabbitPath, rabbitBodyPaint)
		canvas.drawPath(rabbitPath, rabbitOutlinePaint)

		// Front paw tuck
		canvas.drawOval(dp(1.2f), -dp(2.0f), dp(5.8f), dp(0.4f), rabbitBodyPaint)

		// Head
		canvas.drawCircle(dp(4.6f), -dp(9.6f), dp(4.3f), rabbitBodyPaint)
		canvas.drawCircle(dp(4.6f), -dp(9.6f), dp(4.3f), rabbitOutlinePaint)

		// Back ear
		canvas.save()
		canvas.translate(dp(2.5f), -dp(12.2f))
		canvas.rotate(-22f - earTwitch * 0.7f)
		canvas.drawOval(-dp(1.8f), -dp(9.2f), dp(1.8f), dp(0.5f), rabbitBodyPaint)
		canvas.drawOval(-dp(1.8f), -dp(9.2f), dp(1.8f), dp(0.5f), rabbitOutlinePaint)
		canvas.restore()

		// Front ear with soft sakura pink inner
		canvas.save()
		canvas.translate(dp(4.2f), -dp(12.6f))
		canvas.rotate(-8f + earTwitch)
		canvas.drawOval(-dp(1.9f), -dp(9.8f), dp(1.9f), dp(0.4f), rabbitBodyPaint)
		canvas.drawOval(-dp(0.95f), -dp(7.8f), dp(0.95f), -dp(1.5f), rabbitEarPinkPaint)
		canvas.drawOval(-dp(1.9f), -dp(9.8f), dp(1.9f), dp(0.4f), rabbitOutlinePaint)
		canvas.restore()

		// Expressive dark eye dot
		canvas.drawCircle(dp(6.6f), -dp(10.0f), dp(1.05f), rabbitEyePaint)
		canvas.restore()
	}

	private fun surfaceYAt(x: Float): Float {
		val hasCircle = circleRect.width() > 0f
		if (hasCircle && x >= circleRect.left && x <= circleRect.right) {
			val base = circleRect.top + dp(1.5f)
			if (!snowEnabled) return base
			val frac = ((x - circleRect.left) / circleRect.width().coerceAtLeast(1f)).coerceIn(0f, 1f)
			val idx = (frac * (circleCap.size - 1)).toInt()
			return base - circleCap[idx] * 0.85f
		}
		val base = pillRect.top + dp(1.0f)
		if (!snowEnabled) return base
		val frac = ((x - pillRect.left) / pillRect.width().coerceAtLeast(1f)).coerceIn(0f, 1f)
		val idx = (frac * (pillCap.size - 1)).toInt()
		return base - pillCap[idx] * 0.85f
	}

	private fun withAlpha(color: Int, alpha: Int): Int =
		Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

	companion object {
		private const val SNOW_COUNT = 48
		private const val PILL_CAP_BUCKETS = 28
		private const val CIRCLE_CAP_BUCKETS = 10
	}
}
