/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class ProgressFragment : Fragment() {

    private var rootScroll: ScrollView? = null
    private var contentLayout: LinearLayout? = null
    private var tvCurrent: TextView? = null
    private var tvBest: TextView? = null
    private var tvTotalClean: TextView? = null
    private var tvBlocksToday: TextView? = null
    private var tvBlocksTotal: TextView? = null
    private var tvResetToday: TextView? = null
    private var tvResetWeek: TextView? = null
    private var tvResetMonth: TextView? = null
    private var tvResetTotal: TextView? = null
    private var breakdownBox: LinearLayout? = null
    private var weekBlockBars: LinearLayout? = null
    private var weekCleanStrip: LinearLayout? = null
    private var monthGrid: GridLayout? = null
    private var recentResetList: LinearLayout? = null
    private val animatedSections = ArrayList<View>()
    private var dp = 1f

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        dp = resources.displayMetrics.density
        val isBn = LanguageManager.isBangla(ctx)
        animatedSections.clear()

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
        contentLayout = root

        // Header
        val hdr = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), 0, dp(2), dp(14))
        }
        hdr.addView(TextView(ctx).apply {
            text = if (isBn) "অগ্রগতি ও বিশ্লেষণ" else "PROGRESS & ANALYTICS"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFFFFFFFF.toInt())
            letterSpacing = 0.05f
        })
        hdr.addView(TextView(ctx).apply {
            text = if (isBn) "আপনার স্ট্রিক, ব্লক রিপোর্ট ও ৩০ দিনের ইতিহাস" else "Streaks, blocked attempts & 30-day history"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(0xFF9EB5AA.toInt())
            setPadding(0, dp(2), 0, 0)
        })
        root.addView(hdr)
        animatedSections.add(hdr)

        // 1. 3D Streak Summary Card
        val streakCard = makeSectionCard(ctx, 0xEE102A1F.toInt(), 0xEE07130E.toInt(), 0x5500E676)
        val streakRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val curPair = makeBigStat(ctx, "0", if (isBn) "বর্তমান দিন" else "CURRENT", 0xFF00E676.toInt())
        tvCurrent = curPair.second
        val bestPair = makeBigStat(ctx, "0", if (isBn) "সেরা স্ট্রিক" else "BEST", 0xFFFFD54F.toInt())
        tvBest = bestPair.second
        val cleanPair = makeBigStat(ctx, "0", if (isBn) "মোট পরিচ্ছন্ন" else "TOTAL CLEAN", 0xFF40C4FF.toInt())
        tvTotalClean = cleanPair.second

        streakRow.addView(curPair.first)
        streakRow.addView(makeVertDivider(ctx))
        streakRow.addView(bestPair.first)
        streakRow.addView(makeVertDivider(ctx))
        streakRow.addView(cleanPair.first)
        streakCard.addView(streakRow)
        Tilt3DHelper.attachInteractiveTilt(streakCard, maxTiltDeg = 4.5f, pressScale = 0.985f)
        root.addView(streakCard)
        animatedSections.add(streakCard)

        // 2. Temptations Blocked Card (real StatsTracker + LogStore data)
        val blockCard = makeSectionCard(ctx, 0xEE0F2329.toInt(), 0xEE071014.toInt(), 0x5540C4FF)
        val blockHdr = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(12))
        }
        blockHdr.addView(TextView(ctx).apply {
            text = if (isBn) "ব্লক করা প্রলোভন" else "TEMPTATIONS BLOCKED"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFF40C4FF.toInt())
            letterSpacing = 0.06f
            gravity = Gravity.CENTER_VERTICAL
            M3IconHelper.setLeadingIcon(this, R.drawable.ic_m3_shield, 0xFF40C4FF.toInt(), 16, 6)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        val btnLogs = TextView(ctx).apply {
            text = if (isBn) "লগ দেখুন →" else "View Logs →"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFF00E676.toInt())
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(0x2200E676)
                setStroke(dp(1), 0x4400E676)
            }
            setOnClickListener {
                try { startActivity(Intent(ctx, LogsActivity::class.java)) } catch (_: Exception) {}
            }
        }
        blockHdr.addView(btnLogs)
        blockCard.addView(blockHdr)

        val blockNums = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(14))
        }
        val bTodayPair = makeBigStat(ctx, "0", if (isBn) "আজ ব্লক" else "TODAY", 0xFF40C4FF.toInt())
        tvBlocksToday = bTodayPair.second
        val bTotalPair = makeBigStat(ctx, "0", if (isBn) "সর্বমোট ব্লক" else "ALL TIME", 0xFF00E676.toInt())
        tvBlocksTotal = bTotalPair.second
        blockNums.addView(bTodayPair.first)
        blockNums.addView(makeVertDivider(ctx))
        blockNums.addView(bTotalPair.first)
        blockCard.addView(blockNums)

        // Category breakdown container
        val bdBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        breakdownBox = bdBox
        blockCard.addView(bdBox)

        // 7-day blocks mini bar strip
        blockCard.addView(TextView(ctx).apply {
            text = if (isBn) "গত ৭ দিনের ব্লক" else "LAST 7 DAYS BLOCKS"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFF7FA3B0.toInt())
            letterSpacing = 0.08f
            setPadding(0, dp(6), 0, dp(8))
        })
        val barStrip = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(72)
            )
        }
        weekBlockBars = barStrip
        blockCard.addView(barStrip)
        Tilt3DHelper.attachInteractiveTilt(blockCard, maxTiltDeg = 4.5f, pressScale = 0.985f)
        root.addView(blockCard)
        animatedSections.add(blockCard)

        // 3. 7-Day Clean vs Reset Strip
        val weekCard = makeSectionCard(ctx, 0xEE10241C.toInt(), 0xEE07110D.toInt(), 0x4400E676)
        weekCard.addView(TextView(ctx).apply {
            text = if (isBn) "গত ৭ দিনের স্ট্যাটাস" else "LAST 7 DAYS ACTIVITY"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFF00E676.toInt())
            letterSpacing = 0.07f
            setPadding(0, 0, 0, dp(12))
        })
        val wStrip = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        weekCleanStrip = wStrip
        weekCard.addView(wStrip)
        Tilt3DHelper.attachInteractiveTilt(weekCard, maxTiltDeg = 4.5f, pressScale = 0.985f)
        root.addView(weekCard)
        animatedSections.add(weekCard)

        // 4. 30-Day Activity Heatmap Grid
        val monthCard = makeSectionCard(ctx, 0xEE10241C.toInt(), 0xEE07110D.toInt(), 0x4400E676)
        monthCard.addView(TextView(ctx).apply {
            text = if (isBn) "৩০ দিনের ক্যালেন্ডার" else "30-DAY HEATMAP"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFF00E676.toInt())
            letterSpacing = 0.07f
            setPadding(0, 0, 0, dp(12))
        })
        val g = GridLayout(ctx).apply {
            columnCount = 6
            alignmentMode = GridLayout.ALIGN_BOUNDS
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        monthGrid = g
        monthCard.addView(g)

        // Legend row
        val legend = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, 0)
        }
        legend.addView(makeLegendDot(ctx, 0xFF1B3A2C.toInt(), if (isBn) "পরিচ্ছন্ন" else "Clean"))
        legend.addView(makeLegendDot(ctx, 0xFFFF8A80.toInt(), if (isBn) "১ রিসেট" else "1 Reset"))
        legend.addView(makeLegendDot(ctx, 0xFFFF1744.toInt(), if (isBn) "২+ রিসেট" else "2+ Resets"))
        monthCard.addView(legend)

        Tilt3DHelper.attachInteractiveTilt(monthCard, maxTiltDeg = 4f, pressScale = 0.99f)
        root.addView(monthCard)
        animatedSections.add(monthCard)

        // 5. Reset Summary & Recent Resets
        val resetCard = makeSectionCard(ctx, 0xEE221417.toInt(), 0xEE10080A.toInt(), 0x44FF5252)
        resetCard.addView(TextView(ctx).apply {
            text = if (isBn) "রিসেট সারসংক্ষেপ" else "RESET SUMMARY"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFFFF8A80.toInt())
            letterSpacing = 0.07f
            setPadding(0, 0, 0, dp(12))
        })
        val resetRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(12))
        }
        val rT = makeMiniStat(ctx, "0", if (isBn) "আজ" else "TODAY")
        tvResetToday = rT.second
        val rW = makeMiniStat(ctx, "0", if (isBn) "সপ্তাহ" else "WEEK")
        tvResetWeek = rW.second
        val rM = makeMiniStat(ctx, "0", if (isBn) "মাস" else "MONTH")
        tvResetMonth = rM.second
        val rAll = makeMiniStat(ctx, "0", if (isBn) "মোট" else "TOTAL")
        tvResetTotal = rAll.second

        resetRow.addView(rT.first)
        resetRow.addView(rW.first)
        resetRow.addView(rM.first)
        resetRow.addView(rAll.first)
        resetCard.addView(resetRow)

        resetCard.addView(View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
            setBackgroundColor(0x28FF8A80)
        })

        val rrList = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, 0)
        }
        recentResetList = rrList
        resetCard.addView(rrList)
        Tilt3DHelper.attachInteractiveTilt(resetCard, maxTiltDeg = 4.5f, pressScale = 0.985f)
        root.addView(resetCard)
        animatedSections.add(resetCard)

        scroll.addView(root)
        applyThemeToRoot(scroll)
        return scroll
    }

    override fun onResume() {
        super.onResume()
        rootScroll?.let { applyThemeToRoot(it) }
        refreshAll()
        Tilt3DHelper.animate3DEntrance(animatedSections, baseDelayMs = 20L, stepMs = 45L)
    }

    private fun refreshAll() {
        val ctx = context ?: return
        val isBn = LanguageManager.isBangla(ctx)

        val current = try { StreakManager.getCurrentStreak(ctx) } catch (_: Exception) { 0 }
        val best = try { StreakManager.getBestStreak(ctx) } catch (_: Exception) { 0 }
        val totalClean = try { StreakManager.getTotalClean(ctx) } catch (_: Exception) { 0 }

        tvCurrent?.text = if (isBn) "$current দিন" else "$current d"
        tvBest?.text = if (isBn) "$best দিন" else "$best d"
        tvTotalClean?.text = if (isBn) "$totalClean দিন" else "$totalClean d"

        val bToday = try { StatsTracker.getToday(ctx) } catch (_: Exception) { 0 }
        val bTotal = try { StatsTracker.getTotal(ctx) } catch (_: Exception) { 0 }
        tvBlocksToday?.text = "$bToday"
        tvBlocksTotal?.text = "$bTotal"

        tvResetToday?.text = try { "${StreakManager.getResetCountToday(ctx)}" } catch (_: Exception) { "0" }
        tvResetWeek?.text = try { "${StreakManager.getResetCountWeek(ctx)}" } catch (_: Exception) { "0" }
        tvResetMonth?.text = try { "${StreakManager.getResetCountMonth(ctx)}" } catch (_: Exception) { "0" }
        tvResetTotal?.text = try { "${StreakManager.getResetCountTotal(ctx)}" } catch (_: Exception) { "0" }

        renderBlockBreakdown(ctx, isBn)
        renderWeekBlockBars(ctx)
        renderWeekCleanStrip(ctx)
        renderMonthHeatmap(ctx)
        renderRecentResets(ctx, isBn)
    }

    private fun renderBlockBreakdown(ctx: Context, isBn: Boolean) {
        val box = breakdownBox ?: return
        box.removeAllViews()
        val data = try { StatsTracker.getMergedTodayBreakdown(ctx) } catch (_: Exception) { emptyMap() }
        if (data.isEmpty()) {
            box.addView(TextView(ctx).apply {
                text = if (isBn) "আজ এখনো কোনো প্রলোভন ব্লক হয়নি।" else "No blocked events recorded today."
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(0xFF7FA3B0.toInt())
                setPadding(0, dp(2), 0, dp(4))
            })
            return
        }
        val maxVal = (data.values.maxOrNull() ?: 1).coerceAtLeast(1)
        data.entries.sortedByDescending { it.value }.take(5).forEach { (cat, cnt) ->
            val color = when (cat.uppercase(Locale.US)) {
                "REELS" -> 0xFFFFB74D.toInt()
                "SEARCH" -> 0xFF40C4FF.toInt()
                "GAMBLING" -> 0xFFFF5252.toInt()
                "VIDEO" -> 0xFFB388FF.toInt()
                "WEB" -> 0xFF00E5FF.toInt()
                else -> 0xFF00E676.toInt()
            }
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(4), 0, dp(4))
            }
            val labelRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            labelRow.addView(TextView(ctx).apply {
                text = cat
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTypeface(null, Typeface.BOLD)
                setTextColor(0xFFD6E6E0.toInt())
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            labelRow.addView(TextView(ctx).apply {
                text = "$cnt"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTypeface(null, Typeface.BOLD)
                setTextColor(color)
            })
            row.addView(labelRow)

            val track = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                weightSum = maxVal.toFloat()
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(6)
                ).apply { topMargin = dp(4) }
                background = GradientDrawable().apply {
                    cornerRadius = dp(3).toFloat()
                    setColor(0xFF142429.toInt())
                }
            }
            track.addView(View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, cnt.toFloat())
                background = GradientDrawable().apply {
                    cornerRadius = dp(3).toFloat()
                    setColor(color)
                }
            })
            track.addView(View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, (maxVal - cnt).toFloat())
            })
            row.addView(track)
            box.addView(row)
        }
    }

    private fun renderWeekBlockBars(ctx: Context) {
        val strip = weekBlockBars ?: return
        strip.removeAllViews()
        val series = try { StatsTracker.getLast7DaysBlocks(ctx) } catch (_: Exception) { emptyList() }
        if (series.isEmpty()) return
        val maxCnt = (series.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
        val parse = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dayFmt = SimpleDateFormat("EEE", Locale.US)

        series.forEach { (dateKey, cnt) ->
            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            }
            col.addView(TextView(ctx).apply {
                text = if (cnt > 0) "$cnt" else ""
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                setTextColor(0xFF9AC9DB.toInt())
                gravity = Gravity.CENTER
            })
            val barH = if (cnt == 0) dp(4) else (dp(42) * (cnt.toFloat() / maxCnt)).toInt().coerceAtLeast(dp(8))
            col.addView(View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(dp(18), barH).apply {
                    topMargin = dp(2)
                    bottomMargin = dp(4)
                }
                background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    if (cnt > 0) intArrayOf(0xFF40C4FF.toInt(), 0xFF0277BD.toInt())
                    else intArrayOf(0xFF1A2D33.toInt(), 0xFF122024.toInt())
                ).apply { cornerRadius = dp(5).toFloat() }
            })
            val lbl = try {
                val d = parse.parse(dateKey)
                if (d != null) dayFmt.format(d).take(2) else "?"
            } catch (_: Exception) { "?" }
            col.addView(TextView(ctx).apply {
                text = lbl
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                setTextColor(0xFF7FA3B0.toInt())
                gravity = Gravity.CENTER
            })
            strip.addView(col)
        }
    }

    private fun renderWeekCleanStrip(ctx: Context) {
        val strip = weekCleanStrip ?: return
        strip.removeAllViews()
        val counts = try { StreakManager.getDailyResetCounts(ctx) } catch (_: Exception) { emptyMap() }
        val cal = Calendar.getInstance()
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        for (i in 6 downTo 0) {
            cal.time = Date()
            cal.add(Calendar.DAY_OF_YEAR, -i)
            val dStr = dayFmt.format(cal.time)
            val cnt = counts[dStr] ?: 0
            val letter = when (cal.get(Calendar.DAY_OF_WEEK)) {
                Calendar.SUNDAY -> "S"
                Calendar.MONDAY -> "M"
                Calendar.TUESDAY -> "T"
                Calendar.WEDNESDAY -> "W"
                Calendar.THURSDAY -> "T"
                Calendar.FRIDAY -> "F"
                Calendar.SATURDAY -> "S"
                else -> "?"
            }
            val isToday = (i == 0)

            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            if (cnt > 0) {
                col.addView(TextView(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
                    text = "$cnt"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setTypeface(null, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    setTextColor(0xFFFFFFFF.toInt())
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(11).toFloat()
                        setColor(if (cnt >= 2) 0xFFFF1744.toInt() else 0xFFCC5A5A.toInt())
                        setStroke(dp(if (isToday) 2 else 1), if (isToday) 0xFF00E676.toInt() else 0x3300E676)
                    }
                })
            } else {
                col.addView(android.widget.FrameLayout(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(11).toFloat()
                        setColor(0xFF132D21.toInt())
                        setStroke(dp(if (isToday) 2 else 1), if (isToday) 0xFF00E676.toInt() else 0x3300E676)
                    }
                    addView(M3IconHelper.iconView(ctx, R.drawable.ic_m3_check_circle, 0xFF00E676.toInt(), 18).apply {
                        layoutParams = android.widget.FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER)
                    })
                })
            }
            col.addView(TextView(ctx).apply {
                text = letter
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                setTypeface(null, if (isToday) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (isToday) 0xFF00E676.toInt() else 0xFF8CA59A.toInt())
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, 0)
            })
            strip.addView(col)
        }
    }

    private fun renderMonthHeatmap(ctx: Context) {
        val g = monthGrid ?: return
        g.removeAllViews()
        val counts = try { StreakManager.getDailyResetCounts(ctx) } catch (_: Exception) { emptyMap() }
        val cal = Calendar.getInstance()
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        for (i in 29 downTo 0) {
            cal.time = Date()
            cal.add(Calendar.DAY_OF_YEAR, -i)
            val dStr = dayFmt.format(cal.time)
            val dayNum = cal.get(Calendar.DAY_OF_MONTH)
            val cnt = counts[dStr] ?: 0
            val isToday = (i == 0)

            val cell = TextView(ctx).apply {
                val lp = GridLayout.LayoutParams().apply {
                    width = 0
                    height = dp(38)
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(dp(3), dp(3), dp(3), dp(3))
                }
                layoutParams = lp
                text = if (cnt > 0) "$cnt" else "$dayNum"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (cnt > 0) 12.5f else 11f)
                setTypeface(null, if (cnt > 0 || isToday) Typeface.BOLD else Typeface.NORMAL)
                gravity = Gravity.CENTER
                setTextColor(
                    when {
                        cnt > 0 -> 0xFFFFFFFF.toInt()
                        isToday -> 0xFF00E676.toInt()
                        else -> 0xFF9EB5AA.toInt()
                    }
                )
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(9).toFloat()
                    when {
                        cnt >= 3 -> setColor(0xFFD50000.toInt())
                        cnt == 2 -> setColor(0xFFFF1744.toInt())
                        cnt == 1 -> setColor(0xFFB85252.toInt())
                        else -> setColor(0xFF142820.toInt())
                    }
                    setStroke(dp(if (isToday) 2 else 1), if (isToday) 0xFF00E676.toInt() else 0x2600E676)
                }
            }
            g.addView(cell)
        }
    }

    private fun renderRecentResets(ctx: Context, isBn: Boolean) {
        val listBox = recentResetList ?: return
        listBox.removeAllViews()
        val list = try { StreakManager.getRecentResetDays(ctx, 10) } catch (_: Exception) { emptyList() }
        if (list.isEmpty()) {
            listBox.addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(0, dp(10), 0, dp(6))
                addView(M3IconHelper.iconView(ctx, R.drawable.ic_m3_auto_awesome, 0xFF00E676.toInt(), 16).apply {
                    (layoutParams as LinearLayout.LayoutParams).rightMargin = dp(6)
                })
                addView(TextView(ctx).apply {
                    text = if (isBn) "গত ১০ দিনে কোনো রিসেট নেই — মাশাআল্লাহ!" else "No resets in the last 10 days — keep going!"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setTextColor(0xFF00E676.toInt())
                })
            })
            return
        }
        val parse = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val showFmt = SimpleDateFormat("EEE, MMM dd", Locale.US)
        val todayStr = parse.format(Date())

        list.forEach { (dateStr, cnt) ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(6), dp(8), dp(6), dp(8))
            }
            row.addView(TextView(ctx).apply {
                val parsed = try { parse.parse(dateStr) } catch (_: Exception) { null }
                text = when {
                    dateStr == todayStr -> if (isBn) "আজ" else "Today"
                    parsed != null -> showFmt.format(parsed)
                    else -> dateStr
                }
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(0xFFFFFFFF.toInt())
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(TextView(ctx).apply {
                text = if (isBn) "$cnt বার রিসেট" else if (cnt == 1) "1 reset" else "$cnt resets"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTypeface(null, Typeface.BOLD)
                setTextColor(0xFFFFFFFF.toInt())
                setPadding(dp(11), dp(4), dp(11), dp(4))
                background = GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    setColor(
                        when {
                            cnt >= 3 -> 0xFFD50000.toInt()
                            cnt == 2 -> 0xFFFF1744.toInt()
                            else -> 0xFFCC5A5A.toInt()
                        }
                    )
                }
            })
            listBox.addView(row)
        }
    }

    private fun makeSectionCard(ctx: Context, top: Int, bottom: Int, border: Int): LinearLayout {
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = Tilt3DHelper.makeGlassCard(
                topColor = top,
                bottomColor = bottom,
                borderColor = border,
                cornerPx = dp(20).toFloat(),
                strokePx = dp(1)
            )
            elevation = dp(7).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        }
    }

    private fun makeBigStat(ctx: Context, valText: String, label: String, color: Int): Pair<LinearLayout, TextView> {
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tv = TextView(ctx).apply {
            text = valText
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(color)
            gravity = Gravity.CENTER
        }
        col.addView(tv)
        col.addView(TextView(ctx).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFF8CA59A.toInt())
            letterSpacing = 0.08f
            gravity = Gravity.CENTER
            setPadding(0, dp(3), 0, 0)
        })
        return col to tv
    }

    private fun makeMiniStat(ctx: Context, valText: String, label: String): Pair<LinearLayout, TextView> {
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tv = TextView(ctx).apply {
            text = valText
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFFFF8A80.toInt())
            gravity = Gravity.CENTER
        }
        col.addView(tv)
        col.addView(TextView(ctx).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFF9E8A8D.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, 0)
        })
        return col to tv
    }

    private fun makeVertDivider(ctx: Context): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(dp(1), dp(34))
        setBackgroundColor(0x2800E676)
    }

    private fun makeLegendDot(ctx: Context, color: Int, text: String): LinearLayout {
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(8), 0)
            addView(View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply { rightMargin = dp(5) }
                background = GradientDrawable().apply {
                    cornerRadius = dp(3).toFloat()
                    setColor(color)
                }
            })
            addView(TextView(ctx).apply {
                this.text = text
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                setTextColor(0xFF8CA59A.toInt())
            })
        }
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
