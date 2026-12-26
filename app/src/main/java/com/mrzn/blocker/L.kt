/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context

object L {

    fun s(ctx: Context, key: String): String {
        val bn = LanguageManager.isBangla(ctx)
        return if (bn) bnMap[key] ?: enMap[key] ?: key
               else enMap[key] ?: bnMap[key] ?: key
    }

    private val enMap = mapOf(
        "setup_title" to "Setup",
        "setup_subtitle" to "Complete all steps to activate protection",
        "step_admin" to "Activate Device Admin",
        "step_admin_desc" to "Prevents easy uninstall",
        "step_device_owner" to "Setup Device Owner (ADB)",
        "step_device_owner_desc" to "Maximum protection",
        "step_usage" to "Grant Usage Access",
        "step_usage_desc" to "Detect active apps",
        "step_access" to "Enable Accessibility",
        "step_access_desc" to "Enables content scanning",
        "step_battery" to "Battery Unrestricted",
        "step_battery_desc" to "Prevents service auto-off",
        "step_autostart" to "Enable Auto-Start",
        "step_autostart_desc" to "Brand-specific setting",
        "previous" to "PREVIOUS",
        "next" to "NEXT",
        "skip" to "Skip for now",
        "exit_setup_title" to "Exit Setup?",
        "exit_setup_msg" to "Protection will not activate if you exit.",
        "exit" to "Exit",
        "stay" to "Stay",
        "start_protection" to "START PROTECTION",
        "complete_first" to "Complete all steps first",
        "privacy_title" to "Welcome",
        "continue" to "I AGREE — CONTINUE",
        "restricted_title" to "Enable Restricted Settings",
        "restricted_msg" to "Android 13+ blocks Accessibility for sideloaded apps.\n\nSteps:\n1. Settings > Apps > Islamic Guard\n2. Top-right menu (3 dots)\n3. Select 'Allow restricted settings'\n4. Return and enable Accessibility\n\nNow it will work.",
        "open_app_info" to "Open App Info",
        "close" to "Close",
        "mode_title" to "Choose Protection Level",
        "mode_subtitle" to "Choose your protection level",
        "mode_easy" to "Easy Mode",
        "mode_hard" to "Hard Mode",
        "mode_extra" to "Extra Hard Mode",
        "mode_warning" to "You can upgrade anytime, but cannot downgrade",
        "select" to "Select",
        "go_back" to "Go Back",
        "cancel" to "Cancel",

        "dns_title" to "DNS Filter",
        "dns_subtitle" to "Blocks adult & malware sites at network level",
        "dns_status" to "Current Status",
        "dns_hostname_header" to "SAFE DNS HOSTNAME",
        "dns_howto_header" to "HOW TO ENABLE",
        "dns_copy" to "COPY",
        "dns_open" to "OPEN PRIVATE DNS",
        "dns_refresh" to "↻ REFRESH STATUS",
        "dns_note" to "Note: This works on all Android 11+ phones — Samsung, Xiaomi, Realme, Oppo, Vivo, Infinix, Tecno, OnePlus, Pixel.",
        "dns_copied" to "Hostname copied. Now paste in Private DNS.",
        "dns_open_fail" to "Open Settings → Network → Private DNS manually",
        "dns_refreshed" to "Status refreshed",
        "dns_on" to "ON ✓",
        "dns_off" to "OFF",
        "dns_howto_text" to "1. Tap 'COPY' button above\n\n2. Tap 'OPEN PRIVATE DNS' below\n\n3. Select 'Private DNS provider hostname'\n\n4. Paste the copied hostname\n\n5. Tap 'Save'\n\n✓ All apps (including browsers) will auto-block",
        "dns_open_dialog_title" to "Open Private DNS Settings",
        "dns_open_dialog_msg" to "Opening Private DNS settings is not directly supported on all phones. Select your brand below, or open Settings manually:\n\nSettings → Network & internet → Private DNS\n\nFor Samsung: Settings → Connections → More connection settings → Private DNS\n\nFor Xiaomi: Settings → Connection & sharing → Private DNS"
    )

    private val bnMap = mapOf(
        "setup_title" to "সেটআপ",
        "setup_subtitle" to "সুরক্ষা সক্রিয় করতে সব ধাপ সম্পন্ন করুন",
        "step_admin" to "ডিভাইস অ্যাডমিন চালু করুন",
        "step_admin_desc" to "সহজে আনইনস্টল ঠেকায়",
        "step_device_owner" to "ডিভাইস ওনার সেটআপ (ADB)",
        "step_device_owner_desc" to "সর্বোচ্চ সুরক্ষা",
        "step_usage" to "ইউসেজ অ্যাক্সেস দিন",
        "step_usage_desc" to "সক্রিয় অ্যাপ শনাক্ত করে",
        "step_access" to "অ্যাক্সেসিবিলিটি চালু করুন",
        "step_access_desc" to "কন্টেন্ট স্ক্যান চালু করে",
        "step_battery" to "ব্যাটারি আনরেস্ট্রিক্টেড",
        "step_battery_desc" to "সার্ভিস বন্ধ হওয়া ঠেকায়",
        "step_autostart" to "অটো-স্টার্ট চালু করুন",
        "step_autostart_desc" to "ব্র্যান্ড অনুযায়ী সেটিং",
        "previous" to "পূর্ববর্তী",
        "next" to "পরবর্তী",
        "skip" to "এখন স্কিপ করুন",
        "exit_setup_title" to "সেটআপ থেকে বের হবেন?",
        "exit_setup_msg" to "বের হলে সুরক্ষা সক্রিয় হবে না।",
        "exit" to "বের হন",
        "stay" to "থাকুন",
        "start_protection" to "সুরক্ষা চালু করুন",
        "complete_first" to "আগে সব ধাপ সম্পন্ন করুন",
        "privacy_title" to "স্বাগতম",
        "continue" to "সম্মত — চালিয়ে যান",
        "restricted_title" to "রেস্ট্রিক্টেড সেটিংস চালু করুন",
        "restricted_msg" to "Android 13+ এ sideload করা অ্যাপের Accessibility ব্লক থাকে।\n\nধাপ:\n১. Settings > Apps > Islamic Guard\n২. উপরে ডানে ৩-ডট মেনু\n৩. 'Allow restricted settings' সিলেক্ট করুন\n৪. ফিরে এসে Accessibility চালু করুন\n\nএবার কাজ করবে।",
        "open_app_info" to "অ্যাপ ইনফো খুলুন",
        "close" to "বন্ধ করুন",
        "mode_title" to "সুরক্ষার মাত্রা বেছে নিন",
        "mode_subtitle" to "আপনার প্রয়োজন অনুযায়ী মোড নির্বাচন করুন",
        "mode_easy" to "সহজ মোড",
        "mode_hard" to "হার্ড মোড",
        "mode_extra" to "এক্সট্রা হার্ড মোড",
        "mode_warning" to "যেকোনো সময় আপগ্রেড করতে পারবেন, ডাউনগ্রেড নয়",
        "select" to "নির্বাচন",
        "go_back" to "ফিরে যান",
        "cancel" to "বাতিল",

        "dns_title" to "ডিএনএস ফিল্টার",
        "dns_subtitle" to "নেটওয়ার্ক লেভেলে খারাপ সাইট ব্লক করে",
        "dns_status" to "বর্তমান অবস্থা",
        "dns_hostname_header" to "সেফ ডিএনএস হোস্টনেম",
        "dns_howto_header" to "কীভাবে চালু করবেন",
        "dns_copy" to "কপি",
        "dns_open" to "প্রাইভেট ডিএনএস খুলুন",
        "dns_refresh" to "↻ অবস্থা রিফ্রেশ",
        "dns_note" to "নোট: এটি Android 11+ এর সব ফোনে কাজ করে — Samsung, Xiaomi, Realme, Oppo, Vivo, Infinix, Tecno, OnePlus, Pixel।",
        "dns_copied" to "হোস্টনেম কপি হয়েছে। এখন Private DNS এ পেস্ট করুন।",
        "dns_open_fail" to "Settings → Network → Private DNS manually খুলুন",
        "dns_refreshed" to "অবস্থা আপডেট হয়েছে",
        "dns_on" to "চালু ✓",
        "dns_off" to "বন্ধ",
        "dns_howto_text" to "১. উপরের 'কপি' button tap করুন\n\n২. নিচের 'প্রাইভেট ডিএনএস খুলুন' tap করুন\n\n৩. 'Private DNS provider hostname' সিলেক্ট করুন\n\n৪. Copy করা hostname পেস্ট করুন\n\n৫. 'Save' tap করুন\n\n✓ সব app (ব্রাউজার সহ) auto-block হবে",
        "dns_open_dialog_title" to "প্রাইভেট ডিএনএস সেটিংস খুলুন",
        "dns_open_dialog_msg" to "সব ফোনে সরাসরি Private DNS সেটিংস খোলা যায় না। নিচে আপনার ফোনের ব্র্যান্ড অনুযায়ী path দেখে manually খুলুন:\n\nSettings → Network & internet → Private DNS\n\nSamsung: Settings → Connections → More connection settings → Private DNS\n\nXiaomi: Settings → Connection & sharing → Private DNS\n\nRealme/Oppo: Settings → Connection & sharing → Private DNS"
    )
}
