/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Environment
import android.view.accessibility.AccessibilityNodeInfo
import java.io.File
import java.util.ArrayDeque

object UiDumperHelper {

    fun dumpUi(service: AccessibilityService, rootNode: AccessibilityNodeInfo?, pkg: String) {
        if (rootNode == null) return

        val sb = StringBuilder()
        val queue = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        queue.add(rootNode to 0)
        var nodeCount = 0

        sb.append("=== UI DUMP for $pkg ===\n\n")

        while (queue.isNotEmpty() && nodeCount < 500) {
            val (node, depth) = queue.removeFirst()
            nodeCount++

            val indent = "  ".repeat(depth)
            val cls = node.className?.toString() ?: "Unknown"
            val id = node.viewIdResourceName ?: "No-ID"
            val text = node.text?.toString() ?: ""
            val desc = node.contentDescription?.toString() ?: ""
            val isClickable = node.isClickable
            
            val r = Rect()
            node.getBoundsInScreen(r)

            sb.append("$indent[Class: $cls]\n")
            if (id != "No-ID") sb.append("$indent[ID: $id]\n")
            if (text.isNotEmpty()) sb.append("$indent[Text: $text]\n")
            if (desc.isNotEmpty()) sb.append("$indent[Desc: $desc]\n")
            sb.append("$indent[Clickable: $isClickable, Bounds: ${r.left},${r.top},${r.right},${r.bottom}]\n")
            sb.append("$indent------------------------\n")

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it to depth + 1) }
            }
        }

        // ★ Downloads ফোল্ডারে সেভ করা
        try {
            val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val file = File(downloads, "ui_dump_${pkg.replace(".", "_")}.txt")
            file.writeText(sb.toString())
            AppLog.d("UI_DUMP", "Saved to Downloads: ${file.absolutePath}")
        } catch (e: Exception) {
            AppLog.e("UI_DUMP", "Failed to save: ${e.message}")
        }
    }
}
