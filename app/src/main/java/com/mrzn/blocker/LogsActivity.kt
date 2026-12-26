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
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class LogsActivity : AppCompatActivity() {

    private lateinit var container: LinearLayout
    private var filter = "all"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_logs)
        container = findViewById(R.id.logsContainer)

        findViewById<View>(R.id.btnBack)?.setOnClickListener { finish() }
        findViewById<View>(R.id.tabAll)?.setOnClickListener { filter = "all"; render() }
        findViewById<View>(R.id.tabSafe)?.setOnClickListener { filter = "safe"; render() }
        findViewById<View>(R.id.tabBlocked)?.setOnClickListener { filter = "blocked"; render() }

        // Long press on back arrow -> Debug log
        findViewById<View>(R.id.btnBack)?.setOnLongClickListener {
            try { startActivity(Intent(this, DebugLogActivity::class.java)) } catch (_: Exception) {}
            true
        }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        container.removeAllViews()
        val all = LogStore.all().reversed()
        val rows = when (filter) {
            "safe" -> all.filter {
                !it.reasons.contains("CONFIRMED") && !it.reasons.startsWith("BLURRED")
            }
            "blocked" -> all.filter {
                it.reasons.contains("CONFIRMED") || it.reasons.startsWith("BLURRED")
            }
            else -> all
        }

        if (rows.isEmpty()) {
            val tv = TextView(this).apply {
                text = "No records yet\n\nPlay any video, then come back"
                setTextColor(0xFF8FA39A.toInt())
                gravity = Gravity.CENTER
                setPadding(0, 80, 0, 0)
                textSize = 14f
            }
            container.addView(tv)
            return
        }

        rows.forEach { e ->
            val row = LayoutInflater.from(this)
                .inflate(R.layout.item_log_row, container, false)
            val blocked = e.reasons.contains("CONFIRMED")
            val blurred = !blocked && e.reasons.startsWith("BLURRED")

            row.findViewById<TextView>(R.id.tvRowType).apply {
                when {
                    blocked -> {
                        text = "BLOCKED"
                        setTextColor(0xFFFF1744.toInt())
                    }
                    blurred -> {
                        text = e.reasons
                        setTextColor(0xFFFFB300.toInt())
                    }
                    else -> {
                        text = "SAFE"
                        setTextColor(0xFF00E676.toInt())
                    }
                }
            }

            row.findViewById<TextView>(R.id.tvRowTime).text =
                "%.2f | ${e.timeStr()} | ${e.packageName.takeLast(20)}".format(e.score)

            if (e.thumbnail != null) {
                row.findViewById<ImageView>(R.id.ivRowThumb).setImageBitmap(e.thumbnail)
            }

            val status = row.findViewById<ImageView>(R.id.ivRowStatus)
            if (blocked || blurred) status.setImageResource(R.drawable.ic_warning)
            else status.setImageResource(R.drawable.ic_check_circle)

            container.addView(row)
        }
    }
}
