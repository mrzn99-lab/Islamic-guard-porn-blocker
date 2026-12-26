/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.accessibility.AccessibilityWindowInfo
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

/**
 * Base class for all block screens.
 * While [isPageUnlocked] is false:
 *  - Intercepts hardware keys, OnBackPressedDispatcher, and API 33+ OnBackInvokedDispatcher
 *    so Gesture Navigation back swipes cannot dismiss the lock screen.
 *  - Registers an active global LockGuard invoked by BlockerAccessibilityService to snap back
 *    immediately if bottom Home/Recents gesture swipes temporarily leave the app.
 *  - Prevents PiP/multi-window launch at OS level without showing any floating cover page.
 */
abstract class LockedPageActivity : AppCompatActivity() {

    companion object {
        private const val WINDOWING_MODE_FULLSCREEN = 1

        private val recoveryHandler = Handler(Looper.getMainLooper())

        @Volatile private var activeLockClass: Class<out LockedPageActivity>? = null
        @Volatile private var activeLockIntent: Intent? = null
        @Volatile private var activeLockEdgesOnly = false
        @Volatile private var lastGuardSnapElapsed = 0L

        fun hasActiveFullLock(): Boolean = activeLockClass != null && !activeLockEdgesOnly

        fun clearGlobalLock() {
            activeLockClass = null
            activeLockIntent = null
            activeLockEdgesOnly = false
        }

        private fun fullScreenSize(ctx: Context): Pair<Int, Int> {
            return try {
                val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                if (Build.VERSION.SDK_INT >= 30) {
                    val b = wm.maximumWindowMetrics.bounds
                    b.width() to b.height()
                } else {
                    val dm = DisplayMetrics()
                    @Suppress("DEPRECATION")
                    wm.defaultDisplay.getRealMetrics(dm)
                    dm.widthPixels to dm.heightPixels
                }
            } catch (_: Exception) {
                val dm = ctx.resources.displayMetrics
                dm.widthPixels to dm.heightPixels
            }
        }

        private fun isFloatingBounds(ctx: Context, rect: Rect): Boolean {
            if (rect.width() <= 0 || rect.height() <= 0) return false
            val (fullW, fullH) = fullScreenSize(ctx)
            if (fullW <= 0 || fullH <= 0) return false
            // Account for portrait/landscape orientation when comparing dimensions
            val maxFull = maxOf(fullW, fullH)
            val minFull = minOf(fullW, fullH)
            val maxRect = maxOf(rect.width(), rect.height())
            val minRect = minOf(rect.width(), rect.height())
            return minRect < (minFull * 0.85f).toInt() || maxRect < (maxFull * 0.85f).toInt()
        }

        /**
         * Called by BlockerAccessibilityService on accessibility events and lock-guard ticks.
         * Uses the AccessibilityService's OS Background Activity Launch exemption to pull the
         * lock screen right back if bottom gesture navigation swipes to Home/Recents OR if
         * an OEM floating/flexible window (ColorOS, MIUI, OneUI) shrinks the lock activity.
         */
        fun enforceLockGuard(service: AccessibilityService): Boolean {
            val targetCls = activeLockClass ?: return false
            if (activeLockEdgesOnly) return false

            val now = SystemClock.elapsedRealtime()
            val curRootPkg = try {
                service.rootInActiveWindow?.packageName?.toString() ?: ""
            } catch (_: Exception) {
                ""
            }

            var ownWindowFloating = false
            var hasOwnWindowForeground = false
            try {
                val wins = service.windows
                if (wins != null) {
                    for (w in wins) {
                        if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
                        val pkg = w.root?.packageName?.toString() ?: continue
                        if (pkg == service.packageName) {
                            if (w.isFocused || curRootPkg == service.packageName) {
                                hasOwnWindowForeground = true
                                val r = Rect()
                                w.getBoundsInScreen(r)
                                if (isFloatingBounds(service, r)) {
                                    ownWindowFloating = true
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {}

            if ((curRootPkg == service.packageName || hasOwnWindowForeground) && !ownWindowFloating) {
                return false
            }

            val cooldown = if (ownWindowFloating) 1200L else 180L
            if (now - lastGuardSnapElapsed < cooldown) return true
            lastGuardSnapElapsed = now

            if (Build.VERSION.SDK_INT >= 31) {
                try {
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
                } catch (_: Exception) {}
            }

            val snapIntent = Intent(activeLockIntent ?: Intent(service, targetCls)).apply {
                setClass(service, targetCls)
                val baseFlags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                addFlags(
                    if (ownWindowFloating) {
                        baseFlags or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    } else {
                        baseFlags or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                )
            }

            if (ownWindowFloating) {
                // On ColorOS / Realme UI / Android 14-15 where setLaunchWindowingMode reflection is blocked,
                // collapsing the floating window via GLOBAL_ACTION_HOME before relaunch guarantees fullscreen!
                try {
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                } catch (_: Exception) {}
                recoveryHandler.postDelayed({
                    launchFullscreen(service, snapIntent)
                }, 120L)
            } else {
                try {
                    if (curRootPkg == "com.android.systemui" || curRootPkg.contains("launcher", true)) {
                        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                    }
                } catch (_: Exception) {}
                launchFullscreen(service, snapIntent)
            }
            return true
        }

        fun fullscreenBundle(): Bundle? {
            if (Build.VERSION.SDK_INT < 28) return null
            return try {
                val opts = ActivityOptions.makeBasic()
                val m = ActivityOptions::class.java.getMethod("setLaunchWindowingMode", Int::class.javaPrimitiveType)
                m.invoke(opts, WINDOWING_MODE_FULLSCREEN)
                opts.toBundle()
            } catch (_: Exception) {
                null
            }
        }

        fun launchFullscreen(ctx: Context, intent: Intent) {
            val bundle = fullscreenBundle()
            try {
                if (bundle != null) {
                    ctx.startActivity(intent, bundle)
                    return
                }
            } catch (_: Exception) {}
            try { ctx.startActivity(intent) } catch (_: Exception) {}
        }
    }

    protected open fun isPageUnlocked(): Boolean = false
    protected open fun edgesOnly(): Boolean = false
    protected open fun touchShieldMaxMs(): Long = 25_000L

    private val uiHandler = Handler(Looper.getMainLooper())
    private var leavingIntentionally = false
    private var recoveringFullscreen = false
    private var lastFullscreenRecoveryAt = 0L
    private var backInvokedCallback: OnBackInvokedCallback? = null

    private val shieldPoll = object : Runnable {
        override fun run() {
            if (isPageUnlocked() || isFinishing || isDestroyed) {
                releaseGlobalLock()
                TouchShield.hide(this@LockedPageActivity)
                TouchShield.hideEdges(this@LockedPageActivity)
                clearGestureExclusion()
            } else {
                registerGlobalLock()
                if (edgesOnly()) {
                    TouchShield.showEdges(this@LockedPageActivity, this@LockedPageActivity)
                    uiHandler.postDelayed(this, 200L)
                } else {
                    exitFloatingIfForcedByOs()
                    TouchShield.show(this@LockedPageActivity, this@LockedPageActivity, touchShieldMaxMs())
                    TouchShield.showEdges(this@LockedPageActivity, this@LockedPageActivity)
                    applyGestureExclusion()
                    hideSystemBars()
                    uiHandler.postDelayed(this, 60L)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enforceFullscreenWindowFlags()

        // Intercept AndroidX back dispatcher (handles 3-button back AND Android 10–15 edge swipe)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!isLocked()) {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        // Intercept API 33+ predictive back / gesture back dispatcher directly
        if (Build.VERSION.SDK_INT >= 33) {
            val cb = OnBackInvokedCallback {
                if (!isLocked()) {
                    runOnUiThread {
                        if (!isLocked()) {
                            onBackPressedDispatcher.onBackPressed()
                        }
                    }
                }
            }
            backInvokedCallback = cb
            try {
                onBackInvokedDispatcher.registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    cb
                )
            } catch (_: Exception) {}
        }
    }

    protected fun registerGlobalLock() {
        if (!edgesOnly() && isLocked() && !leavingIntentionally) {
            activeLockClass = this.javaClass
            activeLockIntent = Intent(intent ?: Intent(this, this.javaClass))
            activeLockEdgesOnly = false
            BlockerAccessibilityService.ensureLockGuardActive()
        }
    }

    protected fun releaseGlobalLock() {
        if (activeLockClass == this.javaClass) {
            clearGlobalLock()
        }
    }

    private fun relaunchToFront() {
        if (!isLocked() || leavingIntentionally) return
        val svc = BlockerAccessibilityService.instance
        val targetCtx: Context = svc ?: this
        try {
            val i = Intent(intent ?: Intent(this, this@LockedPageActivity.javaClass)).apply {
                setClass(targetCtx, this@LockedPageActivity.javaClass)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
            launchFullscreen(targetCtx, i)
        } catch (_: Exception) {}
    }

    protected fun startActivityAllowLeave(intent: Intent) {
        leavingIntentionally = true
        releaseGlobalLock()
        TouchShield.hide(this)
        TouchShield.hideEdges(this)
        clearGestureExclusion()
        startActivity(intent)
    }

    private fun enforceFullscreenWindowFlags() {
        try {
            @Suppress("DEPRECATION")
            window.clearFlags(WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN)
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_FULLSCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            )
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            if (Build.VERSION.SDK_INT >= 30) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                }
            } else if (Build.VERSION.SDK_INT >= 28) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        } catch (_: Exception) {}
    }

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        try {
            enforceFullscreenWindowFlags()
            if (Build.VERSION.SDK_INT >= 30) {
                window.insetsController?.let { ic ->
                    ic.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    ic.hide(WindowInsets.Type.systemBars())
                }
            }
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                )
        } catch (_: Exception) {}
    }

    private fun applyGestureExclusion() {
        if (Build.VERSION.SDK_INT < 29 || edgesOnly()) return
        try {
            val d = window?.decorView ?: return
            if (d.width > 0 && d.height > 0) {
                val edgeW = (48 * resources.displayMetrics.density).toInt().coerceAtMost(d.width / 3)
                val bottomH = (72 * resources.displayMetrics.density).toInt().coerceAtMost(d.height / 3)
                d.systemGestureExclusionRects = listOf(
                    Rect(0, 0, d.width, d.height),
                    Rect(0, 0, edgeW, d.height),
                    Rect(d.width - edgeW, 0, d.width, d.height),
                    Rect(0, d.height - bottomH, d.width, d.height)
                )
            }
        } catch (_: Exception) {}
    }

    private fun clearGestureExclusion() {
        if (Build.VERSION.SDK_INT < 29) return
        try {
            window?.decorView?.systemGestureExclusionRects = emptyList()
        } catch (_: Exception) {}
    }

    protected fun isLocked(): Boolean = !isPageUnlocked() && !isFinishing && !isDestroyed
    protected fun isRecoveringFullscreen(): Boolean = recoveringFullscreen

    private fun isWindowShrunkOrFloating(): Boolean {
        return try {
            val rect = if (Build.VERSION.SDK_INT >= 30) {
                windowManager.currentWindowMetrics.bounds
            } else {
                val d = window?.decorView ?: return false
                if (d.width <= 0 || d.height <= 0) return false
                val loc = IntArray(2)
                d.getLocationOnScreen(loc)
                Rect(loc[0], loc[1], loc[0] + d.width, loc[1] + d.height)
            }
            isFloatingBounds(this, rect)
        } catch (_: Exception) {
            false
        }
    }

    private fun exitFloatingIfForcedByOs() {
        if (!isLocked() || leavingIntentionally || recoveringFullscreen) return
        val inFloatingOsMode =
            (Build.VERSION.SDK_INT >= 24 && (isInMultiWindowMode || isInPictureInPictureMode)) ||
                isWindowShrunkOrFloating()
        if (!inFloatingOsMode) return

        val now = System.currentTimeMillis()
        if (now - lastFullscreenRecoveryAt < 1100L) return
        lastFullscreenRecoveryAt = now

        try {
            recoveringFullscreen = true
            TouchShield.hide(this)
            TouchShield.hideEdges(this)
            val svc = BlockerAccessibilityService.instance
            val cls = this@LockedPageActivity.javaClass
            val i = Intent(intent ?: Intent(svc ?: this, cls)).apply {
                setClass(svc ?: this@LockedPageActivity, cls)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TASK or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
            }
            if (svc != null) {
                // Remove the floating task and collapse OEM flexible window via HOME before reopening fullscreen
                try { finishAndRemoveTask() } catch (_: Exception) { finish() }
                try { svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME) } catch (_: Exception) {}
                recoveryHandler.postDelayed({ launchFullscreen(svc, i) }, 120L)
            } else {
                launchFullscreen(this, i)
                finish()
            }
        } catch (_: Exception) {
            recoveringFullscreen = false
        }
    }

    override fun onPictureInPictureRequested(): Boolean = false

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!edgesOnly() && isLocked()) {
            exitFloatingIfForcedByOs()
            hideSystemBars()
        }
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        if (isInMultiWindowMode) exitFloatingIfForcedByOs()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isInPictureInPictureMode) exitFloatingIfForcedByOs()
    }

    override fun onResume() {
        super.onResume()
        leavingIntentionally = false
        hideSystemBars()
        exitFloatingIfForcedByOs()
        if (isLocked()) registerGlobalLock()
        uiHandler.removeCallbacks(shieldPoll)
        uiHandler.post(shieldPoll)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
            if (isLocked()) {
                exitFloatingIfForcedByOs()
                registerGlobalLock()
                applyGestureExclusion()
            }
        } else if (!edgesOnly() && isLocked() && !leavingIntentionally) {
            if (Build.VERSION.SDK_INT < 31) {
                try {
                    @Suppress("DEPRECATION")
                    sendBroadcast(Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS))
                } catch (_: Exception) {}
            }
            TouchShield.show(this, this, touchShieldMaxMs())
            uiHandler.post { relaunchToFront() }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!edgesOnly() && isLocked() && !leavingIntentionally) {
            TouchShield.show(this, this, touchShieldMaxMs())
            uiHandler.post { relaunchToFront() }
            uiHandler.postDelayed({ relaunchToFront() }, 50L)
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (!edgesOnly() && isLocked()) {
            return true
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (!edgesOnly() && isLocked()) {
            return true
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    override fun dispatchTrackballEvent(ev: MotionEvent): Boolean {
        if (!edgesOnly() && isLocked()) {
            return true
        }
        return super.dispatchTrackballEvent(ev)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isLocked()) {
            if (!edgesOnly()) return true
            when (event.keyCode) {
                KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_APP_SWITCH,
                KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_SEARCH, KeyEvent.KEYCODE_ASSIST,
                KeyEvent.KEYCODE_VOICE_ASSIST, KeyEvent.KEYCODE_VOLUME_UP,
                KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE,
                KeyEvent.KEYCODE_CAMERA -> return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onPause() {
        super.onPause()
        if (recoveringFullscreen) {
            TouchShield.hide(this)
            TouchShield.hideEdges(this)
            clearGestureExclusion()
        } else if (isPageUnlocked() || isFinishing || leavingIntentionally) {
            releaseGlobalLock()
            TouchShield.hide(this)
            TouchShield.hideEdges(this)
            clearGestureExclusion()
        } else if (!edgesOnly()) {
            uiHandler.post { relaunchToFront() }
        }
    }

    override fun onStop() {
        super.onStop()
        if (recoveringFullscreen) {
            TouchShield.hide(this)
            TouchShield.hideEdges(this)
            clearGestureExclusion()
            return
        }
        if (!isLocked() || leavingIntentionally) {
            releaseGlobalLock()
            TouchShield.hide(this)
            TouchShield.hideEdges(this)
            clearGestureExclusion()
            return
        }
        val delay = if (edgesOnly()) 80L else 0L
        uiHandler.postDelayed({ relaunchToFront() }, delay)
        if (!edgesOnly()) {
            uiHandler.postDelayed({ relaunchToFront() }, 60L)
        }
    }

    override fun onDestroy() {
        uiHandler.removeCallbacksAndMessages(null)
        if (Build.VERSION.SDK_INT >= 33) {
            backInvokedCallback?.let { cb ->
                try { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(cb) } catch (_: Exception) {}
            }
            backInvokedCallback = null
        }
        if (!recoveringFullscreen && (isPageUnlocked() || leavingIntentionally)) {
            releaseGlobalLock()
        }
        TouchShield.hide(this)
        TouchShield.hideEdges(this)
        clearGestureExclusion()
        super.onDestroy()
    }
}
