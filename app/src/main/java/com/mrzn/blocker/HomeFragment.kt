/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.animation.ArgbEvaluator
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment

/**
 * Rebuilt 3D Animated Home Dashboard for Islamic Guard.
 * Combines real 3D orbital hero core (StreakOrb3DView), gyroscope/touch parallax,
 * tactile 3D tilt cards, staggered flip-up entrance, live telemetry, quick-action
 * 2x2 hub (Reward Vault, Certificate, Friend Challenge, Share), prayer card, and
 * interactive protection health tiles — preserving 100% of existing features.
 */
class HomeFragment : Fragment() {

    private var rootScroll: ScrollView? = null
    private var tvProfileName: TextView? = null
    private var tvProfileRank: TextView? = null
    private var ivProfilePic: ImageView? = null
    private var tvModeBadge: TextView? = null
    private var dotMode: View? = null
    private var ivShieldFloat: ImageView? = null

    private var orb3D: StreakOrb3DView? = null
    private var meterDays: TimeMeterGaugeView? = null
    private var meterHours: TimeMeterGaugeView? = null
    private var meterMins: TimeMeterGaugeView? = null
    private var meterSecs: TimeMeterGaugeView? = null
    private var tvDays: TextView? = null
    private var tvDaysUnit: TextView? = null
    private var tvSubtitle: TextView? = null
    private var tvHeroStageTag: TextView? = null
    private var tvMilestoneTitle: TextView? = null
    private var tvMilestonePct: TextView? = null
    private var milestoneFill: View? = null
    private var milestoneSpacer: View? = null

    private var btnStart: TextView? = null
    private var activeBtnRow: LinearLayout? = null
    private var btnReset: TextView? = null
    private var btnShareHero: TextView? = null

    private var tvBest: TextView? = null
    private var tvTotal: TextView? = null
    private var tvBlockedToday: TextView? = null
    private var tvVaultSub: TextView? = null

    private var tvPrayerCity: TextView? = null
    private var tvPrayerNext: TextView? = null

    private var tileAcc: StatusTile? = null
    private var tileAdmin: StatusTile? = null
    private var tileUsage: StatusTile? = null
    private var tileScanner: StatusTile? = null

    private var gyroController: Tilt3DHelper.GyroParallaxController? = null
    private var countUpAnim: ValueAnimator? = null
    private val animators = mutableListOf<ValueAnimator>()
    private val handler = Handler(Looper.getMainLooper())
    private var hasPlayedEntrance = false

    private data class StatusTile(
        val card: LinearLayout,
        val dot: View,
        val status: TextView
    )

    private val ticker = object : Runnable {
        override fun run() {
            if (isAdded) {
                updateTime()
                handler.postDelayed(this, 1000L)
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        return try {
            buildDashboardView(ctx)
        } catch (t: Throwable) {
            CrashCatcher.record(ctx, "HomeFragment.onCreateView", t)
            buildCrashFallbackView(ctx, t)
        }
    }

    private fun buildCrashFallbackView(ctx: Context, error: Throwable): View {
        val msg = "${error::class.java.simpleName}: ${error.message ?: "unknown error"}\n\n" +
            error.stackTrace.take(8).joinToString("\n") { "at $it" }
        return ScrollView(ctx).apply {
            setBackgroundColor(0xFF050A08.toInt())
            addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(40), dp(20), dp(24))
                addView(TextView(ctx).apply {
                    text = "Home Screen Error"
                    textSize = 18f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    setTextColor(0xFFFF5252.toInt())
                })
                addView(TextView(ctx).apply {
                    text = msg
                    textSize = 11.5f
                    typeface = Typeface.MONOSPACE
                    setTextColor(0xFFE6FFF2.toInt())
                    setTextIsSelectable(true)
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(12) }
                })
                addView(TextView(ctx).apply {
                    text = "Copy Error"
                    textSize = 13f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    setTextColor(0xFF04140D.toInt())
                    gravity = Gravity.CENTER
                    setPadding(dp(16), dp(12), dp(16), dp(12))
                    background = GradientDrawable().apply {
                        cornerRadius = dpf(12f)
                        setColor(0xFF00E676.toInt())
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(16) }
                    setOnClickListener {
                        try {
                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                            cm?.setPrimaryClip(android.content.ClipData.newPlainText("IslamicGuardError", CrashCatcher.getLast(ctx) ?: msg))
                            Toast.makeText(ctx, "Error copied", Toast.LENGTH_SHORT).show()
                        } catch (_: Throwable) {}
                    }
                })
            })
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        try { applyThemeToRoot(view) } catch (_: Throwable) {}
        try {
            gyroController = Tilt3DHelper.GyroParallaxController(requireContext())
            bindGyroTargets(view)
        } catch (t: Throwable) {
            CrashCatcher.record(requireContext(), "HomeFragment.gyroInit", t)
        }
    }

    override fun onResume() {
        super.onResume()
        val ctx = context ?: return
        try { ModeManager.checkAndDowngradeIfNeeded(ctx) } catch (_: Throwable) {}
        try { view?.let { applyThemeToRoot(it) } } catch (_: Throwable) {}
        try { StreakManager.checkInToday(ctx) } catch (_: Throwable) {}

        try { render() } catch (t: Throwable) { CrashCatcher.record(ctx, "HomeFragment.render", t) }
        try { refreshProfile() } catch (_: Throwable) {}
        try { refreshPermissions() } catch (_: Throwable) {}
        try { loadPrayerTimes() } catch (_: Throwable) {}

        try {
            val animOn = isAnimationsEnabled(ctx)
            orb3D?.setAnimationsEnabled(animOn)
            meterDays?.setGlowEnabled(animOn)
            meterHours?.setGlowEnabled(animOn)
            meterMins?.setGlowEnabled(animOn)
            meterSecs?.setGlowEnabled(animOn)
            if (animOn) {
                startContinuousAnimations()
                gyroController?.start()
            } else {
                stopContinuousAnimations()
                gyroController?.stop()
            }
        } catch (t: Throwable) {
            CrashCatcher.record(ctx, "HomeFragment.anim", t)
        }

        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(ticker)
        gyroController?.stop()
        stopContinuousAnimations()
        orb3D?.stopAnimation()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        handler.removeCallbacks(ticker)
        gyroController?.stop()
        gyroController = null
        stopContinuousAnimations()
        countUpAnim?.cancel()
        countUpAnim = null
        orb3D?.stopAnimation()
        hasPlayedEntrance = false
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun dpf(v: Float): Float = v * resources.displayMetrics.density

    private fun isAnimationsEnabled(ctx: Context): Boolean = try {
        ctx.getSharedPreferences("mrzn_settings", Context.MODE_PRIVATE)
            .getBoolean("animation", true)
    } catch (_: Exception) { true }

    private fun buildDashboardView(ctx: Context): View {
        val isBn = try { LanguageManager.isBangla(ctx) } catch (_: Exception) { false }

        val scroll = ScrollView(ctx).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            setBackgroundColor(0xFF050A08.toInt())
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        rootScroll = scroll

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(16), dp(14), dp(16), dp(26))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val entranceViews = mutableListOf<View>()

        // 1. 3D Profile & Mode Header Card
        val profileCard = buildProfileCard(ctx, isBn)
        profileCard.tag = "parallax_light"
        root.addView(profileCard)
        entranceViews.add(profileCard)

        // 2. Hero 3D Orbital Streak Stage
        val heroCard = buildHeroOrbCard(ctx, isBn)
        heroCard.tag = "parallax_hero"
        root.addView(heroCard)
        entranceViews.add(heroCard)

        // 3. 3-Column 3D Telemetry Stats Row (BEST / TOTAL / BLOCKED TODAY)
        val statsRow = buildStatsRow(ctx, isBn)
        statsRow.tag = "parallax_mid"
        root.addView(statsRow)
        entranceViews.add(statsRow)

        // 4. 2x2 Quick Actions Hub (Vault / Certificate / Challenge / Share)
        root.addView(makeSectionHeader(if (isBn) "দ্রুত অ্যাক্সেস" else "QUICK ACTIONS", 0xFFFFD54F.toInt()))
        val actionsGrid = buildQuickActionsGrid(ctx, isBn)
        root.addView(actionsGrid)
        entranceViews.add(actionsGrid)

        // 5. Next Prayer 3D Banner
        val prayerCard = buildPrayerBanner(ctx, isBn)
        root.addView(prayerCard)
        entranceViews.add(prayerCard)

        // 6. System Protection Health 2x2 Tiles
        root.addView(makeSectionHeader(if (isBn) "সুরক্ষা স্ট্যাটাস" else "PROTECTION HEALTH", 0xFF00E676.toInt()))
        val healthGrid = buildHealthGrid(ctx, isBn)
        root.addView(healthGrid)
        entranceViews.add(healthGrid)

        // Bottom breathing room for floating bottom navigation
        root.addView(View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(16))
        })

        scroll.addView(root)

        // Safe system bar insets
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            root.setPadding(dp(16), dp(12) + bars.top, dp(16), dp(24) + bars.bottom)
            insets
        }

        if (!hasPlayedEntrance) {
            hasPlayedEntrance = true
            scroll.post {
                if (isAdded && isAnimationsEnabled(ctx)) {
                    Tilt3DHelper.animate3DEntrance(entranceViews)
                }
            }
        }
        return scroll
    }

    private fun buildProfileCard(ctx: Context, isBn: Boolean): View {
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(11), dp(12), dp(11))
            elevation = dpf(8f)
            background = Tilt3DHelper.makeGlassCard(
                topColor = 0xEE132E22.toInt(),
                bottomColor = 0xEE08150F.toInt(),
                borderColor = 0x5500E676,
                cornerPx = dpf(18f),
                strokePx = dp(1)
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
            setOnClickListener {
                try { startActivity(Intent(ctx, ProfileActivity::class.java)) } catch (_: Exception) {}
            }
        }
        Tilt3DHelper.attachInteractiveTilt(card, maxTiltDeg = 6f, pressScale = 0.975f)

        // Clipped rounded-square profile icon/photo
        val photoFrame = FrameLayout(ctx).apply {
            val size = dp(48)
            val rad = dpf(13f)
            layoutParams = LinearLayout.LayoutParams(size, size)
            background = GradientDrawable().apply {
                cornerRadius = rad
                setColor(0xFF06110C.toInt())
            }
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, rad)
                }
            }
            clipToOutline = true
        }
        val ivPic = ImageView(ctx).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(R.drawable.app_logo)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        ivProfilePic = ivPic
        photoFrame.addView(ivPic)
        photoFrame.addView(View(ctx).apply {
            background = GradientDrawable().apply {
                cornerRadius = dpf(13f)
                setColor(Color.TRANSPARENT)
                setStroke(dp(1).coerceAtLeast(1), 0xAA00E676.toInt())
            }
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        })
        card.addView(photoFrame)

        val info = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(12)
                marginEnd = dp(8)
            }
        }
        val tvName = TextView(ctx).apply {
            text = "User"
            textSize = 15.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.WHITE)
            maxLines = 1
        }
        tvProfileName = tvName
        val tvRank = TextView(ctx).apply {
            text = if (isBn) "আমার দ্বীন, আমার ঢাল" else "My Deen, My Shield"
            textSize = 11f
            setTextColor(0xFF00E676.toInt())
            maxLines = 1
        }
        tvProfileRank = tvRank
        info.addView(tvName)
        info.addView(tvRank)
        card.addView(info)

        // Compact Mode pill badge
        val modePill = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(6), dp(10), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dpf(20f)
                setColor(0x2200E676)
                setStroke(dp(1), 0x6600E676)
            }
        }
        val dot = View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply { marginEnd = dp(6) }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF00E676.toInt())
            }
        }
        dotMode = dot
        val tvMode = TextView(ctx).apply {
            text = "EASY"
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFFE6FFF2.toInt())
            letterSpacing = 0.08f
        }
        tvModeBadge = tvMode
        modePill.addView(dot)
        modePill.addView(tvMode)
        card.addView(modePill)

        return card
    }

    private fun buildHeroOrbCard(ctx: Context, isBn: Boolean): View {
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(12), dp(15), dp(12), dp(16))
            elevation = dpf(14f)
            background = Tilt3DHelper.makeGlassCard(
                topColor = 0xF40C1F17.toInt(),
                bottomColor = 0xF4040A07.toInt(),
                borderColor = 0x66FFD54F,
                cornerPx = dpf(26f),
                strokePx = dp(1)
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        }
        Tilt3DHelper.applyCameraDepth(card)

        // Clean Header Row: IRON WILL + Subtle Gold Status Tag
        val topRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), 0, dp(6), 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val titleCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(ctx).apply {
            text = "IRON WILL"
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFFFFD54F.toInt())
            letterSpacing = 0.24f
        })
        titleCol.addView(TextView(ctx).apply {
            text = if (isBn) "দৃঢ় সংকল্প, পবিত্র জীবন" else "Discipline & Faith"
            textSize = 11f
            setTextColor(0xFF8FA89C.toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(1) }
        })
        topRow.addView(titleCol)

        val stageTag = TextView(ctx).apply {
            text = if (isBn) "সক্রিয়" else "ACTIVE"
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFF00E676.toInt())
            letterSpacing = 0.12f
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = GradientDrawable().apply {
                cornerRadius = dpf(12f)
                setColor(0x1F00E676)
                setStroke(dp(1), 0x5500E676)
            }
        }
        tvHeroStageTag = stageTag
        topRow.addView(stageTag)
        card.addView(topRow)

        // MASSIVE Golden Islamic Mandala + 4-Ring Live Chrono Centerpiece
        val orbStage = FrameLayout(ctx).apply {
            clipChildren = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(304)
            ).apply { topMargin = dp(2) }
        }

        val orb = StreakOrb3DView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(304),
                Gravity.CENTER
            )
        }
        orb3D = orb
        orbStage.addView(orb)

        // Centered bold Day counter cleanly inside the giant obsidian glass medallion
        val centerCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            isClickable = false
            isFocusable = false
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }
        val tvD = TextView(ctx).apply {
            text = "0"
            textSize = 72f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFFFFFFFF.toInt())
            includeFontPadding = false
            gravity = Gravity.CENTER
            setShadowLayer(18f, 0f, 3f, 0xCC021A10.toInt())
        }
        tvDays = tvD

        val tvU = TextView(ctx).apply {
            text = if (isBn) "দিন" else "DAYS"
            textSize = 13.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFFB9F6CA.toInt())
            letterSpacing = 0.30f
            gravity = Gravity.CENTER
            setShadowLayer(10f, 0f, 2f, 0xCC021A10.toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(2) }
        }
        tvDaysUnit = tvU

        centerCol.addView(tvD)
        centerCol.addView(tvU)
        orbStage.addView(centerCol)
        card.addView(orbStage)

        // 4 Live Speedometer-Style Meters Row (DAYS · HRS · MIN · SEC)
        val metersRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(4), 0, dp(4), 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        }
        val (mDaysPod, mDaysView) = makeMeterPod(ctx, if (isBn) "দিন" else "DAYS", 0xFF00E676.toInt(), marginEndDp = 6)
        val (mHrsPod, mHrsView) = makeMeterPod(ctx, if (isBn) "ঘণ্টা" else "HRS", 0xFFFFD54F.toInt(), marginEndDp = 6)
        val (mMinPod, mMinView) = makeMeterPod(ctx, if (isBn) "মিনিট" else "MIN", 0xFF2AF598.toInt(), marginEndDp = 6)
        val (mSecPod, mSecView) = makeMeterPod(ctx, if (isBn) "সেকেন্ড" else "SEC", 0xFF38BDF8.toInt(), marginEndDp = 0)
        meterDays = mDaysView
        meterHours = mHrsView
        meterMins = mMinView
        meterSecs = mSecView
        metersRow.addView(mDaysPod)
        metersRow.addView(mHrsPod)
        metersRow.addView(mMinPod)
        metersRow.addView(mSecPod)
        card.addView(metersRow)

        // Subtitle
        val tvSub = TextView(ctx).apply {
            text = if (isBn) "আপনার যাত্রা শুরু করুন" else "Begin your journey"
            textSize = 12f
            setTextColor(0xFFB5C9BF.toInt())
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        tvSubtitle = tvSub
        card.addView(tvSub)

        // Sleek Recessed Milestone Progress Strip (clean bar + exact label)
        val msBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dpf(14f)
                setColor(0x28000000)
                setStroke(dp(1), 0x26FFD54F)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        val msTop = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tvMsTitle = TextView(ctx).apply {
            text = if (isBn) "পরবর্তী লক্ষ্য" else "Next Milestone"
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFFFFE082.toInt())
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        tvMilestoneTitle = tvMsTitle
        val tvMsPct = TextView(ctx).apply {
            text = "0%"
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFF00E676.toInt())
        }
        tvMilestonePct = tvMsPct
        msTop.addView(tvMsTitle)
        msTop.addView(tvMsPct)
        msBox.addView(msTop)

        val msTrack = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 100f
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(6)
            ).apply { topMargin = dp(7) }
            background = GradientDrawable().apply {
                cornerRadius = dpf(3f)
                setColor(0xFF162720.toInt())
            }
        }
        val msFill = View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0f)
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xFF00E676.toInt(), 0xFFFFD54F.toInt())
            ).apply { cornerRadius = dpf(3f) }
        }
        val msSpacer = View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 100f)
        }
        milestoneFill = msFill
        milestoneSpacer = msSpacer
        msTrack.addView(msFill)
        msTrack.addView(msSpacer)
        msBox.addView(msTrack)
        card.addView(msBox)

        // Primary START 3D Button (shown when streak inactive)
        val startBtn = TextView(ctx).apply {
            text = if (isBn) "যাত্রা শুরু করুন" else "START JOURNEY"
            textSize = 14.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFF04140D.toInt())
            letterSpacing = 0.14f
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(14), dp(16), dp(14))
            elevation = dpf(6f)
            background = Tilt3DHelper.make3DButton(
                topColor = 0xFF3BFF99.toInt(),
                bottomColor = 0xFF00C853.toInt(),
                borderColor = 0xAAFFFFFF.toInt(),
                cornerPx = dpf(14f),
                strokePx = dp(1)
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(16) }
            setOnClickListener { onStartClicked() }
        }
        Tilt3DHelper.attachInteractiveTilt(startBtn, maxTiltDeg = 5f, pressScale = 0.96f)
        btnStart = startBtn
        card.addView(startBtn)

        // Active Action Row (Share + Reset)
        val actRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(16) }
        }
        val shareBtn = TextView(ctx).apply {
            text = if (isBn) "শেয়ার করুন" else "SHARE"
            textSize = 12.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFF00E676.toInt())
            letterSpacing = 0.1f
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = Tilt3DHelper.make3DButton(
                topColor = 0x2600E676,
                bottomColor = 0x1400C853,
                borderColor = 0x8800E676.toInt(),
                cornerPx = dpf(13f),
                strokePx = dp(1)
            )
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                try { startActivity(Intent(ctx, ShareActivity::class.java)) } catch (_: Exception) {}
            }
        }
        Tilt3DHelper.attachInteractiveTilt(shareBtn, maxTiltDeg = 6f, pressScale = 0.96f)
        btnShareHero = shareBtn

        val resetBtn = TextView(ctx).apply {
            text = if (isBn) "রিসেট" else "RESET"
            textSize = 12.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFFFF5252.toInt())
            letterSpacing = 0.1f
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = Tilt3DHelper.make3DButton(
                topColor = 0x26FF1744,
                bottomColor = 0x14B71C1C,
                borderColor = 0x88FF1744.toInt(),
                cornerPx = dpf(13f),
                strokePx = dp(1)
            )
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { onResetClicked() }
        }
        Tilt3DHelper.attachInteractiveTilt(resetBtn, maxTiltDeg = 6f, pressScale = 0.96f)
        btnReset = resetBtn

        actRow.addView(shareBtn)
        actRow.addView(resetBtn)
        activeBtnRow = actRow
        card.addView(actRow)

        return card
    }

    private fun buildStatsRow(ctx: Context, isBn: Boolean): View {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(14), dp(8), dp(14))
            elevation = dpf(8f)
            background = Tilt3DHelper.makeGlassCard(
                topColor = 0xEE11281E.toInt(),
                bottomColor = 0xEE08140F.toInt(),
                borderColor = 0x4400E676,
                cornerPx = dpf(18f),
                strokePx = dp(1)
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        }
        Tilt3DHelper.attachInteractiveTilt(row, maxTiltDeg = 6f, pressScale = 0.98f)

        val (bestCell, bestTv) = makeStatCell(ctx, "0", if (isBn) "সর্বোচ্চ" else "BEST", 0xFFFFD54F.toInt())
        val (totalCell, totalTv) = makeStatCell(ctx, "0", if (isBn) "মোট দিন" else "TOTAL", 0xFF00E676.toInt())
        val (blkCell, blkTv) = makeStatCell(ctx, "0", if (isBn) "আজ ব্লক" else "BLOCKED", 0xFF00E5FF.toInt())

        blkCell.setOnClickListener {
            try { startActivity(Intent(ctx, LogsActivity::class.java)) } catch (_: Exception) {}
        }

        tvBest = bestTv
        tvTotal = totalTv
        tvBlockedToday = blkTv

        row.addView(bestCell)
        row.addView(makeVertDivider(ctx))
        row.addView(totalCell)
        row.addView(makeVertDivider(ctx))
        row.addView(blkCell)
        return row
    }

    private fun makeStatCell(ctx: Context, initial: String, label: String, color: Int): Pair<LinearLayout, TextView> {
        val tvVal = TextView(ctx).apply {
            text = initial
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(color)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val cell = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            addView(tvVal)
            addView(TextView(ctx).apply {
                text = label
                textSize = 10f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(0xFF8FA39A.toInt())
                letterSpacing = 0.08f
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(3) }
            })
        }
        return cell to tvVal
    }

    private fun makeVertDivider(ctx: Context): View = View(ctx).apply {
        setBackgroundColor(0x28FFFFFF)
        layoutParams = LinearLayout.LayoutParams(dp(1), dp(34)).apply {
            gravity = Gravity.CENTER_VERTICAL
        }
    }

    private fun buildQuickActionsGrid(ctx: Context, isBn: Boolean): View {
        val wrap = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        }

        val row1 = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        val (vaultCard, vaultSub) = makeQuickTile(
            ctx, R.drawable.ic_m3_trophy,
            if (isBn) "রিওয়ার্ড ভল্ট" else "Reward Vault",
            "0/9 Unlocked",
            0xFFFFC107.toInt(),
            marginEndDp = 10
        ) {
            try { startActivity(Intent(ctx, RewardVaultActivity::class.java)) } catch (_: Exception) {}
        }
        tvVaultSub = vaultSub

        val (certCard, _) = makeQuickTile(
            ctx, R.drawable.ic_m3_workspace_premium,
            if (isBn) "সার্টিফিকেট" else "Certificate",
            if (isBn) "তৈরি ও শেয়ার করুন" else "Create & share",
            0xFF00E676.toInt(),
            marginEndDp = 0
        ) {
            try { startActivity(Intent(ctx, CertificateActivity::class.java)) } catch (_: Exception) {}
        }
        row1.addView(vaultCard)
        row1.addView(certCard)

        val row2 = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val (friendCard, _) = makeQuickTile(
            ctx, R.drawable.ic_m3_group,
            if (isBn) "ফ্রেন্ড চ্যালেঞ্জ" else "Challenge",
            if (isBn) "QR দিয়ে তুলনা" else "Compare via QR",
            0xFF00E5FF.toInt(),
            marginEndDp = 10
        ) {
            try { startActivity(Intent(ctx, FriendChallengeActivity::class.java)) } catch (_: Exception) {}
        }

        val (infoCard, _) = makeQuickTile(
            ctx, R.drawable.ic_m3_info,
            if (isBn) "অ্যাপ তথ্য ও গাইড" else "App Info & Guide",
            if (isBn) "ব্যবহার বিধি ও সমাধান" else "Guide, fixes & info",
            0xFF69F0AE.toInt(),
            marginEndDp = 0
        ) {
            try { startActivity(Intent(ctx, AppInfoActivity::class.java)) } catch (_: Exception) {}
        }
        row2.addView(friendCard)
        row2.addView(infoCard)

        wrap.addView(row1)
        wrap.addView(row2)
        return wrap
    }

    private fun makeQuickTile(
        ctx: Context,
        iconRes: Int,
        title: String,
        subtitle: String,
        accent: Int,
        marginEndDp: Int,
        onClick: () -> Unit
    ): Pair<LinearLayout, TextView> {
        val tvSub = TextView(ctx).apply {
            text = subtitle
            textSize = 11f
            setTextColor(0xFF9EB5AA.toInt())
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(2) }
        }
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(13), dp(14), dp(13))
            elevation = dpf(6f)
            background = Tilt3DHelper.makeGlassCard(
                topColor = Tilt3DHelper.blendAlpha(accent, 34),
                bottomColor = 0xEE091812.toInt(),
                borderColor = Tilt3DHelper.blendAlpha(accent, 110),
                cornerPx = dpf(16f),
                strokePx = dp(1)
            )
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (marginEndDp > 0) marginEnd = dp(marginEndDp)
            }
            addView(M3IconHelper.iconBadge(ctx, iconRes, accent, boxDp = 36, iconDp = 20, cornerDp = 11))
            addView(TextView(ctx).apply {
                text = title
                textSize = 13.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(Color.WHITE)
                maxLines = 1
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
            })
            addView(tvSub)
            setOnClickListener { onClick() }
        }
        Tilt3DHelper.attachInteractiveTilt(card, maxTiltDeg = 9f, pressScale = 0.955f)
        return card to tvSub
    }

    private fun buildPrayerBanner(ctx: Context, isBn: Boolean): View {
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(14), dp(14))
            elevation = dpf(8f)
            background = Tilt3DHelper.makeGlassCard(
                topColor = 0xEE102A20.toInt(),
                bottomColor = 0xEE071610.toInt(),
                borderColor = 0x5500E676,
                cornerPx = dpf(18f),
                strokePx = dp(1)
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
            setOnClickListener {
                try { startActivity(Intent(ctx, PrayerTimeActivity::class.java)) } catch (_: Exception) {}
            }
        }
        Tilt3DHelper.attachInteractiveTilt(card, maxTiltDeg = 6f, pressScale = 0.975f)

        val iconWrap = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            background = GradientDrawable().apply {
                cornerRadius = dpf(12f)
                setColor(0x2200E676)
                setStroke(dp(1), 0x5500E676)
            }
        }
        iconWrap.addView(ImageView(ctx).apply {
            setImageResource(R.drawable.ic_mosque)
            setColorFilter(0xFF00E676.toInt())
            layoutParams = FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER)
        })
        card.addView(iconWrap)

        val info = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(12)
                marginEnd = dp(8)
            }
        }
        val tvCity = TextView(ctx).apply {
            text = if (isBn) "নামাজের সময়সূচি" else "Prayer Times"
            textSize = 11f
            setTextColor(0xFF8FA39A.toInt())
        }
        val tvNext = TextView(ctx).apply {
            text = "Loading..."
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(1) }
        }
        tvPrayerCity = tvCity
        tvPrayerNext = tvNext
        info.addView(tvCity)
        info.addView(tvNext)
        card.addView(info)

        card.addView(ImageView(ctx).apply {
            setImageResource(R.drawable.ic_chevron_right)
            setColorFilter(0xFF00E676.toInt())
            layoutParams = LinearLayout.LayoutParams(dp(18), dp(18))
        })
        return card
    }

    private fun buildHealthGrid(ctx: Context, isBn: Boolean): View {
        val wrap = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val row1 = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(9) }
        }
        val row2 = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val tAcc = makeStatusTile(ctx, if (isBn) "অ্যাক্সেসিবিলিটি" else "Accessibility", marginEndDp = 9) {
            if (!isAccessibilityOn()) {
                try { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } catch (_: Exception) {}
            } else {
                Toast.makeText(ctx, "Accessibility is active", Toast.LENGTH_SHORT).show()
            }
        }
        val tAdmin = makeStatusTile(ctx, if (isBn) "ডিভাইস অ্যাডমিন" else "Device Admin", marginEndDp = 0) {
            if (ModeManager.getMode(ctx) != ModeManager.MODE_EASY && !isAdminActive()) {
                try { startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) } catch (_: Exception) {}
            }
        }
        val tUsage = makeStatusTile(ctx, if (isBn) "ইউসেজ অ্যাক্সেস" else "Usage Access", marginEndDp = 9) {
            if (!hasUsageAccess()) {
                try { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } catch (_: Exception) {}
            }
        }
        val tScan = makeStatusTile(ctx, if (isBn) "স্ক্রিন স্ক্যানার" else "Screen Scanner", marginEndDp = 0) {
            if (!BlockerAccessibilityService.isRunning) {
                try { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } catch (_: Exception) {}
            } else {
                Toast.makeText(ctx, "Screen Scanner is protecting", Toast.LENGTH_SHORT).show()
            }
        }

        tileAcc = tAcc
        tileAdmin = tAdmin
        tileUsage = tUsage
        tileScanner = tScan

        row1.addView(tAcc.card)
        row1.addView(tAdmin.card)
        row2.addView(tUsage.card)
        row2.addView(tScan.card)
        wrap.addView(row1)
        wrap.addView(row2)
        return wrap
    }

    private fun makeStatusTile(ctx: Context, label: String, marginEndDp: Int, onClick: () -> Unit): StatusTile {
        val dot = View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply { marginEnd = dp(6) }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFFFF1744.toInt())
            }
        }
        val tvStatus = TextView(ctx).apply {
            text = "OFF"
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFFFF5252.toInt())
        }
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(11), dp(12), dp(11))
            elevation = dpf(4f)
            background = Tilt3DHelper.makeGlassCard(
                topColor = 0xEE0F221A.toInt(),
                bottomColor = 0xEE08130E.toInt(),
                borderColor = 0x33FFFFFF,
                cornerPx = dpf(14f),
                strokePx = dp(1)
            )
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (marginEndDp > 0) marginEnd = dp(marginEndDp)
            }
            addView(TextView(ctx).apply {
                text = label
                textSize = 11.5f
                setTextColor(0xFFD0E2D9.toInt())
                maxLines = 1
            })
            val statusRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(5) }
                addView(dot)
                addView(tvStatus)
            }
            addView(statusRow)
            setOnClickListener { onClick() }
        }
        Tilt3DHelper.attachInteractiveTilt(card, maxTiltDeg = 7f, pressScale = 0.96f)
        return StatusTile(card, dot, tvStatus)
    }

    private fun makeSectionHeader(textStr: String, color: Int): TextView = TextView(requireContext()).apply {
        text = textStr
        textSize = 10.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextColor(color)
        letterSpacing = 0.18f
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(2)
            bottomMargin = dp(8)
        }
    }

    private fun bindGyroTargets(root: View) {
        val list = mutableListOf<Pair<View, Float>>()
        root.findViewWithTag<View>("parallax_light")?.let { list.add(it to 0.35f) }
        root.findViewWithTag<View>("parallax_mid")?.let { list.add(it to 0.48f) }
        gyroController?.bind(list, orb3D)
    }

    private fun applyThemeToRoot(root: View) {
        try {
            val ctx = requireContext()
            val theme = ThemeManager.getSelected(ctx)
            if (theme == "theme_none") {
                root.setBackgroundColor(0xFF050A08.toInt())
                return
            }
            val res = ThemeManager.getDrawableRes(ctx, theme)
            if (res == 0) {
                root.setBackgroundColor(0xFF050A08.toInt())
                return
            }
            val img = ContextCompat.getDrawable(ctx, res) ?: run {
                root.setBackgroundColor(0xFF050A08.toInt())
                return
            }
            val overlay = android.graphics.drawable.ColorDrawable(0xB3030806.toInt())
            root.background = android.graphics.drawable.LayerDrawable(arrayOf(img, overlay))
        } catch (_: Exception) {
            root.setBackgroundColor(0xFF050A08.toInt())
        }
    }

    private fun render() {
        val ctx = context ?: return
        val isBn = try { LanguageManager.isBangla(ctx) } catch (_: Exception) { false }
        try {
            val days = StreakManager.getCurrentStreak(ctx)
            val best = StreakManager.getBestStreak(ctx)
            val total = StreakManager.getTotalClean(ctx)
            val blockedToday = try { StatsTracker.getToday(ctx) } catch (_: Exception) { 0 }
            val active = StreakManager.isActive(ctx)

            tvBest?.text = "$best"
            tvTotal?.text = "$total"
            tvBlockedToday?.text = "$blockedToday"
            tvDaysUnit?.text = if (isBn) "দিন" else if (days == 1) "DAY" else "DAYS"
            animateCountUp(days)

            // Vault unlock counter
            val unlockedCount = try { RewardManager.getUnlockedCount(ctx) } catch (_: Exception) { 0 }
            val totalMilestones = MilestonesManager.ALL.size
            tvVaultSub?.text = if (isBn) "$unlockedCount/$totalMilestones আনলকড" else "$unlockedCount/$totalMilestones Unlocked"

            // Next Milestone target & precise fractional progress (includes current elapsed hours!)
            val next = MilestonesManager.ALL.firstOrNull { days < it.days }
            val startMs = StreakManager.getStartTime(ctx)
            val exactDays = if (active && startMs > 0L) {
                ((System.currentTimeMillis() - startMs).coerceAtLeast(0L)).toFloat() / (24f * 60f * 60f * 1000f)
            } else 0f
            val frac = if (next != null && active) {
                (exactDays / next.days.coerceAtLeast(1)).coerceIn(0f, 1f)
            } else if (next == null && active) 1f else 0f
            val pctInt = (frac * 100f).toInt().coerceIn(0, 100)

            orb3D?.setActive(active)
            orb3D?.setProgress(frac, animate = true)

            (milestoneFill?.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
                lp.weight = pctInt.coerceAtLeast(if (active) 3 else 0).toFloat()
                milestoneFill?.layoutParams = lp
            }
            (milestoneSpacer?.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
                lp.weight = (100 - pctInt.coerceAtLeast(if (active) 3 else 0)).toFloat()
                milestoneSpacer?.layoutParams = lp
            }
            tvMilestonePct?.text = "$pctInt%"

            if (active) {
                btnStart?.visibility = View.GONE
                activeBtnRow?.visibility = View.VISIBLE
                tvHeroStageTag?.text = if (isBn) "সক্রিয়" else "ACTIVE"
                tvHeroStageTag?.setTextColor(0xFF00E676.toInt())
                tvHeroStageTag?.background = GradientDrawable().apply {
                    cornerRadius = dpf(12f)
                    setColor(0x1F00E676)
                    setStroke(dp(1), 0x5500E676)
                }
                tvSubtitle?.text = if (days == 0) {
                    if (isBn) "দিন ১ চলছে — ২৪ ঘণ্টা পূর্ণ হলেই ১ দিন যুক্ত হবে।" else "Day 1 in progress — completes at 24h."
                } else {
                    if (isBn) "চালিয়ে যান, প্রতিটি ঘণ্টাই মূল্যবান।" else "Keep going. Every hour counts."
                }
                tvMilestoneTitle?.text = if (next != null) {
                    val rem = (next.days - days).coerceAtLeast(1)
                    if (isBn) "পরবর্তী: ${next.days} দিন • আর $rem দিন" else "Next: ${next.label} (${rem}d left)"
                } else {
                    if (isBn) "সকল মাইলস্টোন অর্জিত!" else "All milestones conquered!"
                }
                updateTime()
            } else {
                btnStart?.visibility = View.VISIBLE
                activeBtnRow?.visibility = View.GONE
                tvHeroStageTag?.text = if (isBn) "প্রস্তুত" else "READY"
                tvHeroStageTag?.setTextColor(0xFFFFD54F.toInt())
                tvHeroStageTag?.background = GradientDrawable().apply {
                    cornerRadius = dpf(12f)
                    setColor(0x1FFFD54F)
                    setStroke(dp(1), 0x55FFD54F)
                }
                tvSubtitle?.text = if (isBn) "আজই আপনার পবিত্র যাত্রা শুরু করুন" else "Begin your journey today"
                tvMilestoneTitle?.text = if (isBn) "প্রথম লক্ষ্য: ১ দিন স্ট্রিক" else "First goal: 1-Day Streak"
                meterDays?.update("00", 0f)
                meterHours?.update("00", 0f)
                meterMins?.update("00", 0f)
                meterSecs?.update("00", 0f)
                orb3D?.setTimeMeters(0f, 0f, 0f, 0f)
            }

            // Protection Mode badge
            val mode = ModeManager.getMode(ctx)
            val (modeLabel, modeColor) = when (mode) {
                ModeManager.MODE_HARD -> (if (isBn) "হার্ড" else "HARD") to 0xFFFFC107.toInt()
                ModeManager.MODE_EXTRA -> (if (isBn) "এক্সট্রা" else "EXTRA") to 0xFFFF5252.toInt()
                else -> (if (isBn) "সহজ" else "EASY") to 0xFF00E676.toInt()
            }
            tvModeBadge?.text = modeLabel
            (dotMode?.background as? GradientDrawable)?.setColor(modeColor)
        } catch (_: Exception) {}
    }

    private fun refreshProfile() {
        val ctx = context ?: return
        val isBn = try { LanguageManager.isBangla(ctx) } catch (_: Exception) { false }
        try {
            val name = ProfileManager.getName(ctx).ifBlank { if (isBn) "ব্যবহারকারী" else "User" }
            tvProfileName?.text = name
            val photo = ProfileManager.getPhoto(ctx)
            if (photo != null) ivProfilePic?.setImageBitmap(photo)
            else ivProfilePic?.setImageResource(R.drawable.app_logo)

            tvProfileRank?.text = if (isBn) "আমার দ্বীন • আমার ঢাল" else "My Deen • My Shield"
        } catch (_: Exception) {}
    }

    private fun makeMeterPod(
        ctx: Context,
        label: String,
        accent: Int,
        marginEndDp: Int
    ): Pair<FrameLayout, TimeMeterGaugeView> {
        val gauge = TimeMeterGaugeView(ctx).apply {
            configure(label, accent)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(74),
                Gravity.CENTER
            )
        }
        val pod = FrameLayout(ctx).apply {
            setPadding(dp(2), dp(4), dp(2), dp(4))
            background = Tilt3DHelper.makeGlassCard(
                topColor = Tilt3DHelper.blendAlpha(accent, 22),
                bottomColor = 0xEE06110D.toInt(),
                borderColor = Tilt3DHelper.blendAlpha(accent, 75),
                cornerPx = dpf(14f),
                strokePx = dp(1)
            )
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (marginEndDp > 0) marginEnd = dp(marginEndDp)
            }
            addView(gauge)
        }
        return pod to gauge
    }

    private fun animateCountUp(target: Int) {
        val tv = tvDays ?: return
        countUpAnim?.cancel()
        if (target <= 0) {
            tv.text = "0"
            return
        }
        val ctx = context
        if (ctx != null && !isAnimationsEnabled(ctx)) {
            tv.text = target.toString()
            return
        }
        val start = tv.text.toString().toIntOrNull() ?: 0
        if (start == target) {
            tv.text = target.toString()
            return
        }
        // Keep countUpAnim separate from `animators` so stopContinuousAnimations() never freezes it at 0!
        countUpAnim = ValueAnimator.ofInt(start, target).apply {
            duration = (420 + target * 30L).coerceAtMost(950L)
            interpolator = DecelerateInterpolator(1.5f)
            addUpdateListener { tv.text = (it.animatedValue as Int).toString() }
            start()
        }
    }

    private fun updateTime() {
        try {
            val ctx = context ?: return
            if (!StreakManager.isActive(ctx)) {
                meterDays?.update("00", 0f)
                meterHours?.update("00", 0f)
                meterMins?.update("00", 0f)
                meterSecs?.update("00", 0f)
                orb3D?.setTimeMeters(0f, 0f, 0f, 0f)
                return
            }
            val start = StreakManager.getStartTime(ctx)
            if (start <= 0L) return
            val diff = (System.currentTimeMillis() - start).coerceAtLeast(0L)
            val d = (diff / 86400000L).toInt()
            val h = ((diff / 3600000L) % 24).toInt()
            val m = ((diff / 60000L) % 60).toInt()
            val s = ((diff / 1000L) % 60).toInt()

            val next = MilestonesManager.ALL.firstOrNull { d < it.days }
            val exactDays = diff.toFloat() / 86400000f
            val daysFrac = if (next != null) (exactDays / next.days.coerceAtLeast(1)).coerceIn(0f, 1f) else 1f
            val hoursFrac = ((h + m / 60f) / 24f).coerceIn(0f, 1f)
            val minsFrac = ((m + s / 60f) / 60f).coerceIn(0f, 1f)
            val secsFrac = (s / 60f).coerceIn(0f, 1f)

            meterDays?.update("%02d".format(d), daysFrac)
            meterHours?.update("%02d".format(h), hoursFrac)
            meterMins?.update("%02d".format(m), minsFrac)
            meterSecs?.update("%02d".format(s), secsFrac)
            orb3D?.setTimeMeters(daysFrac, hoursFrac, minsFrac, secsFrac)
        } catch (_: Exception) {}
    }

    private fun startContinuousAnimations() {
        stopContinuousAnimations()
        orb3D?.startAnimation()

        tvDays?.let { t ->
            t.setTextColor(0xFFFFFFFF.toInt())
            ObjectAnimator.ofPropertyValuesHolder(
                t,
                PropertyValuesHolder.ofFloat("scaleX", 1f, 1.035f),
                PropertyValuesHolder.ofFloat("scaleY", 1f, 1.035f)
            ).apply {
                duration = 2200L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                interpolator = AccelerateDecelerateInterpolator()
                start()
                animators.add(this)
            }
        }

        dotMode?.let { d ->
            ObjectAnimator.ofFloat(d, "alpha", 0.35f, 1f).apply {
                duration = 1100L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                start()
                animators.add(this)
            }
        }
    }

    private fun stopContinuousAnimations() {
        animators.forEach { try { it.cancel() } catch (_: Exception) {} }
        animators.clear()
        ivShieldFloat?.translationY = 0f
        tvDays?.scaleX = 1f
        tvDays?.scaleY = 1f
        tvDays?.setTextColor(0xFFFFFFFF.toInt())
        dotMode?.alpha = 1f
    }

    private fun refreshPermissions() {
        val ctx = context ?: return
        applyTileState(tileAcc, isAccessibilityOn())
        applyTileState(tileUsage, hasUsageAccess())
        applyTileState(tileScanner, BlockerAccessibilityService.isRunning)

        if (ModeManager.getMode(ctx) == ModeManager.MODE_EASY) {
            tileAdmin?.apply {
                status.text = "N/A"
                status.setTextColor(0xFF7B9488.toInt())
                (dot.background as? GradientDrawable)?.setColor(0xFF5C6F66.toInt())
                card.background = Tilt3DHelper.makeGlassCard(
                    topColor = 0xEE0F1F18.toInt(),
                    bottomColor = 0xEE08130E.toInt(),
                    borderColor = 0x22FFFFFF,
                    cornerPx = dpf(14f),
                    strokePx = dp(1)
                )
            }
        } else {
            applyTileState(tileAdmin, isAdminActive())
        }

        try {
            if (!DnsFilterHelper.isEnabled(ctx)) {
                AppLog.d("HOME", "DNS is OFF")
            }
        } catch (_: Exception) {}
    }

    private fun applyTileState(tile: StatusTile?, on: Boolean) {
        tile ?: return
        val col = if (on) 0xFF00E676.toInt() else 0xFFFF5252.toInt()
        tile.status.text = if (on) "ON" else "OFF"
        tile.status.setTextColor(col)
        (tile.dot.background as? GradientDrawable)?.setColor(col)
        tile.card.background = Tilt3DHelper.makeGlassCard(
            topColor = if (on) 0xEE0F291E.toInt() else 0xEE261215.toInt(),
            bottomColor = 0xEE08130E.toInt(),
            borderColor = if (on) 0x6600E676 else 0x66FF1744,
            cornerPx = dpf(14f),
            strokePx = dp(1)
        )
    }

    private fun isAdminActive(): Boolean = try {
        val dpm = requireContext().getSystemService(DevicePolicyManager::class.java)
        dpm.isAdminActive(ComponentName(requireContext(), MyDeviceAdminReceiver::class.java))
    } catch (_: Exception) { false }

    private fun isAccessibilityOn(): Boolean {
        if (BlockerAccessibilityService.isRunning) return true
        return try {
            val enabled = Settings.Secure.getInt(
                requireContext().contentResolver, "accessibility_enabled", 0
            )
            if (enabled != 1) return false
            val list = Settings.Secure.getString(
                requireContext().contentResolver, "enabled_accessibility_services"
            ) ?: return false
            list.contains(requireContext().packageName)
        } catch (_: Exception) { false }
    }

    private fun hasUsageAccess(): Boolean = try {
        val appOps = requireContext().getSystemService(AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                requireContext().packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                requireContext().packageName
            )
        }
        mode == AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) { false }

    private fun onStartClicked() {
        try {
            val ctx = context ?: return
            StreakManager.startStreak(ctx)
            render()
            orb3D?.triggerPulseBurst(32)
            SoundHelper.playCelebrationSound(ctx)
        } catch (_: Exception) {}
    }

    private fun onResetClicked() {
        try {
            val ctx = context ?: return
            val isBn = try { LanguageManager.isBangla(ctx) } catch (_: Exception) { false }
            AlertDialog.Builder(ctx)
                .setTitle(if (isBn) "স্ট্রিক রিসেট করবেন?" else "Reset your streak?")
                .setMessage(
                    if (isBn) "পড়ে যাওয়া মানেই ব্যর্থতা নয়, উঠে দাঁড়ানোই আসল শক্তি।\n\nআবার নতুন করে শুরু করুন।"
                    else "Falling down is not failure. Staying down is.\n\nStart again. You are stronger now."
                )
                .setPositiveButton(if (isBn) "রিসেট" else "Reset") { _, _ ->
                    StreakManager.resetStreak(ctx)
                    render()
                }
                .setNegativeButton(if (isBn) "চালিয়ে যান" else "Keep Going", null)
                .show()
        } catch (_: Exception) {}
    }

    private fun loadPrayerTimes() {
        try {
            val ctx = context ?: return
            val times = PrayerTimeManager.getTimes(ctx)
            tvPrayerNext?.text = "Next: ${times.nextName} at ${times.nextTime}"
            tvPrayerCity?.text = times.cityName
        } catch (_: Exception) {}
    }
}
