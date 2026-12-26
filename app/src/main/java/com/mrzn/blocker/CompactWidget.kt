/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** ছোট Iron Will উইজেট — ১×১ ও ১×২ */
open class CompactWidgetBase : AppWidgetProvider() {

    protected open val layoutRes: Int = R.layout.widget_compact_1x1

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) mgr.updateAppWidget(id, build(context))
    }

    private fun build(c: Context): RemoteViews {
        val rv = RemoteViews(c.packageName, layoutRes)
        val cur = try { StreakManager.getCurrentStreak(c) } catch (_: Exception) { 0 }
        val best = try { StreakManager.getBestStreak(c) } catch (_: Exception) { 0 }
        rv.setTextViewText(R.id.wcDays, cur.toString())
        rv.setTextViewText(R.id.wcLabel, LanguageManager.pick(c, "দিন", "days", "दिन"))
        rv.setTextViewText(R.id.wcBest, LanguageManager.pick(c, "সর্বোচ্চ $best", "Best $best", "सर्वश्रेष्ठ $best"))
        val pi = PendingIntent.getActivity(
            c, 0, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        rv.setOnClickPendingIntent(R.id.wcRoot, pi)
        return rv
    }
}

class CompactWidget1x1 : CompactWidgetBase() {
    override val layoutRes: Int = R.layout.widget_compact_1x1
}

class CompactWidget1x2 : CompactWidgetBase() {
    override val layoutRes: Int = R.layout.widget_compact_1x2
}
