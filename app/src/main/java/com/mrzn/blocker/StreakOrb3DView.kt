/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Massive 3D Crystal Glass Sphere filled with animated translucent Liquid Emerald
 * waves & rising golden light bubbles (progress level rises toward next milestone!),
 * framed by slim concentric gold/cyan/emerald time progress arcs.
 *
 * Main toggleable animation (controlled strictly by Settings → Animations):
 *  - Dual-layer silky moving sine waves + glowing meniscus crest
 *  - Rising golden & mint light bubbles inside the liquid
 *  - Breathing emerald ambient aura & interactive glass specular sheen
 */
class StreakOrb3DView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private data class Bubble(
        val xFrac: Float,      // -0.82..0.82 across sphere width
        val ySeed: Float,      // 0..1 cycle offset
        val speed: Float,      // cycles per loop
        val sizeDp: Float,
        val wobbleAmp: Float,
        val isGold: Boolean,
        val alpha: Int
    )

    private data class BurstSpark(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var life: Float,
        var size: Float,
        val color: Int
    )

    // Live meter fractions (0..1)
    private var daysFrac: Float = 0f
    private var hoursFrac: Float = 0f
    private var minsFrac: Float = 0f
    private var secsFrac: Float = 0f

    private var wavePhase: Float = 0f
    private var isActive: Boolean = false
    private var animationsEnabled: Boolean = true

    private var tiltX: Float = 0f
    private var tiltY: Float = 0f
    private var touchX: Float = 0f
    private var touchY: Float = 0f

    private var mainAnim: ValueAnimator? = null
    private var progAnim: ValueAnimator? = null
    private var sparkAnim: ValueAnimator? = null
    private var rippleProgress: Float = -1f
    private val burstSparks = mutableListOf<BurstSpark>()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val crestPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val rect = RectF()
    private val clipPath = Path()
    private val waveBackPath = Path()
    private val waveFrontPath = Path()
    private val crestPath = Path()

    private val bubbles: List<Bubble> = List(34) { idx ->
        val rng = Random(idx * 131 + 29)
        Bubble(
            xFrac = (rng.nextFloat() * 1.56f) - 0.78f,
            ySeed = rng.nextFloat(),
            speed = 0.65f + rng.nextFloat() * 1.15f,
            sizeDp = 1.0f + rng.nextFloat() * 2.5f,
            wobbleAmp = 2.0f + rng.nextFloat() * 6.0f,
            isGold = rng.nextFloat() < 0.72f,
            alpha = 95 + rng.nextInt(145)
        )
    }

    fun setActive(active: Boolean) {
        isActive = active
        invalidate()
    }

    fun setAnimationsEnabled(enabled: Boolean) {
        animationsEnabled = enabled
        if (enabled) startAnimation() else stopAnimation()
        invalidate()
    }

    fun setTilt(yawDeg: Float, pitchDeg: Float) {
        if (!animationsEnabled) return
        tiltX = (yawDeg / 24f).coerceIn(-1f, 1f)
        tiltY = (pitchDeg / 20f).coerceIn(-1f, 1f)
    }

    fun setProgress(target: Float, animate: Boolean = true) {
        val clamped = target.coerceIn(0f, 1f)
        progAnim?.cancel()
        if (!animate || !animationsEnabled) {
            daysFrac = clamped
            invalidate()
            return
        }
        progAnim = ValueAnimator.ofFloat(daysFrac, clamped).apply {
            duration = 820L
            interpolator = DecelerateInterpolator(1.5f)
            addUpdateListener {
                daysFrac = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    /** Updates all 4 concentric outer time rings + liquid wave level. */
    fun setTimeMeters(daysProgress: Float, hoursProgress: Float, minutesProgress: Float, secondsProgress: Float) {
        daysFrac = daysProgress.coerceIn(0f, 1f)
        hoursFrac = hoursProgress.coerceIn(0f, 1f)
        minsFrac = minutesProgress.coerceIn(0f, 1f)
        secsFrac = secondsProgress.coerceIn(0f, 1f)
        if (!animationsEnabled || mainAnim?.isRunning != true) {
            invalidate()
        }
    }

    fun triggerPulseBurst(count: Int = 28) {
        if (!animationsEnabled) return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) {
            post { triggerPulseBurst(count) }
            return
        }
        val cx = w / 2f
        val cy = h / 2f
        val d = resources.displayMetrics.density
        val rimR = minOf(w, h) * 0.39f
        val palette = intArrayOf(0xFF00E676.toInt(), 0xFF69F0AE.toInt(), 0xFFFFD54F.toInt(), 0xFFFFFFFF.toInt())
        repeat(count) { i ->
            val ang = (i.toDouble() / count) * 2.0 * PI + Random.nextDouble(-0.08, 0.08)
            val spd = (Random.nextFloat() * 120f + 65f) * d
            burstSparks.add(
                BurstSpark(
                    x = cx + (cos(ang) * rimR).toFloat(),
                    y = cy + (sin(ang) * rimR).toFloat(),
                    vx = (cos(ang) * spd).toFloat(),
                    vy = (sin(ang) * spd).toFloat(),
                    life = 1f,
                    size = (Random.nextFloat() * 3.0f + 1.6f) * d,
                    color = palette[Random.nextInt(palette.size)]
                )
            )
        }
        sparkAnim?.cancel()
        rippleProgress = 0f
        sparkAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1000L
            interpolator = DecelerateInterpolator()
            addUpdateListener { va ->
                rippleProgress = va.animatedValue as Float
                val itor = burstSparks.iterator()
                while (itor.hasNext()) {
                    val s = itor.next()
                    s.x += s.vx * 0.018f
                    s.y += s.vy * 0.018f
                    s.vx *= 0.94f
                    s.vy *= 0.94f
                    s.life -= 0.026f
                    if (s.life <= 0f) itor.remove()
                }
                if (rippleProgress >= 1f) rippleProgress = -1f
                invalidate()
            }
            start()
        }
    }

    fun startAnimation() {
        if (!animationsEnabled || mainAnim?.isRunning == true) return
        mainAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 6000L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                wavePhase = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    fun stopAnimation() {
        mainAnim?.cancel()
        mainAnim = null
        progAnim?.cancel()
        sparkAnim?.cancel()
        rippleProgress = -1f
        burstSparks.clear()
        tiltX = 0f
        tiltY = 0f
        touchX = 0f
        touchY = 0f
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!animationsEnabled) return false
        val w = width.coerceAtLeast(1).toFloat()
        val h = height.coerceAtLeast(1).toFloat()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                touchX = ((event.x / w) - 0.5f) * 2f
                touchY = ((event.y / h) - 0.5f) * 2f
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val sx = touchX
                val sy = touchY
                ValueAnimator.ofFloat(1f, 0f).apply {
                    duration = 460L
                    interpolator = OvershootInterpolator(1.35f)
                    addUpdateListener {
                        val k = it.animatedValue as Float
                        touchX = sx * k
                        touchY = sy * k
                        invalidate()
                    }
                    start()
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val d = resources.displayMetrics.density
        val cx = w / 2f
        val cy = h / 2f
        val maxR = minOf(w, h) * 0.485f
        val sphereR = maxR * 0.80f

        val lx = if (animationsEnabled) (tiltX * 0.6f + touchX).coerceIn(-1f, 1f) else 0f
        val ly = if (animationsEnabled) (tiltY * 0.6f + touchY).coerceIn(-1f, 1f) else 0f
        val phaseRad = if (animationsEnabled) wavePhase * 2.0 * PI else 0.0
        val breath = if (animationsEnabled) 0.5f + 0.5f * sin(phaseRad).toFloat() else 0.35f

        // 1. Ambient outer emerald halo glow behind the crystal sphere
        fillPaint.shader = RadialGradient(
            cx, cy + sphereR * 0.14f, maxR * 1.06f,
            intArrayOf(
                Tilt3DHelper.blendAlpha(0xFF00E676.toInt(), if (isActive) (54 + (breath * 28).toInt()) else 28),
                Tilt3DHelper.blendAlpha(0xFF00A86B.toInt(), 22),
                Color.TRANSPARENT
            ),
            floatArrayOf(0.55f, 0.82f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, maxR * 1.06f, fillPaint)
        fillPaint.shader = null

        // 2. Slim Outer Concentric Time Progress Arcs hugging just outside the sphere glass rim
        // Framed cleanly (280° upper-sides arc like luxury Sample #2)
        val arcR1 = sphereR + 9.0f * d   // Days (Gold)
        val arcR2 = sphereR + 15.0f * d  // Hours (Emerald)
        val arcR3 = sphereR + 21.0f * d  // Minutes/Seconds (Cyan)
        drawOuterArc(canvas, cx, cy, arcR1, 2.0f * d, daysFrac, 0xFFFFD54F.toInt(), 0x33FFD54F)
        drawOuterArc(canvas, cx, cy, arcR2, 1.8f * d, hoursFrac, 0xFF00E676.toInt(), 0x2800E676)
        drawOuterArc(canvas, cx, cy, arcR3, 1.5f * d, secsFrac, 0xFF38BDF8.toInt(), 0x2438BDF8)

        // 3. Dark Translucent Crystal Sphere Backing
        fillPaint.shader = RadialGradient(
            cx - lx * sphereR * 0.25f,
            cy - sphereR * 0.35f - ly * sphereR * 0.2f,
            sphereR * 1.45f,
            intArrayOf(0xFF1A3A30.toInt(), 0xFF081A14.toInt(), 0xFF030B08.toInt()),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, sphereR, fillPaint)
        fillPaint.shader = null

        // 4. Clipped Interior: Rising Liquid Emerald Waves + Golden Bubbles
        val fillLevel = if (isActive) {
            // Keep lush visible water even on day 0, climbing steadily with milestone progress
            (0.32f + daysFrac * 0.36f).coerceIn(0.30f, 0.72f)
        } else {
            0.22f
        }
        val waterTopY = cy + sphereR - (fillLevel * sphereR * 2f)
        val waveAmp = if (animationsEnabled && isActive) 8.5f * d else 4.0f * d

        canvas.save()
        clipPath.reset()
        clipPath.addCircle(cx, cy, sphereR - 1.5f * d, Path.Direction.CW)
        canvas.clipPath(clipPath)

        // Back deeper jade wave
        buildWavePath(
            path = waveBackPath,
            left = cx - sphereR,
            right = cx + sphereR,
            bottom = cy + sphereR + 4f * d,
            baseY = waterTopY - 3.5f * d,
            amp = waveAmp * 0.92f,
            freq = 1.65,
            phase = -phaseRad + 1.2 + lx * 0.8
        )
        wavePaint.shader = LinearGradient(
            cx, waterTopY - waveAmp,
            cx, cy + sphereR,
            intArrayOf(0xAA00BFA5.toInt(), 0xDD00694A.toInt(), 0xFF033022.toInt()),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(waveBackPath, wavePaint)
        wavePaint.shader = null

        // Front luminous emerald wave
        buildWavePath(
            path = waveFrontPath,
            left = cx - sphereR,
            right = cx + sphereR,
            bottom = cy + sphereR + 4f * d,
            baseY = waterTopY + 1.5f * d,
            amp = waveAmp,
            freq = 1.9,
            phase = phaseRad + lx * 1.1
        )
        wavePaint.shader = LinearGradient(
            cx, waterTopY - waveAmp,
            cx, cy + sphereR,
            intArrayOf(0xD82AF598.toInt(), 0xEB00C853.toInt(), 0xFA044D32.toInt()),
            floatArrayOf(0f, 0.42f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(waveFrontPath, wavePaint)
        wavePaint.shader = null

        // Bright silky glowing meniscus wave crest
        buildCrestPath(
            path = crestPath,
            left = cx - sphereR,
            right = cx + sphereR,
            baseY = waterTopY + 1.5f * d,
            amp = waveAmp,
            freq = 1.9,
            phase = phaseRad + lx * 1.1
        )
        crestPaint.strokeWidth = 4.2f * d
        crestPaint.color = 0x55B9F6CA
        canvas.drawPath(crestPath, crestPaint)
        crestPaint.strokeWidth = 1.9f * d
        crestPaint.color = 0xEEFFFFFF.toInt()
        canvas.drawPath(crestPath, crestPaint)

        // Internal bottom caustic emerald glow rising from base of sphere
        fillPaint.shader = RadialGradient(
            cx, cy + sphereR * 0.92f, sphereR * 0.85f,
            intArrayOf(0x885EFCE8.toInt(), 0x4400E676.toInt(), Color.TRANSPARENT),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy + sphereR * 0.92f, sphereR * 0.85f, fillPaint)
        fillPaint.shader = null

        // Rising golden & mint light bubbles inside the liquid
        val liquidSpan = (cy + sphereR) - waterTopY
        if (liquidSpan > 8f * d) {
            for (b in bubbles) {
                val t = if (animationsEnabled) {
                    (b.ySeed + wavePhase * b.speed) % 1f
                } else {
                    b.ySeed
                }
                val bx = cx + b.xFrac * sphereR + (if (animationsEnabled) sin(t * 2.0 * PI * 2.0 + b.ySeed * 9.0).toFloat() * b.wobbleAmp * d else 0f)
                val by = (cy + sphereR - 4f * d) - t * (liquidSpan - 6f * d)
                val fadeEdge = (sin(t * PI)).toFloat().coerceIn(0f, 1f)
                val col = if (b.isGold) 0xFFFFE082.toInt() else 0xFFB9F6CA.toInt()
                val br = b.sizeDp * d
                fillPaint.color = Tilt3DHelper.blendAlpha(col, (b.alpha * fadeEdge * 0.55f).toInt())
                canvas.drawCircle(bx, by, br * 2.0f, fillPaint)
                fillPaint.color = Tilt3DHelper.blendAlpha(col, (b.alpha * fadeEdge).toInt())
                canvas.drawCircle(bx, by, br, fillPaint)
            }
        }

        // Curved 3D Crystal Dome Glossy Reflection (top oval lens reflection)
        val topGlossW = sphereR * 0.58f
        val topGlossH = sphereR * 0.28f
        val topGlossY = cy - sphereR * 0.54f - ly * 8f * d
        rect.set(
            cx - topGlossW + lx * 10f * d,
            topGlossY - topGlossH,
            cx + topGlossW + lx * 10f * d,
            topGlossY + topGlossH
        )
        fillPaint.shader = LinearGradient(
            cx, rect.top, cx, rect.bottom,
            intArrayOf(Color.argb(120, 255, 255, 255), Color.argb(26, 255, 255, 255), Color.TRANSPARENT),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawOval(rect, fillPaint)
        fillPaint.shader = null

        // Curved crisp left/right glass inner rim reflections
        rect.set(cx - sphereR * 0.90f, cy - sphereR * 0.90f, cx + sphereR * 0.90f, cy + sphereR * 0.90f)
        strokePaint.strokeWidth = 3.0f * d
        strokePaint.shader = LinearGradient(
            cx - sphereR * 0.8f, cy - sphereR * 0.6f,
            cx - sphereR * 0.2f, cy + sphereR * 0.6f,
            intArrayOf(Color.argb(150, 255, 255, 255), Color.argb(40, 185, 246, 202), Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawArc(rect, 195f, 70f, false, strokePaint)
        strokePaint.shader = null

        canvas.restore()

        // 5. Sharp Crystal Sphere Outer Rim Border
        strokePaint.strokeWidth = 2.4f * d
        strokePaint.shader = LinearGradient(
            cx - sphereR * 0.7f, cy - sphereR * 0.9f,
            cx + sphereR * 0.7f, cy + sphereR * 0.9f,
            intArrayOf(0xAAFFFFFF.toInt(), 0x5580CBC4.toInt(), 0xAA00E676.toInt()),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, sphereR, strokePaint)
        strokePaint.shader = null

        // 6. Start-burst ripple & golden stardust (only when animation enabled)
        if (animationsEnabled && rippleProgress in 0f..1f) {
            val rp = rippleProgress
            val rr = sphereR + (maxR * 1.12f - sphereR) * rp
            strokePaint.strokeWidth = (3.2f * d) * (1f - rp)
            strokePaint.color = Tilt3DHelper.blendAlpha(0xFF00E676.toInt(), ((1f - rp) * 185).toInt())
            canvas.drawCircle(cx, cy, rr, strokePaint)
        }
        if (animationsEnabled) {
            for (s in burstSparks) {
                fillPaint.color = Tilt3DHelper.blendAlpha(s.color, (s.life * 255).toInt())
                canvas.drawCircle(s.x, s.y, s.size * s.life, fillPaint)
            }
        }
    }

    private fun drawOuterArc(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        strokeWidth: Float,
        frac: Float,
        activeColor: Int,
        trackColor: Int
    ) {
        val startDeg = 132f
        val maxSweep = 276f
        rect.set(cx - radius, cy - radius, cx + radius, cy + radius)
        strokePaint.strokeWidth = strokeWidth
        strokePaint.color = trackColor
        canvas.drawArc(rect, startDeg, maxSweep, false, strokePaint)

        val sweep = if (isActive) (frac * maxSweep).coerceIn(5f, maxSweep) else 0f
        if (sweep <= 0f) return

        strokePaint.color = activeColor
        canvas.drawArc(rect, startDeg, sweep, false, strokePaint)

        val tipRad = Math.toRadians((startDeg + sweep).toDouble())
        val tx = cx + (cos(tipRad) * radius).toFloat()
        val ty = cy + (sin(tipRad) * radius).toFloat()
        fillPaint.color = Tilt3DHelper.blendAlpha(activeColor, 130)
        canvas.drawCircle(tx, ty, strokeWidth * 1.6f, fillPaint)
        fillPaint.color = Color.WHITE
        canvas.drawCircle(tx, ty, strokeWidth * 0.7f, fillPaint)
    }

    private fun buildWavePath(
        path: Path,
        left: Float,
        right: Float,
        bottom: Float,
        baseY: Float,
        amp: Float,
        freq: Double,
        phase: Double
    ) {
        path.reset()
        val steps = 48
        val span = right - left
        path.moveTo(left, bottom)
        for (i in 0..steps) {
            val f = i.toFloat() / steps
            val x = left + span * f
            val y = baseY +
                sin(f * freq * 2.0 * PI + phase).toFloat() * amp +
                cos(f * freq * 1.15 * PI - phase * 0.7).toFloat() * (amp * 0.35f)
            path.lineTo(x, y)
        }
        path.lineTo(right, bottom)
        path.close()
    }

    private fun buildCrestPath(
        path: Path,
        left: Float,
        right: Float,
        baseY: Float,
        amp: Float,
        freq: Double,
        phase: Double
    ) {
        path.reset()
        val steps = 48
        val span = right - left
        for (i in 0..steps) {
            val f = i.toFloat() / steps
            val x = left + span * f
            val y = baseY +
                sin(f * freq * 2.0 * PI + phase).toFloat() * amp +
                cos(f * freq * 1.15 * PI - phase * 0.7).toFloat() * (amp * 0.35f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
    }

    override fun onDetachedFromWindow() {
        stopAnimation()
        super.onDetachedFromWindow()
    }
}

/**
 * Speedometer-style circular gauge pod for DAYS, HRS, MIN, and SEC.
 * Crisp 270° calibrated tick arc, glowing colored progress sweep, pointer bead,
 * centered bold digit, and zero clipping.
 */
class TimeMeterGaugeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var valueText: String = "00"
    private var labelText: String = "SEC"
    private var progress: Float = 0f
    private var accentColor: Int = 0xFF00E676.toInt()
    private var glowEnabled: Boolean = true

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val rect = RectF()

    fun configure(label: String, accent: Int) {
        labelText = label
        accentColor = accent
        invalidate()
    }

    fun setGlowEnabled(enabled: Boolean) {
        glowEnabled = enabled
        invalidate()
    }

    fun update(value: String, fraction: Float) {
        val f = fraction.coerceIn(0f, 1f)
        if (valueText == value && kotlin.math.abs(progress - f) < 0.002f) return
        valueText = value
        progress = f
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val d = resources.displayMetrics.density
        val cx = w / 2f
        val cy = h * 0.49f
        val r = (minOf(w, h) * 0.40f).coerceAtLeast(10f)
        val strokeW = 3.4f * d
        val startAngle = 135f
        val maxSweep = 270f
        rect.set(cx - r, cy - r, cx + r, cy + r)

        fillPaint.color = 0x70040E0A
        canvas.drawCircle(cx, cy, r - strokeW * 0.3f, fillPaint)

        strokePaint.strokeWidth = strokeW
        strokePaint.color = Tilt3DHelper.blendAlpha(accentColor, 38)
        canvas.drawArc(rect, startAngle, maxSweep, false, strokePaint)

        for (i in 0..16) {
            val ang = Math.toRadians((startAngle + (i / 16f) * maxSweep).toDouble())
            val isMaj = (i % 4 == 0)
            val len = if (isMaj) 4.2f * d else 2.2f * d
            val tOuter = r - 3.6f * d
            tickPaint.strokeWidth = if (isMaj) 1.3f * d else 0.8f * d
            val lit = (i / 16f) <= progress + 0.015f
            tickPaint.color = if (lit) Tilt3DHelper.blendAlpha(accentColor, 185) else 0x26FFFFFF
            canvas.drawLine(
                cx + (cos(ang) * (tOuter - len)).toFloat(),
                cy + (sin(ang) * (tOuter - len)).toFloat(),
                cx + (cos(ang) * tOuter).toFloat(),
                cy + (sin(ang) * tOuter).toFloat(),
                tickPaint
            )
        }

        val sweep = (progress * maxSweep).coerceIn(0f, maxSweep)
        if (sweep > 1f) {
            if (glowEnabled) {
                strokePaint.strokeWidth = strokeW * 2.2f
                strokePaint.color = Tilt3DHelper.blendAlpha(accentColor, 40)
                canvas.drawArc(rect, startAngle, sweep, false, strokePaint)
            }
            strokePaint.strokeWidth = strokeW
            strokePaint.color = accentColor
            canvas.drawArc(rect, startAngle, sweep, false, strokePaint)

            val tipRad = Math.toRadians((startAngle + sweep).toDouble())
            val nx = cx + (cos(tipRad) * r).toFloat()
            val ny = cy + (sin(tipRad) * r).toFloat()
            if (glowEnabled) {
                fillPaint.color = Tilt3DHelper.blendAlpha(accentColor, 115)
                canvas.drawCircle(nx, ny, 4.2f * d, fillPaint)
            }
            fillPaint.color = Color.WHITE
            canvas.drawCircle(nx, ny, 1.9f * d, fillPaint)
        }

        valuePaint.textSize = (r * 0.62f).coerceIn(11f * d, 19f * d)
        val vY = cy - (valuePaint.descent() + valuePaint.ascent()) / 2f - 1.5f * d
        canvas.drawText(valueText, cx, vY, valuePaint)

        labelPaint.textSize = 8.4f * d
        labelPaint.letterSpacing = 0.08f
        labelPaint.color = Tilt3DHelper.blendAlpha(accentColor, 230)
        canvas.drawText(labelText, cx, cy + r * 0.72f, labelPaint)
    }
}
