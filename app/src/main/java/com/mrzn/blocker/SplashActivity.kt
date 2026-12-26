/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.animation.ObjectAnimator
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashCatcher.install(this)

        try {
            setContentView(R.layout.activity_splash)

            val icon = findViewById<ImageView>(R.id.splashIcon)
            val glow = findViewById<ImageView>(R.id.splashGlow)
            val title = findViewById<TextView>(R.id.splashTitle)
            val subtitle = findViewById<TextView>(R.id.splashSubtitle)
            val progress = findViewById<ProgressBar>(R.id.splashProgress)
            val status = findViewById<TextView>(R.id.splashStatus)
            val particles = findViewById<ParticleView>(R.id.splashParticles)

            icon.alpha = 0f
            icon.scaleX = 0.3f
            icon.scaleY = 0.3f
            glow.alpha = 0f
            title.alpha = 0f
            subtitle.alpha = 0f
            status.alpha = 0f
            progress.alpha = 0f

            // 1. Glow fade in
            glow.animate().alpha(0.55f).setDuration(500).start()

            // Slow rotate on glow
            ObjectAnimator.ofFloat(glow, "rotation", 0f, 360f).apply {
                duration = 8000
                start()
            }

            // 2. Icon scale-in
            icon.animate()
                .alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(700)
                .setInterpolator(DecelerateInterpolator())
                .start()

            // 3. Particle burst at ~700ms
            Handler(Looper.getMainLooper()).postDelayed({
                particles.burst(18)
            }, 700L)

            // 4. Text fade in
            Handler(Looper.getMainLooper()).postDelayed({
                title.animate().alpha(1f).translationY(0f).setDuration(400).start()
                subtitle.animate().alpha(1f).setDuration(400).start()
                status.animate().alpha(1f).setDuration(400).start()
                progress.animate().alpha(1f).setDuration(400).start()
            }, 500)

            // Progress bar
            ObjectAnimator.ofInt(progress, "progress", 0, 100)
                .setDuration(2200).start()

            // 5. If previous run crashed, show copyable crash details before proceeding
            val lastCrash = CrashCatcher.getLast(this)
            if (!lastCrash.isNullOrBlank()) {
                Handler(Looper.getMainLooper()).postDelayed({
                    if (!isFinishing && !isDestroyed) {
                        showLastCrashDialog(lastCrash)
                    }
                }, 400L)
            } else {
                Handler(Looper.getMainLooper()).postDelayed({
                    launchNext()
                }, 2500)
            }
        } catch (e: Exception) {
            AppLog.e("SPLASH", "onCreate fail", e)
            finish()
        }
    }

    private fun showLastCrashDialog(log: String) {
        try {
            val tv = TextView(this).apply {
                text = log.take(3500)
                textSize = 11f
                typeface = android.graphics.Typeface.MONOSPACE
                setTextColor(0xFFE6FFF2.toInt())
                setTextIsSelectable(true)
                val pad = (16 * resources.displayMetrics.density).toInt()
                setPadding(pad, pad / 2, pad, pad / 2)
            }
            val scroll = android.widget.ScrollView(this).apply {
                setBackgroundColor(0xFF0A1410.toInt())
                addView(tv)
            }
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Previous Crash Log")
                .setView(scroll)
                .setCancelable(false)
                .setPositiveButton("Copy & Continue") { _, _ ->
                    try {
                        val cm = getSystemService(CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                        cm?.setPrimaryClip(android.content.ClipData.newPlainText("IslamicGuardCrash", log))
                        android.widget.Toast.makeText(this, "Crash log copied", android.widget.Toast.LENGTH_SHORT).show()
                    } catch (_: Throwable) {}
                    CrashCatcher.clear(this)
                    launchNext()
                }
                .setNegativeButton("Clear & Continue") { _, _ ->
                    CrashCatcher.clear(this)
                    launchNext()
                }
                .show()
        } catch (_: Throwable) {
            CrashCatcher.clear(this)
            launchNext()
        }
    }

    private fun launchNext() {
        try {
            // Rescue users stuck in Extra Hard Mode without ADB Device Owner
            val rescued = ModeManager.revertExtraToHardIfNotOwner(this)
            val prefs = getSharedPreferences("mrzn_settings", MODE_PRIVATE)
            var setupDone = prefs.getBoolean("setup_done", false)
            val permsOk = PermissionHelper.allCriticalOk(this)
            val adminOk = ModeManager.getMode(this) == ModeManager.MODE_EASY ||
                PermissionHelper.isAdminActive(this)

            if (rescued && permsOk && adminOk) {
                prefs.edit().putBoolean("setup_done", true).apply()
                setupDone = true
            }

            val next = when {
                !LanguageManager.isSelected(this) -> LanguageSelectionActivity::class.java
                !ModeManager.isSelected(this) -> ModeSelectionActivity::class.java
                !setupDone || !permsOk -> SetupActivity::class.java
                else -> MainActivity::class.java
            }
            startActivity(Intent(this, next))
            finish()
        } catch (e: Exception) {
            AppLog.e("SPLASH", "launchNext fail", e)
            finish()
        }
    }
}
