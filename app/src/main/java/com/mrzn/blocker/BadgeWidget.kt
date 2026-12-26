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

class BadgeWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) updateWidget(context, mgr, id)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
    }

    companion object {

        fun updateAll(context: Context) {
            try {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(
                    ComponentName(context, BadgeWidget::class.java))
                for (id in ids) updateWidget(context, mgr, id)
            } catch (_: Exception) {}
        }

        fun updateWidget(context: Context, mgr: AppWidgetManager, id: Int) {
            try {
                val views = RemoteViews(context.packageName, R.layout.widget_badge)

                val days = try {
                    StreakManager.getCurrentStreak(context)
                } catch (_: Exception) { 0 }

                views.setImageViewResource(R.id.widgetBadgeImg, badgeFor(context, days))

                try {
                    val intent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    val pi = PendingIntent.getActivity(
                        context, 100, intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    views.setOnClickPendingIntent(R.id.badgeRoot, pi)
                } catch (_: Exception) {}

                mgr.updateAppWidget(id, views)
            } catch (e: Exception) {
                AppLog.e("BADGE_WIDGET", "update fail: ${e.message}")
            }
        }

        private fun badgeFor(context: Context, days: Int): Int {
            if (days <= 0) {
                return drawable(context, "no_badge") ?: R.drawable.ic_milestone
            }
            if (days >= 365) {
                return drawable(context, "max_badge")
                    ?: drawable(context, "badge_365")
                    ?: R.drawable.ic_milestone
            }
            val name = when {
                days >= 180 -> "badge_180"
                days >= 90  -> "badge_90"
                days >= 60  -> "badge_60"
                days >= 30  -> "badge_30"
                days >= 14  -> "badge_14"
                days >= 7   -> "badge_7"
                days >= 3   -> "badge_3"
                else        -> "badge_1"
            }
            return drawable(context, name) ?: R.drawable.ic_milestone
        }

        private fun drawable(context: Context, name: String): Int? {
            val res = context.resources.getIdentifier(
                name, "drawable", context.packageName)
            return if (res != 0) res else null
        }
    }
}
