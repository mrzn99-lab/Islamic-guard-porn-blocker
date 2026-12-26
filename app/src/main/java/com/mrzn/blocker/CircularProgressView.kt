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
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.min

class CircularProgressView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x1A00E676
        strokeWidth = 20f
        strokeCap = Paint.Cap.ROUND
    }

    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFF00E676.toInt()
        strokeWidth = 20f
        strokeCap = Paint.Cap.ROUND
    }

    private val rect = RectF()
    private var progress = 0f

    fun setProgress(p: Float, animate: Boolean = true) {
        val target = p.coerceIn(0f, 1f)
        if (animate) {
            try {
                ValueAnimator.ofFloat(progress, target).apply {
                    duration = 1200
                    interpolator = DecelerateInterpolator()
                    addUpdateListener {
                        progress = it.animatedValue as Float
                        invalidate()
                    }
                    start()
                }
            } catch (_: Exception) {
                progress = target
                invalidate()
            }
        } else {
            progress = target
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        try {
            super.onDraw(canvas)
            val size = min(width, height).toFloat() - 40f
            if (size <= 0) return
            val cx = width / 2f
            val cy = height / 2f
            rect.set(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2)
            canvas.drawArc(rect, 0f, 360f, false, bgPaint)
            val sweep = progress * 360f
            if (sweep > 0f) {
                canvas.drawArc(rect, -90f, sweep, false, progressPaint)
            }
        } catch (_: Exception) {}
    }
}
