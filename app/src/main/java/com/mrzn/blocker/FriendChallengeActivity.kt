/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

class FriendChallengeActivity : AppCompatActivity() {

    private var myQrBitmap: Bitmap? = null
    private var profileBitmap: Bitmap? = null
    private var lastCodeText: String = ""
    private val bgExec = Executors.newSingleThreadExecutor()

    private val scanLauncher = registerForActivityResult(ScanContract()) { result ->
        try {
            val contents = result?.contents
            if (!contents.isNullOrBlank()) {
                processImportedCode(contents)
            }
        } catch (_: Throwable) {}
    }

    private val galleryLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            importQrFromUriAsync(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            setContentView(R.layout.activity_friend_challenge)

            findViewById<View>(R.id.btnBack)?.setOnClickListener { finish() }
            findViewById<View>(R.id.btnShareQr)?.setOnClickListener { shareQr() }
            findViewById<View>(R.id.btnDownloadQr)?.setOnClickListener { downloadQr() }

            findViewById<View>(R.id.btnScanQr)?.setOnClickListener {
                try {
                    val options = ScanOptions()
                    options.setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                    options.setPrompt("Scan QR Code")
                    options.setCameraId(0)
                    options.setBeepEnabled(false)
                    options.setOrientationLocked(false)
                    options.captureActivity = AnyOrientationCaptureActivity::class.java
                    scanLauncher.launch(options)
                } catch (t: Throwable) {
                    Toast.makeText(this, "Scanner error: ${t.message}", Toast.LENGTH_SHORT).show()
                }
            }

            findViewById<View>(R.id.btnImportGallery)?.setOnClickListener {
                try {
                    galleryLauncher.launch("image/*")
                } catch (t: Throwable) {
                    Toast.makeText(this, "Gallery error: ${t.message}", Toast.LENGTH_SHORT).show()
                }
            }

            refresh()
        } catch (t: Throwable) {
            android.util.Log.e("FRIEND_CRASH", "onCreate failed: ${t.message}", t)
            Toast.makeText(
                this,
                if (t is OutOfMemoryError) "Low memory — please close other apps and retry." else "Unable to open Friend Challenge",
                Toast.LENGTH_LONG
            ).show()
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        try { refresh() } catch (_: Throwable) {}
    }

    private fun refresh() {
        // Generate QR off the UI thread and skip duplicate regeneration on onResume()
        try {
            val codeText = FriendChallengeManager.generateCode(this)
            val ivQr = findViewById<ImageView>(R.id.ivQrCode)
            if (ivQr != null && codeText.isNotBlank() && (codeText != lastCodeText || myQrBitmap == null || myQrBitmap?.isRecycled == true)) {
                lastCodeText = codeText
                val appCtx = applicationContext
                bgExec.execute {
                    val bmp = QrCodeHelper.generateCustomQr(appCtx, codeText, 600)
                    runOnUiThread {
                        if (isFinishing || isDestroyed) {
                            try { bmp?.recycle() } catch (_: Throwable) {}
                            return@runOnUiThread
                        }
                        val old = myQrBitmap
                        myQrBitmap = bmp
                        if (bmp != null && !bmp.isRecycled) {
                            ivQr.setImageBitmap(bmp)
                        } else {
                            ivQr.setImageResource(R.drawable.app_logo)
                        }
                        if (old != null && old !== bmp && !old.isRecycled) {
                            try { old.recycle() } catch (_: Throwable) {}
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            android.util.Log.e("QR_FAIL", "generate fail: ${t.message}", t)
        }

        try {
            val name = ProfileManager.getName(this).ifBlank { "Anonymous" }
            val elapsed = StreakManager.getElapsedTime(this)

            findViewById<TextView>(R.id.tvProfileNameSmall)?.text = name
            findViewById<TextView>(R.id.tvProfileStreakSmall)?.text = "${elapsed.first}d ${elapsed.second}h Streak"

            val ivProfile = findViewById<ImageView>(R.id.ivProfilePicSmall)
            if (ivProfile != null) {
                val oldProfile = profileBitmap
                val nextProfile = ProfileManager.getPhoto(this)
                profileBitmap = nextProfile
                if (nextProfile != null && !nextProfile.isRecycled) {
                    ivProfile.setImageBitmap(nextProfile)
                } else {
                    ivProfile.setImageResource(R.drawable.app_logo)
                }
                if (oldProfile != null && oldProfile !== nextProfile && !oldProfile.isRecycled) {
                    try { oldProfile.recycle() } catch (_: Throwable) {}
                }
            }
        } catch (_: Throwable) {}

        renderFriends()
    }

    private fun renderFriends() {
        try {
            val container = findViewById<LinearLayout>(R.id.friendsContainer) ?: return
            container.removeAllViews()
            val friends = FriendChallengeManager.getFriends(this)

            if (friends.isEmpty()) {
                val tv = TextView(this).apply {
                    text = "No friends added yet."
                    setTextColor(0xFF8FA39A.toInt())
                    textSize = 12f
                    gravity = android.view.Gravity.CENTER
                    setPadding(0, 20, 0, 20)
                }
                container.addView(tv)
                return
            }

            val myTotalHours = StreakManager.getElapsedTime(this).let { it.first * 24 + it.second }

            for (f in friends) {
                val row = layoutInflater.inflate(R.layout.item_friend, container, false)
                row.findViewById<TextView>(R.id.tvFriendName)?.text = f.name
                row.findViewById<TextView>(R.id.tvFriendStreak)?.text = "${f.days}d ${f.hours}h"
                row.findViewById<TextView>(R.id.tvFriendUpdated)?.text = "Updated: ${FriendChallengeManager.formatDate(f.updatedAt)}"

                val fTotalHours = f.days * 24 + f.hours
                val diffH = myTotalHours - fTotalHours

                val tvDiff = row.findViewById<TextView>(R.id.tvFriendDiff)
                val ivWinner = row.findViewById<ImageView>(R.id.ivWinner)

                if (tvDiff != null) {
                    if (diffH > 0) {
                        tvDiff.text = "You +${diffH}h"
                        tvDiff.setTextColor(0xFF00E676.toInt())
                        ivWinner?.visibility = View.VISIBLE
                    } else if (diffH < 0) {
                        tvDiff.text = "They +${-diffH}h"
                        tvDiff.setTextColor(0xFFFF1744.toInt())
                        ivWinner?.visibility = View.GONE
                    } else {
                        tvDiff.text = "Tied"
                        tvDiff.setTextColor(0xFFFFC107.toInt())
                        ivWinner?.visibility = View.GONE
                    }
                }

                row.findViewById<TextView>(R.id.tvFriendLetter)?.text = f.id
                row.findViewById<ImageView>(R.id.ivFriendPhoto)?.visibility = View.GONE

                row.setOnClickListener {
                    try {
                        startActivity(Intent(this, FriendDetailActivity::class.java).apply {
                            putExtra("friend_id", f.id)
                        })
                    } catch (t: Throwable) {
                        Toast.makeText(this, "Detail error: ${t.message}", Toast.LENGTH_SHORT).show()
                    }
                }

                row.findViewById<View>(R.id.btnDeleteFriend)?.setOnClickListener {
                    FriendChallengeManager.deleteFriend(this, f.id)
                    refresh()
                }
                container.addView(row)
            }
        } catch (t: Throwable) {
            android.util.Log.e("RENDER_CRASH", "renderFriends failed: ${t.message}", t)
        }
    }

    private fun processImportedCode(code: String) {
        val (ok, info) = FriendChallengeManager.importCode(this, code)
        if (ok) {
            Toast.makeText(this, "Added: $info", Toast.LENGTH_SHORT).show()
            refresh()
        } else {
            Toast.makeText(this, info, Toast.LENGTH_SHORT).show()
        }
    }

    private fun shareQr() {
        val bmp = myQrBitmap?.takeIf { !it.isRecycled } ?: run {
            Toast.makeText(this, "QR not generated", Toast.LENGTH_SHORT).show()
            return
        }
        val appCtx = applicationContext
        bgExec.execute {
            try {
                val file = File(appCtx.cacheDir, "share/challenge_qr.png")
                file.parentFile?.mkdirs()
                FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
                val uri = FileProvider.getUriForFile(appCtx, "${appCtx.packageName}.fileprovider", file)
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    try {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "image/png"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            putExtra(Intent.EXTRA_TEXT, "Join my Islamic Guard Friend Challenge!")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(intent, "Share QR Code"))
                    } catch (t: Throwable) {
                        Toast.makeText(this, "Share failed: ${t.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (t: Throwable) {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        Toast.makeText(this, "Low storage or share error", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private fun downloadQr() {
        val bmp = myQrBitmap?.takeIf { !it.isRecycled } ?: run {
            Toast.makeText(this, "QR not generated", Toast.LENGTH_SHORT).show()
            return
        }
        val appCtx = applicationContext
        bgExec.execute {
            try {
                val fileName = "IslamicGuard_Challenge_${System.currentTimeMillis()}.png"
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, android.os.Environment.DIRECTORY_PICTURES)
                    }
                }
                val uri = appCtx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                val ok = if (uri != null) {
                    appCtx.contentResolver.openOutputStream(uri)?.use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
                    } ?: false
                } else false
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        Toast.makeText(
                            this,
                            if (ok) "Downloaded to Gallery" else "Download failed (check storage)",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } catch (_: Throwable) {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        Toast.makeText(this, "Low storage or download failed", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private fun importQrFromUriAsync(uri: Uri) {
        val appCtx = applicationContext
        bgExec.execute {
            var bmp: Bitmap? = null
            val code = try {
                bmp = decodeDownsampledBitmap(appCtx, uri, 900)
                if (bmp != null) decodeQrFromBitmap(bmp) else null
            } catch (_: Throwable) {
                null
            } finally {
                try { bmp?.recycle() } catch (_: Throwable) {}
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (code != null) processImportedCode(code)
                else Toast.makeText(this, "No valid QR found", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun decodeDownsampledBitmap(ctx: android.content.Context, uri: Uri, maxDim: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            var sample = 1
            while ((srcW / sample) > maxDim || (srcH / sample) > maxDim) {
                sample *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            ctx.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun decodeQrFromBitmap(bitmap: Bitmap): String? {
        return try {
            val w = bitmap.width
            val h = bitmap.height
            if (w <= 0 || h <= 0) return null
            val intArray = IntArray(w * h)
            bitmap.getPixels(intArray, 0, w, 0, 0, w, h)
            val source = com.google.zxing.RGBLuminanceSource(w, h, intArray)
            val binaryBitmap = com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(source))
            val result = com.google.zxing.MultiFormatReader().decode(binaryBitmap)
            result.text
        } catch (_: Throwable) {
            null
        }
    }

    override fun onDestroy() {
        try { bgExec.shutdownNow() } catch (_: Throwable) {}
        try { findViewById<ImageView>(R.id.ivQrCode)?.setImageDrawable(null) } catch (_: Throwable) {}
        try { findViewById<ImageView>(R.id.ivProfilePicSmall)?.setImageDrawable(null) } catch (_: Throwable) {}
        try { myQrBitmap?.recycle() } catch (_: Throwable) {}
        try { profileBitmap?.recycle() } catch (_: Throwable) {}
        myQrBitmap = null
        profileBitmap = null
        super.onDestroy()
    }
}
