/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.appcompat.app.AlertDialog

object RestrictedSettingsDialog {

    fun show(ctx: Context) {
        val msg = """
কেন এই dialog আসছে?

Android 13+ এ Google নিরাপত্তার জন্য sideload করা app এর 
Accessibility/Usage Access block করে রাখে।

সমাধান (৩০ সেকেন্ড):

১. Settings → Apps → Islamic Guard

২. উপরে ডানে ⋮ (৩-ডট menu) tap করুন

৩. "Allow restricted settings" select করুন

৪. ফিরে এসে Accessibility আবার enable করুন

এবার কাজ করবে।
        """.trimIndent()

        AlertDialog.Builder(ctx)
            .setTitle("Enable Restricted Settings")
            .setMessage(msg)
            .setPositiveButton("Open App Info") { _, _ ->
                try {
                    val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:${ctx.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    ctx.startActivity(i)
                } catch (_: Exception) {}
            }
            .setNegativeButton("Close", null)
            .show()
    }

    /** Android 13+ where sideload apps need explicit allow */
    fun requiresUnlock(): Boolean {
        return Build.VERSION.SDK_INT >= 33
    }
}
