package com.mrzn.blocker


/*
 * Copyright (c) 2026 MRZN
 *
 * Licensed under the Business Source License 1.1.
 * See the LICENSE file in the project root for details.
 */


import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mrzn.blocker.report.ReportScheduler

class WatchdogService : Service() {

    companion object {
        const val CHANNEL_ID = "mrzn_watchdog_status"
        private const val LEGACY_CHANNEL_ID = "mrzn_watchdog_foreground"
        private const val ALERT_CHANNEL_ID = "mrzn_permission_alert"
        private const val NOTIF_ID = 9998
        private const val TICK_MS = 350L
        private const val HOURLY_CHECK_MS = 60L * 60 * 1000L
    }

    private val handler = Handler(Looper.getMainLooper())
    private var lastLaunchTime = 0L
    private var lastMissing: List<String> = emptyList()
    private var tickCount = 0L
    private var lastHourlyCheckAt = 0L

    private var prevAccessibilityOn = false
    private var prevUsageOk = false
    private var prevOverlayOk = false
    private var prevAdminActive = false
    private var snapshotInitialized = false

    private val ticker = object : Runnable {
        override fun run() {
            try { checkPermissions(false) } catch (_: Exception) {}
            tickCount++
            if (tickCount % 20L == 0L) { try { ensureNotificationVisible() } catch (_: Exception) {} }
            // Check 9 PM daily report schedule + missed evening catch-up ~every 60s
            if (tickCount % 170L == 0L) { try { ReportScheduler.ensureScheduledAndCatchUp(this@WatchdogService) } catch (_: Exception) {} }

            // Explicit hourly permission + protection re-check fallback
            val now = System.currentTimeMillis()
            if (lastHourlyCheckAt == 0L || now - lastHourlyCheckAt >= HOURLY_CHECK_MS) {
                lastHourlyCheckAt = now
                try { PermissionWatchdog.scheduleHourlyAlarm(this@WatchdogService) } catch (_: Exception) {}
                try { ProtectionGuard.scheduleHourly(this@WatchdogService) } catch (_: Exception) {}
                try { PrayerAlarmScheduler.scheduleNext(this@WatchdogService) } catch (_: Exception) {}
                try { checkPermissions(true) } catch (_: Exception) {}
            }

            handler.postDelayed(this, TICK_MS)
        }
    }

    private val settingsObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            try { checkPermissions(true) } catch (_: Exception) {}
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            lastLaunchTime = 0L
            try { ProtectionGuard.healStaleForegroundFlag(c) } catch (_: Exception) {}
            try { checkPermissions(true) } catch (_: Exception) {}
            try { ReportScheduler.ensureScheduledAndCatchUp(c) } catch (_: Exception) {}
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        AppLog.d("WD", "=== onCreate ===")
        startForegroundSafely()

        try {
            contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES), false, settingsObserver
            )
            contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(Settings.Secure.ACCESSIBILITY_ENABLED), false, settingsObserver
            )
        } catch (_: Exception) {}

        try {
            val f = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            ContextCompat.registerReceiver(this, screenReceiver, f, ContextCompat.RECEIVER_NOT_EXPORTED)
        } catch (_: Exception) {}

        try { PermissionWatchdog.scheduleAlarm(this) } catch (_: Exception) {}
        try { PermissionWatchdog.scheduleHourlyAlarm(this) } catch (_: Exception) {}
        try { ProtectionGuard.scheduleHourly(this) } catch (_: Exception) {}
        try { UltraFastVideoScanner.start(this) } catch (_: Exception) {}
        try { PrayerAlarmScheduler.scheduleNext(this) } catch (_: Exception) {}
        try { ReportScheduler.ensureScheduledAndCatchUp(this) } catch (_: Exception) {}
        handler.post(ticker)
    }

    private fun buildNotification(): Notification {
        val bn = LanguageManager.isBangla(this)
        val title = if (bn) "Islamic Guard সুরক্ষা দিচ্ছে" else "Islamic Guard is protecting"
        val text = if (bn) "২৪/৭ আপনার দ্বীনের হিফাজতে আছি" else "Protecting your Deen, 24/7"
        val pi = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_eye_guard)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(pi)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
        n.flags = n.flags or Notification.FLAG_NO_CLEAR or Notification.FLAG_ONGOING_EVENT
        return n
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = getSystemService(NotificationManager::class.java)
        // Remove legacy LOW-importance channel so Android uses silent DEFAULT importance (shows status bar eye icon)
        try { nm.deleteNotificationChannel(LEGACY_CHANNEL_ID) } catch (_: Exception) {}
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Protection Service", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Shows the ongoing protection notification and status bar eye icon"
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(ALERT_CHANNEL_ID, "Permission Alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
        NotificationHelper.createAllChannels(this)
    }

    private fun startForegroundSafely() {
        try {
            createChannels()
            val n = buildNotification()
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIF_ID, n)
            }
            AppLog.d("WD", "=== Foreground started ===")
        } catch (e: Exception) {
            AppLog.e("WD", "startForeground FAILED: ${e.message}", e)
        }
    }

    private fun isProtectionNotificationAllowed(nm: NotificationManager): Boolean {
        if (!nm.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = nm.getNotificationChannel(CHANNEL_ID)
            if (ch != null && ch.importance == NotificationManager.IMPORTANCE_NONE) return false
        }
        return true
    }

    private fun ensureNotificationVisible() {
        val nm = getSystemService(NotificationManager::class.java)
        if (!isProtectionNotificationAllowed(nm)) return
        val shown = nm.activeNotifications.any { it.id == NOTIF_ID }
        if (!shown) nm.notify(NOTIF_ID, buildNotification())
    }

    private fun checkPermissions(force: Boolean) {
        val now = System.currentTimeMillis()
        val nowAcc = PermissionHelper.isAccessibilityOn(this)
        val nowUsage = PermissionHelper.hasUsageAccess(this)
        val nowOverlay = PermissionHelper.isOverlayGranted(this)
        val nowAdmin = PermissionHelper.isAdminActive(this)

        // Detect instant ON -> OFF permission drop so PermissionFlow never delays showing Disable page
        val turnedOff = snapshotInitialized && (
            (prevAccessibilityOn && !nowAcc) ||
                (prevUsageOk && !nowUsage) ||
                (prevOverlayOk && !nowOverlay) ||
                (prevAdminActive && !nowAdmin)
            )
        prevAccessibilityOn = nowAcc
        prevUsageOk = nowUsage
        prevOverlayOk = nowOverlay
        prevAdminActive = nowAdmin
        snapshotInitialized = true

        if (turnedOff && !ProtectionOffActivity.isDismissed(this)) {
            PermissionFlow.end()
            ProtectionOffActivity.allowSettingsAccess = false
            lastLaunchTime = 0L
        }

        val missing = PermissionWatchdog.getMissingPermissions(this)
        if (missing.isEmpty() || ProtectionOffActivity.isForeground || ProtectionGuard.isEasyMode(this)) {
            DisableOverlay.hide()
        }

        if (PermissionFlow.active) {
            val fg = ForegroundApp.get(this)
            if (fg != "unknown") {
                if (fg == packageName) PermissionFlow.update(true)
                else if (!PermissionFlow.isSettingsLike(fg)) PermissionFlow.update(false)
                else if (!nowAcc) PermissionFlow.update(true)
            }
            if (PermissionFlow.shouldEnd()) {
                PermissionFlow.end()
                lastLaunchTime = 0L
            }
        }

        if (missing.isEmpty()) {
            PermissionWatchdog.cancelFastCheckAlarm(this)
            if (ProtectionOffActivity.isDismissed(this)) ProtectionOffActivity.setDismissed(this, false)
            ProtectionOffActivity.allowSettingsAccess = false
            PermissionFlow.end()
            lastMissing = emptyList()
            ProtectionGuard.cancelAlert(this)
            return
        }

        if (ProtectionGuard.isEasyMode(this)) {
            PermissionWatchdog.cancelFastCheckAlarm(this)
            ProtectionGuard.cancelAlert(this)
            return
        }

        if (missing != lastMissing) {
            lastMissing = missing
            PermissionWatchdog.scheduleFastCheckAlarm(this)
            AppLog.d("WD", "Check: missing=$missing")
        }

        ProtectionGuard.healStaleForegroundFlag(this)
        if (ProtectionOffActivity.isForeground) return
        if (DisableOverlay.isShowing()) return
        if (ProtectionGuard.isSetupOnTop(this)) return
        if (!turnedOff && ProtectionOffActivity.allowSettingsAccess) return
        if (ProtectionOffActivity.isDismissed(this)) return
        if (!force && !turnedOff && now - lastLaunchTime < 400L) return
        lastLaunchTime = now

        PermissionWatchdog.scheduleFastCheckAlarm(this)
        ProtectionGuard.showDisablePage(this, missing)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AppLog.d("WD", "=== onStartCommand ===")
        startForegroundSafely()
        try { PermissionWatchdog.scheduleAlarm(this) } catch (_: Exception) {}
        try { PermissionWatchdog.scheduleHourlyAlarm(this) } catch (_: Exception) {}
        try { ProtectionGuard.scheduleHourly(this) } catch (_: Exception) {}
        try { ReportScheduler.ensureScheduledAndCatchUp(this) } catch (_: Exception) {}
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        try { PermissionWatchdog.scheduleAlarm(this) } catch (_: Exception) {}
        try { PermissionWatchdog.scheduleHourlyAlarm(this) } catch (_: Exception) {}
        try { ReportScheduler.scheduleDaily(this) } catch (_: Exception) {}
        try {
            ContextCompat.startForegroundService(applicationContext, Intent(applicationContext, WatchdogService::class.java))
        } catch (_: Exception) {}
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        super.onDestroy()
        AppLog.d("WD", "=== onDestroy ===")
        handler.removeCallbacks(ticker)
        try { contentResolver.unregisterContentObserver(settingsObserver) } catch (_: Exception) {}
        try { unregisterReceiver(screenReceiver) } catch (_: Exception) {}
        try { PermissionWatchdog.scheduleAlarm(this) } catch (_: Exception) {}
        try { PermissionWatchdog.scheduleHourlyAlarm(this) } catch (_: Exception) {}
        try { ReportScheduler.scheduleDaily(this) } catch (_: Exception) {}
        try {
            ContextCompat.startForegroundService(applicationContext, Intent(applicationContext, WatchdogService::class.java))
        } catch (_: Exception) {}
    }
}
