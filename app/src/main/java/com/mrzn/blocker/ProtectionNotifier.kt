/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

object ProtectionNotifier {

    private const val CHANNEL_ID = "mrzn_protection_alerts"
    private const val NOTIFICATION_ID = 9998

    fun showAccessibilityOff(context: Context) {
        val appContext = context.applicationContext

        try {
            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                AppLog.d(
                    "WATCHDOG",
                    "Notification permission is not granted"
                )
                return
            }

            val manager =
                appContext.getSystemService(
                    NotificationManager::class.java
                )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "Protection Alerts",
                        NotificationManager.IMPORTANCE_HIGH
                    )
                )
            }

            val settingsIntent = Intent(
                Settings.ACTION_ACCESSIBILITY_SETTINGS
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            val pendingIntent = PendingIntent.getActivity(
                appContext,
                101,
                settingsIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
            )

            val notification =
                NotificationCompat.Builder(
                    appContext,
                    CHANNEL_ID
                )
                    .setSmallIcon(
                        android.R.drawable.ic_dialog_alert
                    )
                    .setContentTitle("Protection is off")
                    .setContentText(
                        "Tap to turn on Accessibility Service"
                    )
                    .setContentIntent(pendingIntent)
                    .setAutoCancel(true)
                    .setPriority(
                        NotificationCompat.PRIORITY_HIGH
                    )
                    .build()

            manager.notify(
                NOTIFICATION_ID,
                notification
            )
        } catch (e: Exception) {
            AppLog.e(
                "WATCHDOG",
                "Could not show protection alert",
                e
            )
        }
    }
}
