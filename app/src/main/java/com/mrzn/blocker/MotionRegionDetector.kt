/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.graphics.Bitmap
import android.graphics.Rect
import kotlin.math.abs

object MotionRegionDetector {
    private const val COLS = 6
    private const val ROWS = 12
    private const val MIN_AREA_PCT = 0.04
    private const val CACHE_MS = 2_000L

    private var lastSmall: Bitmap? = null
    private var cachedRegion: Rect? = null
    private var cachedAt: Long = 0L

    fun detect(frame: Bitmap): Rect? {
        val now = System.currentTimeMillis()
        if (cachedRegion != null && (now - cachedAt) < CACHE_MS) return cachedRegion

        val small = Bitmap.createScaledBitmap(frame, COLS * 16, ROWS * 16, false)
        val prev = lastSmall
        lastSmall = small
        if (prev == null) return null

        val w = small.width
        val h = small.height
        val p1 = IntArray(w * h)
        val p2 = IntArray(w * h)
        small.getPixels(p1, 0, w, 0, 0, w, h)
        prev.getPixels(p2, 0, w, 0, 0, w, h)

        val cellW = w / COLS
        val cellH = h / ROWS
        data class Cell(val col: Int, val row: Int, val diff: Long)
        val cells = ArrayList<Cell>(COLS * ROWS)

        for (r in 0 until ROWS) for (c in 0 until COLS) {
            var diff = 0L
            for (y in (r * cellH) until ((r + 1) * cellH))
                for (x in (c * cellW) until ((c + 1) * cellW)) {
                    val a = p1[y * w + x]; val b = p2[y * w + x]
                    diff += abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF))
                    diff += abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF))
                    diff += abs((a and 0xFF) - (b and 0xFF))
                }
            cells.add(Cell(c, r, diff))
        }

        val sorted = cells.sortedByDescending { it.diff }
        val top = sorted.take((sorted.size * 0.35).toInt().coerceAtLeast(1))
            .filter { it.diff > 3000 }
        if (top.isEmpty()) { cachedRegion = null; cachedAt = now; return null }

        var minCol = COLS; var maxCol = 0; var minRow = ROWS; var maxRow = 0
        for (c in top) {
            if (c.col < minCol) minCol = c.col
            if (c.col > maxCol) maxCol = c.col
            if (c.row < minRow) minRow = c.row
            if (c.row > maxRow) maxRow = c.row
        }

        val scaleX = frame.width.toFloat() / w
        val scaleY = frame.height.toFloat() / h
        var left = (minCol * cellW * scaleX).toInt()
        var top_ = (minRow * cellH * scaleY).toInt()
        var right = ((maxCol + 1) * cellW * scaleX).toInt()
        var bottom = ((maxRow + 1) * cellH * scaleY).toInt()

        val pw = ((right - left) * 0.15f).toInt()
        val ph = ((bottom - top_) * 0.15f).toInt()
        left = (left - pw).coerceAtLeast(0)
        top_ = (top_ - ph).coerceAtLeast(0)
        right = (right + pw).coerceAtMost(frame.width)
        bottom = (bottom + ph).coerceAtMost(frame.height)

        val area = (right - left).toLong() * (bottom - top_)
        val minArea = (frame.width.toLong() * frame.height * MIN_AREA_PCT).toLong()
        if (area < minArea) { cachedRegion = null; cachedAt = now; return null }

        val region = Rect(left, top_, right, bottom)
        cachedRegion = region
        cachedAt = now
        return region
    }

    fun clear() { lastSmall = null; cachedRegion = null; cachedAt = 0L }
}
