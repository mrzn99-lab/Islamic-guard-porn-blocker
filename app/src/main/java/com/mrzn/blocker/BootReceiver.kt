/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.mrzn.blocker.report.ReportScheduler

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        try {
            AppLog.d("BOOT", "Boot/Time event: ${intent.action}")
            try { PrayerAlarmScheduler.scheduleNext(context) } catch (_: Exception) {}
            try { ReportScheduler.ensureScheduledAndCatchUp(context) } catch (_: Exception) {}
            try { PermissionWatchdog.scheduleAlarm(context) } catch (_: Exception) {}
            try { PermissionWatchdog.scheduleHourlyAlarm(context) } catch (_: Exception) {}
            try { ProtectionGuard.scheduleHourly(context) } catch (_: Exception) {}
            val i = Intent(context, WatchdogService::class.java)
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(i)
            } else {
                context.startService(i)
            }
        } catch (e: Exception) {
            AppLog.e("BOOT", "Fail: ${e.message}")
        }
    }
}
