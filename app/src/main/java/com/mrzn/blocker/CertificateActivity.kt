/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.DatePickerDialog
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.util.Calendar

/**
 * Interactive Certificate Generator screen.
 * Users customize recipient name, unlocked milestone, achievement date, and EN/BN language,
 * preview the live high-res certificate, save to Gallery, or share via FileProvider.
 */
class CertificateActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_MILESTONE_DAYS = "extra_milestone_days"
    }

    private var ivPreview: ImageView? = null
    private var etName: EditText? = null
    private var tvDateValue: TextView? = null
    private var tvPreviewNote: TextView? = null
    private var chipContainer: LinearLayout? = null
    private var btnLangEn: TextView? = null
    private var btnLangBn: TextView? = null

    private var availableRewards: List<RewardInfo> = emptyList()
    private var selectedReward: RewardInfo? = null
    private var selectedDateMs: Long = System.currentTimeMillis()
    private var certIsBn: Boolean = false
    private var currentBitmap: Bitmap? = null

    private val handler = Handler(Looper.getMainLooper())
    private val regenRunnable = Runnable { regeneratePreview() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        certIsBn = try { LanguageManager.isBangla(this) } catch (_: Exception) { false }

        val all = RewardManager.getAllRewards(this)
        val unlocked = all.filter { it.isUnlocked }
        availableRewards = if (unlocked.isNotEmpty()) unlocked else listOf(all.first())

        val requestedDays = intent.getIntExtra(EXTRA_MILESTONE_DAYS, -1)
        selectedReward = availableRewards.firstOrNull { it.milestone.days == requestedDays }
            ?: availableRewards.last()

        selectedReward?.let { r ->
            selectedDateMs = if (r.unlockedAt > 0L) r.unlockedAt else System.currentTimeMillis()
        }

        val root = buildLayout()
        setContentView(root)
        applyThemeBackground(root)
        renderChips()
        updateLangToggleStyle()
        updateDateLabel()
        regeneratePreview()
    }

    override fun onDestroy() {
        handler.removeCallbacks(regenRunnable)
        ivPreview?.setImageDrawable(null)
        try { currentBitmap?.recycle() } catch (_: Exception) {}
        currentBitmap = null
        super.onDestroy()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun buildLayout(): LinearLayout {
        val uiBn = try { LanguageManager.isBangla(this) } catch (_: Exception) { false }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF050A08.toInt())
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Top Bar (opaque so wallpaper never bleeds through)
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(12))
            setBackgroundColor(0xF208130E.toInt())
        }
        topBar.addView(TextView(this).apply {
            text = "←"
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFF00E676.toInt())
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(0x1E00E676)
                setStroke(dp(1), 0x4400E676)
            }
            setOnClickListener { finish() }
        })
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(14)
            }
        }
        titleCol.addView(TextView(this).apply {
            text = if (uiBn) "সার্টিফিকেট জেনারেটর" else "CERTIFICATE GENERATOR"
            textSize = 17f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFFFFD54F.toInt())
            letterSpacing = 0.08f
        })
        titleCol.addView(TextView(this).apply {
            text = if (uiBn) "নিজের নাম ও অর্জনের তারিখ দিয়ে তৈরি করুন" else "Personalize with your name & date"
            textSize = 11.5f
            setTextColor(0xFF8FA39A.toInt())
        })
        topBar.addView(titleCol)
        root.addView(topBar)

        root.addView(View(this).apply {
            setBackgroundColor(0x3300E676)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
        })

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            isFillViewport = true
            clipToPadding = false
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(28))
        }

        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            topBar.setPadding(dp(16), dp(12) + bars.top, dp(16), dp(12))
            scroll.setPadding(0, 0, 0, bars.bottom)
            insets
        }

        // Live Certificate Preview Frame
        val previewFrame = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(0xFF0A1A13.toInt())
                setStroke(dp(1), 0xAAFFC107.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val preview = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        ivPreview = preview
        previewFrame.addView(preview)
        body.addView(previewFrame)

        // Note if user has 0 unlocked milestones
        val hasUnlocked = RewardManager.getUnlockedCount(this) > 0
        if (!hasUnlocked) {
            tvPreviewNote = TextView(this).apply {
                text = if (uiBn) {
                    "নোট: এটি প্রিভিউ মোড। ১ দিন স্ট্রিক পূর্ণ করলে আসল সার্টিফিকেট আনলক হবে!"
                } else {
                    "Preview mode: complete 1 day streak to officially unlock your first trophy!"
                }
                textSize = 11.5f
                setTextColor(0xFFFFD54F.toInt())
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(8), dp(10), dp(8))
                background = GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    setColor(0x22FFC107)
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(10) }
            }
            body.addView(tvPreviewNote)
        }

        // Form Card
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(0xFF0E1F18.toInt())
                setStroke(dp(1), 0x3300E676)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
        }

        // Recipient Name
        form.addView(makeLabel(if (uiBn) "আপনার নাম" else "RECIPIENT NAME"))
        val nameInput = EditText(this).apply {
            hint = if (uiBn) "সার্টিফিকেটে যে নাম থাকবে" else "Enter your full name"
            setHintTextColor(0xFF5C6F66.toInt())
            setTextColor(Color.WHITE)
            textSize = 15f
            isSingleLine = true
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(0xFF08140F.toInt())
                setStroke(dp(1), 0x5500E676)
            }
            setText(RewardManager.getSavedCertificateName(this@CertificateActivity))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        }
        nameInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val clean = s?.toString().orEmpty()
                RewardManager.saveCertificateName(this@CertificateActivity, clean)
                handler.removeCallbacks(regenRunnable)
                handler.postDelayed(regenRunnable, 180L)
            }
        })
        etName = nameInput
        form.addView(nameInput)

        // Milestone Selector
        form.addView(makeLabel(if (uiBn) "মাইলস্টোন নির্বাচন করুন" else "SELECT MILESTONE"))
        val chipScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        }
        val chips = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        chipContainer = chips
        chipScroll.addView(chips)
        form.addView(chipScroll)

        // Achievement Date Picker
        form.addView(makeLabel(if (uiBn) "অর্জনের তারিখ" else "ACHIEVEMENT DATE"))
        val dateRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(0xFF08140F.toInt())
                setStroke(dp(1), 0x55FFC107)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
            setOnClickListener { openDatePicker() }
        }
        val dateTxt = TextView(this).apply {
            textSize = 14.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        tvDateValue = dateTxt
        dateRow.addView(dateTxt)
        dateRow.addView(TextView(this).apply {
            text = if (uiBn) "পরিবর্তন" else "Change"
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFFFFD54F.toInt())
        })
        form.addView(dateRow)

        // Certificate Language Toggle
        form.addView(makeLabel(if (uiBn) "সার্টিফিকেটের ভাষা" else "CERTIFICATE LANGUAGE"))
        val langRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val bEn = TextView(this).apply {
            text = "English"
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                certIsBn = false
                updateLangToggleStyle()
                updateDateLabel()
                regeneratePreview()
            }
        }
        val bBn = TextView(this).apply {
            text = "বাংলা"
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                certIsBn = true
                updateLangToggleStyle()
                updateDateLabel()
                regeneratePreview()
            }
        }
        btnLangEn = bEn
        btnLangBn = bBn
        langRow.addView(bEn)
        langRow.addView(bBn)
        form.addView(langRow)
        body.addView(form)

        // Save & Share Buttons
        val btnSave = TextView(this).apply {
            text = if (uiBn) "গ্যালারিতে সেভ করুন" else "Save to Gallery"
            textSize = 14.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFF06150E.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xFFFFD54F.toInt(), 0xFFFFB300.toInt())
            ).apply { cornerRadius = dp(14).toFloat() }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(16) }
            setOnClickListener { onSaveClicked(uiBn) }
        }
        body.addView(btnSave)

        val btnShare = TextView(this).apply {
            text = if (uiBn) "সার্টিফিকেট শেয়ার করুন" else "Share Certificate"
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFF00E676.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(13), dp(16), dp(13))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(0x1E00E676)
                setStroke(dp(1), 0xAA00E676.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            setOnClickListener { onShareClicked(uiBn) }
        }
        body.addView(btnShare)

        scroll.addView(body)
        root.addView(scroll)
        return root
    }

    private fun makeLabel(textStr: String): TextView {
        return TextView(this).apply {
            text = textStr
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFF8FA39A.toInt())
            letterSpacing = 0.09f
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
        }
    }

    private fun renderChips() {
        val c = chipContainer ?: return
        c.removeAllViews()
        val uiBn = try { LanguageManager.isBangla(this) } catch (_: Exception) { false }
        availableRewards.forEach { reward ->
            val selected = reward.milestone.days == selectedReward?.milestone?.days
            val chip = TextView(this).apply {
                text = "${reward.milestone.days} ${if (uiBn) "দিন" else "D"}"
                textSize = 12.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(if (selected) 0xFF06150E.toInt() else reward.tier.accentColor)
                setPadding(dp(14), dp(8), dp(14), dp(8))
                background = GradientDrawable().apply {
                    cornerRadius = dp(20).toFloat()
                    if (selected) {
                        setColor(reward.tier.accentColor)
                    } else {
                        setColor(0x18FFFFFF)
                        setStroke(dp(1), reward.tier.accentColor)
                    }
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(8) }
                setOnClickListener {
                    selectedReward = reward
                    selectedDateMs = if (reward.unlockedAt > 0L) reward.unlockedAt else System.currentTimeMillis()
                    renderChips()
                    updateDateLabel()
                    regeneratePreview()
                }
            }
            c.addView(chip)
        }
    }

    private fun updateLangToggleStyle() {
        val apply = { tv: TextView?, active: Boolean ->
            tv?.apply {
                setTextColor(if (active) 0xFF06150E.toInt() else 0xFF9EB5AA.toInt())
                background = GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    if (active) {
                        setColor(0xFF00E676.toInt())
                    } else {
                        setColor(0xFF08140F.toInt())
                        setStroke(dp(1), 0x33FFFFFF)
                    }
                }
            }
        }
        apply(btnLangEn, !certIsBn)
        apply(btnLangBn, certIsBn)
    }

    private fun updateDateLabel() {
        tvDateValue?.text = RewardManager.formatDate(selectedDateMs, certIsBn)
    }

    private fun openDatePicker() {
        val cal = Calendar.getInstance().apply { timeInMillis = selectedDateMs }
        DatePickerDialog(
            this,
            { _, year, month, day ->
                val chosen = Calendar.getInstance().apply {
                    set(year, month, day, 12, 0, 0)
                }
                selectedDateMs = chosen.timeInMillis
                updateDateLabel()
                regeneratePreview()
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun readAppVersion(): String {
        return try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(
                    packageName,
                    android.content.pm.PackageManager.PackageInfoFlags.of(0)
                ).versionName ?: "5.5.1"
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0).versionName ?: "5.5.1"
            }
        } catch (_: Exception) { "5.5.1" }
    }

    private fun regeneratePreview() {
        val reward = selectedReward ?: return
        val name = etName?.text?.toString().orEmpty()
        val dateText = RewardManager.formatDate(selectedDateMs, certIsBn)
        val old = currentBitmap
        val fresh = try {
            CertificateGenerator.generate(
                ctx = this,
                recipientName = name,
                reward = reward,
                achievementDateText = dateText,
                isBn = certIsBn,
                versionLabel = readAppVersion()
            )
        } catch (e: Exception) {
            AppLog.e("CERT", "generate fail: ${e.message}")
            return
        }
        currentBitmap = fresh
        ivPreview?.setImageBitmap(fresh)
        if (old != null && old !== fresh && !old.isRecycled) {
            try { old.recycle() } catch (_: Exception) {}
        }
    }

    private fun onSaveClicked(uiBn: Boolean) {
        val reward = selectedReward ?: return
        regeneratePreview()
        val bmp = currentBitmap ?: return
        val uri = CertificateGenerator.saveToGallery(this, bmp, reward.milestone.days)
        if (uri != null) {
            RewardManager.incrementCertificateCount(this)
            SoundHelper.playCelebrationSound(this)
            Toast.makeText(
                this,
                if (uiBn) "সার্টিফিকেট Pictures/IslamicGuard এ সেভ হয়েছে!" else "Certificate saved to Pictures/IslamicGuard!",
                Toast.LENGTH_LONG
            ).show()
        } else {
            Toast.makeText(
                this,
                if (uiBn) "সেভ করা যায়নি, আবার চেষ্টা করুন।" else "Could not save certificate. Please try again.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun onShareClicked(uiBn: Boolean) {
        val reward = selectedReward ?: return
        regeneratePreview()
        val bmp = currentBitmap ?: return
        val name = etName?.text?.toString()?.trim().orEmpty()
        val caption = if (certIsBn) {
            "আলহামদুলিল্লাহ! ${if (name.isNotBlank()) "$name — " else ""}ইসলামিক গার্ডে ${reward.milestone.days} দিনের মাইলস্টোন (${reward.titleBn}) অর্জন করেছি!\n#IslamicGuard #SelfControl #Milestone"
        } else {
            "Alhamdulillah! ${if (name.isNotBlank()) "$name achieved " else "Achieved "}${reward.milestone.days} days (${reward.titleEn}) on Islamic Guard!\n#IslamicGuard #Discipline #Milestone"
        }
        val ok = CertificateGenerator.shareCertificate(this, bmp, caption)
        if (ok) {
            RewardManager.incrementCertificateCount(this)
        } else {
            Toast.makeText(
                this,
                if (uiBn) "শেয়ার করতে সমস্যা হয়েছে।" else "Unable to share certificate.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun applyThemeBackground(root: View) {
        try {
            val theme = ThemeManager.getSelected(this)
            if (theme == "theme_none") return
            val res = ThemeManager.getDrawableRes(this, theme)
            if (res == 0) return
            val img = ContextCompat.getDrawable(this, res) ?: return
            val overlay = android.graphics.drawable.ColorDrawable(0xAA000000.toInt())
            root.background = android.graphics.drawable.LayerDrawable(arrayOf(img, overlay))
        } catch (_: Exception) {}
    }
}
