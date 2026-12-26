/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.content.SharedPreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class RewardTier(
    val labelEn: String,
    val labelBn: String,
    val accentColor: Int,
    val glowColor: Int
) {
    BRONZE("BRONZE", "ব্রোঞ্জ", 0xFFCD7F32.toInt(), 0x55CD7F32),
    SILVER("SILVER", "সিলভার", 0xFFC0C9D4.toInt(), 0x55C0C9D4),
    GOLD("GOLD", "গোল্ড", 0xFFFFC107.toInt(), 0x66FFC107),
    EMERALD("EMERALD", "এমেরাল্ড", 0xFF00E676.toInt(), 0x6600E676),
    DIAMOND("DIAMOND", "ডায়মন্ড", 0xFF00E5FF.toInt(), 0x6600E5FF)
}

data class RewardInfo(
    val milestone: Milestone,
    val titleEn: String,
    val titleBn: String,
    val rankEn: String,
    val rankBn: String,
    val messageEn: String,
    val messageBn: String,
    val tier: RewardTier,
    val unlockedAt: Long,
    val isUnlocked: Boolean
) {
    fun title(isBn: Boolean): String = if (isBn) titleBn else titleEn
    fun rank(isBn: Boolean): String = if (isBn) rankBn else rankEn
    fun message(isBn: Boolean): String = if (isBn) messageBn else messageEn
}

object RewardManager {

    private const val PREF = "mrzn_rewards"
    private const val KEY_UNLOCKED_DAYS = "unlocked_days"
    private const val KEY_CELEBRATED_DAYS = "celebrated_days"
    private const val KEY_UNLOCKED_AT_PREFIX = "unlocked_at_"
    private const val KEY_CERT_NAME = "cert_recipient_name"
    private const val KEY_CERT_COUNT = "cert_generated_count"
    private const val KEY_INITIALIZED = "rewards_initialized_v1"

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    private fun metaFor(m: Milestone): RewardMeta = when (m.days) {
        1 -> RewardMeta(
            titleEn = "First Step",
            titleBn = "প্রথম পদক্ষেপ",
            rankEn = "Seeker of Light",
            rankBn = "আলোর পথিক",
            messageEn = "Every great victory begins with one sincere day. May Allah keep you steadfast.",
            messageBn = "প্রতিটি বড় বিজয়ের শুরু হয় একটি আন্তরিক দিন দিয়ে। আল্লাহ আপনাকে অবিচল রাখুন।",
            tier = RewardTier.BRONZE
        )
        3 -> RewardMeta(
            titleEn = "Getting Stronger",
            titleBn = "আরও শক্তিশালী",
            rankEn = "Rising Guard",
            rankBn = "জাগ্রত প্রহরী",
            messageEn = "Three days of self-control prove your heart is stronger than temporary urges.",
            messageBn = "৩ দিনের আত্মনিয়ন্ত্রণ প্রমাণ করে আপনার মন ক্ষণস্থায়ী প্রলোভনের চেয়েও শক্তিশালী।",
            tier = RewardTier.BRONZE
        )
        7 -> RewardMeta(
            titleEn = "One Week Victor",
            titleBn = "এক সপ্তাহের বিজয়ী",
            rankEn = "Weekly Champion",
            rankBn = "সাপ্তাহিক চ্যাম্পিয়ন",
            messageEn = "Alhamdulillah! A full week of discipline, focus, and protection.",
            messageBn = "আলহামদুলিল্লাহ! পূর্ণ এক সপ্তাহ ধরে সংযম, মনোযোগ ও আত্মরক্ষার অনন্য অর্জন।",
            tier = RewardTier.SILVER
        )
        14 -> RewardMeta(
            titleEn = "Two Weeks Steadfast",
            titleBn = "দুই সপ্তাহ অবিচল",
            rankEn = "Steadfast Defender",
            rankBn = "অবিচল রক্ষক",
            messageEn = "Fourteen clean days — your new habit is taking deep roots.",
            messageBn = "১৪টি পবিত্র দিন — আপনার ভালো অভ্যাস এখন শক্ত ভিত্তি পাচ্ছে।",
            tier = RewardTier.SILVER
        )
        30 -> RewardMeta(
            titleEn = "One Month Iron Will",
            titleBn = "এক মাসের দৃঢ় সংকল্প",
            rankEn = "Iron Will Knight",
            rankBn = "লৌহসংকল্প যোদ্ধা",
            messageEn = "MashaAllah! Thirty consecutive days of guarding your eyes, time, and soul.",
            messageBn = "মাশাআল্লাহ! টানা ৩০ দিন নিজের দৃষ্টি, সময় ও আত্মাকে হেফাজতের অসাধারণ সাফল্য।",
            tier = RewardTier.GOLD
        )
        60 -> RewardMeta(
            titleEn = "Two Months Guardian",
            titleBn = "দুই মাসের অভিভাবক",
            rankEn = "Noble Guardian",
            rankBn = "মহান অভিভাবক",
            messageEn = "Two months of discipline have reshaped your daily character and strength.",
            messageBn = "দুই মাসের ধারাবাহিক সংযম আপনার চরিত্র ও আত্মবিশ্বাসকে নতুন উচ্চতায় নিয়ে গেছে।",
            tier = RewardTier.GOLD
        )
        90 -> RewardMeta(
            titleEn = "Three Months Master",
            titleBn = "তিন মাসের মাস্টার",
            rankEn = "Master of Focus",
            rankBn = "মনোযোগের অধিপতি",
            messageEn = "Ninety days of freedom! You built a life guided by purpose and faith.",
            messageBn = "৯০ দিনের মুক্তি! আপনি লক্ষ্য ও ঈমানের আলোয় একটি নতুন জীবন গড়েছেন।",
            tier = RewardTier.EMERALD
        )
        180 -> RewardMeta(
            titleEn = "Six Months Legend",
            titleBn = "ছয় মাসের কিংবদন্তি",
            rankEn = "Emerald Legend",
            rankBn = "এমেরাল্ড কিংবদন্তি",
            messageEn = "Half a year of unwavering purity and self-mastery. Truly inspiring!",
            messageBn = "অর্ধবছর ধরে অটুট পবিত্রতা ও আত্মজয়। এটি সত্যিই অনুপ্রেরণাদায়ক!",
            tier = RewardTier.EMERALD
        )
        365 -> RewardMeta(
            titleEn = "One Year Crown",
            titleBn = "এক বছরের মুকুট",
            rankEn = "Grand Champion",
            rankBn = "সর্বোচ্চ চ্যাম্পিয়ন",
            messageEn = "Allahu Akbar! A full year of discipline and resilience. Honor beyond measure.",
            messageBn = "আল্লাহু আকবার! পূর্ণ একটি বছর সংযম ও দৃঢ়তার অনন্য ইতিহাস। অবিস্মরণীয় সম্মান!",
            tier = RewardTier.DIAMOND
        )
        else -> RewardMeta(
            titleEn = m.label,
            titleBn = m.label,
            rankEn = "Guardian",
            rankBn = "প্রহরী",
            messageEn = "Keep moving forward with patience and faith.",
            messageBn = "ধৈর্য ও ঈমানের সাথে এগিয়ে চলুন।",
            tier = RewardTier.GOLD
        )
    }

    private data class RewardMeta(
        val titleEn: String,
        val titleBn: String,
        val rankEn: String,
        val rankBn: String,
        val messageEn: String,
        val messageBn: String,
        val tier: RewardTier
    )

    private fun readDaySet(p: SharedPreferences, key: String): MutableSet<Int> {
        val raw = p.getStringSet(key, emptySet()) ?: emptySet()
        return raw.mapNotNull { it.toIntOrNull() }.toMutableSet()
    }

    private fun writeDaySet(editor: SharedPreferences.Editor, key: String, days: Set<Int>) {
        editor.putStringSet(key, days.map { it.toString() }.toSet())
    }

    fun getEffectiveDays(ctx: Context): Int {
        val current = try { StreakManager.getCurrentStreak(ctx) } catch (_: Exception) { 0 }
        val best = try { StreakManager.getBestStreak(ctx) } catch (_: Exception) { 0 }
        return maxOf(current, best)
    }

    /**
     * Syncs unlocked milestones against current/best streak.
     * Returns newly unlocked milestones that have not yet been celebrated with the Trophy Animation.
     * On first run after updating, records older earned milestones silently and queues only the
     * highest earned milestone once so existing users enjoy the animation without popup spam.
     */
    @Synchronized
    fun syncAndGetPendingUnlocks(ctx: Context): List<RewardInfo> {
        val p = prefs(ctx)
        val initialized = p.getBoolean(KEY_INITIALIZED, false)
        val now = System.currentTimeMillis()
        val effectiveDays = getEffectiveDays(ctx)

        val unlockedDays = readDaySet(p, KEY_UNLOCKED_DAYS)
        val celebratedDays = readDaySet(p, KEY_CELEBRATED_DAYS)
        val editor = p.edit()
        var dirty = false

        val newlyReached = mutableListOf<Milestone>()
        for (m in MilestonesManager.ALL) {
            if (effectiveDays >= m.days) {
                if (unlockedDays.add(m.days)) {
                    dirty = true
                    if (p.getLong(KEY_UNLOCKED_AT_PREFIX + m.days, 0L) == 0L) {
                        editor.putLong(KEY_UNLOCKED_AT_PREFIX + m.days, estimateUnlockTimestamp(ctx, m.days, now))
                    }
                    newlyReached.add(m)
                }
            }
        }

        if (!initialized) {
            editor.putBoolean(KEY_INITIALIZED, true)
            dirty = true
            // Celebrate only the highest currently unlocked milestone on first upgrade launch
            val highestUnlocked = MilestonesManager.ALL.lastOrNull { unlockedDays.contains(it.days) }
            for (d in unlockedDays) {
                if (d != highestUnlocked?.days) {
                    celebratedDays.add(d)
                }
            }
            writeDaySet(editor, KEY_CELEBRATED_DAYS, celebratedDays)
        }

        if (dirty) {
            writeDaySet(editor, KEY_UNLOCKED_DAYS, unlockedDays)
            editor.apply()
        }

        return MilestonesManager.ALL
            .filter { unlockedDays.contains(it.days) && !celebratedDays.contains(it.days) }
            .map { buildRewardInfo(p, it, true) }
    }

    private fun estimateUnlockTimestamp(ctx: Context, milestoneDays: Int, now: Long): Long {
        return try {
            val start = StreakManager.getStartTime(ctx)
            val current = StreakManager.getCurrentStreak(ctx)
            if (start > 0L && current >= milestoneDays) {
                val estimated = start + milestoneDays * 24L * 60L * 60L * 1000L
                estimated.coerceAtMost(now)
            } else {
                now
            }
        } catch (_: Exception) {
            now
        }
    }

    @Synchronized
    fun markCelebrated(ctx: Context, milestoneDays: Int) {
        val p = prefs(ctx)
        val set = readDaySet(p, KEY_CELEBRATED_DAYS)
        if (set.add(milestoneDays)) {
            val ed = p.edit()
            writeDaySet(ed, KEY_CELEBRATED_DAYS, set)
            ed.apply()
        }
    }

    fun getAllRewards(ctx: Context): List<RewardInfo> {
        syncAndGetPendingUnlocks(ctx)
        val p = prefs(ctx)
        val unlockedDays = readDaySet(p, KEY_UNLOCKED_DAYS)
        return MilestonesManager.ALL.map { m ->
            buildRewardInfo(p, m, unlockedDays.contains(m.days))
        }
    }

    fun getUnlockedRewards(ctx: Context): List<RewardInfo> =
        getAllRewards(ctx).filter { it.isUnlocked }

    fun getReward(ctx: Context, milestoneDays: Int): RewardInfo {
        val all = getAllRewards(ctx)
        return all.firstOrNull { it.milestone.days == milestoneDays } ?: all.first()
    }

    fun getUnlockedCount(ctx: Context): Int = getUnlockedRewards(ctx).size

    fun getSavedCertificateName(ctx: Context): String {
        val saved = prefs(ctx).getString(KEY_CERT_NAME, "")?.trim().orEmpty()
        if (saved.isNotBlank()) return saved
        return try { ProfileManager.getName(ctx).trim() } catch (_: Exception) { "" }
    }

    fun saveCertificateName(ctx: Context, name: String) {
        prefs(ctx).edit().putString(KEY_CERT_NAME, name.trim()).apply()
    }

    fun getCertificateCount(ctx: Context): Int = prefs(ctx).getInt(KEY_CERT_COUNT, 0)

    fun incrementCertificateCount(ctx: Context): Int {
        val next = getCertificateCount(ctx) + 1
        prefs(ctx).edit().putInt(KEY_CERT_COUNT, next).apply()
        return next
    }

    fun getUnlockedTimestamp(ctx: Context, milestoneDays: Int): Long {
        val ts = prefs(ctx).getLong(KEY_UNLOCKED_AT_PREFIX + milestoneDays, 0L)
        return if (ts > 0L) ts else System.currentTimeMillis()
    }

    fun formatDate(timestamp: Long, isBn: Boolean): String {
        val locale = if (isBn) Locale("bn", "BD") else Locale.US
        return try {
            SimpleDateFormat("dd MMM yyyy", locale).format(Date(timestamp))
        } catch (_: Exception) {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestamp))
        }
    }

    fun badgeDrawableRes(ctx: Context, days: Int): Int {
        val name = when {
            days >= 365 -> "badge_365"
            days >= 180 -> "badge_180"
            days >= 90 -> "badge_90"
            days >= 60 -> "badge_60"
            days >= 30 -> "badge_30"
            days >= 14 -> "badge_14"
            days >= 7 -> "badge_7"
            days >= 3 -> "badge_3"
            days >= 1 -> "badge_1"
            else -> "ic_milestone"
        }
        val res = ctx.resources.getIdentifier(name, "drawable", ctx.packageName)
        return if (res != 0) res else R.drawable.ic_milestone
    }

    private fun buildRewardInfo(p: SharedPreferences, m: Milestone, unlocked: Boolean): RewardInfo {
        val meta = metaFor(m)
        val ts = p.getLong(KEY_UNLOCKED_AT_PREFIX + m.days, 0L)
        return RewardInfo(
            milestone = m,
            titleEn = meta.titleEn,
            titleBn = meta.titleBn,
            rankEn = meta.rankEn,
            rankBn = meta.rankBn,
            messageEn = meta.messageEn,
            messageBn = meta.messageBn,
            tier = meta.tier,
            unlockedAt = if (unlocked && ts > 0L) ts else 0L,
            isUnlocked = unlocked
        )
    }
}
