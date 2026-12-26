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
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class DnsFilterActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dns_filter)

        val ctx = this

        // UI টেক্সট আপডেট
        findViewById<TextView>(R.id.tvDnsTitle)?.text = L.s(ctx, "dns_title")
        findViewById<TextView>(R.id.tvDnsSubtitle)?.text = L.s(ctx, "dns_subtitle")
        findViewById<TextView>(R.id.tvStatusLabel)?.text = L.s(ctx, "dns_status")
        findViewById<TextView>(R.id.tvHostHeader)?.text = L.s(ctx, "dns_hostname_header")
        findViewById<TextView>(R.id.tvHowtoHeader)?.text = L.s(ctx, "dns_howto_header")
        findViewById<TextView>(R.id.btnCopy)?.text = L.s(ctx, "dns_copy")
        findViewById<TextView>(R.id.btnOpenLabel)?.text = L.s(ctx, "dns_open")
        findViewById<TextView>(R.id.btnRefreshLabel)?.text = L.s(ctx, "dns_refresh")
        findViewById<TextView>(R.id.tvHowtoBody)?.text = L.s(ctx, "dns_howto_text")
        findViewById<TextView>(R.id.tvNote)?.text = L.s(ctx, "dns_note")

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }

        findViewById<View>(R.id.btnCopy).setOnClickListener {
            val cm = getSystemService(ClipboardManager::class.java)
            cm.setPrimaryClip(ClipData.newPlainText("dns", DnsFilterHelper.CF_HOSTNAME))
            Toast.makeText(ctx, L.s(ctx, "dns_copied"), Toast.LENGTH_LONG).show()
        }

        findViewById<View>(R.id.btnOpen).setOnClickListener {
            showOpenGuide()
        }

        findViewById<View>(R.id.btnRefresh).setOnClickListener {
            refresh()
            Toast.makeText(ctx, L.s(ctx, "dns_refreshed"), Toast.LENGTH_SHORT).show()
        }

        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onDestroy() {
        super.onDestroy()
        TtsHelper.stop()
    }

    private fun showOpenGuide() {
        val bn = LanguageManager.isBangla(this)
        val title = if (bn) "সেটিংস খুলুন" else "Open Settings"
        
        val msg = if (bn)
            "১. নিচের 'Open Settings' tap করুন\n\n" +
            "২. Settings এর উপরে Search icon (🔍) tap করুন\n\n" +
            "৩. 'private dns' টাইপ করুন\n\n" +
            "৪. 'Private DNS' result এ tap করুন\n\n" +
            "৫. 'Private DNS provider hostname' select করুন\n\n" +
            "৬. Clipboard থেকে hostname paste করুন\n\n" +
            "৭. 'Save' tap করুন"
        else
            "1. Tap 'Open Settings' below\n\n" +
            "2. Tap the Search icon at the top of Settings\n\n" +
            "3. Type: private dns\n\n" +
            "4. Tap the 'Private DNS' result\n\n" +
            "5. Select 'Private DNS provider hostname'\n\n" +
            "6. Paste the hostname from clipboard\n\n" +
            "7. Tap 'Save'"

        // TTS (Voice Guide)
        val voice = if (bn)
            "সেটিংস খুলুন। উপরে সার্চ আইকন ট্যাপ করুন। " +
            "private dns টাইপ করুন। Private DNS রেজাল্টে ট্যাপ করুন। " +
            "Private DNS provider hostname সিলেক্ট করুন। " +
            "ক্লিপবোর্ড থেকে হোস্টনেম পেস্ট করুন। তারপর সেভ করুন।"
        else
            "Open Settings. Tap the search icon at the top. " +
            "Type private dns. Tap the Private DNS result. " +
            "Select Private DNS provider hostname. " +
            "Paste the hostname from clipboard. Then tap Save."

        try {
            TtsHelper.speak(this, voice, bn)
        } catch (_: Exception) {}

        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(msg)
            .setPositiveButton(if (bn) "সেটিংস খুলুন" else "Open Settings") { _, _ ->
                TtsHelper.stop()
                val opened = DnsFilterHelper.openPrivateDnsSettings(this)
                if (!opened) {
                    Toast.makeText(this, "Open Settings manually", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(L.s(this, "cancel")) { _, _ ->
                TtsHelper.stop()
            }
            .setOnDismissListener {
                TtsHelper.stop()
            }
            .show()
    }

    private fun refresh() {
        val status = findViewById<TextView>(R.id.tvStatus)
        val enabled = DnsFilterHelper.isEnabled(this)

        if (enabled) {
            status.text = L.s(this, "dns_on")
            status.setTextColor(0xFF00E676.toInt())
        } else {
            status.text = L.s(this, "dns_off")
            status.setTextColor(0xFFFF1744.toInt())
        }
    }
}
