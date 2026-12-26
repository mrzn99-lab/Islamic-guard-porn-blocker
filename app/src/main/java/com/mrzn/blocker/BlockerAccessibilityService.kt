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
import android.content.pm.ApplicationInfo
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class BlockerAccessibilityService : AccessibilityService() {

    private var lastHarmfulBlockTime = 0L
    private var lastGuardCheck = 0L
    private var lastTimerEventCheck = 0L
    private var lastContentScanAt = 0L
    private val appLabelCache = ConcurrentHashMap<String, String>()
    private val systemAppCache = ConcurrentHashMap<String, Boolean>()

    companion object {
        @Volatile var isRunning = false
        @Volatile var isBlocking = false
        @Volatile var isSearchBlockActive = false
        @Volatile var instance: BlockerAccessibilityService? = null
        @Volatile var lastWindowPkg: String = ""
        @Volatile var lastWindowClass: String = ""
        @Volatile var lastWindowTitle: String = ""
        @Volatile var serviceConnectedAt: Long = 0L

        fun ensureLockGuardActive() {
            instance?.kickLockGuard()
        }

        fun isCriticalSettingsOrSystemPkg(ctx: Context, pkg: String): Boolean {
            if (pkg.isBlank()) return true
            val low = pkg.lowercase(Locale.ROOT)
            return low == ctx.packageName.lowercase(Locale.ROOT) ||
                low == "android" ||
                low == "com.android.systemui" ||
                low == "com.android.settings" ||
                low == "com.google.android.settings" ||
                low == "com.samsung.android.settings" ||
                low.startsWith("com.android.settings.") ||
                low.contains("wirelesssettings") ||
                low.contains("packageinstaller") ||
                low.contains("permissioncontroller") ||
                low.contains("safecenter") ||
                low.contains("oplus.battery") ||
                low.contains("oplus.appdetail") ||
                low.contains("securitypermission") ||
                low.contains("inputmethod") ||
                low.contains("keyboard") ||
                low.contains("gboard")
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val appCheckHandler = Handler(Looper.getMainLooper())

    private fun isScreenInteractive(): Boolean {
        return try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm == null || pm.isInteractive
        } catch (_: Exception) {
            true
        }
    }

    private val lockGuardRunnable: Runnable = object : Runnable {
        override fun run() {
            try {
                if (LockedPageActivity.hasActiveFullLock()) {
                    LockedPageActivity.enforceLockGuard(this@BlockerAccessibilityService)
                    handler.postDelayed(this, 60L)
                }
            } catch (_: Throwable) {}
        }
    }

    fun kickLockGuard() {
        try {
            handler.removeCallbacks(lockGuardRunnable)
            if (LockedPageActivity.hasActiveFullLock()) {
                handler.post(lockGuardRunnable)
            }
        } catch (_: Throwable) {}
    }

    private fun resolveActiveAppPkg(): String {
        try {
            val rootPkg = rootInActiveWindow?.packageName?.toString()
            if (!rootPkg.isNullOrBlank() &&
                rootPkg != packageName &&
                !ForegroundApp.isOverlayChrome(rootPkg)
            ) {
                return rootPkg
            }
        } catch (_: Exception) {}
        val fg = ForegroundApp.get(this)
        if (fg.isNotBlank() && fg != "unknown") return fg
        val recent = ForegroundApp.recentReported(12_000L)
        return if (recent.isNotBlank()) recent else "unknown"
    }

    private fun collectVisiblePackages(): LinkedHashSet<String> {
        val visiblePkgs = LinkedHashSet<String>()
        val activeFg = resolveActiveAppPkg()
        if (activeFg.isNotEmpty() && activeFg != "unknown") visiblePkgs.add(activeFg)

        val fgStats = try { ForegroundApp.get(this) } catch (_: Exception) { "" }
        if (fgStats.isNotEmpty() && fgStats != "unknown") visiblePkgs.add(fgStats)

        try {
            windows?.forEach { w ->
                val wp = w.root?.packageName?.toString()
                if (!wp.isNullOrBlank()) visiblePkgs.add(wp)
            }
        } catch (_: Exception) {}
        return visiblePkgs
    }

    private val appCheckRunnable = object : Runnable {
        override fun run() {
            try {
                if (isScreenInteractive()) {
                    // Enforce active Access Blocked countdown lock against Home/Recents swipe-outs
                    if (LockedPageActivity.hasActiveFullLock()) {
                        if (LockedPageActivity.enforceLockGuard(this@BlockerAccessibilityService)) {
                            appCheckHandler.postDelayed(this, 600L)
                            return
                        }
                    }

                    val activeFg = resolveActiveAppPkg()
                    if (isCriticalSettingsOrSystemPkg(this@BlockerAccessibilityService, activeFg)) {
                        appCheckHandler.postDelayed(this, 600L)
                        return
                    }
                    val visiblePkgs = collectVisiblePackages()

                    for (pkg in visiblePkgs) {
                        if (isCriticalSettingsOrSystemPkg(this@BlockerAccessibilityService, pkg)) continue

                        // 1. Gambling & Harmful app check runs BEFORE Game Category bypass
                        val now = System.currentTimeMillis()
                        if (now - lastHarmfulBlockTime > 2000L) {
                            if (!GamblingBlockActivity.isShowing &&
                                GamblingAppManager.isGamblingApp(this@BlockerAccessibilityService, pkg)
                            ) {
                                launchGamblingBlock(pkg)
                                break
                            }
                            if (!HarmfulAppBlockActivity.isShowing && isHarmfulApp(pkg)) {
                                launchHarmfulBlock(pkg)
                                break
                            }
                        }

                        if (pkg == activeFg) {
                            AppTimerManager.recordTick(this@BlockerAccessibilityService, pkg, 600L)
                        }

                        val timerExceeded = AppTimerManager.isTimeExceeded(this@BlockerAccessibilityService, pkg, activeFg)
                        val blockedApp = BlockedAppsManager.isEnabled(this@BlockerAccessibilityService) &&
                            BlockedAppsManager.isBlocked(this@BlockerAccessibilityService, pkg)

                        val alreadyShowingSame = WhitelistBlockActivity.isShowing &&
                            WhitelistBlockActivity.activeBlockedPkg == pkg
                        if ((blockedApp || timerExceeded) && !alreadyShowingSame) {
                            launchWhitelistBlock(pkg, blockedApp, timerExceeded)
                            break
                        }
                    }
                }
            } catch (_: Throwable) {}
            appCheckHandler.postDelayed(this, 600L)
        }
    }

    private val detectLoop = object : Runnable {
        override fun run() {
            try {
                if (isScreenInteractive() && !LockedPageActivity.hasActiveFullLock()) {
                    VideoRegionDetector.detectFromService(this@BlockerAccessibilityService)
                    val active = resolveActiveAppPkg()
                    if (!isCriticalSettingsOrSystemPkg(this@BlockerAccessibilityService, active) &&
                        !SearchManager.isNoScanPackage(active)
                    ) {
                        ReelsBlocker.checkFromLoop(this@BlockerAccessibilityService, active)
                    }
                }
            } catch (_: Throwable) {}
            handler.postDelayed(this, 550L)
        }
    }

    private val periodicSearchLoop = object : Runnable {
        override fun run() {
            try {
                if (isScreenInteractive() && !LockedPageActivity.hasActiveFullLock()) {
                    val active = resolveActiveAppPkg()
                    if (BrowserManager.isBrowser(active)) {
                        SearchManager.periodicUrlCheck(this@BlockerAccessibilityService)
                    }
                }
            } catch (_: Throwable) {}
            handler.postDelayed(this, 3_000L)
        }
    }

    // Gentle heartbeat for Android 10-12 (API 29-32) so OEM memory managers don't silently drop binding
    private val keepAliveLoop = object : Runnable {
        override fun run() {
            try {
                WatchdogService.recordHeartbeat(this@BlockerAccessibilityService)
                ProtectionGuard.ensureServiceRunning(this@BlockerAccessibilityService)
            } catch (_: Throwable) {}
            handler.postDelayed(this, 120_000L)
        }
    }

    override fun onServiceConnected() {
        try {
            super.onServiceConnected()
            serviceConnectedAt = System.currentTimeMillis()
            isRunning = true
            instance = this
            try { WordStore.init(this) } catch (_: Throwable) {}
            try { GamblingAppManager.init(this) } catch (_: Throwable) {}
            try { SearchFilterManager.init(this) } catch (_: Throwable) {}
            try { SmartBrainManager.purgeTrusted(this) } catch (_: Throwable) {}
            try { SharedNsfwModel.prewarmAsync(this) } catch (_: Throwable) {}
            try { startService(Intent(this, WidgetUpdateService::class.java)) } catch (_: Throwable) {}
            try { Orchestrator.start(this, this) } catch (_: Throwable) {}
            try { UltraFastVideoScanner.start(this) } catch (_: Throwable) {}
            try { BrowserFilterEnforcer.onServiceConnected(this) } catch (_: Throwable) {}
            try { ProtectionGuard.ensureServiceRunning(this) } catch (_: Throwable) {}
            try { PermissionWatchdog.scheduleAlarm(this) } catch (_: Throwable) {}
            try { com.mrzn.blocker.report.ReportScheduler.ensureScheduledAndCatchUp(this) } catch (_: Throwable) {}

            handler.removeCallbacks(detectLoop)
            handler.removeCallbacks(periodicSearchLoop)
            handler.removeCallbacks(lockGuardRunnable)
            handler.removeCallbacks(keepAliveLoop)
            handler.post(detectLoop)
            handler.postDelayed(periodicSearchLoop, 3_000L)
            handler.postDelayed(keepAliveLoop, 120_000L)

            appCheckHandler.removeCallbacks(appCheckRunnable)
            appCheckHandler.post(appCheckRunnable)
        } catch (t: Throwable) {
            AppLog.e("SVC", "onServiceConnected error: ${t.message}")
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        try {
            if (!isScreenInteractive()) return

            // 0. If Access Blocked / Nsfw countdown is locked, snap back immediately even if SystemUI/Launcher briefly appears
            if (LockedPageActivity.hasActiveFullLock()) {
                if (LockedPageActivity.enforceLockGuard(this)) return
            }

            val pkg = event.packageName?.toString() ?: return

            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                val cls = event.className?.toString() ?: ""
                val titleText = (event.text?.joinToString(" ") ?: "").lowercase(Locale.ROOT)
                if (!ForegroundApp.isOverlayChrome(pkg) &&
                    !pkg.contains("inputmethod", true) &&
                    !pkg.contains("keyboard", true)
                ) {
                    lastWindowPkg = pkg
                    lastWindowClass = cls
                    lastWindowTitle = titleText
                }
                try { PermissionFlow.onWindow(this, pkg, event.text?.joinToString(" ") ?: "") } catch (_: Throwable) {}
            }

            if (pkg == packageName) return
            if (pkg == "com.android.systemui") return

            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                ForegroundApp.report(pkg)
            }

            val isWindowEvent = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED

            // 1. Gambling / harmful app block runs BEFORE Game Category bypass
            if (isWindowEvent) {
                val now = System.currentTimeMillis()
                if (now - lastHarmfulBlockTime > 2000L) {
                    if (!GamblingBlockActivity.isShowing && GamblingAppManager.isGamblingApp(this, pkg)) {
                        launchGamblingBlock(pkg)
                        return
                    }
                    if (!HarmfulAppBlockActivity.isShowing && isHarmfulApp(pkg)) {
                        launchHarmfulBlock(pkg)
                        return
                    }
                }
            }

            // 2. Protection / Uninstall / Accessibility / Device Admin Guard (Back press only — no block page)
            if (isProtectionScreen(pkg)) {
                val t = System.currentTimeMillis()
                if (t - lastGuardCheck > 140L) {
                    lastGuardCheck = t
                    if (guardBypass(pkg)) return
                }
            }

            // 3. Blocked app & per-app daily timer enforcement runs on ALL apps & games except Settings/System UI
            val activeNow = resolveActiveAppPkg()
            if (!isCriticalSettingsOrSystemPkg(this, pkg) && !isCriticalSettingsOrSystemPkg(this, activeNow)) {
                val nowTimer = System.currentTimeMillis()
                val isGame = AppCategoryHelper.isGame(this, pkg)
                if (isWindowEvent || isGame || (nowTimer - lastTimerEventCheck > 500L)) {
                    lastTimerEventCheck = nowTimer
                    val timerExceeded = AppTimerManager.isTimeExceeded(this, pkg, activeNow)
                    val blockedApp = BlockedAppsManager.isEnabled(this) && BlockedAppsManager.isBlocked(this, pkg)
                    val alreadyShowingSame = WhitelistBlockActivity.isShowing &&
                        WhitelistBlockActivity.activeBlockedPkg == pkg
                    if ((blockedApp || timerExceeded) && !alreadyShowingSame) {
                        launchWhitelistBlock(pkg, blockedApp, timerExceeded)
                        return
                    }
                }
            }

            // Game category apps & Settings bypass Search Block, URL/Link/SafeSearch, Reels, and NSFW scans
            if (AppCategoryHelper.isGame(this, pkg)) return
            if (isCriticalSettingsOrSystemPkg(this, pkg) || SearchManager.isNoScanPackage(pkg)) return

            if (isWindowEvent) {
                try { Orchestrator.onWindowSignal(pkg, true) } catch (_: Throwable) {}
            }

            // Debounce high-frequency content/scroll events to prevent ANR -> Accessibility OS auto-off
            val isNoisyEvent = event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
                event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED
            if (isNoisyEvent) {
                val now = System.currentTimeMillis()
                if (now - lastContentScanAt < 160L) return
                lastContentScanAt = now
            }

            // 4. Browser filter + Reels / Shorts blocker
            BrowserFilterEnforcer.onEvent(this, pkg)
            if (ReelsBlocker.checkAndBlock(this, pkg, event.eventType)) return

            // 5. Background Search, URL Rewrite (SafeSearch), & Web Content Check
            val isBrowser = BrowserManager.isBrowser(pkg)
            if (isBrowser) SearchManager.resetStateIfBrowser(pkg)

            if (!isProtectionScreen(pkg) && !isSearchBlockActive) {
                if (SafeSearchBlocker.scan(this, pkg)) return
                if (isBrowser && SmartWebBlocker.scan(this, pkg)) return
                if (LinkScanner.scan(this, pkg)) return
                if (SearchManager.check(this, event, pkg)) return
            }
        } catch (t: Throwable) {
            AppLog.e("SVC", "Event error: ${t.message}")
        }
    }

    private fun launchGamblingBlock(pkg: String) {
        lastHarmfulBlockTime = System.currentTimeMillis()
        AppLog.d("BLOCK_APP", "Blocked gambling app: $pkg")
        try { StatsTracker.recordCategory(this, "GAMBLING", pkg) } catch (_: Exception) {}
        try {
            val intent = Intent(this, GamblingBlockActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TASK or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
                putExtra("pkg", pkg)
            }
            LockedPageActivity.launchFullscreen(this, intent)
        } catch (e: Exception) {
            AppLog.e("BLOCK_APP", "Failed gambling block: ${e.message}")
        }
    }

    private fun launchHarmfulBlock(pkg: String) {
        lastHarmfulBlockTime = System.currentTimeMillis()
        AppLog.d("BLOCK_APP", "Blocked harmful app: $pkg")
        try { StatsTracker.recordCategory(this, "HARMFUL_APP", pkg) } catch (_: Exception) {}
        try {
            val intent = Intent(this, HarmfulAppBlockActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TASK or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
                putExtra("pkg", pkg)
            }
            LockedPageActivity.launchFullscreen(this, intent)
        } catch (e: Exception) {
            AppLog.e("BLOCK_APP", "Failed harmful block: ${e.message}")
        }
    }

    private fun launchWhitelistBlock(pkg: String, blockedApp: Boolean, timerExceeded: Boolean) {
        try {
            val cat = if (timerExceeded && !blockedApp) "TIMER" else "APP_BLOCK"
            try { StatsTracker.recordCategory(this, cat, pkg) } catch (_: Exception) {}
            val intent = Intent(this, WhitelistBlockActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
                putExtra("pkg", pkg)
                putExtra("timer_exceeded", timerExceeded && !blockedApp)
                putExtra("used_min", AppTimerManager.getUsedMinutesToday(this@BlockerAccessibilityService, pkg))
                putExtra("limit_min", AppTimerManager.getEffectiveLimitMinutes(this@BlockerAccessibilityService, pkg))
            }
            LockedPageActivity.launchFullscreen(this, intent)
            AppLog.d("APP_BLOCK", "Launched WhitelistBlockActivity for $pkg (blocked=$blockedApp timer=$timerExceeded)")
        } catch (_: Exception) {}
    }

    private fun isSystemComponent(pkg: String): Boolean {
        systemAppCache[pkg]?.let { return it }
        val isSys = try {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
        } catch (_: Exception) {
            false
        }
        systemAppCache[pkg] = isSys
        return isSys
    }

    private fun getAppLabelLower(pkg: String): String {
        appLabelCache[pkg]?.let { return it }
        val label = try {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString().trim().lowercase(Locale.ROOT)
        } catch (_: Exception) {
            ""
        }
        appLabelCache[pkg] = label
        return label
    }

    private fun isHarmfulApp(pkg: String): Boolean {
        if (pkg.isBlank() || pkg == packageName) return false
        if (BrowserManager.isBrowser(pkg) || isProtectionScreen(pkg) || isSystemComponent(pkg)) return false

        val skip = WordStore.list(this, "skip_pkg_list")
        if (skip.any { pkg.equals(it, ignoreCase = true) || pkg.startsWith("$it.", ignoreCase = true) }) {
            return false
        }

        val lowerPkg = pkg.lowercase(Locale.ROOT)
        val labelLower = getAppLabelLower(pkg)
        if (labelLower.isNotEmpty() && PageTextAnalyzer.hasSafeWord(this, labelLower)) {
            return false
        }

        val pkgTokens = lowerPkg.split('.', '_', '-', ' ').filter { it.isNotEmpty() }
        val labelTokens = labelLower.split('.', '_', '-', ' ').filter { it.isNotEmpty() }
        val harmfulWords = (WordStore.list(this, "block_words") + WordStore.list(this, "harmful_app_words")).distinct()

        for (w in harmfulWords) {
            if (w.length < 3 || w.contains(' ')) continue
            if (w.length >= 4) {
                if (lowerPkg.contains(w)) return true
                if (labelLower.isNotEmpty() && labelLower.contains(w)) return true
            } else {
                // 3-char keywords (e.g. "xxx", "sex", "18+", "cam"): match exact segment/word token
                if (pkgTokens.any { it == w } || labelTokens.any { it == w }) return true
            }
        }
        return false
    }

    private fun isProtectionScreen(pkg: String): Boolean {
        val lower = pkg.lowercase(Locale.ROOT)
        if (lower.contains("permissioncontroller")) return false
        if (ForegroundApp.isOverlayChrome(pkg)) return false
        return lower == "android" ||
            lower == "com.android.settings" ||
            lower == "com.google.android.settings" ||
            lower.contains("packageinstaller") ||
            lower.contains("accessibility") ||
            lower.contains("wirelesssettings") ||
            lower.contains("security") ||
            lower.contains("safecenter") ||
            lower.contains("oplus") ||
            lower.contains("coloros") ||
            lower.contains("miui") ||
            lower.contains("samsung") ||
            lower.contains("vivo") ||
            lower.contains("iqoo") ||
            lower.contains("launcher") ||
            lower == "com.android.vending"
    }

    private fun isGuardInspectableWindow(pkg: String): Boolean {
        val lower = pkg.lowercase(Locale.ROOT)
        if (lower.isBlank() || lower == packageName || lower == "com.android.systemui") return false
        if (ForegroundApp.isOverlayChrome(pkg)) return false
        if (lower.contains("inputmethod") || lower.contains("keyboard") || lower.contains("gboard")) return false
        return isProtectionScreen(pkg)
    }

    private val HARMLESS_SETTINGS_SUBPAGES = listOf(
        "wi-fi", "wifi", "wlan", "connections", "connection & sharing", "network & internet",
        "network", "internet", "mobile network", "sim card", "bluetooth", "hotspot",
        "tethering", "airplane", "vpn", "private dns", "display", "brightness",
        "adaptive brightness", "auto brightness", "eye comfort", "dark mode", "wallpaper",
        "screen timeout", "refresh rate", "battery", "battery usage", "power saving",
        "power consumption", "charging", "sound", "vibration", "ringtone", "volume",
        "storage", "ram", "memory", "location", "accounts", "users", "date & time",
        "languages", "keyboard", "about device", "about phone", "software update",
        "system update", "developer options", "notifications", "mobile data", "data usage",
        "open by default", "default apps", "privacy", "safety", "search settings",
        "ওয়াই-ফাই", "কানেকশন", "নেটওয়ার্ক", "ব্লুটুথ", "ডিসপ্লে", "উজ্জ্বলতা",
        "ব্রাইটনেস", "ব্যাটারি", "সাউন্ড", "স্টোরেজ", "লোকেশন", "নোটিফিকেশন", "ডেটা"
    )

    private val MULTI_APP_LIST_HEADERS = listOf(
        "permission manager", "app permissions", "all permissions", "additional permissions",
        "special app access", "downloaded apps", "downloaded services",
        "installed services", "installed apps",
        "device admin apps", "device administrators", "admin apps",
        "পারমিশন ম্যানেজার", "অ্যাপ পারমিশন"
    )

    /**
     * Strictly allowlisted tamper guard:
     * Blocks:
     *  1) Uninstall / Force-Stop / Turn-off Accessibility confirmation dialogs (including OEM dialogs)
     *  2) Device Admin deactivation screen for Islamic Guard
     *  3) Islamic Guard's own App Info page (Uninstall / Force stop / Clear data)
     *  4) Islamic Guard's Accessibility service toggle page & single-app protected permission revoke pages
     * Never uses stale titles or background launcher windows, and never blocks Wi-Fi, Connection,
     * Brightness, Battery, Display, Permissions lists, Notifications, or general Settings screens.
     */
    private fun guardBypass(pkg: String): Boolean {
        if (!ModeManager.hasUninstallProtection(this)) return false

        val activeRoot = try { rootInActiveWindow } catch (_: Exception) { null }
        val activePkg = activeRoot?.packageName?.toString() ?: pkg

        val roots = ArrayList<AccessibilityNodeInfo>()
        if (activeRoot != null && isGuardInspectableWindow(activePkg)) {
            roots.add(activeRoot)
        }
        try {
            windows?.forEach { w ->
                try {
                    val r = w.root ?: return@forEach
                    val wp = r.packageName?.toString() ?: ""
                    // Never evaluate a background Launcher window while navigating Settings
                    val isBgLauncher = wp.contains("launcher", true) && !activePkg.contains("launcher", true)
                    if (!isBgLauncher && isGuardInspectableWindow(wp) && !roots.contains(r)) {
                        roots.add(r)
                    }
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
        if (roots.isEmpty()) return false

        val screenH = resources.displayMetrics.heightPixels.coerceAtLeast(1200)
        val adminActive = PermissionHelper.isAdminActive(this)
        val a11yActive = PermissionHelper.isAccessibilityOn(this)
        val withinEnableGrace = (System.currentTimeMillis() - serviceConnectedAt) < 3500L

        for (root in roots) {
            val winPkg = root.packageName?.toString() ?: pkg
            if (winPkg.contains("wirelesssettings", true) || winPkg.contains("oplus.battery", true)) {
                continue
            }

            val scan = scanGuardScreen(root, screenH)
            val isAdminClassHint = lastWindowPkg == winPkg && isAdminWindowClass(lastWindowClass)
            if (!scan.hasOurLabel && !isAdminClassHint) {
                continue
            }

            val sameClassWindow = lastWindowPkg == winPkg
            val isRealDialog = scan.hasDialogChrome ||
                scan.hasCancelButton ||
                scan.hasExplicitStopOrUninstallTitle ||
                winPkg.contains("packageinstaller", true) ||
                (sameClassWindow && (lastWindowClass.contains("Dialog", true) || lastWindowClass.contains("Alert", true)))

            // 1. Check confirmation dialogs FIRST (must never be skipped by background switches or subpages)
            val isUninstallOrStopDialog = scan.hasOurLabel &&
                scan.hasDialogDangerText &&
                scan.hasConfirmOkButton &&
                (isRealDialog || (winPkg.contains("launcher", true) && scan.hasAppInfoDangerButton))

            if (isUninstallOrStopDialog) {
                AppLog.d("GUARD", "Pressed BACK on confirm dialog in $winPkg")
                try { performGlobalAction(GLOBAL_ACTION_BACK) } catch (_: Exception) {}
                handler.postDelayed({
                    try {
                        val cur = ForegroundApp.get(this@BlockerAccessibilityService)
                        if (isProtectionScreen(cur)) {
                            performGlobalAction(GLOBAL_ACTION_BACK)
                        }
                    } catch (_: Exception) {}
                }, 140L)
                return true
            }

            // 2. Device Admin deactivation screen (checked BEFORE subpage filter so OEM wrappers cannot bypass it)
            val isAdminWindowHint = sameClassWindow && isAdminWindowClass(lastWindowClass)
            val isDeviceAdminDeactivate = adminActive &&
                (scan.hasOurLabelInTitleHeader || scan.hasOurLabel || isAdminWindowHint) &&
                (scan.hasExplicitAdminDeactivateButton ||
                    (scan.hasAdminCue && (scan.hasAdminDeactivateButton || scan.hasDialogDangerText)) ||
                    (isAdminWindowHint && (scan.hasAdminDeactivateButton || scan.hasDialogDangerText || scan.hasConfirmOkButton)))

            if (isDeviceAdminDeactivate) {
                AppLog.d("GUARD", "Pressed BACK on Device Admin deactivate screen in $winPkg (cls=$lastWindowClass)")
                try { performGlobalAction(GLOBAL_ACTION_BACK) } catch (_: Exception) {}
                handler.postDelayed({
                    try {
                        val cur = ForegroundApp.get(this@BlockerAccessibilityService)
                        if (isProtectionScreen(cur)) {
                            performGlobalAction(GLOBAL_ACTION_BACK)
                        }
                    } catch (_: Exception) {}
                }, 140L)
                handler.postDelayed({
                    try {
                        val cur = ForegroundApp.get(this@BlockerAccessibilityService)
                        if (isProtectionScreen(cur)) {
                            performGlobalAction(GLOBAL_ACTION_HOME)
                        }
                    } catch (_: Exception) {}
                }, 360L)
                return true
            }

            if (scan.isSettingsSubpage || scan.isMultiAppListHeader || scan.checkedSwitchCount >= 4) {
                continue
            }

            // 3. Islamic Guard's own App Info page (Uninstall / Force stop / Clear data)
            val isAppInfoTamper = (scan.hasOurLabelInTitleHeader || scan.hasOurLabel) &&
                scan.hasAppInfoDangerButton

            // 4. Islamic Guard's own Accessibility Service toggle page (allows checked Switch + Shortcut switch)
            val isA11yTogglePage = a11yActive &&
                !withinEnableGrace &&
                scan.hasOurLabelInTitleHeader &&
                scan.checkedSwitch &&
                scan.checkedSwitchCount in 1..3 &&
                scan.hasA11yCue

            // 5. Single-app critical permission revoke page (Usage access / Overlay / All files access)
            val isSinglePermRevokePage = !withinEnableGrace &&
                !PermissionFlow.active &&
                !ProtectionOffActivity.allowSettingsAccess &&
                scan.hasOurLabelInTitleHeader &&
                scan.checkedSwitch &&
                scan.checkedSwitchCount in 1..2 &&
                scan.hasSinglePermCue

            if (!isAppInfoTamper && !isA11yTogglePage && !isSinglePermRevokePage) {
                continue
            }

            AppLog.d(
                "GUARD",
                "Pressed BACK in $winPkg (appInfo=$isAppInfoTamper a11y=$isA11yTogglePage perm=$isSinglePermRevokePage)"
            )
            try { performGlobalAction(GLOBAL_ACTION_BACK) } catch (_: Exception) {}
            return true
        }
        return false
    }

    private fun isAdminWindowClass(cls: String): Boolean {
        if (cls.isBlank()) return false
        val c = cls.lowercase(Locale.ROOT)
        return c.contains("deviceadmin") ||
            c.contains("devicemanager") ||
            c.contains("administrator") ||
            c.contains("adminadd") ||
            c.contains("policymanager") ||
            (c.contains("admin") && (c.contains("settings") || c.contains("dialog") || c.contains("app")))
    }

    private class GuardScan(
        var hasOurLabel: Boolean = false,
        var hasOurLabelInTitleHeader: Boolean = false,
        var isMultiAppListHeader: Boolean = false,
        var isSettingsSubpage: Boolean = false,
        var hasDialogChrome: Boolean = false,
        var hasCancelButton: Boolean = false,
        var hasExplicitStopOrUninstallTitle: Boolean = false,
        var hasAppInfoDangerButton: Boolean = false,
        var hasAdminDeactivateButton: Boolean = false,
        var hasExplicitAdminDeactivateButton: Boolean = false,
        var hasAdminCue: Boolean = false,
        var hasDialogDangerText: Boolean = false,
        var hasConfirmOkButton: Boolean = false,
        var hasA11yCue: Boolean = false,
        var hasSinglePermCue: Boolean = false,
        var checkedSwitch: Boolean = false,
        var checkedSwitchCount: Int = 0
    )

    private val APP_INFO_DANGER_VERBS = listOf(
        "uninstall", "force stop", "force-stop", "clear data", "clear storage",
        "আনইনস্টল", "জোর করে বন্ধ", "Uninstall", "卸载", "强行停止", "अनइंस्टॉल"
    )

    private val EXPLICIT_ADMIN_DEACTIVATE_VERBS = listOf(
        "deactivate", "deactivate this", "deactivate this device admin",
        "remove admin", "remove active", "remove device admin", "disable admin",
        "ডিঅ্যাক্টিভেট", "অ্যাডমিন সরান", "নিষ্ক্রিয়",
        "निष्क्रिय", "停用", "取消激活"
    )

    private val ADMIN_DEACTIVATE_VERBS = EXPLICIT_ADMIN_DEACTIVATE_VERBS + listOf(
        "remove", "disable", "revoke", "turn off", "stop", "বন্ধ করুন", "हटाएं", "बंद करें"
    )

    private val A11Y_CUE_WORDS = listOf(
        "accessibility", "use islamic guard", "use service", "shortcut",
        "installed service", "downloaded", "stop islamic guard", "turn off islamic guard",
        "monitors content", "অ্যাক্সেসিবিলিটি", "ব্যবহার করুন", "শর্টকাট", "সার্ভিস"
    )

    private val SINGLE_PERM_CUE_WORDS = listOf(
        "usage access", "allow usage tracking", "permit usage access",
        "display over other apps", "appear on top", "draw over other apps",
        "allow display over other apps", "all files access", "allow access to manage all files",
        "notification access",
        "ব্যবহারের অ্যাক্সেস", "অন্য অ্যাপের উপরে", "সব ফাইল অ্যাক্সেস"
    )

    private fun matchesGuardVerb(buttonText: String, verb: String): Boolean {
        val v = verb.lowercase(Locale.ROOT)
        if (buttonText == v) return true
        if (v.contains(' ') || v.any { it.code >= 128 }) return buttonText.contains(v)
        return PageTextAnalyzer.hasWord(buttonText, v)
    }

    private fun matchesHeaderToken(headerText: String, token: String): Boolean {
        if (headerText == token) return true
        if (token.contains(' ') || token.any { it.code >= 128 }) return headerText.contains(token)
        return PageTextAnalyzer.hasWord(headerText, token)
    }

    private fun scanGuardScreen(root: AccessibilityNodeInfo, screenH: Int): GuardScan {
        val res = GuardScan()
        val labels = WordStore.list(this, "guard_app_labels")
        if (labels.isEmpty()) return res

        val rect = Rect()
        val stack = ArrayDeque<Pair<AccessibilityNodeInfo, Boolean>>()
        stack.addLast(Pair(root, false))
        var n = 0
        while (stack.isNotEmpty() && n < 1000) {
            val (node, inClickable) = stack.removeLast()
            n++
            try {
                if (!node.isVisibleToUser && node !== root) continue
                val cls = node.className?.toString()?.lowercase(Locale.ROOT) ?: ""
                val isSearchField = node.isEditable || cls.contains("edittext")
                val viewId = node.viewIdResourceName?.lowercase(Locale.ROOT) ?: ""
                if (viewId.contains("alerttitle") ||
                    viewId.contains("parentpanel") ||
                    viewId.contains("buttonpanel") ||
                    viewId.contains("coui_dialog") ||
                    viewId.contains("custompanel") ||
                    viewId.contains("action_button")
                ) {
                    res.hasDialogChrome = true
                }

                val clickable = inClickable || node.isClickable || node.isLongClickable
                val raw = (node.text?.toString() ?: "").ifBlank { node.contentDescription?.toString() ?: "" }
                val label = raw.trim().lowercase(Locale.ROOT)
                node.getBoundsInScreen(rect)
                val inTitleHeader = rect.top in 0..(screenH * 0.42f).toInt() &&
                    rect.bottom <= (screenH * 0.46f).toInt()

                if (label.isNotEmpty() && !isSearchField) {
                    val matchesOurLabel = labels.any { l ->
                        label == l || (label.length <= 140 && label.contains(l))
                    }
                    if (matchesOurLabel) {
                        res.hasOurLabel = true
                        if (inTitleHeader && label.length <= 64) {
                            res.hasOurLabelInTitleHeader = true
                        }
                        if (label.contains("turn off ") ||
                            label.contains("stop ") ||
                            label.contains("uninstall ") ||
                            label.contains("deactivate ") ||
                            label.contains("আনইনস্টল") ||
                            label.contains("বন্ধ করবেন")
                        ) {
                            res.hasExplicitStopOrUninstallTitle = true
                        }
                    } else if (rect.top in 0..(screenH * 0.30f).toInt() && label.length <= 80) {
                        if (label == "accessibility" || label == "অ্যাক্সেসিবিলিটি" ||
                            MULTI_APP_LIST_HEADERS.any { matchesHeaderToken(label, it) }
                        ) {
                            res.isMultiAppListHeader = true
                        }
                        if (HARMLESS_SETTINGS_SUBPAGES.any { matchesHeaderToken(label, it) }) {
                            res.isSettingsSubpage = true
                        }
                    }

                    if (A11Y_CUE_WORDS.any { label.contains(it) }) {
                        res.hasA11yCue = true
                    }
                    if (SINGLE_PERM_CUE_WORDS.any { label.contains(it) }) {
                        res.hasSinglePermCue = true
                    }
                    if (label.contains("device admin") ||
                        label.contains("device administrator") ||
                        label.contains("administrator") ||
                        label.contains("device management") ||
                        label.contains("admin app") ||
                        label.contains("ডিভাইস অ্যাডমিন") ||
                        label.contains("অ্যাডমিনিস্ট্রেটর") ||
                        label.contains("ডিভাইস ম্যানেজমেন্ট") ||
                        label.contains("डिवाइस एडमिन") ||
                        label.contains("设备管理器")
                    ) {
                        res.hasAdminCue = true
                    }

                    if (label.length <= 240 && (
                        label.contains("uninstall") ||
                            label.contains("force stop") ||
                            label.contains("force-stop") ||
                            label.contains("deactivate") ||
                            label.contains("remove active") ||
                            label.contains("remove device admin") ||
                            label.contains("misbehave") ||
                            label.contains("turn off") ||
                            label.contains("stop islamic guard") ||
                            label.contains("will stop") ||
                            label.contains("delete app data") ||
                            label.contains("clear all data") ||
                            label.contains("please don't turn off") ||
                            label.contains("আনইনস্টল") ||
                            label.contains("জোর করে বন্ধ") ||
                            label.contains("ডিঅ্যাক্টিভেট") ||
                            label.contains("নিষ্ক্রিয়") ||
                            label.contains("বন্ধ করবেন")
                        )
                    ) {
                        res.hasDialogDangerText = true
                    }

                    if (clickable && label.length <= 64) {
                        if (!res.hasAppInfoDangerButton &&
                            APP_INFO_DANGER_VERBS.any { matchesGuardVerb(label, it) }
                        ) {
                            res.hasAppInfoDangerButton = true
                        }
                        if (!res.hasExplicitAdminDeactivateButton &&
                            EXPLICIT_ADMIN_DEACTIVATE_VERBS.any { matchesGuardVerb(label, it) }
                        ) {
                            res.hasExplicitAdminDeactivateButton = true
                            res.hasAdminDeactivateButton = true
                        }
                        if (!res.hasAdminDeactivateButton &&
                            ADMIN_DEACTIVATE_VERBS.any { matchesGuardVerb(label, it) }
                        ) {
                            res.hasAdminDeactivateButton = true
                        }
                        if (!res.hasCancelButton &&
                            (label == "cancel" || label == "বাতিল" || label == "না" || label == "no")
                        ) {
                            res.hasCancelButton = true
                        }
                        if (!res.hasConfirmOkButton &&
                            (label == "ok" || label == "yes" || label == "stop" ||
                                label == "turn off" || label == "uninstall" || label == "force stop" ||
                                label == "deactivate" || label.contains("deactivate this device admin") ||
                                label == "remove" || label == "disable" ||
                                label == "clear" || label == "delete" ||
                                label == "ঠিক আছে" || label == "হ্যাঁ" || label == "আনইনস্টল" ||
                                label == "ডিঅ্যাক্টিভেট" || label == "বন্ধ করুন" || label == "নিষ্ক্রিয়")
                        ) {
                            res.hasConfirmOkButton = true
                        }
                    }
                }
                if (node.isCheckable && node.isChecked) {
                    res.checkedSwitch = true
                    res.checkedSwitchCount++
                }
                for (i in node.childCount - 1 downTo 0) node.getChild(i)?.let { stack.addLast(Pair(it, clickable)) }
            } catch (_: Exception) {}
        }
        return res
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (LockedPageActivity.hasActiveFullLock()) {
            return true
        }
        return super.onKeyEvent(event)
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        scheduleRecoveryIfNeeded("unbind")
        return super.onUnbind(intent)
    }

    private fun scheduleRecoveryIfNeeded(reason: String) {
        try {
            if (!ProtectionGuard.isEasyMode(this) && !ProtectionOffActivity.isDismissed(this)) {
                AppLog.w("SVC", "Accessibility $reason — scheduling watchdog recovery")
                PermissionWatchdog.scheduleAlarm(this)
                PermissionWatchdog.scheduleFastCheckAlarm(this)
                ProtectionGuard.ensureServiceRunning(this)
            }
        } catch (_: Throwable) {}
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        isRunning = false
        try { LockedPageActivity.clearGlobalLock() } catch (_: Throwable) {}
        try { TouchShield.hideAll() } catch (_: Throwable) {}
        handler.removeCallbacks(detectLoop)
        handler.removeCallbacks(periodicSearchLoop)
        handler.removeCallbacks(lockGuardRunnable)
        handler.removeCallbacks(keepAliveLoop)
        appCheckHandler.removeCallbacks(appCheckRunnable)
        try { Orchestrator.stop() } catch (_: Throwable) {}
        scheduleRecoveryIfNeeded("destroy")
    }
}
