/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.KeyguardManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.SharedPreferences
import android.os.PowerManager
import android.os.SystemClock
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Per-app daily time limit & accurate foreground usage tracker (paired with TrustedPerson PIN).
 *
 * Uses live wall-clock Accessibility ticks + strictly bounded UsageEvents sessions (never coarse
 * queryAndAggregateUsageStats buckets, which leak yesterday's usage and pre-timer sessions).
 */
object AppTimerManager {

    private const val PREF = "app_timer_prefs"
    private const val KEY_DAY = "usage_day"
    private const val LIMIT_PREFIX = "limit_min_"
    private const val USED_PREFIX = "used_ms_"
    private const val BONUS_PREFIX = "bonus_min_"
    private const val UNLOCK_PREFIX = "unlock_day_"
    private const val BASELINE_PREFIX = "baseline_at_"

    @Volatile private var cachedSysUsageAt = 0L
    @Volatile private var cachedSysUsageMap: Map<String, Long> = emptyMap()
    @Volatile private var lastTickPkg = ""
    @Volatile private var lastTickElapsedMs = 0L

    private fun prefs(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    private fun todayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun todayMidnightMs(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    @Synchronized
    private fun ensureToday(c: Context): SharedPreferences {
        val sp = prefs(c)
        val today = todayKey()
        if (sp.getString(KEY_DAY, "") != today) {
            val ed = sp.edit()
            for (k in sp.all.keys) {
                if (k.startsWith(USED_PREFIX) ||
                    k.startsWith(BONUS_PREFIX) ||
                    k.startsWith(UNLOCK_PREFIX) ||
                    k.startsWith(BASELINE_PREFIX)
                ) {
                    ed.remove(k)
                }
            }
            ed.putString(KEY_DAY, today).commit()
            cachedSysUsageAt = 0L
            cachedSysUsageMap = emptyMap()
            lastTickPkg = ""
            lastTickElapsedMs = 0L
        }
        return sp
    }

    fun invalidateUsageCache() {
        cachedSysUsageAt = 0L
        cachedSysUsageMap = emptyMap()
    }

    fun getLimitMinutes(c: Context, pkg: String): Int =
        prefs(c).getInt(LIMIT_PREFIX + pkg, 0).coerceAtLeast(0)

    @Synchronized
    fun setLimitMinutes(c: Context, pkg: String, minutes: Int) {
        val sp = ensureToday(c)
        if (minutes <= 0) {
            sp.edit()
                .remove(LIMIT_PREFIX + pkg)
                .remove(BONUS_PREFIX + pkg)
                .remove(UNLOCK_PREFIX + pkg)
                .remove(BASELINE_PREFIX + pkg)
                .remove(USED_PREFIX + pkg)
                .commit()
            if (lastTickPkg == pkg) {
                lastTickPkg = ""
                lastTickElapsedMs = 0L
            }
        } else {
            val oldLimit = sp.getInt(LIMIT_PREFIX + pkg, 0).coerceAtLeast(0)
            val ed = sp.edit()
                .putInt(LIMIT_PREFIX + pkg, minutes)
                .remove(UNLOCK_PREFIX + pkg)
            if (oldLimit <= 0) {
                // Fresh timer enabled: start counting from 0 at this exact timestamp so
                // earlier/yesterday usage cannot immediately lock out the newly timed app.
                ed.putLong(BASELINE_PREFIX + pkg, System.currentTimeMillis())
                ed.putLong(USED_PREFIX + pkg, 0L)
                ed.remove(BONUS_PREFIX + pkg)
                if (lastTickPkg == pkg) {
                    lastTickPkg = ""
                    lastTickElapsedMs = 0L
                }
            }
            ed.commit()
        }
        invalidateUsageCache()
    }

    fun getBonusMinutesToday(c: Context, pkg: String): Int =
        ensureToday(c).getInt(BONUS_PREFIX + pkg, 0).coerceAtLeast(0)

    @Synchronized
    fun grantBonusMinutes(c: Context, pkg: String, extraMinutes: Int) {
        val sp = ensureToday(c)
        val usedMs = getUsedMsToday(c, pkg)
        val currentUsedMinCeil = ((usedMs + 59_999L) / 60_000L).toInt()
        val base = getLimitMinutes(c, pkg)
        val currentBonus = getBonusMinutesToday(c, pkg)
        val effective = base + currentBonus
        val targetMin = maxOf(effective, currentUsedMinCeil) + extraMinutes
        val newBonus = (targetMin - base).coerceAtLeast(currentBonus + extraMinutes)
        sp.edit().putInt(BONUS_PREFIX + pkg, newBonus).commit()
        invalidateUsageCache()
    }

    fun getEffectiveLimitMinutes(c: Context, pkg: String): Int {
        val base = getLimitMinutes(c, pkg)
        if (base <= 0) return 0
        return base + getBonusMinutesToday(c, pkg)
    }

    fun isUnlockedToday(c: Context, pkg: String): Boolean =
        ensureToday(c).getBoolean(UNLOCK_PREFIX + pkg, false)

    @Synchronized
    fun unlockForToday(c: Context, pkg: String) {
        ensureToday(c).edit().putBoolean(UNLOCK_PREFIX + pkg, true).commit()
    }

    private fun isDeviceUnlockedAndAwake(c: Context): Boolean {
        val pm = c.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm != null && !pm.isInteractive) return false
        val km = c.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km != null && km.isKeyguardLocked) return false
        if (LockedPageActivity.hasActiveFullLock() || WhitelistBlockActivity.isShowing) return false
        return true
    }

    /** Records foreground duration ticks using real monotonic elapsed time when pkg is genuinely active. */
    @Synchronized
    fun recordTick(c: Context, pkg: String, fallbackDeltaMs: Long) {
        if (fallbackDeltaMs <= 0L || pkg.isBlank() || pkg == "unknown") return
        if (pkg == c.packageName || pkg == "com.android.systemui") return
        if (!isDeviceUnlockedAndAwake(c)) {
            lastTickPkg = ""
            lastTickElapsedMs = 0L
            return
        }

        val limit = getLimitMinutes(c, pkg)
        if (limit <= 0) return

        val nowEl = SystemClock.elapsedRealtime()
        val delta = if (lastTickPkg == pkg && lastTickElapsedMs > 0L) {
            val raw = nowEl - lastTickElapsedMs
            if (raw in 50L..2_500L) raw else if (raw < 50L) 0L else fallbackDeltaMs.coerceAtMost(1_000L)
        } else {
            fallbackDeltaMs.coerceAtMost(600L)
        }
        lastTickPkg = pkg
        lastTickElapsedMs = nowEl
        if (delta <= 0L) return

        val sp = ensureToday(c)
        val cur = sp.getLong(USED_PREFIX + pkg, 0L)
        sp.edit().putLong(USED_PREFIX + pkg, cur + delta).apply()
    }

    private fun isNoiseOverlayPkg(c: Context, pkg: String): Boolean {
        val low = pkg.lowercase(Locale.ROOT)
        return low == "com.android.systemui" ||
            low.contains("inputmethod") ||
            low.contains("keyboard") ||
            low.contains("gboard")
    }

    /**
     * Computes foreground durations strictly from UsageEvents bounded by [max(midnight, baselineAt), now],
     * closing sessions on PAUSE/BACKGROUND/STOP, SCREEN_NON_INTERACTIVE, KEYGUARD_SHOWN, or app switches.
     */
    private fun queryBoundedUsageEventsTodayMs(c: Context, activeFgPkg: String): Map<String, Long> {
        val now = System.currentTimeMillis()
        if (now - cachedSysUsageAt < 4_000L && cachedSysUsageAt > 0L) {
            return cachedSysUsageMap
        }

        val sp = ensureToday(c)
        val allPrefs = sp.all
        val midnight = todayMidnightMs()
        val baselines = HashMap<String, Long>()
        var earliestStart = now

        for ((k, v) in allPrefs) {
            if (k.startsWith(LIMIT_PREFIX) && v is Int && v > 0) {
                val pkg = k.removePrefix(LIMIT_PREFIX)
                val base = sp.getLong(BASELINE_PREFIX + pkg, 0L)
                val effectiveStart = maxOf(midnight, base)
                baselines[pkg] = effectiveStart
                if (effectiveStart < earliestStart) earliestStart = effectiveStart
            }
        }

        if (baselines.isEmpty() || earliestStart >= now) {
            cachedSysUsageMap = emptyMap()
            cachedSysUsageAt = now
            return emptyMap()
        }

        val totals = HashMap<String, Long>(baselines.size)
        try {
            val usm = c.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            if (usm != null) {
                val events = usm.queryEvents(earliestStart, now)
                val ev = UsageEvents.Event()
                var openPkg: String? = null
                var openStart = 0L

                fun closeOpen(atMs: Long) {
                    val p = openPkg ?: return
                    val startMs = openStart
                    openPkg = null
                    openStart = 0L
                    val pkgBaseline = baselines[p] ?: return
                    val clippedStart = maxOf(startMs, pkgBaseline)
                    if (atMs > clippedStart) {
                        val dur = (atMs - clippedStart).coerceAtMost(now - clippedStart)
                        if (dur > 0L) {
                            totals[p] = (totals[p] ?: 0L) + dur
                        }
                    }
                }

                while (events.hasNextEvent()) {
                    events.getNextEvent(ev)
                    val ts = ev.timeStamp
                    if (ts < earliestStart || ts > now + 5_000L) continue
                    val pkg = ev.packageName ?: continue

                    @Suppress("DEPRECATION")
                    val isResume = ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                        ev.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
                    @Suppress("DEPRECATION")
                    val isPause = ev.eventType == UsageEvents.Event.ACTIVITY_PAUSED ||
                        ev.eventType == UsageEvents.Event.MOVE_TO_BACKGROUND ||
                        ev.eventType == UsageEvents.Event.ACTIVITY_STOPPED
                    val isScreenOffOrLock = ev.eventType == 16 /* SCREEN_NON_INTERACTIVE */ ||
                        ev.eventType == 17 /* KEYGUARD_SHOWN */ ||
                        ev.eventType == 26 /* DEVICE_SHUTDOWN */

                    if (isScreenOffOrLock) {
                        closeOpen(ts)
                    } else if (isResume) {
                        if (isNoiseOverlayPkg(c, pkg)) continue
                        if (openPkg != pkg) {
                            closeOpen(ts)
                            openPkg = pkg
                            openStart = ts
                        }
                    } else if (isPause) {
                        if (openPkg == pkg) {
                            closeOpen(ts)
                        }
                    }
                }

                // Only count a still-open tail if that exact package is currently foreground and unlocked
                if (openPkg != null && openPkg == activeFgPkg && isDeviceUnlockedAndAwake(c)) {
                    closeOpen(now)
                }
            }
        } catch (_: Exception) {}

        cachedSysUsageMap = totals
        cachedSysUsageAt = now
        return totals
    }

    /** Bulk helper for UI screens: computes today's used minutes for limited packages in one pass. */
    fun getUsedMinutesMapToday(c: Context, pkgs: Collection<String>): Map<String, Int> {
        if (pkgs.isEmpty()) return emptyMap()
        val sp = ensureToday(c)
        val fgNow = ForegroundApp.recentReported(10_000L)
        val sysMap = queryBoundedUsageEventsTodayMs(c, fgNow)
        val out = HashMap<String, Int>(pkgs.size)
        for (pkg in pkgs) {
            val localMs = sp.getLong(USED_PREFIX + pkg, 0L)
            val sysMs = sysMap[pkg] ?: 0L
            val best = maxOf(localMs, sysMs)
            out[pkg] = (best / 60_000L).toInt()
        }
        return out
    }

    fun getUsedMsToday(c: Context, pkg: String, activeFgHint: String = ""): Long {
        val sp = ensureToday(c)
        val localMs = sp.getLong(USED_PREFIX + pkg, 0L)
        val fgNow = if (activeFgHint.isNotBlank()) activeFgHint else ForegroundApp.recentReported(10_000L)
        val systemMs = queryBoundedUsageEventsTodayMs(c, fgNow)[pkg] ?: 0L
        return maxOf(localMs, systemMs)
    }

    fun getUsedMinutesToday(c: Context, pkg: String): Int =
        (getUsedMsToday(c, pkg) / 60_000L).toInt()

    fun isTimeExceeded(c: Context, pkg: String, activeFgHint: String = ""): Boolean {
        if (pkg.isBlank() || pkg == c.packageName || pkg == "com.android.systemui") return false
        val limitMin = getEffectiveLimitMinutes(c, pkg)
        if (limitMin <= 0) return false
        if (isUnlockedToday(c, pkg)) return false
        val usedMs = getUsedMsToday(c, pkg, activeFgHint)
        return usedMs >= limitMin * 60_000L
    }

    fun getAllLimitedPackages(c: Context): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        for ((k, v) in prefs(c).all) {
            if (k.startsWith(LIMIT_PREFIX) && v is Int && v > 0) {
                out[k.removePrefix(LIMIT_PREFIX)] = v
            }
        }
        return out
    }
}
