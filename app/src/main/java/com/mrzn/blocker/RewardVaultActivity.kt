/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

/**
 * Reward Vault — displays all unlocked milestone trophies, earned dates,
 * completion progress, spotlight trophy replay, and direct Certificate links.
 */
class RewardVaultActivity : AppCompatActivity() {

    private var contentContainer: LinearLayout? = null
    private var spotlightTrophy: TrophyCelebrationView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = buildRootLayout()
        setContentView(root)
        applyThemeBackground(root)
    }

    override fun onResume() {
        super.onResume()
        renderVault()
    }

    override fun onDestroy() {
        spotlightTrophy?.stopAnimation()
        super.onDestroy()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun buildRootLayout(): LinearLayout {
        val isBn = try { LanguageManager.isBangla(this) } catch (_: Exception) { false }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF050A08.toInt())
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Top Bar (opaque so wallpaper text never bleeds through)
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(12))
            setBackgroundColor(0xF208130E.toInt())
        }

        val btnBack = TextView(this).apply {
            text = "←"
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFF00E676.toInt())
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(0x1E00E676)
                setStroke(dp(1), 0x4400E676)
            }
            setOnClickListener { finish() }
        }
        topBar.addView(btnBack)

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(14)
                marginEnd = dp(10)
            }
        }
        titleCol.addView(TextView(this).apply {
            text = if (isBn) "পুরস্কারের ভল্ট" else "REWARD VAULT"
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFFFFD54F.toInt())
            letterSpacing = 0.14f
        })
        titleCol.addView(TextView(this).apply {
            text = if (isBn) "আপনার অর্জিত সব ট্রফি ও সার্টিফিকেট এক জায়গায়" else "All your unlocked trophies & certificates"
            textSize = 11.5f
            setTextColor(0xFF8FA39A.toInt())
        })
        topBar.addView(titleCol)

        val btnCertTop = TextView(this).apply {
            text = if (isBn) "সার্টিফিকেট" else "Certify"
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFF06150E.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xFFFFD54F.toInt(), 0xFFFFB300.toInt())
            ).apply { cornerRadius = dp(10).toFloat() }
            setOnClickListener {
                startActivity(Intent(this@RewardVaultActivity, CertificateActivity::class.java))
            }
        }
        topBar.addView(btnCertTop)
        root.addView(topBar)

        // Subtle crisp divider under top bar
        root.addView(View(this).apply {
            setBackgroundColor(0x3300E676)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
        })

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
            isFillViewport = true
            clipToPadding = false
        }
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(28))
        }
        contentContainer = list
        scroll.addView(list)
        root.addView(scroll)

        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            topBar.setPadding(dp(16), dp(12) + bars.top, dp(16), dp(12))
            scroll.setPadding(0, 0, 0, bars.bottom)
            insets
        }
        return root
    }

    private fun renderVault() {
        val c = contentContainer ?: return
        spotlightTrophy?.stopAnimation()
        spotlightTrophy = null
        c.removeAllViews()

        val isBn = try { LanguageManager.isBangla(this) } catch (_: Exception) { false }
        val allRewards = RewardManager.getAllRewards(this)
        val unlocked = allRewards.filter { it.isUnlocked }
        val locked = allRewards.filter { !it.isUnlocked }
        val total = allRewards.size
        val bestDays = try { StreakManager.getBestStreak(this) } catch (_: Exception) { 0 }
        val certsMade = RewardManager.getCertificateCount(this)

        // 1. Stats Summary Card + Progress Bar
        val summaryCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF10281E.toInt(), 0xFF0A1A13.toInt())
            ).apply {
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), 0x5500E676)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        }

        val statsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        statsRow.addView(makeStatCell("${unlocked.size}/$total", if (isBn) "আনলকড" else "UNLOCKED", 0xFF00E676.toInt()))
        statsRow.addView(makeStatDivider())
        statsRow.addView(makeStatCell("$bestDays ${if (isBn) "দিন" else "d"}", if (isBn) "সর্বোচ্চ স্ট্রিক" else "BEST STREAK", 0xFFFFD54F.toInt()))
        statsRow.addView(makeStatDivider())
        statsRow.addView(makeStatCell("$certsMade", if (isBn) "সার্টিফিকেট" else "CERTIFICATES", 0xFF00E5FF.toInt()))
        summaryCard.addView(statsRow)

        val pct = if (total > 0) (unlocked.size * 100) / total else 0
        summaryCard.addView(TextView(this).apply {
            text = if (isBn) "ভল্ট সম্পূর্ণতা: $pct%" else "Vault Completion: $pct%"
            textSize = 11f
            setTextColor(0xFF8FA39A.toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(14)
                bottomMargin = dp(6)
            }
        })

        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = total.coerceAtLeast(1)
            progress = unlocked.size
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(8)
            )
        }
        // Color progress fill cleanly using ClipDrawable
        val bg = GradientDrawable().apply {
            cornerRadius = dp(6).toFloat()
            setColor(0xFF1A3328.toInt())
        }
        val fg = android.graphics.drawable.ClipDrawable(
            GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xFF00E676.toInt(), 0xFFFFC107.toInt())
            ).apply { cornerRadius = dp(6).toFloat() },
            Gravity.START,
            android.graphics.drawable.ClipDrawable.HORIZONTAL
        )
        bar.progressDrawable = android.graphics.drawable.LayerDrawable(arrayOf(bg, fg)).apply {
            setId(0, android.R.id.background)
            setId(1, android.R.id.progress)
        }
        summaryCard.addView(bar)
        c.addView(summaryCard)

        // 2. Spotlight Trophy Showcase (if at least 1 unlocked)
        val highest = unlocked.lastOrNull()
        if (highest != null) {
            val spotCard = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(16), dp(10))
                background = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(0xFF1B2B14.toInt(), 0xFF0E1F18.toInt())
                ).apply {
                    cornerRadius = dp(18).toFloat()
                    setStroke(dp(1), highest.tier.accentColor)
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(16) }
                setOnClickListener {
                    MilestoneUnlockDialog.showReplay(this@RewardVaultActivity, highest)
                }
            }

            val miniTrophy = TrophyCelebrationView(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(92), dp(92))
            }
            spotlightTrophy = miniTrophy
            spotCard.addView(miniTrophy)

            val spotInfo = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(10)
                }
            }
            spotInfo.addView(TextView(this).apply {
                text = if (isBn) "সর্বোচ্চ অর্জিত ট্রফি" else "HIGHEST TROPHY"
                textSize = 10f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(highest.tier.accentColor)
                letterSpacing = 0.1f
            })
            spotInfo.addView(TextView(this).apply {
                text = highest.title(isBn)
                textSize = 16.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(2) }
            })
            spotInfo.addView(TextView(this).apply {
                text = if (isBn) "ট্যাপ করে অ্যানিমেশন ও সাউন্ড উপভোগ করুন ↺" else "Tap to replay trophy animation & sound ↺"
                textSize = 11f
                setTextColor(0xFF9EB5AA.toInt())
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(4) }
            })
            spotCard.addView(spotInfo)
            c.addView(spotCard)

            miniTrophy.post {
                miniTrophy.playCelebration("${highest.milestone.days}D", highest.tier.accentColor)
            }
        }

        // 3. Unlocked Rewards Section
        c.addView(makeSectionTitle(
            if (isBn) "আনলক করা পুরস্কার (${unlocked.size})" else "UNLOCKED REWARDS (${unlocked.size})",
            0xFF00E676.toInt()
        ))

        if (unlocked.isEmpty()) {
            val emptyCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(20), dp(28), dp(20), dp(28))
                background = GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat()
                    setColor(0xFF0E1D16.toInt())
                    setStroke(dp(1), 0x3300E676)
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(16) }
            }
            emptyCard.addView(
                M3IconHelper.iconBadge(this, R.drawable.ic_m3_trophy, 0xFFFFC107.toInt(), boxDp = 64, iconDp = 34, cornerDp = 20)
            )
            emptyCard.addView(TextView(this).apply {
                text = if (isBn) "এখনো কোনো পুরস্কার আনলক হয়নি" else "No rewards unlocked yet"
                textSize = 15f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
            })
            emptyCard.addView(TextView(this).apply {
                text = if (isBn) "মাত্র ১ দিন স্ট্রিক সম্পন্ন করলেই আপনার প্রথম ট্রফি ও সার্টিফিকেট আনলক হবে!" else "Complete your first 1-day streak to unlock your first trophy & certificate!"
                textSize = 12f
                setTextColor(0xFF8FA39A.toInt())
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(6) }
            })
            c.addView(emptyCard)
        } else {
            unlocked.asReversed().forEachIndexed { idx, reward ->
                val card = buildUnlockedRewardCard(reward, isBn)
                c.addView(card)
                card.alpha = 0f
                card.translationY = dp(16).toFloat()
                card.animate().alpha(1f).translationY(0f)
                    .setStartDelay((idx * 55L).coerceAtMost(350L))
                    .setDuration(320L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
        }

        // 4. Locked Preview Section
        if (locked.isNotEmpty()) {
            val spacing = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(10)
                )
            }
            c.addView(spacing)
            c.addView(makeSectionTitle(
                if (isBn) "পরবর্তী লক্ষ্যসমূহ (${locked.size})" else "COMING NEXT (${locked.size})",
                0xFF8FA39A.toInt()
            ))
            val curDays = try { StreakManager.getCurrentStreak(this) } catch (_: Exception) { 0 }
            locked.forEach { reward ->
                c.addView(buildLockedRewardCard(reward, curDays, isBn))
            }
        }
    }

    private fun makeStatCell(value: String, label: String, color: Int): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(this@RewardVaultActivity).apply {
                text = value
                textSize = 20f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(color)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                )
            })
            addView(TextView(this@RewardVaultActivity).apply {
                text = label
                textSize = 10f
                setTextColor(0xFF8FA39A.toInt())
                letterSpacing = 0.06f
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(3) }
            })
        }
    }

    private fun makeStatDivider(): View {
        return View(this).apply {
            setBackgroundColor(0x28FFFFFF)
            layoutParams = LinearLayout.LayoutParams(dp(1), dp(34)).apply {
                gravity = Gravity.CENTER_VERTICAL
            }
        }
    }

    private fun makeRoundedBadgeFrame(
        resId: Int,
        sizeDp: Int,
        cornerDp: Int,
        borderColor: Int,
        borderWidthDp: Int,
        imgAlpha: Float = 1f
    ): View {
        val sizePx = dp(sizeDp)
        val radiusPx = dp(cornerDp).toFloat()
        val frame = android.widget.FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(0xFF040A07.toInt())
            }
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
                }
            }
            clipToOutline = true
        }
        frame.addView(ImageView(this).apply {
            setImageResource(resId)
            scaleType = ImageView.ScaleType.CENTER_CROP
            alpha = imgAlpha
            layoutParams = android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        })
        frame.addView(View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(Color.TRANSPARENT)
                setStroke(dp(borderWidthDp).coerceAtLeast(1), borderColor)
            }
            layoutParams = android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        })
        return frame
    }

    private fun makeSectionTitle(textStr: String, color: Int): TextView {
        return TextView(this).apply {
            text = textStr
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(color)
            letterSpacing = 0.12f
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4)
                bottomMargin = dp(10)
            }
        }
    }

    private fun buildUnlockedRewardCard(reward: RewardInfo, isBn: Boolean): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(12))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF10241B.toInt(), 0xFF0A1711.toInt())
            ).apply {
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), reward.tier.accentColor)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val badgeFrame = makeRoundedBadgeFrame(
            resId = RewardManager.badgeDrawableRes(this@RewardVaultActivity, reward.milestone.days),
            sizeDp = 56,
            cornerDp = 12,
            borderColor = reward.tier.accentColor,
            borderWidthDp = 1,
            imgAlpha = 1f
        )
        topRow.addView(badgeFrame)

        val info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(14)
            }
        }
        info.addView(TextView(this).apply {
            text = "${if (isBn) reward.tier.labelBn else reward.tier.labelEn} • ${reward.milestone.days} ${if (isBn) "দিন" else if (reward.milestone.days == 1) "DAY" else "DAYS"}"
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(reward.tier.accentColor)
            letterSpacing = 0.08f
        })
        info.addView(TextView(this).apply {
            text = reward.title(isBn)
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(1) }
        })
        val dateStr = if (reward.unlockedAt > 0L) RewardManager.formatDate(reward.unlockedAt, isBn) else ""
        info.addView(TextView(this).apply {
            text = if (dateStr.isNotBlank()) {
                "${reward.rank(isBn)} • $dateStr"
            } else reward.rank(isBn)
            textSize = 11f
            setTextColor(0xFF9EB5AA.toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(2) }
        })
        topRow.addView(info)
        card.addView(topRow)

        // Action row
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }

        val btnReplay = TextView(this).apply {
            text = if (isBn) "ট্রফি প্লে করুন" else "Play Trophy"
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFF00E676.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(0x1A00E676)
                setStroke(dp(1), 0x6600E676)
            }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                MilestoneUnlockDialog.showReplay(this@RewardVaultActivity, reward)
            }
        }

        val btnCert = TextView(this).apply {
            text = if (isBn) "সার্টিফিকেট" else "Certificate"
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFF06150E.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xFFFFD54F.toInt(), 0xFFFFB300.toInt())
            ).apply { cornerRadius = dp(10).toFloat() }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                val intent = Intent(this@RewardVaultActivity, CertificateActivity::class.java).apply {
                    putExtra(CertificateActivity.EXTRA_MILESTONE_DAYS, reward.milestone.days)
                }
                startActivity(intent)
            }
        }

        actions.addView(btnReplay)
        actions.addView(btnCert)
        card.addView(actions)
        return card
    }

    private fun buildLockedRewardCard(reward: RewardInfo, currentDays: Int, isBn: Boolean): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            alpha = 0.72f
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(0xFF0C1812.toInt())
                setStroke(dp(1), 0x22FFFFFF)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }

        card.addView(makeRoundedBadgeFrame(
            resId = RewardManager.badgeDrawableRes(this@RewardVaultActivity, reward.milestone.days),
            sizeDp = 46,
            cornerDp = 10,
            borderColor = 0x33FFFFFF,
            borderWidthDp = 1,
            imgAlpha = 0.55f
        ))

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(12)
                marginEnd = dp(8)
            }
        }
        col.addView(TextView(this).apply {
            text = "${reward.milestone.days} ${if (isBn) "দিন" else if (reward.milestone.days == 1) "DAY" else "DAYS"} — ${reward.title(isBn)}"
            textSize = 13.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFF9CB0A6.toInt())
        })
        val rem = (reward.milestone.days - currentDays).coerceAtLeast(1)
        col.addView(TextView(this).apply {
            text = if (isBn) {
                "আর $rem দিন বাকি (${reward.tier.labelBn})"
            } else {
                "$rem ${if (rem == 1) "day" else "days"} left (${reward.tier.labelEn})"
            }
            textSize = 11f
            setTextColor(0xFF5C6F66.toInt())
        })
        card.addView(col)

        card.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_lock)
            alpha = 0.6f
            layoutParams = LinearLayout.LayoutParams(dp(18), dp(18))
        })
        return card
    }

    private fun applyThemeBackground(root: View) {
        try {
            val theme = ThemeManager.getSelected(this)
            if (theme == "theme_none") return
            val res = ThemeManager.getDrawableRes(this, theme)
            if (res == 0) return
            val img = ContextCompat.getDrawable(this, res) ?: return
            val overlay = android.graphics.drawable.ColorDrawable(0xAA000000.toInt())
            root.background = android.graphics.drawable.LayerDrawable(arrayOf(img, overlay))
        } catch (_: Exception) {}
    }
}
