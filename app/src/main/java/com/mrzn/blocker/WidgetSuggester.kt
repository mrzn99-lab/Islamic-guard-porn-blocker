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
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat

/**
 * প্রতি ৩ দিনে একবার হোম-স্ক্রিনে Iron Will উইজেট (১×১ বা ১×২) বসানোর সাজেশন নোটিফিকেশন।
 * কোনো উইজেট আগেই বসানো থাকলে আর বিরক্ত করে না।
 */
object WidgetSuggester {

    private const val PREF = "widget_suggest"
    private const val CHANNEL = "mrzn_widget_suggest"
    private const val NOTIF_ID = 9961
    private const val INTERVAL_MS = 3L * 24 * 60 * 60 * 1000

    private val PROVIDERS = listOf<Class<*>>(
        CompactWidget1x1::class.java, CompactWidget1x2::class.java,
        BadgeWidget::class.java, IronWillWidget::class.java, MissionWidget::class.java
    )

    private fun hasAnyWidget(ctx: Context): Boolean {
        val mgr = AppWidgetManager.getInstance(ctx)
        return PROVIDERS.any {
            try { mgr.getAppWidgetIds(ComponentName(ctx, it)).isNotEmpty() } catch (_: Exception) { false }
        }
    }

    fun markShown(ctx: Context) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putLong("last", System.currentTimeMillis()).apply()
    }

    /** ঘণ্টায় একবার চলা worker থেকে কল হয়; ৩ দিন না পেরোলে কিছু করে না */
    fun maybeSuggest(ctx: Context) {
        val p = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val base = maxOf(p.getLong("last", 0L), StreakManager.getInstallTime(ctx))
        if (now - base < INTERVAL_MS) return
        if (hasAnyWidget(ctx)) { markShown(ctx); return }

        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Widget suggestion", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val pi = PendingIntent.getActivity(
            ctx, 77, Intent(ctx, WidgetSuggestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_add)
            .setContentTitle(LanguageManager.pick(ctx, "হোম-স্ক্রিনে Iron Will উইজেট যোগ করুন", "Add the Iron Will widget", "Iron Will विजेट जोड़ें"))
            .setContentText(LanguageManager.pick(ctx, "১×১ বা ১×২ — আপনার স্ট্রিক এক নজরে দেখুন", "1×1 or 1×2 — see your streak at a glance", "1×1 या 1×2 — अपनी स्ट्रीक एक नज़र में देखें"))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIF_ID, n)
        markShown(ctx)      // পরবর্তী সাজেশন ৩ দিন পর
    }
}
