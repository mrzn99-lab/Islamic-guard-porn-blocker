/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.graphics.*
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.Surface
import android.view.View
import android.view.WindowManager
import kotlin.math.*

class QiblaCompassView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs), SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private var useRotationVector = false
    private var sensorAvailable = true
    private var sensorAccuracy = SensorManager.SENSOR_STATUS_ACCURACY_HIGH

    private val gravity = FloatArray(3)
    private val geomagnetic = FloatArray(3)
    private var gravityReady = false
    private var magReady = false
    private val rotMat = FloatArray(9)
    private val remapped = FloatArray(9)
    private val orient = FloatArray(3)
    private val lpAlpha = 0.85f

    private var heading = 0f
    private var headingInit = false
    private var declination = 0f
    private var qiblaBearing = 0f
    private var distanceKm = 0.0
    private var hasLocation = false
    private var aligned = false
    private val alignTolerance = 3f

    /** Callback delivers (relativeAngleDeg, trueQiblaBearingDeg, isAligned, hasSensor) */
    private var onDegreeChanged: ((Float) -> Unit)? = null
    private var onQiblaUpdate: ((relativeDeg: Float, qiblaBearingDeg: Float, isAligned: Boolean, hasSensor: Boolean) -> Unit)? = null

    private var cx = 0f
    private var cy = 0f
    private var radius = 0f

    private val dialPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 6f
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD
    }

    private val needleNPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF1744"); style = Paint.Style.FILL
    }
    private val needleEPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2979FF"); style = Paint.Style.FILL
    }
    private val needleSPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00E676"); style = Paint.Style.FILL
    }
    private val needleWPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFC107"); style = Paint.Style.FILL
    }
    private val qiblaArrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFC107"); style = Paint.Style.FILL
    }

    private val needlePath = Path()

    init {
        useRotationVector = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null
        sensorAvailable = if (useRotationVector) {
            true
        } else {
            sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null &&
                sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null
        }
    }

    fun setOnDegreeChangedListener(listener: (Float) -> Unit) {
        onDegreeChanged = listener
        if (hasLocation) notifyListeners()
    }

    fun setOnQiblaUpdateListener(
        listener: (relativeDeg: Float, qiblaBearingDeg: Float, isAligned: Boolean, hasSensor: Boolean) -> Unit
    ) {
        onQiblaUpdate = listener
        if (hasLocation) notifyListeners()
    }

    fun getQiblaBearing(): Float = qiblaBearing
    fun hasCompassSensor(): Boolean = sensorAvailable

    fun setLocation(lat: Double, lon: Double) {
        val kaabaLat = 21.4225
        val kaabaLon = 39.8262

        declination = try {
            GeomagneticField(lat.toFloat(), lon.toFloat(), 0f, System.currentTimeMillis()).declination
        } catch (_: Exception) { 0f }

        val lat1 = Math.toRadians(lat)
        val lon1 = Math.toRadians(lon)
        val lat2 = Math.toRadians(kaabaLat)
        val lon2 = Math.toRadians(kaabaLon)
        val dLon = lon2 - lon1

        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        qiblaBearing = (((Math.toDegrees(atan2(y, x)) % 360.0) + 360.0) % 360.0).toFloat()

        val dLat = lat2 - lat1
        val a = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLon / 2).pow(2)
        distanceKm = 6371.0 * 2.0 * atan2(sqrt(a), sqrt(max(0.0, 1.0 - a)))

        hasLocation = true
        notifyListeners()
        invalidate()
    }

    private fun notifyListeners() {
        val relative = if (headingInit) {
            ((qiblaBearing - heading) % 360f + 360f) % 360f
        } else {
            qiblaBearing
        }
        onDegreeChanged?.invoke(relative)
        onQiblaUpdate?.invoke(relative, qiblaBearing, aligned, sensorAvailable)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        registerSensors()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        sensorManager.unregisterListener(this)
    }

    fun registerSensors() {
        sensorManager.unregisterListener(this)
        if (useRotationVector) {
            sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
        } else if (sensorAvailable) {
            sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
            sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                val v = if (event.values.size > 4) event.values.copyOfRange(0, 4) else event.values
                SensorManager.getRotationMatrixFromVector(rotMat, v)
                computeHeading()
            }
            Sensor.TYPE_ACCELEROMETER -> {
                lowPass(gravity, event.values, gravityReady)
                gravityReady = true
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                lowPass(geomagnetic, event.values, magReady)
                magReady = true
            }
        }
        if (!useRotationVector && gravityReady && magReady) {
            if (SensorManager.getRotationMatrix(rotMat, null, gravity, geomagnetic)) {
                computeHeading()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        sensorAccuracy = accuracy
    }

    private fun lowPass(out: FloatArray, input: FloatArray, ready: Boolean) {
        for (i in 0..2) {
            out[i] = if (ready) lpAlpha * out[i] + (1 - lpAlpha) * input[i] else input[i]
        }
    }

    private fun getDisplayRotation(): Int {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.display?.rotation ?: Surface.ROTATION_0
            } else {
                @Suppress("DEPRECATION")
                (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.rotation
            }
        } catch (_: Exception) {
            Surface.ROTATION_0
        }
    }

    private fun computeHeading() {
        val remappedSuccess = when (getDisplayRotation()) {
            Surface.ROTATION_90 -> SensorManager.remapCoordinateSystem(rotMat, SensorManager.AXIS_Y, SensorManager.AXIS_MINUS_X, remapped)
            Surface.ROTATION_180 -> SensorManager.remapCoordinateSystem(rotMat, SensorManager.AXIS_MINUS_X, SensorManager.AXIS_MINUS_Y, remapped)
            Surface.ROTATION_270 -> SensorManager.remapCoordinateSystem(rotMat, SensorManager.AXIS_MINUS_Y, SensorManager.AXIS_X, remapped)
            else -> false
        }
        val activeMat = if (remappedSuccess) remapped else rotMat
        SensorManager.getOrientation(activeMat, orient)

        var target = Math.toDegrees(orient[0].toDouble()).toFloat() + declination
        target = ((target % 360f) + 360f) % 360f

        if (!headingInit) {
            heading = target
            headingInit = true
        } else {
            val diff = shortestDiff(target - heading)
            heading = ((heading + diff * 0.18f) % 360f + 360f) % 360f
        }

        val nowAligned = hasLocation && abs(shortestDiff(qiblaBearing - heading)) <= alignTolerance
        if (nowAligned != aligned) {
            aligned = nowAligned
            if (aligned) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }

        notifyListeners()
        invalidate()
    }

    private fun shortestDiff(d: Float): Float {
        var x = d % 360f
        if (x > 180f) x -= 360f
        if (x < -180f) x += 360f
        return x
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        cx = w / 2f
        cy = h / 2f
        radius = min(w, h) / 2f * 0.88f

        dialPaint.shader = RadialGradient(
            cx, cy, radius,
            intArrayOf(Color.parseColor("#17332A"), Color.parseColor("#0A1510")),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
    }

    private fun px(angleDeg: Float, r: Float) =
        cx + r * sin(Math.toRadians(angleDeg.toDouble())).toFloat()

    private fun py(angleDeg: Float, r: Float) =
        cy - r * cos(Math.toRadians(angleDeg.toDouble())).toFloat()

    private fun drawCentered(c: Canvas, text: String, x: Float, y: Float, p: Paint) {
        c.drawText(text, x, y - (p.descent() + p.ascent()) / 2f, p)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (radius <= 0f) return

        val accent = if (aligned) Color.parseColor("#FFC107") else Color.parseColor("#00E676")
        borderPaint.color = accent

        canvas.drawCircle(cx, cy, radius, dialPaint)
        canvas.drawCircle(cx, cy, radius, borderPaint)

        canvas.save()
        canvas.rotate(-heading, cx, cy)

        for (i in 0 until 360 step 15) {
            val len = if (i % 45 == 0) 0.10f else 0.05f
            tickPaint.strokeWidth = if (i % 45 == 0) 4f else 2f
            val outer = radius * 0.95f
            val inner = outer - radius * len
            canvas.drawLine(px(i.toFloat(), inner), py(i.toFloat(), inner), px(i.toFloat(), outer), py(i.toFloat(), outer), tickPaint)
        }

        textPaint.textSize = radius * 0.12f
        textPaint.color = Color.parseColor("#FF1744")
        drawCentered(canvas, "N", px(0f, radius * 0.75f), py(0f, radius * 0.75f), textPaint)
        textPaint.color = Color.WHITE
        drawCentered(canvas, "E", px(90f, radius * 0.75f), py(90f, radius * 0.75f), textPaint)
        drawCentered(canvas, "S", px(180f, radius * 0.75f), py(180f, radius * 0.75f), textPaint)
        drawCentered(canvas, "W", px(270f, radius * 0.75f), py(270f, radius * 0.75f), textPaint)

        val nl = radius * 0.35f
        val nw = radius * 0.03f

        needlePath.reset()
        needlePath.moveTo(cx, cy - nl); needlePath.lineTo(cx - nw, cy); needlePath.lineTo(cx + nw, cy); needlePath.close()
        canvas.drawPath(needlePath, needleNPaint)

        needlePath.reset()
        needlePath.moveTo(cx, cy + nl); needlePath.lineTo(cx - nw, cy); needlePath.lineTo(cx + nw, cy); needlePath.close()
        canvas.drawPath(needlePath, needleSPaint)

        needlePath.reset()
        needlePath.moveTo(cx + nl, cy); needlePath.lineTo(cx, cy - nw); needlePath.lineTo(cx, cy + nw); needlePath.close()
        canvas.drawPath(needlePath, needleEPaint)

        needlePath.reset()
        needlePath.moveTo(cx - nl, cy); needlePath.lineTo(cx, cy - nw); needlePath.lineTo(cx, cy + nw); needlePath.close()
        canvas.drawPath(needlePath, needleWPaint)

        if (hasLocation) {
            canvas.save()
            canvas.rotate(qiblaBearing, cx, cy)
            val ql = radius * 0.86f
            needlePath.reset()
            needlePath.moveTo(cx, cy - ql)
            needlePath.lineTo(cx - radius * 0.055f, cy - ql + radius * 0.11f)
            needlePath.lineTo(cx + radius * 0.055f, cy - ql + radius * 0.11f)
            needlePath.close()
            canvas.drawPath(needlePath, qiblaArrowPaint)
            canvas.restore()
        }

        canvas.restore()

        val line1 = if (hasLocation) "Qibla: ${qiblaBearing.roundToInt()}°" else "Searching..."
        val line2 = if (hasLocation) "Distance to Makkah: ${distanceKm.roundToInt()} km" else "Waiting for location"

        textPaint.color = if (aligned) Color.parseColor("#FFC107") else Color.WHITE
        textPaint.textSize = radius * 0.12f
        drawCentered(canvas, line1, cx, cy + radius * 0.50f, textPaint)

        textPaint.color = Color.parseColor("#B0FFFFFF")
        textPaint.textSize = radius * 0.06f
        drawCentered(canvas, line2, cx, cy + radius * 0.62f, textPaint)
    }
}
