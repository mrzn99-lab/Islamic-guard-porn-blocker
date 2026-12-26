/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment

/**
 * Clean 3D Milestones page (duplicate Reward Hub buttons removed since they live on Home).
 * Keeps automatic unlock Trophy Celebration dialog, earned dates, rounded-square badge frames,
 * interactive 3D tilt, and tap-to-celebrate unlocked cards.
 */
class MilestonesFragment : Fragment() {

    private var listContainer: LinearLayout? = null
    private var tvHeaderCount: TextView? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        val isBn = try { LanguageManager.isBangla(ctx) } catch (_: Exception) { false }

        val scroll = ScrollView(ctx).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            setBackgroundColor(0xFF050A08.toInt())
        }
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            setPadding(dp(16), dp(14), dp(16), dp(28))
        }

        val headerRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        }
        val titleCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(ctx).apply {
            text = if (isBn) "মাইলস্টোন" else "MILESTONES"
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFF00E676.toInt())
            letterSpacing = 0.22f
        })
        titleCol.addView(TextView(ctx).apply {
            text = if (isBn) "প্রতিটি ধাপে আপনার অর্জনের সম্মাননা" else "Your badges & trophies along the journey"
            textSize = 11.5f
            setTextColor(0xFF8FA39A.toInt())
        })
        headerRow.addView(titleCol)

        val badgeCount = TextView(ctx).apply {
            text = "0/9"
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFFFFD54F.toInt())
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dpf(14f)
                setColor(0x22FFC107)
                setStroke(dp(1), 0x66FFC107)
            }
        }
        tvHeaderCount = badgeCount
        headerRow.addView(badgeCount)
        root.addView(headerRow)

        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
        }
        listContainer = container
        root.addView(container)

        scroll.addView(root)
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            root.setPadding(dp(16), dp(12) + bars.top, dp(16), dp(26) + bars.bottom)
            insets
        }
        return scroll
    }

    override fun onResume() {
        super.onResume()
        view?.let { applyThemeToRoot(it) }
        render()
        checkNewUnlocks()
    }

    private fun checkNewUnlocks() {
        val act = activity ?: return
        try {
            val pending = RewardManager.syncAndGetPendingUnlocks(act)
            if (pending.isNotEmpty() && !act.isFinishing && !act.isDestroyed) {
                view?.postDelayed({
                    val a = activity ?: return@postDelayed
                    if (!a.isFinishing && !a.isDestroyed && isAdded) {
                        MilestoneUnlockDialog.showQueue(a, pending)
                    }
                }, 260L)
            }
        } catch (_: Exception) {}
    }

    private fun render() {
        val c = listContainer ?: return
        val ctx = context ?: return
        c.removeAllViews()

        val isBn = try { LanguageManager.isBangla(ctx) } catch (_: Exception) { false }
        val days = try { StreakManager.getCurrentStreak(ctx) } catch (_: Exception) { 0 }
        val rewards = RewardManager.getAllRewards(ctx)
        val unlockedCount = rewards.count { it.isUnlocked }
        tvHeaderCount?.text = "$unlockedCount/${rewards.size}"

        val cards = mutableListOf<View>()
        rewards.forEach { reward ->
            val m = reward.milestone
            val unlocked = reward.isUnlocked
            val accent = reward.tier.accentColor

            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(13), dp(14), dp(13))
                elevation = if (unlocked) dpf(7f) else dpf(3f)
                background = if (unlocked) {
                    Tilt3DHelper.makeGlassCard(
                        topColor = Tilt3DHelper.blendAlpha(accent, 34),
                        bottomColor = 0xEE091711.toInt(),
                        borderColor = accent,
                        cornerPx = dpf(16f),
                        strokePx = dp(1)
                    )
                } else {
                    Tilt3DHelper.makeGlassCard(
                        topColor = 0xCC0D1A14.toInt(),
                        bottomColor = 0xCC08110D.toInt(),
                        borderColor = 0x22FFFFFF,
                        cornerPx = dpf(16f),
                        strokePx = dp(1)
                    )
                }
                alpha = if (unlocked) 1f else 0.78f
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
            }

            // Clipped rounded-square badge frame (fixes ugly square-in-circle issue)
            val rad = dpf(12f)
            val badgeFrame = FrameLayout(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(dp(54), dp(54))
                background = GradientDrawable().apply {
                    cornerRadius = rad
                    setColor(0xFF040A07.toInt())
                }
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        outline.setRoundRect(0, 0, view.width, view.height, rad)
                    }
                }
                clipToOutline = true
            }
            badgeFrame.addView(ImageView(ctx).apply {
                setImageResource(RewardManager.badgeDrawableRes(ctx, m.days))
                scaleType = ImageView.ScaleType.CENTER_CROP
                alpha = if (unlocked) 1f else 0.45f
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                )
            })
            badgeFrame.addView(View(ctx).apply {
                background = GradientDrawable().apply {
                    cornerRadius = rad
                    setColor(Color.TRANSPARENT)
                    setStroke(dp(1).coerceAtLeast(1), if (unlocked) accent else 0x33FFFFFF)
                }
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                )
            })
            card.addView(badgeFrame)

            val info = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(14)
                    marginEnd = dp(8)
                }
            }
            info.addView(TextView(ctx).apply {
                text = "${m.days} ${if (isBn) "দিন" else if (m.days == 1) "DAY" else "DAYS"}  •  ${if (isBn) reward.tier.labelBn else reward.tier.labelEn}"
                textSize = 11f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(if (unlocked) accent else 0xFF7B9488.toInt())
                letterSpacing = 0.08f
            })
            info.addView(TextView(ctx).apply {
                text = reward.title(isBn)
                textSize = 15.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(if (unlocked) Color.WHITE else 0xFF9EB5AA.toInt())
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(2) }
            })
            if (unlocked) {
                val datePart = if (reward.unlockedAt > 0L) {
                    " • ${RewardManager.formatDate(reward.unlockedAt, isBn)}"
                } else ""
                info.addView(TextView(ctx).apply {
                    text = if (isBn) "অর্জিত$datePart" else "Unlocked$datePart"
                    textSize = 11f
                    setTextColor(0xFF00E676.toInt())
                    gravity = Gravity.CENTER_VERTICAL
                    M3IconHelper.setLeadingIcon(this, R.drawable.ic_m3_check_circle, 0xFF00E676.toInt(), 14, 4)
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(3) }
                })
                card.setOnClickListener {
                    val act = activity ?: return@setOnClickListener
                    MilestoneUnlockDialog.showReplay(act, reward)
                }
                Tilt3DHelper.attachInteractiveTilt(card, maxTiltDeg = 6f, pressScale = 0.97f)
            } else {
                val rem = (m.days - days).coerceAtLeast(1)
                info.addView(TextView(ctx).apply {
                    text = if (isBn) "আর $rem দিন বাকি" else "$rem ${if (rem == 1) "day" else "days"} to go"
                    textSize = 11f
                    setTextColor(0xFF5C6F66.toInt())
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(3) }
                })
            }
            card.addView(info)

            if (unlocked) {
                card.addView(TextView(ctx).apply {
                    text = "↺"
                    textSize = 16f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    setTextColor(0xFFFFD54F.toInt())
                })
            } else {
                card.addView(ImageView(ctx).apply {
                    setImageResource(R.drawable.ic_lock)
                    alpha = 0.6f
                    layoutParams = LinearLayout.LayoutParams(dp(18), dp(18))
                })
            }

            c.addView(card)
            cards.add(card)
        }

        c.post {
            if (isAdded) Tilt3DHelper.animate3DEntrance(cards, baseDelayMs = 20L, stepMs = 40L)
        }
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
            root.background = android.graphics.drawable.LayerDrawable(
                arrayOf(img, android.graphics.drawable.ColorDrawable(0xB3030806.toInt()))
            )
        } catch (_: Exception) {
            root.setBackgroundColor(0xFF050A08.toInt())
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun dpf(v: Float): Float = v * resources.displayMetrics.density
}
