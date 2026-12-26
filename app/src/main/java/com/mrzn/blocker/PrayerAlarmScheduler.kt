/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.util.Date

/**
 * প্রতিটি নামাজের ওয়াক্তে একটি alarm বসায়। alarm বাজলে নোটিফিকেশন + সাউন্ড দেখায়,
 * তারপর পরের ওয়াক্তের alarm বসায়।
 */
object PrayerAlarmScheduler {

    private const val REQ_CODE = 4501
    private const val DAY_MS = 24L * 60 * 60 * 1000

    fun scheduleNext(context: Context) {
        try {
            val app = context.applicationContext
            val now = System.currentTimeMillis()
            val today = PrayerTimeManager.getTimes(app)
            val tomorrow = PrayerTimeManager.getTimes(app, Date(now + DAY_MS))

            val next = listOf(
                today.fajr, today.dhuhr, today.asr, today.maghrib, today.isha, tomorrow.fajr
            ).firstOrNull { it.time > now + 1_000L } ?: return

            val intent = Intent(app, PrayerAlarmReceiver::class.java).apply {
                putExtra("prayer", next.name)
                putExtra("time", next.time)
            }
            val pi = PendingIntent.getBroadcast(
                app, REQ_CODE, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            AlarmUtil.setWake(app, next.time, pi)
            AppLog.d("PRAYER_ALARM", "next=${next.name} at=${next.time}")
        } catch (e: Exception) {
            AppLog.e("PRAYER_ALARM", "schedule fail: ${e.message}")
        }
    }
}

class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prayer = intent.getStringExtra("prayer") ?: ""
        val time = intent.getLongExtra("time", 0L)
        val pending = goAsync()
        try {
            // ফোন অনেকক্ষণ বন্ধ থাকলে বাসি (১৫ মিনিটের বেশি পুরোনো) alarm এর নোটিফিকেশন দেখাই না
            val late = time != 0L && System.currentTimeMillis() - time > 15 * 60_000L
            if (prayer.isNotEmpty() && !late) {
                PrayerUsageMonitor.showPrayerNotification(context.applicationContext, prayer)
            }
        } catch (e: Exception) {
            AppLog.e("PRAYER_ALARM", "show fail: ${e.message}")
        }
        try { PrayerAlarmScheduler.scheduleNext(context) } catch (_: Exception) {}
        pending.finish()
    }
}
