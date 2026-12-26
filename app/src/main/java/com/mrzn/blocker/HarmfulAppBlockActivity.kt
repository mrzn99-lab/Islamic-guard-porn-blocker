/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.CountDownTimer
import android.os.SystemClock
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

class HarmfulAppBlockActivity : LockedPageActivity() {

    companion object {
        @Volatile var isShowing = false
        @Volatile var activeDeadlineElapsedMs = 0L
    }

    private var done = false
    private var countDown: CountDownTimer? = null
    private var blockDurationMs = 9_000L
    private var blockedPkg = ""

    override fun isPageUnlocked(): Boolean = done
    override fun touchShieldMaxMs(): Long {
        val rem = (activeDeadlineElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(blockDurationMs)
        return rem + 5_000L
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.action == "DISMISS") {
            done = true
            activeDeadlineElapsedMs = 0L
            releaseGlobalLock()
            finish()
            return
        }

        setContentView(R.layout.activity_gambling_block)
        isShowing = true
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        try {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                )
        } catch (_: Exception) {}

        blockedPkg = intent?.getStringExtra("pkg") ?: ""
        val appName = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(blockedPkg, 0)).toString()
        } catch (_: Exception) {
            blockedPkg
        }

        val isBangla = LanguageManager.isBangla(this)
        findViewById<TextView>(R.id.tvTitle)?.text =
            if (isBangla) "ক্ষতিকর অ্যাপ ব্লক করা হয়েছে" else "HARMFUL APP BLOCKED"
        findViewById<TextView>(R.id.tvDesc)?.text = if (isBangla)
            "এই অ্যাপটিতে ক্ষতিকর কনটেন্ট রয়েছে। অনুগ্রহ করে অ্যাপটি আনইনস্টল করুন।"
        else
            "This app contains harmful content. Please uninstall it."
        findViewById<TextView>(R.id.tvPkg)?.text = appName

        try { SoundHelper.playBlockSound(this) } catch (_: Exception) {}

        val tvTimer = findViewById<TextView>(R.id.tvTimer)
        val btnClose = findViewById<LinearLayout>(R.id.btnClose)
        val tvCloseLabel = findViewById<TextView>(R.id.tvCloseLabel)
        val btnUninstall = findViewById<LinearLayout>(R.id.btnUninstall)

        fun setButtonsLocked(locked: Boolean) {
            btnClose?.apply {
                alpha = if (locked) 0.4f else 1f
                isEnabled = !locked
                isClickable = !locked
                isFocusable = !locked
                isFocusableInTouchMode = !locked
                if (locked) clearFocus()
            }
            btnUninstall?.apply {
                alpha = if (locked) 0.55f else 1f
                isEnabled = !locked
                isClickable = !locked
            }
        }

        val nowElapsed = SystemClock.elapsedRealtime()
        if (activeDeadlineElapsedMs <= nowElapsed) {
            val duration = BlockTimerManager.getNextBlockDuration(this).coerceAtLeast(1)
            blockDurationMs = duration * 1000L
            activeDeadlineElapsedMs = nowElapsed + blockDurationMs
        } else {
            blockDurationMs = (activeDeadlineElapsedMs - nowElapsed).coerceAtLeast(1_000L)
        }

        done = false
        setButtonsLocked(true)
        TouchShield.show(this, this, touchShieldMaxMs())

        countDown = object : CountDownTimer(blockDurationMs, 250L) {
            override fun onTick(msLeft: Long) {
                val rem = activeDeadlineElapsedMs - SystemClock.elapsedRealtime()
                if (rem <= 0L) {
                    onFinish()
                    return
                }
                val sec = ((rem + 999L) / 1000L).toInt().coerceAtLeast(1)
                tvTimer?.text = "${sec}s"
                tvCloseLabel?.text = if (isBangla) "অপেক্ষা করুন (${sec}s)" else "PLEASE WAIT (${sec}s)"
                setButtonsLocked(true)
            }

            override fun onFinish() {
                if (done || isFinishing || isDestroyed) return
                done = true
                activeDeadlineElapsedMs = 0L
                releaseGlobalLock()
                tvTimer?.text = if (isBangla) "প্রস্তুত" else "READY"
                tvCloseLabel?.text = if (isBangla) "বন্ধ করুন ও হোমে যান" else "CLOSE & EXIT"
                setButtonsLocked(false)
                TouchShield.hide(this@HarmfulAppBlockActivity)
                TouchShield.hideEdges(this@HarmfulAppBlockActivity)
            }
        }.start()

        btnUninstall?.setOnClickListener {
            if (!done || blockedPkg.isBlank()) return@setOnClickListener
            try {
                startActivityAllowLeave(Intent(Intent.ACTION_DELETE).apply {
                    data = Uri.parse("package:$blockedPkg")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            } catch (_: Exception) {}
        }

        btnClose?.setOnClickListener {
            if (!done) return@setOnClickListener
            finishAndGoHome()
        }
    }

    private fun finishAndGoHome() {
        done = true
        activeDeadlineElapsedMs = 0L
        releaseGlobalLock()
        TouchShield.hide(this)
        TouchShield.hideEdges(this)
        try {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            if (blockedPkg.isNotEmpty() && blockedPkg != "unknown") {
                @Suppress("DEPRECATION")
                am.killBackgroundProcesses(blockedPkg)
            }
        } catch (_: Exception) {}
        try {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            startActivityAllowLeave(homeIntent)
        } catch (_: Exception) {}
        finishAndRemoveTask()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (done) finishAndGoHome()
    }

    override fun onDestroy() {
        isShowing = false
        countDown?.cancel()
        TouchShield.hide(this)
        TouchShield.hideEdges(this)
        BlockScreenHelper.closeOverlay()
        if (done) {
            activeDeadlineElapsedMs = 0L
        }
        super.onDestroy()
    }
}
