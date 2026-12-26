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

class MissionWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) updateWidget(context, mgr, id)
    }

    companion object {

        fun updateAll(context: Context) {
            try {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(
                    ComponentName(context, MissionWidget::class.java))
                for (id in ids) updateWidget(context, mgr, id)
            } catch (_: Exception) {}
        }

        fun updateWidget(context: Context, mgr: AppWidgetManager, id: Int) {
            try {
                val views = RemoteViews(context.packageName, R.layout.widget_mission)

                val days = try {
                    StreakManager.getCurrentStreak(context)
                } catch (_: Exception) { 0 }

                val accOn = try {
                    PermissionHelper.isAccessibilityOn(context)
                } catch (_: Exception) { false }

                views.setTextViewText(R.id.mDays, "$days days")

                if (accOn) {
                    views.setTextViewText(R.id.mStatus, "ON")
                    views.setTextColor(R.id.mStatus, 0xFF00E676.toInt())
                } else {
                    views.setTextViewText(R.id.mStatus, "OFF")
                    views.setTextColor(R.id.mStatus, 0xFFFF5252.toInt())
                }

                // ★ Hours-based progress
                val elapsedTotalHours = try {
                    val (d, h, _) = StreakManager.getElapsedTime(context)
                    d * 24 + h
                } catch (_: Exception) { days * 24 }

                val nextH = nextMilestoneHours(days)
                val prevH = prevMilestoneHours(days)
                val rangeH = (nextH - prevH).coerceAtLeast(1)
                val doneH = (elapsedTotalHours - prevH).coerceIn(0, rangeH)
                val pct = (doneH * 100 / rangeH).coerceIn(0, 100)

                views.setTextViewText(R.id.mMissionLabel, "NEXT MISSION: ${nextH / 24}")
                views.setProgressBar(R.id.mProgress, 100, pct, false)
                views.setTextViewText(R.id.mPercent, "$pct%")

                views.setImageViewResource(R.id.mBadge, badgeFor(context, days))

                try {
                    val i = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    val pi = PendingIntent.getActivity(
                        context, 200, i,
                        PendingIntent.FLAG_UPDATE_CURRENT or
                        PendingIntent.FLAG_IMMUTABLE)
                    views.setOnClickPendingIntent(R.id.missionRoot, pi)
                } catch (_: Exception) {}

                mgr.updateAppWidget(id, views)
            } catch (e: Exception) {
                AppLog.e("MISSION_WIDGET", "update fail: ${e.message}")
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

        private fun badgeFor(context: Context, days: Int): Int {
            val name = when {
                days <= 0  -> "no_badge"
                days >= 365 -> "max_badge"
                days >= 180 -> "badge_180"
                days >= 90  -> "badge_90"
                days >= 60  -> "badge_60"
                days >= 30  -> "badge_30"
                days >= 14  -> "badge_14"
                days >= 7   -> "badge_7"
                days >= 3   -> "badge_3"
                else        -> "badge_1"
            }
            val res = context.resources.getIdentifier(
                name, "drawable", context.packageName)
            return if (res != 0) res else R.drawable.ic_milestone
        }
    }
}
