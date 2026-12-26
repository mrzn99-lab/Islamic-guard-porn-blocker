/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build

/**
 * Reliable foreground app detection combining UsageEvents + immediate Accessibility window signals.
 * Ignores floating OEM overlay chrome (smartsidebar, keyboards, systemui) so the true active app remains visible.
 */
object ForegroundApp {

    private const val FIRST_LOOKBACK_MS = 2 * 60 * 60 * 1000L

    @Volatile private var current = "unknown"
    @Volatile private var lastEventTime = 0L
    @Volatile private var lastQuery = 0L
    @Volatile private var reportedPkg = ""
    @Volatile private var reportedAt = 0L

    fun isOverlayChrome(pkg: String): Boolean {
        if (pkg.isBlank()) return true
        return pkg == "com.android.systemui" ||
            pkg.contains("inputmethod", true) ||
            pkg.contains("keyboard", true) ||
            pkg.contains("gboard", true) ||
            pkg.contains("smartsidebar", true) ||
            pkg.contains("floatassistant", true) ||
            pkg.contains("edgepanel", true) ||
            pkg.contains("cocktailbar", true)
    }

    /** Called synchronously by BlockerAccessibilityService whenever a window opens. */
    fun report(pkg: String) {
        if (isOverlayChrome(pkg)) return
        reportedPkg = pkg
        reportedAt = System.currentTimeMillis()
    }

    /** Returns the latest Accessibility-reported package if it occurred within [maxAgeMs]. */
    fun recentReported(maxAgeMs: Long = 15_000L): String {
        val p = reportedPkg
        if (p.isBlank()) return ""
        return if (System.currentTimeMillis() - reportedAt <= maxAgeMs) p else ""
    }

    private fun isForegroundEvent(eventType: Int): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            eventType == UsageEvents.Event.ACTIVITY_RESUMED
        } else {
            @Suppress("DEPRECATION")
            eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
        }
    }

    @Synchronized
    fun get(ctx: Context): String {
        return try {
            val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()
            val from = if (lastQuery == 0L) now - FIRST_LOOKBACK_MS else (lastQuery - 1_000L).coerceAtLeast(0L)
            val events = usm.queryEvents(from, now)
            val event = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (isForegroundEvent(event.eventType)) {
                    val pkg = event.packageName
                    if (!pkg.isNullOrBlank() && !isOverlayChrome(pkg) && event.timeStamp >= lastEventTime) {
                        lastEventTime = event.timeStamp
                        current = pkg
                    }
                }
            }
            lastQuery = now

            // Prefer live Accessibility window switch as soon as it occurs at or after UsageEvents timestamp
            val rPkg = reportedPkg
            val rAt = reportedAt
            when {
                rPkg.isNotEmpty() && rAt >= lastEventTime -> rPkg
                current == "unknown" && rPkg.isNotEmpty() -> rPkg
                else -> current
            }
        } catch (e: Exception) {
            if (reportedPkg.isNotEmpty()) reportedPkg else "unknown"
        }
    }
}
