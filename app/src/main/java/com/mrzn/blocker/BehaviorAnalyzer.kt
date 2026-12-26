/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import java.util.Calendar

object BehaviorAnalyzer {
    data class Thresholds(val immediate: Float, val pending: Float)

    fun isNight(): Boolean {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return h >= 22 || h < 5
    }

    fun isLateNight(): Boolean {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return h >= 0 && h < 4
    }

    fun getThresholds(sessionDurationMs: Long): Thresholds {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val lateNight = hour >= 23 || hour < 4
        val night = hour in 21..22 || hour in 4..5
        val longSession = sessionDurationMs > 5 * 60_000L
        val veryLong = sessionDurationMs > 15 * 60_000L

        return when {
            lateNight && veryLong -> Thresholds(0.60f, 0.45f)
            lateNight || veryLong -> Thresholds(0.70f, 0.50f)
            night || longSession -> Thresholds(0.75f, 0.55f)
            else -> Thresholds(0.85f, 0.65f)
        }
    }
}
