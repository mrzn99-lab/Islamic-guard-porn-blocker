/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context

/**
 * Tracks temporary navigation to Settings ONLY to turn ON missing permissions.
 * Never allows turning OFF active Accessibility / Device Admin or Uninstalling the app.
 */
object PermissionFlow {

    @Volatile var active = false
    @Volatile private var startedAt = 0L
    @Volatile private var outsideSince = 0L
    private var lastNonSystemOwn = false

    private const val MAX_MS = 3 * 60_000L
    private const val LEAVE_MS = 1_200L

    private val SETTINGS_LIKE = listOf(
        "com.android.settings", "com.google.android.settings", "permissioncontroller",
        "packageinstaller", "com.android.systemui",
        "com.coloros.safecenter", "com.oplus.battery", "com.oplus.appdetail", "com.oppo.safe",
        "com.miui.securitycenter", "com.samsung.android.lool", "com.samsung.android.settings",
        "com.huawei.systemmanager", "com.vivo.permissionmanager", "com.iqoo.secure"
    )

    private val TITLE_KEYS = listOf(
        "islamic guard", "accessibility", "usage access", "usage data", "display over", "draw over", "appear on top",
        "overlay", "battery", "optimi", "device admin", "administrator", "admin app", "all files", "manage all files",
        "files access", "notification", "alarm", "reminder", "auto-start", "autostart", "startup", "background",
        "restricted", "app info",
        "অ্যাক্সেসিবিলিটি", "ব্যবহার", "ব্যাটারি", "অন্য অ্যাপ", "ডিভাইস অ্যাডমিন", "সব ফাইল", "বিজ্ঞপ্তি", "অ্যালার্ম", "অ্যাপ তথ্য",
        "एक्सेसिबिलिटी", "बैटरी", "अन्य ऐप", "डिवाइस एडमिन", "सभी फ़ाइल", "सूचना", "अलार्म"
    )

    fun begin() { active = true; startedAt = System.currentTimeMillis(); outsideSince = 0L }
    fun end() { active = false; outsideSince = 0L }

    fun update(inside: Boolean) {
        if (!active) return
        if (inside) outsideSince = 0L else if (outsideSince == 0L) outsideSince = System.currentTimeMillis()
    }

    fun shouldEnd(): Boolean {
        if (!active) return false
        val now = System.currentTimeMillis()
        if (now - startedAt > MAX_MS) return true
        return outsideSince != 0L && now - outsideSince >= LEAVE_MS
    }

    fun isSettingsLike(pkg: String): Boolean =
        pkg == "android" || SETTINGS_LIKE.any { pkg.contains(it) }

    fun isRelatedTitle(title: String): Boolean {
        val t = title.lowercase().trim()
        if (t.isEmpty()) return true
        return TITLE_KEYS.any { t.contains(it) }
    }

    fun onWindow(ctx: Context, pkg: String, title: String) {
        val own = pkg == ctx.packageName
        val sysUi = pkg == "com.android.systemui"
        val settings = isSettingsLike(pkg)

        if (active && shouldEnd()) {
            end()
        }

        if (!active) {
            if (settings && !sysUi && lastNonSystemOwn &&
                (PermissionWatchdog.getMissingPermissions(ctx).isNotEmpty() || ProtectionGuard.isSetupOnTop(ctx))
            ) {
                begin()
            }
        } else {
            when {
                own -> update(true)
                sysUi -> { /* Ignore transient SystemUI shade/dialog */ }
                settings -> update(isRelatedTitle(title))
                else -> update(false)
            }
        }
        if (!sysUi) lastNonSystemOwn = own
    }
}
