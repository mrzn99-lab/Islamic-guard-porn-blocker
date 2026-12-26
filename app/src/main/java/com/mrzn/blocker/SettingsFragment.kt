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
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.android.material.materialswitch.MaterialSwitch
import com.mrzn.blocker.report.ReportScheduler

class SettingsFragment : Fragment() {

    private var rootScroll: ScrollView? = null
    private var tvThemeSub: TextView? = null
    private var tvLangSub: TextView? = null
    private var tvModeTitle: TextView? = null
    private var tvModeSub: TextView? = null
    private var tvActiveServiceSub: TextView? = null
    private var tvBlacklistSub: TextView? = null
    private val animatedCards = ArrayList<View>()
    private var dp = 1f

    private val exportTreeLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val ctx = context ?: return@registerForActivityResult
        if (uri == null) return@registerForActivityResult
        val res = LocalBackupManager.exportToTreeUri(ctx, uri)
        showBackupResultDialog(ctx, res)
    }

    private val importTreeLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val ctx = context ?: return@registerForActivityResult
        if (uri == null) return@registerForActivityResult
        val res = LocalBackupManager.importFromTreeUri(ctx, uri)
        showBackupResultDialog(ctx, res)
        if (res.ok) {
            try { tvBlacklistSub?.text = blacklistSummary(ctx, LanguageManager.isBangla(ctx)) } catch (_: Exception) {}
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        val isBn = LanguageManager.isBangla(ctx)
        val prefs = ctx.getSharedPreferences("mrzn_settings", Context.MODE_PRIVATE)
        dp = resources.displayMetrics.density
        animatedCards.clear()

        val scroll = ScrollView(ctx).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            setBackgroundColor(0xFF050A08.toInt())
        }
        rootScroll = scroll

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(16), dp(18), dp(16), dp(104))
        }

        // Header
        val hdr = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), 0, dp(2), dp(14))
        }
        hdr.addView(TextView(ctx).apply {
            text = if (isBn) "সেটিংস ও নিরাপত্তা" else "SETTINGS & SECURITY"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFFFFFFFF.toInt())
            letterSpacing = 0.05f
        })
        hdr.addView(TextView(ctx).apply {
            text = if (isBn) "সুরক্ষা মোড, ফিল্টার ও পছন্দসমূহ নিয়ন্ত্রণ করুন" else "Configure protection, filters & preferences"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(0xFF9EB5AA.toInt())
            setPadding(0, dp(2), 0, 0)
        })
        root.addView(hdr)
        animatedCards.add(hdr)

        // SECTION 1: Protection Mode Hero Card
        ModeManager.checkAndDowngradeIfNeeded(ctx)
        val currentMode = ModeManager.getMode(ctx)
        val canUpgrade = currentMode == ModeManager.MODE_EASY || currentMode == ModeManager.MODE_HARD
        val modeAccent = when (currentMode) {
            ModeManager.MODE_EXTRA -> 0xFFFFD54F.toInt()
            ModeManager.MODE_HARD -> 0xFF00E676.toInt()
            else -> 0xFF40C4FF.toInt()
        }

        val modeCard = makeGroupCard(ctx, 0xEE102A1F.toInt(), 0xEE07130E.toInt(), Tilt3DHelper.blendAlpha(modeAccent, 110))
        val modeRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(15))
        }
        val modeIconRes = when (currentMode) {
            ModeManager.MODE_EXTRA -> R.drawable.ic_m3_workspace_premium
            ModeManager.MODE_HARD -> R.drawable.ic_m3_shield
            else -> R.drawable.ic_m3_check_circle
        }
        modeRow.addView(makeIconBadge(ctx, modeIconRes, modeAccent))
        val modeCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = dp(12)
            }
        }
        val modeTitle = TextView(ctx).apply {
            text = when (currentMode) {
                ModeManager.MODE_EXTRA -> "Extra Hard Mode"
                ModeManager.MODE_HARD -> "Hard Mode"
                else -> "Easy Mode"
            }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFFFFFFFF.toInt())
        }
        tvModeTitle = modeTitle
        val modeSub = TextView(ctx).apply {
            text = when (currentMode) {
                ModeManager.MODE_EXTRA -> if (isBn) "সর্বোচ্চ সুরক্ষা সক্রিয় (Device Owner)" else "Maximum protection active"
                ModeManager.MODE_HARD -> if (isBn) "আনইনস্টল ও সেটিংস ব্লক সক্রিয়" else "Uninstall & Settings block active"
                else -> if (isBn) "বেসিক সুরক্ষা • আপগ্রেড করা যাবে" else "Basic protection • Upgrade available"
            }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(0xFF9EB5AA.toInt())
            setPadding(0, dp(2), 0, 0)
        }
        tvModeSub = modeSub
        modeCol.addView(modeTitle)
        modeCol.addView(modeSub)
        modeRow.addView(modeCol)

        if (canUpgrade) {
            val btnUp = TextView(ctx).apply {
                text = if (isBn) "আপগ্রেড" else "Upgrade"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTypeface(null, Typeface.BOLD)
                setTextColor(0xFF04140D.toInt())
                setPadding(dp(13), dp(7), dp(13), dp(7))
                background = Tilt3DHelper.make3DButton(
                    0xFF39F59B.toInt(), 0xFF00C853.toInt(),
                    0x88B9F6CA.toInt(), dp(11).toFloat(), dp(1)
                )
            }
            modeRow.addView(btnUp)
            modeCard.setOnClickListener { showUpgradeDialog(ModeManager.getMode(ctx)) }
        }
        modeCard.addView(modeRow)
        Tilt3DHelper.attachInteractiveTilt(modeCard, maxTiltDeg = 4.5f, pressScale = 0.985f)
        root.addView(modeCard)
        animatedCards.add(modeCard)

        // Active Service Overview Card (all small & large features live status)
        val activeServiceSpacer = View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10))
        }
        root.addView(activeServiceSpacer)
        val activeServiceCard = makeGroupCard(ctx, 0xEE0F291E.toInt(), 0xEE07120D.toInt(), 0x5500E676)
        activeServiceCard.addView(makeActionRow(
            ctx,
            R.drawable.ic_m3_auto_awesome,
            0xFF00E676.toInt(),
            "Active Service",
            ActiveServiceDialog.summary(ctx, isBn),
            onSubRef = { tvActiveServiceSub = it }
        ) {
            ActiveServiceDialog.show(ctx) {
                try {
                    tvActiveServiceSub?.text = ActiveServiceDialog.summary(ctx, LanguageManager.isBangla(ctx))
                } catch (_: Exception) {}
            }
        })
        Tilt3DHelper.attachInteractiveTilt(activeServiceCard, maxTiltDeg = 3.5f, pressScale = 0.99f)
        root.addView(activeServiceCard)
        animatedCards.add(activeServiceCard)

        // SECTION 2: Protection Filters
        root.addView(makeSectionLabel(ctx, if (isBn) "সুরক্ষা ফিল্টার" else "PROTECTION FILTERS"))
        val filterCard = makeGroupCard(ctx)
        filterCard.addView(makeSwitchRow(
            ctx = ctx,
            iconRes = R.drawable.ic_m3_play_circle,
            accent = 0xFFFFB74D.toInt(),
            title = if (isBn) "Reels ও Shorts ব্লকার" else "Reels & Shorts Blocker",
            subtitle = if (isBn) "অ্যাপে রিলস ও শর্টস ভিডিও ব্লক করুন" else "Block distracting short-form video feeds",
            checked = ReelsBlocker.isEnabled(ctx),
            onToggle = { b ->
                ReelsBlocker.setEnabled(ctx, b)
                Toast.makeText(ctx, if (b) "Reels blocker ON" else "Reels blocker OFF", Toast.LENGTH_SHORT).show()
            }
        ))
        filterCard.addView(makeDivider(ctx))
        filterCard.addView(makeActionRow(ctx, R.drawable.ic_m3_search, 0xFF40C4FF.toInt(),
            if (isBn) "সার্চ ফিল্টার" else "Search Filter",
            if (isBn) "নিরাপদ সার্চ ও কীওয়ার্ড ফিল্টার" else "SafeSearch & keyword filtering"
        ) {
            try { startActivity(Intent(ctx, SearchFilterActivity::class.java)) } catch (_: Exception) {}
        })
        filterCard.addView(makeDivider(ctx))
        filterCard.addView(makeActionRow(ctx, R.drawable.ic_m3_public, 0xFF00E5FF.toInt(),
            if (isBn) "DNS ফিল্টার" else "DNS Filter",
            if (isBn) "ওয়েবসাইট ও অ্যাডাল্ট ডোমেইন সুরক্ষা" else "Domain-level adult site protection"
        ) {
            try { startActivity(Intent(ctx, DnsFilterActivity::class.java)) } catch (_: Exception) {}
        })
        filterCard.addView(makeDivider(ctx))
        filterCard.addView(makeActionRow(ctx, R.drawable.ic_m3_block, 0xFFFF8A80.toInt(),
            if (isBn) "URL ব্লকলিস্ট" else "URL Blocklist",
            if (isBn) "কাস্টম ব্লকড ওয়েবসাইট তালিকা" else "Manage custom blocked domains"
        ) {
            try { startActivity(Intent(ctx, UrlBlocklistActivity::class.java)) } catch (_: Exception) {}
        })
        filterCard.addView(makeDivider(ctx))
        filterCard.addView(makeActionRow(ctx, R.drawable.ic_m3_shield, 0xFFFFB300.toInt(),
            if (isBn) "অটো-ব্ল্যাকলিস্ট সাইট" else "Auto-Blacklisted Sites",
            blacklistSummary(ctx, isBn),
            onSubRef = { tvBlacklistSub = it }
        ) {
            showBlacklistDialog(ctx, isBn)
        })
        filterCard.addView(makeDivider(ctx))
        filterCard.addView(makeActionRow(ctx, R.drawable.ic_m3_apps, 0xFFB388FF.toInt(),
            if (isBn) "ব্লকড অ্যাপস ও টাইমার" else "Blocked Apps & Timers",
            if (isBn) "অ্যাপ ব্লক ও দৈনিক ব্যবহার সীমা" else "Block apps or set daily time limits"
        ) {
            try { startActivity(Intent(ctx, BlockedAppsActivity::class.java)) } catch (_: Exception) {}
        })
        filterCard.addView(makeDivider(ctx))
        filterCard.addView(makeActionRow(ctx, R.drawable.ic_m3_receipt_long, 0xFF00E676.toInt(),
            if (isBn) "ব্লক লগস দেখুন" else "View Block Logs",
            if (isBn) "সাম্প্রতিক সব ব্লক ইভেন্টের তালিকা" else "Inspect recent blocked attempts"
        ) {
            try { startActivity(Intent(ctx, LogsActivity::class.java)) } catch (_: Exception) {}
        })
        Tilt3DHelper.attachInteractiveTilt(filterCard, maxTiltDeg = 3.5f, pressScale = 0.99f)
        root.addView(filterCard)
        animatedCards.add(filterCard)

        // SECTION 3: Preferences & Experience
        root.addView(makeSectionLabel(ctx, if (isBn) "পছন্দ ও অভিজ্ঞতা" else "PREFERENCES"))
        val prefCard = makeGroupCard(ctx)
        val notifSwitchRow = makeSwitchRow(
            ctx = ctx,
            iconRes = R.drawable.ic_m3_notifications,
            accent = 0xFF00E676.toInt(),
            title = if (isBn) "নোটিফিকেশন ও দৈনিক রিপোর্ট" else "Notifications & Daily Report",
            subtitle = if (isBn) "রাত ৯টার রিপোর্ট (দীর্ঘ চাপে প্রিভিউ)" else "9 PM summary (long-press to preview)",
            checked = prefs.getBoolean("notifications_enabled", true),
            onToggle = { b ->
                prefs.edit().putBoolean("notifications_enabled", b).apply()
                if (b) {
                    try { ReportScheduler.ensureScheduledAndCatchUp(ctx) } catch (_: Exception) {}
                    try { NotificationHelper.showTest(ctx) } catch (_: Exception) {}
                }
            }
        )
        notifSwitchRow.setOnLongClickListener {
            Thread {
                try {
                    DailySummaryNotifier.showNow(ctx.applicationContext)
                    activity?.runOnUiThread {
                        val msg = if (LanguageManager.isBangla(ctx))
                            "ডাইনামিক রিপোর্ট প্রিভিউ পাঠানো হয়েছে!"
                        else "Dynamic daily report preview sent!"
                        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                    }
                } catch (_: Exception) {}
            }.start()
            true
        }
        prefCard.addView(notifSwitchRow)
        prefCard.addView(makeDivider(ctx))

        val themeRow = makeActionRow(ctx, R.drawable.ic_m3_palette, 0xFFFFD54F.toInt(),
            if (isBn) "থিম" else "Theme",
            ThemeManager.label(ThemeManager.getSelected(ctx)),
            onSubRef = { tvThemeSub = it }
        ) {
            ThemePickerDialog.show(ctx) {
                tvThemeSub?.text = ThemeManager.label(ThemeManager.getSelected(ctx))
                try { requireActivity().recreate() } catch (_: Exception) {}
            }
        }
        prefCard.addView(themeRow)
        prefCard.addView(makeDivider(ctx))

        val langRow = makeActionRow(ctx, R.drawable.ic_m3_translate, 0xFF40C4FF.toInt(),
            if (isBn) "ভাষা (Language)" else "Language",
            if (isBn) "বাংলা" else "English",
            onSubRef = { tvLangSub = it }
        ) {
            showLanguageDialog()
        }
        prefCard.addView(langRow)
        prefCard.addView(makeDivider(ctx))

        prefCard.addView(makeSwitchRow(
            ctx = ctx,
            iconRes = R.drawable.ic_m3_volume_up,
            accent = 0xFF00E5FF.toInt(),
            title = if (isBn) "সাউন্ড এফেক্ট" else "Sound Effects",
            subtitle = if (isBn) "অ্যালার্ট ও সেলিব্রেশন সাউন্ড" else "Alert & celebration sound feedback",
            checked = prefs.getBoolean("sound", true),
            onToggle = { b -> prefs.edit().putBoolean("sound", b).apply() }
        ))
        prefCard.addView(makeDivider(ctx))

        prefCard.addView(makeSwitchRow(
            ctx = ctx,
            iconRes = R.drawable.ic_m3_auto_awesome,
            accent = 0xFFB388FF.toInt(),
            title = if (isBn) "অ্যানিমেশন" else "Animations",
            subtitle = if (isBn) "Iron Will মূল অ্যানিমেশন ও 3D ইফেক্ট" else "Iron Will main animation & 3D effects",
            checked = prefs.getBoolean("animation", true),
            onToggle = { b -> prefs.edit().putBoolean("animation", b).apply() }
        ))
        Tilt3DHelper.attachInteractiveTilt(prefCard, maxTiltDeg = 3.5f, pressScale = 0.99f)
        root.addView(prefCard)
        animatedCards.add(prefCard)

        // SECTION 4: Data Management & Single Backup / Restore Button
        root.addView(makeSectionLabel(ctx, if (isBn) "ডেটা ও ব্যাকআপ" else "DATA & BACKUP"))
        val backupCard = makeGroupCard(ctx)
        val acctCode = LocalBackupManager.accountCode(ctx)
        backupCard.addView(makeActionRow(
            ctx,
            R.drawable.ic_m3_lock,
            0xFF00E676.toInt(),
            "Backup / Restore",
            if (isBn) "ID: $acctCode • এনক্রিপ্টেড লোকাল ব্যাকআপ ও রিস্টোর" else "ID: $acctCode • Encrypted local backup & restore"
        ) {
            showBackupRestoreDialog(ctx, isBn)
        })
        Tilt3DHelper.attachInteractiveTilt(backupCard, maxTiltDeg = 3.5f, pressScale = 0.99f)
        root.addView(backupCard)
        animatedCards.add(backupCard)

        val spacerData = View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10))
        }
        root.addView(spacerData)

        val dataCard = makeGroupCard(ctx, 0xEE211316.toInt(), 0xEE10080A.toInt(), 0x44FF5252)
        dataCard.addView(makeActionRow(ctx, R.drawable.ic_m3_delete, 0xFFFF5252.toInt(),
            if (isBn) "সব ডেটা মুছে ফেলুন" else "Clear All Data",
            if (isBn) "লগ ও ব্লক কাউন্টার রিসেট হবে" else "Clears stored logs and block counters"
        ) {
            AlertDialog.Builder(ctx)
                .setTitle(if (isBn) "সব ডেটা মুছে ফেলবেন?" else "Clear all data?")
                .setMessage(if (isBn) "স্ট্রিক লগ এবং ব্লক কাউন্ট মুছে যাবে। এটি আর ফেরত আনা যাবে না।" else "Logs and block counters will be removed. This cannot be undone.")
                .setPositiveButton(if (isBn) "মুছে ফেলুন" else "Clear") { _, _ ->
                    LogStore.clear()
                    StatsTracker.clear(ctx)
                    Toast.makeText(ctx, if (isBn) "ডেটা মুছে ফেলা হয়েছে" else "Data cleared", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton(if (isBn) "বাতিল" else "Cancel", null)
                .show()
        })
        Tilt3DHelper.attachInteractiveTilt(dataCard, maxTiltDeg = 3.5f, pressScale = 0.99f)
        root.addView(dataCard)
        animatedCards.add(dataCard)

        // Bottom Auto-Version Footer (keeps 7-tap gesture + long-press DebugLogActivity)
        val verName = readVersionName(ctx)
        val footer = TextView(ctx).apply {
            text = "Islamic Guard v$verName"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(0xFF6B8579.toInt())
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = false
            setPadding(dp(16), dp(22), dp(16), dp(16))
        }
        var taps = 0
        var lastTapAt = 0L
        footer.setOnClickListener {
            val now = SystemClock.elapsedRealtime()
            taps = if (now - lastTapAt <= 4_000L) taps + 1 else 1
            lastTapAt = now
            if (taps >= 7) {
                taps = 0
                try { NsfwTunerDialog.show(ctx) } catch (_: Exception) {}
            }
        }
        footer.setOnLongClickListener {
            try { startActivity(Intent(ctx, DebugLogActivity::class.java)) } catch (_: Exception) {}
            true
        }
        root.addView(footer)

        scroll.addView(root)
        applyThemeToRoot(scroll)
        return scroll
    }

    override fun onResume() {
        super.onResume()
        rootScroll?.let { applyThemeToRoot(it) }
        val ctx = context ?: return
        ModeManager.checkAndDowngradeIfNeeded(ctx)
        val mode = ModeManager.getMode(ctx)
        tvModeTitle?.text = when (mode) {
            ModeManager.MODE_EXTRA -> "Extra Hard Mode"
            ModeManager.MODE_HARD -> "Hard Mode"
            else -> "Easy Mode"
        }
        tvThemeSub?.text = ThemeManager.label(ThemeManager.getSelected(ctx))
        val isBn = LanguageManager.isBangla(ctx)
        tvLangSub?.text = if (isBn) "বাংলা" else "English"
        tvActiveServiceSub?.text = ActiveServiceDialog.summary(ctx, isBn)
        tvBlacklistSub?.text = blacklistSummary(ctx, isBn)
        Tilt3DHelper.animate3DEntrance(animatedCards, baseDelayMs = 20L, stepMs = 45L)
    }

    private fun blacklistSummary(ctx: Context, isBn: Boolean): String {
        val blackCount = SmartBrainManager.getBlacklist(ctx).size
        val pendingCount = SmartBrainManager.getPendingCounts(ctx).size
        return if (isBn) {
            when {
                blackCount > 0 && pendingCount > 0 -> "$blackCount টি মূল সাইট ব্ল্যাকলিস্টে ($pendingCount টি ট্র্যাকড)"
                blackCount > 0 -> "$blackCount টি মূল সাইট ব্ল্যাকলিস্টে"
                pendingCount > 0 -> "$pendingCount টি সাইট ট্র্যাক হচ্ছে (${SmartBrainManager.threshold()} বারে ব্ল্যাকলিস্ট)"
                else -> "একই সাইটে ${SmartBrainManager.threshold()} বার ব্লক হলে স্ক্যান ছাড়াই ব্লক"
            }
        } else {
            when {
                blackCount > 0 && pendingCount > 0 -> "$blackCount root domains blacklisted ($pendingCount watching)"
                blackCount > 0 -> "$blackCount root domains blacklisted"
                pendingCount > 0 -> "$pendingCount watching (blacklists at ${SmartBrainManager.threshold()} blocks)"
                else -> "Auto-blocks root domain after ${SmartBrainManager.threshold()} strikes"
            }
        }
    }

    private fun showBlacklistDialog(ctx: Context, isBn: Boolean) {
        val black = SmartBrainManager.getBlacklist(ctx).sorted()
        val pending = SmartBrainManager.getPendingCounts(ctx).entries.sortedByDescending { it.value }
        val limit = SmartBrainManager.threshold()
        if (black.isEmpty() && pending.isEmpty()) {
            AlertDialog.Builder(ctx)
                .setTitle(if (isBn) "অটো-ব্ল্যাকলিস্ট সাইট" else "Auto-Blacklisted Sites")
                .setMessage(
                    if (isBn) "এখনো কোনো সাইট ব্ল্যাকলিস্টে নেই। একই মূল সাইটে $limit বার ব্লক হলে স্ক্যান ছাড়াই তার সব পেজ ব্লক হবে।"
                    else "No domains blacklisted yet. After $limit blocks on the same root domain, all of its pages will be blocked instantly without scanning."
                )
                .setPositiveButton(if (isBn) "ঠিক আছে" else "OK", null)
                .show()
            return
        }

        val labels = ArrayList<String>()
        val domains = ArrayList<String>()
        for (d in black) {
            labels.add("[BLOCKED] $d")
            domains.add(d)
        }
        for ((d, cnt) in pending) {
            labels.add("[$cnt/$limit] $d")
            domains.add(d)
        }

        AlertDialog.Builder(ctx)
            .setTitle(if (isBn) "অটো-ব্ল্যাকলিস্ট (ট্যাপ করে সরান)" else "Auto-Blacklist (Tap to remove)")
            .setItems(labels.toTypedArray()) { _, which ->
                val target = domains[which]
                SmartBrainManager.removeFromBlacklist(ctx, target)
                tvBlacklistSub?.text = blacklistSummary(ctx, isBn)
                Toast.makeText(
                    ctx,
                    if (isBn) "$target তালিকা থেকে সরানো হয়েছে" else "Removed $target",
                    Toast.LENGTH_SHORT
                ).show()
            }
            .setNeutralButton(if (isBn) "সব মুছুন" else "Clear All") { _, _ ->
                SmartBrainManager.clearBrain(ctx)
                tvBlacklistSub?.text = blacklistSummary(ctx, isBn)
                Toast.makeText(
                    ctx,
                    if (isBn) "সব ব্ল্যাকলিস্ট মুছে ফেলা হয়েছে" else "Blacklist cleared",
                    Toast.LENGTH_SHORT
                ).show()
            }
            .setNegativeButton(if (isBn) "বন্ধ করুন" else "Close", null)
            .show()
    }

    private fun readVersionName(ctx: Context): String {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ctx.packageManager.getPackageInfo(
                    ctx.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                ).versionName
            } else {
                @Suppress("DEPRECATION")
                ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
            }
        } catch (_: Exception) { null } ?: "5.5.1"
    }

    private fun makeSectionLabel(ctx: Context, title: String): TextView = TextView(ctx).apply {
        text = title
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        setTypeface(null, Typeface.BOLD)
        setTextColor(0xFF00E676.toInt())
        letterSpacing = 0.09f
        setPadding(dp(4), dp(8), dp(4), dp(8))
    }

    private fun makeGroupCard(
        ctx: Context,
        top: Int = 0xEE10241C.toInt(),
        bottom: Int = 0xEE07110D.toInt(),
        border: Int = 0x4400E676
    ): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = Tilt3DHelper.makeGlassCard(
            topColor = top,
            bottomColor = bottom,
            borderColor = border,
            cornerPx = dp(20).toFloat(),
            strokePx = dp(1)
        )
        elevation = dp(6).toFloat()
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) }
    }

    private fun makeIconBadge(ctx: Context, iconRes: Int, accent: Int): View =
        M3IconHelper.iconBadge(ctx, iconRes, accent, boxDp = 40, iconDp = 21, cornerDp = 12)

    private fun makeDivider(ctx: Context): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
            leftMargin = dp(66)
            rightMargin = dp(14)
        }
        setBackgroundColor(0x2000E676)
    }

    private fun makeActionRow(
        ctx: Context,
        iconRes: Int,
        accent: Int,
        title: String,
        subtitle: String,
        onSubRef: ((TextView) -> Unit)? = null,
        onClick: () -> Unit
    ): LinearLayout {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            setPadding(dp(14), dp(13), dp(14), dp(13))
            setOnClickListener { onClick() }
        }
        row.addView(makeIconBadge(ctx, iconRes, accent))
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = dp(12)
                rightMargin = dp(8)
            }
        }
        col.addView(TextView(ctx).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFFFFFFFF.toInt())
        })
        val subTv = TextView(ctx).apply {
            text = subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(0xFF8CA59A.toInt())
            setPadding(0, dp(2), 0, 0)
        }
        onSubRef?.invoke(subTv)
        col.addView(subTv)
        row.addView(col)
        row.addView(M3IconHelper.iconView(ctx, R.drawable.ic_m3_chevron_right, 0xFF6B8579.toInt(), 20))
        return row
    }

    private fun makeSwitchRow(
        ctx: Context,
        iconRes: Int,
        accent: Int,
        title: String,
        subtitle: String,
        checked: Boolean,
        onToggle: (Boolean) -> Unit
    ): LinearLayout {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        row.addView(makeIconBadge(ctx, iconRes, accent))
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = dp(12)
                rightMargin = dp(8)
            }
        }
        col.addView(TextView(ctx).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFFFFFFFF.toInt())
        })
        col.addView(TextView(ctx).apply {
            text = subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(0xFF8CA59A.toInt())
            setPadding(0, dp(2), 0, 0)
        })
        row.addView(col)

        val sw = MaterialSwitch(ctx).apply {
            isChecked = checked
            thumbTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(0xFF00E676.toInt(), 0xFF8CA59A.toInt())
            )
            trackTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(0x5500E676, 0xFF22332B.toInt())
            )
            setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
        }
        row.addView(sw)
        row.setOnClickListener { sw.toggle() }
        return row
    }

    private fun showLanguageDialog() {
        val ctx = context ?: return
        val langs = arrayOf("বাংলা", "English")
        val current = if (LanguageManager.isBangla(ctx)) 0 else 1

        AlertDialog.Builder(ctx)
            .setTitle("Choose Language")
            .setSingleChoiceItems(langs, current) { d, which ->
                LanguageManager.setLanguage(
                    ctx,
                    if (which == 0) LanguageManager.LANG_BN else LanguageManager.LANG_EN
                )
                d.dismiss()
                try { requireActivity().recreate() } catch (_: Exception) {}
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showUpgradeDialog(current: String) {
        val ctx = requireContext()
        val isBn = LanguageManager.isBangla(ctx)
        val target = if (current == ModeManager.MODE_EASY)
            ModeManager.MODE_HARD else ModeManager.MODE_EXTRA

        if (target == ModeManager.MODE_EXTRA && !ModeManager.isDeviceOwner(ctx)) {
            val cmd = "adb shell dpm set-device-owner com.mrzn.blocker/.MyDeviceAdminReceiver"
            val title = if (isBn) "Extra Hard Mode (ADB প্রয়োজন)" else "Extra Hard Mode (ADB Required)"
            val msg = if (isBn) {
                "কম্পিউটার ছাড়া Extra Hard Mode চালু করা যাবে না।\n\n" +
                    "আগে ADB দিয়ে Device Owner সেটআপ করুন:\n" +
                    "১. সব Google account সাময়িকভাবে log out করুন\n" +
                    "২. USB debugging চালু করুন\n" +
                    "৩. কম্পিউটার থেকে কমান্ডটি চালান:\n\n$cmd\n\n" +
                    "কমান্ড সফল হলে নিচের 'Verify & Activate' চাপুন। এখন আপনি নিরাপদে Hard Mode-এই থাকবেন।"
            } else {
                "Extra Hard Mode requires ADB Device Owner setup from a computer.\n\n" +
                    "1. Log out of Google accounts temporarily\n" +
                    "2. Enable USB debugging\n" +
                    "3. Run on your PC:\n\n$cmd\n\n" +
                    "Once successful, tap 'Verify & Activate'. You will stay safely on Hard Mode until then."
            }
            AlertDialog.Builder(ctx)
                .setTitle(title)
                .setMessage(msg)
                .setPositiveButton("Verify & Activate") { _, _ ->
                    if (ModeManager.isDeviceOwner(ctx)) {
                        ModeManager.setMode(ctx, ModeManager.MODE_EXTRA)
                        Toast.makeText(
                            ctx,
                            if (isBn) "Extra Hard Mode চালু হয়েছে!" else "Extra Hard Mode activated!",
                            Toast.LENGTH_SHORT
                        ).show()
                        try { requireActivity().recreate() } catch (_: Exception) {}
                    } else {
                        Toast.makeText(
                            ctx,
                            if (isBn) "ADB Device Owner পাওয়া যায়নি। আপনি Hard Mode-এই আছেন।"
                            else "ADB Device Owner not active yet. Staying on Hard Mode.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
                .setNeutralButton("Copy Command") { _, _ ->
                    try {
                        val cm = ctx.getSystemService(ClipboardManager::class.java)
                        cm?.setPrimaryClip(ClipData.newPlainText("ADB", cmd))
                        Toast.makeText(
                            ctx,
                            if (isBn) "ADB কমান্ড কপি হয়েছে" else "Command copied!",
                            Toast.LENGTH_SHORT
                        ).show()
                    } catch (_: Exception) {}
                }
                .setNegativeButton(if (isBn) "Hard Mode-এ থাকুন" else "Stay on Hard Mode", null)
                .show()
            return
        }

        val title = if (target == ModeManager.MODE_HARD)
            "Upgrade to Hard Mode?" else "Upgrade to Extra Hard Mode?"

        val msg = if (target == ModeManager.MODE_HARD)
            "Hard Mode:\n• Uninstall protection\n• Settings block\n\nYou cannot downgrade after this."
        else
            "Extra Hard Mode:\n• Force Stop block\n• Safe Mode block\n• Factory Reset block\n\nDevice Owner is active.\nYou cannot downgrade after this."

        AlertDialog.Builder(ctx)
            .setTitle(title)
            .setMessage(msg)
            .setPositiveButton("Upgrade") { _, _ ->
                val needsSetup = target == ModeManager.MODE_HARD &&
                    (!PermissionHelper.isAdminActive(ctx) || !PermissionHelper.isOverlayGranted(ctx))
                if (needsSetup) {
                    PermissionFlow.begin()
                    ProtectionOffActivity.grantSettingsWindow(180_000L)
                    ctx.getSharedPreferences("mrzn_settings", Context.MODE_PRIVATE)
                        .edit().putBoolean("setup_done", false).apply()
                }
                ModeManager.setMode(ctx, target)
                Toast.makeText(ctx, "Mode upgraded to $target", Toast.LENGTH_SHORT).show()
                try {
                    if (needsSetup) {
                        startActivity(Intent(ctx, SetupActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                        requireActivity().finish()
                    } else {
                        requireActivity().recreate()
                    }
                } catch (_: Exception) {}
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showBackupRestoreDialog(ctx: Context, isBn: Boolean) {
        val code = LocalBackupManager.accountCode(ctx)
        AlertDialog.Builder(ctx)
            .setTitle("Backup / Restore")
            .setMessage(
                if (isBn) {
                    "ডিভাইস ID: $code\n\n• ব্যাকআপ ফাইল AES-256 এনক্রিপ্টেড (ফাইল এডিট করলে নষ্ট হয়ে যাবে)\n• অ্যাপ আনইনস্টল থাকাকালীন স্ট্রিক পজ থাকবে\n• অন্য ফোনে রিস্টোর হবে না"
                } else {
                    "Device ID: $code\n\n• Files are AES-256 encrypted (editing destroys the backup)\n• Streak pauses while uninstalled\n• Locked to this phone only"
                }
            )
            .setPositiveButton(if (isBn) "Backup" else "Backup") { _, _ ->
                showExportBackupDialog(ctx, isBn)
            }
            .setNeutralButton(if (isBn) "Restore" else "Restore") { _, _ ->
                showImportBackupDialog(ctx, isBn)
            }
            .setNegativeButton(if (isBn) "বন্ধ করুন" else "Close", null)
            .show()
    }

    private fun showExportBackupDialog(ctx: Context, isBn: Boolean) {
        AlertDialog.Builder(ctx)
            .setTitle(if (isBn) "ব্যাকআপ সেভ করুন" else "Save Backup")
            .setMessage(
                if (isBn) {
                    "IslamicGuardBackup ফোল্ডারে এনক্রিপ্টেড ফাইল সেভ হবে। কোথায় সেভ করবেন?"
                } else {
                    "Encrypted files will be saved in IslamicGuardBackup/. Choose destination:"
                }
            )
            .setPositiveButton(if (isBn) "ডিফল্ট ফোল্ডার" else "Documents Folder") { _, _ ->
                val res = LocalBackupManager.exportToDefaultFolder(ctx)
                showBackupResultDialog(ctx, res)
            }
            .setNeutralButton(if (isBn) "ফোল্ডার বেছে নিন" else "Pick Folder") { _, _ ->
                try {
                    PermissionFlow.begin()
                    ProtectionOffActivity.grantSettingsWindow(120_000L)
                    exportTreeLauncher.launch(null)
                } catch (_: Exception) {
                    Toast.makeText(ctx, "Folder picker unavailable", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(if (isBn) "বাতিল" else "Cancel", null)
            .show()
    }

    private fun showImportBackupDialog(ctx: Context, isBn: Boolean) {
        AlertDialog.Builder(ctx)
            .setTitle(if (isBn) "ব্যাকআপ রিস্টোর করুন" else "Restore Backup")
            .setMessage(
                if (isBn) {
                    "কোন ফোল্ডার থেকে রিস্টোর করবেন? (আনইনস্টল থাকাকালীন সময় স্ট্রিকে যোগ হবে না)"
                } else {
                    "Choose backup folder to restore (uninstalled time will stay paused):"
                }
            )
            .setPositiveButton(if (isBn) "ডিফল্ট ফোল্ডার" else "Documents Folder") { _, _ ->
                val res = LocalBackupManager.importFromDefaultFolder(ctx)
                showBackupResultDialog(ctx, res)
                if (res.ok) {
                    try { tvBlacklistSub?.text = blacklistSummary(ctx, isBn) } catch (_: Exception) {}
                }
            }
            .setNeutralButton(if (isBn) "ফোল্ডার বেছে নিন" else "Pick Folder") { _, _ ->
                try {
                    PermissionFlow.begin()
                    ProtectionOffActivity.grantSettingsWindow(120_000L)
                    importTreeLauncher.launch(null)
                } catch (_: Exception) {
                    Toast.makeText(ctx, "Folder picker unavailable", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(if (isBn) "বাতিল" else "Cancel", null)
            .show()
    }

    private fun showBackupResultDialog(ctx: Context, res: LocalBackupManager.BackupResult) {
        val isBn = LanguageManager.isBangla(ctx)
        val body = if (res.detail.isNotBlank()) "${res.message}\n\n${res.detail}" else res.message
        AlertDialog.Builder(ctx)
            .setTitle(
                if (res.ok) {
                    if (isBn) "সফল" else "Success"
                } else {
                    if (isBn) "বাতিল / ত্রুটি" else "Rejected / Error"
                }
            )
            .setMessage(body)
            .setPositiveButton(if (isBn) "ঠিক আছে" else "OK", null)
            .show()
    }

    private fun applyThemeToRoot(root: View) {
        val ctx = context ?: return
        try {
            val theme = ThemeManager.getSelected(ctx)
            if (theme == "theme_none") {
                root.setBackgroundColor(0xFF050A08.toInt())
                return
            }
            val res = ThemeManager.getDrawableRes(ctx, theme)
            if (res == 0) {
                root.setBackgroundColor(0xFF050A08.toInt())
                return
            }
            val img = ContextCompat.getDrawable(ctx, res)
            if (img == null) {
                root.setBackgroundColor(0xFF050A08.toInt())
                return
            }
            val overlay = ColorDrawable(0xAA000000.toInt())
            root.background = LayerDrawable(arrayOf(img, overlay))
        } catch (_: Exception) {
            root.setBackgroundColor(0xFF050A08.toInt())
        }
    }

    private fun dp(v: Int): Int = (v * dp).toInt()
}
