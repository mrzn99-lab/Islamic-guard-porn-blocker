/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

object AppLog {
    private val entries = ArrayDeque<String>()
    private const val MAX = 500
    private val timeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()
    // ফাইল IO আগে কলারের থ্রেডে (প্রায়ই মেইন থ্রেড) হতো — এখন আলাদা থ্রেডে
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor()

    @Volatile private var internalFile: File? = null

    fun init(ctx: Context) {
        try {
            val f = File(ctx.filesDir, "app_debug.log")
            if (!f.exists()) f.createNewFile()
            internalFile = f
        } catch (_: Exception) {}
        write("I", "AppLog", "init (internal only)", null)
    }

    fun d(tag: String, msg: String) = write("D", tag, msg, null)
    fun i(tag: String, msg: String) = write("I", tag, msg, null)
    fun w(tag: String, msg: String) = write("W", tag, msg, null)
    fun e(tag: String, msg: String, t: Throwable? = null) = write("E", tag, msg, t)

    private fun write(level: String, tag: String, msg: String, t: Throwable?) {
        val stamp = synchronized(timeFmt) { timeFmt.format(Date()) }  // SimpleDateFormat thread-safe নয়
        val line = "$stamp [$level/$tag] $msg" +
                (t?.let { " — ${it.message}" } ?: "")
        when (level) {
            "E" -> android.util.Log.e("MRZN", msg, t)
            "W" -> android.util.Log.w("MRZN", msg)
            else -> android.util.Log.d("MRZN", msg)
        }
        synchronized(entries) {
            if (entries.size >= MAX) entries.removeFirst()
            entries.addLast(line)
        }
        appendInternal(line)
        listeners.forEach { try { it() } catch (_: Exception) {} }
    }

    private fun appendInternal(line: String) {
        val f = internalFile ?: return
        io.execute {
            try {
                if (f.length() > 500_000) {
                    val lines = f.readLines()
                    f.writeText(lines.takeLast(250).joinToString("\n") + "\n")
                }
                f.appendText(line + "\n")
            } catch (_: Exception) {}
        }
    }

    fun all(): List<String> = synchronized(entries) { entries.toList() }

    fun readFile(): String {
        return try { internalFile?.readText() ?: "(no file)"
        } catch (e: Exception) { "(error: ${e.message})" }
    }

    fun readAllSources(): String {
        val sb = StringBuilder()
        sb.append("=== INTERNAL: ${internalFile?.path} ===\n")
        try { sb.append(internalFile?.readText() ?: "(empty)") }
        catch (e: Exception) { sb.append("(err ${e.message})") }
        sb.append("\n\n=== MEMORY (${entries.size} lines) ===\n")
        synchronized(entries) { entries.forEach { sb.append(it).append("\n") } }
        return sb.toString()
    }

    fun clear() {
        synchronized(entries) { entries.clear() }
        io.execute { try { internalFile?.writeText("") } catch (_: Exception) {} }
        listeners.forEach { try { it() } catch (_: Exception) {} }
    }

    fun addListener(l: () -> Unit) { listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }

    fun path(ctx: Context): String =
        File(ctx.filesDir, "app_debug.log").absolutePath
}
