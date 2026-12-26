/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

object NotificationHelper {

    const val CHANNEL_DAILY = "mrzn_daily_report"
    const val CHANNEL_PRAYER = "mrzn_prayer_time"
    const val CHANNEL_WATCHDOG = WatchdogService.CHANNEL_ID
    private const val LEGACY_CHANNEL_WATCHDOG = "mrzn_watchdog"

    fun createAllChannels(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        try {
            val nm = context.getSystemService(NotificationManager::class.java)

            // Clean up legacy duplicate channel so System Settings shows one clear "Protection Service" switch
            try { nm.deleteNotificationChannel(LEGACY_CHANNEL_WATCHDOG) } catch (_: Exception) {}

            nm.createNotificationChannel(NotificationChannel(
                CHANNEL_DAILY, "Daily Report",
                NotificationManager.IMPORTANCE_HIGH
            ))

            nm.createNotificationChannel(NotificationChannel(
                CHANNEL_PRAYER, "Prayer Time Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ))

            nm.createNotificationChannel(NotificationChannel(
                CHANNEL_WATCHDOG, "Protection Service",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Shows the ongoing protection notification and status bar eye icon"
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            })
            AppLog.d("NOTIF", "Channels created")
        } catch (e: Exception) {
            AppLog.e("NOTIF", "Channel create fail: ${e.message}")
        }
    }

    fun hasPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= 33) {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    // ★ Daily Report
    fun showDailyReport(context: Context, title: String, body: String) {
        if (!hasPermission(context)) {
            AppLog.e("NOTIF", "No permission for daily report")
            return
        }
        try {
            createAllChannels(context)

            val pi = PendingIntent.getActivity(
                context, 1001,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notif = NotificationCompat.Builder(context, CHANNEL_DAILY)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body.lineSequence().firstOrNull() ?: "")
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()

            val nm = context.getSystemService(NotificationManager::class.java)
            nm.notify(7001, notif)
            AppLog.d("NOTIF", "Daily report shown")
        } catch (e: Exception) {
            AppLog.e("NOTIF", "Show fail: ${e.message}")
        }
    }

    // ★ Prayer Alert
    fun showPrayerAlert(context: Context, title: String, body: String, soundRes: Int? = null) {
        if (!hasPermission(context)) {
            AppLog.e("NOTIF", "No permission for prayer")
            return
        }
        try {
            createAllChannels(context)

            val pi = PendingIntent.getActivity(
                context, 1002,
                Intent(context, PrayerTimeActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_PRAYER)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)

            val nm = context.getSystemService(NotificationManager::class.java)
            nm.notify(7002, builder.build())
            AppLog.d("NOTIF", "Prayer alert shown")
        } catch (e: Exception) {
            AppLog.e("NOTIF", "Prayer fail: ${e.message}")
        }
    }

    // ★ Watchdog (Ongoing)
    fun startWatchdogForeground(context: Context) {
        if (!hasPermission(context)) {
            AppLog.e("NOTIF", "No permission for foreground")
            return
        }
        try {
            createAllChannels(context)

            val bn = LanguageManager.isBangla(context)
            val title = if (bn) "Islamic Guard সুরক্ষা দিচ্ছে" else "Islamic Guard is protecting"
            val text = if (bn) "২৪/৭ আপনার দ্বীনের হিফাজতে আছি" else "Protecting your Deen, 24/7"

            val pi = PendingIntent.getActivity(
                context, 1003,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notif = NotificationCompat.Builder(context, CHANNEL_WATCHDOG)
                .setSmallIcon(R.drawable.ic_stat_eye_guard)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(pi)
                .setOngoing(true)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()

            val nm = context.getSystemService(NotificationManager::class.java)
            nm.notify(7003, notif)
            AppLog.d("NOTIF", "Foreground shown")
        } catch (e: Exception) {
            AppLog.e("NOTIF", "Foreground fail: ${e.message}")
        }
    }

    // ★ Test Notification (ডিবাগের জন্য)
    fun showTest(context: Context) {
        if (!hasPermission(context)) {
            AppLog.e("NOTIF", "TEST: No permission")
            return
        }
        try {
            createAllChannels(context)

            val notif = NotificationCompat.Builder(context, CHANNEL_DAILY)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Test Notification")
                .setContentText("If you see this, notifications work!")
                .setStyle(NotificationCompat.BigTextStyle()
                    .bigText("If you see this, notifications work!\n\nTime: ${System.currentTimeMillis()}"))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()

            val nm = context.getSystemService(NotificationManager::class.java)
            nm.notify(7004, notif)
            AppLog.d("NOTIF", "Test shown")
        } catch (e: Exception) {
            AppLog.e("NOTIF", "Test fail: ${e.message}")
        }
    }
}
