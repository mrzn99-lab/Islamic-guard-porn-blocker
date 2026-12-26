/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat

object PrayerUsageMonitor {

    private const val CHANNEL_ID = "prayer_time_alerts"
    private const val NOTIF_ID = 9911
    private const val CHECK_INTERVAL = 60_000L

    private val handler = Handler(Looper.getMainLooper())
    private var isRunning = false
    private var lastPrayerAlerted = ""

    fun start(context: Context) {
        if (isRunning) return
        isRunning = true

        handler.post(object : Runnable {
            override fun run() {
                if (!isRunning) return
                try { checkAndNotify(context) } catch (_: Exception) {}
                handler.postDelayed(this, CHECK_INTERVAL)
            }
        })
    }

    fun stop() {
        isRunning = false
        handler.removeCallbacksAndMessages(null)
    }

    private fun checkAndNotify(context: Context) {
        val activePrayer = PrayerTimeManager.getCurrentPrayerIfActive(context) ?: return
        if (activePrayer == lastPrayerAlerted) return
        if (!isPhoneInUse(context)) return

        lastPrayerAlerted = activePrayer
        showPrayerNotification(context, activePrayer)
    }

    private fun isForegroundEvent(eventType: Int): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            eventType == UsageEvents.Event.ACTIVITY_RESUMED
        } else {
            @Suppress("DEPRECATION")
            eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
        }
    }

    private fun isPhoneInUse(context: Context): Boolean {
        try {
            val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val currentTime = System.currentTimeMillis()
            val events = usageStatsManager.queryEvents(currentTime - 60_000, currentTime)
            val event = UsageEvents.Event()

            var lastPkg = ""
            var lastEventTime = 0L

            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (isForegroundEvent(event.eventType)) {
                    if (event.timeStamp > lastEventTime) {
                        lastEventTime = event.timeStamp
                        lastPkg = event.packageName ?: ""
                    }
                }
            }

            return lastPkg.isNotEmpty() &&
                !lastPkg.contains("mrzn.blocker") &&
                !lastPkg.contains("systemui") &&
                !lastPkg.contains("launcher") &&
                (currentTime - lastEventTime < 60_000)
        } catch (_: Exception) {
            return false
        }
    }

    fun showPrayerNotification(context: Context, prayer: String) {
        val prefs = context.getSharedPreferences("mrzn_settings", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("notifications_enabled", true)) return
        val isBangla = LanguageManager.isBangla(context)
        val nm = context.getSystemService(NotificationManager::class.java)

        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "Prayer Time Alerts", NotificationManager.IMPORTANCE_HIGH)
            channel.description = "Alerts during prayer times"
            nm.createNotificationChannel(channel)
        }

        val title = if (isBangla) "নামাজের সময় হয়েছে ($prayer)" else "It's $prayer time"
        val enList = listOf(
            "Please put your phone away and pray. It is better for your Deen and Dunya.",
            "It's time for prayer. Your heart needs this moment of peace.",
            "Pause. Breathe. Pray. Allah is waiting for you.",
            "The prayer is short, but its reward is eternal.",
            "Your phone can wait. Your soul needs this connection.",
            "Salah is a gift. Don't miss it.",
            "Put down your phone. Pick up your prayer mat.",
            "A moment with Allah is worth more than hours on the screen.",
            "Your imaan needs nourishment. Pray now.",
            "The call to prayer has come. Answer it with an open heart."
        )

        val bnList = listOf(
            "ফোনটি রাখুন এবং নামাজ আদায় করুন। আপনার দ্বীন ও দুনিয়া উভয়ের জন্য এটি কল্যাণকর।",
            "এই মুহূর্তটি আল্লাহর জন্য রাখুন। আপনার হৃদয়ের প্রশান্তি এখানেই।",
            "একটু থামুন। শ্বাস নিন। নামাজ পড়ুন।",
            "নামাজ ছোট, কিন্তু এর প্রতিদান চিরস্থায়ী।",
            "ফোন অপেক্ষা করতে পারে, আপনার আত্মার এই সংযোগ দরকার।",
            "সালাত আল্লাহর পক্ষ থেকে একটি উপহার। মিস করবেন না।",
            "ফোন নামিয়ে রাখুন। সিজদায় যান।",
            "স্ক্রিনে ঘণ্টার চেয়ে আল্লাহর সাথে এক মুহূর্ত অনেক মূল্যবান।",
            "আপনার ঈমানের পুষ্টি দরকার। এখনই নামাজ পড়ুন।",
            "আজানের ডাক এসেছে। খোলা হৃদয়ে সাড়া দিন।"
        )

        val message = if (isBangla) bnList.random() else enList.random()

        val pi = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try { PrayerSoundPlayer.play(context) } catch (_: Exception) {}

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setColor(0xFF00E676.toInt())
            .build()

        try { nm.notify(NOTIF_ID, notif) } catch (_: Exception) {}
    }

    fun resetDailyFlag() {
        lastPrayerAlerted = ""
    }
}
