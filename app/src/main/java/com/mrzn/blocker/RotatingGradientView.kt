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
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator

class RotatingGradientView @JvmOverloads constructor(
    ctx: Context, attrs: AttributeSet? = null, def: Int = 0
) : View(ctx, attrs, def) {

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f * resources.displayMetrics.density // বর্ডার মোটা
        strokeCap = Paint.Cap.ROUND
    }

    private val borderPath = Path()
    private val pathMeasure = PathMeasure()
    private val segment = Path()
    
    private var pathLength = 0f
    private var progress = 0f

    private val gradientColors = intArrayOf(
        Color.parseColor("#FF6D00"), // Orange
        Color.parseColor("#FF1744"), // Red
        Color.parseColor("#FF4081"), // Pink
        Color.parseColor("#D500F9"), // Magenta
        Color.parseColor("#651FFF"), // Purple
        Color.parseColor("#2979FF"), // Blue
        Color.parseColor("#00E5FF")  // Cyan
    )

    private var animator: ValueAnimator? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        createPath()
    }

    private fun createPath() {
        val padding = borderPaint.strokeWidth / 2f
        // কার্ডের ভেতরের মাপ (২dp প্যাডিং)
        val rect = RectF(padding + 2f, padding + 2f, width - padding - 2f, height - padding - 2f)
        val cornerRadius = 24f * resources.displayMetrics.density
        
        borderPath.reset()
        borderPath.addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW)
        pathMeasure.setPath(borderPath, false)
        pathLength = pathMeasure.length
    }

    fun startRotation() {
        if (width == 0 || height == 0) {
            post { startRotation() }
            return
        }
        if (animator?.isRunning == true) return

        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 4000 // ৪ সেকেন্ডে একবার পুরো ঘুরবে
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { animation ->
                progress = animation.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (pathLength == 0f) return

        // ২৫% ফাঁকা জায়গা
        val gapFraction = 0.25f
        val gapLength = pathLength * gapFraction
        val drawLength = pathLength - gapLength
        
        // ফাঁকা জায়গার শুরু বিন্দু (০ থেকে pathLength পর্যন্ত ঘুরবে)
        val gapStart = progress * pathLength

        // গ্রেডিয়েন্ট সেট করা (বর্ডারের আকার অনুযায়ী)
        borderPaint.shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            gradientColors, null, Shader.TileMode.CLAMP
        )

        segment.reset()

        // ★ পুরো পাথটিকে ৩ ভাগে ভাগ করে আঁকা, যাতে ফাঁকা জায়গাটি নিখুঁতভাবে মাঝখানে থাকে
        
        // ভাগ ১: gapStart থেকে পাথের শেষ পর্যন্ত
        val part1Start = gapStart + gapLength
        if (part1Start < pathLength) {
            pathMeasure.getSegment(part1Start, pathLength, segment, true)
        } else {
            // যদি পাথের শেষ ছাড়িয়ে যায়
            pathMeasure.getSegment(part1Start - pathLength, gapStart, segment, true)
        }

        // ভাগ ২: পাথের শুরু থেকে gapStart পর্যন্ত
        if (gapStart > 0) {
            pathMeasure.getSegment(0f, gapStart, segment, true)
        } else {
            // যদি gapStart 0 হয়, তবে gap শেষ থেকে শুরু পর্যন্ত
             pathMeasure.getSegment(part1Start, pathLength, segment, true)
        }

        // ভাগ ৩: যদি gap মাঝখানে থাকে
        if (gapStart + gapLength > pathLength && gapStart < pathLength) {
             pathMeasure.getSegment(0f, gapStart, segment, true)
             pathMeasure.getSegment(part1Start - pathLength, pathLength, segment, true)
        } else {
             pathMeasure.getSegment(part1Start, pathLength, segment, true)
             pathMeasure.getSegment(0f, gapStart, segment, true)
        }

        // ★ পুরো সেগমেন্টটি আঁকা (ফাঁকা জায়গাটি বাদ পড়বে)
        canvas.drawPath(segment, borderPaint)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animator?.cancel()
    }
}
