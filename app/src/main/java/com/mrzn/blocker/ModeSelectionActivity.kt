/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class ModeSelectionActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_mode_selection)

        val cardEasy = findViewById<LinearLayout>(R.id.cardEasy)
        val cardHard = findViewById<LinearLayout>(R.id.cardHard)
        val cardExtra = findViewById<LinearLayout>(R.id.cardExtra)
        val tvTitle = findViewById<TextView>(R.id.tvModeTitle)
        val tvSubtitle = findViewById<TextView>(R.id.tvModeSubtitle)
        val tvWarning = findViewById<TextView>(R.id.tvModeWarning)

        tvTitle.text = "Choose Protection Level"
        tvSubtitle.text = "আপনার সুরক্ষার মাত্রা বেছে নিন"
        tvWarning.text = "You can upgrade anytime, but cannot downgrade"

        findViewById<View>(R.id.btnBack)?.setOnClickListener { finish() }

        cardEasy.setOnClickListener { selectMode(ModeManager.MODE_EASY) }
        cardHard.setOnClickListener { selectMode(ModeManager.MODE_HARD) }
        cardExtra.setOnClickListener {
            if (ModeManager.isDeviceOwner(this)) {
                selectMode(ModeManager.MODE_EXTRA)
            } else {
                showExtraHardAdbDialog()
            }
        }
    }

    private fun showExtraHardAdbDialog() {
        val isBn = LanguageManager.isBangla(this)
        val cmd = "adb shell dpm set-device-owner com.mrzn.blocker/.MyDeviceAdminReceiver"
        AlertDialog.Builder(this)
            .setTitle(if (isBn) "Extra Hard Mode (ADB প্রয়োজন)" else "Extra Hard Mode (ADB Required)")
            .setMessage(
                if (isBn) {
                    "Extra Hard Mode চালু করতে কম্পিউটার দিয়ে নিচের ADB কমান্ডটি চালাতে হবে:\n\n$cmd\n\nকম্পিউটার না থাকলে এখন Hard Mode নির্বাচন করুন।"
                } else {
                    "Extra Hard Mode requires running this ADB command from a computer:\n\n$cmd\n\nIf you don't have a computer, choose Hard Mode instead."
                }
            )
            .setPositiveButton(if (isBn) "Hard Mode নির্বাচন করুন" else "Choose Hard Mode") { _, _ ->
                selectMode(ModeManager.MODE_HARD)
            }
            .setNeutralButton(if (isBn) "Copy Command" else "Copy Command") { _, _ ->
                val cm = getSystemService(ClipboardManager::class.java)
                cm?.setPrimaryClip(ClipData.newPlainText("ADB", cmd))
                Toast.makeText(this, if (isBn) "কমান্ড কপি হয়েছে" else "Command copied!", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(if (isBn) "বন্ধ করুন" else "Close", null)
            .show()
    }

    private fun selectMode(mode: String) {
        PermissionFlow.begin()
        ProtectionOffActivity.grantSettingsWindow(180_000L)
        ModeManager.setMode(this, mode)
        getSharedPreferences("mrzn_settings", MODE_PRIVATE)
            .edit().putBoolean("setup_done", false).apply()
        startActivity(Intent(this, SetupActivity::class.java))
    }
}
