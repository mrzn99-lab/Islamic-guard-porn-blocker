/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

object QrCodeHelper {

    fun safeQrSize(context: Context, requested: Int): Int {
        val am = try {
            context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        } catch (_: Throwable) {
            null
        }
        val lowRam = am?.isLowRamDevice == true ||
            (Runtime.getRuntime().maxMemory() <= 192L * 1024L * 1024L)
        val cap = if (lowRam) 440 else 640
        return requested.coerceIn(240, cap)
    }

    fun generateCustomQr(context: Context, content: String, size: Int = 600): Bitmap? {
        if (content.isBlank()) return null
        val targetSize = safeQrSize(context, size)
        return try {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 1
            )
            // CRITICAL: Encode with size 0x0 to get the raw QR module matrix (~37x37–57x57)
            // instead of a giant 1000x1000 pixel BitMatrix (1,000,000 iterations + OOM/ANR!).
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
            val mW = matrix.width
            val mH = matrix.height
            if (mW <= 0 || mH <= 0) return null

            val bitmap = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.RGB_565)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)

            val paint = Paint().apply {
                color = Color.BLACK
                style = Paint.Style.FILL
                isAntiAlias = false
            }

            val cellSize = targetSize.toFloat() / maxOf(mW, mH).toFloat()
            val offsetX = (targetSize - mW * cellSize) / 2f
            val offsetY = (targetSize - mH * cellSize) / 2f
            val radius = (cellSize * 0.2f).coerceAtMost(3f)
            val rect = RectF() // Reused across all modules (zero GC churn)

            for (y in 0 until mH) {
                val top = offsetY + y * cellSize
                val bottom = top + cellSize + 0.35f
                for (x in 0 until mW) {
                    if (matrix.get(x, y)) {
                        val left = offsetX + x * cellSize
                        val right = left + cellSize + 0.35f
                        rect.set(left, top, right, bottom)
                        if (radius >= 1f) {
                            canvas.drawRoundRect(rect, radius, radius, paint)
                        } else {
                            canvas.drawRect(rect, paint)
                        }
                    }
                }
            }
            bitmap
        } catch (t: Throwable) {
            AppLog.e("QR", "generate fail: ${t.message}")
            null
        }
    }
}
