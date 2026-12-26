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

object BlockTracker {
    private const val PREF = "block_tracker"
    private const val WINDOW_MS = 5 * 60_000L
    private const val THRESHOLD = 3
    private const val LOCK_MS = 2 * 60_000L

    private fun prefs(c: Context): SharedPreferences =
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun recordBlock(c: Context, pkg: String) {
        val now = System.currentTimeMillis()
        val p = prefs(c)
        val lastTime = p.getLong("last_time_$pkg", 0L)
        var count = p.getInt("count_$pkg", 0)
        if (now - lastTime > WINDOW_MS) count = 0
        count++
        p.edit()
            .putLong("last_time_$pkg", now)
            .putInt("count_$pkg", count)
            .apply()
    }

    fun getCount(c: Context, pkg: String): Int {
        val p = prefs(c)
        val lastTime = p.getLong("last_time_$pkg", 0L)
        if (System.currentTimeMillis() - lastTime > WINDOW_MS) return 0
        return p.getInt("count_$pkg", 0)
    }

    fun shouldLockNow(c: Context, pkg: String): Boolean =
        getCount(c, pkg) >= THRESHOLD

    fun getLockDurationMs(): Long = LOCK_MS

    fun clear(c: Context, pkg: String) {
        prefs(c).edit().remove("count_$pkg").remove("last_time_$pkg").apply()
    }

    fun clearAll(c: Context) = prefs(c).edit().clear().apply()
}
