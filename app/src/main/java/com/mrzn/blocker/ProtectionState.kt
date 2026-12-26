/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.provider.Settings

object ProtectionState {

    fun isAccessibilityEnabled(context: Context): Boolean {
        return try {
            val enabled = Settings.Secure.getInt(
                context.contentResolver,
                Settings.Secure.ACCESSIBILITY_ENABLED,
                0
            )

            if (enabled != 1) {
                return false
            }

            val prefix = "${context.packageName}/"

            val services = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()

            services.split(":").any {
                it.equals(
                    "${context.packageName}/${BlockerAccessibilityService::class.java.name}",
                    ignoreCase = true
                ) || it.startsWith(
                    prefix,
                    ignoreCase = true
                )
            }
        } catch (e: Exception) {
            AppLog.e(
                "WATCHDOG",
                "Accessibility state check failed",
                e
            )
            false
        }
    }
}
