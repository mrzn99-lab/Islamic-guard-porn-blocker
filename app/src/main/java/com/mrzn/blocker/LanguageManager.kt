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

object LanguageManager {

    const val LANG_BN = "bn"
    const val LANG_EN = "en"
    const val LANG_HI = "hi"

    private const val PREF = "mrzn_language"
    private const val KEY_LANG = "current_language"
    private const val KEY_SELECTED = "lang_selected"

    private fun prefs(c: Context): SharedPreferences =
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun getLanguage(c: Context): String =
        prefs(c).getString(KEY_LANG, LANG_BN) ?: LANG_BN

    fun isSelected(c: Context): Boolean =
        prefs(c).getBoolean(KEY_SELECTED, false)

    fun setLanguage(c: Context, lang: String) {
        prefs(c).edit()
            .putString(KEY_LANG, lang)
            .putBoolean(KEY_SELECTED, true)
            .apply()
    }

    fun isBangla(c: Context): Boolean = getLanguage(c) == LANG_BN

    /** অ্যাপের ভাষা অনুযায়ী টেক্সট বাছাই (bn / en / hi) */
    fun pick(c: Context, bn: String, en: String, hi: String = en): String =
        when (getLanguage(c)) { LANG_BN -> bn; LANG_HI -> hi; else -> en }

    fun t(c: Context, key: String): String {
        val lang = getLanguage(c)
        return if (lang == LANG_BN) bn(key) else en(key)
    }

    private fun bn(key: String): String = when (key) {
        "app_name" -> "ইসলামিক গার্ড"
        "choose_language" -> "ভাষা নির্বাচন করুন"
        "choose_mode" -> "সুরক্ষার মাত্রা"
        "choose_mode_sub" -> "আপনার প্রয়োজন অনুযায়ী মোড বেছে নিন"
        "easy_mode" -> "সহজ মোড"
        "hard_mode" -> "হার্ড মোড"
        "extra_hard" -> "এক্সট্রা হার্ড মোড"
        "select" -> "নির্বাচন করুন"
        "upgrade_warning" -> "আপনি যেকোনো সময় আপগ্রেড করতে পারবেন, ডাউনগ্রেড নয়"
        "setup" -> "সেটআপ"
        "accessibility" -> "অ্যাক্সেসিবিলিটি"
        "usage_access" -> "ইউসেজ অ্যাক্সেস"
        "device_admin" -> "ডিভাইস অ্যাডমিন"
        "device_owner" -> "ডিভাইস ওনার"
        "finish" -> "সম্পন্ন করুন"
        "settings" -> "সেটিংস"
        "home" -> "হোম"
        "goals" -> "লক্ষ্য"
        "milestones" -> "মাইলস্টোন"
        "progress" -> "অগ্রগতি"
        else -> key
    }

    private fun en(key: String): String = when (key) {
        "app_name" -> "Islamic Guard"
        "choose_language" -> "Choose Language"
        "choose_mode" -> "Protection Level"
        "choose_mode_sub" -> "Select the mode that suits you"
        "easy_mode" -> "🟢Easy Mode"
        "hard_mode" -> "🟡Hard Mode"
        "extra_hard" -> "🔴Extra Hard Mode"
        "select" -> "Select"
        "upgrade_warning" -> "You can upgrade anytime, but cannot downgrade"
        "setup" -> "Setup"
        "accessibility" -> "Accessibility"
        "usage_access" -> "Usage Access"
        "device_admin" -> "Device Admin"
        "device_owner" -> "Device Owner"
        "finish" -> "Finish"
        "settings" -> "Settings"
        "home" -> "Home"
        "goals" -> "Goals"
        "milestones" -> "Milestones"
        "progress" -> "Progress"
        else -> key
    }

    fun reset(c: Context) {
        prefs(c).edit().clear().apply()
    }
}
