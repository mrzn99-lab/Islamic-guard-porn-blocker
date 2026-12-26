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
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class IronWillWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) updateWidget(context, mgr, id)
    }

    companion object {

        fun updateAll(context: Context) {
            try {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(
                    ComponentName(context, IronWillWidget::class.java))
                for (id in ids) updateWidget(context, mgr, id)
            } catch (_: Exception) {}
        }

        fun updateWidget(context: Context, mgr: AppWidgetManager, id: Int) {
            try {
                val views = RemoteViews(context.packageName, R.layout.widget_iron_will)

                val days = try {
                    StreakManager.getCurrentStreak(context)
                } catch (_: Exception) { 0 }

                val active = try {
                    StreakManager.isActive(context)
                } catch (_: Exception) { false }

                val accOn = try {
                    PermissionHelper.isAccessibilityOn(context)
                } catch (_: Exception) { false }

                if (active) {
                    views.setTextViewText(R.id.wStatus, "STATUS: ACTIVE")
                    views.setTextColor(R.id.wStatus, 0xFF00E676.toInt())
                } else {
                    views.setTextViewText(R.id.wStatus, "STATUS: INACTIVE")
                    views.setTextColor(R.id.wStatus, 0xFFFF5252.toInt())
                }

                if (accOn) {
                    views.setTextViewText(R.id.wProtection, "PROTECTION: ON")
                    views.setTextColor(R.id.wProtection, 0xFF00E676.toInt())
                } else {
                    views.setTextViewText(R.id.wProtection, "PROTECTION: OFF")
                    views.setTextColor(R.id.wProtection, 0xFFFF5252.toInt())
                }

                val next = nextMilestoneHours(days)
                val prev = prevMilestoneHours(days)
                val range = (next - prev).coerceAtLeast(1)
                val done = (days - prev).coerceIn(0, range)
                val pct = (done * 100 / range).coerceIn(0, 100)

                views.setTextViewText(R.id.wNextBadge, "NEXT BADGE: $next DAYS")
                views.setTextViewText(R.id.wProgressText, "$days d  ·  $pct%")

                try {
                    val i = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    val pi = PendingIntent.getActivity(
                        context, 0, i,
                        PendingIntent.FLAG_UPDATE_CURRENT or
                        PendingIntent.FLAG_IMMUTABLE)
                    views.setOnClickPendingIntent(R.id.widgetRoot, pi)
                    views.setOnClickPendingIntent(R.id.wBtnOpen, pi)
                } catch (_: Exception) {}

                mgr.updateAppWidget(id, views)
            } catch (e: Exception) {
                AppLog.e("WIDGET", "update fail: ${e.message}")
            }
        }

        private fun nextMilestoneHours(days: Int): Int {
            val list = listOf(1, 3, 7, 14, 30, 60, 90, 180, 365)
            val nextDays = list.firstOrNull { it > days } ?: (days + 30)
            return nextDays * 24
        }

        private fun prevMilestoneHours(days: Int): Int {
            val list = listOf(0, 1, 3, 7, 14, 30, 60, 90, 180, 365)
            val prevDays = list.lastOrNull { it <= days } ?: 0
            return prevDays * 24
        }
    }
}
