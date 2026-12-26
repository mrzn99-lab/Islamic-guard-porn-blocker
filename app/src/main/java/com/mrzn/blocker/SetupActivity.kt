/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.admin.DevicePolicyManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class SetupActivity : AppCompatActivity() {

    private var rowAdmin: LinearLayout? = null
    private var rowOverlay: LinearLayout? = null
    private var rowUsage: LinearLayout? = null
    private var rowAccess: LinearLayout? = null
    private var rowBattery: LinearLayout? = null
    private var rowAutoStart: LinearLayout? = null

    private var checkAdmin: ImageView? = null
    private var checkOverlay: ImageView? = null
    private var checkUsage: ImageView? = null
    private var checkAccess: ImageView? = null
    private var checkBattery: ImageView? = null

    private var tvAdminLabel: TextView? = null
    private var tvAdminDesc: TextView? = null
    private var tvAutoStartBrand: TextView? = null
    private var btnActivate: View? = null
    private var btnSkip: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PermissionFlow.begin()
        ProtectionOffActivity.grantSettingsWindow(180_000L)

        setContentView(R.layout.activity_setup)

        rowAdmin = findViewById(R.id.rowAdmin)
        rowUsage = findViewById(R.id.rowUsage)
        rowAccess = findViewById(R.id.rowAccessibility)
        rowBattery = findViewById(R.id.rowBattery)
        rowAutoStart = findViewById(R.id.rowAutoStart)

        checkAdmin = findViewById(R.id.checkAdmin)
        checkUsage = findViewById(R.id.checkUsage)
        checkAccess = findViewById(R.id.checkAccessibility)
        checkBattery = findViewById(R.id.checkBattery)

        tvAdminLabel = findViewById(R.id.tvAdminLabel)
        tvAdminDesc = findViewById(R.id.tvAdminDesc)
        tvAutoStartBrand = findViewById(R.id.tvAutoStartBrand)
        btnActivate = findViewById(R.id.btnActivate)
        btnSkip = findViewById(R.id.btnSkip)

        tvAutoStartBrand?.text = "${DeviceHelper.brandName()} setting"

        // Inject Display Over Other Apps row ahead of Usage/Accessibility so it is never missed
        injectOverlayRow()

        // Back / Previous
        findViewById<View>(R.id.btnBack)?.setOnClickListener { handleBackOrExit() }
        findViewById<View>(R.id.btnPrevious)?.setOnClickListener { handleBackOrExit() }

        configureModeUi()

        rowOverlay?.setOnClickListener { openOverlaySettings() }
        rowUsage?.setOnClickListener {
            grantSetupWindow()
            PermissionHelper.openUsageAccess(this)
        }
        rowAccess?.setOnClickListener {
            grantSetupWindow()
            if (RestrictedSettingsDialog.requiresUnlock() && !PermissionHelper.isAccessibilityOn(this)) {
                RestrictedSettingsDialog.show(this)
            } else {
                PermissionHelper.openAccessibility(this)
            }
        }
        rowBattery?.setOnClickListener {
            grantSetupWindow()
            PermissionHelper.requestBatteryExempt(this)
        }
        rowAutoStart?.setOnClickListener {
            grantSetupWindow()
            if (!DeviceHelper.openAutoStartSettings(this)) {
                showAutoStartGuide()
            }
        }

        btnActivate?.setOnClickListener {
            val m = ModeManager.getMode(this)
            val missing = PermissionWatchdog.getMissingPermissions(this).toMutableList()
            if (m == ModeManager.MODE_EXTRA && !isDeviceOwner()) {
                missing.add("Device Owner (ADB)")
            }

            val overlayOk = PermissionHelper.isOverlayGranted(this)
            val baseOk = PermissionHelper.isAccessibilityOn(this) &&
                PermissionHelper.hasUsageAccess(this) &&
                PermissionHelper.isBatteryExempt(this) &&
                overlayOk

            val allOk = when (m) {
                ModeManager.MODE_EASY -> baseOk
                ModeManager.MODE_HARD -> baseOk && PermissionHelper.isAdminActive(this)
                ModeManager.MODE_EXTRA -> baseOk && PermissionHelper.isAdminActive(this) && isDeviceOwner()
                else -> baseOk
            }

            if (allOk) {
                getSharedPreferences("mrzn_settings", Context.MODE_PRIVATE)
                    .edit().putBoolean("setup_done", true).apply()
                PermissionFlow.end()
                ProtectionOffActivity.allowSettingsAccess = false
                startActivity(Intent(this, MainActivity::class.java))
                finish()
            } else if (!overlayOk) {
                val isBn = LanguageManager.isBangla(this)
                Toast.makeText(
                    this,
                    if (isBn) "আগে 'Display over other apps' পারমিশন চালু করুন" else "Enable 'Display over other apps' first",
                    Toast.LENGTH_LONG
                ).show()
                openOverlaySettings()
            } else if (m == ModeManager.MODE_EXTRA && !isDeviceOwner()) {
                showExtraHardFallbackDialog()
            } else {
                Toast.makeText(
                    this,
                    "Complete all steps first. Missing: ${missing.joinToString(", ")}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        // Request All-Files access best-effort only after initial layout is visible (if Overlay already done)
        if (PermissionHelper.isOverlayGranted(this)) {
            try {
                if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
                    grantSetupWindow()
                    val i = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                    i.data = android.net.Uri.parse("package:$packageName")
                    startActivity(i)
                }
            } catch (_: Exception) {}
        }
    }

    private fun grantSetupWindow() {
        PermissionFlow.begin()
        ProtectionOffActivity.grantSettingsWindow(180_000L)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun injectOverlayRow() {
        if (rowOverlay != null) return
        val anchor = rowUsage ?: rowAccess ?: rowBattery ?: return
        val parent = anchor.parent as? LinearLayout ?: return
        val idx = parent.indexOfChild(anchor).coerceAtLeast(0)
        val isBn = LanguageManager.isBangla(this)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = Tilt3DHelper.makeGlassCard(
                topColor = 0xEE132D22.toInt(),
                bottomColor = 0xEE08140F.toInt(),
                borderColor = 0x6600E676,
                cornerPx = dp(16).toFloat(),
                strokePx = dp(1)
            )
            layoutParams = LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }

        val badge = TextView(this).apply {
            text = "!"
            textSize = 18f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = android.view.Gravity.CENTER
            setTextColor(0xFF04140D.toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(0xFF00E676.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
        }
        row.addView(badge)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = dp(14)
                rightMargin = dp(8)
            }
        }
        col.addView(TextView(this).apply {
            text = if (isBn) "অন্য অ্যাপের উপরে দেখান" else "Display Over Other Apps"
            textSize = 15f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(0xFFFFFFFF.toInt())
        })
        col.addView(TextView(this).apply {
            text = if (isBn) "প্রথমে চালু করুন — ব্লক স্ক্রিন দেখাতে প্রয়োজন" else "Required first — shows block & warning overlays"
            textSize = 11f
            setTextColor(0xFF9EB5AA.toInt())
        })
        row.addView(col)

        val check = ImageView(this).apply {
            visibility = View.GONE
            setImageResource(R.drawable.ic_m3_check_circle)
            imageTintList = android.content.res.ColorStateList.valueOf(0xFF00E676.toInt())
            layoutParams = LinearLayout.LayoutParams(dp(24), dp(24))
            contentDescription = "check"
        }
        row.addView(check)

        rowOverlay = row
        checkOverlay = check
        parent.addView(row, idx)
    }

    private fun openOverlaySettings() {
        grantSetupWindow()
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                data = android.net.Uri.parse("package:$packageName")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            } catch (_: Exception) {
                Toast.makeText(this, "Open Display over other apps in Settings", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun configureModeUi() {
        val mode = ModeManager.getMode(this)
        val isBn = LanguageManager.isBangla(this)

        when (mode) {
            ModeManager.MODE_EASY -> {
                rowAdmin?.visibility = View.GONE
                btnSkip?.visibility = View.VISIBLE
                (btnSkip as? TextView)?.text = if (isBn) "এখন বাদ দিন" else "Skip for now"
                btnSkip?.setOnClickListener {
                    getSharedPreferences("mrzn_settings", Context.MODE_PRIVATE)
                        .edit().putBoolean("setup_done", true).apply()
                    PermissionFlow.end()
                    ProtectionOffActivity.allowSettingsAccess = false
                    startActivity(Intent(this@SetupActivity, MainActivity::class.java))
                    finish()
                }
            }
            ModeManager.MODE_HARD -> {
                rowAdmin?.visibility = View.VISIBLE
                tvAdminLabel?.text = "Activate Device Admin"
                tvAdminDesc?.text = "Prevents easy uninstall"
                rowAdmin?.setOnClickListener { openDeviceAdmin() }
                btnSkip?.visibility = View.GONE
            }
            ModeManager.MODE_EXTRA -> {
                rowAdmin?.visibility = View.VISIBLE
                tvAdminLabel?.text = "Setup Device Owner (ADB)"
                tvAdminDesc?.text = "Requires PC + ADB command"
                rowAdmin?.setOnClickListener { showDeviceOwnerGuide() }

                // Never trap users without ADB/computer in Extra Hard Mode!
                if (!isDeviceOwner()) {
                    btnSkip?.visibility = View.VISIBLE
                    (btnSkip as? TextView)?.text = if (isBn) {
                        "← Hard Mode-এ ফিরে যান (ADB নেই)"
                    } else {
                        "← Return to Hard Mode (no ADB)"
                    }
                    btnSkip?.setOnClickListener { revertToHardAndContinue() }
                } else {
                    btnSkip?.visibility = View.GONE
                }
            }
        }
    }

    private fun handleBackOrExit() {
        if (ModeManager.getMode(this) == ModeManager.MODE_EXTRA && !isDeviceOwner()) {
            revertToHardAndContinue()
        } else {
            finish()
        }
    }

    private fun revertToHardAndContinue() {
        val isBn = LanguageManager.isBangla(this)
        ModeManager.setMode(this, ModeManager.MODE_HARD)
        val hardReady = PermissionHelper.allCriticalOk(this) &&
            PermissionHelper.isOverlayGranted(this) &&
            PermissionHelper.isAdminActive(this)
        getSharedPreferences("mrzn_settings", Context.MODE_PRIVATE)
            .edit().putBoolean("setup_done", hardReady).apply()

        Toast.makeText(
            this,
            if (isBn) "Hard Mode-এ ফিরে যাওয়া হয়েছে" else "Switched back to Hard Mode",
            Toast.LENGTH_SHORT
        ).show()

        if (hardReady) {
            PermissionFlow.end()
            ProtectionOffActivity.allowSettingsAccess = false
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        } else {
            configureModeUi()
            updateUI()
        }
    }

    private fun showExtraHardFallbackDialog() {
        val isBn = LanguageManager.isBangla(this)
        AlertDialog.Builder(this)
            .setTitle(if (isBn) "ADB Device Owner চালু নেই" else "ADB Device Owner Not Active")
            .setMessage(
                if (isBn) {
                    "Extra Hard Mode চালু করতে কম্পিউটার দিয়ে ADB সেটআপ লাগে। কম্পিউটার না থাকলে Hard Mode-এ ফিরে গিয়ে অ্যাপ ব্যবহার চালিয়ে যেতে পারেন।"
                } else {
                    "Extra Hard Mode requires ADB setup from a computer. If you don't have a computer, return to Hard Mode to continue using the app."
                }
            )
            .setPositiveButton(if (isBn) "Hard Mode-এ ফিরে যান" else "Return to Hard Mode") { _, _ ->
                revertToHardAndContinue()
            }
            .setNeutralButton(if (isBn) "ADB গাইড" else "ADB Guide") { _, _ ->
                showDeviceOwnerGuide()
            }
            .setNegativeButton(if (isBn) "বন্ধ করুন" else "Close", null)
            .show()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    override fun onResume() {
        super.onResume()
        grantSetupWindow()
        configureModeUi()
        updateUI()
    }

    private fun isDeviceOwner(): Boolean = ModeManager.isDeviceOwner(this)

    private fun updateUI() {
        val mode = ModeManager.getMode(this)
        val admin = PermissionHelper.isAdminActive(this)
        val owner = isDeviceOwner()
        val overlay = PermissionHelper.isOverlayGranted(this)
        val usage = PermissionHelper.hasUsageAccess(this)
        val access = PermissionHelper.isAccessibilityOn(this)
        val battery = PermissionHelper.isBatteryExempt(this)

        when (mode) {
            ModeManager.MODE_HARD -> setStep(rowAdmin, checkAdmin, admin)
            ModeManager.MODE_EXTRA -> setStep(rowAdmin, checkAdmin, owner)
        }
        setStep(rowOverlay, checkOverlay, overlay)
        setStep(rowUsage, checkUsage, usage)
        setStep(rowAccess, checkAccess, access)
        setStep(rowBattery, checkBattery, battery)

        val adminOk = when (mode) {
            ModeManager.MODE_EASY -> true
            ModeManager.MODE_HARD -> admin
            ModeManager.MODE_EXTRA -> admin && owner
            else -> true
        }
        if (adminOk && overlay && usage && access && battery) {
            btnActivate?.alpha = 1f
            btnActivate?.isEnabled = true
        } else {
            btnActivate?.alpha = if (mode == ModeManager.MODE_EXTRA && !owner) 0.85f else 0.45f
            btnActivate?.isEnabled = true
        }
    }

    private fun setStep(row: LinearLayout?, check: ImageView?, done: Boolean) {
        if (done) {
            row?.alpha = 0.55f
            check?.visibility = View.VISIBLE
        } else {
            row?.alpha = 1f
            check?.visibility = View.GONE
        }
    }

    private fun openDeviceAdmin() {
        grantSetupWindow()
        val dpm = getSystemService(DevicePolicyManager::class.java)
        val comp = ComponentName(this, MyDeviceAdminReceiver::class.java)
        if (dpm.isAdminActive(comp)) return
        val i = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, comp)
            putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Prevent uninstall of Islamic Guard")
        }
        try {
            startActivity(i)
        } catch (_: Exception) {
            try { startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) } catch (_: Exception) {}
        }
    }

    private fun showDeviceOwnerGuide() {
        val cmd = "adb shell dpm set-device-owner com.mrzn.blocker/.MyDeviceAdminReceiver"
        AlertDialog.Builder(this)
            .setTitle("Device Owner Setup")
            .setMessage(
                "Maximum protection এর জন্য ADB দিয়ে Device Owner বানাতে হবে।\n\n" +
                    "ধাপ ১: সব Google account log out করুন\n" +
                    "ধাপ ২: USB debugging চালু করুন\n" +
                    "ধাপ ৩: ADB কমান্ড:\n\n$cmd\n\n" +
                    "সফল হলে Force Stop, Safe Mode, Factory Reset সব ব্লক হবে।"
            )
            .setPositiveButton("Copy Command") { _, _ ->
                val cm = getSystemService(ClipboardManager::class.java)
                cm?.setPrimaryClip(ClipData.newPlainText("ADB", cmd))
                Toast.makeText(this, "Command copied!", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("Return to Hard Mode") { _, _ ->
                revertToHardAndContinue()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showAutoStartGuide() {
        val brand = DeviceHelper.brandName()
        AlertDialog.Builder(this)
            .setTitle("Auto-Start Enable")
            .setMessage(
                "আপনার ফোনে ($brand) সরাসরি Auto-Start সেটিংস খোলা যায়নি।\n\n" +
                    "Manual steps:\n\n" +
                    "১. Settings খুলুন\n" +
                    "২. Apps / Applications এ যান\n" +
                    "৩. Islamic Guard খুঁজুন\n" +
                    "৪. Battery / Background restrictions\n" +
                    "৫. 'Unrestricted' বা 'Don't optimize' সিলেক্ট করুন\n\n" +
                    "এতে ২-৩ দিনেও service বন্ধ হবে না।"
            )
            .setPositiveButton("Battery Settings") { _, _ ->
                if (!DeviceHelper.openBatterySettings(this)) {
                    Toast.makeText(this, "Open Settings manually", Toast.LENGTH_SHORT).show()
                }
            }
            .setNeutralButton("App Info") { _, _ ->
                DeviceHelper.openAppSettings(this)
            }
            .setNegativeButton("Close", null)
            .show()
    }
}
