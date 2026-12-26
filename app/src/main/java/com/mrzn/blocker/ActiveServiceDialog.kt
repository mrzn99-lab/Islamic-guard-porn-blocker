/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.Dialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Environment
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

/**
 * Strictly read-only "Active Service" showcase opened from Settings.
 * Lists 52 real small and large features across 6 balanced categories with ZERO permissions
 * and ZERO buttons/toggles (cannot be edited from inside this view).
 * Active features glow at full opacity (1.0f); inactive features stay dimmed (0.40f).
 */
object ActiveServiceDialog {

    private data class FeatureRow(
        val iconRes: Int,
        val titleBn: String,
        val titleEn: String,
        val active: Boolean,
        val meta: String = ""
    )

    private data class FeatureGroup(
        val titleBn: String,
        val titleEn: String,
        val accent: Int,
        val items: List<FeatureRow>
    )

    private fun countPlacedWidgets(ctx: Context): Int {
        return try {
            val mgr = AppWidgetManager.getInstance(ctx) ?: return 0
            val classes = arrayOf(
                IronWillWidget::class.java,
                BadgeWidget::class.java,
                MissionWidget::class.java,
                CompactWidget1x1::class.java,
                CompactWidget1x2::class.java
            )
            var total = 0
            for (cls in classes) {
                total += try { mgr.getAppWidgetIds(ComponentName(ctx, cls)).size } catch (_: Exception) { 0 }
            }
            total
        } catch (_: Exception) {
            0
        }
    }

    private fun hasSavedLogFile(ctx: Context): Boolean {
        return try {
            File(ctx.filesDir, "app_debug.log").exists() ||
                File(ctx.filesDir, "logs").listFiles()?.isNotEmpty() == true ||
                ctx.getExternalFilesDir(null)?.let { File(it, "logs").listFiles()?.isNotEmpty() == true } == true
        } catch (_: Exception) {
            false
        }
    }

    private fun collectGroups(ctx: Context): List<FeatureGroup> {
        val prefs = ctx.getSharedPreferences("mrzn_settings", Context.MODE_PRIVATE)
        val scannerOn = BlockerAccessibilityService.isRunning
        val overlayOn = try { PermissionHelper.isOverlayGranted(ctx) } catch (_: Exception) { false }
        val reelsOn = try { ReelsBlocker.isEnabled(ctx) } catch (_: Exception) { false }
        val safeBrowseOn = scannerOn && try { BrowserManager.isEnabled(ctx) } catch (_: Exception) { false }
        val searchWords = try { SearchFilterManager.getAll(ctx).size } catch (_: Exception) { 0 }
        val searchOn = scannerOn && searchWords > 0
        val dnsOn = try { DnsFilterHelper.isEnabled(ctx) } catch (_: Exception) { false }
        val customUrlCount = try {
            ctx.getSharedPreferences("url_blocklist", Context.MODE_PRIVATE)
                .getStringSet("custom", emptySet())?.size ?: 0
        } catch (_: Exception) { 0 }
        val blackCount = try { SmartBrainManager.getBlacklist(ctx).size } catch (_: Exception) { 0 }
        val pendingCount = try { SmartBrainManager.getPendingCounts(ctx).size } catch (_: Exception) { 0 }
        val blockedAppsCount = try { BlockedAppsManager.getBlocked(ctx).size } catch (_: Exception) { 0 }
        val appBlockOn = try { BlockedAppsManager.isEnabled(ctx) && blockedAppsCount > 0 } catch (_: Exception) { false }
        val timerCount = try { AppTimerManager.getAllLimitedPackages(ctx).size } catch (_: Exception) { 0 }
        val whiteOn = try { WhitelistManager.isEnabled(ctx) } catch (_: Exception) { false }
        val whiteCount = try { WhitelistManager.getAllowed(ctx).size } catch (_: Exception) { 0 }

        val storageReady = if (Build.VERSION.SDK_INT >= 30) {
            try { Environment.isExternalStorageManager() } catch (_: Exception) { false }
        } else {
            true
        }
        val fileScanOn = scannerOn || storageReady

        val uninstallGuardOn = try { ModeManager.hasUninstallProtection(ctx) } catch (_: Exception) { false }
        val settingsLockOn = try { ModeManager.hasSettingsProtection(ctx) } catch (_: Exception) { false }
        val adminGuardOn = uninstallGuardOn && try { PermissionHelper.isAdminActive(ctx) } catch (_: Exception) { false }
        val ownerLockOn = try { ModeManager.hasExtraProtection(ctx) } catch (_: Exception) { false }
        val hardOrExtra = try { !ProtectionGuard.isEasyMode(ctx) } catch (_: Exception) { false }
        val pinOn = try { TrustedPinManager.hasPin(ctx) } catch (_: Exception) { false }

        val notifOn = prefs.getBoolean("notifications_enabled", true)
        val manualCity = prefs.getString("manual_city", null)?.trim().orEmpty()
        val totalBlocks = try { StatsTracker.getTotal(ctx) } catch (_: Exception) { 0 }
        val logSaved = hasSavedLogFile(ctx) || totalBlocks > 0
        val usageTodayMin = try { StatsTracker.getUsageToday(ctx) } catch (_: Exception) { 0 }
        val usageMeta = when {
            usageTodayMin >= 60 -> "${usageTodayMin / 60}h ${usageTodayMin % 60}m"
            usageTodayMin > 0 -> "${usageTodayMin}m"
            else -> ""
        }

        val streakOn = try { StreakManager.isActive(ctx) } catch (_: Exception) { false }
        val streakDays = try { StreakManager.getCurrentStreak(ctx) } catch (_: Exception) { 0 }
        val goalsCount = try { GoalsManager.getAll(ctx).size } catch (_: Exception) { 0 }
        val rewardCount = try { RewardManager.getUnlockedCount(ctx) } catch (_: Exception) { 0 }
        val certCount = try { RewardManager.getCertificateCount(ctx) } catch (_: Exception) { 0 }
        val friendsCount = try { FriendChallengeManager.getFriends(ctx).size } catch (_: Exception) { 0 }
        val widgetCount = countPlacedWidgets(ctx)
        val soundOn = prefs.getBoolean("sound", true)
        val animOn = prefs.getBoolean("animation", true)
        val backupAcct = try { LocalBackupManager.accountCode(ctx) } catch (_: Exception) { "" }

        // Group 1: 10 features (5 full rows)
        val scanning = FeatureGroup(
            titleBn = "স্ক্যানিং ও AI সুরক্ষা",
            titleEn = "SCANNING & AI PROTECTION",
            accent = 0xFF00E676.toInt(),
            items = listOf(
                FeatureRow(R.drawable.ic_m3_shield, "স্ক্রিন স্ক্যান", "Screen Scan", scannerOn),
                FeatureRow(R.drawable.ic_m3_auto_awesome, "NSFW ইমেজ শিল্ড", "NSFW Image Shield", scannerOn),
                FeatureRow(R.drawable.ic_m3_play_circle, "ভিডিও স্ক্যান", "Video Scan", scannerOn),
                FeatureRow(R.drawable.ic_m3_palette, "রিজিয়ন ব্লার ওভারলে", "Region Blur", scannerOn && overlayOn),
                FeatureRow(R.drawable.ic_m3_public, "লিংক স্ক্যানার", "Link Scanner", scannerOn),
                FeatureRow(R.drawable.ic_m3_search, "ওয়েবসাইট অ্যানালাইসিস", "Website Analysis", scannerOn),
                FeatureRow(R.drawable.ic_m3_receipt_long, "টেক্সট অ্যানালাইজার", "Text Analyzer", scannerOn),
                FeatureRow(R.drawable.ic_m3_apps, "ফাইল স্ক্যান", "File Scan", fileScanOn),
                FeatureRow(R.drawable.ic_m3_play_circle, "রিলস ও শর্টস ব্লক", "Reels Block", reelsOn),
                FeatureRow(R.drawable.ic_m3_videogame_asset, "গ্যাম্বলিং শিল্ড", "Gambling Shield", scannerOn)
            )
        )

        // Group 2: 12 features (6 full rows)
        val filtering = FeatureGroup(
            titleBn = "ওয়েব, সার্চ ও অ্যাপ ব্লকিং",
            titleEn = "WEB, SEARCH & APP BLOCK",
            accent = 0xFF00E5FF.toInt(),
            items = listOf(
                FeatureRow(R.drawable.ic_m3_public, "সেফ ব্রাউজিং", "Safe Browsing", safeBrowseOn),
                FeatureRow(R.drawable.ic_m3_search, "সেফ সার্চ গার্ড", "SafeSearch", scannerOn),
                FeatureRow(
                    R.drawable.ic_m3_tune,
                    "সার্চ ফিল্টার",
                    "Search Filter",
                    searchOn,
                    if (searchWords > 0) "$searchWords" else ""
                ),
                FeatureRow(R.drawable.ic_m3_lock, "DNS ফিল্টার", "DNS Filter", dnsOn),
                FeatureRow(R.drawable.ic_m3_block, "প্যাটার্ন ব্লক", "Pattern Block", scannerOn),
                FeatureRow(
                    R.drawable.ic_m3_block,
                    "কাস্টম ব্লক",
                    "Custom Block",
                    customUrlCount > 0,
                    if (customUrlCount > 0) "$customUrlCount" else ""
                ),
                FeatureRow(
                    R.drawable.ic_m3_warning,
                    "ব্ল্যাকলিস্ট ওয়েব",
                    "Blacklist Web",
                    blackCount > 0,
                    when {
                        blackCount > 0 -> "$blackCount"
                        pendingCount > 0 -> "$pendingCount~"
                        else -> ""
                    }
                ),
                FeatureRow(
                    R.drawable.ic_m3_apps,
                    "অ্যাপ ব্লক",
                    "App Block",
                    appBlockOn,
                    if (blockedAppsCount > 0) "$blockedAppsCount" else ""
                ),
                FeatureRow(R.drawable.ic_m3_warning, "ক্ষতিকর অ্যাপ ব্লক", "Harmful App Block", scannerOn),
                FeatureRow(
                    R.drawable.ic_m3_timer,
                    "অ্যাপ টাইমার",
                    "App Timer",
                    timerCount > 0,
                    if (timerCount > 0) "$timerCount" else ""
                ),
                FeatureRow(
                    R.drawable.ic_m3_check_circle,
                    "হোয়াইটলিস্ট মোড",
                    "Whitelist Mode",
                    whiteOn,
                    if (whiteCount > 0) "$whiteCount" else ""
                ),
                FeatureRow(
                    R.drawable.ic_m3_auto_awesome,
                    "অটো রিস্ক লার্নিং",
                    "Auto Risk Learn",
                    scannerOn && (blackCount > 0 || pendingCount > 0),
                    if (pendingCount > 0) "$pendingCount~" else ""
                )
            )
        )

        // Group 3: 10 features (5 full rows)
        val antiTamper = FeatureGroup(
            titleBn = "সুরক্ষা লক ও অ্যান্টি-ট্যাম্পার",
            titleEn = "ANTI-TAMPER & LOCKS",
            accent = 0xFF40C4FF.toInt(),
            items = listOf(
                FeatureRow(R.drawable.ic_m3_shield, "আনইনস্টল গার্ড", "Uninstall Guard", uninstallGuardOn),
                FeatureRow(R.drawable.ic_m3_lock, "সেটিংস লক", "Settings Lock", settingsLockOn),
                FeatureRow(R.drawable.ic_m3_shield, "অ্যাডমিন গার্ড", "Admin Guard", adminGuardOn),
                FeatureRow(R.drawable.ic_m3_workspace_premium, "এক্সট্রা ওনার লক", "Extra Owner Lock", ownerLockOn),
                FeatureRow(R.drawable.ic_m3_warning, "টাচ এজ শিল্ড", "Touch Edge Shield", hardOrExtra),
                FeatureRow(R.drawable.ic_m3_notifications, "ওয়াচডগ গার্ড", "Watchdog Guard", hardOrExtra),
                FeatureRow(R.drawable.ic_m3_auto_awesome, "অটো রিস্টার্ট", "Auto Restart", true),
                FeatureRow(R.drawable.ic_m3_tune, "পারমিশন ম্যানেজার", "Permission Manager", hardOrExtra),
                FeatureRow(R.drawable.ic_m3_shield, "বুট গার্ড", "Boot Guard", true),
                FeatureRow(R.drawable.ic_m3_lock_open, "ট্রাস্টেড PIN", "Trusted PIN", pinOn)
            )
        )

        // Group 4: 6 features (3 full rows)
        val islamicAndAlerts = FeatureGroup(
            titleBn = "নোটিফিকেশন, লগ ও ইসলামিক টুলস",
            titleEn = "ALERTS, LOGS & ISLAMIC TOOLS",
            accent = 0xFFFFD54F.toInt(),
            items = listOf(
                FeatureRow(R.drawable.ic_m3_nights_stay, "নামাজের নোটিফিকেশন", "Prayer Notification", notifOn),
                FeatureRow(R.drawable.ic_m3_notifications, "দৈনিক নোটিফিকেশন", "Daily Notification", notifOn),
                FeatureRow(
                    R.drawable.ic_m3_wb_twilight,
                    "নামাজের সময়সূচি",
                    "Prayer Times",
                    true,
                    if (manualCity.isNotEmpty()) manualCity.take(10) else "Auto"
                ),
                FeatureRow(R.drawable.ic_m3_explore, "কিবলা কম্পাস", "Qibla Compass", true),
                FeatureRow(
                    R.drawable.ic_m3_receipt_long,
                    "ব্লক ও স্ক্যান লগ",
                    "Block Logs",
                    totalBlocks > 0,
                    if (totalBlocks > 0) "$totalBlocks" else ""
                ),
                FeatureRow(R.drawable.ic_m3_receipt_long, "লগ সেভ", "Log Save", logSaved)
            )
        )

        // Group 5: 8 features (4 full rows)
        val habitsAndWidgets = FeatureGroup(
            titleBn = "অভ্যাস, উইজেট ও রিওয়ার্ড",
            titleEn = "HABITS, WIDGETS & REWARDS",
            accent = 0xFFB388FF.toInt(),
            items = listOf(
                FeatureRow(
                    R.drawable.ic_m3_trophy,
                    "Iron Will স্ট্রিক",
                    "Iron Will Streak",
                    streakOn,
                    if (streakOn) "${streakDays}d" else ""
                ),
                FeatureRow(R.drawable.ic_m3_group, "স্ট্রাইক শেয়ার", "Strike Share", streakOn),
                FeatureRow(
                    R.drawable.ic_m3_target,
                    "গোলস ট্র্যাকার",
                    "Goals Tracker",
                    goalsCount > 0,
                    if (goalsCount > 0) "$goalsCount" else ""
                ),
                FeatureRow(
                    R.drawable.ic_m3_workspace_premium,
                    "রিওয়ার্ড ভল্ট",
                    "Reward Vault",
                    rewardCount > 0,
                    if (rewardCount > 0) "$rewardCount" else ""
                ),
                FeatureRow(
                    R.drawable.ic_m3_receipt_long,
                    "সার্টিফিকেট",
                    "Certificates",
                    certCount > 0,
                    if (certCount > 0) "$certCount" else ""
                ),
                FeatureRow(
                    R.drawable.ic_m3_group,
                    "ফ্রেন্ড চ্যালেঞ্জ",
                    "Friend Challenge",
                    friendsCount > 0,
                    if (friendsCount > 0) "$friendsCount" else ""
                ),
                FeatureRow(
                    R.drawable.ic_m3_apps,
                    "হোম উইজেট",
                    "Home Widgets",
                    widgetCount > 0,
                    if (widgetCount > 0) "$widgetCount" else ""
                ),
                FeatureRow(
                    R.drawable.ic_m3_timer,
                    "স্ক্রিন টাইম স্ট্যাটস",
                    "Screen Time",
                    usageTodayMin > 0,
                    usageMeta
                )
            )
        )

        // Group 6: 6 features (3 full rows)
        val backupAndPrefs = FeatureGroup(
            titleBn = "ব্যাকআপ, অফলাইন ও পছন্দ",
            titleEn = "BACKUP, OFFLINE & PREFS",
            accent = 0xFF69F0AE.toInt(),
            items = listOf(
                FeatureRow(
                    R.drawable.ic_m3_group,
                    "অফলাইন অ্যাকাউন্ট",
                    "Offline Account",
                    backupAcct.isNotBlank(),
                    backupAcct
                ),
                FeatureRow(R.drawable.ic_m3_shield, "অফলাইন মোড", "Offline Mode", true, "100%"),
                FeatureRow(R.drawable.ic_m3_lock, "এনক্রিপ্টেড ব্যাকআপ", "Encrypted Backup", backupAcct.isNotBlank()),
                FeatureRow(R.drawable.ic_m3_timer, "স্ট্রাইক পজ সেফটি", "Streak Pause", true),
                FeatureRow(R.drawable.ic_m3_volume_up, "সাউন্ড এফেক্ট", "Sound Effects", soundOn),
                FeatureRow(R.drawable.ic_m3_auto_awesome, "অ্যানিমেশন ও 3D", "Animations & 3D", animOn)
            )
        )

        return listOf(scanning, filtering, antiTamper, islamicAndAlerts, habitsAndWidgets, backupAndPrefs)
    }

    /** Returns Pair(activeCount, totalCount) for Settings live subtitle. */
    fun counts(ctx: Context): Pair<Int, Int> {
        val all = collectGroups(ctx).flatMap { it.items }
        return all.count { it.active } to all.size
    }

    fun summary(ctx: Context, isBn: Boolean): String {
        val (on, total) = counts(ctx)
        return if (isBn) {
            "$on/$total টি সার্ভিস সক্রিয় (শুধু দেখার জন্য)"
        } else {
            "$on/$total services active (read-only view)"
        }
    }

    fun show(ctx: Context, onDismiss: (() -> Unit)? = null) {
        val isBn = LanguageManager.isBangla(ctx)
        val density = ctx.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()
        fun dpf(v: Float): Float = v * density

        val groups = collectGroups(ctx)
        val allItems = groups.flatMap { it.items }
        val activeTotal = allItems.count { it.active }
        val totalCount = allItems.size.coerceAtLeast(1)

        val dialog = Dialog(ctx).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setCanceledOnTouchOutside(true)
            setCancelable(true)
        }

        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(14))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFA0D221A.toInt(), 0xFA050A08.toInt())
            ).apply {
                cornerRadius = dpf(24f)
                setStroke(dp(1), 0x5500E676)
            }
        }

        // Hero Header (no buttons)
        val hdr = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }

        val emblem = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply {
                marginEnd = dp(12)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x2200E676)
                setStroke(dp(1), 0x6600E676)
            }
        }
        emblem.addView(M3IconHelper.iconView(ctx, R.drawable.ic_m3_auto_awesome, 0xFF00E676.toInt(), 22).apply {
            layoutParams = FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER)
        })
        hdr.addView(emblem)

        val titleCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(ctx).apply {
            text = "Active Service"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFFFFFFFF.toInt())
        })
        titleCol.addView(TextView(ctx).apply {
            text = if (isBn) "সব সার্ভিসের লাইভ স্ট্যাটাস • পরিবর্তনযোগ্য নয়" else "Live overview • Read-only status"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(0xFF8CA59A.toInt())
        })
        hdr.addView(titleCol)

        hdr.addView(TextView(ctx).apply {
            text = "$activeTotal / $totalCount"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF00E676.toInt())
            setPadding(dp(11), dp(5), dp(11), dp(5))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpf(999f)
                setColor(0x2400E676)
                setStroke(dp(1), 0x6600E676)
            }
        })
        container.addView(hdr)

        // Glowing progress track
        val barTrack = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(6)
            ).apply { bottomMargin = dp(10) }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpf(999f)
                setColor(0x1EFFFFFF)
            }
        }
        val barFill = View(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT)
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xFF00C853.toInt(), 0xFF69F0AE.toInt())
            ).apply {
                cornerRadius = dpf(999f)
            }
        }
        barTrack.addView(barFill)
        container.addView(barTrack)
        barTrack.post {
            val lp = barFill.layoutParams
            lp.width = ((barTrack.width * activeTotal) / totalCount).coerceAtLeast(dp(8))
            barFill.layoutParams = lp
        }

        // Scrollable read-only showcase
        val scroll = ScrollView(ctx).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        val body = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(2), 0, dp(6))
        }

        for (group in groups) {
            val activeInGroup = group.items.count { it.active }
            val secHdr = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(12)
                    bottomMargin = dp(7)
                }
            }
            secHdr.addView(View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(dp(3), dp(12)).apply { marginEnd = dp(7) }
                background = GradientDrawable().apply {
                    cornerRadius = dpf(99f)
                    setColor(group.accent)
                }
            })
            secHdr.addView(TextView(ctx).apply {
                text = if (isBn) group.titleBn else group.titleEn
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.08f
                setTextColor(0xFFC6DBD1.toInt())
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            secHdr.addView(TextView(ctx).apply {
                text = "$activeInGroup/${group.items.size}"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (activeInGroup == group.items.size) 0xFF00E676.toInt() else group.accent)
            })
            body.addView(secHdr)

            var i = 0
            while (i < group.items.size) {
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(8) }
                }

                fun makeReadOnlyTile(item: FeatureRow, marginEndDp: Int): View {
                    val accent = if (item.active) group.accent else 0xFF6B7F76.toInt()
                    val cardBg = if (item.active) {
                        GradientDrawable(
                            GradientDrawable.Orientation.TL_BR,
                            intArrayOf(0xEE112D21.toInt(), 0xEE07120D.toInt())
                        ).apply {
                            cornerRadius = dpf(14f)
                            setStroke(dp(1), Tilt3DHelper.blendAlpha(group.accent, 115))
                        }
                    } else {
                        GradientDrawable().apply {
                            cornerRadius = dpf(14f)
                            setColor(0x990D1512.toInt())
                            setStroke(dp(1), 0x1EFFFFFF)
                        }
                    }

                    return LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        alpha = if (item.active) 1.0f else 0.40f
                        isClickable = false
                        isFocusable = false
                        setPadding(dp(10), dp(10), dp(10), dp(10))
                        background = cardBg
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            if (marginEndDp > 0) marginEnd = dp(marginEndDp)
                        }

                        val iconWrap = FrameLayout(ctx).apply {
                            layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply {
                                marginEnd = dp(8)
                            }
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.RECTANGLE
                                cornerRadius = dpf(9f)
                                setColor(if (item.active) Tilt3DHelper.blendAlpha(group.accent, 38) else 0x14FFFFFF)
                            }
                        }
                        iconWrap.addView(M3IconHelper.iconView(ctx, item.iconRes, accent, 16).apply {
                            layoutParams = FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER)
                        })
                        addView(iconWrap)

                        val col = LinearLayout(ctx).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        }
                        col.addView(TextView(ctx).apply {
                            text = if (isBn) item.titleBn else item.titleEn
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                            typeface = Typeface.DEFAULT_BOLD
                            setTextColor(0xFFFFFFFF.toInt())
                            maxLines = 1
                        })
                        val statusLine = LinearLayout(ctx).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            ).apply { topMargin = dp(2) }
                        }
                        statusLine.addView(View(ctx).apply {
                            layoutParams = LinearLayout.LayoutParams(dp(6), dp(6)).apply { marginEnd = dp(4) }
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.OVAL
                                setColor(accent)
                            }
                        })
                        statusLine.addView(TextView(ctx).apply {
                            text = if (item.active) (if (isBn) "চালু" else "ON") else (if (isBn) "বন্ধ" else "OFF")
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                            typeface = Typeface.DEFAULT_BOLD
                            setTextColor(accent)
                        })
                        if (item.meta.isNotBlank()) {
                            statusLine.addView(TextView(ctx).apply {
                                text = " • ${item.meta}"
                                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
                                setTextColor(0xFFA0B8AC.toInt())
                                maxLines = 1
                            })
                        }
                        col.addView(statusLine)
                        addView(col)
                    }
                }

                row.addView(makeReadOnlyTile(group.items[i], if (i + 1 < group.items.size) 8 else 0))
                if (i + 1 < group.items.size) {
                    row.addView(makeReadOnlyTile(group.items[i + 1], 0))
                } else {
                    row.addView(View(ctx).apply {
                        layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                    })
                }
                body.addView(row)
                i += 2
            }
        }

        scroll.addView(body)
        container.addView(scroll)

        // Minimal non-button caption (dismiss by tapping outside or pressing Back)
        container.addView(TextView(ctx).apply {
            text = if (isBn) "বাইরে ট্যাপ করুন বা Back চাপুন" else "Tap outside or press Back to close"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTextColor(0xFF5F786C.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(2))
        })

        dialog.setContentView(container)
        val dm = ctx.resources.displayMetrics
        dialog.window?.setLayout((dm.widthPixels * 0.94f).toInt(), (dm.heightPixels * 0.84f).toInt())
        dialog.setOnDismissListener { onDismiss?.invoke() }
        dialog.show()
    }
}
