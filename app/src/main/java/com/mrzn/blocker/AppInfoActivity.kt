/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * App information and main features screen (EN / BN).
 * Opened directly from the Home page Quick Actions grid (replacing the old Settings About row).
 */
class AppInfoActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bn = try { LanguageManager.isBangla(this) } catch (_: Exception) { false }
        val ver = readVersion()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF050A08.toInt())
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Opaque Header Bar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setBackgroundColor(0xF208130E.toInt())
        }
        topBar.addView(TextView(this).apply {
            text = "←"
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFF00E676.toInt())
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            background = GradientDrawable().apply {
                cornerRadius = dpf(12f)
                setColor(0x1E00E676)
                setStroke(dp(1), 0x4400E676)
            }
            setOnClickListener { finish() }
        })
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(14)
            }
        }
        titleCol.addView(TextView(this).apply {
            text = if (bn) "তথ্য" else "APP INFO"
            textSize = 17f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFFFFD54F.toInt())
            letterSpacing = 0.1f
        })
        titleCol.addView(TextView(this).apply {
            text = if (bn) "পরিচিতি ও প্রধান ফিচারসমূহ" else "About the app and its main features"
            textSize = 11.5f
            setTextColor(0xFF8FA39A.toInt())
        })
        topBar.addView(titleCol)
        root.addView(topBar)

        root.addView(View(this).apply {
            setBackgroundColor(0x3300E676)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
        })

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            isFillViewport = true
            clipToPadding = false
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            setPadding(dp(16), dp(14), dp(16), dp(28))
        }

        val animatedCards = mutableListOf<View>()

        // 1. Brand Hero Card with Real Islamic Guard App Icon
        val heroCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(20), dp(20), dp(18))
            elevation = dpf(10f)
            background = Tilt3DHelper.makeGlassCard(
                topColor = 0xF0123023.toInt(),
                bottomColor = 0xF007150F.toInt(),
                borderColor = 0x66FFC107,
                cornerPx = dpf(22f),
                strokePx = dp(1)
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        }
        Tilt3DHelper.attachInteractiveTilt(heroCard, maxTiltDeg = 6f, pressScale = 0.98f)

        val iconView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            val d = try { packageManager.getApplicationIcon(packageName) } catch (_: Exception) {
                ContextCompat.getDrawable(this@AppInfoActivity, R.mipmap.ic_launcher)
            }
            if (d != null) setImageDrawable(d)
            layoutParams = LinearLayout.LayoutParams(dp(72), dp(72))
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dpf(18f))
                }
            }
            clipToOutline = true
        }
        heroCard.addView(iconView)

        heroCard.addView(TextView(this).apply {
            text = "Islamic Guard"
            textSize = 21f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        })
        heroCard.addView(TextView(this).apply {
            text = if (bn) "আমার দ্বীন, আমার ঢাল • সম্পূর্ণ অফলাইন সুরক্ষা" else "My Deen, My Shield • 100% Offline Protection"
            textSize = 12f
            setTextColor(0xFF00E676.toInt())
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(3) }
        })
        heroCard.addView(TextView(this).apply {
            text = "v$ver  •  100% On-Device  •  Zero Server Tracking"
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(0xFFFFD54F.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(5), dp(12), dp(5))
            background = GradientDrawable().apply {
                cornerRadius = dpf(14f)
                setColor(0x1FFFC107)
                setStroke(dp(1), 0x44FFC107)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        })
        body.addView(heroCard)
        animatedCards.add(heroCard)

        // 2. Description / About
        val aboutCard = makeInfoCard(
            title = if (bn) "ইসলামিক গার্ড সম্পর্কে" else "ABOUT ISLAMIC GUARD",
            accent = 0xFF00E676.toInt(),
            bodyText = if (bn) {
                "Islamic Guard একটি অফলাইন-ভিত্তিক Android সুরক্ষা ও অভ্যাস গড়ার অ্যাপ। এটি ডিভাইসেই AI প্রযুক্তি ব্যবহার করে অনুপযুক্ত কনটেন্ট শনাক্ত করতে এবং অ্যাপ, জুয়া ও বিভ্রান্তিকর কনটেন্ট নিয়ন্ত্রণে সহায়তা করে।\n\n" +
                    "পাশাপাশি Iron Will, Goals, Milestones, Certificate, Friend Challenge, নামাজের সময় ও কিবলা কম্পাসের মাধ্যমে ভালো অভ্যাস গড়ে তুলতে সাহায্য করে।"
            } else {
                "Islamic Guard is an offline-first Android protection and habit-building app. It uses on-device AI to help detect inappropriate content and provides tools to manage apps, gambling-related content, and distracting content.\n\n" +
                    "It also includes Iron Will, personal Goals, Milestones, Certificates, Friend Challenges, Prayer Times, and a Qibla Compass to support positive daily habits."
            }
        )
        body.addView(aboutCard)
        animatedCards.add(aboutCard)

        // 3. Main Features
        val featuresCard = makeInfoCard(
            title = if (bn) "প্রধান ফিচারসমূহ" else "MAIN FEATURES",
            accent = 0xFF00E5FF.toInt(),
            bodyText = if (bn) {
                "• Adult Content Protection — AI-ভিত্তিক ছবি, ভিডিও ও স্ক্রিন কনটেন্ট স্ক্যানিং।\n\n" +
                    "• App Block — নির্বাচিত অ্যাপ ব্যবহারে নিয়ন্ত্রণ।\n\n" +
                    "• Gambling Block — জুয়া-সম্পর্কিত অ্যাপ ও ওয়েবসাইট নিয়ন্ত্রণে সহায়তা।\n\n" +
                    "• Safe Browser — ফিল্টারিং সুবিধাসহ নিরাপদ ব্রাউজিং।\n\n" +
                    "• Iron Will — দিন, ঘণ্টা, মিনিট ও সেকেন্ডসহ স্ট্রিক ট্র্যাকিং।\n\n" +
                    "• Goals & Milestones — ব্যক্তিগত লক্ষ্য, মাইলস্টোন ট্রফি ও সার্টিফিকেট।\n\n" +
                    "• Friend Challenge — QR কোডের মাধ্যমে বন্ধুদের সঙ্গে চ্যালেঞ্জ।\n\n" +
                    "• Prayer Times & Qibla — দৈনিক নামাজের সময় এবং কিবলা কম্পাস।"
            } else {
                "• Adult Content Protection — AI-assisted scanning of images, videos, and screen content.\n\n" +
                    "• App Block — Manage access to selected applications.\n\n" +
                    "• Gambling Block — Helps restrict gambling-related apps and websites.\n\n" +
                    "• Safe Browser — Browsing with content-filtering features.\n\n" +
                    "• Iron Will — Streak tracking in days, hours, minutes, and seconds.\n\n" +
                    "• Goals & Milestones — Personal goals, milestone trophies, and certificates.\n\n" +
                    "• Friend Challenge — Challenge friends using a QR code.\n\n" +
                    "• Prayer Times & Qibla — Daily prayer times and a Qibla compass."
            }
        )
        body.addView(featuresCard)
        animatedCards.add(featuresCard)

        // 5. Privacy & Security
        val privacyCard = makeInfoCard(
            title = if (bn) "প্রাইভেসি ও নিরাপত্তা" else "PRIVACY & DATA SECURITY",
            accent = 0xFF69F0AE.toInt(),
            bodyText = if (bn) {
                "আপনার কোনো ছবি, স্ক্রিনশট, ভিডিও, ব্রাউজিং ইতিহাস বা ব্যক্তিগত তথ্য কোনো সার্ভারে পাঠানো হয় না। AI স্ক্যানিং, সার্টিফিকেট তৈরি ও সমস্ত পরিসংখ্যান ১০০% আপনার ডিভাইসেই সংরক্ষিত থাকে।"
            } else {
                "None of your photos, screenshots, videos, browsing activity, or personal stats are ever uploaded to any server. All AI scanning, certificate creation, and analytics run 100% offline on your device."
            }
        )
        body.addView(privacyCard)
        animatedCards.add(privacyCard)

        // 6. YouTube Tutorial Button Card
        val ytCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            elevation = dpf(6f)
            background = Tilt3DHelper.makeGlassCard(
                topColor = 0xEE2B1114.toInt(),
                bottomColor = 0xEE14090B.toInt(),
                borderColor = 0x77FF5252,
                cornerPx = dpf(16f),
                strokePx = dp(1)
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
            setOnClickListener {
                try {
                    val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://youtube.com/@mrznapps_games"))
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(i)
                } catch (_: Exception) {}
            }
        }
        Tilt3DHelper.attachInteractiveTilt(ytCard, maxTiltDeg = 6f, pressScale = 0.97f)
        val ytInfo = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        ytInfo.addView(TextView(this).apply {
            text = if (bn) "▶ YouTube টিউটোরিয়াল চ্যানেল" else "▶ YouTube Tutorial Channel"
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        ytInfo.addView(TextView(this).apply {
            text = if (bn) "সেটআপ ও ব্যবহারের ভিডিও গাইড দেখুন" else "Watch setup & usage walkthroughs"
            textSize = 11.5f
            setTextColor(0xFFFF8A80.toInt())
        })
        ytCard.addView(ytInfo)
        ytCard.addView(TextView(this).apply {
            text = "→"
            textSize = 18f
            setTextColor(0xFFFF8A80.toInt())
        })
        body.addView(ytCard)
        animatedCards.add(ytCard)

        scroll.addView(body)
        root.addView(scroll)
        setContentView(root)
        applyThemeBackground(root)

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            topBar.setPadding(dp(16), dp(12) + bars.top, dp(16), dp(12))
            scroll.setPadding(0, 0, 0, bars.bottom)
            insets
        }

        body.post { Tilt3DHelper.animate3DEntrance(animatedCards, baseDelayMs = 30L, stepMs = 50L) }
    }

    private fun makeInfoCard(title: String, accent: Int, bodyText: String): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(15))
            elevation = dpf(6f)
            background = Tilt3DHelper.makeGlassCard(
                topColor = Tilt3DHelper.blendAlpha(accent, 22),
                bottomColor = 0xEE091510.toInt(),
                borderColor = Tilt3DHelper.blendAlpha(accent, 90),
                cornerPx = dpf(18f),
                strokePx = dp(1)
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        Tilt3DHelper.attachInteractiveTilt(card, maxTiltDeg = 4.5f, pressScale = 0.985f)

        card.addView(TextView(this).apply {
            text = title
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(accent)
            letterSpacing = 0.12f
        })
        card.addView(View(this).apply {
            setBackgroundColor(Tilt3DHelper.blendAlpha(accent, 65))
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(2)).apply {
                topMargin = dp(6)
                bottomMargin = dp(10)
            }
        })
        card.addView(TextView(this).apply {
            text = bodyText
            textSize = 12.5f
            setTextColor(0xFFD6E5DD.toInt())
            setLineSpacing(dpf(3.5f), 1f)
        })
        return card
    }

    private fun readVersion(): String = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(0)
            ).versionName ?: "5.5.1"
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0).versionName ?: "5.5.1"
        }
    } catch (_: Exception) { "5.5.1" }

    private fun applyThemeBackground(root: View) {
        try {
            val theme = ThemeManager.getSelected(this)
            if (theme == "theme_none") return
            val res = ThemeManager.getDrawableRes(this, theme)
            if (res == 0) return
            val img = ContextCompat.getDrawable(this, res) ?: return
            root.background = android.graphics.drawable.LayerDrawable(
                arrayOf(img, android.graphics.drawable.ColorDrawable(0xB8030806.toInt()))
            )
        } catch (_: Exception) {}
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun dpf(v: Float): Float = v * resources.displayMetrics.density
}
