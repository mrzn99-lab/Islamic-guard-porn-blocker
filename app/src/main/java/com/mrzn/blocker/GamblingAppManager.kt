/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object GamblingAppManager {

    private const val FILE_NAME = "gambling_apps.txt"

    @Volatile private var loaded = false
    private val gamblingPackages = HashSet<String>()
    private val gamblingKeywords = HashSet<String>()
    private val gamblingDomains = HashSet<String>()
    private val labelCache = ConcurrentHashMap<String, String>()

    fun init(context: Context) {
        loadIfNeeded(context.applicationContext)
    }

    private fun loadIfNeeded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            try {
                var section = "AUTO"
                context.assets.open(FILE_NAME).use { input ->
                    BufferedReader(InputStreamReader(input)).forEachLine { raw ->
                        val trimmed = raw.trim()
                        if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEachLine
                        when (trimmed.uppercase(Locale.ROOT)) {
                            "[PACKAGES]" -> { section = "PACKAGES"; return@forEachLine }
                            "[KEYWORDS]" -> { section = "KEYWORDS"; return@forEachLine }
                            "[DOMAINS]" -> { section = "DOMAINS"; return@forEachLine }
                        }
                        val v = trimmed.lowercase(Locale.ROOT)
                        when (section) {
                            "PACKAGES" -> gamblingPackages.add(v)
                            "KEYWORDS" -> gamblingKeywords.add(v)
                            "DOMAINS" -> gamblingDomains.add(v)
                            else -> if (v.contains(".")) gamblingPackages.add(v) else gamblingKeywords.add(v)
                        }
                    }
                }
                loaded = true
                AppLog.d(
                    "GAMBLING",
                    "Loaded ${gamblingPackages.size} pkgs, ${gamblingKeywords.size} kws, ${gamblingDomains.size} domains"
                )
            } catch (e: Exception) {
                AppLog.e("GAMBLING", "Failed to load: ${e.message}")
            }
        }
    }

    private fun getAppLabelLower(context: Context, pkg: String): String {
        labelCache[pkg]?.let { return it }
        val label = try {
            val pm = context.applicationContext.packageManager
            val ai = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(ai).toString().trim().lowercase(Locale.ROOT)
        } catch (_: Exception) {
            ""
        }
        labelCache[pkg] = label
        return label
    }

    /**
     * Checks whether [pkg] or its installed app label belongs to a gambling app.
     * Deliberately runs even if Android categorizes the APK under CATEGORY_GAME.
     */
    fun isGamblingApp(context: Context, pkg: String): Boolean {
        if (pkg.isBlank() || pkg == context.packageName) return false
        loadIfNeeded(context)

        val pkgLower = pkg.lowercase(Locale.ROOT)
        if (gamblingPackages.contains(pkgLower)) return true
        for (gPkg in gamblingPackages) {
            if (pkgLower == gPkg || pkgLower.startsWith("$gPkg.") || pkgLower.contains(".$gPkg")) {
                return true
            }
        }

        val labelLower = getAppLabelLower(context, pkg)
        val pkgTokens = pkgLower.split('.', '_', '-', ' ').filter { it.isNotEmpty() }
        val labelTokens = labelLower.split('.', '_', '-', ' ').filter { it.isNotEmpty() }

        for (kw in gamblingKeywords) {
            if (kw.length < 3) continue
            if (kw.length >= 4) {
                if (pkgLower.contains(kw)) return true
                if (labelLower.isNotEmpty() && labelLower.contains(kw)) return true
            } else {
                // Short tokens like "bet": match exact package/label token to avoid false positives
                if (pkgTokens.any { it == kw } || labelTokens.any { it == kw }) return true
            }
        }
        return false
    }

    fun isGamblingUrl(url: String): Boolean {
        if (url.isBlank()) return false
        BlockerAccessibilityService.instance?.let { loadIfNeeded(it) }
        val host = DomainHelper.extractHost(url)
        val lower = url.lowercase(Locale.ROOT)
        return gamblingDomains.any { d ->
            if (host.isNotEmpty()) host == d || host.endsWith(".$d")
            else lower.contains(d)
        }
    }
}
