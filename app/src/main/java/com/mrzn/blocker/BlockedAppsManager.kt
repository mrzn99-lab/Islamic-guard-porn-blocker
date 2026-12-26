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

object BlockedAppsManager {

    private const val PREF = "blocked_apps_prefs"
    private const val KEY_ENABLED = "ba_enabled"
    private const val KEY_PKGS = "ba_packages"

    @Volatile private var cachedEnabled: Boolean? = null
    @Volatile private var cachedPkgs: Set<String>? = null

    private fun prefs(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun isEnabled(c: Context): Boolean {
        cachedEnabled?.let { return it }
        val v = prefs(c).getBoolean(KEY_ENABLED, false)
        cachedEnabled = v
        return v
    }

    @Synchronized
    fun setEnabled(c: Context, on: Boolean) {
        cachedEnabled = on
        prefs(c).edit().putBoolean(KEY_ENABLED, on).commit()
    }

    fun getBlocked(c: Context): Set<String> {
        cachedPkgs?.let { return it }
        val s = prefs(c).getStringSet(KEY_PKGS, emptySet())?.toSet() ?: emptySet()
        cachedPkgs = s
        return s
    }

    @Synchronized
    fun setBlocked(c: Context, pkgs: Set<String>) {
        val copy = pkgs.toSet()
        cachedPkgs = copy
        prefs(c).edit().putStringSet(KEY_PKGS, copy).commit()
    }

    @Synchronized
    fun setBlocked(c: Context, pkg: String, isBlocked: Boolean) {
        val s = getBlocked(c).toMutableSet()
        if (isBlocked) s.add(pkg) else s.remove(pkg)
        setBlocked(c, s)
        AppLog.d("APP_BLOCK", "pkg=$pkg blocked=$isBlocked total=${s.size}")
    }

    @Synchronized
    fun toggle(c: Context, pkg: String) {
        val s = getBlocked(c).toMutableSet()
        if (s.contains(pkg)) s.remove(pkg) else s.add(pkg)
        setBlocked(c, s)
    }

    fun isBlocked(c: Context, pkg: String): Boolean {
        if (pkg.isBlank()) return false
        return getBlocked(c).contains(pkg)
    }

    /** True if the app/game should be blocked right now either permanently or by daily timer. */
    fun shouldBlockNow(c: Context, pkg: String): Boolean {
        if (isEnabled(c) && isBlocked(c, pkg)) return true
        return AppTimerManager.isTimeExceeded(c, pkg)
    }

    @Synchronized
    fun clear(c: Context) {
        cachedEnabled = false
        cachedPkgs = emptySet()
        prefs(c).edit().clear().commit()
    }
}
