/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker.report

import android.content.Context
import com.mrzn.blocker.LanguageManager
import java.util.Calendar

/**
 * Offline, model-free Natural Language Generation (NLG) composer.
 *
 * Instead of picking from a few fixed templates, it synthesizes each evening's 9 PM report
 * across 5 independent discourse stages driven by real behavioral telemetry (today vs yesterday,
 * 7-day baseline, peak risk hour, block category breakdown, top app, timer adherence, goals,
 * streak milestones, and Jumu'ah awareness), backed by a 10-day anti-repetition ring buffer.
 */
object DynamicMessageGenerator {

    private fun pickFresh(c: Context, slot: String, items: List<String>, seed: Int): String {
        if (items.isEmpty()) return ""
        val idx = ReportRepository.chooseFreshIndex(c, slot, items.size, seed)
        return items[idx]
    }

    private fun toBnDigits(s: String): String {
        val bn = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')
        val sb = StringBuilder(s.length)
        for (ch in s) {
            if (ch in '0'..'9') sb.append(bn[ch - '0']) else sb.append(ch)
        }
        return sb.toString()
    }

    private fun fmtBn(n: Int): String = toBnDigits(n.toString())

    private fun fmtDurationBn(min: Int): String {
        val h = min / 60
        val m = min % 60
        return when {
            h > 0 && m > 0 -> "${fmtBn(h)} ঘণ্টা ${fmtBn(m)} মিনিট"
            h > 0 -> "${fmtBn(h)} ঘণ্টা"
            else -> "${fmtBn(m)} মিনিট"
        }
    }

    private fun fmtDurationEn(min: Int): String {
        val h = min / 60
        val m = min % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            else -> "${m} min"
        }
    }

    private fun fmtHourBn(hour: Int): String {
        return when {
            hour == 0 -> "রাত ১২টা"
            hour in 1..4 -> "ভোররাত ${fmtBn(hour)}টা"
            hour in 5..11 -> "সকাল ${fmtBn(hour)}টা"
            hour == 12 -> "দুপুর ১২টা"
            hour in 13..15 -> "দুপুর ${fmtBn(hour - 12)}টা"
            hour in 16..17 -> "বিকেল ${fmtBn(hour - 12)}টা"
            hour in 18..19 -> "সন্ধ্যা ${fmtBn(hour - 12)}টা"
            else -> "রাত ${fmtBn(hour - 12)}টা"
        }
    }

    private fun fmtHourEn(hour: Int): String {
        return when {
            hour == 0 -> "12 AM"
            hour < 12 -> "$hour AM"
            hour == 12 -> "12 PM"
            else -> "${hour - 12} PM"
        }
    }

    private fun catLabelBn(cat: String): String = when (cat) {
        "REELS" -> "রিলস/শর্টস"
        "SEARCH" -> "সার্চ ফিল্টার"
        "WEB" -> "ওয়েব ব্রাউজিং"
        "NSFW" -> "অশ্লীল স্ক্রিন"
        "GAMBLING" -> "জুয়া/বেটিং"
        "HARMFUL_APP" -> "ক্ষতিকর অ্যাপ"
        "TIMER", "APP_BLOCK" -> "অ্যাপ টাইমার"
        "VIDEO" -> "লোকাল ভিডিও স্ক্যান"
        else -> "কনটেন্ট"
    }

    private fun catLabelEn(cat: String): String = when (cat) {
        "REELS" -> "Reels/Shorts"
        "SEARCH" -> "Search filter"
        "WEB" -> "Web browsing"
        "NSFW" -> "Screen shield"
        "GAMBLING" -> "Gambling apps"
        "HARMFUL_APP" -> "Harmful apps"
        "TIMER", "APP_BLOCK" -> "App timer"
        "VIDEO" -> "Video scan"
        else -> "Content filter"
    }

    fun generateLocalized(context: Context, report: AnalyzedReport): Pair<String, String> {
        val msg = generateDetailed(context, report)
        return when (LanguageManager.getLanguage(context)) {
            LanguageManager.LANG_BN -> msg.titleBn to msg.bodyBn
            LanguageManager.LANG_HI -> msg.titleHi to msg.bodyHi
            else -> msg.titleEn to msg.bodyEn
        }
    }

    fun generateDetailed(context: Context, report: AnalyzedReport): GeneratedMessage {
        val seed = computeSeed(report)

        val titleBn = buildTitleBn(context, report, seed)
        val bodyBn = buildBodyBn(context, report, seed)

        val titleEn = buildTitleEn(context, report, seed)
        val bodyEn = buildBodyEn(context, report, seed)

        val titleHi = buildTitleHi(context, report, seed)
        val bodyHi = buildBodyHi(context, report, seed)

        return GeneratedMessage(
            titleEn = titleEn,
            titleBn = titleBn,
            bodyEn = bodyEn,
            bodyBn = bodyBn,
            titleHi = titleHi,
            bodyHi = bodyHi
        )
    }

    private fun computeSeed(r: AnalyzedReport): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.DAY_OF_YEAR) * 31 +
            r.data.blockedContentEvents * 7 +
            r.data.screenTimeMinutes +
            r.data.currentStreak * 13
    }

    // ══════════════════════════════════════════════════════════════════════════
    // BENGALI COMPOSER
    // ══════════════════════════════════════════════════════════════════════════

    private fun buildTitleBn(c: Context, r: AnalyzedReport, seed: Int): String {
        val d = r.data
        val pool = when (r.archetype) {
            DayArchetype.SHIELD_WARNING -> listOf(
                "সুরক্ষা ঢাল পরীক্ষা করুন — দৈনিক মূল্যায়ন",
                "জরুরি: আপনার প্রটেকশন সম্পূর্ণ সক্রিয় নয়",
                "রাত ৯টার পর্যালোচনা: একটি সুরক্ষা সেটিংস বন্ধ আছে"
            )
            DayArchetype.RELAPSE_RECOVERY -> listOf(
                "নতুন করে শুরু হোক — আজকের প্রতিফলন",
                "হোঁচট শেষ কথা নয় — ফিরে আসার বার্তা",
                "রাত ৯টার নোট: তওবা ও নতুন সংকল্প"
            )
            DayArchetype.ZERO_TRIGGER_VICTORY -> listOf(
                "শূন্য প্রলোভন! নিখুঁত পবিত্র একটি দিন",
                "প্রশান্ত দিন শেষে রাতের হিসাব (${fmtBn(d.currentStreak)} দিন)",
                "চোখ ও মন নিরাপদ — আজকের নির্মল প্রতিবেদন"
            )
            DayArchetype.FIERCE_BATTLE_SURVIVED -> listOf(
                "${fmtBn(d.blockedContentEvents)}টি পরীক্ষা পেরিয়ে দৃঢ় অবস্থান",
                "কঠিন লড়াইয়েও হার মানেননি — রাতের মূল্যায়ন",
                "প্রবল চাপের দিনেও আপনার ঢাল অটুট ছিল"
            )
            DayArchetype.STRONG_COMEBACK -> listOf(
                "দারুণ প্রত্যাবর্তন! গতকালের চেয়ে স্পষ্ট উন্নতি",
                "নিজ নিয়ন্ত্রণে বড় অগ্রগতি — রাতের রিপোর্ট",
                "শক্তভাবে ঘুরে দাঁড়ানোর গল্প — দৈনিক পর্যালোচনা"
            )
            DayArchetype.LATE_NIGHT_PATTERN -> listOf(
                "রাতের সতর্কবার্তা: ঝুঁকিপূর্ণ সময় শনাক্ত হয়েছে",
                "রাতের অভ্যাসে মনোযোগ দরকার — দৈনিক রিপোর্ট",
                "আজকের প্যাটার্ন ও আগামীকালের করণীয়"
            )
            DayArchetype.REELS_BATTLE -> listOf(
                "রিলস ও শর্টস নিয়ন্ত্রণ — আজকের প্রতিবেদন",
                "স্ক্রলিংয়ের টান এড়িয়ে আজকের ফলাফল",
                "সময়ের অপচয় রুখে দেওয়ার দৈনিক মূল্যায়ন"
            )
            DayArchetype.WEB_SEARCH_BATTLE -> listOf(
                "ব্রাউজিং ও সার্চ সুরক্ষা — আজকের রিপোর্ট",
                "নিরাপদ ইন্টারনেট ব্যবহারে আজকের চিত্র",
                "আজ আপনার ওয়েব ফিল্টার যেমন কাজ করেছে"
            )
            DayArchetype.MILESTONE_MOMENTUM -> listOf(
                "${fmtBn(d.currentStreak)} দিনের মাইলফলক ও আজকের বার্তা",
                "ধারাবাহিকতা কথা বলছে — দৈনিক মূল্যায়ন",
                "আপনার সংযমের ${fmtBn(d.currentStreak)}তম দিন সম্পন্ন"
            )
            DayArchetype.STEADY_DISCIPLINE -> {
                if (r.isFriday) listOf(
                    "জুমআর দিনের আত্মসমালোচনা ও রাতের হিসাব",
                    "বরকতময় জুমআর রাত — আজকের ডিজিটাল প্রতিবেদন"
                ) else listOf(
                    "রাত ৯টার পর্যালোচনা: আজকের দিন কেমন গেল?",
                    "দৈনিক আত্মসমালোচনা ও অভ্যাস বিশ্লেষণ",
                    "দিনের শেষে একান্ত কিছু কথা — ইসলামিক গার্ড"
                )
            }
        }
        return pickFresh(c, "title_bn_${r.archetype.name}", pool, seed)
    }

    private fun buildBodyBn(c: Context, r: AnalyzedReport, seed: Int): String {
        val d = r.data
        val cmp = r.comparison
        val sb = StringBuilder()

        // Stage 1: Context-aware Hook
        val greeting = pickFresh(
            c, "greet_bn",
            listOf(
                "আসসালামু আলাইকুম।",
                "রাত ৯টার নিস্তব্ধ সময়ে আসসালামু আলাইকুম।",
                "শুভ সন্ধ্যা ও আসসালামু আলাইকুম।",
                "দিনের ব্যস্ততা শেষে আসসালামু আলাইকুম।"
            ),
            seed
        )

        val opening = when (r.archetype) {
            DayArchetype.SHIELD_WARNING -> {
                val missingText = r.criticalIssues.joinToString(", ") {
                    when (it) {
                        "ACCESSIBILITY_OFF" -> "অ্যাক্সেসিবিলিটি সার্ভিস"
                        "USAGE_STATS_OFF" -> "ইউসেজ অ্যাক্সেস"
                        else -> "প্রটেকশন সার্ভিস"
                    }
                }
                pickFresh(
                    c, "open_bn_warn",
                    listOf(
                        "আজ লক্ষ্য করা গেছে আপনার $missingText চালু ছিল না—যার ফলে দুর্বল মুহূর্তে সুরক্ষা অসম্পূর্ণ থেকে যেতে পারে।",
                        "আজকের দিনের অন্যতম গুরুত্বপূর্ণ বার্তা হলো: $missingText বন্ধ থাকায় আপনার ডিজিটাল ঢালে ফাঁক তৈরি হয়েছে।",
                        "শয়তানের ধোঁকা তখনই সুযোগ খোঁজে যখন প্রহরা শিথিল হয়; আজ $missingText সক্রিয় না থাকায় সতর্ক হওয়া জরুরি।"
                    ),
                    seed
                )
            }
            DayArchetype.RELAPSE_RECOVERY -> pickFresh(
                c, "open_bn_relapse",
                listOf(
                    "আজকে স্ট্রিক ভেঙে গেছে জেনে নিজেকে দোষারোপ করে থেমে যাবেন না—একটি স্খলন আপনার পূর্বের সব প্রচেষ্টাকে মুছে দেয় না।",
                    "মানুষ হিসেবে ভুল হওয়া অস্বাভাবিক নয়; আসল পরীক্ষা হলো ভুলের পর হতাশ না হয়ে তৎক্ষণাৎ আল্লাহর দিকে ফিরে আসা।",
                    "আজকের দিনটি কঠিন ছিল, স্ট্রিক আবার শুরু হচ্ছে—কিন্তু প্রতিবার ফিরে আসাই আপনার ঈমানি দৃঢ়তার প্রমাণ।"
                ),
                seed
            )
            DayArchetype.ZERO_TRIGGER_VICTORY -> pickFresh(
                c, "open_bn_zero",
                listOf(
                    "আলহামদুলিল্লাহ, আজ সারাদিনে একটিও ক্ষতিকর কনটেন্ট ব্লক করতে হয়নি—এর অর্থ আপনার মন ও চোখ আজ সচেতনভাবেই সংযম বজায় রেখেছে।",
                    "কোনো ফায়ারওয়ালকে আজ ঘাম ঝরাতে হয়নি! আজকের প্রতিটি ঘণ্টা আপনি নিজের নফসের ওপর নিয়ন্ত্রণ রেখে কাটিয়েছেন।",
                    "এমন দিনগুলোই ভেতরের পরিবর্তনের সাক্ষ্য দেয়: আজ একবারও বিপজ্জনক পথে পা বাড়াননি, মাশাআল্লাহ।"
                ),
                seed
            )
            DayArchetype.FIERCE_BATTLE_SURVIVED -> pickFresh(
                c, "open_bn_fierce",
                listOf(
                    "আজকে সারাদিনে অন্তত ${fmtBn(d.blockedContentEvents)} বার শক্ত প্রলোভনের মুখোমুখি হয়েও আপনি নীতিতে অটল ছিলেন—এটাই আসল বিজয়।",
                    "ঝড় ছিল প্রবল, ${fmtBn(d.blockedContentEvents)} বার বাধা এসেছে; কিন্তু সুরক্ষা ঢাল ও আপনার সংকল্প মিলে সবকিছু ঠেকিয়ে দিয়েছে।",
                    "সহজ দিনে সংযম সহজ, কিন্তু আজকের মতো ${fmtBn(d.blockedContentEvents)}টি চাপের মুহূর্তে টিকে থাকা প্রমাণ করে আপনি সিরিয়াস।"
                ),
                seed
            )
            DayArchetype.STRONG_COMEBACK -> pickFresh(
                c, "open_bn_comeback",
                listOf(
                    "গতকালের তুলনায় আজ আপনার ডিজিটাল আচরণে পরিষ্কার ঘুরে দাঁড়ানোর ছাপ দেখা যাচ্ছে, আলহামদুলিল্লাহ।",
                    "ডেটা স্পষ্ট বলছে—গতকাল যে চাপ ছিল, আজ আপনি উল্লেখযোগ্যভাবে তা কমিয়ে নিজের নিয়ন্ত্রণ ফিরিয়ে এনেছেন।",
                    "দারুণ প্রত্যাবর্তন! আজকের পরিসংখ্যান বলছে আপনি সচেতনভাবে খারাপ অভ্যাস থেকে নিজেকে সরিয়ে এনেছেন।"
                ),
                seed
            )
            DayArchetype.LATE_NIGHT_PATTERN -> pickFresh(
                c, "open_bn_latenight",
                listOf(
                    "দিনের বেশিরভাগ সময় ঠিক থাকলেও, রাতের নিভৃত সময়ে প্রলোভনের চাপ বাড়ার স্পষ্ট সংকেত আজ ধরা পড়েছে।",
                    "আজকের প্যাটার্ন বিশ্লেষণ করে দেখা যাচ্ছে, রাত গভীর হওয়ার দিকে মনোযোগ দুর্বল হওয়ার প্রবণতা ছিল।",
                    "সন্ধ্যা পেরিয়ে রাতের নির্জনতাই অনেক সময় আসল পরীক্ষা নিয়ে আসে—আজকের রিপোর্টে তেমনই ইঙ্গিত মিলেছে।"
                ),
                seed
            )
            DayArchetype.REELS_BATTLE -> pickFresh(
                c, "open_bn_reels",
                listOf(
                    "আজ শর্ট-ভিডিও বা রিলসের অ্যালগরিদম আপনার মনোযোগ কাড়তে একাধিকবার চেষ্টা করেছে, কিন্তু ফিল্টার সেগুলো থামিয়ে দিয়েছে।",
                    "নন-স্টপ স্ক্রলিংয়ের ফাঁদে পা দেওয়ার আগেই আজ রিলস-ব্লকার বেশ কয়েকবার আপনাকে ফিরিয়ে এনেছে।",
                    "আজকের মূল লড়াইটা ছিল ছোট ছোট ভিডিওর পেছনে সময় নষ্ট হওয়া ঠেকানো—এবং সুরক্ষা ঠিকমতোই কাজ করেছে।"
                ),
                seed
            )
            DayArchetype.WEB_SEARCH_BATTLE -> pickFresh(
                c, "open_bn_web",
                listOf(
                    "আজ ব্রাউজিং ও সার্চের সময় কিছু ঝুঁকিপূর্ণ বিষয় সামনে আসার আগেই ফিল্টার দেয়াল তুলে দিয়েছে।",
                    "ইন্টারনেটে হঠাৎ চলে আসা অশ্লীল বা বিভ্রান্তিকর লিংক থেকে আজ আপনার স্ক্রিন নিরাপদ রাখা সম্ভব হয়েছে।",
                    "কৌতূহল বা দুর্ঘটনাবশত খারাপ ওয়েব-পথে ঢোকার চেষ্টা আজ সময়মতো প্রতিহত হয়েছে, আলহামদুলিল্লাহ।"
                ),
                seed
            )
            DayArchetype.MILESTONE_MOMENTUM -> pickFresh(
                c, "open_bn_milestone",
                listOf(
                    if (r.daysToMilestone == 0)
                        "মাশাআল্লাহ! আজ আপনি পরিশুদ্ধ জীবনের ${fmtBn(d.currentStreak)} দিনের বিশেষ মাইলফলক স্পর্শ করেছেন।"
                    else
                        "দারুণ গতিতে এগোচ্ছেন—${fmtBn(r.nextMilestoneDays)} দিনের মাইলফলকে পৌঁছাতে আর মাত্র ${fmtBn(r.daysToMilestone)} দিন বাকি!",
                    "অনেকেই তিন দিন বা সাত দিনেই হাল ছেড়ে দেয়, অথচ আপনি ধৈর্য ধরে ${fmtBn(d.currentStreak)} দিন ধরে নিজেকে গড়ে তুলছেন।",
                    "আপনার ${fmtBn(d.currentStreak)} দিনের ধারাবাহিকতা প্রমাণ করে ক্ষণিকের আবেগের চেয়ে দীর্ঘমেয়াদি উদ্দেশ্য অনেক বড়।"
                ),
                seed
            )
            DayArchetype.STEADY_DISCIPLINE -> {
                if (r.isFriday) {
                    pickFresh(
                        c, "open_bn_fri",
                        listOf(
                            "পবিত্র জুমআর দিন বিদায় নিচ্ছে—রাতের এই সময়ে চলুন দেখে নিই আজ চোখ, মন ও সময়ের কতটুকু হিফাজত হলো।",
                            "জুমআর বরকতময় দিনের শেষে নিজের ডিজিটাল অভ্যাসের ছোট্ট একটি আয়না সামনে তুলে ধরা যাক।"
                        ),
                        seed
                    )
                } else {
                    pickFresh(
                        c, "open_bn_steady",
                        listOf(
                            "সারাদিনের ডিজিটাল পদচিহ্ন বিশ্লেষণ করে আজকের সংক্ষিপ্ত ও বাস্তবসম্মত পর্যালোচনা নিচে দেওয়া হলো।",
                            "বড় কোনো অস্থিরতা ছাড়াই আরেকটি দিন পার হলো—আজ আপনার স্ক্রিন ও সুরক্ষার চিত্র ছিল বেশ ভারসাম্যপূর্ণ।",
                            "প্রতিটি সাধারণ দিনই ভেতরের চরিত্রকে মজবুত করে; আজকের দিনেও আপনার সচেতনতা ছিল চোখে পড়ার মতো।"
                        ),
                        seed
                    )
                }
            }
        }
        sb.append(greeting).append(" ").append(opening).append("\n\n")

        // Stage 2: Narrative Metric Synthesis (varies sentence structure cleanly)
        val metricStyle = ReportRepository.chooseFreshIndex(c, "metric_style_bn", 3, seed)
        sb.append(buildMetricsParagraphBn(r, metricStyle)).append("\n\n")

        // Stage 3: Behavioral Diagnosis + Tomorrow Action Tip
        val insightLine = buildBehavioralInsightBn(c, r, seed)
        if (insightLine.isNotBlank()) {
            sb.append(insightLine).append("\n\n")
        }

        // Stage 4: Streak + Goals + Contextual Spiritual Anchor
        val streakPart = buildStreakAndGoalBn(c, r, seed)
        val anchor = pickSpiritualAnchorBn(c, r, seed)
        sb.append(streakPart).append("\n\n").append(anchor)

        return sb.toString().trim()
    }

    private fun buildMetricsParagraphBn(r: AnalyzedReport, style: Int): String {
        val d = r.data
        val cmp = r.comparison
        val parts = mutableListOf<String>()

        // Screen time + comparison
        val screenText = if (d.usageStatsOn && d.screenTimeMinutes > 0) {
            val dur = fmtDurationBn(d.screenTimeMinutes)
            val deltaStr = when {
                cmp != null && cmp.screenTimeChangeMinutes <= -10 ->
                    "(গতকালের চেয়ে ${fmtDurationBn(-cmp.screenTimeChangeMinutes)} কম—চমৎকার নিয়ন্ত্রণ!)"
                cmp != null && cmp.screenTimeChangeMinutes >= 15 ->
                    "(গতকালের তুলনায় ${fmtDurationBn(cmp.screenTimeChangeMinutes)} বেড়েছে)"
                r.baseline.sampleDays >= 3 && cmp != null && cmp.vsWeeklyScreenMinutes <= -15 ->
                    "(সাপ্তাহিক গড়ের চেয়ে ${fmtDurationBn(-cmp.vsWeeklyScreenMinutes)} সাশ্রয় হয়েছে)"
                else -> ""
            }
            val topAppNote = if (d.topUsedAppLabel.isNotBlank() && d.topUsedAppMinutes >= 10) {
                ", যেখানে সবচেয়ে বেশি সময় গেছে ${d.topUsedAppLabel}-এ (${fmtDurationBn(d.topUsedAppMinutes)})"
            } else ""

            when (style) {
                0 -> "আজ মোট স্ক্রিন টাইম ছিল $dur$deltaStr$topAppNote।"
                1 -> "ফোনের স্ক্রিনে আজ কেটেছে $dur$topAppNote$deltaStr।"
                else -> "ব্যবহারের হিসাব বলছে আজ মোট $dur স্ক্রিন চালু ছিল$deltaStr$topAppNote।"
            }
        } else if (!d.usageStatsOn) {
            "ইউসেজ অ্যাক্সেস চালু না থাকায় আজকের সঠিক স্ক্রিন টাইম মাপা যায়নি।"
        } else {
            "আজ ফোনের ব্যবহার ছিল একেবারেই সীমিত ও প্রশান্তিদায়ক।"
        }
        parts.add(screenText)

        // Category breakdown
        if (d.blockedContentEvents > 0) {
            val catSummary = d.categoryCounts.entries
                .sortedByDescending { it.value }
                .take(3)
                .joinToString(", ") { "${catLabelBn(it.key)} ${fmtBn(it.value)}টি" }

            val cmpBlocks = when {
                cmp != null && cmp.blockedEventsChange < -1 ->
                    "যা গতকালের চেয়ে ${fmtBn(-cmp.blockedEventsChange)}টি কম"
                cmp != null && cmp.blockedEventsChange > 1 ->
                    "যা গতকালের চেয়ে ${fmtBn(cmp.blockedEventsChange)}টি বেশি"
                else -> ""
            }

            val blockSentence = if (catSummary.isNotBlank()) {
                when (style) {
                    0 -> "সুরক্ষা ফিল্টার মোট ${fmtBn(d.blockedContentEvents)}টি ঝুঁকি থামিয়েছে ($catSummary)$cmpBlocks।"
                    1 -> "দিনজুড়ে ${fmtBn(d.blockedContentEvents)}টি আপত্তিকর বিষয় আটকে দেওয়া হয়েছে—মূলত $catSummary খাতে$cmpBlocks।"
                    else -> "অন্যদিকে মোট ${fmtBn(d.blockedContentEvents)} বার ঢাল সক্রিয় হয়েছে ($catSummary)$cmpBlocks।"
                }
            } else {
                "সারা দিনে মোট ${fmtBn(d.blockedContentEvents)}টি ক্ষতিকর কনটেন্ট আটকে দেওয়া হয়েছে$cmpBlocks।"
            }
            parts.add(blockSentence)
        } else {
            parts.add("আজ কোনো ব্লক ইভেন্ট ঘটার সুযোগই তৈরি হয়নি।")
        }

        // App timer discipline if any timers are configured
        if (d.limitedAppsCount > 0) {
            if (d.limitedAppsExceeded == 0) {
                parts.add("নির্ধারিত ${fmtBn(d.limitedAppsCount)}টি অ্যাপের দৈনিক টাইম লিমিটও আপনি সফলভাবে মেনে চলেছেন।")
            } else {
                parts.add("টাইমার দেওয়া অ্যাপগুলোর মধ্যে ${fmtBn(d.limitedAppsExceeded)}টির দৈনিক সীমা আজ অতিক্রম হয়েছে।")
            }
        }

        return parts.joinToString(" ")
    }

    private fun buildBehavioralInsightBn(c: Context, r: AnalyzedReport, seed: Int): String {
        val hasPeak = r.peakRiskHour >= 0 && r.peakRiskCount > 0
        val peakHint = if (hasPeak) {
            val hr = fmtHourBn(r.peakRiskHour)
            when (r.riskWindow) {
                RiskWindow.LATE_NIGHT ->
                    "বিশ্লেষণে দেখা গেছে $hr নাগাদ সবচেয়ে বেশি ঝুঁকি তৈরি হয়েছিল—একাকী রাতই ফিতনার সবচেয়ে দুর্বল সময়।"
                RiskWindow.AFTERNOON ->
                    "দুপুরের অবসর বা একঘেয়েমি সময়ে ($hr) আজ সবচেয়ে বেশি প্রলোভনের ধাক্কা এসেছিল।"
                RiskWindow.EVENING ->
                    "সন্ধ্যা ও কাজের বিরতিতে ($hr) স্ক্রিন ব্যবহারের চাপ তুলনামূলক বেশি দেখা গেছে।"
                else ->
                    "$hr দিকে সবচেয়ে বেশি (${fmtBn(r.peakRiskCount)}টি) ব্লক ধরা পড়েছে।"
            }
        } else ""

        val tip = when (r.archetype) {
            DayArchetype.SHIELD_WARNING ->
                "করণীয়: ঘুমোতে যাওয়ার আগে অ্যাপের Settings বা Setup থেকে বন্ধ থাকা পারমিশনটি এখনই অন করে দিন।"
            DayArchetype.RELAPSE_RECOVERY ->
                pickFresh(
                    c, "tip_bn_relapse",
                    listOf(
                        "আগামীকালের কৌশল: যে অ্যাপ বা ওয়েবসাইট থেকে স্খলন ঘটেছে, সেটিতে ১-২ দিনের জন্য কঠোর টাইম লিমিট বা ব্লক বসিয়ে দিন।",
                        "আগামীকালের কৌশল: দুই রাকাত তওবার নামাজ পড়ে নিন এবং অন্তত ঘুমানোর ৩০ মিনিট আগে ফোন হাতের নাগালের বাইরে রাখুন।"
                    ),
                    seed
                )
            DayArchetype.LATE_NIGHT_PATTERN ->
                pickFresh(
                    c, "tip_bn_night",
                    listOf(
                        "আগামীকালের পরামর্শ: এশার পর চার্জারটি বিছানা থেকে একটু দূরে লাগান—ফোন হাতে না থাকলে ৯০% বিপদ এমনিতেই কেটে যায়।",
                        "আগামীকালের পরামর্শ: রাত ১০টার পর অপ্রয়োজনীয় ব্রাউজিং এড়াতে বই বা অফলাইন জিকিরে সময় বদলে নিন।"
                    ),
                    seed
                )
            DayArchetype.REELS_BATTLE ->
                pickFresh(
                    c, "tip_bn_reels",
                    listOf(
                        "পরবর্তী পদক্ষেপ: ছোট ভিডিওর লোভ কাটতে সোশ্যাল মিডিয়া অ্যাপে ১৫–২০ মিনিটের দৈনিক টাইমার সেট করে রাখুন।",
                        "পরবর্তী পদক্ষেপ: একঘেয়ে লাগলে স্ক্রল না করে ৫ মিনিট হাঁটুন বা এক গ্লাস পানি পান করুন—রিলসের টান মুহূর্তেই কমে যাবে।"
                    ),
                    seed
                )
            DayArchetype.WEB_SEARCH_BATTLE ->
                pickFresh(
                    c, "tip_bn_web",
                    listOf(
                        "সতর্কতা টিপস: অকারণে একা ব্রাউজার খোলা রাখবেন না; প্রয়োজনীয় কাজ শেষ হলেই ট্যাব বন্ধ করে দিন।",
                        "সতর্কতা টিপস: সেফ-সার্চ সবসময় চালু রাখতে অ্যাপের ডিএনএস ও ফিল্টার সেটিংস অপরিবর্তিত রাখুন।"
                    ),
                    seed
                )
            DayArchetype.ZERO_TRIGGER_VICTORY, DayArchetype.STRONG_COMEBACK ->
                pickFresh(
                    c, "tip_bn_keep",
                    listOf(
                        "ধরে রাখার সূত্র: আজ যে রুটিন আপনাকে শান্ত ও নিরাপদ রেখেছে, আগামীকালও ঠিক সেটিই অনুসরণ করুন।",
                        "পরবর্তী ধাপ: অতিরিক্ত আত্মবিশ্বাসী হয়ে গার্ড শিথিল করবেন না—বরং সুস্থ বিনোদন ও ইবাদতে সময় ভরে রাখুন।"
                    ),
                    seed
                )
            else ->
                pickFresh(
                    c, "tip_bn_gen",
                    listOf(
                        "আগামীকালের ছোট লক্ষ্য: যে অ্যাপে আজ বেশি সময় গেছে, সেটির নোটিফিকেশন কমিয়ে দিন যাতে অকারণে মনোযোগ না ভাঙে।",
                        "রাতের অভ্যাস: ঘুমানোর আগে ফোনের স্ক্রিন নয়, বরং শেষ ১০ মিনিট আল্লাহর কাছে কল্যাণ কামনা করে দিন শেষ করুন।"
                    ),
                    seed
                )
        }

        return listOf(peakHint, tip).filter { it.isNotBlank() }.joinToString(" ")
    }

    private fun buildStreakAndGoalBn(c: Context, r: AnalyzedReport, seed: Int): String {
        val d = r.data
        val streakText = if (d.currentStreak > 0) {
            val milestoneExtra = when {
                r.daysToMilestone == 0 -> "— চমৎকার মাইলফলক!"
                r.daysToMilestone in 1..3 -> "(${fmtBn(r.nextMilestoneDays)} দিনের লক্ষ্যে আর ${fmtBn(r.daysToMilestone)} দিন বাকি)"
                d.longestStreak > d.currentStreak -> "(আপনার ব্যক্তিগত রেকর্ড ${fmtBn(d.longestStreak)} দিন)"
                else -> "(নতুন ব্যক্তিগত রেকর্ডের পথে!)"
            }
            "বর্তমান স্ট্রিক: ${fmtBn(d.currentStreak)} দিন$milestoneExtra।"
        } else {
            "আজই নতুন ধারাবাহিকতা গড়ার প্রথম দিন—অ্যাপ খুলে স্ট্রিক চালু করে নিতে পারেন।"
        }

        val goalText = if (d.activeGoalName.isNotBlank()) {
            "লক্ষ্য \"${d.activeGoalName}\": ${fmtBn(d.activeGoalPct)}% সম্পন্ন।"
        } else ""

        return streakText + goalText
    }

    private fun pickSpiritualAnchorBn(c: Context, r: AnalyzedReport, seed: Int): String {
        val bank = when (r.archetype) {
            DayArchetype.RELAPSE_RECOVERY -> listOf(
                "হে আমার বান্দারা, যারা নিজেদের ওপর জুলুম করেছ—আল্লাহর রহমত থেকে নিরাশ হয়ো না। — সূরা আয-যুমার: ৫৩",
                "প্রত্যেক আদম সন্তানই ভুল করে, আর ভুলকারীদের মধ্যে উত্তম হলো যারা তওবা করে ফিরে আসে। — তিরমিযী",
                "আগামীকাল নতুন এক ভোর নিয়ে আসছে। আপনার দ্বীন, আপনার ঢাল"
            )
            DayArchetype.FIERCE_BATTLE_SURVIVED, DayArchetype.REELS_BATTLE, DayArchetype.WEB_SEARCH_BATTLE -> listOf(
                "যে ব্যক্তি আল্লাহর ভয়ে নিজের প্রবৃত্তিকে দমন করে, জান্নাতই হবে তার ঠিকানা। — সূরা আন-নাযিআত: ৪০-৪১",
                "প্রকৃত শক্তিশালী সে নয় যে কুস্তিতে জয়ী হয়; বরং যে ক্রোধ ও নফসের প্ররোচনায় নিজেকে সামলে রাখে। — সহীহ বুখারী",
                "আপনি যতবার চোখ ফিরিয়ে নেন, আল্লাহর কাছে তার মূল্য অনেক বড়। অটল থাকুন"
            )
            DayArchetype.ZERO_TRIGGER_VICTORY, DayArchetype.STRONG_COMEBACK, DayArchetype.MILESTONE_MOMENTUM -> listOf(
                "তোমরা যদি কৃতজ্ঞতা প্রকাশ করো, তবে আমি অবশ্যই তোমাদের নিয়ামত বাড়িয়ে দেব। — সূরা ইবরাহীম: ৭",
                "যে ব্যক্তি আল্লাহর সন্তুষ্টির জন্য কোনো হারাম বর্জন করে, আল্লাহ তাকে তার চেয়ে উত্তম কিছু দান করেন। — মুসনাদে আহমাদ",
                "এই নির্মলতা হৃদয়ের প্রশান্তি বাড়িয়ে দিক—শুকরিয়া আদায় করে ঘুমাতে যান"
            )
            DayArchetype.LATE_NIGHT_PATTERN -> listOf(
                "নিশ্চয়ই তিনি চোখের খিয়ানত এবং অন্তরে যা গোপন থাকে সবই জানেন। — সূরা গাফির: ১৯",
                "নির্জন রাতে আল্লাহকে ভয় করাই খাঁটি মুমিনের পরিচয়। নিরাপদ ঘুমের দোয়া পড়ে ঘুমান"
            )
            else -> {
                // Also pull from user's Inspirational_message.txt periodically so existing quotes blend smoothly
                loadAssetInspirationalBn(c, seed) ?: listOf(
                    "দৃষ্টিকে সংযত রাখো ও লজ্জাস্থানের হিফাজত করো—এটাই তোমাদের জন্য অধিকতর পবিত্র। — সূরা আন-নূর: ৩০",
                    "যে ব্যক্তি নিজের জিহ্বা ও চরিত্রের হিফাজতের জিম্মাদার হবে, আমি তার জান্নাতের জিম্মাদার হবো। — সহীহ বুখারী",
                    "প্রতিটি নিরাপদ রাত হৃদয়কে আলোকিত করে। আপনার দ্বীন, আপনার ঢাল"
                )
            }
        }
        return pickFresh(c, "anchor_bn_${r.archetype.name}", bank, seed)
    }

    private fun loadAssetInspirationalBn(c: Context, seed: Int): List<String>? {
        return try {
            val lines = c.assets.open("Inspirational_message.txt").bufferedReader().use { r ->
                r.lineSequence()
                    .filter { it.contains("|||") }
                    .take(1500)
                    .toList()
            }
            if (lines.isEmpty()) return null
            val sample = mutableListOf<String>()
            val start = kotlin.math.abs(seed) % lines.size
            for (i in 0 until minOf(6, lines.size)) {
                val raw = lines[(start + i * 7) % lines.size]
                val parts = raw.split("|||")
                if (parts.size >= 2 && parts[0].trim().length in 12..180) {
                    sample.add("${parts[0].trim()}")
                }
            }
            sample.ifEmpty { null }
        } catch (_: Exception) {
            null
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // ENGLISH COMPOSER
    // ══════════════════════════════════════════════════════════════════════════

    private fun buildTitleEn(c: Context, r: AnalyzedReport, seed: Int): String {
        val d = r.data
        val pool = when (r.archetype) {
            DayArchetype.SHIELD_WARNING -> listOf(
                "Shield Check Needed — 9 PM Review",
                "Alert: A protection permission is currently off",
                "Evening Brief: Restore full protection"
            )
            DayArchetype.RELAPSE_RECOVERY -> listOf(
                "A Fresh Mercy Tonight — Daily Reflection",
                "Stumbling isn't the end — Tonight's Reset",
                "9 PM Check-In: Pick yourself back up"
            )
            DayArchetype.ZERO_TRIGGER_VICTORY -> listOf(
                "Zero Triggers Today! (${d.currentStreak}d Streak)",
                "Clean Eyes, Quiet Mind — Evening Summary",
                "Untouched by Temptation — Today's Report"
            )
            DayArchetype.FIERCE_BATTLE_SURVIVED -> listOf(
                "Held Firm Through ${d.blockedContentEvents} Tests Today",
                "Heavy Pressure, Zero Surrender — Night Review",
                "Your Shield Stood Strong Under Pressure"
            )
            DayArchetype.STRONG_COMEBACK -> listOf(
                "Strong Comeback! Noticeable Shift Today",
                "Taking Control Back — Evening Insights",
                "Clear Progress Since Yesterday"
            )
            DayArchetype.LATE_NIGHT_PATTERN -> listOf(
                "Late-Night Risk Pattern Spotted",
                "Evening Insight: Guarding Your Quiet Hours",
                "Nightly Check-In: Tomorrow's Game Plan"
            )
            DayArchetype.REELS_BATTLE -> listOf(
                "Reels & Short-Video Battle — Evening Report",
                "Staying Out of the Scroll Trap Today",
                "How Your Reels Shield Performed Today"
            )
            DayArchetype.WEB_SEARCH_BATTLE -> listOf(
                "Web & Search Protection Recap",
                "Safe Browsing Summary — 9 PM Check-In",
                "Guarding Your Screen Online Today"
            )
            DayArchetype.MILESTONE_MOMENTUM -> listOf(
                "Day ${d.currentStreak} Milestone Check-In",
                "Discipline in Motion — ${d.currentStreak} Days Clean",
                "Momentum Check: ${d.currentStreak} Days & Counting"
            )
            DayArchetype.STEADY_DISCIPLINE -> {
                if (r.isFriday) listOf(
                    "Jumu'ah Evening Reflection — Islamic Guard",
                    "Blessed Friday Night — Digital Habits Brief"
                ) else listOf(
                    "9 PM Daily Reflection — Islamic Guard",
                    "Your Daily Digital Discipline Brief",
                    "Quiet Closing Note for Tonight"
                )
            }
        }
        return pickFresh(c, "title_en_${r.archetype.name}", pool, seed)
    }

    private fun buildBodyEn(c: Context, r: AnalyzedReport, seed: Int): String {
        val d = r.data
        val cmp = r.comparison
        val sb = StringBuilder()

        val greet = pickFresh(
            c, "greet_en",
            listOf(
                "Assalamu Alaikum.",
                "Assalamu Alaikum at 9 PM.",
                "Peace be upon you tonight.",
                "As the day winds down, Assalamu Alaikum."
            ),
            seed
        )

        val open = when (r.archetype) {
            DayArchetype.SHIELD_WARNING ->
                "Heads up: ${r.criticalIssues.joinToString(", ")} appeared inactive today, leaving a gap in your defense that should be restored before bedtime."
            DayArchetype.RELAPSE_RECOVERY -> pickFresh(
                c, "open_en_relapse",
                listOf(
                    "Your streak reset today, and that stings—yet one slip never erases the sincerity of your effort or your ability to begin again right now.",
                    "Even when you fall, returning immediately with repentance is what separates true believers from those who give up."
                ),
                seed
            )
            DayArchetype.ZERO_TRIGGER_VICTORY -> pickFresh(
                c, "open_en_zero",
                listOf(
                    "Alhamdulillah, not a single harmful trigger had to be blocked today—meaning your own vigilance led the way.",
                    "A remarkably peaceful day: zero blocks fired because you stayed intentional from morning until tonight."
                ),
                seed
            )
            DayArchetype.FIERCE_BATTLE_SURVIVED -> pickFresh(
                c, "open_en_fierce",
                listOf(
                    "Today brought ${d.blockedContentEvents} real tests, and you didn't cave in—your shield caught every wave while your resolve held steady.",
                    "Surviving a high-pressure day with ${d.blockedContentEvents} blocked triggers takes real grit. Be grateful your guard held the line."
                ),
                seed
            )
            DayArchetype.STRONG_COMEBACK -> pickFresh(
                c, "open_en_comeback",
                listOf(
                    "The numbers show a clear turnaround from yesterday—you dialed back screen pull and reclaimed your focus today.",
                    "A solid bounce-back day, Alhamdulillah. Today's trend moved sharply in a healthier direction."
                ),
                seed
            )
            DayArchetype.LATE_NIGHT_PATTERN ->
                "Your day looked fairly steady overall, though temptation activity noticeably clustered during late hours."
            DayArchetype.REELS_BATTLE ->
                "Short-video loops pulled hard for your attention today, and the Reels blocker stepped in repeatedly to protect your focus."
            DayArchetype.WEB_SEARCH_BATTLE ->
                "Browser and search shields worked overtime today, intercepting risky pages and queries before they could pull you in."
            DayArchetype.MILESTONE_MOMENTUM ->
                if (r.daysToMilestone == 0)
                    "MashaAllah, you reached a ${d.currentStreak}-day milestone today—consistency is quietly reshaping your habits."
                else
                    "You are ${d.currentStreak} days strong, just ${r.daysToMilestone} day(s) away from the ${r.nextMilestoneDays}-day mark!"
            DayArchetype.STEADY_DISCIPLINE ->
                if (r.isFriday) "As this blessed Jumu'ah concludes, here is a calm, honest snapshot of how you guarded your heart and time today."
                else pickFresh(
                    c, "open_en_steady",
                    listOf(
                        "Another steady day in the books—small, disciplined choices tonight compound into lasting strength.",
                        "Here is how your digital discipline unfolded from morning till 9 PM."
                    ),
                    seed
                )
        }
        sb.append(greet).append(" ").append(open).append("\n\n")

        // Stage 2: Metrics narrative
        val parts = mutableListOf<String>()
        if (d.usageStatsOn && d.screenTimeMinutes > 0) {
            val dur = fmtDurationEn(d.screenTimeMinutes)
            val delta = when {
                cmp != null && cmp.screenTimeChangeMinutes <= -10 ->
                    "(${fmtDurationEn(-cmp.screenTimeChangeMinutes)} less than yesterday)"
                cmp != null && cmp.screenTimeChangeMinutes >= 15 ->
                    "(+${fmtDurationEn(cmp.screenTimeChangeMinutes)} more than yesterday)"
                else -> ""
            }
            val topApp = if (d.topUsedAppLabel.isNotBlank() && d.topUsedAppMinutes >= 10) {
                ", led by ${d.topUsedAppLabel} (${fmtDurationEn(d.topUsedAppMinutes)})"
            } else ""
            parts.add("Screen time totaled $dur$delta$topApp.")
        }
        if (d.blockedContentEvents > 0) {
            val cats = d.categoryCounts.entries.sortedByDescending { it.value }.take(3)
                .joinToString(", ") { "${catLabelEn(it.key)}: ${it.value}" }
            val catStr = if (cats.isNotBlank()) "($cats)" else ""
            parts.add("Islamic Guard stopped ${d.blockedContentEvents} trigger(s)$catStr.")
        } else {
            parts.add("Zero harmful events were triggered today.")
        }
        if (d.limitedAppsCount > 0) {
            parts.add(
                if (d.limitedAppsExceeded == 0) "All ${d.limitedAppsCount} timed apps stayed within limits."
                else "${d.limitedAppsExceeded} of ${d.limitedAppsCount} timed apps hit their daily limit."
            )
        }
        sb.append(parts.joinToString(" ")).append("\n\n")

        // Stage 3: Peak & Tip
        val peakStr = if (r.peakRiskHour >= 0 && r.peakRiskCount > 0) {
            "Peak activity clustered around ${fmtHourEn(r.peakRiskHour)}."
        } else ""
        val tipEn = when (r.archetype) {
            DayArchetype.SHIELD_WARNING -> "Action tonight: Re-enable the disabled permission in Setup before sleeping."
            DayArchetype.LATE_NIGHT_PATTERN -> "Tip for tomorrow: Charge your phone outside arm's reach after Isha."
            DayArchetype.REELS_BATTLE -> "Tip for tomorrow: Put a 15-minute daily timer on social apps so feeds never hook you."
            DayArchetype.RELAPSE_RECOVERY -> "Next step: Treat tonight as Day 0's reset—avoid keeping your browser open when tired."
            else -> "Tomorrow's edge: Keep unnecessary app notifications muted so idle scrolling doesn't start."
        }
        sb.append(peakStr).append(tipEn).append("\n\n")

        // Stage 4: Streak + Spiritual closing
        val streakEn = if (d.currentStreak > 0) "Streak: ${d.currentStreak} day(s) (Best: ${d.longestStreak}d)" else "Ready to start a fresh streak tomorrow"
        val goalEn = if (d.activeGoalName.isNotBlank()) "· Goal \"${d.activeGoalName}\": ${d.activeGoalPct}%" else ""
        val quoteEn = when (r.archetype) {
            DayArchetype.RELAPSE_RECOVERY -> "“Do not despair of the mercy of Allah.” (Qur'an 39:53)"
            DayArchetype.ZERO_TRIGGER_VICTORY -> "“If you are grateful, I will surely increase you.” (Qur'an 14:7)"
            else -> "“Tell the believing men to lower their gaze and guard their modesty.” (Qur'an 24:30)"
        }
        sb.append(streakEn).append(goalEn).append("\n").append(quoteEn)

        return sb.toString().trim()
    }

    // ══════════════════════════════════════════════════════════════════════════
    // HINDI COMPOSER (Clean contextual output when LANG_HI is selected)
    // ══════════════════════════════════════════════════════════════════════════

    private fun buildTitleHi(c: Context, r: AnalyzedReport, seed: Int): String = when (r.archetype) {
        DayArchetype.SHIELD_WARNING -> "सुरक्षा जांच आवश्यक — रात 9 बजे की रिपोर्ट"
        DayArchetype.RELAPSE_RECOVERY -> "नई शुरुआत का समय — आज की समीक्षा"
        DayArchetype.ZERO_TRIGGER_VICTORY -> "बिल्कुल साफ दिन! (${r.data.currentStreak} दिन स्ट्रीक)"
        DayArchetype.FIERCE_BATTLE_SURVIVED -> "${r.data.blockedContentEvents} प्रलोभनों पर विजय — आज की रिपोर्ट"
        else -> "रात 9 बजे की दैनिक रिपोर्ट — इस्लामिक गार्ड"
    }

    private fun buildBodyHi(c: Context, r: AnalyzedReport, seed: Int): String {
        val d = r.data
        val screenPart = if (d.screenTimeMinutes > 0) "आज आपका कुल स्क्रीन टाइम ${d.screenTimeMinutes} मिनट रहा।" else ""
        val blockPart = if (d.blockedContentEvents > 0) {
            "दिन भर में ${d.blockedContentEvents} नुकसानदेह चीजों को समय पर ब्लॉक किया गया।"
        } else {
            "अल्हम्दुलिल्लाह, आज कोई नुकसानदेह सामग्री ब्लॉक करने की जरूरत नहीं पड़ी।"
        }
        val peakPart = if (r.peakRiskHour >= 0) "सबसे ज्यादा जोखिम ${r.peakRiskHour}:00 बजे के आसपास दिखा।" else ""
        val tipPart = when (r.archetype) {
            DayArchetype.LATE_NIGHT_PATTERN -> "सलाह: रात को सोने से पहले फोन बिस्तर से दूर रखें।"
            DayArchetype.RELAPSE_RECOVERY -> "हिम्मत न हारें: सच्ची तौबा के साथ अभी से नई शुरुआत करें।"
            else -> "कल के लिए लक्ष्य: बेवजह स्क्रॉलिंग से बचें और समय की कद्र करें।"
        }
        return "अस्सलामु अलैकुम,\n\n$screenPart$blockPart\n\n$peakPart$tipPart\n\nस्ट्रीक: ${d.currentStreak} दिन (सर्वश्रेष्ठ: ${d.longestStreak} दिन)\nआपका दीन, आपकी ढाल"
    }
}
