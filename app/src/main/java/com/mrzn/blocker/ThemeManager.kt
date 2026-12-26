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

object ThemeManager {

    private const val PREF = "mrzn_theme"
    private const val KEY_SELECTED = "selected_theme"

    val ALL_THEMES = listOf(
        "theme_none",
        "theme1",
        "theme2",
        "theme3",
        "theme4"
    )

    fun label(name: String): String = when (name) {
        "theme_none" -> "Default Dark"
        "theme1" -> "Theme 1"
        "theme2" -> "Theme 2"
        "theme3" -> "Theme 3"
        "theme4" -> "Theme 4"
        else -> name
    }

    private fun prefs(c: Context): SharedPreferences =
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun getSelected(c: Context): String =
        prefs(c).getString(KEY_SELECTED, "theme_none") ?: "theme_none"

    fun setSelected(c: Context, theme: String) {
        prefs(c).edit().putString(KEY_SELECTED, theme).apply()
    }

    fun getDrawableRes(c: Context, theme: String): Int {
        if (theme == "theme_none") return 0
        return c.resources.getIdentifier(theme, "drawable", c.packageName)
    }

    fun themeExists(c: Context, theme: String): Boolean {
        if (theme == "theme_none") return true
        return getDrawableRes(c, theme) != 0
    }
}
