/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.os.Build
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CrashCatcher {
    private const val PREF = "crash_log"
    private const val KEY = "last"

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        val appCtx = context.applicationContext
        installed = true
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                writeLog(appCtx, "UNCAUGHT (${thread.name})", throwable)
            } catch (_: Throwable) {}
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }

    fun record(context: Context, tag: String, throwable: Throwable) {
        try {
            writeLog(context.applicationContext, tag, throwable)
        } catch (_: Throwable) {}
    }

    private fun writeLog(appCtx: Context, tag: String, throwable: Throwable) {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val log = "Time: " +
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()) + "\n" +
            "Source: $tag\n" +
            "Device: ${Build.MANUFACTURER} ${Build.MODEL}\n" +
            "Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})\n\n" +
            sw.toString()
        appCtx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putString(KEY, log).commit()
    }

    fun getLast(context: Context): String? =
        try {
            context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getString(KEY, null)
        } catch (_: Throwable) {
            null
        }

    fun clear(context: Context) {
        try {
            context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().clear().commit()
        } catch (_: Throwable) {}
    }
}
