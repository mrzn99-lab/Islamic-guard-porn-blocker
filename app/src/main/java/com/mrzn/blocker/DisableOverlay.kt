/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Full-screen fallback Disable Screen rendered with the EXACT same dark-emerald glass design
 * as [ProtectionOffActivity] so the user never sees two different disable screens.
 *
 * Uses TYPE_ACCESSIBILITY_OVERLAY whenever [BlockerAccessibilityService.instance] is live
 * (so it sits above the Navigation Bar / gesture bar and blocks easy home swipe).
 * When Accessibility itself is OFF, Android OS forbids TYPE_ACCESSIBILITY_OVERLAY, so it
 * automatically falls back to TYPE_APPLICATION_OVERLAY.
 */
object DisableOverlay {

    private val main = Handler(Looper.getMainLooper())
    @Volatile private var view: View? = null
    @Volatile private var wm: WindowManager? = null

    fun isShowing(): Boolean {
        val v = view ?: return false
        return if (v.isAttachedToWindow && v.windowToken != null) {
            true
        } else {
            cleanupDetached()
            false
        }
    }

    private fun cleanupDetached() {
        val action = {
            try { view?.let { wm?.removeViewImmediate(it) } } catch (_: Exception) {}
            view = null
            wm = null
        }
        if (Looper.myLooper() == Looper.getMainLooper()) action() else main.post(action)
    }

    fun show(ctx: Context, missing: List<String>, intent: Intent) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { show(ctx, missing, intent) }
            return
        }
        // Never overlay on top of our own ProtectionOffActivity
        if (ProtectionOffActivity.isForeground || ProtectionOffActivity.isShowing) {
            hide()
            return
        }
        if (isShowing()) return
        if (view != null) {
            try { view?.let { wm?.removeViewImmediate(it) } } catch (_: Exception) {}
            view = null
            wm = null
        }

        try {
            val svc = BlockerAccessibilityService.instance
            val windowCtx: Context
            val type: Int
            if (svc != null) {
                windowCtx = svc
                type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            } else if (Build.VERSION.SDK_INT >= 26 && Settings.canDrawOverlays(ctx)) {
                windowCtx = ctx.applicationContext
                type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                return
            }

            val isBn = LanguageManager.isBangla(ctx)
            val d = windowCtx.resources.displayMetrics.density
            fun dp(v: Int): Int = (v * d).toInt()
            fun dpf(v: Float): Float = v * d

            val scroll = ScrollView(windowCtx).apply {
                isFillViewport = true
                isVerticalScrollBarEnabled = false
                setBackgroundColor(0xFF050A08.toInt())
                isClickable = true
                isFocusable = true
                if (Build.VERSION.SDK_INT >= 29) {
                    addOnLayoutChangeListener { v, left, top, right, bottom, _, _, _, _ ->
                        if (right > left && bottom > top) {
                            try {
                                val bh = dp(72).coerceAtMost((bottom - top) / 3)
                                v.systemGestureExclusionRects = listOf(
                                    Rect(0, (bottom - top) - bh, right - left, bottom - top)
                                )
                            } catch (_: Exception) {}
                        }
                    }
                }
            }

            val root = LinearLayout(windowCtx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(20), dp(42), dp(20), dp(36))
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }

            // Top status badge
            root.addView(TextView(windowCtx).apply {
                text = if (isBn) "সুরক্ষা সতর্কতা" else "PROTECTION ALERT"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.14f
                setTextColor(0xFFFF8A80.toInt())
                setPadding(dp(14), dp(6), dp(14), dp(6))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dpf(999f)
                    setColor(0x28FF1744)
                    setStroke(dp(1), 0x55FF5252)
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(20) }
            })

            // Hero warning ring (matching ProtectionOffActivity)
            val shieldOuter = FrameLayout(windowCtx).apply {
                layoutParams = LinearLayout.LayoutParams(dp(96), dp(96)).apply {
                    bottomMargin = dp(18)
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(0x22FF1744)
                    setStroke(dp(2), 0x66FF5252)
                }
            }
            val shieldInner = FrameLayout(windowCtx).apply {
                layoutParams = FrameLayout.LayoutParams(dp(68), dp(68), Gravity.CENTER)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(0xFF281014.toInt())
                    setStroke(dp(1), 0x99FF5252.toInt())
                }
            }
            shieldInner.addView(
                M3IconHelper.iconView(windowCtx, R.drawable.ic_m3_warning, 0xFFFF5252.toInt(), 34).apply {
                    layoutParams = FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER)
                }
            )
            shieldOuter.addView(shieldInner)
            root.addView(shieldOuter)

            // Title & Subtitle
            root.addView(TextView(windowCtx).apply {
                text = if (isBn) "সুরক্ষা বন্ধ হয়ে গেছে" else "Protection Disabled"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
            })

            root.addView(TextView(windowCtx).apply {
                text = if (isBn) {
                    "Islamic Guard আপনাকে সুরক্ষিত রাখতে নিচের পারমিশনগুলো আবার চালু করুন।"
                } else {
                    "Turn the permissions below back ON to keep your protection active."
                }
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setTextColor(0xFF9EB5AA.toInt())
                gravity = Gravity.CENTER
                setLineSpacing(dpf(2f), 1.15f)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(20) }
            })

            // Missing Permissions Glass Card
            val listCard = LinearLayout(windowCtx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(16), dp(16), dp(14))
                background = Tilt3DHelper.makeGlassCard(
                    topColor = 0xEE181214.toInt(),
                    bottomColor = 0xEE0B0E0D.toInt(),
                    borderColor = 0x44FF5252,
                    cornerPx = dpf(20f),
                    strokePx = dp(1)
                )
                elevation = dpf(6f)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(18) }
            }

            val listHdr = LinearLayout(windowCtx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
            }
            listHdr.addView(TextView(windowCtx).apply {
                text = if (isBn) "প্রয়োজনীয় পারমিশন" else "MISSING PERMISSIONS"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.08f
                setTextColor(0xFFD0E2D9.toInt())
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            listHdr.addView(TextView(windowCtx).apply {
                text = "${missing.size}"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(0xFFFF8A80.toInt())
                setPadding(dp(9), dp(3), dp(9), dp(3))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dpf(999f)
                    setColor(0x28FF1744)
                    setStroke(dp(1), 0x44FF5252)
                }
            })
            listCard.addView(listHdr)

            for ((idx, perm) in missing.withIndex()) {
                val row = LinearLayout(windowCtx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    isClickable = true
                    isFocusable = true
                    setPadding(dp(12), dp(12), dp(12), dp(12))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dpf(14f)
                        setColor(0xFF1A1516.toInt())
                        setStroke(dp(1), 0x33FF5252)
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        if (idx < missing.lastIndex) bottomMargin = dp(8)
                    }
                    setOnClickListener { openPermissionOrActivity(ctx.applicationContext, perm, intent) }
                }

                val iconBox = FrameLayout(windowCtx).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                        marginEnd = dp(11)
                    }
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dpf(10f)
                        setColor(0x22FF5252)
                        setStroke(dp(1), 0x44FF5252)
                    }
                }
                iconBox.addView(
                    M3IconHelper.iconView(windowCtx, permIconRes(perm), 0xFFFF6E6E.toInt(), 18).apply {
                        layoutParams = FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER)
                    }
                )
                row.addView(iconBox)

                val col = LinearLayout(windowCtx).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = dp(8)
                    }
                }
                col.addView(TextView(windowCtx).apply {
                    text = localizedPermTitle(perm, isBn)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.WHITE)
                })
                col.addView(TextView(windowCtx).apply {
                    text = localizedPermDesc(perm, isBn)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setTextColor(0xFF9EB5AA.toInt())
                    setPadding(0, dp(2), 0, 0)
                })
                row.addView(col)

                row.addView(TextView(windowCtx).apply {
                    text = if (isBn) "চালু" else "Enable"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(0xFF00E676.toInt())
                    setPadding(dp(11), dp(6), dp(11), dp(6))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dpf(10f)
                        setColor(0x1E00E676)
                        setStroke(dp(1), 0x5500E676)
                    }
                })

                listCard.addView(row)
            }
            root.addView(listCard)

            // Primary green CTA button (exact match with ProtectionOffActivity)
            val firstPerm = missing.firstOrNull() ?: "Accessibility"
            val btnPrimary = TextView(windowCtx).apply {
                text = if (isBn) "চালু করুন: ${localizedPermTitle(firstPerm, true)}" else "Fix: $firstPerm"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(0xFF04140D.toInt())
                gravity = Gravity.CENTER
                setPadding(dp(18), dp(15), dp(18), dp(15))
                background = Tilt3DHelper.make3DButton(
                    topColor = 0xFF39F59B.toInt(),
                    bottomColor = 0xFF00C853.toInt(),
                    borderColor = 0x99B9F6CA.toInt(),
                    cornerPx = dpf(16f),
                    strokePx = dp(1)
                )
                elevation = dpf(8f)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(14) }
                setOnClickListener { openPermissionOrActivity(ctx.applicationContext, firstPerm, intent) }
            }
            root.addView(btnPrimary)

            // Calm Islamic reminder card
            val reminderCard = LinearLayout(windowCtx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = Tilt3DHelper.makeGlassCard(
                    topColor = 0xCC0D231A.toInt(),
                    bottomColor = 0xCC07120D.toInt(),
                    borderColor = 0x3300E676,
                    cornerPx = dpf(16f),
                    strokePx = dp(1)
                )
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(18) }
            }
            reminderCard.addView(
                M3IconHelper.iconView(windowCtx, R.drawable.ic_m3_shield, 0xFF00E676.toInt(), 20).apply {
                    (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(12)
                }
            )
            reminderCard.addView(TextView(windowCtx).apply {
                text = if (isBn) {
                    "ধৈর্য ধরুন ও নিজের আমল রক্ষা করুন। প্রতিটি পারমিশন আপনার নিরাপত্তার ঢাল।"
                } else {
                    "Stay steadfast. Each permission acts as a shield protecting your focus and faith."
                }
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(0xFF9EB5AA.toInt())
                setLineSpacing(dpf(2f), 1.1f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            root.addView(reminderCard)

            // Subtle version footer
            val verName = try {
                windowCtx.packageManager.getPackageInfo(windowCtx.packageName, 0).versionName ?: ""
            } catch (_: Exception) { "" }
            root.addView(TextView(windowCtx).apply {
                text = if (verName.isNotBlank()) "Islamic Guard v$verName" else "Islamic Guard"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTextColor(0xFF4F665B.toInt())
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, dp(4))
            })

            scroll.addView(root)

            val manager = windowCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            @Suppress("DEPRECATION")
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                type,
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
            manager.addView(scroll, lp)
            wm = manager
            view = scroll

            // Immersive hide of navigation bar when attached
            scroll.post {
                try {
                    if (Build.VERSION.SDK_INT >= 30) {
                        scroll.windowInsetsController?.let { ic ->
                            ic.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                            ic.hide(WindowInsets.Type.systemBars())
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        scroll.systemUiVisibility = (
                            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                                View.SYSTEM_UI_FLAG_FULLSCREEN or
                                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            )
                    }
                } catch (_: Exception) {}
            }
        } catch (e: Exception) {
            AppLog.e("DISABLE_OVL", "show fail: ${e.message}")
            view = null
            wm = null
        }
    }

    private fun openPermissionOrActivity(app: Context, perm: String, fallbackActivityIntent: Intent) {
        PermissionFlow.begin()
        ProtectionOffActivity.grantSettingsWindow(180_000L)
        hide()
        try {
            val target = when (perm) {
                "Accessibility" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                "Usage Access" -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                "Battery Optimization" -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:${app.packageName}")
                }
                "Display over other apps" -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                    data = Uri.parse("package:${app.packageName}")
                }
                "All Files Access" -> Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:${app.packageName}")
                }
                "Device Admin" -> Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                    putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(app, MyDeviceAdminReceiver::class.java))
                    putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Islamic Guard: protects the app from being removed.")
                }
                else -> fallbackActivityIntent
            }.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            LockedPageActivity.launchFullscreen(app, target)
        } catch (_: Exception) {
            try { LockedPageActivity.launchFullscreen(app, fallbackActivityIntent) } catch (_: Exception) {}
        }
    }

    private fun permIconRes(perm: String): Int = when (perm) {
        "Accessibility" -> R.drawable.ic_m3_shield
        "Device Admin" -> R.drawable.ic_m3_lock
        "Usage Access" -> R.drawable.ic_m3_timer
        "Battery Optimization" -> R.drawable.ic_m3_auto_awesome
        "Display over other apps" -> R.drawable.ic_m3_apps
        "Notification Permission" -> R.drawable.ic_m3_notifications
        "All Files Access" -> R.drawable.ic_m3_receipt_long
        else -> R.drawable.ic_m3_warning
    }

    private fun localizedPermTitle(perm: String, isBn: Boolean): String = if (!isBn) perm else when (perm) {
        "Accessibility" -> "অ্যাক্সেসিবিলিটি"
        "Usage Access" -> "ইউসেজ অ্যাক্সেস"
        "Battery Optimization" -> "ব্যাটারি অপটিমাইজেশন"
        "Display over other apps" -> "অন্য অ্যাপের উপরে দেখান"
        "Notification Permission" -> "নোটিফিকেশন পারমিশন"
        "All Files Access" -> "সব ফাইল অ্যাক্সেস"
        "Device Admin" -> "ডিভাইস অ্যাডমিন"
        else -> perm
    }

    private fun localizedPermDesc(perm: String, isBn: Boolean): String = when (perm) {
        "Accessibility" -> if (isBn) "কনটেন্ট স্ক্যান ও ব্লক করার জন্য" else "Required for real-time content scanning"
        "Usage Access" -> if (isBn) "চলমান অ্যাপ শনাক্ত করার জন্য" else "Detects active apps & timers"
        "Battery Optimization" -> if (isBn) "সার্ভিস অটো-বন্ধ হওয়া রোধে" else "Prevents background kill"
        "Display over other apps" -> if (isBn) "ব্লক ও সতর্কতা ওভারলে দেখাতে" else "Shows block overlays cleanly"
        "Notification Permission" -> if (isBn) "সুরক্ষা অ্যালার্ট ও রিপোর্টের জন্য" else "Alerts & daily summary reports"
        "All Files Access" -> if (isBn) "লগ ও লোকাল ব্যাকআপের জন্য" else "Log storage & local backups"
        "Device Admin" -> if (isBn) "সহজে আনইনস্টল হওয়া ঠেকাতে" else "Prevents easy uninstallation"
        else -> if (isBn) "সুরক্ষা চালু রাখতে প্রয়োজন" else "Required for full protection"
    }

    fun hide() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { hide() }
            return
        }
        try { view?.let { wm?.removeViewImmediate(it) } } catch (_: Exception) {}
        view = null
        wm = null
    }
}
