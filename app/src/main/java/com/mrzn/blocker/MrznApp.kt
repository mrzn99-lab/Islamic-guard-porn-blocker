/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build

class MrznApp : Application() {
    override fun attachBaseContext(base: Context) {
        val config = Configuration(base.resources.configuration)
        config.fontScale = 1.0f
        super.attachBaseContext(base.createConfigurationContext(config))
    }

    override fun onCreate() {
        super.onCreate()
        CrashCatcher.install(this)
        try { WordStore.init(this) } catch (_: Exception) {}
        try { GamblingAppManager.init(this) } catch (_: Exception) {}
        try { LogStore.init(this) } catch (_: Exception) {}
        try { LogStore.startAutoCleanup() } catch (_: Exception) {}
        try { SearchFilterManager.init(this) } catch (_: Exception) {}
        try { UrlBlocklist.init(this) } catch (_: Exception) {}
        try { SmartBrainManager.purgeTrusted(this) } catch (_: Exception) {}
        try { CityRepository.init(this) } catch (_: Exception) {}

        Thread { try { NsfwDebug.init(this) } catch (_: Exception) {} }.start()

        AppLog.d("APP", "started")
        try { NotificationHelper.createAllChannels(this) } catch (_: Exception) {}
        try { com.mrzn.blocker.report.ReportScheduler.ensureScheduledAndCatchUp(this) } catch (_: Exception) {}
        try { PrayerAlarmScheduler.scheduleNext(this) } catch (_: Exception) {}
        try { ProtectionGuard.scheduleHourly(this) } catch (_: Exception) {}
        try { UltraFastVideoScanner.start(this) } catch (_: Exception) {}
        try { PermissionWatchdog.scheduleAlarm(this) } catch (_: Exception) {}
        try { PermissionWatchdog.scheduleHourlyAlarm(this) } catch (_: Exception) {}

        try {
            val intent = Intent(this, WatchdogService::class.java)
            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
            AppLog.d("APP", "WatchdogService started")
        } catch (e: Exception) {
            AppLog.e("APP", "WD start failed: ${e.message}")
        }
    }
}
