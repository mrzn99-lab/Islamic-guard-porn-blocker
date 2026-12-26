/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker.report

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.mrzn.blocker.AppLog
import com.mrzn.blocker.DailySummaryNotifier

class DailyReportWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        return try {
            val app = applicationContext
            DailySummaryNotifier.showNowIfDue(app, forceFromAlarm = false)
            ReportScheduler.scheduleDaily(app)
            Result.success()
        } catch (e: Exception) {
            AppLog.e("REPORT_WORKER", "doWork error: ${e.message}")
            Result.retry()
        }
    }
}
