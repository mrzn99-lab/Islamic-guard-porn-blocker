/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker.report

import android.app.AppOpsManager
import android.content.Context
import android.os.Build
import android.os.Process
import com.mrzn.blocker.AppTimerManager
import com.mrzn.blocker.BlockedAppsManager
import com.mrzn.blocker.GoalsManager
import com.mrzn.blocker.PermissionHelper
import com.mrzn.blocker.StatsTracker
import com.mrzn.blocker.StreakManager
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DailyDataCollector {

    fun collectForToday(context: Context): DailyData {
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return collectFor(context, dateStr)
    }

    fun collectFor(context: Context, dateStr: String): DailyData {
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        // For past days, prefer stored end-of-day snapshot so yesterday metrics stay exact
        if (dateStr != todayStr) {
            ReportRepository.getSnapshot(context, dateStr)?.let { return it }
        }

        val calendar = Calendar.getInstance()
        try {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateStr)?.let { calendar.time = it }
        } catch (_: Exception) {}

        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startOfDay = calendar.timeInMillis

        val now = System.currentTimeMillis()
        val endOfDay = if (dateStr == todayStr) {
            now
        } else {
            calendar.set(Calendar.HOUR_OF_DAY, 23)
            calendar.set(Calendar.MINUTE, 59)
            calendar.set(Calendar.SECOND, 59)
            minOf(calendar.timeInMillis, now)
        }

        val usageOn = hasUsageAccess(context)
        val (totalMinutes, appUsage) = if (usageOn && endOfDay > startOfDay) {
            StatsTracker.getAccurateUsageForRange(context, startOfDay, endOfDay)
        } else {
            0 to emptyMap()
        }

        val blockedEvents = StatsTracker.getBlocksForDate(context, dateStr)
        val categories = StatsTracker.getCategoryBreakdown(context, dateStr)
        val hourly = StatsTracker.getHourlyBlocks(context, dateStr)
        val topTriggers = StatsTracker.getTopBlockedPackages(context, dateStr)

        val blockedApps = try { BlockedAppsManager.getBlocked(context).size } catch (_: Exception) { 0 }
        val currentStreak = try { StreakManager.getCurrentStreak(context) } catch (_: Exception) { 0 }
        val longestStreak = try { StreakManager.getBestStreak(context) } catch (_: Exception) { 0 }
        val resetsToday = if (dateStr == todayStr) {
            try { StreakManager.getResetCountToday(context) } catch (_: Exception) { 0 }
        } else 0

        val accessOn = try { PermissionHelper.isAccessibilityOn(context) } catch (_: Exception) { false }
        val adminOn = try { PermissionHelper.isAdminActive(context) } catch (_: Exception) { false }

        // Top time-consuming app today
        val topAppEntry = appUsage.entries.maxByOrNull { it.value }
        val topPkg = topAppEntry?.key ?: ""
        val topLabel = if (topPkg.isNotBlank()) StatsTracker.resolveAppLabel(context, topPkg) else ""
        val topMinutes = topAppEntry?.value ?: 0

        // Per-app daily timer discipline
        val limitedMap = try { AppTimerManager.getAllLimitedPackages(context) } catch (_: Exception) { emptyMap() }
        var exceededCount = 0
        if (dateStr == todayStr && limitedMap.isNotEmpty()) {
            for (pkg in limitedMap.keys) {
                if (try { AppTimerManager.isTimeExceeded(context, pkg) } catch (_: Exception) { false }) {
                    exceededCount++
                }
            }
        }

        // Goals summary
        val allGoals = try { GoalsManager.getAll(context) } catch (_: Exception) { emptyList() }
        val completedGoals = allGoals.count { it.completed || it.isCompleted() }
        val nextGoal = allGoals.firstOrNull { !it.completed && !it.isCompleted() }
        val goalName = nextGoal?.name ?: ""
        val goalPct = if (nextGoal != null) (nextGoal.progressPct() * 100f).toInt() else 0
        val goalDaysLeft = if (nextGoal != null) (nextGoal.targetDays - nextGoal.progressDays()).coerceAtLeast(0) else 0

        val elapsedDayMinutes = ((endOfDay - startOfDay) / 60_000L).toInt().coerceAtLeast(1)
        val uptime = if (accessOn) elapsedDayMinutes else 0
        val checkedIn = try { StreakManager.hasCheckedInToday(context) } catch (_: Exception) { false }
        val focusSessions = if (checkedIn || currentStreak > 0) 1 else 0

        val data = DailyData(
            date = dateStr,
            screenTimeMinutes = totalMinutes,
            appUsage = appUsage,
            blockedApps = blockedApps,
            blockedContentEvents = blockedEvents,
            focusSessions = focusSessions,
            protectionServiceUptimeMinutes = uptime,
            accessibilityOn = accessOn,
            usageStatsOn = usageOn,
            deviceAdminOn = adminOn,
            currentStreak = currentStreak,
            longestStreak = longestStreak,
            completedGoals = completedGoals,
            totalGoals = allGoals.size,
            categoryCounts = categories,
            hourlyBlocks = hourly,
            topTriggerApps = topTriggers,
            topUsedAppPkg = topPkg,
            topUsedAppLabel = topLabel,
            topUsedAppMinutes = topMinutes,
            resetsToday = resetsToday,
            limitedAppsCount = limitedMap.size,
            limitedAppsExceeded = exceededCount,
            activeGoalName = goalName,
            activeGoalPct = goalPct,
            activeGoalDaysLeft = goalDaysLeft
        )

        if (dateStr == todayStr) {
            ReportRepository.saveSnapshot(context, data)
        }
        return data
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
    } catch (_: Exception) {
        false
    }
}
