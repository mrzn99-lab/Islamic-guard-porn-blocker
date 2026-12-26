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
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface

object ShareCardGenerator {

    private const val TEMPLATE = "share_template.png"
    private const val REF_W = 1536f
    private const val REF_H = 1150f

    // Profile — bigger, further right
    private const val PROFILE_CX = 235f
    private const val PROFILE_CY = 400f
    private const val PROFILE_R = 128f

    // Name — bigger, further right
    private const val NAME_X = 460f
    private const val NAME_Y = 315f
    private const val NAME_W = 850f
    private const val NAME_H = 80f

    // Strike — bigger, further right
    private const val STRIKE_X = 460f
    private const val STRIKE_Y = 425f
    private const val STRIKE_W = 500f
    private const val STRIKE_H = 105f

    fun generate(ctx: Context, profile: Bitmap?, name: String, days: Int): Bitmap? {
        return try {
            val template = try {
                val stream = ctx.assets.open(TEMPLATE)
                BitmapFactory.decodeStream(stream).also { stream.close() }
            } catch (_: Exception) { null } ?: return null

            val w = template.width
            val h = template.height
            val sx = w / REF_W
            val sy = h / REF_H

            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            canvas.drawBitmap(template, 0f, 0f, null)

            // ─── PROFILE PHOTO with colorful glow border ───
            val cx = PROFILE_CX * sx
            val cy = PROFILE_CY * sy
            val r = PROFILE_R * sx

            // 1. Outer colorful glow (radial gradient)
            val glowRadius = r * 1.45f
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, glowRadius,
                    intArrayOf(
                        0xCC00E676.toInt(),   // bright green
                        0x99FFC107.toInt(),   // gold
                        0x6600E5FF.toInt(),   // cyan
                        0x0000E676.toInt()    // transparent
                    ),
                    floatArrayOf(0f, 0.55f, 0.8f, 1f),
                    Shader.TileMode.CLAMP
                )
                style = Paint.Style.FILL
            }
            canvas.drawCircle(cx, cy, glowRadius, glowPaint)

            // 2. Colorful ring (gradient stroke)
            val ringShader = LinearGradient(
                cx - r, cy - r, cx + r, cy + r,
                0xFF00E676.toInt(),
                0xFF00E5FF.toInt(),
                Shader.TileMode.CLAMP
            )
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = ringShader
                style = Paint.Style.STROKE
                strokeWidth = 6f * sx
            }
            canvas.drawCircle(cx, cy, r + 3f * sx, ringPaint)

            // 3. Inner dark rim (contrast)
            val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF0A1410.toInt()
                style = Paint.Style.STROKE
                strokeWidth = 2f * sx
            }
            canvas.drawCircle(cx, cy, r - 1f * sx, rimPaint)

            // 4. Profile photo / avatar
            if (profile != null) {
                canvas.save()
                val clipPath = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
                canvas.clipPath(clipPath)
                val diameter = (r * 2).toInt()
                val cropped = centerCrop(profile, diameter, diameter)
                canvas.drawBitmap(cropped, cx - r, cy - r, Paint(Paint.FILTER_BITMAP_FLAG))
                cropped.recycle()
                canvas.restore()
            } else {
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFF00E676.toInt()
                    style = Paint.Style.FILL
                }
                canvas.drawCircle(cx, cy, r, fill)
                val letterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFF0A1410.toInt()
                    textSize = r * 1.4f
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.DEFAULT_BOLD
                }
                val initial = if (name.isNotBlank()) name.trim().first().uppercase() else "?"
                canvas.drawText(initial, cx, cy + r * 0.48f, letterPaint)
            }

            // ─── NAME ───
            val nameX = NAME_X * sx
            val nameY = NAME_Y * sy
            val nameW = NAME_W * sx
            val nameH = NAME_H * sy

            val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                textSize = nameH * 0.85f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.LEFT
                setShadowLayer(4f, 0f, 2f, 0x99000000.toInt())
            }
            val displayName = fitText(name.ifBlank { "Anonymous" }, namePaint, nameW)
            canvas.drawText(displayName, nameX, nameY + nameH * 0.85f, namePaint)

            // ─── STRIKE ───
            val strikeX = STRIKE_X * sx
            val strikeY = STRIKE_Y * sy
            val strikeH = STRIKE_H * sy

            val firePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFF9800.toInt()
                textSize = strikeH * 0.95f
                textAlign = Paint.Align.LEFT
            }
            canvas.drawText("🔥", strikeX, strikeY + strikeH * 0.9f, firePaint)

            val daysPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF00E676.toInt()
                textSize = strikeH * 1.15f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.LEFT
                setShadowLayer(5f, 0f, 2f, 0xCC000000.toInt())
            }

            val fireWidth = firePaint.measureText("🔥")
            val daysText = "$days"
            canvas.drawText(daysText, strikeX + fireWidth + 6f * sx,
                strikeY + strikeH * 0.9f, daysPaint)

            val daysWidth = daysPaint.measureText(daysText)
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                textSize = strikeH * 0.60f
                typeface = Typeface.DEFAULT
                textAlign = Paint.Align.LEFT
                setShadowLayer(3f, 0f, 1f, 0x99000000.toInt())
            }
            canvas.drawText("Days",
                strikeX + fireWidth + 6f * sx + daysWidth + 8f * sx,
                strikeY + strikeH * 0.9f, labelPaint)

            template.recycle()
            out
        } catch (e: Exception) {
            AppLog.e("SHARE", "generate fail: ${e.message}")
            null
        }
    }

    private fun fitText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var t = text
        while (t.length > 3 && paint.measureText("$t…") > maxWidth) {
            t = t.dropLast(1)
        }
        return "$t…"
    }

    private fun centerCrop(src: Bitmap, w: Int, h: Int): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val scale = maxOf(w.toFloat() / src.width, h.toFloat() / src.height)
        val nw = (src.width * scale).toInt()
        val nh = (src.height * scale).toInt()
        val left = (w - nw) / 2
        val top = (h - nh) / 2
        canvas.drawBitmap(src, null, Rect(left, top, left + nw, top + nh),
            Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }
}
