/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Central permission-off Disable Page & background protection watchdog.
 */
object ProtectionGuard {

    private const val ALERT_CHANNEL_ID = "mrzn_permission_alert"
    private const val ALERT_ID = 9997
    private const val WORK_NAME = "mrzn_perm_hourly"
    private val main = Handler(Looper.getMainLooper())

    const val DISMISS_TTL_MS = 60L * 60 * 1000L

    fun isEasyMode(ctx: Context): Boolean = ModeManager.getMode(ctx) == ModeManager.MODE_EASY

    /** Schedules periodic WorkManager check even if app process is later killed. */
    fun scheduleHourly(ctx: Context) {
        try {
            val req = PeriodicWorkRequestBuilder<PermissionCheckWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(ctx.applicationContext)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        } catch (e: Exception) {
            AppLog.e("GUARD", "scheduleHourly fail: ${e.message}")
        }
    }

    fun ensureServiceRunning(ctx: Context) {
        try {
            ContextCompat.startForegroundService(
                ctx.applicationContext,
                Intent(ctx.applicationContext, WatchdogService::class.java)
            )
        } catch (_: Exception) {}
    }

    fun healStaleForegroundFlag(ctx: Context) {
        if (!ProtectionOffActivity.isForeground) return
        if (!ProtectionOffActivity.isShowing) {
            ProtectionOffActivity.isForeground = false
            return
        }
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
                val top = am.appTasks.firstOrNull()?.taskInfo?.topActivity?.className ?: ""
                if (top.isNotBlank() && !top.endsWith("ProtectionOffActivity")) {
                    ProtectionOffActivity.isForeground = false
                }
            } catch (_: Exception) {}
        }
    }

    /** Invoked by Alarm, WorkManager, and WatchdogService. Returns true when Disable page is shown or active. */
    fun check(ctx: Context, source: String): Boolean {
        ensureServiceRunning(ctx)
        scheduleHourly(ctx)
        PermissionWatchdog.scheduleHourlyAlarm(ctx)
        BrowserFilterEnforcer.ensureDns(ctx)

        if (isEasyMode(ctx)) {
            PermissionWatchdog.cancelFastCheckAlarm(ctx)
            cancelAlert(ctx)
            return false
        }

        if (PermissionFlow.shouldEnd()) {
            PermissionFlow.end()
        }

        val missing = PermissionWatchdog.getMissingPermissions(ctx)
        if (missing.isEmpty()) {
            PermissionWatchdog.cancelFastCheckAlarm(ctx)
            if (ProtectionOffActivity.isDismissed(ctx)) ProtectionOffActivity.setDismissed(ctx, false)
            DisableOverlay.hide()
            cancelAlert(ctx)
            return false
        }

        // Keep fast 3-minute re-check armed whenever required permissions remain OFF
        PermissionWatchdog.scheduleFastCheckAlarm(ctx)

        healStaleForegroundFlag(ctx)
        AppLog.d("GUARD", "check($source) missing=$missing")
        if (ProtectionOffActivity.isForeground) return true
        if (isSetupOnTop(ctx)) return true
        if (ProtectionOffActivity.allowSettingsAccess) return true
        if (ProtectionOffActivity.isDismissed(ctx)) return true

        showDisablePage(ctx, missing)
        return true
    }

    fun isSetupOnTop(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        return try {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            val top = am.appTasks.firstOrNull()?.taskInfo?.topActivity?.className ?: ""
            top.endsWith("SetupActivity") || top.endsWith("ModeSelectionActivity")
        } catch (_: Exception) {
            false
        }
    }

    fun showDisablePage(ctx: Context, missing: List<String>) {
        val app = ctx.applicationContext
        val intent = Intent(app, ProtectionOffActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            )
            putStringArrayListExtra("missing_perms", ArrayList(missing))
        }

        var started = false
        try {
            BlockerAccessibilityService.instance?.let {
                LockedPageActivity.launchFullscreen(it, intent)
                started = true
            }
        } catch (_: Exception) {}
        if (!started) {
            try {
                LockedPageActivity.launchFullscreen(app, intent)
            } catch (e: Exception) {
                AppLog.e("GUARD", "startActivity fail: ${e.message}")
            }
        }

        // Only show unified DisableOverlay fallback if ProtectionOffActivity did not come to foreground
        // (e.g. Android OS BAL blocked background Activity launch). Prevents double disable screens.
        main.postDelayed({
            healStaleForegroundFlag(app)
            if (!ProtectionOffActivity.isForeground &&
                !ProtectionOffActivity.isShowing &&
                !isEasyMode(app) &&
                !ProtectionOffActivity.isDismissed(app) &&
                PermissionWatchdog.getMissingPermissions(app).isNotEmpty()
            ) {
                DisableOverlay.show(app, missing, intent)
            }
        }, 900L)

        try {
            val nm = app.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(
                    NotificationChannel(ALERT_CHANNEL_ID, "Permission Alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    }
                )
            }
            val bn = LanguageManager.isBangla(app)
            val pi = PendingIntent.getActivity(
                app, 1, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val n: Notification = NotificationCompat.Builder(app, ALERT_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle(if (bn) "সুরক্ষা বন্ধ হয়ে গেছে" else "Protection is OFF")
                .setContentText(if (bn) "পারমিশন চালু করতে এখানে চাপুন" else "Tap to turn permissions back on")
                .setStyle(NotificationCompat.BigTextStyle().bigText(missing.joinToString("\n") { "• $it" }))
                .setContentIntent(pi)
                .setFullScreenIntent(pi, true)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setOngoing(true)
                .setAutoCancel(false)
                .build()
            nm.notify(ALERT_ID, n)
        } catch (_: Exception) {}
    }

    fun cancelAlert(ctx: Context) {
        try { ctx.getSystemService(NotificationManager::class.java).cancel(ALERT_ID) } catch (_: Exception) {}
    }
}

class PermissionCheckWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        try { ProtectionGuard.check(applicationContext, "worker_periodic") } catch (_: Exception) {}
        try { WidgetSuggester.maybeSuggest(applicationContext) } catch (_: Exception) {}
        return Result.success()
    }
}
