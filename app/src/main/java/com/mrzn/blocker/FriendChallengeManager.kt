/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

data class Friend(
    val id: String,
    val name: String,
    val days: Int,
    val hours: Int,
    val updatedAt: Long,
    val longestStreak: Int = 0,
    val totalHours: Int = 0,
    val achievements: Int = 0,
    val version: Int = 3,
    val appName: String = "Islamic Guard",
    val appVersion: String = "",
    val mins: Int = 0,
    val isActive: Boolean = false,
    val achievementsTotal: Int = MilestonesManager.ALL.size,
    val badgeLabel: String = "",
    val badgeDays: Int = 0,
    val nextMilestoneDaysLeft: Int = 0,
    val nextMilestoneLabel: String = "",
    val rank: String = "",
    val protectionMode: String = "",
    val protectionOn: Boolean = false,
    val goalsDone: Int = 0,
    val goalsTotal: Int = 0,
    val blocksTotal: Int = 0,
    val blocksToday: Int = 0,
    val resetCount: Int = 0
)

object FriendChallengeManager {

    private const val PREF = "friend_challenge"
    private const val KEY_MY_ID = "my_id"
    private const val KEY_FRIENDS = "friends_json"
    private const val PAYLOAD_VERSION = 3
    private const val APP_NAME = "Islamic Guard"

    private fun prefs(c: Context) =
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun myId(c: Context): String {
        var id = prefs(c).getString(KEY_MY_ID, null)
        if (id.isNullOrBlank()) {
            id = (100000..999999).random().toString()
            prefs(c).edit().putString(KEY_MY_ID, id).apply()
        }
        return id
    }

    /** Counts real unlocked milestone badges from MilestonesManager (1, 3, 7, 14, 30, 60, 90, 180, 365 days). */
    fun unlockedCount(days: Int): Int =
        MilestonesManager.ALL.count { MilestonesManager.isUnlocked(days, it.days) }

    fun currentBadge(days: Int): Milestone? =
        MilestonesManager.ALL.lastOrNull { MilestonesManager.isUnlocked(days, it.days) }

    fun nextMilestone(days: Int): Milestone? =
        MilestonesManager.ALL.firstOrNull { days < it.days }

    fun rankForDays(days: Int): String = when {
        days >= 365 -> "Legend"
        days >= 180 -> "Champion"
        days >= 90 -> "Guardian"
        days >= 60 -> "Warrior"
        days >= 30 -> "Disciplined"
        days >= 14 -> "Steadfast"
        days >= 7 -> "Committed"
        days >= 3 -> "Rising"
        days >= 1 -> "Starter"
        else -> "Beginner"
    }

    private fun appVersionName(c: Context): String = try {
        c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: ""
    } catch (_: Exception) {
        ""
    }

    fun generateCode(c: Context): String {
        val elapsed = try { StreakManager.getElapsedTime(c) } catch (_: Exception) { Triple(0, 0, 0) }
        val days = try { StreakManager.getCurrentStreak(c) } catch (_: Exception) { elapsed.first }
        val hours = elapsed.second
        val mins = elapsed.third
        val active = try { StreakManager.isActive(c) } catch (_: Exception) { days > 0 }
        val longest = try { StreakManager.getBestStreak(c) } catch (_: Exception) { days }
        val totalH = try { StreakManager.getTotalClean(c) * 24 } catch (_: Exception) { 0 }
        val resets = try { StreakManager.getResetCount(c) } catch (_: Exception) { 0 }

        // Real MilestonesManager badge calculation (fixes the old `days / 7` bug where 6 days showed 0)
        val achDays = maxOf(days, longest)
        val ach = unlockedCount(days)
        val badge = currentBadge(days)
        val next = nextMilestone(days)
        val nextDaysLeft = if (next != null) (next.days - days).coerceAtLeast(1) else 0

        val mode = try { ModeManager.getMode(c) } catch (_: Exception) { "" }
        val protOn = try { PermissionHelper.isAccessibilityOn(c) } catch (_: Exception) { false }

        val goals = try { GoalsManager.getAll(c) } catch (_: Exception) { emptyList() }
        val goalsTotal = goals.size
        val goalsDone = goals.count { it.isCompleted() }

        val blocksTotal = try { StatsTracker.getTotal(c) } catch (_: Exception) { 0 }
        val blocksToday = try { StatsTracker.getToday(c) } catch (_: Exception) { 0 }

        val id = myId(c)
        val name = ProfileManager.getName(c).ifBlank { "Anonymous" }

        val json = JSONObject().apply {
            put("v", PAYLOAD_VERSION)
            put("app", APP_NAME)
            put("ver", appVersionName(c))
            put("id", id)
            put("name", name)
            put("days", days)
            put("hours", hours)
            put("mins", mins)
            put("active", active)
            put("longest", longest)
            put("total_h", totalH)
            put("ach", ach)
            put("ach_best", unlockedCount(achDays))
            put("ach_total", MilestonesManager.ALL.size)
            put("badge", badge?.label ?: "None")
            put("badge_d", badge?.days ?: 0)
            put("next_d", nextDaysLeft)
            put("next_lbl", next?.label ?: "Max")
            put("rank", rankForDays(days))
            put("mode", mode)
            put("prot_on", protOn)
            put("goals_done", goalsDone)
            put("goals_total", goalsTotal)
            put("blocks_all", blocksTotal)
            put("blocks_today", blocksToday)
            put("resets", resets)
            put("t", System.currentTimeMillis())
        }

        return Base64.encodeToString(
            json.toString().toByteArray(Charsets.UTF_8),
            Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING
        )
    }

    fun importCode(c: Context, code: String): Pair<Boolean, String> {
        return try {
            val clean = code.trim().replace("\n", "").replace(" ", "")
            val bytes = Base64.decode(clean, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
            val json = JSONObject(String(bytes, Charsets.UTF_8))

            val id = json.optString("id", "")
            if (id.isBlank()) return false to "Invalid code"
            if (id == myId(c)) return false to "This is your own code"

            val friend = fromJson(json)
            addOrUpdateFriend(c, friend)
            true to friend.name
        } catch (_: Exception) {
            false to "Invalid code"
        }
    }

    private fun fromJson(o: JSONObject): Friend {
        val days = o.optInt("days", 0)
        val rawAch = o.optInt("ach", -1)
        val computedAch = unlockedCount(days)
        // Automatically fix legacy v1/v2 codes that stored `days / 7` (e.g. 6 days -> 0 instead of 2)
        val fixedAch = if (rawAch < 0 || (days >= 1 && rawAch < computedAch)) computedAch else rawAch
        val badgeObj = currentBadge(days)
        val nextObj = nextMilestone(days)
        val badgeLabel = o.optString("badge", "").ifBlank { badgeObj?.label ?: "None" }
        val badgeDays = o.optInt("badge_d", badgeObj?.days ?: 0)
        val nextDaysLeft = if (o.has("next_d")) o.optInt("next_d", 0) else (nextObj?.let { (it.days - days).coerceAtLeast(1) } ?: 0)
        val nextLabel = o.optString("next_lbl", "").ifBlank { nextObj?.label ?: "Max" }
        val rank = o.optString("rank", "").ifBlank { rankForDays(days) }

        return Friend(
            id = o.optString("id", ""),
            name = o.optString("name", "Friend"),
            days = days,
            hours = o.optInt("hours", 0),
            updatedAt = o.optLong("t", System.currentTimeMillis()),
            longestStreak = o.optInt("longest", 0),
            totalHours = o.optInt("total_h", 0),
            achievements = fixedAch,
            version = o.optInt("v", 2),
            appName = o.optString("app", APP_NAME).ifBlank { APP_NAME },
            appVersion = o.optString("ver", ""),
            mins = o.optInt("mins", 0),
            isActive = o.optBoolean("active", days > 0),
            achievementsTotal = o.optInt("ach_total", MilestonesManager.ALL.size),
            badgeLabel = badgeLabel,
            badgeDays = badgeDays,
            nextMilestoneDaysLeft = nextDaysLeft,
            nextMilestoneLabel = nextLabel,
            rank = rank,
            protectionMode = o.optString("mode", ""),
            protectionOn = o.optBoolean("prot_on", false),
            goalsDone = o.optInt("goals_done", 0),
            goalsTotal = o.optInt("goals_total", 0),
            blocksTotal = o.optInt("blocks_all", 0),
            blocksToday = o.optInt("blocks_today", 0),
            resetCount = o.optInt("resets", 0)
        )
    }

    fun getFriends(c: Context): List<Friend> {
        return try {
            val raw = prefs(c).getString(KEY_FRIENDS, "[]") ?: "[]"
            val arr = JSONArray(raw)
            val list = mutableListOf<Friend>()
            for (i in 0 until arr.length()) {
                list.add(fromJson(arr.getJSONObject(i)))
            }
            list.sortedByDescending { it.updatedAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun addOrUpdateFriend(c: Context, friend: Friend) {
        val list = getFriends(c).filter { it.id != friend.id }.toMutableList()
        list.add(friend)
        save(c, list)
    }

    fun deleteFriend(c: Context, id: String) {
        save(c, getFriends(c).filter { it.id != id })
    }

    fun clearAll(c: Context) {
        prefs(c).edit().remove(KEY_FRIENDS).apply()
    }

    private fun save(c: Context, list: List<Friend>) {
        val arr = JSONArray()
        list.forEach { f ->
            arr.put(JSONObject().apply {
                put("v", f.version)
                put("app", f.appName)
                put("ver", f.appVersion)
                put("id", f.id)
                put("name", f.name)
                put("days", f.days)
                put("hours", f.hours)
                put("mins", f.mins)
                put("active", f.isActive)
                put("longest", f.longestStreak)
                put("total_h", f.totalHours)
                put("ach", f.achievements)
                put("ach_total", f.achievementsTotal)
                put("badge", f.badgeLabel)
                put("badge_d", f.badgeDays)
                put("next_d", f.nextMilestoneDaysLeft)
                put("next_lbl", f.nextMilestoneLabel)
                put("rank", f.rank)
                put("mode", f.protectionMode)
                put("prot_on", f.protectionOn)
                put("goals_done", f.goalsDone)
                put("goals_total", f.goalsTotal)
                put("blocks_all", f.blocksTotal)
                put("blocks_today", f.blocksToday)
                put("resets", f.resetCount)
                put("t", f.updatedAt)
            })
        }
        prefs(c).edit().putString(KEY_FRIENDS, arr.toString()).apply()
    }

    fun formatDate(ms: Long): String {
        if (ms <= 0L) return "-"
        return SimpleDateFormat("MMM dd, HH:mm", Locale.US).format(Date(ms))
    }
}
