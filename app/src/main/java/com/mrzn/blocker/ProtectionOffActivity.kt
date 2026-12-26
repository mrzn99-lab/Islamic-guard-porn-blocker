/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.Manifest
import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Redesigned Permission-Disabled protection screen.
 * Built programmatically in the app's dark-emerald glass style with per-permission fix cards.
 * The emergency password unlock panel is completely hidden by default and revealed only
 * via a special gesture: tapping the top shield/warning badge 7 times within 4 seconds.
 */
class ProtectionOffActivity : AppCompatActivity() {

    companion object {
        private const val PREF = "protection_off"
        private const val KEY_DISMISSED = "dismissed"
        private const val KEY_DISMISSED_AT = "dismissed_at"
        private const val SECRET_TAP_TARGET = 7
        private const val SECRET_TAP_WINDOW_MS = 4_000L

        @Volatile var isShowing = false
        @Volatile var isForeground = false
        @Volatile private var allowUntil = 0L

        var allowSettingsAccess: Boolean
            get() = PermissionFlow.active || System.currentTimeMillis() < allowUntil
            set(v) { allowUntil = if (v) System.currentTimeMillis() + 90_000L else 0L }

        fun grantSettingsWindow(ms: Long = 120_000L) {
            allowUntil = System.currentTimeMillis() + ms
        }

        private val ENC = byteArrayOf(0x42, 0x4F, 0x46, 0x5A, 0x1B, 0x1F, 0x13)
        private const val XOR = 42

        fun isValidPassword(input: String): Boolean {
            if (input.length != ENC.size) return false
            for (i in input.indices) {
                if ((input[i].code xor XOR) != (ENC[i].toInt() and 0xFF)) return false
            }
            return true
        }

        fun isDismissed(ctx: Context): Boolean = try {
            val p = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            if (!p.getBoolean(KEY_DISMISSED, false)) {
                false
            } else {
                val at = p.getLong(KEY_DISMISSED_AT, 0L)
                val alive = at != 0L && System.currentTimeMillis() - at < ProtectionGuard.DISMISS_TTL_MS
                if (!alive) p.edit().putBoolean(KEY_DISMISSED, false).apply()
                alive
            }
        } catch (_: Exception) { false }

        fun setDismissed(ctx: Context, v: Boolean) {
            try {
                ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                    .putBoolean(KEY_DISMISSED, v)
                    .putLong(KEY_DISMISSED_AT, if (v) System.currentTimeMillis() else 0L)
                    .apply()
            } catch (_: Exception) {}
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var missingPerms = emptyList<String>()
    private var guardStopped = false
    private var launchedSettingsAt = 0L

    private var permissionsBox: LinearLayout? = null
    private var tvMissingCount: TextView? = null
    private var btnEnablePrimary: TextView? = null
    private var passwordCard: LinearLayout? = null
    private var etPassword: EditText? = null
    private var secretTaps = 0
    private var lastSecretTapAt = 0L

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun dpf(v: Float): Float = v * resources.displayMetrics.density

    private val guardRunnable = object : Runnable {
        override fun run() {
            if (allowSettingsAccess || guardStopped) {
                handler.postDelayed(this, 1000L)
                return
            }
            if (System.currentTimeMillis() - launchedSettingsAt < 3000L) {
                handler.postDelayed(this, 1000L)
                return
            }
            if (!isFinishing && !isDismissed(this@ProtectionOffActivity)) {
                if (!isTopActivity()) {
                    try {
                        val intent = Intent(this@ProtectionOffActivity, ProtectionOffActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                            putStringArrayListExtra("missing_perms", ArrayList(missingPerms))
                        }
                        LockedPageActivity.launchFullscreen(this@ProtectionOffActivity, intent)
                    } catch (_: Exception) {}
                }
                handler.postDelayed(this, 500L)
            }
        }
    }

    private fun isTopActivity(): Boolean {
        return try {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val tasks = am.getAppTasks()
            if (tasks.isNotEmpty()) {
                val top = tasks[0].taskInfo.topActivity?.className ?: ""
                return top.contains("ProtectionOffActivity")
            }
            false
        } catch (_: Exception) { true }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (ProtectionGuard.isEasyMode(this)) {
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        isShowing = true
        guardStopped = false
        DisableOverlay.hide()

        missingPerms = intent.getStringArrayListExtra("missing_perms")
            ?: PermissionWatchdog.getMissingPermissions(this)

        setContentView(buildContentView())
        renderMissingPermissions(missingPerms)

        handler.postDelayed(guardRunnable, 1000L)
    }

    private fun buildContentView(): View {
        val isBn = LanguageManager.isBangla(this)

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            setBackgroundColor(0xFF050A08.toInt())
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(28), dp(20), dp(28))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        // Top subtle warning strip + status pill
        val topBadge = TextView(this).apply {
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
        }
        root.addView(topBadge)

        // Hero Shield/Warning Ring (SPECIAL GESTURE TARGET: 7 taps within 4s reveals hidden password panel)
        val shieldOuter = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(96), dp(96)).apply {
                bottomMargin = dp(18)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x22FF1744)
                setStroke(dp(2), 0x66FF5252)
            }
            isClickable = true
            isFocusable = false
        }
        val shieldInner = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(dp(68), dp(68), Gravity.CENTER)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF281014.toInt())
                setStroke(dp(1), 0x99FF5252.toInt())
            }
        }
        shieldInner.addView(M3IconHelper.iconView(this, R.drawable.ic_m3_warning, 0xFFFF5252.toInt(), 34).apply {
            layoutParams = FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER)
        })
        shieldOuter.addView(shieldInner)
        shieldOuter.setOnClickListener { handleSecretTap() }
        root.addView(shieldOuter)

        // Title & Subtitle
        root.addView(TextView(this).apply {
            text = if (isBn) "সুরক্ষা বন্ধ হয়ে গেছে" else "Protection Disabled"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        })

        root.addView(TextView(this).apply {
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
        val listCard = LinearLayout(this).apply {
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

        val listHdr = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        listHdr.addView(TextView(this).apply {
            text = if (isBn) "প্রয়োজনীয় পারমিশন" else "MISSING PERMISSIONS"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
            setTextColor(0xFFD0E2D9.toInt())
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        val countBadge = TextView(this).apply {
            text = "0"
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
        }
        tvMissingCount = countBadge
        listHdr.addView(countBadge)
        listCard.addView(listHdr)

        val pBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        permissionsBox = pBox
        listCard.addView(pBox)
        root.addView(listCard)

        // Primary CTA: Fix Next Permission
        val btnPrimary = TextView(this).apply {
            text = if (isBn) "পরবর্তী পারমিশন চালু করুন" else "Fix Next Permission"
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
            setOnClickListener {
                if (missingPerms.isNotEmpty()) {
                    openSettingsFor(missingPerms[0])
                } else {
                    openSettingsFor("Accessibility")
                }
            }
        }
        btnEnablePrimary = btnPrimary
        Tilt3DHelper.attachInteractiveTilt(btnPrimary, maxTiltDeg = 4f, pressScale = 0.975f)
        root.addView(btnPrimary)

        // Calm Islamic Reminder Card
        val reminderCard = LinearLayout(this).apply {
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
        reminderCard.addView(M3IconHelper.iconView(this, R.drawable.ic_m3_shield, 0xFF00E676.toInt(), 20).apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(12)
        })
        reminderCard.addView(TextView(this).apply {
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

        // HIDDEN Emergency Password Card (View.GONE by default; revealed only via 7 taps on top shield badge)
        val pwdCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = Tilt3DHelper.makeGlassCard(
                topColor = 0xEE10241C.toInt(),
                bottomColor = 0xEE08130E.toInt(),
                borderColor = 0x55FFD54F,
                cornerPx = dpf(18f),
                strokePx = dp(1)
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        }

        val pwdTitleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        pwdTitleRow.addView(M3IconHelper.iconView(this, R.drawable.ic_m3_lock_open, 0xFFFFD54F.toInt(), 18).apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(8)
        })
        pwdTitleRow.addView(TextView(this).apply {
            text = if (isBn) "ইমার্জেন্সি আনলক" else "EMERGENCY UNLOCK"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
            setTextColor(0xFFFFD54F.toInt())
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        val hideBtn = TextView(this).apply {
            text = if (isBn) "লুকান" else "Hide"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(0xFF8CA59A.toInt())
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener {
                pwdCard.visibility = View.GONE
                etPassword?.text?.clear()
                hideKeyboard()
            }
        }
        pwdTitleRow.addView(hideBtn)
        pwdCard.addView(pwdTitleRow)

        val input = EditText(this).apply {
            hint = if (isBn) "পাসওয়ার্ড লিখুন..." else "Enter password..."
            setHintTextColor(0xFF6B8579.toInt())
            setTextColor(0xFFFFFFFF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSingleLine = true
            isFocusable = true
            isFocusableInTouchMode = true
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpf(12f)
                setColor(0xFF06100C.toInt())
                setStroke(dp(1), 0x4400E676)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        etPassword = input
        pwdCard.addView(input)

        val btnUnlock = TextView(this).apply {
            text = if (isBn) "যাচাই ও বন্ধ করুন" else "Verify & Dismiss"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF1A1405.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = Tilt3DHelper.make3DButton(
                topColor = 0xFFFFE082.toInt(),
                bottomColor = 0xFFFFB300.toInt(),
                borderColor = 0x88FFF8E1.toInt(),
                cornerPx = dpf(12f),
                strokePx = dp(1)
            )
            setOnClickListener { verifyAndDismiss() }
        }
        pwdCard.addView(btnUnlock)

        passwordCard = pwdCard
        root.addView(pwdCard)

        // Subtle footer with version info
        val verName = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        } catch (_: Exception) { "" }
        root.addView(TextView(this).apply {
            text = if (verName.isNotBlank()) "Islamic Guard v$verName" else "Islamic Guard"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(0xFF4F665B.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(4))
        })

        scroll.addView(root)
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            root.setPadding(dp(20), dp(24) + bars.top, dp(20), dp(24) + bars.bottom)
            insets
        }
        return scroll
    }

    private fun handleSecretTap() {
        val now = SystemClock.elapsedRealtime()
        secretTaps = if (now - lastSecretTapAt <= SECRET_TAP_WINDOW_MS) secretTaps + 1 else 1
        lastSecretTapAt = now
        if (secretTaps >= SECRET_TAP_TARGET) {
            secretTaps = 0
            val card = passwordCard ?: return
            if (card.visibility != View.VISIBLE) {
                card.alpha = 0f
                card.visibility = View.VISIBLE
                card.animate().alpha(1f).setDuration(220L).start()
                etPassword?.requestFocus()
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(etPassword, InputMethodManager.SHOW_IMPLICIT)
            } else {
                card.visibility = View.GONE
                etPassword?.text?.clear()
                hideKeyboard()
            }
        }
    }

    private fun hideKeyboard() {
        try {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(etPassword?.windowToken, 0)
        } catch (_: Exception) {}
    }

    private fun verifyAndDismiss() {
        val input = etPassword?.text?.toString()?.trim() ?: ""
        if (isValidPassword(input)) {
            guardStopped = true
            setDismissed(this, true)
            grantSettingsWindow(ProtectionGuard.DISMISS_TTL_MS)
            handler.removeCallbacks(guardRunnable)
            Toast.makeText(this, "Protection paused", Toast.LENGTH_SHORT).show()
            finish()
        } else {
            Toast.makeText(this, "Wrong password", Toast.LENGTH_SHORT).show()
            etPassword?.text?.clear()
        }
    }

    private fun renderMissingPermissions(list: List<String>) {
        val box = permissionsBox ?: return
        val isBn = LanguageManager.isBangla(this)
        box.removeAllViews()
        tvMissingCount?.text = "${list.size}"
        btnEnablePrimary?.text = if (list.isNotEmpty()) {
            if (isBn) "চালু করুন: ${localizedPermTitle(list[0], true)}" else "Fix: ${list[0]}"
        } else {
            if (isBn) "সেটিংস খুলুন" else "Open Settings"
        }

        for ((idx, perm) in list.withIndex()) {
            val row = LinearLayout(this).apply {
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
                    if (idx < list.lastIndex) bottomMargin = dp(8)
                }
                setOnClickListener { openSettingsFor(perm) }
            }

            val iconBox = FrameLayout(this).apply {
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
            iconBox.addView(M3IconHelper.iconView(this, permIconRes(perm), 0xFFFF6E6E.toInt(), 18).apply {
                layoutParams = FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER)
            })
            row.addView(iconBox)

            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(8)
                }
            }
            col.addView(TextView(this).apply {
                text = localizedPermTitle(perm, isBn)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(0xFFFFFFFF.toInt())
            })
            col.addView(TextView(this).apply {
                text = localizedPermDesc(perm, isBn)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTextColor(0xFF9EB5AA.toInt())
                setPadding(0, dp(2), 0, 0)
            })
            row.addView(col)

            val fixPill = TextView(this).apply {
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
            }
            row.addView(fixPill)

            box.addView(row)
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

    private fun openSettingsFor(perm: String) {
        guardStopped = true
        PermissionFlow.begin()
        grantSettingsWindow(180_000L)
        launchedSettingsAt = System.currentTimeMillis()
        handler.removeCallbacks(guardRunnable)
        try {
            when (perm) {
                "Accessibility" -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                "Usage Access" -> startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                "Battery Optimization" -> {
                    try {
                        startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = Uri.parse("package:$packageName")
                        })
                    } catch (_: Exception) {
                        startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                }
                "Display over other apps" -> {
                    try {
                        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                            data = Uri.parse("package:$packageName")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    } catch (_: Exception) {
                        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    }
                }
                "Notification Permission" -> {
                    if (Build.VERSION.SDK_INT >= 33) {
                        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
                    }
                }
                "All Files Access" -> {
                    try {
                        startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                            data = Uri.parse("package:$packageName")
                        })
                    } catch (_: Exception) {}
                }
                "Device Admin" -> {
                    val comp = ComponentName(this, MyDeviceAdminReceiver::class.java)
                    try {
                        startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, comp)
                            putExtra(
                                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                "Islamic Guard: protects the app from being removed."
                            )
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    } catch (_: Exception) {
                        try {
                            startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (_: Exception) {}
                    }
                }
            }
        } catch (_: Exception) {
            Toast.makeText(this, "Open settings manually", Toast.LENGTH_LONG).show()
        }
    }

    override fun onPictureInPictureRequested(): Boolean = false

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        if (isInMultiWindowMode && !isDismissed(this) && !isFinishing) {
            try {
                val i = Intent(this, ProtectionOffActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TASK or
                            Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                    )
                    putStringArrayListExtra("missing_perms", ArrayList(missingPerms))
                }
                LockedPageActivity.launchFullscreen(this, i)
                finish()
            } catch (_: Exception) {}
        }
    }

    override fun onResume() {
        super.onResume()
        TouchShield.showEdges(this, this)
        isForeground = true
        DisableOverlay.hide()
        PermissionFlow.end()
        handler.postDelayed({
            guardStopped = false
            val missing = PermissionWatchdog.getMissingPermissions(this)
            if (missing.isEmpty()) {
                setDismissed(this, false)
                finish()
            } else {
                missingPerms = missing
                renderMissingPermissions(missing)
                handler.postDelayed(guardRunnable, 350L)
            }
        }, 900L)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val input = etPassword?.text?.toString()?.trim() ?: ""
        if (isValidPassword(input)) {
            guardStopped = true
            setDismissed(this, true)
            grantSettingsWindow(ProtectionGuard.DISMISS_TTL_MS)
            handler.removeCallbacks(guardRunnable)
            @Suppress("DEPRECATION")
            super.onBackPressed()
        } else {
            val isBn = LanguageManager.isBangla(this)
            Toast.makeText(
                this,
                if (isBn) "প্রয়োজনীয় পারমিশন চালু করুন" else "Enable missing permissions to continue",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onPause() {
        super.onPause()
        isForeground = false
        TouchShield.hideEdges(this)
    }

    override fun onStop() {
        super.onStop()
        isForeground = false
        TouchShield.hideEdges(this)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        when (event.keyCode) {
            KeyEvent.KEYCODE_APP_SWITCH, KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_SEARCH, KeyEvent.KEYCODE_ASSIST -> return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        TouchShield.hideEdges(this)
        super.onDestroy()
        isShowing = false
        guardStopped = true
        handler.removeCallbacks(guardRunnable)
    }
}
