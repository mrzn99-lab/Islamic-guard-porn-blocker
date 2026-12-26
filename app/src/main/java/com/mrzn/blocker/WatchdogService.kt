/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.ActivityManager
import android.app.ApplicationExitInfo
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
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mrzn.blocker.report.ReportScheduler
import kotlin.math.abs

class WatchdogService : Service() {

    companion object {
        const val CHANNEL_ID = "mrzn_watchdog_status"
        private const val LEGACY_CHANNEL_ID = "mrzn_watchdog_foreground"
        private const val ALERT_CHANNEL_ID = "mrzn_permission_alert"
        private const val NOTIF_ID = 9998
        private const val TAMPER_NOTIF_ID = 9997
        private const val TICK_MS = 350L
        private const val HOURLY_CHECK_MS = 60L * 60 * 1000L

        private const val TAMPER_PREFS = "mrzn_watchdog_tamper"
        private const val KEY_HB_WALL = "last_heartbeat_wall"
        private const val KEY_HB_ELAPSED = "last_heartbeat_elapsed"
        private const val KEY_HB_BOOT_COUNT = "last_boot_count"
        private const val KEY_HB_INTERACTIVE = "last_heartbeat_interactive"
        private const val KEY_LAST_EXIT_TS = "last_handled_exit_ts"
        private const val KEY_GAP_COUNT = "gap_count"
        private const val KEY_TOTAL_GAP_MS = "total_gap_ms"
        private const val KEY_LAST_GAP_MS = "last_gap_ms"
        private const val KEY_LAST_GAP_AT = "last_gap_at"
        private const val KEY_LAST_GAP_REASON = "last_gap_reason"
        private const val KEY_GAP_HISTORY = "gap_history"
        private const val HEARTBEAT_MS = 30_000L
        private const val FREEZE_GAP_THRESHOLD_MS = 3L * 60 * 1000L
        private const val MAX_HISTORY = 25

        private fun getBootCount(ctx: Context): Int {
            return if (Build.VERSION.SDK_INT >= 24) {
                try {
                    Settings.Global.getInt(ctx.contentResolver, Settings.Global.BOOT_COUNT, -1)
                } catch (_: Exception) {
                    -1
                }
            } else -1
        }

        private fun isDeviceInteractive(ctx: Context): Boolean {
            return try {
                val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
                pm?.isInteractive == true
            } catch (_: Exception) {
                false
            }
        }

        fun recordHeartbeat(ctx: Context) {
            try {
                val prefs = ctx.getSharedPreferences(TAMPER_PREFS, Context.MODE_PRIVATE)
                prefs.edit()
                    .putLong(KEY_HB_WALL, System.currentTimeMillis())
                    .putLong(KEY_HB_ELAPSED, SystemClock.elapsedRealtime())
                    .putInt(KEY_HB_BOOT_COUNT, getBootCount(ctx))
                    .putBoolean(KEY_HB_INTERACTIVE, isDeviceInteractive(ctx))
                    .apply()
            } catch (_: Exception) {}
        }

        fun getGapCount(ctx: Context): Int =
            ctx.getSharedPreferences(TAMPER_PREFS, Context.MODE_PRIVATE).getInt(KEY_GAP_COUNT, 0)

        fun getTotalGapMs(ctx: Context): Long =
            ctx.getSharedPreferences(TAMPER_PREFS, Context.MODE_PRIVATE).getLong(KEY_TOTAL_GAP_MS, 0L)

        fun getLastGapInfo(ctx: Context): String {
            val prefs = ctx.getSharedPreferences(TAMPER_PREFS, Context.MODE_PRIVATE)
            val ms = prefs.getLong(KEY_LAST_GAP_MS, 0L)
            if (ms <= 0L) return ""
            val reason = prefs.getString(KEY_LAST_GAP_REASON, "stopped_gap") ?: "stopped_gap"
            return "${formatGapDuration(ctx, ms)} ($reason)"
        }

        fun getGapHistory(ctx: Context): List<String> {
            val raw = ctx.getSharedPreferences(TAMPER_PREFS, Context.MODE_PRIVATE)
                .getString(KEY_GAP_HISTORY, "") ?: ""
            return raw.lines().filter { it.isNotBlank() }
        }

        private fun formatGapDuration(ctx: Context, ms: Long): String {
            val totalSec = (ms / 1000L).coerceAtLeast(1L)
            val mins = totalSec / 60L
            val hrs = mins / 60L
            val remMin = mins % 60L
            val bn = LanguageManager.isBangla(ctx)
            return when {
                hrs > 0L -> if (bn) "${hrs} ঘণ্টা ${remMin} মিনিট" else "${hrs}h ${remMin}m"
                mins > 0L -> if (bn) "${mins} মিনিট" else "${mins} min"
                else -> if (bn) "${totalSec} সেকেন্ড" else "${totalSec}s"
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var lastLaunchTime = 0L
    private var lastMissing: List<String> = emptyList()
    private var tickCount = 0L
    private var lastHourlyCheckAt = 0L
    private var lastHeartbeatAt = 0L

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

            val now = System.currentTimeMillis()
            if (lastHeartbeatAt == 0L || now - lastHeartbeatAt >= HEARTBEAT_MS) {
                lastHeartbeatAt = now
                try { checkFreezeTimeGap(fromColdStart = false) } catch (_: Exception) {}
                recordHeartbeat(this@WatchdogService)
            }

            // Explicit hourly permission + protection re-check fallback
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
            try { checkFreezeTimeGap(fromColdStart = false) } catch (_: Exception) {}
            recordHeartbeat(c)
            lastHeartbeatAt = System.currentTimeMillis()
            try { checkPermissions(true) } catch (_: Exception) {}
            try { ReportScheduler.ensureScheduledAndCatchUp(c) } catch (_: Exception) {}
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        AppLog.d("WD", "=== onCreate ===")
        startForegroundSafely()
        try { checkFreezeTimeGap(fromColdStart = true) } catch (_: Exception) {}
        recordHeartbeat(this)
        lastHeartbeatAt = System.currentTimeMillis()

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
                addAction(Intent.ACTION_TIME_TICK)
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
        } catch (t: Throwable) {
            AppLog.e("WD", "createChannels FAILED: ${t.message}", t)
        }
        try {
            val n = buildNotification()
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIF_ID, n)
            }
            AppLog.d("WD", "=== Foreground started ===")
            return
        } catch (t: Throwable) {
            AppLog.e("WD", "startForeground primary FAILED: ${t.message}", t)
            try {
                val fallback = NotificationCompat.Builder(this, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle("Islamic Guard is protecting")
                    .setContentText("Active protection")
                    .setOngoing(true)
                    .setSilent(true)
                    .build()
                startForeground(NOTIF_ID, fallback)
                return
            } catch (t2: Throwable) {
                AppLog.e("WD", "startForeground fallback FAILED: ${t2.message}", t2)
                CrashCatcher.record(this, "WatchdogService.startForeground", t2)
                try { stopSelf() } catch (_: Throwable) {}
            }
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

    private fun findSuspiciousExitReason(lastWall: Long, lastHandledTs: Long): Pair<String, Long>? {
        if (Build.VERSION.SDK_INT < 30) return null
        return try {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return null
            val exits = am.getHistoricalProcessExitReasons(packageName, 0, 5)
            for (info in exits) {
                val ts = info.timestamp
                if (ts <= lastHandledTs || (lastWall > 0L && ts + 60_000L < lastWall)) continue
                val reasonCode = info.reason
                val tag = when {
                    Build.VERSION.SDK_INT >= 31 && reasonCode == ApplicationExitInfo.REASON_FREEZER -> "freezer"
                    reasonCode == ApplicationExitInfo.REASON_USER_STOPPED -> "force_stop"
                    reasonCode == ApplicationExitInfo.REASON_USER_REQUESTED -> "killed_by_user"
                    else -> continue
                }
                return tag to ts
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun checkFreezeTimeGap(fromColdStart: Boolean) {
        if (ProtectionGuard.isEasyMode(this)) return
        val prefs = getSharedPreferences(TAMPER_PREFS, Context.MODE_PRIVATE)
        val lastWall = prefs.getLong(KEY_HB_WALL, 0L)
        val lastElapsed = prefs.getLong(KEY_HB_ELAPSED, 0L)
        val lastBoot = prefs.getInt(KEY_HB_BOOT_COUNT, -1)
        val lastInteractive = prefs.getBoolean(KEY_HB_INTERACTIVE, false)
        val lastHandledExitTs = prefs.getLong(KEY_LAST_EXIT_TS, 0L)

        if (lastWall <= 0L || lastElapsed <= 0L) return

        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val curBoot = getBootCount(this)
        val nowInteractive = isDeviceInteractive(this)
        val rebooted = nowElapsed < lastElapsed || (lastBoot >= 0 && curBoot >= 0 && curBoot != lastBoot)

        val wallGap = (nowWall - lastWall).coerceAtLeast(0L)
        val elapsedGap = if (rebooted) wallGap else (nowElapsed - lastElapsed).coerceAtLeast(0L)
        val exitHit = findSuspiciousExitReason(lastWall, lastHandledExitTs)

        if (elapsedGap < FREEZE_GAP_THRESHOLD_MS && exitHit == null) return

        val reason: String
        val isTamperAlert: Boolean
        if (exitHit != null) {
            reason = exitHit.first
            isTamperAlert = true
        } else if (rebooted) {
            if (wallGap < FREEZE_GAP_THRESHOLD_MS) return
            reason = "reboot_gap"
            isTamperAlert = false
        } else {
            // Avoid false alarms from normal screen-off overnight Doze sleep when running normally
            if (!fromColdStart && !lastInteractive && !nowInteractive) return
            val clockSkewed = abs(wallGap - elapsedGap) > 5L * 60 * 1000L
            reason = if (clockSkewed) "clock_or_freeze_gap" else "freeze_or_kill"
            isTamperAlert = true
        }

        val gapMs = if (rebooted) wallGap else elapsedGap
        val prevCount = prefs.getInt(KEY_GAP_COUNT, 0)
        val prevTotal = prefs.getLong(KEY_TOTAL_GAP_MS, 0L)
        val prevHistory = prefs.getString(KEY_GAP_HISTORY, "") ?: ""
        val entry = "$nowWall|$gapMs|$reason"
        val updatedHistory = (listOf(entry) + prevHistory.lines().filter { it.isNotBlank() })
            .take(MAX_HISTORY)
            .joinToString("\n")

        val ed = prefs.edit()
            .putInt(KEY_GAP_COUNT, if (isTamperAlert) prevCount + 1 else prevCount)
            .putLong(KEY_TOTAL_GAP_MS, if (isTamperAlert) prevTotal + gapMs else prevTotal)
            .putLong(KEY_LAST_GAP_MS, gapMs)
            .putLong(KEY_LAST_GAP_AT, nowWall)
            .putString(KEY_LAST_GAP_REASON, reason)
            .putString(KEY_GAP_HISTORY, updatedHistory)
        if (exitHit != null) {
            ed.putLong(KEY_LAST_EXIT_TS, exitHit.second)
        }
        ed.apply()

        val durLabel = formatGapDuration(this, gapMs)
        AppLog.w("TAMPER", "gap detected: $durLabel reason=$reason cold=$fromColdStart count=${if (isTamperAlert) prevCount + 1 else prevCount}")

        if (isTamperAlert && NotificationHelper.hasPermission(this)) {
            showTamperGapNotification(durLabel, reason)
        }
    }

    private fun showTamperGapNotification(durationText: String, reason: String) {
        try {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (!nm.areNotificationsEnabled()) return
            val bn = LanguageManager.isBangla(this)
            val reasonLabel = when (reason) {
                "freezer" -> if (bn) "অ্যাপ ফ্রিজ করা হয়েছিল" else "App was frozen"
                "force_stop" -> if (bn) "ফোর্স-স্টপ করা হয়েছিল" else "App was force-stopped"
                "killed_by_user" -> if (bn) "ম্যানুয়ালি বন্ধ করা হয়েছিল" else "Manually stopped"
                "clock_or_freeze_gap" -> if (bn) "ফ্রিজ বা সময় পরিবর্তনের গ্যাপ" else "Freeze or clock change gap"
                else -> if (bn) "সুরক্ষা বন্ধ ছিল" else "Protection was interrupted"
            }
            val title = if (bn) "সতর্কতা: সুরক্ষা বন্ধ/ফ্রিজ ছিল" else "Alert: Protection Gap Detected"
            val body = if (bn) {
                "$reasonLabel · আনুমানিক সময়: $durationText"
            } else {
                "$reasonLabel · Duration: $durationText"
            }
            val pi = PendingIntent.getActivity(
                this, 997,
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val notif = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_eye_guard)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
            nm.notify(TAMPER_NOTIF_ID, notif)
        } catch (_: Exception) {}
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AppLog.d("WD", "=== onStartCommand ===")
        startForegroundSafely()
        try { checkFreezeTimeGap(fromColdStart = false) } catch (_: Exception) {}
        recordHeartbeat(this)
        lastHeartbeatAt = System.currentTimeMillis()
        try { PermissionWatchdog.scheduleAlarm(this) } catch (_: Exception) {}
        try { PermissionWatchdog.scheduleHourlyAlarm(this) } catch (_: Exception) {}
        try { ProtectionGuard.scheduleHourly(this) } catch (_: Exception) {}
        try { ReportScheduler.ensureScheduledAndCatchUp(this) } catch (_: Exception) {}
        return START_STICKY
    }

    private fun scheduleRestartAlarm() {
        try {
            val pi = PendingIntent.getBroadcast(
                applicationContext,
                998,
                Intent(applicationContext, WatchdogAlarmReceiver::class.java).apply {
                    action = "com.mrzn.blocker.ACTION_WATCHDOG_RESTART"
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            AlarmUtil.setWake(applicationContext, System.currentTimeMillis() + 1_500L, pi)
        } catch (_: Exception) {}
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        scheduleRestartAlarm()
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
        scheduleRestartAlarm()
        try { PermissionWatchdog.scheduleAlarm(this) } catch (_: Exception) {}
        try { PermissionWatchdog.scheduleHourlyAlarm(this) } catch (_: Exception) {}
        try { ReportScheduler.scheduleDaily(this) } catch (_: Exception) {}
        try {
            ContextCompat.startForegroundService(applicationContext, Intent(applicationContext, WatchdogService::class.java))
        } catch (_: Exception) {}
    }
}
