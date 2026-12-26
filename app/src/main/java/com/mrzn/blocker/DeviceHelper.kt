/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

object DeviceHelper {

    enum class Brand {
        SAMSUNG, XIAOMI, OPPO, VIVO, REALME, HUAWEI, HONOR,
        INFINIX, TECNO, ITEL, ONEPLUS, MOTOROLA, NOKIA,
        ASUS, LENOVO, GOOGLE, OTHER
    }

    fun getBrand(): Brand {
        val m = Build.MANUFACTURER.lowercase()
        val b = Build.BRAND.lowercase()
        return when {
            m.contains("samsung") || b.contains("samsung") -> Brand.SAMSUNG
            m.contains("xiaomi") || b.contains("xiaomi") ||
                m.contains("redmi") || b.contains("poco") -> Brand.XIAOMI
            m.contains("oppo") || b.contains("oppo") -> Brand.OPPO
            m.contains("vivo") || b.contains("vivo") -> Brand.VIVO
            m.contains("realme") -> Brand.REALME
            m.contains("huawei") -> Brand.HUAWEI
            m.contains("honor") -> Brand.HONOR
            m.contains("infinix") -> Brand.INFINIX
            m.contains("tecno") -> Brand.TECNO
            m.contains("itel") -> Brand.ITEL
            m.contains("oneplus") -> Brand.ONEPLUS
            m.contains("motorola") || m.contains("moto") -> Brand.MOTOROLA
            m.contains("nokia") -> Brand.NOKIA
            m.contains("asus") -> Brand.ASUS
            m.contains("lenovo") -> Brand.LENOVO
            m.contains("google") -> Brand.GOOGLE
            else -> Brand.OTHER
        }
    }

    fun brandName(): String = when (getBrand()) {
        Brand.SAMSUNG -> "Samsung"
        Brand.XIAOMI -> "Xiaomi"
        Brand.OPPO -> "Oppo"
        Brand.VIVO -> "Vivo"
        Brand.REALME -> "Realme"
        Brand.HUAWEI -> "Huawei"
        Brand.HONOR -> "Honor"
        Brand.INFINIX -> "Infinix"
        Brand.TECNO -> "Tecno"
        Brand.ITEL -> "itel"
        Brand.ONEPLUS -> "OnePlus"
        Brand.MOTOROLA -> "Motorola"
        Brand.NOKIA -> "Nokia"
        Brand.ASUS -> "Asus"
        Brand.LENOVO -> "Lenovo"
        Brand.GOOGLE -> "Google Pixel"
        Brand.OTHER -> Build.MANUFACTURER
    }

    fun openBatterySettings(ctx: Context): Boolean {
        // ১. সরাসরি আমাদের অ্যাপের জন্য exemption চাওয়া
        try {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            intent.data = Uri.parse("package:${ctx.packageName}")
            ctx.startActivity(intent)
            return true
        } catch (_: Exception) {}

        // ২. ব্যাটারি সেভার লিস্ট
        try {
            ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            return true
        } catch (_: Exception) {}

        // ৩. অ্যাপের স্পেসিফিক ব্যাটারি পেজ
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            intent.data = Uri.parse("package:${ctx.packageName}")
            ctx.startActivity(intent)
            return true
        } catch (_: Exception) {}

        return false
    }

    fun openAppSettings(ctx: Context): Boolean = try {
        val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${ctx.packageName}")
        }
        ctx.startActivity(i)
        true
    } catch (_: Exception) { false }

    fun openAutoStartSettings(ctx: Context): Boolean {
        val intents = getAutoStartIntents()
        for (comp in intents) {
            try {
                val i = Intent().apply {
                    component = comp
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                ctx.startActivity(i)
                return true
            } catch (_: Exception) { continue }
        }
        return false
    }

    private fun getAutoStartIntents(): List<ComponentName> = when (getBrand()) {
        Brand.XIAOMI -> listOf(
            ComponentName("com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity"),
            ComponentName("com.miui.securitycenter",
                "com.miui.powercenter.PowerSettings")
        )
        Brand.OPPO -> listOf(
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
            ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.FakeActivity")
        )
        Brand.REALME -> listOf(
            ComponentName("com.coloros.safecenter",
                "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.coloros.safecenter",
                "com.coloros.safecenter.startupapp.StartupAppListActivity")
        )
        Brand.VIVO -> listOf(
            ComponentName("com.vivo.permissionmanager",
                "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
            ComponentName("com.iqoo.secure",
                "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity")
        )
        Brand.HUAWEI -> listOf(
            ComponentName("com.huawei.systemmanager",
                "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            ComponentName("com.huawei.systemmanager",
                "com.huawei.systemmanager.optimize.process.ProtectActivity")
        )
        Brand.HONOR -> listOf(
            ComponentName("com.huawei.systemmanager",
                "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")
        )
        Brand.INFINIX -> listOf(
            ComponentName("com.transsion.phonemaster",
                "com.cyin.himgr.autostart.AutoStartActivity"),
            ComponentName("com.transsion.phonemaster",
                "com.transsion.phonemaster.ui.MainActivity")
        )
        Brand.TECNO -> listOf(
            ComponentName("com.transsion.phonemaster",
                "com.cyin.himgr.autostart.AutoStartActivity"),
            ComponentName("com.transsion.phonemaster",
                "com.transsion.phonemaster.ui.MainActivity")
        )
        Brand.ITEL -> listOf(
            ComponentName("com.transsion.phonemaster",
                "com.cyin.himgr.autostart.AutoStartActivity")
        )
        Brand.ONEPLUS -> listOf(
            ComponentName("com.oneplus.security",
                "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity")
        )
        Brand.SAMSUNG -> listOf(
            ComponentName("com.samsung.android.lool",
                "com.samsung.android.sm.ui.battery.BatteryActivity"),
            ComponentName("com.samsung.android.lool",
                "com.samsung.android.sm.battery.ui.BatteryActivity")
        )
        Brand.ASUS -> listOf(
            ComponentName("com.asus.mobilemanager",
                "com.asus.mobilemanager.powersaver.PowerSaverSettings")
        )
        Brand.LENOVO -> listOf(
            ComponentName("com.lenovo.security",
                "com.lenovo.security.purebackground.PureBackgroundActivity")
        )
        else -> emptyList()
    }

    fun getInstructions(): String = when (getBrand()) {
        Brand.SAMSUNG ->
            "Samsung (One UI) Fix:\n\n" +
            "১. Battery → Unrestricted\n" +
            "২. Battery and device care\n" +
            "   → Background usage limits\n" +
            "   → Never sleeping apps → + → Islamic Guard\n" +
            "৩. Auto optimization\n" +
            "   → Auto disable unused apps → OFF\n" +
            "৪. Recent apps → Lock"
        Brand.XIAOMI ->
            "Xiaomi (MIUI) Fix:\n\n" +
            "১. Battery saver → No restrictions\n" +
            "২. Autostart → ON\n" +
            "৩. Display pop-up windows → ON\n" +
            "৪. Recent apps → Lock"
        Brand.OPPO, Brand.REALME ->
            "Oppo/Realme Fix:\n\n" +
            "১. Battery → Don't optimize\n" +
            "২. Auto launch → ON\n" +
            "৩. Startup Manager → ON"
        Brand.VIVO ->
            "Vivo Fix:\n\n" +
            "১. Battery → High background power → Allow\n" +
            "২. Autostart → ON"
        Brand.HUAWEI, Brand.HONOR ->
            "Huawei/Honor Fix:\n\n" +
            "১. Battery → App launch → Manage manually\n" +
            "   ✓ Auto-launch ✓ Run in background"
        Brand.INFINIX, Brand.TECNO, Brand.ITEL ->
            "Infinix/Tecno/itel Fix:\n\n" +
            "১. Phone Master → Power → Whitelist\n" +
            "২. Autostart → ON"
        else ->
            "General Fix:\n\n" +
            "১. Battery → Unrestricted\n" +
            "২. Autostart → ON\n" +
            "৩. Recent apps → Lock"
    }
}
