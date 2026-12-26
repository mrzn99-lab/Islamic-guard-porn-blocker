/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator

/**
 * Reusable native Android 3D perspective, tactile touch-tilt, subtle gyroscope
 * parallax, and layered beveled card helper — 60 FPS hardware-accelerated with
 * zero third-party dependencies.
 */
object Tilt3DHelper {

    fun applyCameraDepth(view: View, distanceMultiplier: Float = 14f) {
        val density = view.resources.displayMetrics.density
        view.cameraDistance = 640f * density * distanceMultiplier
    }

    /**
     * Attaches silky 3D touch-tilt toward the finger press without consuming click events.
     */
    fun attachInteractiveTilt(
        view: View,
        maxTiltDeg: Float = 7.5f,
        pressScale: Float = 0.965f,
        liftDp: Float = 6f
    ) {
        applyCameraDepth(view)
        val density = view.resources.displayMetrics.density
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    val w = v.width.coerceAtLeast(1).toFloat()
                    val h = v.height.coerceAtLeast(1).toFloat()
                    val nx = ((event.x / w) - 0.5f) * 2f // -1..1
                    val ny = ((event.y / h) - 0.5f) * 2f // -1..1
                    val rotY = (nx * maxTiltDeg).coerceIn(-maxTiltDeg, maxTiltDeg)
                    val rotX = (-ny * maxTiltDeg).coerceIn(-maxTiltDeg, maxTiltDeg)
                    v.animate().cancel()
                    v.animate()
                        .rotationX(rotX)
                        .rotationY(rotY)
                        .scaleX(pressScale)
                        .scaleY(pressScale)
                        .translationZ(liftDp * density)
                        .setDuration(if (event.actionMasked == MotionEvent.ACTION_DOWN) 110L else 60L)
                        .setInterpolator(DecelerateInterpolator())
                        .start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().cancel()
                    v.animate()
                        .rotationX(0f)
                        .rotationY(0f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .translationZ(0f)
                        .setDuration(320L)
                        .setInterpolator(OvershootInterpolator(1.35f))
                        .start()
                }
            }
            false // Preserve normal click / ripple handling
        }
    }

    /**
     * Staggered 3D flip-up entrance cascade for dashboard sections.
     */
    fun animate3DEntrance(views: List<View>, baseDelayMs: Long = 35L, stepMs: Long = 55L) {
        views.forEachIndexed { idx, v ->
            applyCameraDepth(v)
            v.alpha = 0f
            v.translationY = 42f * v.resources.displayMetrics.density
            v.rotationX = 14f
            v.scaleX = 0.94f
            v.scaleY = 0.94f
            v.animate()
                .alpha(1f)
                .translationY(0f)
                .rotationX(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setStartDelay((baseDelayMs + idx * stepMs).coerceAtMost(420L))
                .setDuration(460L)
                .setInterpolator(DecelerateInterpolator(1.6f))
                .start()
        }
    }

    /**
     * Builds a sleek beveled dark-emerald glassmorphic 3D card drawable.
     */
    fun makeGlassCard(
        topColor: Int = 0xEE112A20.toInt(),
        bottomColor: Int = 0xEE081510.toInt(),
        borderColor: Int = 0x4400E676,
        cornerPx: Float,
        strokePx: Int
    ): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(topColor, bottomColor)
        ).apply {
            cornerRadius = cornerPx
            setStroke(strokePx.coerceAtLeast(1), borderColor)
        }
    }

    /**
     * Builds a 3D tactile action button gradient with top highlight lip and deep bottom shade.
     */
    fun make3DButton(
        topColor: Int,
        bottomColor: Int,
        borderColor: Int,
        cornerPx: Float,
        strokePx: Int
    ): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(topColor, bottomColor)
        ).apply {
            cornerRadius = cornerPx
            setStroke(strokePx.coerceAtLeast(1), borderColor)
        }
    }

    fun blendAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    /**
     * Subtle hardware-smoothed parallax tilt driver using device orientation/accelerometer.
     * Automatically safe on emulators or phones without sensors.
     */
    class GyroParallaxController(private val ctx: Context) : SensorEventListener {
        private val sensorManager: SensorManager? = try {
            ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        } catch (_: Throwable) {
            null
        }
        private val sensor: Sensor? = try {
            sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
                ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        } catch (_: Throwable) {
            null
        }

        private var targets: List<Pair<View, Float>> = emptyList()
        private var orbView: StreakOrb3DView? = null
        private var smoothX = 0f
        private var smoothY = 0f
        private var active = false
        private val rotMatrix = FloatArray(9)
        private val orient = FloatArray(3)
        private var baselinePitch: Float? = null

        fun bind(parallaxTargets: List<Pair<View, Float>>, orb: StreakOrb3DView?) {
            targets = parallaxTargets
            orbView = orb
        }

        fun start() {
            if (active || sensor == null || sensorManager == null) return
            try {
                baselinePitch = null
                sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
                active = true
            } catch (_: Throwable) {}
        }

        fun stop() {
            if (!active || sensorManager == null) return
            try {
                sensorManager.unregisterListener(this)
            } catch (_: Throwable) {}
            active = false
            try {
                targets.forEach { (v, _) ->
                    v.translationX = 0f
                    v.translationY = 0f
                    v.rotationX = 0f
                    v.rotationY = 0f
                }
                orbView?.setTilt(0f, 0f)
            } catch (_: Throwable) {}
        }

        override fun onSensorChanged(event: SensorEvent?) {
            if (event == null || !active) return
            try {
                val vals = event.values ?: return
                if (vals.size < 3) return
                var rawX = 0f
                var rawY = 0f
                if (event.sensor.type == Sensor.TYPE_GAME_ROTATION_VECTOR) {
                    val vec = if (vals.size > 4) vals.copyOfRange(0, 4) else vals
                    SensorManager.getRotationMatrixFromVector(rotMatrix, vec)
                    SensorManager.getOrientation(rotMatrix, orient)
                    val pitch = orient[1] // rad
                    val roll = orient[2]  // rad
                    if (baselinePitch == null) baselinePitch = pitch
                    val dp = pitch - (baselinePitch ?: pitch)
                    rawX = (roll * 1.4f).coerceIn(-0.45f, 0.45f)
                    rawY = (dp * 1.4f).coerceIn(-0.45f, 0.45f)
                } else if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                    rawX = (-vals[0] / 18f).coerceIn(-0.45f, 0.45f)
                    rawY = ((vals[1] - 5.5f) / 18f).coerceIn(-0.45f, 0.45f)
                }

                if (!rawX.isFinite() || !rawY.isFinite()) return

                // Smooth low-pass filter for buttery motion
                smoothX += (rawX - smoothX) * 0.14f
                smoothY += (rawY - smoothY) * 0.14f

                val density = ctx.resources.displayMetrics.density
                targets.forEach { (v, depth) ->
                    if (!v.isPressed) {
                        v.translationX = smoothX * depth * 12f * density
                        v.translationY = smoothY * depth * 8f * density
                        v.rotationY = smoothX * depth * 6.5f
                        v.rotationX = -smoothY * depth * 5.0f
                    }
                }
                orbView?.setTilt(smoothX * 22f, smoothY * 18f)
            } catch (_: Throwable) {}
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }
}
