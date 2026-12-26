/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

data class BlockEvent(
    val time: Long,
    val score: Float,
    val reasons: String,
    val thumbnail: Bitmap?,
    val packageName: String,
    val imagePath: String = ""
) {
    // SimpleDateFormat thread-safe নয়, তাই প্রতিবার নতুন বানানো হয়
    fun timeStr(): String =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(time))
}

object LogStore {
    private const val RETENTION_MS = 3L * 24 * 60 * 60 * 1000
    private const val MAX = 200
    // SAFE_SCAN প্রতি ৩০ সেকেন্ডে একটি লগ হয়। আগে এগুলো ১০০ মিনিটেই ২০০টির সীমা ভরে
    // আসল CONFIRMED ব্লক রেকর্ড মুছে দিত। এখন SAFE_SCAN আলাদা ছোট সীমায় বাঁধা।
    private const val MAX_SAFE = 30
    private const val SAFE_TAG = "SAFE_SCAN"

    private val events = java.util.ArrayDeque<BlockEvent>()
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var autoCleanupRunnable: Runnable? = null
    @Volatile private var rootDir: File? = null
    @Volatile private var indexFile: File? = null

    fun init(ctx: Context) {
        try {
            // ★ আগে ছিল /storage/emulated/0/Islamic Guard (সবার পড়ার মতো পাবলিক স্টোরেজ):
            //   ১) NSFW স্ক্রিনশটের থাম্বনেইল অন্য অ্যাপ পড়তে পারত
            //   ২) All-files permission না থাকলে লগ নীরবে হারিয়ে যেত
            // এখন অ্যাপের প্রাইভেট ডিরেক্টরি।
            val logsDir = File(ctx.applicationContext.filesDir, "logs")
            if (!logsDir.exists()) logsDir.mkdirs()
            rootDir = logsDir
            val f = File(logsDir, "index.json")
            if (!f.exists()) f.createNewFile()
            indexFile = f
        } catch (e: Exception) {
            AppLog.e("LOGSTORE", "init fail: ${e.message}")
            return
        }

        // ডিস্ক পড়া + ২০০টি JPEG ডিকোড মেইন থ্রেডে হলে স্টার্টআপ ধীর/ANR হতো
        io.execute {
            try {
                synchronized(events) {
                    load()
                    prune()
                    save()
                }
                AppLog.d("LOGSTORE", "init: ${rootDir?.absolutePath} entries=${count()}")
            } catch (e: Exception) {
                AppLog.e("LOGSTORE", "async init fail: ${e.message}")
            }
            notifyListeners()
        }
    }

    // ── নিচের load/save/prune সবসময় synchronized(events) এর ভেতর থেকে কল হবে ──

    private fun load() {
        val f = indexFile ?: return
        try {
            val raw = f.readText()
            if (raw.isBlank()) return
            val arr = JSONArray(raw)
            events.clear()
            val cutoff = System.currentTimeMillis() - RETENTION_MS
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val t = o.optLong("t", 0L)
                if (t < cutoff) continue
                val imgPath = o.optString("img", "")
                var bmp: Bitmap? = null
                if (imgPath.isNotBlank()) {
                    try { bmp = BitmapFactory.decodeFile(imgPath) } catch (_: Exception) {}
                }
                events.addLast(BlockEvent(
                    time = t,
                    score = o.optDouble("s", 0.0).toFloat(),
                    reasons = o.optString("r", ""),
                    thumbnail = bmp,
                    packageName = o.optString("p", ""),
                    imagePath = imgPath
                ))
            }
        } catch (e: Exception) {
            AppLog.e("LOGSTORE", "load fail: ${e.message}")
        }
    }

    private fun save() {
        val f = indexFile ?: return
        try {
            val arr = JSONArray()
            for (e in events) {
                arr.put(JSONObject().apply {
                    put("t", e.time)
                    put("s", e.score.toDouble())
                    put("r", e.reasons)
                    put("p", e.packageName)
                    put("img", e.imagePath)
                })
            }
            // আংশিক লেখায় ফাইল নষ্ট হওয়া ঠেকাতে আগে tmp ফাইলে লিখে rename
            val tmp = File(f.parentFile, "index.json.tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(f)) {
                f.writeText(arr.toString())
                tmp.delete()
            }
        } catch (e: Exception) {
            AppLog.e("LOGSTORE", "save fail: ${e.message}")
        }
    }

    private fun deleteImage(e: BlockEvent) {
        try { if (e.imagePath.isNotBlank()) File(e.imagePath).delete() } catch (_: Exception) {}
    }

    private fun prune() {
        val cutoff = System.currentTimeMillis() - RETENTION_MS
        while (events.isNotEmpty() && events.first().time < cutoff) {
            deleteImage(events.removeFirst())
        }
        while (events.size > MAX) evictOne()
    }

    /** জায়গা দরকার হলে আগে পুরোনো SAFE_SCAN ফেলি, না থাকলে সবচেয়ে পুরোনোটি */
    private fun evictOne() {
        val it = events.iterator()
        while (it.hasNext()) {
            val ev = it.next()
            if (ev.reasons == SAFE_TAG) {
                it.remove()
                deleteImage(ev)
                return
            }
        }
        if (events.isNotEmpty()) deleteImage(events.removeFirst())
    }

    private fun saveImage(bmp: Bitmap): String {
        return try {
            val dir = rootDir ?: return ""
            val w = 120
            val h = (bmp.height * w / bmp.width.toFloat()).toInt().coerceAtLeast(1)
            val small = Bitmap.createScaledBitmap(bmp, w, h, true)
            val f = File(dir, "img_${System.currentTimeMillis()}_${(0..9999).random()}.jpg")
            FileOutputStream(f).use { out ->
                small.compress(Bitmap.CompressFormat.JPEG, 40, out)
            }
            if (small !== bmp) small.recycle()
            f.absolutePath
        } catch (_: Exception) { "" }
    }

    private fun notifyListeners() {
        mainHandler.post {
            listeners.forEach { try { it() } catch (_: Exception) {} }
        }
    }

    fun add(event: BlockEvent) {
        // ডিস্ক IO (ছবি + পুরো index.json লেখা) আগে Orchestrator-এর থ্রেডে হতো
        io.execute {
            try {
                val imgPath = if (event.thumbnail != null) saveImage(event.thumbnail) else ""
                val e = event.copy(imagePath = imgPath)
                synchronized(events) {
                    prune()
                    if (e.reasons == SAFE_TAG) {
                        var safeCount = events.count { it.reasons == SAFE_TAG }
                        while (safeCount >= MAX_SAFE) { evictOne(); safeCount-- }
                    }
                    while (events.size >= MAX) evictOne()
                    events.addLast(e)
                    save()
                }
            } catch (ex: Exception) {
                AppLog.e("LOGSTORE", "add fail: ${ex.message}")
            }
            notifyListeners()
        }
    }

    fun all(): List<BlockEvent> = synchronized(events) {
        prune()
        events.toList()
    }

    fun addListener(l: () -> Unit) { listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }

    fun clear() {
        synchronized(events) {
            for (e in events) deleteImage(e)
            events.clear()
            try { indexFile?.writeText("[]") } catch (_: Exception) {}
        }
        notifyListeners()
    }

    fun count(): Int = synchronized(events) { events.size }

    // ─── Auto-cleanup every 6 hours ───
    fun startAutoCleanup() {
        stopAutoCleanup()
        val r = object : Runnable {
            override fun run() {
                io.execute {
                    try {
                        synchronized(events) {
                            val before = events.size
                            prune()
                            save()
                            cleanupOrphanImages()
                            AppLog.d("LOGSTORE", "auto-clean: $before -> ${events.size}")
                        }
                    } catch (_: Exception) {}
                }
                mainHandler.postDelayed(this, 6L * 60 * 60 * 1000)
            }
        }
        autoCleanupRunnable = r
        mainHandler.postDelayed(r, 10L * 60 * 1000)
    }

    fun stopAutoCleanup() {
        autoCleanupRunnable?.let { mainHandler.removeCallbacks(it) }
        autoCleanupRunnable = null
    }

    /** index এ নেই এমন ছবি মুছে ফেলে (synchronized(events) এর ভেতর থেকে কল হয়) */
    private fun cleanupOrphanImages() {
        try {
            val dir = rootDir ?: return
            val referenced = events.map { it.imagePath }.toSet()
            val files = dir.listFiles() ?: return
            val cutoff = System.currentTimeMillis() - RETENTION_MS
            for (f in files) {
                if (!f.name.startsWith("img_")) continue
                if (f.absolutePath !in referenced || f.lastModified() < cutoff) {
                    try { f.delete() } catch (_: Exception) {}
                }
            }
        } catch (_: Exception) {}
    }
}
