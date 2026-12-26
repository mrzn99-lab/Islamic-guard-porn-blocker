/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.os.Bundle
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class BlockedDetailActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_blocked_detail)

        val index = intent.getIntExtra("index", -1)
        val events = LogStore.all().reversed()
        if (index < 0 || index >= events.size) { finish(); return }
        val e = events[index]

        val iv = findViewById<ImageView>(R.id.ivDetail)
        findViewById<TextView>(R.id.tvTime).text = e.timeStr()
        findViewById<TextView>(R.id.tvScore).text = "Score: %.2f".format(e.score)
        findViewById<TextView>(R.id.tvReason).text = "Reason: ${e.reasons}"
        findViewById<TextView>(R.id.tvPkg).text = "App: ${e.packageName}"

        if (e.thumbnail != null) iv.setImageBitmap(e.thumbnail)
        else iv.setImageResource(android.R.drawable.ic_menu_gallery)

        findViewById<View>(R.id.btnClose)?.setOnClickListener { finish() }

        iv.alpha = 0f
        iv.scaleX = 0.85f
        iv.scaleY = 0.85f
        iv.animate().alpha(1f).scaleX(1f).scaleY(1f)
            .setDuration(400).setInterpolator(DecelerateInterpolator()).start()
    }
}
