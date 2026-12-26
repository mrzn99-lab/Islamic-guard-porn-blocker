/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class PrivacyActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_privacy)

        val bn = LanguageManager.isBangla(this)

        findViewById<TextView>(R.id.tvTitle).text =
            if (bn) "স্বাগতম" else "Welcome"

        findViewById<TextView>(R.id.tvPrivacy).text = if (bn) """
গোপনীয়তা নীতি

১. আমরা আপনার কোনো ব্যক্তিগত তথ্য সংগ্রহ করি না।
২. আপনার ছবি, ভিডিও, মেসেজ — কোনো ডেটা কোথাও পাঠানো হয় না।
৩. সব প্রসেসিং আপনার ডিভাইসেই হয়।
৪. কোনো ইন্টারনেট সংযোগ প্রয়োজন নেই।
৫. কোনো থার্ড-পার্টি SDK বা ট্র্যাকার নেই।
        """.trim() else """
Privacy Policy

1. We do not collect any personal information.
2. Your photos, videos, messages — no data is ever sent anywhere.
3. All processing happens on your device.
4. No internet connection is required.
5. No third-party SDK or trackers.
        """.trim()

        findViewById<TextView>(R.id.tvBenefits).text = if (bn) """
সুবিধা

• সম্পূর্ণ অফলাইন — ডেটা চুরির ভয় নেই
• On-Device AI — দ্রুত ও নির্ভুল
• ইসলামিক রিমাইন্ডার — কুরআনের আয়াত
• Iron Will — অভ্যাস গড়ার ট্র্যাকার
• ফ্রি — কোনো বিজ্ঞাপন নেই
• ৩টি সুরক্ষা মোড — নিজের মতো বেছে নিন
        """.trim() else """
Benefits

• Fully offline — no data leak risk
• On-Device AI — fast and accurate
• Islamic reminders — verses
• Iron Will — habit-building tracker
• Free — no ads
• 3 protection modes — choose yours
        """.trim()

        findViewById<TextView>(R.id.tvDrawbacks).text = if (bn) """
অসুবিধা

• Android 11+ প্রয়োজন
• ব্রাউজারে ১০০% ব্লক করা সম্ভব নয়
• কিছু অ্যাপে স্ক্রিন ক্যাপচার ব্লকড
• সঠিক threshold টিউনিং লাগতে পারে
        """.trim() else """
Drawbacks

• Requires Android 11+
• 100% blocking in browsers is not possible
• Some apps block screen capture
• Correct threshold tuning may be needed
        """.trim()

        findViewById<TextView>(R.id.tvTerms).text = if (bn) """
ব্যবহার বিধি

১. এই অ্যাপটি শুধু ব্যক্তিগত সুরক্ষার জন্য।
২. অন্যের ডিভাইসে জোরপূর্বক ইনস্টল করা যাবে না।
৩. অ্যাপটি ব্যবহার করে অন্যের গোপনীয়তা লঙ্ঘন করা যাবে না।
৪. কোনো বাণিজ্যিক ব্যবহার নিষিদ্ধ।
৫. ব্যবহারকারী নিজেই এর দায়ভার বহন করবেন।

  •••Strengthen Your Mind•••
        """.trim() else """
Terms of Use

1. This app is for personal protection only.
2. Do not install forcefully on someone else's device.
3. Do not use it to violate others' privacy.
4. Any commercial use is prohibited.
5. The user takes full responsibility.
        """.trim()

        findViewById<View>(R.id.btnContinue).setOnClickListener {
            // ★ Privacy শেষে Mode Selection এ যাবে (যদি সিলেক্ট না করা থাকে)
            val next = if (!ModeManager.isSelected(this)) {
                ModeSelectionActivity::class.java
            } else {
                SetupActivity::class.java
            }
            startActivity(Intent(this, next))
            finish()
        }
    }
}
