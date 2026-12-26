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
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class DebugLogActivity : AppCompatActivity() {

    private lateinit var tvLog: TextView
    private val handler = Handler(Looper.getMainLooper())

    private val refresh = object : Runnable {
        override fun run() {
            loadLog()
            handler.postDelayed(this, 3000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_debug_log)

        tvLog = findViewById(R.id.tvLog)
        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }

        findViewById<View>(R.id.btnCopy).setOnClickListener {
            val cm = getSystemService(ClipboardManager::class.java)
            cm.setPrimaryClip(ClipData.newPlainText("log", tvLog.text))
            Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
        }

        findViewById<View>(R.id.btnShare).setOnClickListener {
            val i = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "MRZN Debug Log")
                putExtra(Intent.EXTRA_TEXT, tvLog.text.toString())
            }
            try { startActivity(Intent.createChooser(i, "Share")) }
            catch (_: Exception) {}
        }

        findViewById<View>(R.id.btnClear).setOnClickListener {
            AppLog.clear()
            NsfwDebug.clear()
            loadLog()
        }

        // Run diagnostic test
        try {
            AppLog.d("DEBUG", "=== DIAGNOSTIC ===")
            val custom = SearchFilterManager.getCustom(this)
            AppLog.d("DEBUG", "custom word count: ${custom.size}")
            custom.take(10).forEach { w ->
                val r = SearchFilterManager.match(this, w)
                AppLog.d("DEBUG", "test '$w' → ${if (r != null) "MATCH" else "no"}")
            }
            val def = SearchFilterManager.getDefaults()
            AppLog.d("DEBUG", "default word count: ${def.size}")
            AppLog.d("DEBUG", "UrlBlocklist domains: ${UrlBlocklist.countDomains()}")
        } catch (e: Exception) {
            AppLog.e("DEBUG", "diag fail: ${e.message}")
        }

        loadLog()
    }

    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(refresh)
        handler.post(refresh)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(refresh)
    }

    private fun loadLog() {
        tvLog.text = try {
            AppLog.readAllSources()
        } catch (e: Exception) {
            "(error: ${e.message})"
        }
    }
}
