/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.util.LruCache
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.util.concurrent.Executors

class BlockedAppsActivity : AppCompatActivity() {

    private var showSystem = false
    private var revertingSwitch = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val loadExecutor = Executors.newSingleThreadExecutor()
    private val iconExecutor = Executors.newFixedThreadPool(2)
    private val iconCache = LruCache<String, Drawable>(120)

    private var listView: ListView? = null
    private var pinHeaderView: TextView? = null
    private var adapter: AppsAdapter? = null
    private val rows = ArrayList<ListRow>()
    private var loadGeneration = 0
    private var hasLoadedOnce = false

    private sealed class ListRow {
        data class Header(val title: String) : ListRow()
        data class AppItem(
            val app: ApplicationInfo,
            val pkg: String,
            val label: String,
            val isGame: Boolean,
            var isBlocked: Boolean,
            var limitMin: Int,
            var usedMin: Int
        ) : ListRow()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_blocked_apps)

        findViewById<View>(R.id.btnBack)?.setOnClickListener { finish() }

        val sw = findViewById<Switch>(R.id.swBlockEnabled)
        sw?.isChecked = BlockedAppsManager.isEnabled(this)
        sw?.setOnCheckedChangeListener { _, on ->
            if (revertingSwitch) return@setOnCheckedChangeListener
            if (!on && BlockedAppsManager.isEnabled(this)) {
                TrustedPinDialogs.requirePinOrPassword(
                    this,
                    onFail = { revertingSwitch = true; sw.isChecked = true; revertingSwitch = false }
                ) {
                    BlockedAppsManager.setEnabled(this, false)
                    Toast.makeText(this, "Blocking disabled", Toast.LENGTH_SHORT).show()
                }
            } else {
                BlockedAppsManager.setEnabled(this, on)
                Toast.makeText(
                    this,
                    if (on) "Blocking active" else "Blocking disabled",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        findViewById<View>(R.id.btnToggleSystem)?.setOnClickListener {
            showSystem = !showSystem
            findViewById<TextView>(R.id.tvSystemLabel)?.text =
                if (showSystem) "Hide System" else "Show System"
            loadAppsAsync()
        }

        setupVirtualizedList()
        loadAppsAsync()
        TrustedPinDialogs.offerSetup(this) { refreshPinHeader() }
    }

    override fun onResume() {
        super.onResume()
        refreshPinHeader()
        if (hasLoadedOnce) {
            refreshExistingRowStates()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        loadGeneration++
        try { loadExecutor.shutdownNow() } catch (_: Exception) {}
        try { iconExecutor.shutdownNow() } catch (_: Exception) {}
    }

    private fun setupVirtualizedList() {
        val container = findViewById<LinearLayout>(R.id.appsContainer) ?: return
        val scroll = container.parent as? ScrollView
        val rootParent = scroll?.parent as? ViewGroup

        val lv = ListView(this).apply {
            divider = null
            dividerHeight = 0
            isFastScrollEnabled = false
            isVerticalScrollBarEnabled = true
            scrollBarStyle = View.SCROLLBARS_OUTSIDE_OVERLAY
            val pad = (12 * resources.displayMetrics.density).toInt()
            val padEnd = (22 * resources.displayMetrics.density).toInt()
            setPadding(pad, 0, padEnd, pad)
            clipToPadding = false
        }

        val pinView = TextView(this).apply {
            setTextColor(0xFF00E676.toInt())
            textSize = 14f
            setPadding(24, 24, 24, 24)
            setOnClickListener {
                TrustedPinDialogs.manage(this@BlockedAppsActivity) { refreshPinHeader() }
            }
        }
        pinHeaderView = pinView
        refreshPinHeader()
        lv.addHeaderView(pinView, null, true)

        val appAdapter = AppsAdapter()
        adapter = appAdapter
        lv.adapter = appAdapter
        listView = lv

        if (scroll != null && rootParent != null) {
            val idx = rootParent.indexOfChild(scroll)
            val lp = scroll.layoutParams
            rootParent.removeViewAt(idx)
            rootParent.addView(lv, idx, lp)
        } else {
            container.removeAllViews()
            container.addView(
                lv,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.MATCH_PARENT
                )
            )
        }
    }

    private fun refreshPinHeader() {
        val tv = pinHeaderView ?: return
        val has = TrustedPinManager.hasPin(this)
        val label = LanguageManager.pick(
            this,
            "বিশ্বস্ত ব্যক্তির PIN: " + (if (has) "চালু (পরিবর্তনে চাপুন)" else "সেট করা নেই (সেট করতে চাপুন)"),
            "Trusted person PIN: " + (if (has) "ON (tap to manage)" else "not set (tap to set)"),
            "भरोसेमंद व्यक्ति का PIN: " + (if (has) "चालू (बदलने के लिए दबाएँ)" else "सेट नहीं (सेट करने के लिए दबाएँ)")
        )
        tv.text = label
        tv.gravity = Gravity.CENTER_VERTICAL
        M3IconHelper.setLeadingIcon(tv, if (has) R.drawable.ic_m3_lock else R.drawable.ic_m3_lock_open, if (has) 0xFF00E676.toInt() else 0xFFFFD54F.toInt(), 18, 8)
    }

    private fun refreshExistingRowStates() {
        if (rows.isEmpty()) return
        val blocked = BlockedAppsManager.getBlocked(this)
        val limitedPkgs = rows.mapNotNull { (it as? ListRow.AppItem)?.takeIf { item -> item.limitMin > 0 || AppTimerManager.getLimitMinutes(this, item.pkg) > 0 }?.pkg }
        val usedMap = AppTimerManager.getUsedMinutesMapToday(this, limitedPkgs)
        for (row in rows) {
            if (row is ListRow.AppItem) {
                row.isBlocked = blocked.contains(row.pkg)
                row.limitMin = AppTimerManager.getEffectiveLimitMinutes(this, row.pkg)
                row.usedMin = usedMap[row.pkg] ?: row.usedMin
            }
        }
        adapter?.notifyDataSetChanged()
    }

    private fun loadAppsAsync() {
        val gen = ++loadGeneration
        val includeSystem = showSystem
        val ctx = applicationContext

        rows.clear()
        rows.add(
            ListRow.Header(
                LanguageManager.pick(this, "অ্যাপ তালিকা লোড হচ্ছে...", "Loading apps...", "ऐप लोड हो रहे हैं...")
            )
        )
        adapter?.notifyDataSetChanged()

        loadExecutor.execute {
            val built = try {
                val pm = ctx.packageManager
                val all = getAllAppsFast(pm, includeSystem)
                val blocked = BlockedAppsManager.getBlocked(ctx)

                val items = ArrayList<ListRow.AppItem>(all.size)
                val pkgsNeedingUsage = ArrayList<String>()

                for (ai in all) {
                    val pkg = ai.packageName ?: continue
                    val label = try {
                        pm.getApplicationLabel(ai).toString().trim()
                    } catch (_: Exception) {
                        pkg
                    }
                    if (label.isBlank() || label == pkg) continue

                    val isGame = AppCategoryHelper.isGame(ctx, pkg)
                    val limitMin = AppTimerManager.getEffectiveLimitMinutes(ctx, pkg)
                    if (limitMin > 0) pkgsNeedingUsage.add(pkg)

                    items.add(
                        ListRow.AppItem(
                            app = ai,
                            pkg = pkg,
                            label = label,
                            isGame = isGame,
                            isBlocked = blocked.contains(pkg),
                            limitMin = limitMin,
                            usedMin = 0
                        )
                    )
                }

                // Single batched UsageStats query only for apps that actually have a timer set
                val usageMap = AppTimerManager.getUsedMinutesMapToday(ctx, pkgsNeedingUsage)
                for (item in items) {
                    if (item.limitMin > 0) {
                        item.usedMin = usageMap[item.pkg] ?: 0
                    }
                }

                val userApps = items
                    .filter { (it.app.flags and ApplicationInfo.FLAG_SYSTEM) == 0 }
                    .sortedBy { it.label.lowercase() }

                val systemApps = if (includeSystem) {
                    items
                        .filter { (it.app.flags and ApplicationInfo.FLAG_SYSTEM) != 0 }
                        .sortedBy { it.label.lowercase() }
                } else emptyList()

                val out = ArrayList<ListRow>(userApps.size + systemApps.size + 4)
                if (userApps.isNotEmpty()) {
                    out.add(ListRow.Header("USER APPS (${userApps.size})"))
                    out.addAll(userApps)
                } else {
                    out.add(ListRow.Header("No user apps found"))
                }
                if (includeSystem && systemApps.isNotEmpty()) {
                    out.add(ListRow.Header("SYSTEM APPS (${systemApps.size})"))
                    out.addAll(systemApps)
                }
                out
            } catch (_: Exception) {
                emptyList()
            }

            mainHandler.post {
                if (isFinishing || isDestroyed || gen != loadGeneration) return@post
                hasLoadedOnce = true
                rows.clear()
                rows.addAll(built)
                adapter?.notifyDataSetChanged()
            }
        }
    }

    private fun getAllAppsFast(pm: PackageManager, includeSystem: Boolean): List<ApplicationInfo> {
        val result = ArrayList<ApplicationInfo>()
        val seen = HashSet<String>()

        try {
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val list = if (Build.VERSION.SDK_INT >= 33) {
                pm.queryIntentActivities(i, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(i, 0)
            }
            for (ri in list) {
                val ai = ri.activityInfo?.applicationInfo ?: continue
                val pkg = ai.packageName ?: continue
                if (pkg == packageName ||
                    BlockerAccessibilityService.isCriticalSettingsOrSystemPkg(this, pkg) ||
                    !seen.add(pkg)
                ) continue
                result.add(ai)
            }
        } catch (_: Exception) {}

        if (includeSystem) {
            try {
                // Use 0 flags (never GET_META_DATA) to avoid TransactionTooLargeException / heavy IPC
                val installed = if (Build.VERSION.SDK_INT >= 33) {
                    pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getInstalledApplications(0)
                }
                for (ai in installed) {
                    val pkg = ai.packageName ?: continue
                    if (pkg == packageName ||
                        BlockerAccessibilityService.isCriticalSettingsOrSystemPkg(this, pkg) ||
                        seen.contains(pkg)
                    ) continue
                    if (pkg.startsWith("android.") || pkg.contains(".overlay.") ||
                        pkg.contains(".plugin.") || pkg.endsWith(".stub")
                    ) continue
                    seen.add(pkg)
                    result.add(ai)
                }
            } catch (_: Exception) {}
        }

        return result
    }

    private inner class AppsAdapter : BaseAdapter() {

        override fun getCount(): Int = rows.size
        override fun getItem(position: Int): Any = rows[position]
        override fun getItemId(position: Int): Long = position.toLong()
        override fun getViewTypeCount(): Int = 2
        override fun getItemViewType(position: Int): Int =
            if (rows[position] is ListRow.Header) 0 else 1

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            return when (val row = rows[position]) {
                is ListRow.Header -> {
                    val tv = (convertView as? TextView) ?: TextView(this@BlockedAppsActivity).apply {
                        setTextColor(0xFF00E676.toInt())
                        textSize = 11f
                        setPadding(16, 24, 16, 12)
                        letterSpacing = 0.2f
                    }
                    tv.text = row.title
                    tv
                }
                is ListRow.AppItem -> bindAppRow(row, convertView, parent)
            }
        }

        private fun bindAppRow(item: ListRow.AppItem, convertView: View?, parent: ViewGroup): View {
            val view: View
            val holder: RowHolder
            if (convertView != null && convertView.tag is RowHolder) {
                view = convertView
                holder = convertView.tag as RowHolder
            } else {
                view = layoutInflater.inflate(R.layout.item_whitelist_app, parent, false)
                val ivIcon = view.findViewById<ImageView>(R.id.ivAppIcon)
                val tvName = view.findViewById<TextView>(R.id.tvAppName)
                val tvPkg = view.findViewById<TextView>(R.id.tvAppPkg)
                val sw = view.findViewById<Switch>(R.id.swAppAllowed)
                // Null-safe lookup + fallback programmatic timer button if XML differs
                val btnTimer = view.findViewById<TextView?>(R.id.btnAppTimer) ?: run {
                    val fallback = TextView(this@BlockedAppsActivity).apply {
                        textSize = 11f
                        setPadding(16, 10, 16, 10)
                    }
                    if (view is LinearLayout && sw != null) {
                        val swIdx = view.indexOfChild(sw).coerceAtLeast(view.childCount)
                        view.addView(fallback, swIdx)
                    }
                    fallback
                }
                holder = RowHolder(ivIcon, tvName, tvPkg, btnTimer, sw)
                view.tag = holder
            }

            holder.boundPkg = item.pkg
            holder.tvName?.let { tv ->
                tv.text = item.label
                if (item.isGame) {
                    M3IconHelper.setTrailingIcon(tv, R.drawable.ic_m3_videogame_asset, 0xFF00E5FF.toInt(), 16, 6)
                } else {
                    M3IconHelper.clearIcons(tv)
                }
            }
            updateRowTimerTexts(item, holder.btnTimer, holder.tvPkg)

            // Lazy cached icon loading on background pool
            val cachedIcon = iconCache.get(item.pkg)
            if (cachedIcon != null) {
                holder.ivIcon?.setImageDrawable(cachedIcon)
            } else {
                holder.ivIcon?.setImageResource(R.drawable.ic_goal)
                val targetPkg = item.pkg
                val appInfo = item.app
                iconExecutor.execute {
                    val loaded = try {
                        packageManager.getApplicationIcon(appInfo)
                    } catch (_: Exception) {
                        null
                    }
                    if (loaded != null) {
                        iconCache.put(targetPkg, loaded)
                        mainHandler.post {
                            if (!isFinishing && !isDestroyed && holder.boundPkg == targetPkg) {
                                holder.ivIcon?.setImageDrawable(loaded)
                            }
                        }
                    }
                }
            }

            holder.btnTimer.visibility = View.VISIBLE
            holder.btnTimer.setOnClickListener {
                openTimerDialog(item)
            }

            val sw = holder.sw
            if (sw != null) {
                sw.setOnTouchListener { v, ev ->
                    when (ev.actionMasked) {
                        MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                            v.parent?.requestDisallowInterceptTouchEvent(true)
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                            v.parent?.requestDisallowInterceptTouchEvent(false)
                    }
                    false
                }
                sw.setOnCheckedChangeListener(null)
                sw.isChecked = item.isBlocked
                sw.setOnCheckedChangeListener { _, isChecked ->
                    if (!isChecked && BlockedAppsManager.isBlocked(this@BlockedAppsActivity, item.pkg)) {
                        TrustedPinDialogs.requirePinOrPassword(
                            this@BlockedAppsActivity,
                            onFail = {
                                item.isBlocked = true
                                sw.setOnCheckedChangeListener(null)
                                sw.isChecked = true
                                notifyDataSetChanged()
                            }
                        ) {
                            item.isBlocked = false
                            BlockedAppsManager.setBlocked(this@BlockedAppsActivity, item.pkg, false)
                        }
                    } else {
                        item.isBlocked = isChecked
                        BlockedAppsManager.setBlocked(this@BlockedAppsActivity, item.pkg, isChecked)
                        if (isChecked && !BlockedAppsManager.isEnabled(this@BlockedAppsActivity)) {
                            BlockedAppsManager.setEnabled(this@BlockedAppsActivity, true)
                            revertingSwitch = true
                            findViewById<Switch>(R.id.swBlockEnabled)?.isChecked = true
                            revertingSwitch = false
                        }
                    }
                }
                view.setOnClickListener(null)
                view.isClickable = false
            }
            return view
        }
    }

    private class RowHolder(
        val ivIcon: ImageView?,
        val tvName: TextView?,
        val tvPkg: TextView?,
        val btnTimer: TextView,
        val sw: Switch?,
        var boundPkg: String = ""
    )

    private fun updateRowTimerTexts(item: ListRow.AppItem, btnTimer: TextView, tvPkg: TextView?) {
        if (item.limitMin > 0) {
            btnTimer.text = "${item.limitMin}m"
            btnTimer.setTextColor(0xFF00E676.toInt())
            M3IconHelper.setLeadingIcon(btnTimer, R.drawable.ic_m3_timer, 0xFF00E676.toInt(), 14, 4)
            tvPkg?.visibility = View.VISIBLE
            tvPkg?.text = LanguageManager.pick(
                this,
                "আজ ব্যবহার: ${item.usedMin}/${item.limitMin} মিনিট",
                "Today: ${item.usedMin}m / ${item.limitMin}m limit",
                "आज उपयोग: ${item.usedMin}/${item.limitMin} मिनट"
            )
            tvPkg?.setTextColor(
                if (item.usedMin >= item.limitMin) 0xFFFF5252.toInt() else 0xFF00E5FF.toInt()
            )
        } else if (item.isGame) {
            btnTimer.text = LanguageManager.pick(this, "টাইমার", "Timer", "टाइमर")
            btnTimer.setTextColor(0xFF00E5FF.toInt())
            M3IconHelper.setLeadingIcon(btnTimer, R.drawable.ic_m3_timer, 0xFF00E5FF.toInt(), 14, 4)
            tvPkg?.visibility = View.VISIBLE
            tvPkg?.text = LanguageManager.pick(
                this,
                "গেম (অ্যাপ ব্লক ও টাইমার চালু — সার্চ/স্ক্যান বন্ধ)",
                "Game (App Block & Timer ON — Scan OFF)",
                "गेम (ऐप ब्लॉक व टाइमर चालू — स्कैन बंद)"
            )
            tvPkg?.setTextColor(0xFF8FA39A.toInt())
        } else {
            btnTimer.text = LanguageManager.pick(this, "টাইমার", "Timer", "टाइमर")
            btnTimer.setTextColor(0xFF00E5FF.toInt())
            M3IconHelper.setLeadingIcon(btnTimer, R.drawable.ic_m3_timer, 0xFF00E5FF.toInt(), 14, 4)
            tvPkg?.visibility = View.GONE
        }
    }

    private fun openTimerDialog(item: ListRow.AppItem) {
        if (isFinishing || isDestroyed) return
        val currentLimit = AppTimerManager.getLimitMinutes(this, item.pkg)
        val presets = intArrayOf(15, 30, 45, 60, 90, 120)
        val options = mutableListOf<String>()
        for (m in presets) {
            val tag = if (m == currentLimit) " (Current)" else ""
            options.add(
                LanguageManager.pick(this, "দৈনিক $m মিনিট$tag", "$m min / day$tag", "दैनिक $m मिनट$tag")
            )
        }
        options.add(LanguageManager.pick(this, "কাস্টম সময় লিখুন...", "Custom minutes...", "कस्टम मिनट लिखें..."))
        if (currentLimit > 0) {
            options.add(LanguageManager.pick(this, "টাইমার বন্ধ করুন (PIN লাগবে)", "Remove timer (PIN)", "टाइमर हटाएँ (PIN)"))
        }

        try {
            AlertDialog.Builder(this)
                .setIcon(M3IconHelper.tintedDrawable(this, R.drawable.ic_m3_timer, 0xFF00E5FF.toInt(), 24))
                .setTitle(item.label)
                .setItems(options.toTypedArray()) { _, which ->
                    when {
                        which < presets.size -> applyTimerChoice(item, presets[which], currentLimit)
                        which == presets.size -> promptCustomMinutes(item, currentLimit)
                        else -> applyTimerChoice(item, 0, currentLimit)
                    }
                }
                .setNegativeButton(LanguageManager.pick(this, "বাতিল", "Cancel", "रद्द"), null)
                .show()
        } catch (_: Exception) {}
    }

    private fun promptCustomMinutes(item: ListRow.AppItem, currentLimit: Int) {
        if (isFinishing || isDestroyed) return
        val input = EditText(this).apply {
            hint = LanguageManager.pick(this@BlockedAppsActivity, "মিনিট (১ - ৬০০)", "Minutes (1 - 600)", "मिनट (1 - 600)")
            inputType = InputType.TYPE_CLASS_NUMBER
            gravity = Gravity.CENTER
            textSize = 18f
        }
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
            addView(input)
        }
        try {
            AlertDialog.Builder(this)
                .setIcon(M3IconHelper.tintedDrawable(this, R.drawable.ic_m3_timer, 0xFF00E5FF.toInt(), 24))
                .setTitle(item.label)
                .setView(wrap)
                .setPositiveButton("OK") { _, _ ->
                    val mins = input.text.toString().trim().toIntOrNull()
                    if (mins == null || mins !in 1..600) {
                        Toast.makeText(this, "1 - 600", Toast.LENGTH_SHORT).show()
                    } else {
                        applyTimerChoice(item, mins, currentLimit)
                    }
                }
                .setNegativeButton(LanguageManager.pick(this, "বাতিল", "Cancel", "रद्द"), null)
                .show()
        } catch (_: Exception) {}
    }

    private fun applyTimerChoice(item: ListRow.AppItem, newMin: Int, oldMin: Int) {
        val turningOffPermBlock = newMin > 0 && item.isBlocked
        val needsPin = (oldMin > 0 && (newMin == 0 || newMin > oldMin)) || turningOffPermBlock
        val commit = {
            if (turningOffPermBlock) {
                item.isBlocked = false
                BlockedAppsManager.setBlocked(this, item.pkg, false)
            }
            AppTimerManager.setLimitMinutes(this, item.pkg, newMin)
            item.limitMin = AppTimerManager.getEffectiveLimitMinutes(this, item.pkg)
            item.usedMin = if (item.limitMin > 0) AppTimerManager.getUsedMinutesToday(this, item.pkg) else 0
            adapter?.notifyDataSetChanged()
            Toast.makeText(
                this,
                if (newMin > 0) LanguageManager.pick(this, "দৈনিক $newMin মিনিট সেট হয়েছে", "Daily limit: ${newMin}m", "दैनिक सीमा: $newMin मिनट")
                else LanguageManager.pick(this, "টাইমার বন্ধ হয়েছে", "Timer removed", "टाइमर हटाया गया"),
                Toast.LENGTH_SHORT
            ).show()
        }

        if (needsPin) {
            TrustedPinDialogs.requirePinOrPassword(this) { commit() }
        } else {
            commit()
        }
    }
}
