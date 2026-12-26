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
import android.util.LruCache
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.util.concurrent.Executors

class WhitelistActivity : AppCompatActivity() {

    private var showSystem = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val loadExecutor = Executors.newSingleThreadExecutor()
    private val iconExecutor = Executors.newFixedThreadPool(2)
    private val iconCache = LruCache<String, Drawable>(120)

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
            var allowed: Boolean
        ) : ListRow()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_whitelist)

        findViewById<View>(R.id.btnBack)?.setOnClickListener { finish() }

        val sw = findViewById<Switch>(R.id.swWhitelist)
        sw?.isChecked = WhitelistManager.isEnabled(this)
        sw?.setOnCheckedChangeListener { _, on ->
            WhitelistManager.setEnabled(this, on)
            Toast.makeText(
                this,
                if (on) "Whitelist ON" else "Whitelist OFF",
                Toast.LENGTH_SHORT
            ).show()
        }

        findViewById<View>(R.id.btnToggleSystem)?.setOnClickListener {
            showSystem = !showSystem
            findViewById<TextView>(R.id.tvSystemLabel)?.text =
                if (showSystem) "Hide System Apps" else "Show System Apps"
            loadAppsAsync()
        }

        setupVirtualizedList()
        loadAppsAsync()
    }

    override fun onResume() {
        super.onResume()
        if (hasLoadedOnce && rows.isNotEmpty()) {
            val allowed = WhitelistManager.getAllowed(this)
            for (r in rows) {
                if (r is ListRow.AppItem) r.allowed = allowed.contains(r.pkg)
            }
            adapter?.notifyDataSetChanged()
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

        val appAdapter = AppsAdapter()
        adapter = appAdapter
        lv.adapter = appAdapter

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

    private fun loadAppsAsync() {
        val gen = ++loadGeneration
        val includeSystem = showSystem
        val ctx = applicationContext

        rows.clear()
        rows.add(ListRow.Header("Loading apps..."))
        adapter?.notifyDataSetChanged()

        loadExecutor.execute {
            val built = try {
                val pm = ctx.packageManager
                val all = getAllAppsFast(pm, includeSystem)
                val allowed = WhitelistManager.getAllowed(ctx)

                val items = ArrayList<ListRow.AppItem>(all.size)
                for (ai in all) {
                    val pkg = ai.packageName ?: continue
                    val label = try {
                        pm.getApplicationLabel(ai).toString().trim()
                    } catch (_: Exception) {
                        pkg
                    }
                    if (label.isBlank() || label == pkg) continue
                    items.add(ListRow.AppItem(ai, pkg, label, allowed.contains(pkg)))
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
                if (pkg == packageName || !seen.add(pkg)) continue
                result.add(ai)
            }
        } catch (_: Exception) {}

        if (includeSystem) {
            try {
                val installed = if (Build.VERSION.SDK_INT >= 33) {
                    pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getInstalledApplications(0)
                }
                val skipPkgs = WordStore.list(this, "skip_pkg_list")
                for (ai in installed) {
                    val pkg = ai.packageName ?: continue
                    if (pkg == packageName || seen.contains(pkg)) continue
                    if (pkg.startsWith("com.android.") && !skipPkgs.any { pkg == it || pkg.startsWith("$it.") }) continue
                    if (pkg.startsWith("android.") || pkg.contains(".overlay.") ||
                        pkg.contains(".plugin.") || pkg.contains("systemui.overlay") || pkg.endsWith(".stub")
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
                    val tv = (convertView as? TextView) ?: TextView(this@WhitelistActivity).apply {
                        setTextColor(0xFF00E676.toInt())
                        textSize = 11f
                        setPadding(16, 24, 16, 12)
                        letterSpacing = 0.2f
                    }
                    tv.text = row.title
                    tv
                }
                is ListRow.AppItem -> bindRow(row, convertView, parent)
            }
        }

        private fun bindRow(item: ListRow.AppItem, convertView: View?, parent: ViewGroup): View {
            val view: View
            val holder: RowHolder
            if (convertView != null && convertView.tag is RowHolder) {
                view = convertView
                holder = convertView.tag as RowHolder
            } else {
                view = layoutInflater.inflate(R.layout.item_whitelist_app, parent, false)
                holder = RowHolder(
                    view.findViewById(R.id.ivAppIcon),
                    view.findViewById(R.id.tvAppName),
                    view.findViewById(R.id.tvAppPkg),
                    view.findViewById(R.id.swAppAllowed)
                )
                view.tag = holder
            }

            holder.boundPkg = item.pkg
            holder.tvName?.text = item.label
            holder.tvPkg?.visibility = View.GONE

            val cached = iconCache.get(item.pkg)
            if (cached != null) {
                holder.ivIcon?.setImageDrawable(cached)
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
                sw.isChecked = item.allowed
                sw.setOnCheckedChangeListener { _, isChecked ->
                    item.allowed = isChecked
                    WhitelistManager.toggle(this@WhitelistActivity, item.pkg)
                }
                view.setOnClickListener { sw.isChecked = !sw.isChecked }
            }
            return view
        }
    }

    private class RowHolder(
        val ivIcon: ImageView?,
        val tvName: TextView?,
        val tvPkg: TextView?,
        val sw: Switch?,
        var boundPkg: String = ""
    )
}
