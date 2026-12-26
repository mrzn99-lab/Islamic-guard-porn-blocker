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
import android.content.SharedPreferences
import android.content.pm.PackageManager
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object StatsTracker {
    private const val PREF = "mrzn_stats"
    private const val KEY_DAY_DATA_PREFIX = "day_detail_"

    @Volatile private var lastCatKey = ""
    @Volatile private var lastCatAt = 0L

    private fun prefs(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun dateKey(offsetDays: Int = 0): String {
        val cal = Calendar.getInstance()
        if (offsetDays != 0) cal.add(Calendar.DAY_OF_YEAR, offsetDays)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    private fun today(): String = dateKey(0)

    /** Backward-compatible total daily block count (used by Orchestrator). */
    fun record(c: Context) {
        recordCategory(c, "NSFW", "")
    }

    /** Records a block event for today with category, hour-of-day, and triggering app package. */
    @Synchronized
    fun recordCategory(c: Context, category: String, pkg: String = "") {
        val now = System.currentTimeMillis()
        val dedupKey = "$category|$pkg"
        if (dedupKey == lastCatKey && now - lastCatAt < 3_000L) return
        lastCatKey = dedupKey
        lastCatAt = now

        val day = today()
        val p = prefs(c)
        val cat = category.uppercase(Locale.US).ifBlank { "OTHER" }
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

        try {
            val raw = p.getString(KEY_DAY_DATA_PREFIX + day, "{}") ?: "{}"
            val root = try { JSONObject(raw) } catch (_: Exception) { JSONObject() }

            val cats = root.optJSONObject("cats") ?: JSONObject()
            cats.put(cat, cats.optInt(cat, 0) + 1)
            root.put("cats", cats)

            val hours = root.optJSONObject("hours") ?: JSONObject()
            val hk = hour.toString()
            hours.put(hk, hours.optInt(hk, 0) + 1)
            root.put("hours", hours)

            if (pkg.isNotBlank() && pkg != "unknown" && pkg != c.packageName) {
                val pkgs = root.optJSONObject("pkgs") ?: JSONObject()
                pkgs.put(pkg, pkgs.optInt(pkg, 0) + 1)
                root.put("pkgs", pkgs)
            }

            p.edit()
                .putInt("count_total_all", p.getInt("count_total_all", 0) + 1)
                .putInt("count_$day", p.getInt("count_$day", 0) + 1)
                .putString(KEY_DAY_DATA_PREFIX + day, root.toString())
                .commit()

            pruneOldDayDetails(p)
        } catch (_: Exception) {
            p.edit()
                .putInt("count_total_all", p.getInt("count_total_all", 0) + 1)
                .putInt("count_$day", p.getInt("count_$day", 0) + 1)
                .commit()
        }
    }

    private fun pruneOldDayDetails(p: SharedPreferences) {
        val keep = (0..14).map { KEY_DAY_DATA_PREFIX + dateKey(-it) }.toSet()
        val keepCounts = (0..35).map { "count_" + dateKey(-it) }.toSet()
        val ed = p.edit()
        var dirty = false
        for (k in p.all.keys) {
            if (k.startsWith(KEY_DAY_DATA_PREFIX) && k !in keep) {
                ed.remove(k)
                dirty = true
            } else if (k.startsWith("count_20") && k !in keepCounts) {
                ed.remove(k)
                dirty = true
            }
        }
        if (dirty) ed.apply()
    }

    fun getBlocksForDate(c: Context, dateStr: String): Int =
        prefs(c).getInt("count_$dateStr", 0)

    fun getCategoryBreakdown(c: Context, dateStr: String): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        try {
            val raw = prefs(c).getString(KEY_DAY_DATA_PREFIX + dateStr, null) ?: return out
            val cats = JSONObject(raw).optJSONObject("cats") ?: return out
            val it = cats.keys()
            while (it.hasNext()) {
                val k = it.next()
                val v = cats.optInt(k, 0)
                if (v > 0) out[k] = v
            }
        } catch (_: Exception) {}
        return out
    }

    fun getHourlyBlocks(c: Context, dateStr: String): Map<Int, Int> {
        val out = LinkedHashMap<Int, Int>()
        try {
            val raw = prefs(c).getString(KEY_DAY_DATA_PREFIX + dateStr, null) ?: return out
            val hours = JSONObject(raw).optJSONObject("hours") ?: return out
            val it = hours.keys()
            while (it.hasNext()) {
                val k = it.next()
                val h = k.toIntOrNull() ?: continue
                val v = hours.optInt(k, 0)
                if (v > 0) out[h] = v
            }
        } catch (_: Exception) {}
        return out
    }

    fun getTopBlockedPackages(c: Context, dateStr: String): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        try {
            val raw = prefs(c).getString(KEY_DAY_DATA_PREFIX + dateStr, null) ?: return out
            val pkgs = JSONObject(raw).optJSONObject("pkgs") ?: return out
            val it = pkgs.keys()
            while (it.hasNext()) {
                val k = it.next()
                val v = pkgs.optInt(k, 0)
                if (v > 0) out[k] = v
            }
        } catch (_: Exception) {}
        return out
    }

    fun getUsageToday(c: Context): Int = getAccurateUsageForRange(c, startOfDayMs(0), System.currentTimeMillis()).first

    private fun startOfDayMs(offsetDays: Int): Long {
        return Calendar.getInstance().apply {
            if (offsetDays != 0) add(Calendar.DAY_OF_YEAR, offsetDays)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /**
     * Computes accurate foreground screen time (excluding systemui, launchers, keyboards, and self)
     * by pairing UsageEvents resume/pause sessions, with queryAndAggregateUsageStats fallback.
     */
    fun getAccurateUsageForRange(c: Context, startMs: Long, endMs: Long): Pair<Int, Map<String, Int>> {
        val appMapMs = LinkedHashMap<String, Long>()
        try {
            val usm = c.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return 0 to emptyMap()

            val events = usm.queryEvents(startMs, endMs)
            val event = UsageEvents.Event()
            val activeStarts = HashMap<String, Long>()

            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val pkg = event.packageName ?: continue
                if (isNoisePackage(c, pkg)) continue

                @Suppress("DEPRECATION")
                val isForeground = event.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                    event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
                @Suppress("DEPRECATION")
                val isBackground = event.eventType == UsageEvents.Event.ACTIVITY_PAUSED ||
                    event.eventType == UsageEvents.Event.MOVE_TO_BACKGROUND ||
                    event.eventType == UsageEvents.Event.ACTIVITY_STOPPED

                if (isForeground) {
                    activeStarts[pkg] = event.timeStamp
                } else if (isBackground) {
                    val started = activeStarts.remove(pkg) ?: continue
                    val delta = (event.timeStamp - started).coerceIn(0L, 4L * 60 * 60 * 1000L)
                    if (delta > 0L) {
                        appMapMs[pkg] = (appMapMs[pkg] ?: 0L) + delta
                    }
                }
            }

            // Close any still-active session cleanly up to endMs
            for ((pkg, started) in activeStarts) {
                val delta = (endMs - started).coerceIn(0L, 3L * 60 * 60 * 1000L)
                if (delta > 0L) {
                    appMapMs[pkg] = (appMapMs[pkg] ?: 0L) + delta
                }
            }

            // Fallback to aggregated stats if UsageEvents was empty on older/restricted ROMs
            if (appMapMs.isEmpty()) {
                val agg = usm.queryAndAggregateUsageStats(startMs, endMs)
                for ((pkg, st) in agg) {
                    if (isNoisePackage(c, pkg)) continue
                    val fg = st?.totalTimeInForeground ?: 0L
                    if (fg > 60_000L) {
                        appMapMs[pkg] = fg
                    }
                }
            }
        } catch (_: Exception) {}

        var totalMs = 0L
        val outMin = LinkedHashMap<String, Int>()
        for ((pkg, ms) in appMapMs.entries.sortedByDescending { it.value }) {
            totalMs += ms
            val min = (ms / 60_000L).toInt()
            if (min > 0) outMin[pkg] = min
        }
        return (totalMs / 60_000L).toInt() to outMin
    }

    fun resolveAppLabel(c: Context, pkg: String): String {
        if (pkg.isBlank()) return ""
        return try {
            val pm = c.packageManager
            val ai = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(ai).toString().trim()
        } catch (_: PackageManager.NameNotFoundException) {
            pkg.substringAfterLast('.')
        } catch (_: Exception) {
            pkg.substringAfterLast('.')
        }
    }

    private fun isNoisePackage(c: Context, pkg: String): Boolean {
        if (pkg.isBlank() || pkg == c.packageName) return true
        val low = pkg.lowercase(Locale.US)
        return low == "android" ||
            low == "com.android.systemui" ||
            low.contains("launcher") ||
            low.contains("trebuchet") ||
            low.contains("inputmethod") ||
            low.contains("keyboard") ||
            low.contains("gboard") ||
            low.contains("permissioncontroller")
    }

    private fun countLogStoreBlocks(dateStr: String?): Int {
        return try {
            val events = LogStore.all()
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            events.count { e ->
                val isRealBlock = !e.reasons.contains("SAFE_SCAN", ignoreCase = true)
                if (!isRealBlock) return@count false
                if (dateStr == null) true else fmt.format(Date(e.time)) == dateStr
            }
        } catch (_: Exception) { 0 }
    }

    fun getToday(c: Context): Int {
        val day = today()
        val stored = prefs(c).getInt("count_$day", 0)
        val logged = countLogStoreBlocks(day)
        return maxOf(stored, logged)
    }

    fun getTotal(c: Context): Int {
        val stored = prefs(c).getInt("count_total_all", 0)
        val logged = countLogStoreBlocks(null)
        return maxOf(stored, logged)
    }

    fun getLast7DaysBlocks(c: Context): List<Pair<String, Int>> {
        val out = ArrayList<Pair<String, Int>>(7)
        for (i in 6 downTo 0) {
            val key = dateKey(-i)
            val cnt = maxOf(getBlocksForDate(c, key), countLogStoreBlocks(key))
            out.add(key to cnt)
        }
        return out
    }

    fun getMergedTodayBreakdown(c: Context): Map<String, Int> {
        val day = today()
        val map = getCategoryBreakdown(c, day).toMutableMap()
        if (map.isEmpty()) {
            try {
                val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                for (e in LogStore.all()) {
                    if (e.reasons.contains("SAFE_SCAN", ignoreCase = true)) continue
                    if (fmt.format(Date(e.time)) != day) continue
                    val cat = when {
                        e.reasons.contains("REELS", ignoreCase = true) -> "REELS"
                        e.reasons.contains("SEARCH", ignoreCase = true) -> "SEARCH"
                        e.reasons.contains("GAMBLING", ignoreCase = true) -> "GAMBLING"
                        e.reasons.contains("VIDEO", ignoreCase = true) -> "VIDEO"
                        e.reasons.contains("WEB", ignoreCase = true) -> "WEB"
                        else -> "NSFW"
                    }
                    map[cat] = (map[cat] ?: 0) + 1
                }
            } catch (_: Exception) {}
        }
        return map
    }

    fun clear(c: Context) {
        prefs(c).edit().clear().commit()
    }
}
