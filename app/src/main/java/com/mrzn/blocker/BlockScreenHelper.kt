/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.Activity
import android.os.CountDownTimer
import android.widget.TextView

/**
 * Lightweight countdown helper for lock/block screens.
 * Does NOT attach any orphan TYPE_APPLICATION_OVERLAY window (LockedPageActivity + TouchShield
 * already manage touch and navigation locking cleanly without leaving frozen overlays).
 */
object BlockScreenHelper {

    private var timer: CountDownTimer? = null

    fun setup(
        activity: Activity,
        onFinish: (() -> Unit)? = null
    ) {
        val durationMs = BlockTimerManager.getNextBlockDuration(activity).coerceAtLeast(1) * 1000L
        setup(activity, durationMs, null, null, onFinish)
    }

    fun setup(
        activity: Activity,
        durationMs: Long,
        onFinish: (() -> Unit)? = null
    ) {
        setup(activity, durationMs, null, null, onFinish)
    }

    fun setup(
        activity: Activity,
        durationMs: Long,
        tvTimer: TextView?,
        onTickSec: ((Int) -> Unit)? = null,
        onFinish: (() -> Unit)? = null
    ) {
        closeOverlay()
        try { SoundHelper.playBlockSound(activity) } catch (_: Exception) {}

        val totalMs = durationMs.coerceAtLeast(1_000L)
        timer = object : CountDownTimer(totalMs, 500L) {
            override fun onTick(msLeft: Long) {
                if (activity.isFinishing || activity.isDestroyed) {
                    cancel()
                    return
                }
                val sec = ((msLeft + 999L) / 1000L).toInt().coerceAtLeast(1)
                tvTimer?.text = sec.toString()
                onTickSec?.invoke(sec)
            }

            override fun onFinish() {
                if (activity.isFinishing || activity.isDestroyed) return
                tvTimer?.text = "0"
                onFinish?.invoke()
            }
        }.start()
    }

    fun closeOverlay() {
        try { timer?.cancel() } catch (_: Exception) {}
        timer = null
    }
}
