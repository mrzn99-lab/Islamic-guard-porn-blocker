/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback

class GamblingBlockActivity : LockedPageActivity() {

    companion object {
        @Volatile var isShowing = false
        @Volatile var isFinished = false
    }

    private var pkgToKill = ""
    private var countDown: CountDownTimer? = null
    private var canClose = false
    override fun isPageUnlocked(): Boolean = canClose

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.action == "DISMISS") {
            finish()
            return
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (canClose) finish()
            }
        })

        setContentView(R.layout.activity_gambling_block)
        isShowing = true
        isFinished = false
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        applyImmersiveMode()

        pkgToKill = intent?.getStringExtra("pkg") ?: ""

        val appName = try {
            val pm = packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkgToKill, 0)).toString()
        } catch (_: Exception) { pkgToKill }

        findViewById<TextView>(R.id.tvTitle)?.text = "GAMBLING APP BLOCKED"
        findViewById<TextView>(R.id.tvDesc)?.text = "This app is harmful. Please uninstall it to continue."
        findViewById<TextView>(R.id.tvPkg)?.text = appName

        findViewById<LinearLayout>(R.id.btnUninstall)?.setOnClickListener {
            try {
                startActivityAllowLeave(Intent(Intent.ACTION_DELETE).apply {
                    data = Uri.parse("package:$pkgToKill")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            } catch (_: Exception) {}
        }

        val duration = BlockTimerManager.getNextBlockDuration(this)
        val totalMs = duration * 1000L
        val tvTimer = findViewById<TextView>(R.id.tvTimer)
        val btnClose = findViewById<LinearLayout>(R.id.btnClose)
        val tvCloseLabel = findViewById<TextView>(R.id.tvCloseLabel)

        btnClose?.alpha = 0.4f
        countDown = object : CountDownTimer(totalMs, 1000L) {
            override fun onTick(msLeft: Long) {
                val sec = (msLeft / 1000).toInt() + 1
                tvTimer?.text = "$sec"
                tvCloseLabel?.text = "CLOSE (${sec}s)"
            }

            override fun onFinish() {
                canClose = true
                btnClose?.alpha = 1f
                tvCloseLabel?.text = "CLOSE"
            }
        }.start()

        btnClose?.setOnClickListener {
            if (canClose) {
                try {
                    startActivity(Intent(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_HOME)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                } catch (_: Exception) {}
                finish()
            }
        }

        BlockScreenHelper.setup(this, totalMs) {
            finish()
        }
    }

    private fun applyImmersiveMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                window.insetsController?.let { ic ->
                    ic.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    ic.hide(WindowInsets.Type.systemBars())
                }
            } catch (_: Exception) {}
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isShowing = false
        isFinished = true
        countDown?.cancel()
        BlockScreenHelper.closeOverlay()
    }
}
