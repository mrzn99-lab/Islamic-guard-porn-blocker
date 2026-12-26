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
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity

class LanguageSelectionActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_language_selection)

        findViewById<LinearLayout>(R.id.cardBangla).setOnClickListener {
            LanguageManager.setLanguage(this, LanguageManager.LANG_BN)
            goNext()
        }
        findViewById<LinearLayout>(R.id.cardEnglish).setOnClickListener {
            LanguageManager.setLanguage(this, LanguageManager.LANG_EN)
            goNext()
        }
    }

    private fun goNext() {
        startActivity(Intent(this, PrivacyActivity::class.java))
        finish()
    }
}
