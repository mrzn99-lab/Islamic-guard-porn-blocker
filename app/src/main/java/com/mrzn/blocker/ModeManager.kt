/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.SharedPreferences

object ModeManager {

    const val MODE_EASY = "easy"
    const val MODE_HARD = "hard"
    const val MODE_EXTRA = "extra"

    private const val PREF = "mrzn_mode"
    private const val KEY_MODE = "current_mode"
    private const val KEY_SELECTED = "mode_selected"
    private const val KEY_LAST_CHECK = "last_mode_check"

    private fun prefs(c: Context): SharedPreferences =
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun getMode(c: Context): String =
        prefs(c).getString(KEY_MODE, MODE_EASY) ?: MODE_EASY

    fun isSelected(c: Context): Boolean =
        prefs(c).getBoolean(KEY_SELECTED, false)

    fun setMode(c: Context, mode: String) {
        prefs(c).edit()
            .putString(KEY_MODE, mode)
            .putBoolean(KEY_SELECTED, true)
            .apply()
    }

    /** True only when ADB Device Owner permission has actually been granted on this device. */
    fun isDeviceOwner(c: Context): Boolean = try {
        val dpm = c.getSystemService(DevicePolicyManager::class.java)
        dpm != null && dpm.isDeviceOwnerApp(c.packageName)
    } catch (_: Exception) {
        false
    }

    /**
     * Immediately reverts Extra Hard Mode back to Hard Mode when Device Owner (ADB) is NOT active,
     * so users without a computer are never locked out of the app. Real Device Owners remain locked.
     */
    fun revertExtraToHardIfNotOwner(c: Context): Boolean {
        return try {
            if (getMode(c) == MODE_EXTRA && !isDeviceOwner(c)) {
                setMode(c, MODE_HARD)
                prefs(c).edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
                AppLog.d("MODE", "Reverted Extra → Hard (Device Owner not active)")
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun checkAndDowngradeIfNeeded(c: Context) {
        try {
            val current = getMode(c)
            if (current == MODE_EXTRA) {
                revertExtraToHardIfNotOwner(c)
            }
        } catch (_: Exception) {}
    }

    fun canUpgradeTo(c: Context, target: String): Boolean = modeRank(target) > modeRank(getMode(c))
    fun isUpgrade(current: String, target: String): Boolean = modeRank(target) > modeRank(current)

    private fun modeRank(mode: String): Int = when (mode) {
        MODE_EASY -> 1
        MODE_HARD -> 2
        MODE_EXTRA -> 3
        else -> 1
    }

    fun modeEmoji(mode: String): String = when (mode) {
        MODE_EASY, MODE_HARD, MODE_EXTRA -> "•"
        else -> "•"
    }

    /** Uninstall, Accessibility, and Device Admin guard active in Hard/Extra, or whenever Admin or Trusted PIN is enabled. */
    fun hasUninstallProtection(c: Context): Boolean =
        getMode(c) != MODE_EASY || PermissionHelper.isAdminActive(c) || TrustedPinManager.hasPin(c)

    fun hasSettingsProtection(c: Context): Boolean = hasUninstallProtection(c)
    fun hasExtraProtection(c: Context): Boolean = getMode(c) == MODE_EXTRA && isDeviceOwner(c)

    fun reset(c: Context) { prefs(c).edit().clear().apply() }
}
