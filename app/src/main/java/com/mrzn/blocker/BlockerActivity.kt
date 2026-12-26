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
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.CountDownTimer
import android.os.SystemClock
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class BlockerActivity : LockedPageActivity() {

    companion object {
        @Volatile var isShowing = false
        @Volatile var activeDeadlineElapsedMs = 0L
        @Volatile private var pendingPreview: Bitmap? = null

        fun setPendingPreview(bmp: Bitmap?) {
            if (bmp == null || bmp.isRecycled) return
            val safeCopy = try {
                bmp.copy(Bitmap.Config.ARGB_8888, false)
            } catch (_: Exception) {
                null
            }
            pendingPreview = safeCopy ?: bmp
        }
    }

    private var countDown: CountDownTimer? = null
    private var canClose = false
    private var blockDurationMs = 9_000L
    private var blockedPkg = ""

    override fun isPageUnlocked(): Boolean = canClose
    override fun touchShieldMaxMs(): Long {
        val rem = (activeDeadlineElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(blockDurationMs)
        return rem + 5_000L
    }

    private fun t(bn: String, en: String, hi: String = en) = LanguageManager.pick(this, bn, en, hi)

    private lateinit var tvTimer: TextView
    private lateinit var tvMessage: TextView
    private lateinit var btnGoBack: LinearLayout
    private lateinit var tvGoBackLabel: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isShowing = true
        if (intent?.action == "DISMISS") {
            canClose = true
            activeDeadlineElapsedMs = 0L
            finishAndGoHome()
            return
        }

        setContentView(R.layout.activity_blocker)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        BlockerAccessibilityService.isBlocking = true

        try {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                )
        } catch (_: Exception) {}

        val score = intent?.getFloatExtra("score", 0f) ?: 0f
        blockedPkg = intent?.getStringExtra("pkg") ?: ForegroundApp.get(this)

        tvTimer = findViewById(R.id.tvTimer)
        tvMessage = findViewById(R.id.tvMessage)
        btnGoBack = findViewById(R.id.btnGoBack)
        tvGoBackLabel = findViewById(R.id.tvGoBackLabel)

        // Ensure timer and status message are visible (layout starts them at alpha 0.0)
        tvTimer.alpha = 1f
        tvMessage.alpha = 1f

        setupBlockedPreview()
        setupClassScores(score)

        try {
            findViewById<View>(R.id.phaseScanning)?.visibility = View.GONE
            findViewById<View>(R.id.phaseBlocked)?.visibility = View.VISIBLE
        } catch (_: Exception) {}

        fun setButtonLocked(locked: Boolean) {
            btnGoBack.alpha = if (locked) 0.4f else 1f
            btnGoBack.isEnabled = !locked
            btnGoBack.isClickable = !locked
            btnGoBack.isLongClickable = !locked
            btnGoBack.isFocusable = !locked
            btnGoBack.isFocusableInTouchMode = !locked
            if (locked) btnGoBack.clearFocus()
        }

        val cfg = NsfwConfig.get(this)
        val nowElapsed = SystemClock.elapsedRealtime()
        val isFreshBlock = cfg.testFastBlockPage || activeDeadlineElapsedMs <= nowElapsed
        if (cfg.testFastBlockPage) {
            blockDurationMs = 2_000L
            activeDeadlineElapsedMs = nowElapsed + blockDurationMs
        } else if (activeDeadlineElapsedMs <= nowElapsed) {
            val duration = BlockTimerManager.getNextBlockDuration(this).coerceAtLeast(1)
            blockDurationMs = duration * 1000L
            activeDeadlineElapsedMs = nowElapsed + blockDurationMs
        } else {
            blockDurationMs = (activeDeadlineElapsedMs - nowElapsed).coerceAtLeast(1_000L)
        }

        if (isFreshBlock) {
            try { SoundHelper.playBlockSound(this) } catch (_: Exception) {}
        }

        canClose = false
        setButtonLocked(true)
        tvMessage.text = t(
            "মনোযোগ ধরে রাখুন। কিছুক্ষণ পর ফিরে যেতে পারবেন।",
            "Please stay focused. You can go back shortly.",
            "ध्यान केंद्रित रखें। कुछ देर बाद आप वापस जा सकते हैं।"
        )
        val initSec = ((blockDurationMs + 999L) / 1000L).toInt().coerceAtLeast(1)
        tvTimer.text = "${initSec}s"
        tvGoBackLabel.text = t("ফিরে যান (${initSec}s)", "GO BACK (${initSec}s)", "वापस जाएँ (${initSec}s)")
        registerGlobalLock()
        TouchShield.show(this, this, touchShieldMaxMs())
        TouchShield.showEdges(this, this)

        countDown = object : CountDownTimer(blockDurationMs, 250L) {
            override fun onTick(msLeft: Long) {
                val rem = activeDeadlineElapsedMs - SystemClock.elapsedRealtime()
                if (rem <= 0L) {
                    onFinish()
                    return
                }
                val sec = ((rem + 999L) / 1000L).toInt().coerceAtLeast(1)
                tvTimer.text = "${sec}s"
                tvGoBackLabel.text = t("ফিরে যান (${sec}s)", "GO BACK (${sec}s)", "वापस जाएँ (${sec}s)")
                setButtonLocked(true)
                registerGlobalLock()
                TouchShield.show(this@BlockerActivity, this@BlockerActivity, touchShieldMaxMs())
                TouchShield.showEdges(this@BlockerActivity, this@BlockerActivity)
            }

            override fun onFinish() {
                canClose = true
                activeDeadlineElapsedMs = 0L
                releaseGlobalLock()
                tvTimer.text = t("প্রস্তুত", "Ready", "तैयार")
                setButtonLocked(false)
                tvGoBackLabel.text = t("ফিরে যান", "GO BACK", "वापस जाएँ")
                tvMessage.text = t(
                    "এখন ফিরে যেতে পারেন। দৃঢ় থাকুন।",
                    "You can now go back. Stay strong.",
                    "अब आप वापस जा सकते हैं। मज़बूत रहें।"
                )
                TouchShield.hide(this@BlockerActivity)
                TouchShield.hideEdges(this@BlockerActivity)
            }
        }.start()

        btnGoBack.setOnClickListener {
            if (canClose) {
                finishAndGoHome()
            }
        }
    }

    /**
     * Renders the exact frame that triggered the block inside @id/ivBlockerThumb,
     * heavily blurred/censored so the blocked visual can be verified safely without exposure.
     */
    private fun setupBlockedPreview() {
        val iv = findViewById<ImageView>(R.id.ivBlockerThumb) ?: return
        try {
            val dp = resources.displayMetrics.density
            (iv.parent as? View)?.let { card ->
                card.background = GradientDrawable().apply {
                    setColor(Color.parseColor("#2A0F0E"))
                    setStroke((1.5f * dp).toInt().coerceAtLeast(1), Color.parseColor("#FF2E54"))
                    cornerRadius = 10f * dp
                }
                card.setPadding((2 * dp).toInt(), (2 * dp).toInt(), (2 * dp).toInt(), (2 * dp).toInt())
            }
        } catch (_: Exception) {}

        val raw = pendingPreview?.takeIf { !it.isRecycled }
            ?: try {
                LogStore.all().lastOrNull {
                    it.reasons == "CONFIRMED" && it.thumbnail != null && !it.thumbnail.isRecycled
                }?.thumbnail
            } catch (_: Exception) {
                null
            }
        if (raw == null || raw.isRecycled) return

        val blurred = createBlurredPreview(raw)
        iv.scaleType = ImageView.ScaleType.FIT_CENTER
        iv.setImageBitmap(blurred)
        findViewById<TextView>(R.id.tvBlockerLabel)?.text =
            t("NSFW · ব্লার", "NSFW · BLURRED", "NSFW · धुंधला")
    }

    private fun createBlurredPreview(src: Bitmap): Bitmap {
        return try {
            val w = 36
            val h = (src.height * w / src.width.toFloat()).toInt().coerceIn(20, 96)
            val tiny = Bitmap.createScaledBitmap(src, w, h, true)
            val mid = Bitmap.createScaledBitmap(tiny, w * 4, h * 4, true)
            val out = Bitmap.createScaledBitmap(mid, w * 10, h * 10, true)
            if (tiny !== src && !tiny.isRecycled) try { tiny.recycle() } catch (_: Exception) {}
            if (mid !== out && mid !== src && !mid.isRecycled) try { mid.recycle() } catch (_: Exception) {}
            out
        } catch (_: Exception) {
            src
        }
    }

    private fun finishAndGoHome() {
        canClose = true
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

        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        startActivityAllowLeave(homeIntent)
        finishAndRemoveTask()
    }

    private fun setupClassScores(score: Float) {
        val classNames = listOf("Porn", "Sexy", "Hentai", "Drawings", "Neutral")
        val scores = intent?.getFloatArrayExtra("scores")
            ?: floatArrayOf(score, score * 0.15f, score * 0.05f, 0.02f, 0.01f)
        findViewById<TextView>(R.id.tvScoreInfo)?.text =
            "Confidence: %.1f%%".format(score * 100f)
        val container = findViewById<LinearLayout>(R.id.classContainer) ?: return
        scores.forEachIndexed { i, s ->
            val row = layoutInflater.inflate(R.layout.item_class_score, container, false)
            row.findViewById<TextView>(R.id.tvClassName).text =
                classNames.getOrElse(i) { "Class $i" }
            row.findViewById<TextView>(R.id.tvClassScore).text = "%.2f".format(s)
            val fill = row.findViewById<View>(R.id.barFill)
            val track = row.findViewById<View>(R.id.barTrack)
            fill.post {
                val pct = (s * 100).toInt().coerceIn(0, 100)
                val params = fill.layoutParams
                params.width = track.width * pct / 100
                fill.layoutParams = params
            }
            container.addView(row)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == "DISMISS") {
            canClose = true
            activeDeadlineElapsedMs = 0L
            finishAndGoHome()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (canClose) finishAndGoHome()
    }

    override fun onDestroy() {
        isShowing = false
        countDown?.cancel()
        TouchShield.hide(this)
        TouchShield.hideEdges(this)
        if (canClose) {
            if (!isRecoveringFullscreen()) SoundHelper.stop()
            activeDeadlineElapsedMs = 0L
            BlockerAccessibilityService.isBlocking = false
        } else if (activeDeadlineElapsedMs <= SystemClock.elapsedRealtime()) {
            BlockerAccessibilityService.isBlocking = false
        }
        super.onDestroy()
    }
}
