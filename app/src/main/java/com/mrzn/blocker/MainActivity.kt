package com.mrzn.blocker

/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment

class MainActivity : AppCompatActivity() {

    private var currentTab = -1
    private val tabHistory = ArrayDeque<Int>()

    private data class NavItem(
        val container: View,
        val icon: ImageView,
        val label: TextView
    )

    private val navItems = mutableListOf<NavItem>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        navItems.add(NavItem(findViewById(R.id.navHome),
            findViewById(R.id.icNavHome), findViewById(R.id.tvNavHome)))
        navItems.add(NavItem(findViewById(R.id.navGoals),
            findViewById(R.id.icNavGoals), findViewById(R.id.tvNavGoals)))
        navItems.add(NavItem(findViewById(R.id.navMilestones),
            findViewById(R.id.icNavMilestones), findViewById(R.id.tvNavMilestones)))
        navItems.add(NavItem(findViewById(R.id.navProgress),
            findViewById(R.id.icNavProgress), findViewById(R.id.tvNavProgress)))
        navItems.add(NavItem(findViewById(R.id.navSettings),
            findViewById(R.id.icNavSettings), findViewById(R.id.tvNavSettings)))

        navItems.forEachIndexed { i, item ->
            item.container.setOnClickListener { switchTab(i) }
        }

        try { startService(Intent(this, WidgetUpdateService::class.java)) }
        catch (_: Exception) {}


        try { AppLog.d("MAIN", "MainActivity onCreate") } catch (_: Exception) {}

        // Request overlay permission on first launch
        try {
            if (!android.provider.Settings.canDrawOverlays(this)) {
                val i = Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                    data = android.net.Uri.parse("package:$packageName")
                }
                startActivity(i)
            }
        } catch (_: Exception) {}

        // Request storage permission (for external log storage)
        try {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                if (!android.os.Environment.isExternalStorageManager()) {
                    val i = Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                    i.data = android.net.Uri.parse("package:$packageName")
                    try { startActivity(i) } catch (_: Exception) {}
                }
            }
        } catch (_: Exception) {}

        // ★ Notification Permission Request (Android 13+)
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                if (androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    androidx.core.app.ActivityCompat.requestPermissions(this, arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001)
                }
            }
        } catch (_: Exception) {}

        // ★ Test Notification (Ensure it works)



        switchTab(0, addHistory = false)
    }

    override fun onResume() {
        super.onResume()
        try {
            val i = Intent(this, WatchdogService::class.java)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i)
            else startService(i)
            AppLog.d("MAIN", "WatchdogService started from MainActivity")
        } catch (e: Exception) {
            AppLog.e("MAIN", "WatchdogService fail: ${e.message}")
        }

        // ★ ৩ দিনে একবার আপডেট চেক করবে (বারবার নোটিফিকেশন এড়াতে)
        try {
            val prefs = getSharedPreferences("mrzn_settings", MODE_PRIVATE)
            val lastCheck = prefs.getLong("last_update_check", 0L)
            val now = System.currentTimeMillis()
            if (now - lastCheck > 3L * 24 * 60 * 60 * 1000) {
                prefs.edit().putLong("last_update_check", now).apply()
            }
        } catch (_: Exception) {}

        // ★ মেইন অ্যাক্টিভিটি ওপেন হলেই চেক-ইন করব
        try { StreakManager.checkInToday(this) } catch (_: Exception) {}
        try { IronWillWidget.updateAll(this) } catch (_: Exception) {}
    }

    private fun switchTab(index: Int, addHistory: Boolean = true) {
        if (currentTab == index) return
        if (addHistory && currentTab >= 0) {
            tabHistory.addLast(currentTab)
            while (tabHistory.size > 10) tabHistory.removeFirst()
        }
        val fragment: Fragment = when (index) {
            0 -> HomeFragment()
            1 -> GoalsFragment()
            2 -> MilestonesFragment()
            3 -> ProgressFragment()
            4 -> SettingsFragment()
            else -> HomeFragment()
        }
        try {
            supportFragmentManager.beginTransaction()
                .replace(R.id.contentFrame, fragment)
                .commitAllowingStateLoss()
            currentTab = index
            updateNavHighlight(index)
        } catch (e: Exception) {
            AppLog.e("MAIN", "Fragment swap fail", e)
        }
    }

    private fun updateNavHighlight(selected: Int) {
        val activeColor = 0xFF00E676.toInt()
        val inactiveColor = 0xFF8FA39A.toInt()
        navItems.forEachIndexed { i, item ->
            if (i == selected) {
                item.icon.alpha = 1f
                item.label.setTextColor(activeColor)
            } else {
                item.icon.alpha = 0.5f
                item.label.setTextColor(inactiveColor)
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (tabHistory.isNotEmpty()) {
            val prev = tabHistory.removeLast()
            switchTab(prev, addHistory = false)
            return
        }
        if (currentTab != 0) {
            switchTab(0, addHistory = false)
            return
        }
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }
}
