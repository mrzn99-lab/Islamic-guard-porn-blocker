/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import androidx.appcompat.app.AlertDialog

object AutoOffGuideDialog {
    fun show(context: Context) {
        val brand = DeviceHelper.brandName()
        val instructions = DeviceHelper.getInstructions()

        AlertDialog.Builder(context)
            .setTitle("Battery Fix - $brand")
            .setMessage("Protection বন্ধ হওয়া রোধ করুন:\n\n" + instructions)
            .setPositiveButton("Battery") { _, _ ->
                if (!DeviceHelper.openBatterySettings(context)) {
                    DeviceHelper.openAppSettings(context)
                }
            }
            .setNeutralButton("Autostart") { _, _ ->
                DeviceHelper.openAutoStartSettings(context)
            }
            .setNegativeButton("Close", null)
            .show()
    }
}
