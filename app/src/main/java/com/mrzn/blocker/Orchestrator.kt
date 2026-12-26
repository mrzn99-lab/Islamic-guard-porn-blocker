/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import kotlin.math.abs

object Orchestrator {

    private val scanThread = HandlerThread("mrzn-scan").apply { start() }
    private val handler = Handler(scanThread.looper)
    private var ctx: Context? = null
    @Volatile private var service: AccessibilityService? = null
    @Volatile private var running = false

    private const val SCAN_INTERVAL_MS = 9_000L
    private const val GATE_POLL_MS = SCAN_INTERVAL_MS
    private const val IDLE_VIDEO_POLL_MS = SCAN_INTERVAL_MS
    private const val IDLE_DEEP_POLL_MS = SCAN_INTERVAL_MS
    private const val BURST_FAST_MS = SCAN_INTERVAL_MS
    private const val BURST_WARM_MS = SCAN_INTERVAL_MS
    private const val FAST_CONFIRM_MS = SCAN_INTERVAL_MS
    private const val SUSPECT_RETRY_MS = SCAN_INTERVAL_MS
    private const val BURST_WINDOW_MS = 18_000L

    private const val MOTION_THRESHOLD = 3
    private const val SCENE_CUT_THRESHOLD = 22
    private const val MOTION_START_TICKS = 2
    private const val MOTION_END_TICKS = 3

    private const val COARSE_SUSPECT_TRIGGER = 0.65f

    private var lastScoreLog = 0L
    private const val ALERT_EXTEND_MS = 5 * 60_000L
    private const val ALERT_MAX_MS = 20 * 60_000L
    private const val BLUR_HOLD_MS = 5_000L
    private const val BLUR_ESCALATION_WINDOW_MS = 10 * 60_000L
    private const val BLUR_ESCALATION_COUNT = 3

    // Grid dimensions for fast zero-allocation motion box tracking
    private const val GRID_COLS = 6
    private const val GRID_ROWS = 12
    private const val GRID_CELL = 16
    private val gridW = GRID_COLS * GRID_CELL
    private val gridH = GRID_ROWS * GRID_CELL
    private var lastMotionPixels: IntArray? = null
    private var motionPixelsBuf: IntArray? = null

    private var lastThumb: Bitmap? = null
    private var sessionActive = false
    private var sessionStartTime = 0L
    private var burstUntil = 0L
    private var lastWakeAt = 0L
    private var lastScanPkg = ""
    private var motionTicks = 0
    private var idleTicks = 0
    private var scanGen = 0

    private var posCount = 0
    private var strongHits = 0
    private var posMaxScore = 0f
    private var posMaxProbs: FloatArray? = null
    private var firstPosTime = 0L
    private var posPkg = ""

    private var lastNearTime = 0L
    private var lastNearScore = 0f
    @Volatile private var alertUntil = 0L
    @Volatile private var lastBlockedPkg = ""
    @Volatile private var lastBlockTime = 0L
    private val blurTimestamps = ArrayDeque<Long>()
    private var lastSafeLogTime = 0L

    private fun isScreenActive(c: Context): Boolean {
        return try {
            val pm = c.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm != null && !pm.isInteractive) return false
            val km = c.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            km == null || !km.isKeyguardLocked
        } catch (_: Exception) {
            true
        }
    }

    private fun isSettingsOrSystemPkg(pkg: String): Boolean {
        if (pkg.isBlank()) return false
        val low = pkg.lowercase(java.util.Locale.ROOT)
        return low == "com.android.settings" ||
            low == "com.google.android.settings" ||
            low.contains("settings") ||
            low.contains("permissioncontroller") ||
            low.contains("packageinstaller") ||
            low.contains("oplus.battery") ||
            low.contains("safecenter") ||
            low.contains("wirelesssettings")
    }

    private fun hasFocusedSystemOrSettingsWindow(c: Context, svc: AccessibilityService): Boolean {
        try {
            val rp = svc.rootInActiveWindow?.packageName?.toString() ?: ""
            if (rp.isNotBlank() && (rp == "com.android.systemui" || isSettingsOrSystemPkg(rp) || shouldSkipPackage(c, rp))) {
                return true
            }
        } catch (_: Exception) {}
        try {
            svc.windows?.forEach { w ->
                if (!w.isFocused) return@forEach
                val wp = w.root?.packageName?.toString() ?: ""
                if (wp.isNotBlank() && (wp == "com.android.systemui" || isSettingsOrSystemPkg(wp) || shouldSkipPackage(c, wp))) {
                    return true
                }
            }
        } catch (_: Exception) {}
        return false
    }

    private fun resolveForeground(c: Context, svc: AccessibilityService): String {
        val rootPkg = try {
            svc.rootInActiveWindow?.packageName?.toString()
        } catch (_: Exception) {
            null
        }
        if (!rootPkg.isNullOrBlank() && !ForegroundApp.isOverlayChrome(rootPkg) && shouldSkipPackage(c, rootPkg)) {
            return rootPkg
        }
        val fg = ForegroundApp.get(c)
        if (fg.isNotBlank() && fg != "unknown" && !ForegroundApp.isOverlayChrome(fg)) return fg
        val recent = ForegroundApp.recentReported(20_000L)
        if (recent.isNotBlank() && !ForegroundApp.isOverlayChrome(recent)) return recent
        return if (!rootPkg.isNullOrBlank() && !ForegroundApp.isOverlayChrome(rootPkg)) rootPkg else "unknown"
    }

    private val scanLoop = object : Runnable {
        override fun run() {
            if (!running) return
            val myGen = scanGen
            try {
                val c = ctx
                val svc = service
                if (c == null || svc == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                    scheduleNext(myGen, GATE_POLL_MS * 3)
                    return
                }
                if (!isScreenActive(c)) {
                    endSession()
                    scheduleNext(myGen, IDLE_DEEP_POLL_MS)
                    return
                }
                val clf = SharedNsfwModel.get(c)
                if (clf == null) {
                    scheduleNext(myGen, 2_000L)
                    return
                }
                if (AudioGate.isInCall(c)) {
                    endSession()
                    scheduleNext(myGen, GATE_POLL_MS * 2)
                    return
                }

                val fg = resolveForeground(c, svc)
                if (shouldSkipPackage(c, fg) || hasFocusedSystemOrSettingsWindow(c, svc)) {
                    endSession()
                    scheduleNext(myGen, IDLE_DEEP_POLL_MS)
                    return
                }

                val now = System.currentTimeMillis()
                val hasVideoUi = VideoRegionDetector.currentBounds != null || VideoRegionDetector.isVideoPlayingFullscreen
                val isBrowser = BrowserManager.isBrowser(fg) && BrowserManager.isEnabled(c)
                val gateOpen = AudioGate.isOpen(c) || hasVideoUi || isBrowser || (now < burstUntil)

                if (!gateOpen) {
                    endSession()
                    scheduleNext(myGen, GATE_POLL_MS)
                    return
                }

                val doCapture = {
                    if (!running || myGen != scanGen) {
                        Unit
                    } else {
                        ScreenCapturer.requestCapture(svc) { frame ->
                            handler.post {
                                if (!running || myGen != scanGen) {
                                    try { frame?.recycle() } catch (_: Exception) {}
                                    return@post
                                }
                                val nextDelay: Long = if (frame != null) {
                                    try {
                                        processFrame(c, fg, frame, clf)
                                    } catch (_: Throwable) {
                                        BURST_WARM_MS
                                    } finally {
                                        try { frame.recycle() } catch (_: Exception) {}
                                    }
                                } else {
                                    // Respect OS screenshot interval cleanly when rate-limited (errorCode == 3)
                                    val base = if (now < burstUntil || sessionActive) BURST_FAST_MS else GATE_POLL_MS
                                    if (ScreenCapturer.lastFailureCode == AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT) {
                                        ScreenCapturer.recommendedWaitMs(base)
                                    } else {
                                        base
                                    }
                                }
                                scheduleNext(myGen, nextDelay)
                            }
                        }
                    }
                }

                // Hide any previous region blur and let SurfaceFlinger clear it before the next screenshot
                if (RegionBlurOverlay.isShowing) {
                    RegionBlurOverlay.hideAndRun {
                        handler.post { doCapture() }
                    }
                } else {
                    doCapture()
                }
            } catch (_: Throwable) {
                scheduleNext(myGen, GATE_POLL_MS)
            }
        }
    }

    private fun scheduleNext(gen: Int, delayMs: Long) {
        if (!running || gen != scanGen) return
        handler.removeCallbacks(scanLoop)
        handler.postDelayed(scanLoop, delayMs.coerceAtLeast(350L))
    }

    fun start(context: Context, service: AccessibilityService) {
        val app = context.applicationContext
        ctx = app
        this.service = service
        running = true
        try { WordStore.init(app) } catch (_: Exception) {}

        handler.removeCallbacksAndMessages(null)
        scanGen++

        SharedNsfwModel.prewarmAsync(app)
        handler.postDelayed(scanLoop, 1_500L)
        AppLog.d("ORCH", "started (shared TFLite + safe capture rate)")
    }

    /** Wakes the scanner immediately when a video player opens or playback starts. */
    fun wakeForVideoStart(reason: String = "") {
        if (!running) return
        val now = System.currentTimeMillis()
        if (now - lastWakeAt < SCAN_INTERVAL_MS) return
        lastWakeAt = now

        val c = ctx ?: return
        val svc = service ?: return
        if (!isScreenActive(c) || AudioGate.isInCall(c)) return
        val fg = resolveForeground(c, svc)
        if (shouldSkipPackage(c, fg) || hasFocusedSystemOrSettingsWindow(c, svc)) return

        handler.post {
            if (!running) return@post
            burstUntil = maxOf(burstUntil, System.currentTimeMillis() + BURST_WINDOW_MS)
            scanGen++
            handler.removeCallbacks(scanLoop)
            val elapsed = System.currentTimeMillis() - ScreenCapturer.lastAttemptAt
            val intervalWait = (SCAN_INTERVAL_MS - elapsed).coerceAtLeast(0L)
            val wait = maxOf(ScreenCapturer.recommendedWaitMs(0L), intervalWait)
            if (wait > 120L) handler.postDelayed(scanLoop, wait) else handler.post(scanLoop)
        }
    }

    /** Called on window/activity transitions so newly opened browsers/video apps enter burst scan mode. */
    fun onWindowSignal(pkg: String, isWindowChange: Boolean) {
        if (!running || !isWindowChange || pkg.isBlank()) return
        val c = ctx ?: return
        if (shouldSkipPackage(c, pkg)) return
        if (pkg != lastScanPkg || BrowserManager.isBrowser(pkg)) {
            wakeForVideoStart("window:$pkg")
        }
    }

    fun onConfigChanged() {
        handler.post {
            resetPending()
            lastNearScore = 0f
            lastNearTime = 0L
            alertUntil = 0L
            blurTimestamps.clear()
            RegionBlurOverlay.hide()
        }
    }

    fun stop() {
        running = false
        handler.removeCallbacksAndMessages(null)
        scanGen++
        service = null
        sessionActive = false
        sessionStartTime = 0L
        burstUntil = 0L
        resetPending()
        RegionBlurOverlay.hide()
        handler.post {
            try { lastThumb?.recycle() } catch (_: Exception) {}
            lastThumb = null
            lastMotionPixels = null
            motionPixelsBuf = null
            blurTimestamps.clear()
        }
    }

    private fun inAlertWindow(now: Long) = now < alertUntil

    private fun scanInterval(now: Long): Long = SCAN_INTERVAL_MS

    private fun resetPending() {
        posCount = 0
        strongHits = 0
        posMaxScore = 0f
        posMaxProbs = null
        firstPosTime = 0L
        posPkg = ""
    }

    private fun endSession() {
        sessionActive = false
        sessionStartTime = 0L
        motionTicks = 0
        idleTicks = 0
        resetPending()
        if (RegionBlurOverlay.isShowing) RegionBlurOverlay.hide()
        try { lastThumb?.recycle() } catch (_: Exception) {}
        lastThumb = null
        lastMotionPixels = null
    }

    private fun shouldSkipPackage(c: Context, pkg: String): Boolean {
        if (pkg.isBlank() || pkg == "unknown" || pkg == c.packageName || pkg == "com.android.systemui") return true
        if (ForegroundApp.isOverlayChrome(pkg)) return true
        if (pkg.contains("camera", ignoreCase = true)) return true
        if (pkg.contains("settings", ignoreCase = true) ||
            pkg.contains("permissioncontroller", ignoreCase = true) ||
            pkg.contains("packageinstaller", ignoreCase = true) ||
            pkg.contains("oplus.battery", ignoreCase = true)
        ) return true
        if (AppCategoryHelper.isGame(c, pkg)) return true
        val skipList = WordStore.list(c, "skip_pkg_list")
        return skipList.any { pkg.equals(it, ignoreCase = true) || pkg.startsWith("$it.", ignoreCase = true) }
    }

    private fun processFrame(c: Context, fg: String, frame: Bitmap, clf: NsfwClassifier): Long {
        val now = System.currentTimeMillis()
        val motionBox = detectMotionBox(frame)
        val motion = measureChange(frame)

        // Reset into high-speed burst scanning on app switches or major video/scene cuts
        if (fg != lastScanPkg) {
            lastScanPkg = fg
            burstUntil = now + BURST_WINDOW_MS
            resetPending()
        } else if (motion >= SCENE_CUT_THRESHOLD) {
            burstUntil = maxOf(burstUntil, now + BURST_WINDOW_MS)
        }

        val rawBounds = VideoRegionDetector.currentBounds
        val mappedBounds = if (rawBounds != null) ScreenCapturer.mapDisplayRectToBitmap(rawBounds, frame) else null
        val fullscreen = VideoRegionDetector.isVideoPlayingFullscreen
        val isBrowser = BrowserManager.isBrowser(fg) && BrowserManager.isEnabled(c)

        val strongVideo = mappedBounds != null || fullscreen || isBrowser
        val hasMotion = motion >= MOTION_THRESHOLD
        val inBurst = now < burstUntil
        val videoSignal = strongVideo || hasMotion || inBurst

        if (!videoSignal) {
            motionTicks = 0
            idleTicks++
            if (sessionActive && idleTicks >= MOTION_END_TICKS) endSession()
            return if (idleTicks < 6) IDLE_VIDEO_POLL_MS else IDLE_DEEP_POLL_MS
        }

        idleTicks = 0
        motionTicks++
        if (!sessionActive) {
            if (inBurst || strongVideo || motionTicks >= MOTION_START_TICKS) {
                sessionActive = true
                sessionStartTime = now
                resetPending()
            } else {
                return BURST_FAST_MS
            }
        }

        val sessionMs = now - sessionStartTime
        val cfg = NsfwConfig.get(c)
        val requiredConfidence = cfg.minConfidence

        // Prioritize explicit player bounds; otherwise inspect full screen with context check
        val primaryRegion = mappedBounds

        val ctxEval = try {
            clf.scoreWithContext(frame, primaryRegion, cfg.strictFullFrame)
        } catch (_: Exception) {
            return scanInterval(now)
        }
        var bestScore = ctxEval.score
        var bestProbs = ctxEval.probs
        var bestExplicit = if (bestProbs != null) NsfwDecision.explicit(bestProbs) else bestScore
        var bestRegion: Rect? = clf.bestRegion?.let { Rect(it) }
        val primaryExplicit = bestExplicit
        val primaryBenign = if (bestProbs != null && bestProbs.size == 5) bestProbs[0] + bestProbs[2] else (1f - bestExplicit)
        var evalRegion = primaryRegion

        // Only inspect tight motion/focus crops during ACTUAL video playback or real motion when region isn't tiny
        val bestSexy = if (bestProbs != null && bestProbs.size == 5) bestProbs[4] else 0f
        val allowSubCrop = !ctxEval.suppressedByContext && (mappedBounds != null || fullscreen || hasMotion)
        if (allowSubCrop &&
            bestExplicit < requiredConfidence &&
            (bestExplicit >= 0.72f || (bestExplicit + 0.30f * bestSexy) >= 0.78f)
        ) {
            if (motionBox != null && motionBox != primaryRegion && minOf(motionBox.width(), motionBox.height()) >= 200) {
                val (mScore, mProbs) = try { clf.scoreWithProbs(frame, motionBox, sessionMs) } catch (_: Exception) { 0f to null }
                val mExp = if (mProbs != null) NsfwDecision.explicit(mProbs) else mScore
                if (mExp > bestExplicit) {
                    bestScore = mScore
                    bestProbs = mProbs
                    bestExplicit = mExp
                    evalRegion = motionBox
                    bestRegion = clf.bestRegion?.let { Rect(it) } ?: Rect(motionBox)
                }
            }
            if (bestExplicit < requiredConfidence && mappedBounds != null && minOf(mappedBounds.width(), mappedBounds.height()) >= 220) {
                val focusTarget = mappedBounds
                val (fScore, fProbs) = try { clf.scoreFocusedWithProbs(frame, focusTarget) } catch (_: Exception) { 0f to null }
                val fExp = if (fProbs != null) NsfwDecision.explicit(fProbs) else fScore
                if (fExp > bestExplicit) {
                    bestScore = fScore
                    bestProbs = fProbs
                    bestExplicit = fExp
                    evalRegion = focusTarget
                    bestRegion = clf.bestRegion?.let { Rect(it) } ?: Rect(focusTarget)
                }
            }
        }

        val subCropContradicted = evalRegion != primaryRegion &&
            mappedBounds == null &&
            primaryBenign >= 0.65f &&
            primaryExplicit < 0.25f

        val stats = if (!subCropContradicted && bestExplicit >= 0.40f) {
            measureFrameStats(frame, evalRegion)
        } else {
            SkinDetector.Stats(0f, 0f, 1f)
        }

        val agreeBands = if (evalRegion == primaryRegion) ctxEval.agreeingBands else 0
        val totalBands = if (evalRegion == primaryRegion) ctxEval.totalBands else 0
        val level = if (subCropContradicted) {
            NsfwDecision.NONE
        } else {
            NsfwDecision.level(cfg, bestProbs, stats, agreeBands, totalBands)
        }

        if (bestExplicit >= 0.45f) {
            val diag = "pkg=%s lvl=%d ex=%.1f%% skin=%.0f%% red=%.0f%% det=%.3f bands=%d/%d sup=%s %s".format(
                fg, level, bestExplicit * 100f,
                stats.skinRatio * 100f, stats.oversaturatedColorRatio * 100f,
                stats.detailScore, ctxEval.agreeingBands, ctxEval.totalBands,
                ctxEval.suppressedByContext, clf.lastDebug()
            )
            NsfwConfig.recordLastDiag(diag)
            if (now - lastScoreLog > 1_000L) {
                lastScoreLog = now
                AppLog.d("SCORE", diag)
            }
        }

        try {
            if (now - lastSafeLogTime > 60_000L && level == NsfwDecision.NONE) {
                lastSafeLogTime = now
                LogStore.add(
                    BlockEvent(
                        time = now,
                        score = bestExplicit,
                        reasons = "SAFE_SCAN",
                        thumbnail = null,
                        packageName = fg
                    )
                )
            }
        } catch (_: Exception) {}

        if (posCount > 0 && (posPkg != fg || now - firstPosTime > cfg.windowMs)) resetPending()

        if (level == NsfwDecision.NONE) {
            if (bestExplicit >= 0.85f && stats.detailScore >= minOf(cfg.minDetail, 0.005f) && stats.oversaturatedColorRatio < cfg.maxRedRatio) {
                lastNearTime = now
                lastNearScore = bestExplicit
                return FAST_CONFIRM_MS
            }
            if (allowSubCrop && bestExplicit >= 0.72f) {
                lastNearTime = now
                return SUSPECT_RETRY_MS
            }
            return if (posCount > 0) FAST_CONFIRM_MS else scanInterval(now)
        }

        // First-scan protection: blur ONLY the suspicious region for 3.5s (no block page).
        // If 3 blurs happen within 10 minutes, escalate to the existing full Content Block Page.
        val blurTarget = bestRegion ?: evalRegion ?: Rect(0, 0, frame.width, frame.height)
        return handleBlurOrBlock(c, fg, bestExplicit, bestProbs, frame, blurTarget, now)
    }

    private fun measureFrameStats(frame: Bitmap, region: Rect?): SkinDetector.Stats {
        return try {
            if (region != null && region.width() >= 90 && region.height() >= 90) {
                val l = region.left.coerceIn(0, frame.width - 1)
                val t = region.top.coerceIn(0, frame.height - 1)
                val w = minOf(region.width(), frame.width - l)
                val h = minOf(region.height(), frame.height - t)
                if (w >= 48 && h >= 48) {
                    val cr = Bitmap.createBitmap(frame, l, t, w, h)
                    val s = SkinDetector.analyze(cr)
                    if (cr !== frame && !cr.isRecycled) try { cr.recycle() } catch (_: Exception) {}
                    return s
                }
            }
            SkinDetector.analyze(frame)
        } catch (_: Exception) {
            SkinDetector.Stats(1f, 0f, 1f)
        }
    }

    /** Lightweight 6x12 grid motion bounding-box detector with zero recycled-bitmap leaks. */
    private fun detectMotionBox(frame: Bitmap): Rect? {
        if (frame.isRecycled || frame.width < 64 || frame.height < 64) return null
        val small = try {
            Bitmap.createScaledBitmap(frame, gridW, gridH, false)
        } catch (_: Exception) {
            return null
        }
        val curr = motionPixelsBuf?.takeIf { it.size == gridW * gridH }
            ?: IntArray(gridW * gridH).also { motionPixelsBuf = it }
        try {
            small.getPixels(curr, 0, gridW, 0, 0, gridW, gridH)
        } finally {
            if (small !== frame && !small.isRecycled) try { small.recycle() } catch (_: Exception) {}
        }

        val prev = lastMotionPixels
        lastMotionPixels = curr.copyOf()
        if (prev == null) return null

        var minCol = GRID_COLS
        var maxCol = -1
        var minRow = GRID_ROWS
        var maxRow = -1
        var activeCells = 0

        for (r in 0 until GRID_ROWS) {
            for (c in 0 until GRID_COLS) {
                var diff = 0L
                val y0 = r * GRID_CELL
                val x0 = c * GRID_CELL
                for (y in y0 until y0 + GRID_CELL) {
                    val rowOff = y * gridW
                    for (x in x0 until x0 + GRID_CELL) {
                        val a = curr[rowOff + x]
                        val b = prev[rowOff + x]
                        diff += abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)).toLong()
                        diff += abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)).toLong()
                        diff += abs((a and 0xFF) - (b and 0xFF)).toLong()
                    }
                }
                if (diff > 3_200L) {
                    activeCells++
                    if (c < minCol) minCol = c
                    if (c > maxCol) maxCol = c
                    if (r < minRow) minRow = r
                    if (r > maxRow) maxRow = r
                }
            }
        }

        if (activeCells == 0 || maxCol < minCol || maxRow < minRow) return null
        val scaleX = frame.width.toFloat() / gridW
        val scaleY = frame.height.toFloat() / gridH
        var left = (minCol * GRID_CELL * scaleX).toInt()
        var top = (minRow * GRID_CELL * scaleY).toInt()
        var right = ((maxCol + 1) * GRID_CELL * scaleX).toInt()
        var bottom = ((maxRow + 1) * GRID_CELL * scaleY).toInt()

        val padW = ((right - left) * 0.14f).toInt()
        val padH = ((bottom - top) * 0.14f).toInt()
        left = (left - padW).coerceAtLeast(0)
        top = (top - padH).coerceAtLeast(0)
        right = (right + padW).coerceAtMost(frame.width)
        bottom = (bottom + padH).coerceAtMost(frame.height)

        val boxArea = (right - left).toLong() * (bottom - top)
        val totalArea = frame.width.toLong() * frame.height
        return if (boxArea >= (totalArea * 6L) / 100L && boxArea <= (totalArea * 85L) / 100L) {
            Rect(left, top, right, bottom)
        } else {
            null
        }
    }

    private fun handleBlurOrBlock(
        c: Context,
        fg: String,
        score: Float,
        probs: FloatArray?,
        frame: Bitmap,
        targetRegion: Rect,
        now: Long
    ): Long {
        val svc = service
        if (svc != null && (hasFocusedSystemOrSettingsWindow(c, svc) || shouldSkipPackage(c, resolveForeground(c, svc)))) {
            resetPending()
            RegionBlurOverlay.hide()
            return scanInterval(now)
        }

        // Keep only blur events inside the 10-minute rolling window
        while (blurTimestamps.isNotEmpty() && (now < blurTimestamps.first() || now - blurTimestamps.first() > BLUR_ESCALATION_WINDOW_MS)) {
            blurTimestamps.removeFirst()
        }
        blurTimestamps.addLast(now)
        val count = blurTimestamps.size

        if (count < BLUR_ESCALATION_COUNT) {
            val blurRect = clampRegion(targetRegion, frame.width, frame.height)
            RegionBlurOverlay.show(c, frame, blurRect, BLUR_HOLD_MS, count, BLUR_ESCALATION_COUNT)
            try {
                LogStore.add(
                    BlockEvent(
                        time = now,
                        score = score,
                        reasons = "BLURRED $count/$BLUR_ESCALATION_COUNT",
                        thumbnail = makeThumb(frame),
                        packageName = fg
                    )
                )
            } catch (_: Exception) {}
            resetPending()
            lastNearTime = now
            lastNearScore = score
            AppLog.d("ORCH", "BLUR $count/$BLUR_ESCALATION_COUNT score=%.2f pkg=%s rect=%s hold=%dms".format(score, fg, blurRect, BLUR_HOLD_MS))
            return BLUR_HOLD_MS
        }

        // 3rd blur within 10 minutes -> escalate to the existing full Content Block Page
        RegionBlurOverlay.hide()
        blurTimestamps.clear()
        doBlock(c, fg, score, probs, frame)
        resetPending()
        lastNearScore = 0f
        alertUntil = minOf(maxOf(alertUntil, now) + ALERT_EXTEND_MS, now + ALERT_MAX_MS)
        AppLog.d("ORCH", "BLOCK (escalated after $BLUR_ESCALATION_COUNT blurs/10m) score=%.2f pkg=%s".format(score, fg))
        return scanInterval(now)
    }

    private fun clampRegion(r: Rect, w: Int, h: Int): Rect {
        val l = r.left.coerceIn(0, (w - 1).coerceAtLeast(0))
        val t = r.top.coerceIn(0, (h - 1).coerceAtLeast(0))
        val ri = r.right.coerceIn(l + 1, w)
        val bo = r.bottom.coerceIn(t + 1, h)
        return Rect(l, t, ri, bo)
    }

    private fun doBlock(c: Context, fg: String, score: Float, probs: FloatArray?, frame: Bitmap) {
        val now = System.currentTimeMillis()
        val same = fg == lastBlockedPkg && (now - lastBlockTime) < 15_000L
        if (!same) {
            lastBlockedPkg = fg
            lastBlockTime = now
            try {
                LogStore.add(
                    BlockEvent(
                        time = now,
                        score = score,
                        reasons = "CONFIRMED",
                        thumbnail = makeThumb(frame),
                        packageName = fg
                    )
                )
            } catch (_: Exception) {}
            try { StatsTracker.recordCategory(c, "NSFW", fg) } catch (_: Exception) {}
            if (BrowserManager.isBrowser(fg)) {
                try {
                    val activeUrl = service?.let { UrlExtractor.extractCurrentUrl(it) }
                    if (!activeUrl.isNullOrBlank()) {
                        SmartBrainManager.recordBlock(c, activeUrl)
                    }
                } catch (_: Exception) {}
            }
        }
        try {
            BlockerActivity.setPendingPreview(makePreviewThumb(frame))
        } catch (_: Exception) {}
        try {
            val intent = Intent(c, BlockerActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
                putExtra("score", score)
                putExtra("pkg", fg)
                if (probs != null && probs.size == 5) {
                    // BlockerActivity expects [Porn, Sexy, Hentai, Drawings, Neutral]
                    putExtra("scores", floatArrayOf(probs[3], probs[4], probs[1], probs[0], probs[2]))
                }
            }
            LockedPageActivity.launchFullscreen(c, intent)
        } catch (_: Exception) {}
    }

    private fun makePreviewThumb(src: Bitmap): Bitmap {
        val w = 360
        val h = (src.height * w / src.width.toFloat()).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(src, w, h, true)
        return if (scaled === src) src.copy(Bitmap.Config.ARGB_8888, false) else scaled
    }

    private fun frameDiff(a: Bitmap, b: Bitmap): Int {
        val p1 = IntArray(1024)
        val p2 = IntArray(1024)
        a.getPixels(p1, 0, 32, 0, 0, 32, 32)
        b.getPixels(p2, 0, 32, 0, 0, 32, 32)

        var diff = 0L
        for (i in p1.indices) {
            val x = p1[i]
            val y = p2[i]
            diff += abs(((x shr 16) and 0xFF) - ((y shr 16) and 0xFF)).toLong()
            diff += abs(((x shr 8) and 0xFF) - ((y shr 8) and 0xFF)).toLong()
            diff += abs((x and 0xFF) - (y and 0xFF)).toLong()
        }
        return (diff / 3072L).toInt()
    }

    private fun measureChange(frame: Bitmap): Int {
        val thumb = Bitmap.createScaledBitmap(frame, 32, 32, false)
        val last = lastThumb
        lastThumb = thumb
        if (last == null) return 0

        val diff = frameDiff(thumb, last)
        try { last.recycle() } catch (_: Exception) {}
        return diff
    }

    private fun makeThumb(src: Bitmap): Bitmap {
        val w = 160
        val h = (src.height * w / src.width.toFloat()).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }
}
