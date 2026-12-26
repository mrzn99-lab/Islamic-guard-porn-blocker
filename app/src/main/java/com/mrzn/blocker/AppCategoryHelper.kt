/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import java.util.concurrent.ConcurrentHashMap

/**
 * Queries installed app category via Android PackageManager without any skip list.
 * Any app marked by Android/Play Store as CATEGORY_GAME or FLAG_IS_GAME has all
 * automatic scanning and blocking bypassed.
 */
object AppCategoryHelper {

    private val gameCache = ConcurrentHashMap<String, Boolean>()

    fun isGame(ctx: Context, pkg: String?): Boolean {
        if (pkg.isNullOrBlank() || pkg == "unknown" || pkg == ctx.packageName) return false
        gameCache[pkg]?.let { return it }

        val detected = try {
            val ai = ctx.applicationContext.packageManager.getApplicationInfo(pkg, 0)
            val isCategoryGame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ai.category == ApplicationInfo.CATEGORY_GAME
            } else {
                false
            }
            @Suppress("DEPRECATION")
            val isLegacyGameFlag = (ai.flags and ApplicationInfo.FLAG_IS_GAME) != 0
            isCategoryGame || isLegacyGameFlag
        } catch (_: Exception) {
            false
        }

        gameCache[pkg] = detected
        return detected
    }

    fun clearCache() {
        gameCache.clear()
    }
}
