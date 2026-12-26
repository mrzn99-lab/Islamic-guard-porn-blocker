/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings

object PermissionHelper {

    fun isAccessibilityOn(ctx: Context): Boolean {
        // সেটিংসের আসল অবস্থা দেখি (সার্ভিস বন্ধ করলে সাথে সাথে ধরা পড়ে)
        return try {
            val enabled = Settings.Secure.getInt(ctx.contentResolver, "accessibility_enabled", 0)
            val list = Settings.Secure.getString(ctx.contentResolver, "enabled_accessibility_services") ?: ""
            enabled == 1 && list.split(':').any { it.startsWith(ctx.packageName + "/") }
        } catch (_: Exception) { BlockerAccessibilityService.isRunning }
    }

    fun hasUsageAccess(ctx: Context): Boolean = try {
        val appOps = ctx.getSystemService(AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), ctx.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), ctx.packageName)
        }
        mode == AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) { false }

    fun isAdminActive(ctx: Context): Boolean = try {
        val dpm = ctx.getSystemService(DevicePolicyManager::class.java)
        dpm.isAdminActive(ComponentName(ctx, MyDeviceAdminReceiver::class.java))
    } catch (_: Exception) { false }

    fun isBatteryExempt(ctx: Context): Boolean = try {
        val pm = ctx.getSystemService(PowerManager::class.java)
        pm.isIgnoringBatteryOptimizations(ctx.packageName)
    } catch (_: Exception) { false }

    fun isOverlayGranted(ctx: Context): Boolean = try {
        Settings.canDrawOverlays(ctx)
    } catch (_: Exception) { false }

    fun openAccessibility(ctx: Context) {
        try { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }

    fun openUsageAccess(ctx: Context) {
        try { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }

    fun requestBatteryExempt(ctx: Context) {
        try {
            val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${ctx.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(i)
        } catch (_: Exception) {}
    }

    fun requestOverlay(ctx: Context) {
        try {
            val i = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                data = Uri.parse("package:${ctx.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(i)
        } catch (_: Exception) {}
    }

    /** All critical permissions required for protection to work */
    fun allCriticalOk(ctx: Context): Boolean {
        return isAccessibilityOn(ctx) && hasUsageAccess(ctx) && isBatteryExempt(ctx)
    }
}
