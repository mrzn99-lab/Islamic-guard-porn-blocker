/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker.report

data class DailyData(
    val date: String,
    val screenTimeMinutes: Int,
    val appUsage: Map<String, Int>,
    val blockedApps: Int,
    val blockedContentEvents: Int,
    val focusSessions: Int,
    val protectionServiceUptimeMinutes: Int,
    val accessibilityOn: Boolean,
    val usageStatsOn: Boolean,
    val deviceAdminOn: Boolean,
    val currentStreak: Int,
    val longestStreak: Int,
    val completedGoals: Int,
    val totalGoals: Int,
    val categoryCounts: Map<String, Int> = emptyMap(),
    val hourlyBlocks: Map<Int, Int> = emptyMap(),
    val topTriggerApps: Map<String, Int> = emptyMap(),
    val topUsedAppPkg: String = "",
    val topUsedAppLabel: String = "",
    val topUsedAppMinutes: Int = 0,
    val resetsToday: Int = 0,
    val limitedAppsCount: Int = 0,
    val limitedAppsExceeded: Int = 0,
    val activeGoalName: String = "",
    val activeGoalPct: Int = 0,
    val activeGoalDaysLeft: Int = 0
)

data class ComparisonResult(
    val screenTimeChangeMinutes: Int,
    val blockedEventsChange: Int,
    val focusSessionsChange: Int,
    val trend: Trend,
    val screenTimeDeltaPct: Int = 0,
    val vsWeeklyScreenMinutes: Int = 0,
    val vsWeeklyBlocks: Int = 0
) {
    enum class Trend { UP, DOWN, STABLE, UNKNOWN }
}

data class WeeklyBaseline(
    val sampleDays: Int = 0,
    val avgScreenMinutes: Int = 0,
    val avgBlocks: Int = 0,
    val totalWeeklyBlocks: Int = 0
)

enum class DayArchetype {
    SHIELD_WARNING,
    RELAPSE_RECOVERY,
    ZERO_TRIGGER_VICTORY,
    FIERCE_BATTLE_SURVIVED,
    STRONG_COMEBACK,
    LATE_NIGHT_PATTERN,
    REELS_BATTLE,
    WEB_SEARCH_BATTLE,
    MILESTONE_MOMENTUM,
    STEADY_DISCIPLINE
}

enum class RiskWindow {
    NONE,
    MORNING,
    AFTERNOON,
    EVENING,
    LATE_NIGHT
}

data class AnalyzedReport(
    val category: ReportCategory,
    val priority: Int,
    val data: DailyData,
    val comparison: ComparisonResult?,
    val criticalIssues: List<String> = emptyList(),
    val positiveFindings: List<String> = emptyList(),
    val negativeFindings: List<String> = emptyList(),
    val archetype: DayArchetype = DayArchetype.STEADY_DISCIPLINE,
    val dominantCategory: String = "",
    val peakRiskHour: Int = -1,
    val peakRiskCount: Int = 0,
    val riskWindow: RiskWindow = RiskWindow.NONE,
    val nextMilestoneDays: Int = 7,
    val daysToMilestone: Int = 0,
    val isFriday: Boolean = false,
    val baseline: WeeklyBaseline = WeeklyBaseline()
)

enum class ReportCategory {
    DAILY_OVERVIEW,
    PROTECTION_REPORT,
    SCREEN_TIME_REPORT,
    APP_USAGE_REPORT,
    FOCUS_PRODUCTIVITY_REPORT,
    DAILY_ACHIEVEMENT,
    IMPROVEMENT_SUGGESTIONS,
    SECURITY_PERMISSION_WARNING,
    WEEKLY_PROGRESS,
    NEUTRAL_REPORT
}

data class GeneratedMessage(
    val titleEn: String,
    val titleBn: String,
    val bodyEn: String,
    val bodyBn: String,
    val titleHi: String = titleEn,
    val bodyHi: String = bodyEn
)
