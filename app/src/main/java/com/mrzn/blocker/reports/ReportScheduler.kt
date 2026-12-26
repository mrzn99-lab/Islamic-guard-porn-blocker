/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker.report

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.mrzn.blocker.AlarmUtil
import com.mrzn.blocker.AppLog
import com.mrzn.blocker.DailySummaryNotifier
import com.mrzn.blocker.DailySummaryReceiver
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object ReportScheduler {
    private const val WORK_NAME = "daily_report_work"
    private const val REQ_CODE = 7002
    const val REPORT_HOUR = 21
    const val REPORT_MINUTE = 0

    @Volatile private var lastEnsureMs = 0L

    fun next9PmMillis(): Long {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, REPORT_HOUR)
            set(Calendar.MINUTE, REPORT_MINUTE)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (!after(now)) add(Calendar.DAY_OF_YEAR, 1)
        }
        return target.timeInMillis
    }

    /**
     * Schedules both an exact RTC_WAKEUP alarm at 21:00:00 AND a WorkManager fallback ~21:03:00.
     * Deduplication via ReportRepository ensures the user never gets two alerts on the same evening.
     */
    fun scheduleDaily(context: Context) {
        val app = context.applicationContext
        val triggerAt = next9PmMillis()
        val delayMs = (triggerAt - System.currentTimeMillis()).coerceAtLeast(60_000L)

        // 1. Primary: Exact Wake Alarm targeting DailySummaryReceiver
        try {
            val intent = Intent(app, DailySummaryReceiver::class.java).apply {
                putExtra("scheduled_at", triggerAt)
            }
            val pi = PendingIntent.getBroadcast(
                app,
                REQ_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            AlarmUtil.setWake(app, triggerAt, pi)
            AppLog.d("REPORT_SCHED", "Exact 9 PM alarm armed for $triggerAt")
        } catch (e: Exception) {
            AppLog.e("REPORT_SCHED", "Alarm schedule failed: ${e.message}")
        }

        // 2. Backup: WorkManager OneTimeWorkRequest slightly after 21:00 in case OEM Doze drops the alarm
        try {
            val backupDelay = delayMs + 3 * 60_000L
            val work = OneTimeWorkRequestBuilder<DailyReportWorker>()
                .setInitialDelay(backupDelay, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(app).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                work
            )
            AppLog.d("REPORT_SCHED", "WorkManager 9 PM backup scheduled in ${backupDelay / 60000}m")
        } catch (e: Exception) {
            AppLog.e("REPORT_SCHED", "WorkManager schedule failed: ${e.message}")
        }
    }

    /**
     * Safe to call from WatchdogService / MainActivity / MrznApp / AccessibilityService:
     * 1) Keeps 9 PM schedule armed (throttled to avoid WorkManager churn)
     * 2) If it is currently >= 21:00 today and today's report has not yet been delivered,
     *    triggers immediate catch-up delivery on a background thread.
     */
    fun ensureScheduledAndCatchUp(context: Context) {
        val app = context.applicationContext
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastEnsureMs > 20 * 60_000L) {
            lastEnsureMs = nowMs
            scheduleDaily(app)
        }

        try {
            val cal = Calendar.getInstance()
            if (cal.get(Calendar.HOUR_OF_DAY) >= REPORT_HOUR) {
                val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                if (!ReportRepository.wasSentForDate(app, todayStr)) {
                    Thread {
                        try {
                            DailySummaryNotifier.showNowIfDue(app, forceFromAlarm = false)
                        } catch (_: Exception) {}
                    }.start()
                }
            }
        } catch (_: Exception) {}
    }
}
