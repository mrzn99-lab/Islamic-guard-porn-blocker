/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper

class WidgetUpdateService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val SIX_HOURS_MS = 1L * 60 * 60 * 1000

    private val ticker = object : Runnable {
        override fun run() {
            try { IronWillWidget.updateAll(this@WidgetUpdateService) } catch (_: Exception) {}
            try { BadgeWidget.updateAll(this@WidgetUpdateService) } catch (_: Exception) {}
            try { MissionWidget.updateAll(this@WidgetUpdateService) } catch (_: Exception) {}
            // পরবর্তী update ৬ ঘন্টা পর
            handler.postDelayed(this, SIX_HOURS_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        // First update after 5 seconds
        handler.postDelayed(ticker, 5000L)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(ticker)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }
}
