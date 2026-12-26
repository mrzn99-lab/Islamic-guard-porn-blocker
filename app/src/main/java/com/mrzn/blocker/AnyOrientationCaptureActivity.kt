/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.os.Bundle
import android.view.animation.Animation
import android.view.animation.AnimationUtils
import com.journeyapps.barcodescanner.CaptureActivity

class AnyOrientationCaptureActivity : CaptureActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            // ZXing CaptureActivity layout-এ স্ক্যান লাইন অ্যানিমেশন যোগ করা
            val scanLine = findViewById<android.view.View>(
                resources.getIdentifier("zxing_viewfinder_view", "id", packageName)
            )
            scanLine?.let {
                val anim = AnimationUtils.loadAnimation(this, android.R.anim.slide_in_left)
                anim.duration = 1500
                anim.repeatMode = Animation.REVERSE
                anim.repeatCount = Animation.INFINITE
                it.startAnimation(anim)
            }
        } catch (_: Exception) {}
    }
}
