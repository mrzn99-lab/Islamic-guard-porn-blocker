/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

class BlockerOverlayService : Service() {

    companion object {
        @Volatile var isShowing = false

        fun show(ctx: Context, pkg: String = "") {
            if (isShowing) return
            try {
                val i = Intent(ctx, BlockerOverlayService::class.java).apply {
                    putExtra("pkg", pkg)
                }
                if (Build.VERSION.SDK_INT >= 26) {
                    ctx.startForegroundService(i)
                } else {
                    ctx.startService(i)
                }
            } catch (_: Exception) {}
        }

        fun hide(ctx: Context) {
            try {
                ctx.stopService(Intent(ctx, BlockerOverlayService::class.java))
            } catch (_: Exception) {}
        }
    }

    private var wm: WindowManager? = null
    private var overlay: View? = null
    private var pkgToKill = ""
    private val handler = Handler(Looper.getMainLooper())
    private var canClose = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundSafely()
    }

    private fun startForegroundSafely() {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                val ch = NotificationChannel("mrzn_overlay", "Overlay", NotificationManager.IMPORTANCE_MIN)
                val nm = getSystemService(NotificationManager::class.java)
                nm.createNotificationChannel(ch)
                val notif = Notification.Builder(this, "mrzn_overlay")
                    .setSmallIcon(android.R.drawable.ic_lock_lock)
                    .build()
                startForeground(9001, notif)
            }
        } catch (_: Exception) {}
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (isShowing) return START_STICKY
        pkgToKill = intent?.getStringExtra("pkg") ?: ""
        showOverlay()
        return START_STICKY
    }

    private fun showOverlay() {
        try {
            val svc = BlockerAccessibilityService.instance
            val windowCtx: Context
            val overlayType: Int
            if (svc != null) {
                windowCtx = svc
                overlayType = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            } else {
                windowCtx = this
                overlayType = if (Build.VERSION.SDK_INT >= 26) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }
            }
            wm = windowCtx.getSystemService(WINDOW_SERVICE) as WindowManager

            val root = LinearLayout(windowCtx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundColor(Color.parseColor("#FF050A08"))
                isClickable = true
                isFocusable = true
                if (Build.VERSION.SDK_INT >= 29) {
                    addOnLayoutChangeListener { v, left, top, right, bottom, _, _, _, _ ->
                        if (right > left && bottom > top) {
                            try {
                                val bh = (72 * windowCtx.resources.displayMetrics.density).toInt()
                                    .coerceAtMost((bottom - top) / 3)
                                v.systemGestureExclusionRects = listOf(
                                    android.graphics.Rect(0, (bottom - top) - bh, right - left, bottom - top)
                                )
                            } catch (_: Exception) {}
                        }
                    }
                }
            }

            val icon = M3IconHelper.iconView(
                windowCtx,
                R.drawable.ic_m3_shield,
                Color.parseColor("#00E676"),
                72
            )

            val title = TextView(windowCtx).apply {
                text = "BLOCKED"
                textSize = 28f
                setTextColor(Color.parseColor("#FF5252"))
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(0, 20, 0, 0)
            }

            val msg = TextView(windowCtx).apply {
                text = "Content hidden for your protection.\nPlease wait 5 seconds."
                textSize = 14f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(0, 20, 0, 0)
            }

            val timerText = TextView(windowCtx).apply {
                text = "5s"
                textSize = 48f
                setTextColor(Color.parseColor("#00E676"))
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(0, 40, 0, 40)
            }

            val closeBtn = TextView(windowCtx).apply {
                text = "PLEASE WAIT (5s)"
                textSize = 16f
                setTextColor(Color.GRAY)
                gravity = Gravity.CENTER
                setPadding(60, 30, 60, 30)
                setBackgroundColor(Color.parseColor("#333333"))
                isClickable = false
                setOnClickListener {
                    if (canClose) {
                        killTaskAndGoHome()
                    }
                }
            }

            root.addView(icon)
            root.addView(title)
            root.addView(msg)
            root.addView(timerText)
            root.addView(closeBtn)

            @Suppress("DEPRECATION")
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                overlayType,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_FULLSCREEN or
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                PixelFormat.OPAQUE
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = 0
                y = 0
                if (Build.VERSION.SDK_INT >= 30) {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    fitInsetsTypes = 0
                    fitInsetsSides = 0
                } else if (Build.VERSION.SDK_INT >= 28) {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }

            overlay = root
            wm?.addView(overlay, params)
            applyImmersiveMode(root)
            isShowing = true

            startTimer(timerText, closeBtn)

            AppLog.d("OVERLAY", "Full navigation block + Close button shown type=$overlayType")
        } catch (e: Exception) {
            AppLog.e("OVERLAY", "fail: ${e.message}")
            isShowing = false
            stopSelf()
        }
    }

    private fun applyImmersiveMode(root: View) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            root.post {
                try {
                    root.windowInsetsController?.let { ic ->
                        ic.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        ic.hide(WindowInsets.Type.systemBars())
                    }
                } catch (_: Exception) {}
            }
        } else {
            @Suppress("DEPRECATION")
            root.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                )
        }
    }

    private fun startTimer(timerText: TextView, closeBtn: TextView) {
        var seconds = 5
        timerText.text = "${seconds}s"

        val runnable = object : Runnable {
            override fun run() {
                seconds--
                if (seconds > 0) {
                    timerText.text = "${seconds}s"
                    closeBtn.text = "PLEASE WAIT (${seconds}s)"
                    handler.postDelayed(this, 1000L)
                } else {
                    timerText.text = "Ready"
                    canClose = true
                    closeBtn.text = "GO TO HOME"
                    closeBtn.setTextColor(Color.BLACK)
                    closeBtn.setBackgroundColor(Color.parseColor("#00E676"))
                    closeBtn.isClickable = true
                }
            }
        }
        handler.postDelayed(runnable, 1000L)
    }

    private fun killTaskAndGoHome() {
        try {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            if (pkgToKill.isNotEmpty() && pkgToKill != "unknown") {
                am.killBackgroundProcesses(pkgToKill)
                try {
                    am.getAppTasks().forEach { task ->
                        try {
                            if (task.taskInfo?.baseIntent?.component?.packageName == pkgToKill) {
                                task.finishAndRemoveTask()
                            }
                        } catch (_: Exception) {}
                    }
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}

        hideFromSelf()

        try {
            val home = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            startActivity(home)
        } catch (_: Exception) {}
    }

    private fun hideFromSelf() {
        try { overlay?.let { wm?.removeView(it) } } catch (_: Exception) {}
        overlay = null
        isShowing = false
        handler.removeCallbacksAndMessages(null)
        stopSelf()
    }

    override fun onDestroy() {
        try { overlay?.let { wm?.removeView(it) } } catch (_: Exception) {}
        overlay = null
        isShowing = false
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
