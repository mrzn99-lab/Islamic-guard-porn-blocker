/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo

/**
 * অ্যাপ চালু (Accessibility activate) করলেই ব্রাউজারের ফিল্টার নিজে থেকে চালু করে দেয় —
 * ইউজারকে সেটিংসে গিয়ে হাতে চালু করতে হয় না।
 *
 *  ১) Private DNS → family.cloudflare-dns.com (সব ব্রাউজারে, সব অ্যাপে অ্যাডাল্ট সাইট ফিল্টার)।
 *     WRITE_SECURE_SETTINGS পারমিশন লাগে (একবার adb দিয়ে দিতে হয়):
 *       adb shell pm grant com.mrzn.blocker android.permission.WRITE_SECURE_SETTINGS
 *  ২) Google SafeSearch → Accessibility দিয়ে পেজ খুলে "Filter explicit results" টগল নিজে চালু করে।
 *     (সর্বোচ্চ ৪০ সেকেন্ড, শুধু ঐ পেজে, শুধু ঐ টগলে ক্লিক করে; সফল হলে আর চলে না)
 */
object BrowserFilterEnforcer {

    private const val PREF = "browser_filter"
    private const val SAFE_URL = "https://www.google.com/safesearch?hl=en"
    private const val RETRY_GAP_MS = 12L * 60 * 60 * 1000
    private const val TIMEOUT_MS = 40_000L

    /** CleanBrowsing Family DNS: Google/Bing/YouTube-এ SafeSearch জোর করে + অ্যাডাল্ট সাইট ব্লক — সম্পূর্ণ ব্যাকগ্রাউন্ডে */
    private const val FAMILY_DNS = "family-filter-dns.cleanbrowsing.org"

    /** true করলে DNS না পারলে ব্রাউজার খুলে SafeSearch টগল করবে (ইউজারের সামনে দেখা যায়) — ডিফল্ট বন্ধ */
    private const val UI_FALLBACK = false

    @Volatile private var running = false
    private var startedAt = 0L
    private var lastActionAt = 0L
    private var attempts = 0

    private fun p(c: Context) = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun onServiceConnected(ctx: Context) {
        try { enablePrivateDns(ctx) } catch (_: Exception) {}
        if (!UI_FALLBACK) return      // ★ ব্রাউজার খুলে ইউজারের সামনে নয়
        try {
            val sp = p(ctx)
            if (sp.getBoolean("safesearch_done", false)) return
            if (System.currentTimeMillis() - sp.getLong("last_try", 0L) < RETRY_GAP_MS) return
            startSafeSearch(ctx)
        } catch (_: Exception) {}
    }

    /** বাইরে থেকে (প্রতি ঘণ্টায়) কল — adb দিয়ে পারমিশন পরে দিলেও DNS বসে যাবে */
    fun ensureDns(ctx: Context) { try { enablePrivateDns(ctx) } catch (_: Exception) {} }

    // ───────── ১) Private DNS ─────────
    private fun enablePrivateDns(ctx: Context): Boolean {
        if (DnsFilterHelper.isEnabled(ctx)) return true
        if (ctx.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") != PackageManager.PERMISSION_GRANTED) return false
        return try {
            Settings.Global.putString(ctx.contentResolver, "private_dns_specifier", FAMILY_DNS)
            Settings.Global.putString(ctx.contentResolver, "private_dns_mode", "hostname")
            AppLog.d("BROWSER_FILTER", "Private DNS enabled")
            true
        } catch (e: Exception) {
            AppLog.e("BROWSER_FILTER", "DNS fail: ${e.message}")
            false
        }
    }

    // ───────── ২) SafeSearch ─────────
    private fun startSafeSearch(ctx: Context) {
        p(ctx).edit().putLong("last_try", System.currentTimeMillis()).apply()
        running = true
        startedAt = System.currentTimeMillis()
        attempts = 0
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SAFE_URL)).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (_: Exception) { running = false }
    }

    /** Accessibility ইভেন্ট থেকে কল হয় */
    fun onEvent(service: AccessibilityService, pkg: String) {
        if (!running) return
        val now = System.currentTimeMillis()
        if (now - startedAt > TIMEOUT_MS) { finish(service, false); return }
        if (!BrowserManager.isBrowser(pkg)) return
        if (now - lastActionAt < 1200L) return
        lastActionAt = now

        val root = try { service.rootInActiveWindow } catch (_: Exception) { null } ?: return
        val toggle = findToggle(root) ?: return
        if (toggle.isChecked) { finish(service, true); return }
        toggle.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        attempts++
        if (attempts >= 4) finish(service, false)
    }

    private fun finish(service: AccessibilityService, ok: Boolean) {
        running = false
        if (ok) {
            p(service).edit().putBoolean("safesearch_done", true).apply()
            AppLog.d("BROWSER_FILTER", "SafeSearch ON")
        }
        try { service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME) } catch (_: Exception) {}
    }

    /** "Filter explicit results" লেবেলের পাশের অন/অফ টগল */
    private fun findToggle(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.addLast(root)
        var count = 0
        while (queue.isNotEmpty() && count < 900) {
            val n = queue.removeFirst()
            count++
            try {
                val label = ((n.text?.toString() ?: "") + " " + (n.contentDescription?.toString() ?: "")).lowercase()
                if (label.contains("explicit") || label.contains("safesearch") || label.contains("safe search")) {
                    if (n.isCheckable) return n
                    // লেবেলের কাছাকাছি (সর্বোচ্চ ৩ স্তর ওপরে) কোনো টগল আছে কিনা
                    var parent: AccessibilityNodeInfo? = n.parent
                    var level = 0
                    while (parent != null && level < 3) {
                        findCheckable(parent)?.let { return it }
                        parent = parent.parent
                        level++
                    }
                }
                for (i in 0 until n.childCount) n.getChild(i)?.let { queue.addLast(it) }
            } catch (_: Exception) {}
        }
        return null
    }

    private fun findCheckable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isCheckable) return node
        for (i in 0 until node.childCount) {
            val c = node.getChild(i) ?: continue
            findCheckable(c)?.let { return it }
        }
        return null
    }
}
