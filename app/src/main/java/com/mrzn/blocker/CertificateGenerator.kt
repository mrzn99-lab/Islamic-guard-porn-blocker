/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Generates high-resolution (1600x1130) luxury Islamic achievement certificates
 * using pure Android Canvas — crisp, printable, bilingual (EN/BN), and zero dependencies.
 */
object CertificateGenerator {

    private const val WIDTH = 1600
    private const val HEIGHT = 1130

    fun generate(
        ctx: Context,
        recipientName: String,
        reward: RewardInfo,
        achievementDateText: String,
        isBn: Boolean,
        versionLabel: String = "5.5.1"
    ): Bitmap {
        val bmp = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cleanName = recipientName.trim().ifBlank {
            if (isBn) "ইসলামিক গার্ড ব্যবহারকারী" else "Islamic Guard Champion"
        }

        val cx = WIDTH / 2f
        val accent = reward.tier.accentColor
        val goldLight = 0xFFFFE57F.toInt()
        val goldMain = 0xFFFFC107.toInt()
        val goldDark = 0xFFB8860B.toInt()
        val emerald = 0xFF00E676.toInt()

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // 1. Luxury dark emerald radial background
        paint.shader = RadialGradient(
            cx, HEIGHT * 0.44f, WIDTH * 0.72f,
            intArrayOf(0xFF103022.toInt(), 0xFF071911.toInt(), 0xFF030B08.toInt()),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), paint)
        paint.shader = null

        // Subtle geometric watermark star behind recipient name
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f
        paint.color = Color.argb(18, 255, 213, 79)
        val wm = Path()
        buildStar(wm, cx, HEIGHT * 0.49f, 340f, 225f)
        c.drawPath(wm, paint)
        c.drawCircle(cx, HEIGHT * 0.49f, 290f, paint)
        c.drawCircle(cx, HEIGHT * 0.49f, 200f, paint)

        // 2. Outer ornate gold double border
        val outer = RectF(42f, 42f, WIDTH - 42f, HEIGHT - 42f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 7f
        paint.shader = LinearGradient(
            0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(),
            intArrayOf(goldLight, goldMain, goldDark, goldLight),
            null, Shader.TileMode.CLAMP
        )
        c.drawRoundRect(outer, 28f, 28f, paint)

        val inner = RectF(64f, 64f, WIDTH - 64f, HEIGHT - 64f)
        paint.strokeWidth = 2.5f
        paint.shader = null
        paint.color = Color.argb(130, 0, 230, 118)
        c.drawRoundRect(inner, 20f, 20f, paint)

        // 4 decorative corner ornaments
        drawCornerOrnament(c, 84f, 84f, 1f, 1f, goldMain)
        drawCornerOrnament(c, WIDTH - 84f, 84f, -1f, 1f, goldMain)
        drawCornerOrnament(c, 84f, HEIGHT - 84f, 1f, -1f, goldMain)
        drawCornerOrnament(c, WIDTH - 84f, HEIGHT - 84f, -1f, -1f, goldMain)

        // 3. Top Islamic Guard App Icon Emblem
        drawTopEmblem(ctx, c, cx, 146f, goldLight, goldMain, emerald)

        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

        // App Brand (compensate trailing letterSpacing width for exact pixel centering)
        text.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        text.textSize = 26f
        text.letterSpacing = 0.25f
        text.color = emerald
        val brandOffset = (text.letterSpacing * text.textSize) / 2f
        c.drawText("ISLAMIC GUARD", cx + brandOffset, 238f, text)
        text.letterSpacing = 0f

        // Certificate Title
        text.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        text.textSize = if (isBn) 58f else 62f
        text.shader = LinearGradient(
            cx - 380f, 260f, cx + 380f, 340f,
            intArrayOf(goldLight, goldMain, goldLight),
            null, Shader.TileMode.CLAMP
        )
        c.drawText(
            if (isBn) "অর্জনের সম্মাননা সনদপত্র" else "CERTIFICATE OF ACHIEVEMENT",
            cx, 316f, text
        )
        text.shader = null

        // Decorative divider line under title
        drawDividerLine(c, cx, 348f, 300f, goldMain, emerald)

        // Subtitle ("proudly presented to")
        text.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        text.textSize = 28f
        text.color = 0xFFB8CBC1.toInt()
        c.drawText(
            if (isBn) "এই সনদপত্রটি সগৌরবে প্রদান করা হচ্ছে" else "This certificate is proudly presented to",
            cx, 416f, text
        )

        // Recipient Name (auto-scaled so long names always fit cleanly)
        var nameSize = 72f
        text.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
        text.textSize = nameSize
        while (text.measureText(cleanName) > WIDTH - 280f && nameSize > 34f) {
            nameSize -= 2f
            text.textSize = nameSize
        }
        text.color = Color.WHITE
        c.drawText(cleanName, cx, 520f, text)

        // Gold underline beneath recipient name
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.shader = LinearGradient(
            cx - 390f, 0f, cx + 390f, 0f,
            intArrayOf(Color.TRANSPARENT, goldMain, goldLight, goldMain, Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP
        )
        c.drawLine(cx - 390f, 548f, cx + 390f, 548f, paint)
        paint.shader = null

        // Achievement body text
        val days = reward.milestone.days
        val daysLabel = if (isBn) "$days দিন" else "$days ${if (days == 1) "Day" else "Days"}"
        text.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        text.textSize = 29f
        text.color = 0xFFD2E2DA.toInt()
        val line1 = if (isBn) {
            "সফলভাবে $daysLabel ধরে আত্মনিয়ন্ত্রণ, মনোযোগ ও পবিত্রতার"
        } else {
            "For demonstrating extraordinary self-control, discipline, and focus"
        }
        val line2 = if (isBn) {
            "মাইলস্টোন অর্জন করে নিম্নোক্ত সম্মাননা লাভ করেছেন:"
        } else {
            "by achieving the $daysLabel milestone and earning the award:"
        }
        c.drawText(line1, cx, 616f, text)
        c.drawText(line2, cx, 660f, text)

        // Milestone Award Pill Box
        val pillW = 680f
        val pillH = 92f
        val pillRect = RectF(cx - pillW / 2f, 694f, cx + pillW / 2f, 694f + pillH)
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(48, Color.red(accent), Color.green(accent), Color.blue(accent))
        c.drawRoundRect(pillRect, 46f, 46f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = accent
        c.drawRoundRect(pillRect, 46f, 46f, paint)

        text.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        text.textSize = 36f
        text.color = accent
        val awardTitle = "${reward.title(isBn)}  •  ${if (isBn) reward.tier.labelBn else reward.tier.labelEn}"
        c.drawText(awardTitle, cx, 752f, text)

        // Inspirational quote / dua line
        text.typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
        text.textSize = 22f
        text.color = 0xFF8FB0A1.toInt()
        val quote = reward.message(isBn)
        val clippedQuote = if (text.measureText(quote) > WIDTH - 260f) {
            quote.take(92).trimEnd() + "…"
        } else quote
        c.drawText("\"$clippedQuote\"", cx, 830f, text)

        // Bottom Left Signature (Islamic Guard)
        val leftX = 330f
        val rightX = WIDTH - 330f
        val sigY = 955f

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f
        paint.color = Color.argb(170, 255, 213, 79)
        c.drawLine(leftX - 180f, sigY, leftX + 180f, sigY, paint)
        c.drawLine(rightX - 180f, sigY, rightX + 180f, sigY, paint)

        text.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
        text.textSize = 30f
        text.color = goldLight
        c.drawText("Islamic Guard", leftX, sigY - 16f, text)

        text.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        text.textSize = 28f
        text.color = Color.WHITE
        c.drawText(achievementDateText, rightX, sigY - 16f, text)

        text.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        text.textSize = 20f
        text.color = 0xFF7D9A8D.toInt()
        c.drawText(if (isBn) "প্রদানকারী কর্তৃপক্ষ" else "ISSUING AUTHORITY", leftX, sigY + 34f, text)
        c.drawText(if (isBn) "অর্জনের তারিখ" else "DATE OF ACHIEVEMENT", rightX, sigY + 34f, text)

        // Bottom Center Golden Verification Seal
        drawVerificationSeal(c, cx, 945f, "${days}D", accent, goldLight, goldMain)

        // Footer serial & app version
        val year = achievementDateText.takeLast(4).filter { it.isDigit() }.ifBlank { "2026" }
        val serial = "IG-${days.toString().padStart(3, '0')}-$year • v$versionLabel"
        text.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        text.textSize = 18f
        text.color = 0xFF547063.toInt()
        c.drawText(serial, cx, HEIGHT - 78f, text)

        return bmp
    }

    private fun drawTopEmblem(
        ctx: Context,
        c: Canvas,
        cx: Float,
        cy: Float,
        goldLight: Int,
        goldMain: Int,
        emerald: Int
    ) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // Soft golden radial halo behind app icon
        p.shader = RadialGradient(cx, cy, 86f, 0x66FFC107, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, 86f, p)
        p.shader = null

        val iconDrawable = try {
            ctx.packageManager.getApplicationIcon(ctx.packageName)
        } catch (_: Exception) {
            try { androidx.core.content.ContextCompat.getDrawable(ctx, R.mipmap.ic_launcher) }
            catch (_: Exception) { null }
        }

        if (iconDrawable != null) {
            val size = 96f
            val half = size / 2f
            val corner = 22f
            val iconRect = RectF(cx - half, cy - half, cx + half, cy + half)

            // Clip real Islamic Guard app icon neatly inside a rounded square
            val clipPath = Path().apply {
                addRoundRect(iconRect, corner, corner, Path.Direction.CW)
            }
            c.save()
            c.clipPath(clipPath)
            iconDrawable.setBounds(
                (cx - half).toInt(),
                (cy - half).toInt(),
                (cx + half).toInt(),
                (cy + half).toInt()
            )
            iconDrawable.draw(c)
            c.restore()

            // Crisp double gold + emerald border around icon
            p.style = Paint.Style.STROKE
            p.strokeWidth = 4f
            p.shader = LinearGradient(
                iconRect.left, iconRect.top, iconRect.right, iconRect.bottom,
                intArrayOf(goldLight, goldMain, emerald, goldMain),
                null, Shader.TileMode.CLAMP
            )
            c.drawRoundRect(iconRect, corner, corner, p)
            p.shader = null

            val outerFrame = RectF(cx - half - 8f, cy - half - 8f, cx + half + 8f, cy + half + 8f)
            p.strokeWidth = 1.8f
            p.color = Color.argb(120, 255, 213, 79)
            c.drawRoundRect(outerFrame, corner + 6f, corner + 6f, p)
            return
        }

        // Fallback emblem only if app icon cannot be loaded
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3f
        p.color = goldMain
        c.drawCircle(cx, cy, 46f, p)

        p.style = Paint.Style.FILL
        p.color = goldLight
        c.drawCircle(cx - 4f, cy, 26f, p)
        p.color = 0xFF0A2419.toInt()
        c.drawCircle(cx + 8f, cy - 3f, 22f, p)

        val star = Path()
        buildStar(star, cx + 16f, cy - 4f, 11f, 5.5f)
        p.color = emerald
        c.drawPath(star, p)
    }

    private fun drawDividerLine(c: Canvas, cx: Float, y: Float, halfW: Float, gold: Int, emerald: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            shader = LinearGradient(
                cx - halfW, y, cx + halfW, y,
                intArrayOf(Color.TRANSPARENT, gold, gold, Color.TRANSPARENT),
                null, Shader.TileMode.CLAMP
            )
        }
        c.drawLine(cx - halfW, y, cx + halfW, y, p)
        p.shader = null
        p.style = Paint.Style.FILL
        p.color = emerald
        val diamond = Path().apply {
            moveTo(cx, y - 9f)
            lineTo(cx + 9f, y)
            lineTo(cx, y + 9f)
            lineTo(cx - 9f, y)
            close()
        }
        c.drawPath(diamond, p)
    }

    private fun drawCornerOrnament(c: Canvas, x: Float, y: Float, sx: Float, sy: Float, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            this.color = color
        }
        c.save()
        c.translate(x, y)
        c.scale(sx, sy)
        val path = Path().apply {
            moveTo(0f, 58f)
            lineTo(0f, 12f)
            quadTo(0f, 0f, 12f, 0f)
            lineTo(58f, 0f)
        }
        c.drawPath(path, p)
        p.style = Paint.Style.FILL
        val d = Path().apply {
            moveTo(18f, 8f)
            lineTo(28f, 18f)
            lineTo(18f, 28f)
            lineTo(8f, 18f)
            close()
        }
        c.drawPath(d, p)
        c.restore()
    }

    private fun drawVerificationSeal(
        c: Canvas,
        cx: Float,
        cy: Float,
        daysText: String,
        accent: Int,
        goldLight: Int,
        goldMain: Int
    ) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val sealStar = Path()
        buildStar(sealStar, cx, cy, 62f, 52f)
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(cx - 50f, cy - 50f, cx + 50f, cy + 50f, goldLight, goldMain, Shader.TileMode.CLAMP)
        c.drawPath(sealStar, p)
        p.shader = null

        p.color = 0xFF0A1D15.toInt()
        c.drawCircle(cx, cy, 42f, p)

        p.style = Paint.Style.STROKE
        p.strokeWidth = 2.5f
        p.color = accent
        c.drawCircle(cx, cy, 38f, p)

        val t = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            color = accent
            textSize = if (daysText.length >= 4) 20f else 24f
        }
        c.drawText(daysText, cx, cy + 2f, t)
        t.textSize = 10f
        t.color = goldLight
        c.drawText("VERIFIED", cx, cy + 19f, t)
    }

    private fun buildStar(path: Path, cx: Float, cy: Float, outerR: Float, innerR: Float) {
        path.reset()
        for (i in 0 until 16) {
            val r = if (i % 2 == 0) outerR else innerR
            val angle = i * (PI / 8.0) - PI / 2.0
            val x = cx + (cos(angle) * r).toFloat()
            val y = cy + (sin(angle) * r).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }

    fun saveToGallery(ctx: Context, bmp: Bitmap, milestoneDays: Int): Uri? {
        val fileName = "IslamicGuard_Certificate_${milestoneDays}D_${System.currentTimeMillis()}.png"
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/IslamicGuard")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = ctx.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
                resolver.openOutputStream(uri)?.use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } else {
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "IslamicGuard"
                )
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, fileName)
                FileOutputStream(file).use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                Uri.fromFile(file)
            }
        } catch (e: Exception) {
            AppLog.e("CERT", "save failed: ${e.message}")
            null
        }
    }

    fun shareCertificate(ctx: Context, bmp: Bitmap, caption: String): Boolean {
        return try {
            val dir = File(ctx.cacheDir, "share")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "islamic_guard_certificate.png")
            FileOutputStream(file).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val authority = "${ctx.applicationContext.packageName}.fileprovider"
            val uri: Uri = FileProvider.getUriForFile(ctx, authority, file)
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, caption)
                putExtra(Intent.EXTRA_TITLE, "Islamic Guard Certificate")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(Intent.createChooser(share, "Share Certificate"))
            true
        } catch (e: Exception) {
            AppLog.e("CERT", "share failed: ${e.message}")
            false
        }
    }
}
