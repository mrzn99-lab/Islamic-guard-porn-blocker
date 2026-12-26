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
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Custom hardware-accelerated Trophy & Confetti Celebration View.
 * Renders rotating sunburst rays, pulsing aura, metallic golden trophy cup with
 * Islamic 8-point star emblem, diagonal shimmer sweep, and bursting confetti particles.
 */
class TrophyCelebrationView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private data class Particle(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var size: Float,
        var rotation: Float,
        var rotSpeed: Float,
        var color: Int,
        var shape: Int, // 0 = rect confetti, 1 = circle, 2 = star
        var alpha: Float = 1f
    )

    private var accentColor: Int = 0xFFFFC107.toInt()
    private var badgeText: String = "1D"
    private var trophyScale: Float = 0f
    private var rayRotation: Float = 0f
    private var pulsePhase: Float = 0f
    private var shimmerPhase: Float = 0f
    private var particleTime: Float = 0f
    private val particles = mutableListOf<Particle>()

    private var entryAnim: ValueAnimator? = null
    private var loopAnim: ValueAnimator? = null
    private var particleAnim: ValueAnimator? = null

    private val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val cupPath = Path()
    private val starPath = Path()
    private val rayPath = Path()
    private val rect = RectF()

    private val confettiColors = intArrayOf(
        0xFFFFC107.toInt(), // Gold
        0xFF00E676.toInt(), // Neon Green
        0xFF00E5FF.toInt(), // Cyan
        0xFFFFD54F.toInt(), // Warm Gold
        0xFFFFFFFF.toInt(), // White sparkle
        0xFFFF6D00.toInt()  // Amber
    )

    fun playCelebration(daysLabel: String, accent: Int = 0xFFFFC107.toInt()) {
        badgeText = daysLabel
        accentColor = accent
        stopAnimation()

        // 1. Trophy pop-in bounce
        entryAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 750L
            interpolator = OvershootInterpolator(1.6f)
            addUpdateListener {
                trophyScale = it.animatedValue as Float
                invalidate()
            }
            start()
        }

        // 2. Continuous rotating rays + halo pulse + shimmer
        loopAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 6000L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                val f = it.animatedValue as Float
                rayRotation = f * 360f
                pulsePhase = f * 2f * PI.toFloat() * 3f
                shimmerPhase = (f * 2f) % 1f
                invalidate()
            }
            start()
        }

        // 3. Confetti explosion
        post {
            spawnParticles()
            particleTime = 0f
            particleAnim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 2800L
                interpolator = LinearInterpolator()
                addUpdateListener {
                    val dt = 0.022f
                    particleTime = it.animatedValue as Float
                    updateParticles(dt)
                    invalidate()
                }
                start()
            }
        }
    }

    private fun spawnParticles() {
        particles.clear()
        val cx = width / 2f
        val cy = height / 2f
        if (cx <= 0f || cy <= 0f) return
        val density = resources.displayMetrics.density
        val count = 56
        for (i in 0 until count) {
            val angle = Random.nextDouble(0.0, 2.0 * PI)
            val speed = (Random.nextFloat() * 260f + 120f) * density
            val shape = if (i % 4 == 0) 2 else if (i % 3 == 0) 1 else 0
            particles.add(
                Particle(
                    x = cx,
                    y = cy - 8f * density,
                    vx = (cos(angle) * speed).toFloat(),
                    vy = (sin(angle) * speed - 120f * density).toFloat(),
                    size = (Random.nextFloat() * 6f + 4f) * density,
                    rotation = Random.nextFloat() * 360f,
                    rotSpeed = (Random.nextFloat() - 0.5f) * 320f,
                    color = confettiColors[i % confettiColors.size],
                    shape = shape,
                    alpha = 1f
                )
            )
        }
    }

    private fun updateParticles(dt: Float) {
        val density = resources.displayMetrics.density
        val gravity = 280f * density
        val drag = 0.965f
        for (p in particles) {
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.vy += gravity * dt
            p.vx *= drag
            p.vy *= 0.985f
            p.rotation += p.rotSpeed * dt
            p.alpha = (1f - particleTime * 1.15f).coerceIn(0f, 1f)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cx = w / 2f
        val cy = h / 2f
        val baseRadius = minOf(w, h) * 0.44f
        val density = resources.displayMetrics.density
        val pulse = 1f + 0.06f * sin(pulsePhase)

        // 1. Soft radial aura glow
        val auraRadius = baseRadius * 1.18f * pulse
        val auraAlpha = (95 + (30 * sin(pulsePhase)).toInt()).coerceIn(60, 140)
        val glowCenter = Color.argb(
            auraAlpha,
            Color.red(accentColor),
            Color.green(accentColor),
            Color.blue(accentColor)
        )
        glowPaint.shader = RadialGradient(
            cx, cy, auraRadius,
            intArrayOf(glowCenter, Color.argb(30, 0, 230, 118), Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, auraRadius, glowPaint)

        // 2. Rotating sunburst rays
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(rayRotation)
        val rays = 12
        val rayColor = Color.argb(
            52,
            Color.red(accentColor),
            Color.green(accentColor),
            Color.blue(accentColor)
        )
        rayPaint.shader = RadialGradient(
            0f, 0f, baseRadius * 1.05f,
            rayColor, Color.TRANSPARENT, Shader.TileMode.CLAMP
        )
        for (i in 0 until rays) {
            canvas.save()
            canvas.rotate(i * (360f / rays))
            rayPath.reset()
            rayPath.moveTo(0f, 0f)
            rayPath.lineTo(-baseRadius * 0.14f, -baseRadius * 1.05f)
            rayPath.lineTo(baseRadius * 0.14f, -baseRadius * 1.05f)
            rayPath.close()
            canvas.drawPath(rayPath, rayPaint)
            canvas.restore()
        }
        canvas.restore()

        // 3. Draw Confetti particles behind/around trophy
        drawParticles(canvas)

        // 4. Draw Trophy Cup scaled with bounce
        val s = trophyScale.coerceAtLeast(0f)
        if (s > 0.01f) {
            canvas.save()
            canvas.translate(cx, cy + 4f * density)
            canvas.scale(s, s)
            drawTrophy(canvas, baseRadius * 0.72f, density)
            canvas.restore()
        }
    }

    private fun drawParticles(canvas: Canvas) {
        for (p in particles) {
            if (p.alpha <= 0.01f) continue
            particlePaint.color = p.color
            particlePaint.alpha = (p.alpha * 255).toInt().coerceIn(0, 255)
            canvas.save()
            canvas.translate(p.x, p.y)
            canvas.rotate(p.rotation)
            when (p.shape) {
                0 -> {
                    rect.set(-p.size * 0.6f, -p.size * 0.3f, p.size * 0.6f, p.size * 0.3f)
                    canvas.drawRoundRect(rect, 2f, 2f, particlePaint)
                }
                1 -> {
                    canvas.drawCircle(0f, 0f, p.size * 0.38f, particlePaint)
                }
                else -> {
                    buildEightPointStar(starPath, 0f, 0f, p.size * 0.55f, p.size * 0.22f)
                    canvas.drawPath(starPath, particlePaint)
                }
            }
            canvas.restore()
        }
    }

    private fun drawTrophy(canvas: Canvas, r: Float, density: Float) {
        val goldTop = 0xFFFFE57F.toInt()
        val goldMid = 0xFFFFC107.toInt()
        val goldDark = 0xFFC77C00.toInt()

        // Handles (left & right arcs)
        strokePaint.strokeWidth = r * 0.11f
        strokePaint.color = goldMid
        strokePaint.shader = LinearGradient(
            -r * 0.85f, -r * 0.5f, r * 0.85f, r * 0.15f,
            intArrayOf(goldTop, goldMid, goldDark),
            null, Shader.TileMode.CLAMP
        )
        rect.set(-r * 0.86f, -r * 0.54f, -r * 0.34f, r * 0.08f)
        canvas.drawArc(rect, 90f, 185f, false, strokePaint)
        rect.set(r * 0.34f, -r * 0.54f, r * 0.86f, r * 0.08f)
        canvas.drawArc(rect, -95f, 185f, false, strokePaint)
        strokePaint.shader = null

        // Cup bowl silhouette
        cupPath.reset()
        cupPath.moveTo(-r * 0.52f, -r * 0.68f)
        cupPath.lineTo(r * 0.52f, -r * 0.68f)
        cupPath.cubicTo(
            r * 0.50f, r * 0.02f,
            r * 0.26f, r * 0.22f,
            0f, r * 0.26f
        )
        cupPath.cubicTo(
            -r * 0.26f, r * 0.22f,
            -r * 0.50f, r * 0.02f,
            -r * 0.52f, -r * 0.68f
        )
        cupPath.close()

        fillPaint.shader = LinearGradient(
            -r * 0.5f, -r * 0.68f, r * 0.5f, r * 0.26f,
            intArrayOf(goldTop, goldMid, goldDark, goldMid),
            floatArrayOf(0f, 0.35f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(cupPath, fillPaint)

        // Top rim highlight
        fillPaint.shader = LinearGradient(
            -r * 0.56f, -r * 0.74f, r * 0.56f, -r * 0.60f,
            goldTop, goldDark, Shader.TileMode.CLAMP
        )
        rect.set(-r * 0.56f, -r * 0.74f, r * 0.56f, -r * 0.58f)
        canvas.drawRoundRect(rect, r * 0.08f, r * 0.08f, fillPaint)

        // Shimmer sweep clipped inside cup
        canvas.save()
        canvas.clipPath(cupPath)
        val sx = -r * 0.9f + shimmerPhase * (r * 2.2f)
        fillPaint.shader = LinearGradient(
            sx - r * 0.16f, -r * 0.7f, sx + r * 0.16f, r * 0.3f,
            intArrayOf(Color.TRANSPARENT, Color.argb(120, 255, 255, 255), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawRect(-r, -r, r, r, fillPaint)
        canvas.restore()

        // Stem
        fillPaint.shader = LinearGradient(-r * 0.14f, 0f, r * 0.14f, 0f, goldDark, goldTop, Shader.TileMode.CLAMP)
        rect.set(-r * 0.13f, r * 0.22f, r * 0.13f, r * 0.50f)
        canvas.drawRect(rect, fillPaint)

        // Collar ring
        fillPaint.shader = LinearGradient(-r * 0.25f, 0f, r * 0.25f, 0f, goldTop, goldDark, Shader.TileMode.CLAMP)
        rect.set(-r * 0.24f, r * 0.44f, r * 0.24f, r * 0.54f)
        canvas.drawRoundRect(rect, r * 0.05f, r * 0.05f, fillPaint)

        // Pedestal base
        fillPaint.shader = LinearGradient(0f, r * 0.52f, 0f, r * 0.80f, 0xFF1B3A2C.toInt(), 0xFF0A1711.toInt(), Shader.TileMode.CLAMP)
        rect.set(-r * 0.50f, r * 0.52f, r * 0.50f, r * 0.78f)
        canvas.drawRoundRect(rect, r * 0.08f, r * 0.08f, fillPaint)
        fillPaint.shader = null

        // Base border accent
        strokePaint.strokeWidth = 2f * density
        strokePaint.color = accentColor
        canvas.drawRoundRect(rect, r * 0.08f, r * 0.08f, strokePaint)

        // Islamic 8-point emblem star in cup center
        fillPaint.color = 0xFF0A1A13.toInt()
        fillPaint.alpha = 215
        buildEightPointStar(starPath, 0f, -r * 0.26f, r * 0.28f, r * 0.19f)
        canvas.drawPath(starPath, fillPaint)
        strokePaint.strokeWidth = 1.6f * density
        strokePaint.color = 0xFFFFE57F.toInt()
        canvas.drawPath(starPath, strokePaint)
        fillPaint.alpha = 255

        // Center day badge text
        textPaint.color = accentColor
        textPaint.textSize = r * (if (badgeText.length >= 4) 0.19f else 0.23f)
        val ty = -r * 0.26f - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(badgeText, 0f, ty, textPaint)

        // Plaque label on base (sized cleanly inside base borders)
        textPaint.color = 0xFFFFE57F.toInt()
        textPaint.textSize = r * 0.105f
        val py = r * 0.65f - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText("ISLAMIC GUARD", 0f, py, textPaint)
    }

    private fun buildEightPointStar(path: Path, cx: Float, cy: Float, outerR: Float, innerR: Float) {
        path.reset()
        val points = 16
        for (i in 0 until points) {
            val rad = if (i % 2 == 0) outerR else innerR
            val angle = i * (PI / 8.0) - PI / 2.0
            val x = cx + (cos(angle) * rad).toFloat()
            val y = cy + (sin(angle) * rad).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }

    fun stopAnimation() {
        entryAnim?.cancel()
        loopAnim?.cancel()
        particleAnim?.cancel()
        entryAnim = null
        loopAnim = null
        particleAnim = null
    }

    override fun onDetachedFromWindow() {
        stopAnimation()
        super.onDetachedFromWindow()
    }
}
