/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Full-focus joyful Trophy Unlock Celebration dialog.
 * Plays TrophyCelebrationView confetti burst, harmonic celebration chime,
 * subtle haptic pulse, and links directly to the Certificate Generator.
 */
object MilestoneUnlockDialog {

    @Volatile
    private var isShowingNow: Boolean = false

    fun showQueue(activity: Activity, rewards: List<RewardInfo>) {
        if (rewards.isEmpty() || activity.isFinishing || activity.isDestroyed) return
        if (isShowingNow) return
        showAt(activity, rewards, 0, markAsCelebrated = true)
    }

    fun showReplay(activity: Activity, reward: RewardInfo) {
        if (activity.isFinishing || activity.isDestroyed) return
        if (isShowingNow) return
        showAt(activity, listOf(reward), 0, markAsCelebrated = false)
    }

    private fun showAt(
        activity: Activity,
        rewards: List<RewardInfo>,
        index: Int,
        markAsCelebrated: Boolean
    ) {
        if (index >= rewards.size || activity.isFinishing || activity.isDestroyed) {
            isShowingNow = false
            return
        }
        val reward = rewards[index]
        val isBn = try { LanguageManager.isBangla(activity) } catch (_: Exception) { false }
        val dp = activity.resources.displayMetrics.density
        fun d(v: Int): Int = (v * dp).toInt()

        isShowingNow = true
        if (markAsCelebrated) {
            RewardManager.markCelebrated(activity, reward.milestone.days)
        }

        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(false)

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(d(22), d(20), d(22), d(22))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF0E261C.toInt(), 0xFF07120D.toInt())
            ).apply {
                cornerRadius = d(24).toFloat()
                setStroke(d(2), reward.tier.accentColor)
            }
        }

        // Top celebration eyebrow + replay audio button row
        val headerRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val tvHeader = TextView(activity).apply {
            text = if (markAsCelebrated) {
                if (isBn) "নতুন মাইলস্টোন অর্জিত!" else "NEW MILESTONE UNLOCKED!"
            } else {
                if (isBn) "অর্জিত ট্রফি" else "TROPHY SHOWCASE"
            }
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFF00E676.toInt())
            letterSpacing = 0.08f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val btnReplay = TextView(activity).apply {
            text = if (isBn) "↺ রিপ্লে" else "↺ Replay"
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFFFFE57F.toInt())
            setPadding(d(10), d(5), d(10), d(5))
            background = GradientDrawable().apply {
                cornerRadius = d(12).toFloat()
                setColor(0x22FFC107)
                setStroke(d(1), 0x66FFC107)
            }
        }
        headerRow.addView(tvHeader)
        headerRow.addView(btnReplay)
        root.addView(headerRow)

        // Trophy Celebration Canvas View
        val trophyView = TrophyCelebrationView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                d(210)
            ).apply { topMargin = d(4) }
        }
        root.addView(trophyView)

        // Tier label chip
        val tvTier = TextView(activity).apply {
            text = "${if (isBn) reward.tier.labelBn else reward.tier.labelEn} • ${reward.milestone.days} ${if (isBn) "দিন" else if (reward.milestone.days == 1) "DAY" else "DAYS"}"
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(reward.tier.accentColor)
            letterSpacing = 0.10f
            setPadding(d(14), d(5), d(14), d(5))
            background = GradientDrawable().apply {
                cornerRadius = d(20).toFloat()
                setColor(0x22FFFFFF)
                setStroke(d(1), reward.tier.accentColor)
            }
        }
        root.addView(tvTier)

        // Reward Title
        val tvTitle = TextView(activity).apply {
            text = reward.title(isBn)
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = d(10) }
        }
        root.addView(tvTitle)

        // Honorific Rank
        val tvRank = TextView(activity).apply {
            text = reward.rank(isBn)
            textSize = 13f
            setTextColor(0xFFFFD54F.toInt())
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = d(2) }
        }
        root.addView(tvRank)

        // Motivational message
        val tvMsg = TextView(activity).apply {
            text = reward.message(isBn)
            textSize = 12.5f
            setTextColor(0xFFB7C9C0.toInt())
            gravity = Gravity.CENTER
            setLineSpacing(d(3).toFloat(), 1f)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = d(10)
                bottomMargin = d(6)
            }
        }
        root.addView(tvMsg)

        // Earned date
        if (reward.unlockedAt > 0L) {
            val tvDate = TextView(activity).apply {
                val formatted = RewardManager.formatDate(reward.unlockedAt, isBn)
                text = if (isBn) "অর্জনের তারিখ: $formatted" else "Unlocked on $formatted"
                textSize = 11f
                setTextColor(0xFF7B9488.toInt())
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = d(16) }
            }
            root.addView(tvDate)
        }

        // Action Buttons
        val btnCert = TextView(activity).apply {
            text = if (isBn) "সার্টিফিকেট তৈরি করুন" else "Generate Certificate"
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFF06150E.toInt())
            gravity = Gravity.CENTER
            setPadding(d(16), d(13), d(16), d(13))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xFFFFD54F.toInt(), 0xFFFFB300.toInt())
            ).apply {
                cornerRadius = d(14).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = d(10) }
        }
        root.addView(btnCert)

        val btnCollect = TextView(activity).apply {
            val hasNext = index + 1 < rewards.size
            text = when {
                hasNext && isBn -> "পরবর্তী পুরস্কার (${index + 2}/${rewards.size})"
                hasNext -> "Next Reward (${index + 2}/${rewards.size})"
                isBn -> "পুরস্কার গ্রহণ করুন"
                else -> "Collect Reward"
            }
            textSize = 13.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFF00E676.toInt())
            gravity = Gravity.CENTER
            setPadding(d(16), d(12), d(16), d(12))
            background = GradientDrawable().apply {
                cornerRadius = d(14).toFloat()
                setColor(0x1E00E676)
                setStroke(d(1), 0xAA00E676.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        root.addView(btnCollect)

        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(
                (activity.resources.displayMetrics.widthPixels * 0.90f).toInt(),
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setDimAmount(0.78f)
        }

        val triggerCelebration = {
            trophyView.playCelebration("${reward.milestone.days}D", reward.tier.accentColor)
            SoundHelper.playCelebrationSound(activity)
            playJoyfulHaptic(activity)
        }

        btnReplay.setOnClickListener { triggerCelebration() }

        var advancingToNext = false

        btnCert.setOnClickListener {
            advancingToNext = false
            dialog.dismiss()
            try {
                val intent = Intent(activity, CertificateActivity::class.java).apply {
                    putExtra(CertificateActivity.EXTRA_MILESTONE_DAYS, reward.milestone.days)
                }
                activity.startActivity(intent)
            } catch (_: Exception) {}
        }

        btnCollect.setOnClickListener {
            val hasNext = index + 1 < rewards.size
            advancingToNext = hasNext
            dialog.dismiss()
            if (hasNext) {
                activity.window.decorView.postDelayed({
                    showAt(activity, rewards, index + 1, markAsCelebrated)
                }, 180L)
            }
        }

        dialog.setOnDismissListener {
            trophyView.stopAnimation()
            if (!advancingToNext) {
                isShowingNow = false
            }
        }

        // Card pop-in entrance
        root.scaleX = 0.85f
        root.scaleY = 0.85f
        root.alpha = 0f

        try {
            dialog.show()
            root.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(420L)
                .setInterpolator(OvershootInterpolator(1.25f))
                .start()
            root.postDelayed({ triggerCelebration() }, 120L)
        } catch (_: Exception) {
            isShowingNow = false
        }
    }

    private fun playJoyfulHaptic(ctx: Context) {
        try {
            val pattern = longArrayOf(0, 45, 55, 90)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                v?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            }
        } catch (_: Exception) {}
    }
}
