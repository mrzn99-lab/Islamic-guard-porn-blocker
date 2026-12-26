/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.graphics.Bitmap
import android.graphics.Rect
import kotlin.math.abs

/**
 * Human presence & body part detection
 * Stage 1: Frame এ মানুষ আছে কিনা চেক করো
 */
object HumanDetector {

    private const val TARGET_SIZE = 128

    /**
     * Human presence detection using edge detection + skin analysis
     * Return: 0.0 - 1.0 (confidence)
     */
    fun detectHumanPresence(bitmap: Bitmap): Float {
        val small = if (bitmap.width > TARGET_SIZE || bitmap.height > TARGET_SIZE) {
            try {
                Bitmap.createScaledBitmap(bitmap, TARGET_SIZE, TARGET_SIZE, false)
            } catch (_: Exception) { bitmap }
        } else bitmap

        val width = small.width
        val height = small.height
        val pixels = IntArray(width * height)
        small.getPixels(pixels, 0, width, 0, 0, width, height)

        // Edge detection (Sobel on grayscale)
        var edgeCount = 0
        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                val tl = gray(pixels[(y-1)*width + x-1])
                val t  = gray(pixels[(y-1)*width + x])
                val tr = gray(pixels[(y-1)*width + x+1])
                val l  = gray(pixels[y*width + x-1])
                val r  = gray(pixels[y*width + x+1])
                val bl = gray(pixels[(y+1)*width + x-1])
                val b  = gray(pixels[(y+1)*width + x])
                val br = gray(pixels[(y+1)*width + x+1])

                val gx = (-tl + tr - 2 * l + 2 * r - bl + br)
                val gy = (-tl - 2 * t - tr + bl + 2 * b + br)
                val magnitude = abs(gx) + abs(gy)
                if (magnitude > 90) edgeCount++
            }
        }

        val edgeRatio = edgeCount.toFloat() / (width * height)
        AppLog.d("HUMAN_DETECT", "Edge ratio: $edgeRatio")

        // Skin tone detection (YCbCr)
        var skinCount = 0
        for (pixel in pixels) {
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF

            val y  = 0.299f * r + 0.587f * g + 0.114f * b
            val cb = 128 - 0.168736f * r - 0.331264f * g + 0.5f * b
            val cr = 128 + 0.5f * r - 0.418688f * g - 0.081312f * b

            if (y > 60 && y < 240 && cb > 77 && cb < 127 && cr > 133 && cr < 173) {
                skinCount++
            }
        }

        val skinRatio = skinCount.toFloat() / (width * height)
        AppLog.d("HUMAN_DETECT", "Skin ratio: $skinRatio")

        val humanScore = (edgeRatio * 0.4f + skinRatio * 0.6f).coerceIn(0f, 1f)
        AppLog.d("HUMAN_DETECT", "Human presence score: $humanScore")

        // Recycle only if we created a scaled copy
        if (small !== bitmap) {
            try { small.recycle() } catch (_: Exception) {}
        }

        return humanScore
    }

    private fun gray(p: Int): Int {
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        return (r * 77 + g * 150 + b * 29) shr 8
    }

    /**
     * Body parts detection (হাত/মুখ/পা খুঁজো)
     * Return: 0 = লুকানো, 1 = আংশিক, 2 = সম্পূর্ণ
     */
    fun detectBodyExposure(bitmap: Bitmap, region: Rect?): Int {
        val skin = try { SkinDetector.skinRatio(bitmap) } catch (_: Exception) { 0f }

        return when {
            skin > 0.40f -> {
                AppLog.d("BODY_DETECT", "সম্পূর্ণ শরীর expose (skin: $skin)")
                2
            }
            skin > 0.20f -> {
                AppLog.d("BODY_DETECT", "আংশিক expose (skin: $skin)")
                1
            }
            else -> {
                AppLog.d("BODY_DETECT", "লুকানো বা ন্যূনতম (skin: $skin)")
                0
            }
        }
    }

    fun identifyBodyParts(bitmap: Bitmap, exposure: Int): String {
        return when (exposure) {
            2 -> "FULL_BODY"
            1 -> "PARTIAL_BODY"
            else -> "COVERED"
        }
    }
}
