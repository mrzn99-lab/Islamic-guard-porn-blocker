/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context

object BlockTimerManager {

    private const val PREF = "block_timer_prefs"
    private const val KEY_LAST_BLOCK_TIME = "last_block_time"
    private const val KEY_BLOCK_COUNT = "block_count"

    private const val BASE_SECONDS = 9L
    private const val MAX_SECONDS = 120L // ★ ২ মিনিট
    private const val RESET_AFTER_MS = 5 * 60 * 1000L // ★ ৫ মিনিট

    private fun prefs(c: Context) = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun getNextBlockDuration(context: Context): Long {
        val p = prefs(context)
        val now = System.currentTimeMillis()
        val lastTime = p.getLong(KEY_LAST_BLOCK_TIME, 0L)
        var count = p.getInt(KEY_BLOCK_COUNT, 0)

        // ★ ৫ মিনিট পার হলে রিসেট
        if (now - lastTime > RESET_AFTER_MS) count = 0

        var duration = BASE_SECONDS
        for (i in 0 until count) {
            duration *= 2
            if (duration >= MAX_SECONDS) {
                duration = MAX_SECONDS
                break
            }
        }

        p.edit()
            .putLong(KEY_LAST_BLOCK_TIME, now)
            .putInt(KEY_BLOCK_COUNT, count + 1)
            .apply()

        return duration
    }

    fun reset(context: Context) { prefs(context).edit().clear().apply() }
}
