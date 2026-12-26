/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityNodeInfo

object LinkScanner {

    @Volatile var isActive = false
    private var lastCheckTime = 0L
    @Volatile private var lastBlockedText = ""

    private val urlRegex = Regex(
        """(https?://[^\s]+|www\.[^\s]+|[a-zA-Z0-9.-]+\.(?:com|net|org|io|bd|xyz|info|tv|xxx|tube|cam|co|in|me|live|stream|desi|app|site|online)[^\s]*)""",
        RegexOption.IGNORE_CASE
    )

    fun scan(service: AccessibilityService, pkg: String): Boolean {
        if (isActive) return false
        if (pkg.contains("mrzn.blocker") || pkg.contains("systemui")) return false
        if (SearchManager.isNoScanPackage(pkg)) return false
        if (AppCategoryHelper.isGame(service, pkg)) return false
        if (GamblingAppManager.isGamblingApp(service, pkg)) return false

        val now = System.currentTimeMillis()
        if (now - lastCheckTime < 1500L) return false
        lastCheckTime = now

        val roots = mutableListOf<AccessibilityNodeInfo>()
        try { service.rootInActiveWindow?.let { roots.add(it) } } catch (_: Exception) {}
        try {
            service.windows?.forEach { w ->
                try {
                    val r = w.root ?: return@forEach
                    val wp = r.packageName?.toString() ?: ""
                    if ((wp == pkg || wp == "android") && !roots.contains(r)) {
                        roots.add(r)
                    }
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}

        for (root in roots) {
            val page = try { PageTextAnalyzer.collect(root) } catch (_: Exception) { null } ?: continue
            val buttons = page.clickable

            // If any clickable text, title, URL, or page description contains a safe word, do not block clickable text/URLs
            val pageHasSafeWord = PageTextAnalyzer.hasSafeWord(service, page.title) ||
                PageTextAnalyzer.hasSafeWord(service, page.url) ||
                PageTextAnalyzer.hasSafeWord(service, page.description) ||
                buttons.any { PageTextAnalyzer.hasSafeWord(service, it) }

            for (text in buttons) {
                if (PageTextAnalyzer.hasSafeWord(service, text)) continue
                val matches = urlRegex.findAll(text)
                for (match in matches) {
                    val url = match.value.trim().trimEnd(',', '.', ')', '(', ';')
                    if (url.length < 8 || url == lastBlockedText) continue
                    if (DomainHelper.isTrustedUrl(service, url)) continue
                    if (PageTextAnalyzer.hasSafeWord(service, url)) continue
                    if (pageHasSafeWord && !SmartBrainManager.isBlacklisted(service, url)) continue
                    if (checkUrl(service, url, pkg)) return true
                }
            }

            if (pageHasSafeWord) continue
            if (isNotificationsHeaderVisible(service, root)) continue

            for (text in buttons) {
                if (PageTextAnalyzer.hasSafeWord(service, text)) continue
                val v = PageTextAnalyzer.matchButton(service, text) ?: continue
                if (v.reason == lastBlockedText) continue
                lastBlockedText = v.reason
                return triggerBlock(
                    service,
                    v.reason,
                    pkg,
                    method = "PageTextAnalyzer.matchButton(kind=${v.kind})",
                    inputText = text
                )
            }
        }
        return false
    }

    private fun isNotificationsHeaderVisible(service: AccessibilityService, root: AccessibilityNodeInfo): Boolean {
        val screenH = service.resources.displayMetrics.heightPixels.coerceAtLeast(800)
        val rect = android.graphics.Rect()
        val queue = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        queue.addLast(root to 0)
        var scanned = 0
        while (queue.isNotEmpty() && scanned < 180) {
            val (node, depth) = queue.removeFirst()
            scanned++
            try {
                if (!node.isVisibleToUser && depth > 0) continue
                node.getBoundsInScreen(rect)
                if (rect.top <= screenH * 0.26f) {
                    val txt = node.text?.toString()?.trim()?.lowercase(java.util.Locale.ROOT) ?: ""
                    val desc = node.contentDescription?.toString()?.trim()?.lowercase(java.util.Locale.ROOT) ?: ""
                    if (txt == "notifications" || desc == "notifications" ||
                        txt == "নোটিফিকেশন" || desc == "নোটিফিকেশন" ||
                        txt == "mark all as read" || txt == "earlier notifications"
                    ) {
                        return true
                    }
                }
                if (depth < 10) {
                    for (i in 0 until node.childCount) {
                        node.getChild(i)?.let { queue.addLast(it to (depth + 1)) }
                    }
                }
            } catch (_: Exception) {}
        }
        return false
    }

    fun resetAll() {
        isActive = false
        lastBlockedText = ""
        lastCheckTime = 0L
        AppLog.d("LINK_SCANNER", "resetAll called")
    }

    private fun checkUrl(service: AccessibilityService, url: String, pkg: String): Boolean {
        if (DomainHelper.isTrustedUrl(service, url)) return false
        if (PageTextAnalyzer.hasSafeWord(service, url)) return false

        if (SmartBrainManager.isBlacklisted(service, url)) {
            lastBlockedText = url
            return triggerBlock(
                service,
                url,
                pkg,
                url,
                false,
                method = "SmartBrainManager.isBlacklisted",
                inputText = url
            )
        }

        val ublDetail = try { UrlBlocklist.matchDetailed(url) } catch (_: Exception) { null }
        val ublMatch = if (
            ublDetail != null &&
            !ublDetail.isHardBlock &&
            PageTextAnalyzer.hasSafeWord(service, url)
        ) null else ublDetail?.label
        if (ublMatch != null && ublDetail != null) {
            lastBlockedText = url
            val scoreStr = String.format(java.util.Locale.US, "%.2f", ublDetail.score)
            return triggerBlock(
                service,
                ublMatch,
                pkg,
                url,
                method = "UrlBlocklist(rule=${ublDetail.ruleId} cat=${ublDetail.category} hard=${ublDetail.isHardBlock} score=$scoreStr)",
                inputText = url
            )
        }

        val res = try { LinkClassifier.scoreUrl(url) } catch (_: Exception) { null }
        if (res != null && res.score >= LinkClassifier.threshold()) {
            lastBlockedText = url
            val scoreStr = String.format(java.util.Locale.US, "%.2f", res.score)
            return triggerBlock(
                service,
                url,
                pkg,
                url,
                method = "LinkClassifier(score=$scoreStr reason=${res.reason} kw=${res.keyword})",
                inputText = url
            )
        }
        return false
    }

    private fun triggerBlock(
        service: AccessibilityService,
        keyword: String,
        pkg: String,
        url: String? = null,
        record: Boolean = true,
        method: String = "",
        inputText: String = ""
    ): Boolean {
        if (isActive) return false
        isActive = true
        val cleanInput = inputText.ifBlank { url ?: "" }.ifBlank { keyword }.replace('\n', ' ').take(120)
        AppLog.d(
            "BLOCK_TRACE",
            "src=LinkScanner kind=LINK how=${method.ifBlank { "LINK" }} matched=$keyword input=$cleanInput pkg=$pkg"
        )
        return try {
            if (record && !url.isNullOrEmpty()) {
                try { SmartBrainManager.recordBlock(service, url) } catch (_: Exception) {}
            }
            val i = Intent(service, SearchBlockActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TASK or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
                putExtra("keyword", keyword)
                putExtra("pkg", pkg)
                putExtra("kind", "LINK")
            }
            LockedPageActivity.launchFullscreen(service, i)
            true
        } catch (_: Exception) {
            isActive = false
            false
        }
    }
}
