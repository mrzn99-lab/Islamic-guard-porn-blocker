/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Identifies browser packages dynamically via PackageManager ACTION_VIEW https:// query
 * plus common package-name heuristics (no hardcoded skip lists).
 */
object BrowserManager {

    private val dynamicBrowsers = ConcurrentHashMap.newKeySet<String>()
    @Volatile private var queriedAt = 0L

    fun isEnabled(ctx: Context): Boolean = true

    fun setEnabled(ctx: Context, enabled: Boolean) { /* always active */ }

    private fun refreshDynamic(ctx: Context) {
        val now = System.currentTimeMillis()
        if (now - queriedAt < 5 * 60_000L && dynamicBrowsers.isNotEmpty()) return
        queriedAt = now
        try {
            val pm = ctx.packageManager
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
            val list = if (Build.VERSION.SDK_INT >= 33) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            }
            for (ri in list) {
                ri.activityInfo?.packageName?.lowercase(Locale.ROOT)?.let { dynamicBrowsers.add(it) }
            }
        } catch (_: Exception) {}
    }

    fun isBrowser(pkg: String): Boolean {
        if (pkg.isBlank()) return false
        val lower = pkg.lowercase(Locale.ROOT)
        BlockerAccessibilityService.instance?.let { refreshDynamic(it) }
        if (lower in dynamicBrowsers) return true
        return lower.contains("browser") ||
            lower.contains("chrome") ||
            lower.contains("firefox") ||
            lower.contains("mozilla") ||
            lower.contains("opera") ||
            lower.contains("brave") ||
            lower.contains("emmx") ||
            lower.contains("sbrowser") ||
            lower.contains("duckduckgo") ||
            lower.contains("vivaldi") ||
            lower.contains("ecosia") ||
            lower.contains("qwant") ||
            lower.contains("ucmobile") ||
            lower.contains("webview")
    }
}
