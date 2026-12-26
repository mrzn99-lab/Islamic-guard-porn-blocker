/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import android.os.Bundle
import android.widget.Toast

/** নোটিফিকেশনে চাপলে: ১×১ / ১×২ উইজেট বেছে সরাসরি হোম-স্ক্রিনে বসানোর অনুরোধ */
class WidgetSuggestActivity : Activity() {

    private fun t(bn: String, en: String, hi: String = en) = LanguageManager.pick(this, bn, en, hi)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WidgetSuggester.markShown(this)

        val items = arrayOf(
            t("১×১ উইজেট (ছোট)", "1×1 widget (small)", "1×1 विजेट (छोटा)"),
            t("১×২ উইজেট (লম্বা)", "1×2 widget (tall)", "1×2 विजेट (लंबा)"),
            t("পরে", "Later", "बाद में")
        )
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(t("Iron Will উইজেট যোগ করুন", "Add Iron Will widget", "Iron Will विजेट जोड़ें"))
            .setItems(items) { _, which ->
                when (which) {
                    0 -> pin(CompactWidget1x1::class.java)
                    1 -> pin(CompactWidget1x2::class.java)
                }
                finish()
            }
            .setOnCancelListener { finish() }
            .show()
    }

    private fun pin(cls: Class<*>) {
        try {
            val mgr = AppWidgetManager.getInstance(this)
            if (Build.VERSION.SDK_INT >= 26 && mgr.isRequestPinAppWidgetSupported) {
                mgr.requestPinAppWidget(ComponentName(this, cls), null, null)
                return
            }
        } catch (_: Exception) {}
        Toast.makeText(this,
            t("হোম-স্ক্রিন চেপে ধরুন → Widgets → Islamic Guard", "Long-press home screen → Widgets → Islamic Guard"),
            Toast.LENGTH_LONG).show()
    }
}
