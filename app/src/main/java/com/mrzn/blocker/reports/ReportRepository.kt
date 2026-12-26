/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker.report

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight, crash-safe repository storing:
 *  1) DailyData snapshots (up to 30 days) for real yesterday & 7-day baseline comparisons
 *  2) Same-day notification sent-guard (prevents duplicate 9 PM alerts between Alarm & WorkManager)
 *  3) Rolling phrase-history memory so daily reports never repeat phrasing across consecutive nights
 */
object ReportRepository {

    private const val PREF = "mrzn_report_repo_v2"
    private const val KEY_SNAPSHOTS = "daily_snapshots_json"
    private const val KEY_PHRASE_HISTORY = "phrase_history_json"
    private const val KEY_SENT_DATE = "last_report_sent_date"
    private const val KEY_SENT_AT = "last_report_sent_at"
    private const val KEY_LAST_BODY = "last_report_preview"
    private const val KEY_LAST_TITLE = "last_report_title"
    private const val MAX_SNAPSHOT_DAYS = 30
    private const val MAX_PHRASE_LOG = 18

    private fun prefs(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    @Synchronized
    fun wasSentForDate(c: Context, dateStr: String): Boolean =
        prefs(c).getString(KEY_SENT_DATE, "") == dateStr

    @Synchronized
    fun markSentForDate(c: Context, dateStr: String, title: String = "", body: String = "") {
        val ed = prefs(c).edit()
            .putString(KEY_SENT_DATE, dateStr)
            .putLong(KEY_SENT_AT, System.currentTimeMillis())
        if (title.isNotBlank()) ed.putString(KEY_LAST_TITLE, title)
        if (body.isNotBlank()) ed.putString(KEY_LAST_BODY, body)
        ed.apply()
    }

    @Synchronized
    fun saveSnapshot(c: Context, d: DailyData) {
        try {
            val all = loadSnapshotMap(c)
            all[d.date] = toJson(d)
            val sortedKeys = all.keys.sortedDescending().take(MAX_SNAPSHOT_DAYS)
            val arr = JSONArray()
            for (k in sortedKeys) {
                all[k]?.let { arr.put(it) }
            }
            prefs(c).edit().putString(KEY_SNAPSHOTS, arr.toString()).apply()
        } catch (_: Exception) {}
    }

    @Synchronized
    fun getSnapshot(c: Context, dateStr: String): DailyData? {
        return try {
            val obj = loadSnapshotMap(c)[dateStr] ?: return null
            fromJson(obj)
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun getWeeklyBaseline(c: Context, excludeDate: String): WeeklyBaseline {
        return try {
            val items = loadSnapshotMap(c)
                .filterKeys { it != excludeDate }
                .entries
                .sortedByDescending { it.key }
                .take(7)
                .mapNotNull { fromJson(it.value) }

            if (items.isEmpty()) return WeeklyBaseline()
            val totalScreen = items.sumOf { it.screenTimeMinutes }
            val totalBlocks = items.sumOf { it.blockedContentEvents }
            WeeklyBaseline(
                sampleDays = items.size,
                avgScreenMinutes = totalScreen / items.size,
                avgBlocks = totalBlocks / items.size,
                totalWeeklyBlocks = totalBlocks
            )
        } catch (_: Exception) {
            WeeklyBaseline()
        }
    }

    /**
     * Picks an item index from [poolSize] that has not appeared recently for [slot],
     * recording the chosen index in persistent ring-buffer history.
     */
    @Synchronized
    fun chooseFreshIndex(c: Context, slot: String, poolSize: Int, seedOffset: Int = 0): Int {
        if (poolSize <= 1) return 0
        val history = getRecentIds(c, slot)
        val avoidWindow = (poolSize - 1).coerceAtMost(8)
        val recentSet = history.takeLast(avoidWindow).toSet()
        val candidates = (0 until poolSize).filter { it !in recentSet }
        val pool = if (candidates.isNotEmpty()) candidates else {
            val last = history.lastOrNull()
            (0 until poolSize).filter { it != last }.ifEmpty { (0 until poolSize).toList() }
        }

        // Mix day-of-year, recent block count, and runtime nanos so each evening picks organically
        val mix = kotlin.math.abs(seedOffset + (System.nanoTime() and 0x7FFF).toInt())
        val chosen = pool[mix % pool.size]
        recordUsedId(c, slot, chosen)
        return chosen
    }

    private fun getRecentIds(c: Context, slot: String): MutableList<Int> {
        val list = mutableListOf<Int>()
        try {
            val root = JSONObject(prefs(c).getString(KEY_PHRASE_HISTORY, "{}") ?: "{}")
            val arr = root.optJSONArray(slot) ?: return list
            for (i in 0 until arr.length()) list.add(arr.optInt(i))
        } catch (_: Exception) {}
        return list
    }

    private fun recordUsedId(c: Context, slot: String, id: Int) {
        try {
            val root = try {
                JSONObject(prefs(c).getString(KEY_PHRASE_HISTORY, "{}") ?: "{}")
            } catch (_: Exception) {
                JSONObject()
            }
            val list = getRecentIds(c, slot)
            list.add(id)
            while (list.size > MAX_PHRASE_LOG) list.removeAt(0)
            val arr = JSONArray()
            for (x in list) arr.put(x)
            root.put(slot, arr)
            prefs(c).edit().putString(KEY_PHRASE_HISTORY, root.toString()).apply()
        } catch (_: Exception) {}
    }

    private fun loadSnapshotMap(c: Context): LinkedHashMap<String, JSONObject> {
        val map = LinkedHashMap<String, JSONObject>()
        try {
            val raw = prefs(c).getString(KEY_SNAPSHOTS, "[]") ?: "[]"
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val date = obj.optString("date", "")
                if (date.isNotBlank()) map[date] = obj
            }
        } catch (_: Exception) {}
        return map
    }

    private fun toJson(d: DailyData): JSONObject = JSONObject().apply {
        put("date", d.date)
        put("screen", d.screenTimeMinutes)
        put("blockedApps", d.blockedApps)
        put("blocks", d.blockedContentEvents)
        put("focus", d.focusSessions)
        put("uptime", d.protectionServiceUptimeMinutes)
        put("accOn", d.accessibilityOn)
        put("usageOn", d.usageStatsOn)
        put("adminOn", d.deviceAdminOn)
        put("streak", d.currentStreak)
        put("bestStreak", d.longestStreak)
        put("completedGoals", d.completedGoals)
        put("totalGoals", d.totalGoals)
        put("cats", JSONObject().apply { d.categoryCounts.forEach { (k, v) -> put(k, v) } })
        put("hours", JSONObject().apply { d.hourlyBlocks.forEach { (k, v) -> put(k.toString(), v) } })
        put("topAppPkg", d.topUsedAppPkg)
        put("topAppLabel", d.topUsedAppLabel)
        put("topAppMin", d.topUsedAppMinutes)
        put("resetsToday", d.resetsToday)
        put("limCount", d.limitedAppsCount)
        put("limExc", d.limitedAppsExceeded)
        put("goalName", d.activeGoalName)
        put("goalPct", d.activeGoalPct)
        put("goalLeft", d.activeGoalDaysLeft)
    }

    private fun fromJson(o: JSONObject): DailyData {
        val cats = LinkedHashMap<String, Int>()
        o.optJSONObject("cats")?.let { cObj ->
            val it = cObj.keys()
            while (it.hasNext()) {
                val k = it.next()
                cats[k] = cObj.optInt(k, 0)
            }
        }
        val hours = LinkedHashMap<Int, Int>()
        o.optJSONObject("hours")?.let { hObj ->
            val it = hObj.keys()
            while (it.hasNext()) {
                val k = it.next()
                k.toIntOrNull()?.let { h -> hours[h] = hObj.optInt(k, 0) }
            }
        }
        return DailyData(
            date = o.optString("date", ""),
            screenTimeMinutes = o.optInt("screen", 0),
            appUsage = emptyMap(),
            blockedApps = o.optInt("blockedApps", 0),
            blockedContentEvents = o.optInt("blocks", 0),
            focusSessions = o.optInt("focus", 0),
            protectionServiceUptimeMinutes = o.optInt("uptime", 0),
            accessibilityOn = o.optBoolean("accOn", true),
            usageStatsOn = o.optBoolean("usageOn", true),
            deviceAdminOn = o.optBoolean("adminOn", false),
            currentStreak = o.optInt("streak", 0),
            longestStreak = o.optInt("bestStreak", 0),
            completedGoals = o.optInt("completedGoals", 0),
            totalGoals = o.optInt("totalGoals", 0),
            categoryCounts = cats,
            hourlyBlocks = hours,
            topUsedAppPkg = o.optString("topAppPkg", ""),
            topUsedAppLabel = o.optString("topAppLabel", ""),
            topUsedAppMinutes = o.optInt("topAppMin", 0),
            resetsToday = o.optInt("resetsToday", 0),
            limitedAppsCount = o.optInt("limCount", 0),
            limitedAppsExceeded = o.optInt("limExc", 0),
            activeGoalName = o.optString("goalName", ""),
            activeGoalPct = o.optInt("goalPct", 0),
            activeGoalDaysLeft = o.optInt("goalLeft", 0)
        )
    }
}
