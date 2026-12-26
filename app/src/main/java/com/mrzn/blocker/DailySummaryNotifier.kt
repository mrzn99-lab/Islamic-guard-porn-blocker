/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.mrzn.blocker.report.DailyDataCollector
import com.mrzn.blocker.report.DynamicMessageGenerator
import com.mrzn.blocker.report.ReportAnalyzer
import com.mrzn.blocker.report.ReportNotificationManager
import com.mrzn.blocker.report.ReportRepository
import com.mrzn.blocker.report.ReportScheduler
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DailySummaryNotifier {

    @Synchronized
    fun showNow(context: Context) {
        deliverReport(context.applicationContext, bypassDateGuard = true)
    }

    @Synchronized
    fun showNowIfDue(context: Context, forceFromAlarm: Boolean) {
        val app = context.applicationContext
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (ReportRepository.wasSentForDate(app, todayStr)) {
            AppLog.d("NOTIF", "Daily report already delivered for $todayStr")
            return
        }
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (!forceFromAlarm && hour < ReportScheduler.REPORT_HOUR) {
            AppLog.d("NOTIF", "Skipping catch-up before 9 PM (hour=$hour)")
            return
        }
        deliverReport(app, bypassDateGuard = false)
    }

    private fun deliverReport(app: Context, bypassDateGuard: Boolean) {
        val prefs = app.getSharedPreferences("mrzn_settings", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("notifications_enabled", true)) {
            AppLog.d("NOTIF", "Daily report skipped: disabled by settings toggle")
            return
        }
        if (!NotificationHelper.hasPermission(app)) {
            AppLog.e("NOTIF", "Daily report skipped: POST_NOTIFICATIONS missing")
            return
        }

        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (!bypassDateGuard && ReportRepository.wasSentForDate(app, todayStr)) return

        try {
            val today = DailyDataCollector.collectForToday(app)
            val yesterdayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(
                Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }.time
            )
            val yesterday = DailyDataCollector.collectFor(app, yesterdayStr)
            val baseline = ReportRepository.getWeeklyBaseline(app, todayStr)

            val report = ReportAnalyzer.analyzeRich(today, yesterday, baseline)
            val msg = DynamicMessageGenerator.generateDetailed(app, report)

            ReportNotificationManager.show(app, msg, report.category.name)
            val (title, body) = when (LanguageManager.getLanguage(app)) {
                LanguageManager.LANG_BN -> msg.titleBn to msg.bodyBn
                LanguageManager.LANG_HI -> msg.titleHi to msg.bodyHi
                else -> msg.titleEn to msg.bodyEn
            }
            ReportRepository.markSentForDate(app, todayStr, title, body)
            AppLog.d("NOTIF", "9 PM dynamic report delivered ($todayStr, archetype=${report.archetype})")
        } catch (e: Exception) {
            AppLog.e("NOTIF", "Dynamic report failed: ${e.message}")
            val isBn = LanguageManager.isBangla(app)
            val title = if (isBn) "ইসলামিক গার্ড — দৈনিক রিপোর্ট" else "Islamic Guard — Daily Report"
            val body = if (isBn)
                "আসসালামু আলাইকুম। আজও আপনার সুরক্ষা ঢাল সক্রিয় ছিল। আপনার দ্বীন, আপনার ঢাল।"
            else
                "Assalamu Alaikum. Your protection shield stood active today. Keep going!"
            NotificationHelper.showDailyReport(app, title, body)
            ReportRepository.markSentForDate(app, todayStr, title, body)
        }
    }

    fun schedule(context: Context) {
        ReportScheduler.scheduleDaily(context)
    }
}

class DailySummaryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AppLog.d("NOTIF", "DailySummaryReceiver fired at ${System.currentTimeMillis()}")
        val app = context.applicationContext
        val pending = goAsync()
        Thread {
            try {
                DailySummaryNotifier.showNowIfDue(app, forceFromAlarm = true)
            } catch (e: Exception) {
                AppLog.e("NOTIF", "Receiver error: ${e.message}")
            } finally {
                try { ReportScheduler.scheduleDaily(app) } catch (_: Exception) {}
                try { pending.finish() } catch (_: Exception) {}
            }
        }.start()
    }
}
