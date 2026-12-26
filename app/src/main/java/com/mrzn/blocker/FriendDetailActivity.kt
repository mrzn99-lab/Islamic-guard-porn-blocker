/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class FriendDetailActivity : AppCompatActivity() {

    private var friendName = ""
    private var friendStreak = ""
    private var friendSummary = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_friend_detail)

        val friendId = intent.getStringExtra("friend_id") ?: return
        val friend = FriendChallengeManager.getFriends(this).find { it.id == friendId } ?: return

        friendName = friend.name
        friendStreak = if (friend.mins > 0) "${friend.days}d ${friend.hours}h ${friend.mins}m" else "${friend.days}d ${friend.hours}h"

        val myElapsed = StreakManager.getElapsedTime(this)
        val myTotalHours = myElapsed.first * 24 + myElapsed.second
        val fTotalHours = friend.days * 24 + friend.hours
        val diffH = myTotalHours - fTotalHours

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }

        findViewById<TextView>(R.id.tvDetailId).text = friend.id
        findViewById<TextView>(R.id.tvDetailName).text = friend.name
        findViewById<TextView>(R.id.tvDetailCurrent).text = friendStreak
        findViewById<TextView>(R.id.tvDetailLongest).text = "${friend.longestStreak} Days"
        findViewById<TextView>(R.id.tvDetailTotalHours).text = "${friend.totalHours} Hours"

        val badgeSuffix = if (friend.badgeLabel.isNotBlank() && friend.badgeLabel != "None") " (${friend.badgeLabel})" else ""
        findViewById<TextView>(R.id.tvDetailAchievements).text =
            "${friend.achievements}/${friend.achievementsTotal} Unlocked$badgeSuffix"

        findViewById<TextView>(R.id.tvDetailUpdated).text =
            "Last Updated: ${FriendChallengeManager.formatDate(friend.updatedAt)}"

        val tvDiff = findViewById<TextView>(R.id.tvDetailDiff)
        if (diffH > 0) {
            tvDiff.text = "You are ahead by $diffH hours"
            tvDiff.setTextColor(0xFF00E676.toInt())
        } else if (diffH < 0) {
            tvDiff.text = "Friend is ahead by ${-diffH} hours"
            tvDiff.setTextColor(0xFFFF1744.toInt())
        } else {
            tvDiff.text = "It's a Tie!"
            tvDiff.setTextColor(0xFFFFC107.toInt())
        }

        // Dynamically append rich Islamic Guard v3 rows inside the existing card container
        val card = (findViewById<TextView>(R.id.tvDetailAchievements).parent as? View)?.parent as? LinearLayout
        if (card != null) {
            val appText = if (friend.appVersion.isNotBlank()) "${friend.appName} v${friend.appVersion}" else friend.appName
            addStatRow(card, "App", appText, 0xFF00E676.toInt())
            if (friend.rank.isNotBlank()) {
                addStatRow(card, "Rank", friend.rank, 0xFFFFC107.toInt())
            }
            if (friend.nextMilestoneDaysLeft > 0) {
                addStatRow(
                    card,
                    "Next Badge",
                    "${friend.nextMilestoneLabel} (${friend.nextMilestoneDaysLeft}d left)",
                    0xFFFFFFFF.toInt()
                )
            }
            if (friend.protectionMode.isNotBlank()) {
                val statusLabel = if (friend.protectionOn) "ON" else "OFF"
                addStatRow(
                    card,
                    "Protection",
                    "${friend.protectionMode} ($statusLabel)",
                    if (friend.protectionOn) 0xFF00E676.toInt() else 0xFFFF8A80.toInt()
                )
            }
            if (friend.goalsTotal > 0 || friend.version >= 3) {
                addStatRow(card, "Goals Completed", "${friend.goalsDone}/${friend.goalsTotal}", 0xFFFFFFFF.toInt())
            }
            if (friend.blocksTotal > 0 || friend.version >= 3) {
                addStatRow(
                    card,
                    "Temptations Blocked",
                    "${friend.blocksTotal} total (${friend.blocksToday} today)",
                    0xFF69F0AE.toInt()
                )
            }
            if (friend.resetCount > 0 || friend.version >= 3) {
                addStatRow(card, "Streak Resets", "${friend.resetCount}", 0xFFCFD8DC.toInt())
            }
        }

        friendSummary = buildString {
            append("${friend.appName}${if (friend.appVersion.isNotBlank()) " v${friend.appVersion}" else ""}\n")
            append("Friend: $friendName\n")
            append("Current Streak: $friendStreak\n")
            append("Badges: ${friend.achievements}/${friend.achievementsTotal}$badgeSuffix\n")
            if (friend.rank.isNotBlank()) append("Rank: ${friend.rank}\n")
            if (friend.protectionMode.isNotBlank()) append("Mode: ${friend.protectionMode}\n")
            if (friend.blocksTotal > 0) append("Blocked: ${friend.blocksTotal}\n")
            append("Join the Islamic Guard challenge!")
        }

        findViewById<View>(R.id.btnShareFriend).setOnClickListener { shareFriend() }
    }

    private fun addStatRow(container: LinearLayout, label: String, value: String, valueColor: Int) {
        val density = resources.displayMetrics.density
        val divider = View(this).apply {
            setBackgroundColor(0x1A00E676)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                density.toInt().coerceAtLeast(1)
            ).apply {
                bottomMargin = (12 * density).toInt()
            }
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, (12 * density).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val tvLabel = TextView(this).apply {
            text = label
            setTextColor(0xFF8FA39A.toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tvValue = TextView(this).apply {
            text = value
            setTextColor(valueColor)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        row.addView(tvLabel)
        row.addView(tvValue)
        container.addView(divider)
        container.addView(row)
    }

    private fun shareFriend() {
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, friendSummary)
            }
            startActivity(Intent.createChooser(intent, "Share Friend Profile"))
        } catch (_: Exception) {
            Toast.makeText(this, "Share failed", Toast.LENGTH_SHORT).show()
        }
    }
}
