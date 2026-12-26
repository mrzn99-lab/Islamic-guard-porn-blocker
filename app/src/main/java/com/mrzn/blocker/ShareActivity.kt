/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

class ShareActivity : AppCompatActivity() {

    private var cardBitmap: Bitmap? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_share)

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }

        val preview = findViewById<ImageView>(R.id.ivPreview)
        val etCaption = findViewById<EditText>(R.id.etCaption)

        val name = ProfileManager.getName(this).ifBlank { "Anonymous" }
        val profile = ProfileManager.getPhoto(this)
        val days = try { StreakManager.getCurrentStreak(this) } catch (_: Exception) { 0 }

        val bmp = ShareCardGenerator.generate(this, profile, name, days)
        cardBitmap = bmp

        if (bmp != null) {
            preview.setImageBitmap(bmp)
        } else {
            Toast.makeText(this, "Template not found", Toast.LENGTH_LONG).show()
        }

        etCaption.setText(
            "My Strike is Growing! 🔥\n" +
            "$days Days of Discipline. 💚\n" +
            "Islamic Guard – Your Deen. Your Shield. 🛡️\n\n" +
            "#IslamicGuard #IronWill #Discipline #BetterMe"
        )

        findViewById<View>(R.id.btnShareWhatsapp).setOnClickListener { shareTo("com.whatsapp") }
        findViewById<View>(R.id.btnShareTelegram).setOnClickListener { shareTo("org.telegram.messenger") }
        findViewById<View>(R.id.btnShareFacebook).setOnClickListener { shareTo("com.facebook.katana") }
        findViewById<View>(R.id.btnShareInstagram).setOnClickListener { shareTo("com.instagram.android") }
        findViewById<View>(R.id.btnShareMore).setOnClickListener { shareTo(null) }
        findViewById<View>(R.id.btnShareNow).setOnClickListener { shareTo(null) }
        findViewById<View>(R.id.btnShareApp)?.setOnClickListener { shareApp() }
    }

    private fun shareTo(packageName: String?) {
        val bmp = cardBitmap ?: run {
            Toast.makeText(this, "No card generated", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            // 1. Save to cache/share
            val dir = File(cacheDir, "share")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "share_card.png")
            FileOutputStream(file).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }

            // 2. Get FileProvider URI (must NOT use Uri.fromFile on N+)
            val authority = "${applicationContext.packageName}.fileprovider"
            AppLog.d("SHARE", "auth=$authority file=${file.absolutePath}")

            val uri: Uri = FileProvider.getUriForFile(this, authority, file)
            AppLog.d("SHARE", "uri=$uri")

            val caption = findViewById<EditText>(R.id.etCaption).text.toString()

            // 3. Build share intent
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, caption)
                putExtra(Intent.EXTRA_TITLE, "Islamic Guard — My Strike")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }

            // Try direct package if requested and installed
            if (packageName != null) {
                try {
                    val direct = Intent(share).apply { setPackage(packageName) }
                    startActivity(direct)
                    return
                } catch (_: Exception) {
                    AppLog.d("SHARE", "$packageName not installed, using chooser")
                }
            }

            startActivity(Intent.createChooser(share, "Share your strike"))
        } catch (e: Exception) {
            AppLog.e("SHARE", "fail: ${e.message}", e)
            Toast.makeText(this, "Share failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun shareApp() {
        try {
            val text = "🛡️ Islamic Guard — Your Deen. Your Shield.\n\n" +
                    "Block harmful content, track your streak, and stay focused.\n\n" +
                    "Download: https://mrzn99-lab.github.io/MRZN.website/"
            val i = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Islamic Guard — Protection App")
                putExtra(Intent.EXTRA_TEXT, text)
            }
            startActivity(Intent.createChooser(i, "Share Islamic Guard"))
        } catch (e: Exception) {
            Toast.makeText(this, "Share failed: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try { cardBitmap?.recycle() } catch (_: Exception) {}
    }
}
