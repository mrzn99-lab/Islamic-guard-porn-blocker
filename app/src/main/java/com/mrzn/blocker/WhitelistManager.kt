/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.content.SharedPreferences

object WhitelistManager {

    private const val PREF = "whitelist_prefs"
    private const val KEY_ENABLED = "wl_enabled"
    private const val KEY_PKGS = "wl_packages"

    private fun prefs(c: Context): SharedPreferences =
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun isEnabled(c: Context): Boolean =
        prefs(c).getBoolean(KEY_ENABLED, false)

    fun setEnabled(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean(KEY_ENABLED, on).apply()
    }

    fun getAllowed(c: Context): Set<String> =
        prefs(c).getStringSet(KEY_PKGS, defaultPkgs(c)) ?: defaultPkgs(c)

    fun setAllowed(c: Context, pkgs: Set<String>) {
        prefs(c).edit().putStringSet(KEY_PKGS, pkgs.toSet()).apply()
    }

    fun toggle(c: Context, pkg: String) {
        val set = getAllowed(c).toMutableSet()
        if (set.contains(pkg)) set.remove(pkg) else set.add(pkg)
        setAllowed(c, set)
    }

    fun isAllowed(c: Context, pkg: String): Boolean =
        getAllowed(c).contains(pkg)

    private fun defaultPkgs(c: Context): Set<String> =
        WordStore.list(c, "skip_pkg_list").toSet()
}
