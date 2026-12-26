package com.mrzn.blocker.report

import android.content.Context
import com.mrzn.blocker.LanguageManager
import com.mrzn.blocker.NotificationHelper

object ReportNotificationManager {

    fun show(context: Context, msg: GeneratedMessage, @Suppress("UNUSED_PARAMETER") tag: String = "") {
        val (title, body) = when (LanguageManager.getLanguage(context)) {
            LanguageManager.LANG_BN -> msg.titleBn to msg.bodyBn
            LanguageManager.LANG_HI -> msg.titleHi to msg.bodyHi
            else -> msg.titleEn to msg.bodyEn
        }
        NotificationHelper.showDailyReport(context, title, body)
    }
}
