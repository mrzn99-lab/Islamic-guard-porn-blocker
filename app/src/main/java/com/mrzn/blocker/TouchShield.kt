/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout

/**
 * Fullscreen transparent touch shield during active block countdowns via
 * TYPE_ACCESSIBILITY_OVERLAY / TYPE_APPLICATION_OVERLAY.
 * Includes an automatic self-healing watchdog so it NEVER remains stuck blocking screen
 * touches if an owner Activity finishes, enters floating window, or unlocks.
 */
object TouchShield {

    private const val MAX_MS = 45_000L

    private val main = Handler(Looper.getMainLooper())

    private var fullView: View? = null
    private var fullWm: WindowManager? = null
    private var owner: Any? = null
    private var ownerDeadline = 0L

    private val edgeViews = ArrayList<View>()
    private var edgeWm: WindowManager? = null
    private var edgeOwner: Any? = null

    private val sanityWatchdog: Runnable = object : Runnable {
        override fun run() {
            if (fullView == null && edgeViews.isEmpty()) return
            val now = System.currentTimeMillis()
            val curOwner = owner ?: edgeOwner
            val ownerDead = when {
                curOwner == null -> true
                curOwner is Activity && (curOwner.isFinishing || curOwner.isDestroyed) -> true
                curOwner is LockedPageActivity && !LockedPageActivity.hasActiveFullLock() -> true
                else -> false
            }
            if (ownerDead || (owner != null && now > ownerDeadline)) {
                removeFull()
                removeEdges()
                owner = null
                edgeOwner = null
                return
            }
            main.postDelayed(this, 250L)
        }
    }

    private fun target(ctx: Context): Pair<Context, Int>? {
        val svc = BlockerAccessibilityService.instance
        return when {
            svc != null -> svc to WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            Build.VERSION.SDK_INT >= 26 && Settings.canDrawOverlays(ctx) ->
                ctx.applicationContext to WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else -> null
        }
    }

    private class ShieldView(c: Context) : FrameLayout(c) {
        init {
            setBackgroundColor(Color.TRANSPARENT)
            isClickable = true
            isLongClickable = true
            isFocusable = false
            isFocusableInTouchMode = false
            setOnTouchListener { _, _ -> true }
            setOnGenericMotionListener { _, _ -> true }
            setOnHoverListener { _, _ -> true }
            setOnClickListener { }
            setOnLongClickListener { true }
            if (Build.VERSION.SDK_INT >= 29) {
                addOnLayoutChangeListener { v, left, top, right, bottom, _, _, _, _ ->
                    if (right > left && bottom > top) {
                        try {
                            v.systemGestureExclusionRects = listOf(Rect(0, 0, right - left, bottom - top))
                        } catch (_: Exception) {}
                    }
                }
            }
        }

        override fun onInterceptTouchEvent(ev: android.view.MotionEvent?): Boolean = true
        override fun dispatchTouchEvent(ev: android.view.MotionEvent?): Boolean = true
        override fun onTouchEvent(event: android.view.MotionEvent?): Boolean = true
        override fun dispatchGenericMotionEvent(event: android.view.MotionEvent?): Boolean = true
        override fun onHoverEvent(event: android.view.MotionEvent?): Boolean = true
    }

    private fun touchEater(c: Context) = ShieldView(c)

    @Suppress("DEPRECATION")
    fun realMetrics(m: WindowManager) = DisplayMetrics().also { m.defaultDisplay.getRealMetrics(it) }

    private fun sysDimen(c: Context, name: String, fallbackDp: Int): Int {
        val id = c.resources.getIdentifier(name, "dimen", "android")
        return if (id > 0) c.resources.getDimensionPixelSize(id)
        else (fallbackDp * c.resources.displayMetrics.density).toInt()
    }

    // ───────── Transparent Full-Screen Touch Shield ─────────

    fun show(ctx: Context, who: Any, maxMs: Long = MAX_MS) {
        if (Looper.myLooper() != Looper.getMainLooper()) { main.post { show(ctx, who, maxMs) }; return }

        if (who is Activity && (who.isFinishing || who.isDestroyed)) {
            hide(who)
            return
        }
        if (who is LockedPageActivity && !LockedPageActivity.hasActiveFullLock()) {
            hide(who)
            return
        }

        val now = System.currentTimeMillis()
        val safeMaxMs = maxMs.coerceIn(3_000L, 60_000L)
        if (owner !== who) {
            owner = who
            ownerDeadline = now + safeMaxMs
        } else {
            ownerDeadline = maxOf(ownerDeadline, now + safeMaxMs)
        }
        if (now > ownerDeadline) { removeFull(); owner = null; return }
        if (fullView?.isAttachedToWindow == true) return
        if (fullView != null) removeFull()

        try {
            val (windowCtx, type) = target(ctx) ?: return
            val manager = windowCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val dm = realMetrics(manager)

            @Suppress("DEPRECATION")
            val lp = WindowManager.LayoutParams(
                dm.widthPixels,
                dm.heightPixels,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_FULLSCREEN or
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
                PixelFormat.TRANSLUCENT
            )
            lp.gravity = Gravity.TOP or Gravity.START
            lp.x = 0
            lp.y = 0
            if (Build.VERSION.SDK_INT >= 30) {
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                lp.fitInsetsTypes = 0
                lp.fitInsetsSides = 0
            } else if (Build.VERSION.SDK_INT >= 28) {
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            val v = touchEater(windowCtx)
            manager.addView(v, lp)
            fullWm = manager
            fullView = v
            main.removeCallbacks(sanityWatchdog)
            main.postDelayed(sanityWatchdog, 250L)
        } catch (e: Exception) {
            AppLog.e("SHIELD", "show fail: ${e.message}")
            fullView = null
        }
    }

    fun hide(who: Any) {
        if (Looper.myLooper() != Looper.getMainLooper()) { main.post { hide(who) }; return }
        if (owner === who) {
            main.removeCallbacks(sanityWatchdog)
            removeFull()
            owner = null
        }
    }

    private fun removeFull() {
        main.removeCallbacks(sanityWatchdog)
        try { fullView?.let { fullWm?.removeViewImmediate(it) } } catch (_: Exception) {}
        fullView = null
        fullWm = null
    }

    // Floating-window cover permanently disabled (no-op stubs kept for compatibility)
    @Suppress("UNUSED_PARAMETER")
    fun showFullCover(ctx: Context, who: Any, subtitle: String = "", title: String = "") {}

    @Suppress("UNUSED_PARAMETER")
    fun updateCoverSubtitle(who: Any, subtitle: String) {}

    @Suppress("UNUSED_PARAMETER")
    fun hideFullCover(who: Any) {}

    // ───────── Navigation & Status Edges ─────────

    fun showEdges(ctx: Context, who: Any) {
        if (Looper.myLooper() != Looper.getMainLooper()) { main.post { showEdges(ctx, who) }; return }
        if (who is Activity && (who.isFinishing || who.isDestroyed)) {
            hideEdges(who)
            return
        }
        edgeOwner = who
        if (edgeViews.isNotEmpty()) return
        try {
            val (windowCtx, type) = target(ctx) ?: return
            val manager = windowCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val dm = realMetrics(manager)

            val density = windowCtx.resources.displayMetrics.density
            val bottomH = maxOf(sysDimen(windowCtx, "navigation_bar_height", 48), (48 * density).toInt()) + (16 * density).toInt()
            val topH = maxOf(sysDimen(windowCtx, "status_bar_height", 28), (28 * density).toInt()) + (8 * density).toInt()

            fun params(h: Int, gravity: Int): WindowManager.LayoutParams {
                @Suppress("DEPRECATION")
                val lp = WindowManager.LayoutParams(
                    dm.widthPixels, h, type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                        WindowManager.LayoutParams.FLAG_FULLSCREEN or
                        WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
                    PixelFormat.TRANSLUCENT
                )
                lp.gravity = gravity or Gravity.START
                lp.x = 0
                lp.y = 0
                if (Build.VERSION.SDK_INT >= 30) {
                    lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    lp.fitInsetsTypes = 0
                    lp.fitInsetsSides = 0
                } else if (Build.VERSION.SDK_INT >= 28) {
                    lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                return lp
            }

            val bottom = touchEater(windowCtx)
            val top = touchEater(windowCtx)
            manager.addView(bottom, params(bottomH, Gravity.BOTTOM))
            edgeViews.add(bottom)
            manager.addView(top, params(topH, Gravity.TOP))
            edgeViews.add(top)
            edgeWm = manager
            main.removeCallbacks(sanityWatchdog)
            main.postDelayed(sanityWatchdog, 250L)
        } catch (e: Exception) {
            AppLog.e("SHIELD", "edges fail: ${e.message}")
            removeEdges()
        }
    }

    fun hideEdges(who: Any) {
        if (Looper.myLooper() != Looper.getMainLooper()) { main.post { hideEdges(who) }; return }
        if (edgeOwner === who) { removeEdges(); edgeOwner = null }
    }

    private fun removeEdges() {
        for (v in edgeViews) { try { edgeWm?.removeViewImmediate(v) } catch (_: Exception) {} }
        edgeViews.clear()
        edgeWm = null
    }

    fun hideAll() {
        if (Looper.myLooper() != Looper.getMainLooper()) { main.post { hideAll() }; return }
        removeFull(); owner = null
        removeEdges(); edgeOwner = null
    }
}
