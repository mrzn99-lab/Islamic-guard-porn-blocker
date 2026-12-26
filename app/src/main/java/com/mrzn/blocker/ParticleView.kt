/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class ParticleView @JvmOverloads constructor(
    ctx: Context, attrs: AttributeSet? = null, def: Int = 0
) : View(ctx, attrs, def) {

    private data class P(
        var x: Float, var y: Float,
        var vx: Float, var vy: Float,
        var life: Float, var maxLife: Float,
        var size: Float, var color: Int
    )

    private val particles = mutableListOf<P>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val handler = Handler(Looper.getMainLooper())
    private var running = false
    private var lastFrame = 0L

    private val ticker = object : Runnable {
        override fun run() {
            if (!running) return
            val now = System.currentTimeMillis()
            val dt = if (lastFrame == 0L) 0.016f else (now - lastFrame) / 1000f
            lastFrame = now
            update(dt.coerceAtMost(0.05f))
            invalidate()
            if (particles.isNotEmpty()) handler.postDelayed(this, 50L)
            else running = false
        }
    }

    fun burst(count: Int = 14, colors: IntArray = intArrayOf(
        0xFFFFC107.toInt(), 0xFF00E676.toInt(), 0xFFFFFFFF.toInt())) {
        val cx = width / 2f
        val cy = height / 2f
        if (cx == 0f || cy == 0f) return
        val rnd = Random(System.currentTimeMillis())
        repeat(count) {
            val angle = rnd.nextFloat() * 6.28f
            val speed = 80f + rnd.nextFloat() * 180f
            val vx = cos(angle) * speed
            val vy = sin(angle) * speed
            val life = 1.1f + rnd.nextFloat() * 0.8f
            particles.add(P(
                x = cx, y = cy,
                vx = vx, vy = vy,
                life = life, maxLife = life,
                size = 3f + rnd.nextFloat() * 5f,
                color = colors[rnd.nextInt(colors.size)]
            ))
        }
        if (!running) { running = true; lastFrame = 0L; handler.post(ticker) }
    }

    private fun update(dt: Float) {
        val it = particles.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.vy += 60f * dt
            p.life -= dt
            if (p.life <= 0f) it.remove()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        particles.forEach { p ->
            val a = (p.life / p.maxLife).coerceIn(0f, 1f)
            paint.color = p.color
            paint.alpha = (a * 255).toInt()
            canvas.drawCircle(p.x, p.y, p.size * a, paint)
        }
    }

    fun stop() {
        running = false
        handler.removeCallbacks(ticker)
        particles.clear()
        invalidate()
    }
}
