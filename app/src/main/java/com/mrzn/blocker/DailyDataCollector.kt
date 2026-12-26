/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.AppOpsManager
import android.content.Context
import android.os.Build
import android.os.Process
import com.mrzn.blocker.report.DailyData
import java.text.SimpleDateFormat
import java.util.*

object DailyDataCollector {

    fun collectForToday(context: Context): DailyData {
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return collectFor(context, dateStr)
    }

    fun collectFor(context: Context, dateStr: String): DailyData {
        val calendar = Calendar.getInstance()
        try {
            calendar.time = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateStr)!!
        } catch (_: Exception) {}

        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        val startOfDay = calendar.timeInMillis

        calendar.set(Calendar.HOUR_OF_DAY, 23)
        calendar.set(Calendar.MINUTE, 59)
        calendar.set(Calendar.SECOND, 59)
        val endOfDay = calendar.timeInMillis

        val (totalMinutes, appUsage) = collectUsageStats(context, startOfDay, endOfDay)
        val blockedEvents = LogStore.count()
        val blockedApps = BlockedAppsManager.getBlocked(context).size
        val currentStreak = try { StreakManager.getCurrentStreak(context) } catch (_: Exception) { 0 }
        val longestStreak = try { StreakManager.getBestStreak(context) } catch (_: Exception) { 0 }

        val accessOn = PermissionHelper.isAccessibilityOn(context)
        val usageOn = hasUsageAccess(context)
        val adminOn = PermissionHelper.isAdminActive(context)

        val focusSessions = if (currentStreak > 0) 1 else 0
        val uptime = if (accessOn) (endOfDay - startOfDay) / 60000L else 0L

        return DailyData(
            date = dateStr,
            screenTimeMinutes = totalMinutes,
            appUsage = appUsage,
            blockedApps = blockedApps,
            blockedContentEvents = blockedEvents,
            focusSessions = focusSessions,
            protectionServiceUptimeMinutes = uptime.toInt(),
            accessibilityOn = accessOn,
            usageStatsOn = usageOn,
            deviceAdminOn = adminOn,
            currentStreak = currentStreak,
            longestStreak = longestStreak,
            completedGoals = 0,
            totalGoals = 0
        )
    }

    private fun collectUsageStats(context: Context, start: Long, end: Long): Pair<Int, Map<String, Int>> {
        val map = mutableMapOf<String, Int>()
        var total = 0L
        try {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as android.app.usage.UsageStatsManager
            val stats = usm.queryUsageStats(android.app.usage.UsageStatsManager.INTERVAL_DAILY, start, end)
            if (stats != null) {
                for (s in stats) {
                    if (s.totalTimeInForeground > 0) {
                        val min = (s.totalTimeInForeground / 60000).toInt()
                        if (min > 0) {
                            map[s.packageName] = min
                            total += s.totalTimeInForeground
                        }
                    }
                }
            }
        } catch (_: Exception) {}
        return (total / 60000).toInt() to map
    }

    fun hasUsageAccess(context: Context): Boolean = try {
        val appOps = context.getSystemService(AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        mode == AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) { false }
}
