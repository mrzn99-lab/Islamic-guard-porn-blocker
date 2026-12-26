/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker.report

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object ReportAnalyzer {

    private val MILESTONES = intArrayOf(1, 3, 7, 14, 21, 30, 40, 60, 90, 120, 180, 365)

    fun analyze(today: DailyData, yesterday: DailyData?): AnalyzedReport =
        analyzeRich(today, yesterday, WeeklyBaseline())

    fun analyzeRich(
        today: DailyData,
        yesterday: DailyData?,
        baseline: WeeklyBaseline
    ): AnalyzedReport {
        val critical = mutableListOf<String>()
        val positive = mutableListOf<String>()
        val negative = mutableListOf<String>()

        if (!today.accessibilityOn) critical.add("ACCESSIBILITY_OFF")
        if (!today.usageStatsOn) critical.add("USAGE_STATS_OFF")
        if (today.protectionServiceUptimeMinutes == 0) critical.add("PROTECTION_OFF")

        val comparison = if (yesterday != null) {
            val stChange = today.screenTimeMinutes - yesterday.screenTimeMinutes
            val blockedChange = today.blockedContentEvents - yesterday.blockedContentEvents
            val focusChange = today.focusSessions - yesterday.focusSessions
            val pct = if (yesterday.screenTimeMinutes > 10) {
                ((stChange * 100f) / yesterday.screenTimeMinutes).toInt()
            } else 0
            val vsWeekScreen = if (baseline.sampleDays > 0) today.screenTimeMinutes - baseline.avgScreenMinutes else 0
            val vsWeekBlocks = if (baseline.sampleDays > 0) today.blockedContentEvents - baseline.avgBlocks else 0

            val trend = when {
                stChange < -15 -> ComparisonResult.Trend.DOWN
                stChange > 15 -> ComparisonResult.Trend.UP
                else -> ComparisonResult.Trend.STABLE
            }
            ComparisonResult(
                screenTimeChangeMinutes = stChange,
                blockedEventsChange = blockedChange,
                focusSessionsChange = focusChange,
                trend = trend,
                screenTimeDeltaPct = pct,
                vsWeeklyScreenMinutes = vsWeekScreen,
                vsWeeklyBlocks = vsWeekBlocks
            )
        } else if (baseline.sampleDays > 0) {
            ComparisonResult(
                screenTimeChangeMinutes = today.screenTimeMinutes - baseline.avgScreenMinutes,
                blockedEventsChange = today.blockedContentEvents - baseline.avgBlocks,
                focusSessionsChange = 0,
                trend = ComparisonResult.Trend.STABLE,
                vsWeeklyScreenMinutes = today.screenTimeMinutes - baseline.avgScreenMinutes,
                vsWeeklyBlocks = today.blockedContentEvents - baseline.avgBlocks
            )
        } else null

        if (today.screenTimeMinutes > 240) negative.add("HIGH_SCREEN_TIME")
        if (today.blockedContentEvents >= 8) negative.add("MANY_BLOCKS_TODAY")
        if (today.resetsToday > 0) negative.add("RELAPSE_TODAY")
        if (today.screenTimeMinutes in 1..90) positive.add("LOW_SCREEN_TIME")
        if (today.blockedContentEvents == 0 && today.accessibilityOn) positive.add("ZERO_TRIGGER_DAY")
        if (today.currentStreak > 0) positive.add("STREAK_ACTIVE")
        if (today.currentStreak >= 7) positive.add("WEEK_STREAK")
        if (comparison != null && comparison.screenTimeChangeMinutes <= -20) positive.add("SCREEN_DROP")
        if (comparison != null && comparison.blockedEventsChange <= -3) positive.add("TEMPTATION_DROP")

        val dominantCat = today.categoryCounts.entries.maxByOrNull { it.value }?.key ?: ""
        val peakEntry = today.hourlyBlocks.entries.maxByOrNull { it.value }
        val peakHour = peakEntry?.key ?: -1
        val peakCount = peakEntry?.value ?: 0
        val riskWindow = when {
            peakHour < 0 -> RiskWindow.NONE
            peakHour >= 22 || peakHour <= 4 -> RiskWindow.LATE_NIGHT
            peakHour in 5..11 -> RiskWindow.MORNING
            peakHour in 12..16 -> RiskWindow.AFTERNOON
            else -> RiskWindow.EVENING
        }

        val nextMilestone = MILESTONES.firstOrNull { it > today.currentStreak } ?: (today.currentStreak + 30)
        val daysToMilestone = (nextMilestone - today.currentStreak).coerceAtLeast(0)

        val isFriday = try {
            val cal = Calendar.getInstance()
            SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(today.date)?.let { cal.time = it }
            cal.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
        } catch (_: Exception) {
            false
        }

        val reelsCount = today.categoryCounts["REELS"] ?: 0
        val searchWebCount = (today.categoryCounts["SEARCH"] ?: 0) + (today.categoryCounts["WEB"] ?: 0)
        val totalBlocks = today.blockedContentEvents.coerceAtLeast(1)

        val archetype = when {
            critical.isNotEmpty() -> DayArchetype.SHIELD_WARNING
            today.resetsToday > 0 -> DayArchetype.RELAPSE_RECOVERY
            yesterday != null && yesterday.blockedContentEvents >= 4 &&
                today.blockedContentEvents <= yesterday.blockedContentEvents / 2 -> DayArchetype.STRONG_COMEBACK
            comparison != null && comparison.screenTimeChangeMinutes <= -30 -> DayArchetype.STRONG_COMEBACK
            today.blockedContentEvents == 0 && today.currentStreak >= 1 -> DayArchetype.ZERO_TRIGGER_VICTORY
            today.blockedContentEvents >= 6 -> DayArchetype.FIERCE_BATTLE_SURVIVED
            riskWindow == RiskWindow.LATE_NIGHT && peakCount >= 2 -> DayArchetype.LATE_NIGHT_PATTERN
            reelsCount >= 2 && (reelsCount * 100 / totalBlocks) >= 50 -> DayArchetype.REELS_BATTLE
            searchWebCount >= 2 && (searchWebCount * 100 / totalBlocks) >= 50 -> DayArchetype.WEB_SEARCH_BATTLE
            today.currentStreak in MILESTONES || daysToMilestone in 1..2 -> DayArchetype.MILESTONE_MOMENTUM
            else -> DayArchetype.STEADY_DISCIPLINE
        }

        val category = when (archetype) {
            DayArchetype.SHIELD_WARNING -> ReportCategory.SECURITY_PERMISSION_WARNING
            DayArchetype.MILESTONE_MOMENTUM, DayArchetype.ZERO_TRIGGER_VICTORY -> ReportCategory.DAILY_ACHIEVEMENT
            DayArchetype.LATE_NIGHT_PATTERN -> ReportCategory.IMPROVEMENT_SUGGESTIONS
            DayArchetype.FIERCE_BATTLE_SURVIVED, DayArchetype.REELS_BATTLE, DayArchetype.WEB_SEARCH_BATTLE -> ReportCategory.PROTECTION_REPORT
            DayArchetype.STRONG_COMEBACK -> ReportCategory.WEEKLY_PROGRESS
            else -> if (today.screenTimeMinutes > 240) ReportCategory.SCREEN_TIME_REPORT else ReportCategory.DAILY_OVERVIEW
        }

        val priority = when (category) {
            ReportCategory.SECURITY_PERMISSION_WARNING -> 1
            ReportCategory.PROTECTION_REPORT -> 2
            ReportCategory.SCREEN_TIME_REPORT -> 3
            ReportCategory.DAILY_ACHIEVEMENT -> 4
            ReportCategory.FOCUS_PRODUCTIVITY_REPORT -> 5
            ReportCategory.IMPROVEMENT_SUGGESTIONS -> 6
            ReportCategory.WEEKLY_PROGRESS -> 7
            ReportCategory.APP_USAGE_REPORT -> 8
            ReportCategory.DAILY_OVERVIEW -> 9
            ReportCategory.NEUTRAL_REPORT -> 10
        }

        return AnalyzedReport(
            category = category,
            priority = priority,
            data = today,
            comparison = comparison,
            criticalIssues = critical,
            positiveFindings = positive,
            negativeFindings = negative,
            archetype = archetype,
            dominantCategory = dominantCat,
            peakRiskHour = peakHour,
            peakRiskCount = peakCount,
            riskWindow = riskWindow,
            nextMilestoneDays = nextMilestone,
            daysToMilestone = daysToMilestone,
            isFriday = isFriday,
            baseline = baseline
        )
    }
}
