/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.content.SharedPreferences
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object StreakManager {

    private const val PREF = "iron_will"
    private const val DAY_MS = 24L * 60 * 60 * 1000L

    private fun prefs(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    private fun todayStr(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun startStreak(c: Context) {
        val now = System.currentTimeMillis()
        val today = todayStr()
        val dates = prefs(c).getStringSet("checkin_dates", emptySet())?.toMutableSet() ?: mutableSetOf()
        dates.add(today)
        prefs(c).edit()
            .putLong("start_time", now)
            .putString("last_checkin", today)
            .putStringSet("checkin_dates", dates)
            .putInt("total_clean", maxOf(prefs(c).getInt("total_clean", 0), dates.size))
            .putBoolean("active", true)
            .commit()
        try { IronWillWidget.updateAll(c) } catch (_: Exception) {}
        try { BadgeWidget.updateAll(c) } catch (_: Exception) {}
        try { MissionWidget.updateAll(c) } catch (_: Exception) {}
    }

    fun resetStreak(c: Context) {
        // 1. Update best_streak before resetting
        if (isActive(c)) {
            val current = getCurrentStreak(c)
            val storedBest = prefs(c).getInt("best_streak", 0)
            if (current > storedBest) {
                prefs(c).edit().putInt("best_streak", current).commit()
                AppLog.d("STREAK", "Best streak updated to $current before reset")
            }
        }

        // 2. Save reset date
        try {
            val dates = prefs(c).getStringSet("reset_dates", emptySet())?.toMutableSet() ?: mutableSetOf()
            val ts = System.currentTimeMillis()
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ts))
            dates.add("${today}_${ts}")
            prefs(c).edit().putStringSet("reset_dates", dates).commit()
        } catch (_: Exception) {}

        // 3. Reset current streak cleanly
        prefs(c).edit()
            .putLong("start_time", 0L)
            .putString("last_checkin", "")
            .putBoolean("active", false)
            .putInt("reset_count", prefs(c).getInt("reset_count", 0) + 1)
            .commit()

        try { GoalsManager.resetAllGoalsStartTime(c) } catch (_: Exception) {}

        // 4. Refresh widgets
        try { IronWillWidget.updateAll(c) } catch (_: Exception) {}
        try { BadgeWidget.updateAll(c) } catch (_: Exception) {}
        try { MissionWidget.updateAll(c) } catch (_: Exception) {}
    }

    fun isActive(c: Context): Boolean = prefs(c).getBoolean("active", false)

    fun getStartTime(c: Context): Long = prefs(c).getLong("start_time", 0L)

    fun getCurrentStreak(c: Context): Int {
        if (!isActive(c)) return 0
        val start = getStartTime(c)
        if (start <= 0L) return 0
        val diff = (System.currentTimeMillis() - start).coerceAtLeast(0L)
        return (diff / DAY_MS).toInt()
    }

    fun getElapsedTime(c: Context): Triple<Int, Int, Int> {
        if (!isActive(c)) return Triple(0, 0, 0)
        val start = getStartTime(c)
        if (start <= 0L) return Triple(0, 0, 0)
        val diff = (System.currentTimeMillis() - start).coerceAtLeast(0L)
        val days = (diff / DAY_MS).toInt()
        val hours = ((diff / (60 * 60 * 1000L)) % 24).toInt()
        val minutes = ((diff / (60 * 1000L)) % 60).toInt()
        return Triple(days, hours, minutes)
    }

    fun getInstallTime(c: Context): Long {
        var t = prefs(c).getLong("install_time", 0L)
        if (t == 0L) {
            t = try {
                c.packageManager.getPackageInfo(c.packageName, 0).firstInstallTime
            } catch (_: Exception) {
                System.currentTimeMillis()
            }
            prefs(c).edit().putLong("install_time", t).apply()
        }
        return t
    }

    fun getBestStreak(c: Context): Int {
        val stored = prefs(c).getInt("best_streak", 0)
        val current = getCurrentStreak(c)
        if (current > stored) {
            prefs(c).edit().putInt("best_streak", current).apply()
            return current
        }
        return stored
    }

    /**
     * Real cumulative clean days — never inflates with raw install age when user hasn't
     * stayed clean that long or had resets.
     */
    fun getTotalClean(c: Context): Int {
        val p = prefs(c)
        val checkedInDays = p.getStringSet("checkin_dates", emptySet())?.size ?: 0
        val current = getCurrentStreak(c)
        val best = getBestStreak(c)
        val baseline = maxOf(checkedInDays, current, best)
        if (!p.getBoolean("total_clean_recal_v2", false)) {
            p.edit()
                .putInt("total_clean", baseline)
                .putBoolean("total_clean_recal_v2", true)
                .commit()
            return baseline
        }
        val stored = p.getInt("total_clean", 0)
        return maxOf(baseline, stored)
    }

    fun hasCheckedInToday(c: Context): Boolean =
        prefs(c).getString("last_checkin", "") == todayStr()

    fun checkInToday(c: Context) {
        if (!isActive(c)) return
        if (hasCheckedInToday(c)) return
        val dates = prefs(c).getStringSet("checkin_dates", emptySet())?.toMutableSet() ?: mutableSetOf()
        val today = todayStr()
        dates.add(today)
        prefs(c).edit()
            .putString("last_checkin", today)
            .putStringSet("checkin_dates", dates)
            .putInt("total_clean", maxOf(prefs(c).getInt("total_clean", 0), dates.size, getCurrentStreak(c)))
            .apply()
        try { IronWillWidget.updateAll(c) } catch (_: Exception) {}
        try { MissionWidget.updateAll(c) } catch (_: Exception) {}
        try { BadgeWidget.updateAll(c) } catch (_: Exception) {}
    }

    fun getResetCount(c: Context): Int = prefs(c).getInt("reset_count", 0)

    fun getWeeklyActivity(c: Context): List<Boolean> {
        val result = ArrayList<Boolean>(7)
        val dates = prefs(c).getStringSet("reset_dates", emptySet()) ?: emptySet()
        val cal = Calendar.getInstance()
        for (i in 6 downTo 0) {
            cal.time = Date()
            cal.add(Calendar.DAY_OF_YEAR, -i)
            val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
            result.add(dates.any { it == d || it.startsWith(d) })
        }
        return result
    }

    fun getMonthlyResets(c: Context): List<Boolean> {
        val result = ArrayList<Boolean>(30)
        val dates = prefs(c).getStringSet("reset_dates", emptySet()) ?: emptySet()
        val cal = Calendar.getInstance()
        for (i in 29 downTo 0) {
            cal.time = Date()
            cal.add(Calendar.DAY_OF_YEAR, -i)
            val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
            result.add(dates.any { it == d || it.startsWith(d) })
        }
        return result
    }

    fun getResetCountToday(c: Context): Int = try {
        val dates = prefs(c).getStringSet("reset_dates", emptySet()) ?: emptySet()
        val today = todayStr()
        dates.count { it == today || it.startsWith(today) }
    } catch (_: Exception) { 0 }

    fun getDailyResetCounts(c: Context): Map<String, Int> = try {
        val dates = prefs(c).getStringSet("reset_dates", emptySet()) ?: emptySet()
        val map = mutableMapOf<String, Int>()
        for (entry in dates) {
            val date = entry.split("_").getOrNull(0) ?: continue
            map[date] = (map[date] ?: 0) + 1
        }
        map
    } catch (_: Exception) { emptyMap() }

    fun getRecentResetDays(c: Context, days: Int = 10): List<Pair<String, Int>> = try {
        val map = getDailyResetCounts(c)
        val cal = Calendar.getInstance()
        val out = mutableListOf<Pair<String, Int>>()
        for (i in 0 until days) {
            cal.time = Date()
            cal.add(Calendar.DAY_OF_YEAR, -i)
            val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
            val cnt = map[d] ?: 0
            if (cnt > 0) out.add(d to cnt)
        }
        out
    } catch (_: Exception) { emptyList() }

    fun getResetCountWeek(c: Context): Int = try {
        val dates = prefs(c).getStringSet("reset_dates", emptySet()) ?: emptySet()
        val cal = Calendar.getInstance()
        val weekDates = mutableSetOf<String>()
        for (i in 0..6) {
            cal.time = Date()
            cal.add(Calendar.DAY_OF_YEAR, -i)
            weekDates.add(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time))
        }
        dates.count { weekDates.any { wd -> it == wd || it.startsWith(wd) } }
    } catch (_: Exception) { 0 }

    fun getResetCountMonth(c: Context): Int = try {
        val dates = prefs(c).getStringSet("reset_dates", emptySet()) ?: emptySet()
        val cal = Calendar.getInstance()
        val monthDates = mutableSetOf<String>()
        for (i in 0..29) {
            cal.time = Date()
            cal.add(Calendar.DAY_OF_YEAR, -i)
            monthDates.add(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time))
        }
        dates.count { monthDates.any { md -> it == md || it.startsWith(md) } }
    } catch (_: Exception) { 0 }

    fun getResetCountTotal(c: Context): Int = try {
        prefs(c).getStringSet("reset_dates", emptySet())?.size ?: 0
    } catch (_: Exception) { 0 }

    fun getMonthlyActivity(c: Context): List<Boolean> {
        val result = ArrayList<Boolean>(30)
        val checkedDates = prefs(c).getStringSet("checkin_dates", emptySet()) ?: emptySet()
        val cal = Calendar.getInstance()
        for (i in 29 downTo 0) {
            cal.time = Date()
            cal.add(Calendar.DAY_OF_YEAR, -i)
            val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
            result.add(checkedDates.contains(d))
        }
        return result
    }
}
