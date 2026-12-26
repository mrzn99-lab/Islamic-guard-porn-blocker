/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class GoalsFragment : Fragment() {

    private var rootScroll: ScrollView? = null
    private var listContainer: LinearLayout? = null
    private var tvActiveCount: TextView? = null
    private var tvDoneCount: TextView? = null
    private var tvStreakHint: TextView? = null
    private var headerCard: View? = null
    private var summaryCard: View? = null
    private var dp = 1f

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        dp = resources.displayMetrics.density
        val isBn = LanguageManager.isBangla(ctx)

        val scroll = ScrollView(ctx).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            setBackgroundColor(0xFF050A08.toInt())
        }
        rootScroll = scroll

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(16), dp(18), dp(16), dp(104))
        }

        // Top 3D Title Header
        val hdr = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(0), dp(2), dp(14))
        }
        val titleCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(ctx).apply {
            text = if (isBn) "আমার লক্ষ্যসমূহ" else "MY GOALS"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFFFFFFFF.toInt())
            letterSpacing = 0.06f
        })
        titleCol.addView(TextView(ctx).apply {
            text = if (isBn) "প্রতিটি দিনের প্রতিশ্রুতি ধরে রাখুন" else "Track milestones & stay consistent"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(0xFF9EB5AA.toInt())
            setPadding(0, dp(2), 0, 0)
        })
        hdr.addView(titleCol)

        val btnAdd = TextView(ctx).apply {
            text = if (isBn) "+ নতুন" else "+ New Goal"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFF04140D.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = Tilt3DHelper.make3DButton(
                topColor = 0xFF39F59B.toInt(),
                bottomColor = 0xFF00C853.toInt(),
                borderColor = 0x88B9F6CA.toInt(),
                cornerPx = dp(14).toFloat(),
                strokePx = dp(1)
            )
            elevation = dp(6).toFloat()
            setOnClickListener { showAddDialog() }
        }
        Tilt3DHelper.attachInteractiveTilt(btnAdd, maxTiltDeg = 6f, pressScale = 0.94f, liftDp = 4f)
        hdr.addView(btnAdd)
        headerCard = hdr
        root.addView(hdr)

        // 3D Summary Card (Active / Completed / Current Streak)
        val sum = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(16), dp(10), dp(16))
            background = Tilt3DHelper.makeGlassCard(
                topColor = 0xEE102A1F.toInt(),
                bottomColor = 0xEE07130E.toInt(),
                borderColor = 0x5500E676,
                cornerPx = dp(20).toFloat(),
                strokePx = dp(1)
            )
            elevation = dp(8).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(16) }
        }

        val activePair = buildStatCell(ctx, "0", if (isBn) "চলমান" else "ACTIVE", 0xFF00E676.toInt())
        tvActiveCount = activePair.second
        val donePair = buildStatCell(ctx, "0", if (isBn) "সম্পন্ন" else "COMPLETED", 0xFFFFD54F.toInt())
        tvDoneCount = donePair.second
        val streakPair = buildStatCell(ctx, "0 d", if (isBn) "স্ট্রিক" else "STREAK", 0xFF40C4FF.toInt())
        tvStreakHint = streakPair.second

        sum.addView(activePair.first)
        sum.addView(makeDivider(ctx))
        sum.addView(donePair.first)
        sum.addView(makeDivider(ctx))
        sum.addView(streakPair.first)

        Tilt3DHelper.attachInteractiveTilt(sum, maxTiltDeg = 4.5f, pressScale = 0.98f, liftDp = 4f)
        summaryCard = sum
        root.addView(sum)

        // Goals list holder
        val list = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        listContainer = list
        root.addView(list)

        scroll.addView(root)
        applyThemeToRoot(scroll)
        return scroll
    }

    override fun onResume() {
        super.onResume()
        rootScroll?.let { applyThemeToRoot(it) }
        render(animateEntrance = true)
    }

    private fun render(animateEntrance: Boolean = false) {
        val ctx = context ?: return
        val isBn = LanguageManager.isBangla(ctx)
        val c = listContainer ?: return
        c.removeAllViews()

        val goals = try { GoalsManager.getAll(ctx) } catch (_: Exception) { emptyList() }
        val completedCount = goals.count { it.completed || it.isCompleted() }
        val activeCount = goals.size - completedCount
        val streak = try { StreakManager.getCurrentStreak(ctx) } catch (_: Exception) { 0 }

        tvActiveCount?.text = "$activeCount"
        tvDoneCount?.text = "$completedCount"
        tvStreakHint?.text = "$streak d"

        val animatedViews = ArrayList<View>()
        headerCard?.let { animatedViews.add(it) }
        summaryCard?.let { animatedViews.add(it) }

        if (goals.isEmpty()) {
            val emptyCard = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(24), dp(36), dp(24), dp(36))
                background = Tilt3DHelper.makeGlassCard(
                    topColor = 0xDD0E2219.toInt(),
                    bottomColor = 0xDD07110D.toInt(),
                    borderColor = 0x3300E676,
                    cornerPx = dp(20).toFloat(),
                    strokePx = dp(1)
                )
                elevation = dp(4).toFloat()
            }
            emptyCard.addView(
                M3IconHelper.iconBadge(ctx, R.drawable.ic_m3_target, 0xFF00E676.toInt(), boxDp = 64, iconDp = 34, cornerDp = 20)
            )
            emptyCard.addView(TextView(ctx).apply {
                text = if (isBn) "এখনো কোনো লক্ষ্য সেট করা হয়নি" else "No Goals Yet"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                setTypeface(null, Typeface.BOLD)
                setTextColor(0xFFFFFFFF.toInt())
                gravity = Gravity.CENTER
                setPadding(0, dp(10), 0, dp(4))
            })
            emptyCard.addView(TextView(ctx).apply {
                text = if (isBn)
                    "৭, ৩০ বা ৯০ দিনের লক্ষ্য তৈরি করে নিজেকে এগিয়ে রাখুন।"
                else
                    "Set a 7, 30, or 90-day target to keep your streak focused."
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(0xFF9EB5AA.toInt())
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, dp(18))
            })
            val cta = TextView(ctx).apply {
                text = if (isBn) "প্রথম লক্ষ্য তৈরি করুন" else "Create First Goal"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setTypeface(null, Typeface.BOLD)
                setTextColor(0xFF04140D.toInt())
                setPadding(dp(22), dp(11), dp(22), dp(11))
                background = Tilt3DHelper.make3DButton(
                    0xFF39F59B.toInt(), 0xFF00C853.toInt(),
                    0x88B9F6CA.toInt(), dp(14).toFloat(), dp(1)
                )
                setOnClickListener { showAddDialog() }
            }
            Tilt3DHelper.attachInteractiveTilt(cta, maxTiltDeg = 6f)
            emptyCard.addView(cta)
            c.addView(emptyCard)
            animatedViews.add(emptyCard)
            if (animateEntrance) Tilt3DHelper.animate3DEntrance(animatedViews)
            return
        }

        val fmt = SimpleDateFormat("MMM dd, yyyy", Locale.US)
        val sorted = goals.sortedBy { it.completed || it.isCompleted() }

        sorted.forEach { g ->
            val isDone = g.completed || g.isCompleted()
            val elapsed = g.progressDays().coerceIn(0, g.targetDays.coerceAtLeast(1))
            val pct = if (isDone) 100 else (g.progressPct() * 100f).toInt().coerceIn(0, 100)
            val remaining = (g.targetDays - elapsed).coerceAtLeast(0)
            val accent = if (isDone) 0xFFFFD54F.toInt() else (if (g.color != 0) g.color else 0xFF00E676.toInt())

            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(15), dp(16), dp(15))
                background = Tilt3DHelper.makeGlassCard(
                    topColor = if (isDone) 0xEE231F10.toInt() else 0xEE10271D.toInt(),
                    bottomColor = if (isDone) 0xEE120F07.toInt() else 0xEE07120D.toInt(),
                    borderColor = Tilt3DHelper.blendAlpha(accent, if (isDone) 140 else 88),
                    cornerPx = dp(18).toFloat(),
                    strokePx = dp(1)
                )
                elevation = dp(6).toFloat()
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
            }

            // Top row: Name + Progress badge + Delete icon
            val topRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val iconBox = M3IconHelper.iconBadge(
                ctx,
                if (isDone) R.drawable.ic_m3_trophy else R.drawable.ic_m3_target,
                accent,
                boxDp = 40,
                iconDp = 22,
                cornerDp = 12
            ).apply {
                (layoutParams as LinearLayout.LayoutParams).rightMargin = dp(12)
            }
            topRow.addView(iconBox)

            val nameCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            nameCol.addView(TextView(ctx).apply {
                text = g.name
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                setTypeface(null, Typeface.BOLD)
                setTextColor(0xFFFFFFFF.toInt())
                maxLines = 2
            })
            nameCol.addView(TextView(ctx).apply {
                text = if (isDone) {
                    if (isBn) "অর্জিত • ${g.targetDays} দিনের লক্ষ্য সম্পন্ন" else "Completed • ${g.targetDays}-day target reached"
                } else {
                    val leftLabel = if (isBn) "$remaining দিন বাকি" else if (remaining == 1) "1 day left" else "$remaining days left"
                    "$elapsed/${g.targetDays} • $leftLabel"
                }
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(if (isDone) 0xFFFFD54F.toInt() else 0xFF9EB5AA.toInt())
                setPadding(0, dp(2), 0, 0)
            })
            topRow.addView(nameCol)

            val pctBadge = TextView(ctx).apply {
                text = "$pct%"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTypeface(null, Typeface.BOLD)
                setTextColor(accent)
                setPadding(dp(10), dp(4), dp(10), dp(4))
                background = GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    setColor(Tilt3DHelper.blendAlpha(accent, 28))
                    setStroke(dp(1), Tilt3DHelper.blendAlpha(accent, 75))
                }
            }
            topRow.addView(pctBadge)
            card.addView(topRow)

            // Custom Glowing Progress Bar
            val track = View(ctx)
            val barFrame = android.widget.FrameLayout(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(8)
                ).apply { topMargin = dp(14) }
                background = GradientDrawable().apply {
                    cornerRadius = dp(4).toFloat()
                    setColor(0xFF172820.toInt())
                }
                clipToOutline = true
            }
            val fillRatio = (pct / 100f).coerceIn(0.02f, 1f)
            val fill = LinearLayout(ctx).apply {
                layoutParams = android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                weightSum = 100f
            }
            val fillBar = View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, pct.coerceAtLeast(if (pct > 0) 3 else 0).toFloat())
                background = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(
                        Tilt3DHelper.blendAlpha(accent, 190),
                        accent
                    )
                ).apply { cornerRadius = dp(4).toFloat() }
            }
            val spacer = View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, (100 - pct.coerceAtLeast(if (pct > 0) 3 else 0)).toFloat())
            }
            fill.addView(fillBar)
            fill.addView(spacer)
            barFrame.addView(fill)
            // Keep unused ref avoided cleanly
            if (fillRatio < 0f) barFrame.addView(track)
            card.addView(barFrame)

            // Footer meta row + Delete action
            val footRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(11), 0, 0)
            }
            footRow.addView(TextView(ctx).apply {
                text = (if (isBn) "শুরু: " else "Started: ") + fmt.format(Date(g.startTime))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTextColor(0xFF7B9488.toInt())
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            val btnDel = TextView(ctx).apply {
                text = if (isBn) "মুছুন" else "Delete"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTypeface(null, Typeface.BOLD)
                setTextColor(0xFFFF8A80.toInt())
                setPadding(dp(12), dp(5), dp(12), dp(5))
                background = GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    setColor(0x28FF5252)
                    setStroke(dp(1), 0x44FF5252)
                }
                setOnClickListener { confirmDelete(g) }
            }
            footRow.addView(btnDel)
            card.addView(footRow)

            card.setOnLongClickListener {
                confirmDelete(g)
                true
            }
            Tilt3DHelper.attachInteractiveTilt(card, maxTiltDeg = 5f, pressScale = 0.985f, liftDp = 4f)
            c.addView(card)
            animatedViews.add(card)
        }

        if (animateEntrance) {
            Tilt3DHelper.animate3DEntrance(animatedViews, baseDelayMs = 20L, stepMs = 45L)
        }
    }

    private fun buildStatCell(ctx: Context, value: String, label: String, color: Int): Pair<LinearLayout, TextView> {
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tvVal = TextView(ctx).apply {
            text = value
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(color)
            gravity = Gravity.CENTER
        }
        val tvLab = TextView(ctx).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFF8CA59A.toInt())
            letterSpacing = 0.08f
            gravity = Gravity.CENTER
            setPadding(0, dp(3), 0, 0)
        }
        col.addView(tvVal)
        col.addView(tvLab)
        return col to tvVal
    }

    private fun makeDivider(ctx: Context): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(dp(1), dp(34))
        setBackgroundColor(0x2800E676)
    }

    private fun showAddDialog() {
        val ctx = context ?: return
        val isBn = LanguageManager.isBangla(ctx)
        try {
            val container = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(18), dp(20), dp(10))
                background = Tilt3DHelper.makeGlassCard(
                    topColor = 0xFF0E2219.toInt(),
                    bottomColor = 0xFF07110D.toInt(),
                    borderColor = 0x6600E676,
                    cornerPx = dp(18).toFloat(),
                    strokePx = dp(1)
                )
            }

            container.addView(TextView(ctx).apply {
                text = if (isBn) "নতুন লক্ষ্য তৈরি করুন" else "Create New Goal"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17.5f)
                setTypeface(null, Typeface.BOLD)
                setTextColor(0xFFFFFFFF.toInt())
                setPadding(0, 0, 0, dp(12))
            })

            val inputBg = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(0xFF102019.toInt())
                setStroke(dp(1), 0x4400E676)
            }
            val etName = EditText(ctx).apply {
                hint = if (isBn) "লক্ষ্যের নাম (যেমন: ৩০ দিন পরিচ্ছন্ন থাকা)" else "Goal name (e.g. 30-Day Clean Streak)"
                setTextColor(0xFFFFFFFF.toInt())
                setHintTextColor(0xFF6B8579.toInt())
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = inputBg
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
            }
            val etDays = EditText(ctx).apply {
                hint = if (isBn) "কত দিন? (যেমন: 30)" else "Target days (e.g. 30)"
                inputType = InputType.TYPE_CLASS_NUMBER
                setTextColor(0xFF00E676.toInt())
                setHintTextColor(0xFF6B8579.toInt())
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(0xFF102019.toInt())
                    setStroke(dp(1), 0x4400E676)
                }
            }
            container.addView(etName)
            container.addView(etDays)

            // Quick-pick target presets
            container.addView(TextView(ctx).apply {
                text = if (isBn) "দ্রুত নির্বাচন:" else "Quick Select:"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTextColor(0xFF8CA59A.toInt())
                setPadding(0, dp(12), 0, dp(6))
            })
            val presetRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            val presets = listOf(7, 14, 30, 90, 365)
            presets.forEach { d ->
                val chip = TextView(ctx).apply {
                    text = "${d}d"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(0xFF00E676.toInt())
                    gravity = Gravity.CENTER
                    setPadding(0, dp(8), 0, dp(8))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(10).toFloat()
                        setColor(0x2200E676)
                        setStroke(dp(1), 0x5500E676)
                    }
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        setMargins(dp(3), 0, dp(3), 0)
                    }
                    setOnClickListener { etDays.setText(d.toString()) }
                }
                presetRow.addView(chip)
            }
            container.addView(presetRow)

            val dialog = AlertDialog.Builder(ctx)
                .setView(container)
                .setPositiveButton(if (isBn) "তৈরি করুন" else "Create") { _, _ ->
                    val name = etName.text.toString().trim()
                    val days = etDays.text.toString().toIntOrNull() ?: 0
                    if (name.isEmpty() || days <= 0) {
                        Toast.makeText(
                            ctx,
                            if (isBn) "নাম এবং দিন সঠিকভাবে লিখুন" else "Enter valid name and days",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        val palette = intArrayOf(
                            0xFF00E676.toInt(),
                            0xFF40C4FF.toInt(),
                            0xFFFFD54F.toInt(),
                            0xFFB388FF.toInt()
                        )
                        val color = palette[GoalsManager.getAll(ctx).size % palette.size]
                        GoalsManager.add(ctx, name, days, color)
                        render(animateEntrance = false)
                    }
                }
                .setNegativeButton(if (isBn) "বাতিল" else "Cancel", null)
                .create()
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            dialog.show()
        } catch (_: Exception) {}
    }

    private fun confirmDelete(g: Goal) {
        val ctx = context ?: return
        val isBn = LanguageManager.isBangla(ctx)
        try {
            AlertDialog.Builder(ctx)
                .setTitle(if (isBn) "লক্ষ্য মুছে ফেলবেন?" else "Delete goal?")
                .setMessage(if (isBn) "\"${g.name}\" মুছে ফেলা হবে।" else "\"${g.name}\" will be removed.")
                .setPositiveButton(if (isBn) "মুছুন" else "Delete") { _, _ ->
                    GoalsManager.delete(ctx, g.id)
                    render(animateEntrance = false)
                }
                .setNegativeButton(if (isBn) "বাতিল" else "Cancel", null)
                .show()
        } catch (_: Exception) {}
    }

    private fun applyThemeToRoot(root: View) {
        val ctx = context ?: return
        try {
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
            val img = ContextCompat.getDrawable(ctx, res)
            if (img == null) {
                root.setBackgroundColor(0xFF050A08.toInt())
                return
            }
            val overlay = ColorDrawable(0xAA000000.toInt())
            root.background = LayerDrawable(arrayOf(img, overlay))
        } catch (_: Exception) {
            root.setBackgroundColor(0xFF050A08.toInt())
        }
    }

    private fun dp(v: Int): Int = (v * dp).toInt()
}
