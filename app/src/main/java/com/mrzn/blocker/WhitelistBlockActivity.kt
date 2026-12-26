/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog

class WhitelistBlockActivity : LockedPageActivity() {

    companion object {
        @Volatile var isShowing = false
        @Volatile var activeBlockedPkg = ""
    }

    private var done = false
    private var currentPkg = ""
    override fun isPageUnlocked(): Boolean = done
    override fun edgesOnly(): Boolean = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try {
            if (intent?.action == "DISMISS") { finish(); return }
            currentPkg = intent?.getStringExtra("pkg") ?: ""
            if (BlockerAccessibilityService.isCriticalSettingsOrSystemPkg(this, currentPkg)) {
                done = true
                releaseGlobalLock()
                finish()
                return
            }
            activeBlockedPkg = currentPkg
            isShowing = true
            setContentView(R.layout.activity_whitelist_block)
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

            val pkg = currentPkg
            val timerExceeded = intent?.getBooleanExtra("timer_exceeded", false) == true
            val usedMin = intent?.getIntExtra("used_min", 0) ?: 0
            val limitMin = intent?.getIntExtra("limit_min", 0) ?: 0
            val pm = packageManager

            val appName = try {
                val ai = pm.getApplicationInfo(pkg, 0)
                pm.getApplicationLabel(ai).toString()
            } catch (_: Exception) { "App" }

            findViewById<TextView>(R.id.tvBlockedName)?.text = appName
            findViewById<TextView>(R.id.tvBlockedPkg)?.text = pkg

            if (timerExceeded) {
                findViewById<TextView>(R.id.tvTitle)?.text = LanguageManager.pick(
                    this, "সময় শেষ", "DAILY LIMIT REACHED", "दैनिक समय समाप्त"
                )
                findViewById<TextView>(R.id.tvSubtitle)?.text = LanguageManager.pick(
                    this,
                    "আজকের দৈনিক টাইমার ($usedMin/$limitMin মিনিট) শেষ হয়ে গেছে",
                    "Today's limit (${usedMin}m / ${limitMin}m) has ended",
                    "आज की दैनिक सीमा ($usedMin/$limitMin मिनट) पूरी हो गई है"
                )
            } else {
                findViewById<TextView>(R.id.tvTitle)?.text =
                    if (LanguageManager.isBangla(this)) "অ্যাপ ব্লকড" else "APP BLOCKED"
                findViewById<TextView>(R.id.tvSubtitle)?.text =
                    if (LanguageManager.isBangla(this)) "এই অ্যাপটি ব্লক করা হয়েছে" else "This app is blocked by Islamic Guard"
            }

            try {
                val ai = pm.getApplicationInfo(pkg, 0)
                findViewById<ImageView>(R.id.ivBlockedIcon)
                    ?.setImageDrawable(pm.getApplicationIcon(ai))
            } catch (_: Exception) {}

            findViewById<TextView>(R.id.tvTimer)?.let { tv ->
                tv.text = ""
                if (timerExceeded) {
                    M3IconHelper.setLeadingIcon(tv, R.drawable.ic_m3_timer, 0xFFFF5252.toInt(), 20, 0)
                } else {
                    M3IconHelper.clearIcons(tv)
                }
            }

            val btn = findViewById<LinearLayout>(R.id.btnClose)
            btn?.alpha = 1f
            btn?.setOnClickListener { goHome() }

            // Add Trusted Person PIN unlock / +15m action button cleanly inside the layout container
            if (pkg.isNotEmpty() && btn?.parent is LinearLayout) {
                val parent = btn.parent as LinearLayout
                val dp = resources.displayMetrics.density
                val pinBtn = TextView(this).apply {
                    text = LanguageManager.pick(
                        this@WhitelistBlockActivity,
                        "PIN / পাসওয়ার্ড দিয়ে আনলক (+১৫ মিনিট)",
                        "Unlock with PIN / Password (+15 Min)",
                        "PIN / पासवर्ड से अनलॉक (+15 मिनट)"
                    )
                    setTextColor(0xFF00E5FF.toInt())
                    textSize = 13f
                    gravity = Gravity.CENTER
                    M3IconHelper.setLeadingIcon(this, R.drawable.ic_m3_lock, 0xFF00E5FF.toInt(), 16, 6)
                    setPadding((16 * dp).toInt(), (14 * dp).toInt(), (16 * dp).toInt(), (14 * dp).toInt())
                    val lp = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (12 * dp).toInt() }
                    layoutParams = lp
                    setOnClickListener {
                        handlePinUnlock(pkg, timerExceeded)
                    }
                }
                parent.addView(pinBtn)
            }
        } catch (_: Exception) { finish() }
    }

    private fun handlePinUnlock(pkg: String, timerExceeded: Boolean) {
        TrustedPinDialogs.requirePinOrPassword(this) {
            if (timerExceeded) {
                val items = arrayOf(
                    LanguageManager.pick(this, "+১৫ মিনিট বাড়ান", "Add +15 minutes", "+15 मिनट बढ़ाएँ"),
                    LanguageManager.pick(this, "+৩০ মিনিট বাড়ান", "Add +30 minutes", "+30 मिनट बढ़ाएँ"),
                    LanguageManager.pick(this, "আজকের জন্য আনলক করুন", "Unlock for today", "आज के लिए अनलॉक करें")
                )
                AlertDialog.Builder(this)
                    .setIcon(M3IconHelper.tintedDrawable(this, R.drawable.ic_m3_lock_open, 0xFF00E676.toInt(), 24))
                    .setTitle(LanguageManager.pick(this, "অনুমতি দিন", "Grant Access", "अनुमति दें"))
                    .setItems(items) { _, which ->
                        when (which) {
                            0 -> AppTimerManager.grantBonusMinutes(this, pkg, 15)
                            1 -> AppTimerManager.grantBonusMinutes(this, pkg, 30)
                            else -> AppTimerManager.unlockForToday(this, pkg)
                        }
                        Toast.makeText(
                            this,
                            LanguageManager.pick(this, "অ্যাপ আনলক হয়েছে", "Access granted", "एक्सेस मिल गया"),
                            Toast.LENGTH_SHORT
                        ).show()
                        done = true
                        finish()
                    }
                    .show()
            } else {
                BlockedAppsManager.setBlocked(this, pkg, false)
                Toast.makeText(
                    this,
                    LanguageManager.pick(this, "অ্যাপ আনলক হয়েছে", "App unblocked", "ऐप अनब्लॉक हुआ"),
                    Toast.LENGTH_SHORT
                ).show()
                done = true
                finish()
            }
        }
    }

    private fun goHome() {
        done = true
        isShowing = false
        activeBlockedPkg = ""
        releaseGlobalLock()
        try {
            startActivityAllowLeave(Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            })
        } catch (_: Exception) {}
        finishAndRemoveTask()
    }

    override fun onResume() {
        super.onResume()
        if (!done) {
            isShowing = true
            activeBlockedPkg = currentPkg
        }
    }

    override fun onPause() {
        isShowing = false
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { goHome() }

    override fun onDestroy() {
        isShowing = false
        if (activeBlockedPkg == currentPkg) activeBlockedPkg = ""
        super.onDestroy()
    }
}
