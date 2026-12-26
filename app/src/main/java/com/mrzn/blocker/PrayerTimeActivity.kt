/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.Manifest
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

class PrayerTimeActivity : AppCompatActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private var currentTimeZone: TimeZone = TimeZone.getDefault()
    private var latestResult: PrayerTimeManager.Result? = null
    private var dp = 1f

    private var tvCityName: TextView? = null
    private var tvLocalTime: TextView? = null
    private var tvNextPrayerName: TextView? = null
    private var tvNextPrayerTime: TextView? = null
    private var tvNextCountdown: TextView? = null
    private var tvQiblaDegree: TextView? = null
    private var tvForbidden: TextView? = null
    private var prayerListBox: LinearLayout? = null
    private var qiblaCompass: QiblaCompassView? = null
    private val animatedSections = ArrayList<View>()

    private val clockTicker = object : Runnable {
        override fun run() {
            updateLocalTime()
            updateCountdown()
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dp = resources.displayMetrics.density
        val isBn = LanguageManager.isBangla(this)

        try { CityRepository.init(this) } catch (_: Exception) {}

        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF050A08.toInt())
        }
        applyTheme(outer)

        // Opaque Inset-Aware Top Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xFF07130E.toInt())
            elevation = dp(8).toFloat()
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        ViewCompat.setOnApplyWindowInsetsListener(header) { v, insets ->
            val topInset = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            v.setPadding(dp(12), topInset + dp(10), dp(12), dp(12))
            insets
        }

        val btnBack = makeHeaderIconBtn(R.drawable.ic_m3_arrow_back) { finish() }
        header.addView(btnBack)

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = dp(12)
                rightMargin = dp(8)
            }
        }
        titleCol.addView(TextView(this).apply {
            text = if (isBn) "নামাজের সময় ও কিবলা" else "PRAYER TIMES & QIBLA"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFFFFD54F.toInt())
            letterSpacing = 0.04f
        })
        titleCol.addView(TextView(this).apply {
            text = if (isBn) "সঠিক সময়সূচি ও কিবলা কম্পাস" else "Accurate schedule & live Qibla"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(0xFF8CA59A.toInt())
        })
        header.addView(titleCol)

        header.addView(makeHeaderIconBtn(R.drawable.ic_m3_location_on) { checkLocationAndFetch(forceFresh = true) }.apply {
            (layoutParams as LinearLayout.LayoutParams).rightMargin = dp(8)
        })
        header.addView(makeHeaderIconBtn(R.drawable.ic_m3_search) { showSearchDialog() })
        outer.addView(header)

        // Subtle gold divider under header
        outer.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
            setBackgroundColor(0x33FFD54F)
        })

        // Scrollable 3D Content
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { v, insets ->
            val bot = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            v.setPadding(0, 0, 0, bot + dp(16))
            insets
        }

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }
        animatedSections.clear()

        // 1. Next Prayer 3D Hero Card
        val heroCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = Tilt3DHelper.makeGlassCard(
                topColor = 0xEE133425.toInt(),
                bottomColor = 0xEE071610.toInt(),
                borderColor = 0x6600E676,
                cornerPx = dp(22).toFloat(),
                strokePx = dp(1)
            )
            elevation = dp(10).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        }
        val cityRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        tvCityName = TextView(this).apply {
            text = "—"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFF00E676.toInt())
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        cityRow.addView(tvCityName)
        tvLocalTime = TextView(this).apply {
            text = "--:--:--"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(0xFF9EB5AA.toInt())
        }
        cityRow.addView(tvLocalTime)
        heroCard.addView(cityRow)

        heroCard.addView(TextView(this).apply {
            text = if (isBn) "পরবর্তী ওয়াক্ত" else "NEXT PRAYER"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFF9EB5AA.toInt())
            letterSpacing = 0.1f
            setPadding(0, dp(14), 0, dp(2))
        })

        val nextRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
        }
        tvNextPrayerName = TextView(this).apply {
            text = "—"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFFFFFFFF.toInt())
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        nextRow.addView(tvNextPrayerName)
        tvNextPrayerTime = TextView(this).apply {
            text = "--:--"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFFFFD54F.toInt())
        }
        nextRow.addView(tvNextPrayerTime)
        heroCard.addView(nextRow)

        tvNextCountdown = TextView(this).apply {
            text = ""
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(0xFFB9F6CA.toInt())
            setPadding(0, dp(6), 0, 0)
        }
        heroCard.addView(tvNextCountdown)

        Tilt3DHelper.attachInteractiveTilt(heroCard, maxTiltDeg = 5.5f, pressScale = 0.985f)
        body.addView(heroCard)
        animatedSections.add(heroCard)

        // 2. Daily Prayer Schedule 3D Card
        val scheduleLabel = TextView(this).apply {
            text = if (isBn) "আজকের নামাজের সময়সূচি" else "TODAY'S SCHEDULE"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFF00E676.toInt())
            letterSpacing = 0.09f
            setPadding(dp(4), dp(2), dp(4), dp(8))
        }
        body.addView(scheduleLabel)

        val pBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        prayerListBox = pBox
        body.addView(pBox)
        animatedSections.add(pBox)

        // 3. Qibla Compass 3D Card
        val qiblaCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(18), dp(16), dp(18))
            background = Tilt3DHelper.makeGlassCard(
                topColor = 0xEE10241C.toInt(),
                bottomColor = 0xEE07110D.toInt(),
                borderColor = 0x55FFD54F,
                cornerPx = dp(22).toFloat(),
                strokePx = dp(1)
            )
            elevation = dp(8).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
                bottomMargin = dp(14)
            }
        }
        qiblaCard.addView(TextView(this).apply {
            text = if (isBn) "কিবলা কম্পাস" else "QIBLA COMPASS"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFFFFD54F.toInt())
            letterSpacing = 0.08f
            gravity = Gravity.CENTER_VERTICAL
            M3IconHelper.setLeadingIcon(this, R.drawable.ic_m3_explore, 0xFFFFD54F.toInt(), 16, 6)
        })
        tvQiblaDegree = TextView(this).apply {
            text = if (isBn) "লোকেশন থেকে কিবলা হিসাব হচ্ছে..." else "Calculating Qibla bearing..."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFFFFD54F.toInt())
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(10))
        }
        qiblaCard.addView(tvQiblaDegree)

        val compass = QiblaCompassView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(236), dp(236))
        }
        compass.setOnQiblaUpdateListener { relativeDeg, qiblaBearingDeg, isAligned, hasSensor ->
            runOnUiThread {
                val tv = tvQiblaDegree ?: return@runOnUiThread
                when {
                    !hasSensor -> {
                        M3IconHelper.clearIcons(tv)
                        tv.text = "${qiblaBearingDeg.roundToInt()}° (Bearing)"
                        tv.setTextColor(0xFFFFD54F.toInt())
                    }
                    isAligned -> {
                        tv.text = if (isBn) "${qiblaBearingDeg.roundToInt()}° কিবলামুখী" else "${qiblaBearingDeg.roundToInt()}° Aligned to Qibla"
                        tv.setTextColor(0xFF00E676.toInt())
                        M3IconHelper.setLeadingIcon(tv, R.drawable.ic_m3_check_circle, 0xFF00E676.toInt(), 16, 6)
                    }
                    else -> {
                        M3IconHelper.clearIcons(tv)
                        val turn = relativeDeg.roundToInt()
                        tv.text = if (isBn) "${qiblaBearingDeg.roundToInt()}° (ঘোরান $turn°)" else "${qiblaBearingDeg.roundToInt()}° (Turn $turn°)"
                        tv.setTextColor(0xFFFFC107.toInt())
                    }
                }
            }
        }
        qiblaCompass = compass
        qiblaCard.addView(compass)
        Tilt3DHelper.attachInteractiveTilt(qiblaCard, maxTiltDeg = 3f, pressScale = 0.99f)
        body.addView(qiblaCard)
        animatedSections.add(qiblaCard)

        // 4. Forbidden Times 3D Amber Card
        val forbCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(15))
            background = Tilt3DHelper.makeGlassCard(
                topColor = 0xEE261D0D.toInt(),
                bottomColor = 0xEE120D06.toInt(),
                borderColor = 0x55FFB74D,
                cornerPx = dp(20).toFloat(),
                strokePx = dp(1)
            )
            elevation = dp(6).toFloat()
        }
        forbCard.addView(TextView(this).apply {
            text = if (isBn) "নামাজের নিষিদ্ধ সময়" else "FORBIDDEN TIMES"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFFFFB74D.toInt())
            letterSpacing = 0.06f
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
            M3IconHelper.setLeadingIcon(this, R.drawable.ic_m3_warning, 0xFFFFB74D.toInt(), 16, 6)
        })
        tvForbidden = TextView(this).apply {
            text = "—"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(0xFFEAE0CF.toInt())
            setLineSpacing(dp(4).toFloat(), 1f)
        }
        forbCard.addView(tvForbidden)
        Tilt3DHelper.attachInteractiveTilt(forbCard, maxTiltDeg = 4f, pressScale = 0.985f)
        body.addView(forbCard)
        animatedSections.add(forbCard)

        scroll.addView(body)
        outer.addView(scroll)
        setContentView(outer)

        loadTimes()

        val manual = getSharedPreferences("mrzn_settings", MODE_PRIVATE).getString("manual_city", null)
        if (manual.isNullOrBlank() && LocationHelper.hasLocationPermission(this)) {
            fetchGps(forceFresh = false, silent = true)
        }

        Tilt3DHelper.animate3DEntrance(animatedSections, baseDelayMs = 20L, stepMs = 50L)
        handler.post(clockTicker)
    }

    override fun onResume() {
        super.onResume()
        qiblaCompass?.registerSensors()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(clockTicker)
    }

    private fun makeHeaderIconBtn(iconRes: Int, onClick: () -> Unit): ImageView = ImageView(this).apply {
        setImageResource(iconRes)
        imageTintList = android.content.res.ColorStateList.valueOf(0xFF00E676.toInt())
        scaleType = ImageView.ScaleType.FIT_CENTER
        val pad = dp(9)
        setPadding(pad, pad, pad, pad)
        layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
        background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(0x2200E676)
            setStroke(dp(1), 0x4400E676)
        }
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

    private fun updateLocalTime() {
        try {
            val fmt = SimpleDateFormat("hh:mm:ss a", Locale.US)
            fmt.timeZone = currentTimeZone
            tvLocalTime?.text = fmt.format(Date())
        } catch (_: Exception) {}
    }

    private fun updateCountdown() {
        val res = latestResult ?: return
        val tv = tvNextCountdown ?: return
        val isBn = LanguageManager.isBangla(this)
        val nextInfo = listOf(res.fajr, res.dhuhr, res.asr, res.maghrib, res.isha)
            .firstOrNull { it.name.equals(res.nextName, ignoreCase = true) }
        val now = System.currentTimeMillis()
        var targetMs = nextInfo?.time ?: 0L
        if (targetMs > 0L && targetMs < now) targetMs += 24L * 60 * 60 * 1000L
        if (targetMs <= now) {
            tv.text = ""
            return
        }
        val remSec = ((targetMs - now) / 1000L).coerceAtLeast(0L)
        val h = remSec / 3600L
        val m = (remSec % 3600L) / 60L
        val s = remSec % 60L
        tv.text = if (isBn)
            "বাকি সময়: ${String.format(Locale.US, "%02d:%02d:%02d", h, m, s)}"
        else
            "Starts in ${String.format(Locale.US, "%02dh %02dm %02ds", h, m, s)}"
    }

    private fun checkLocationAndFetch(forceFresh: Boolean) {
        if (!LocationHelper.hasLocationPermission(this)) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                1001
            )
        } else {
            fetchGps(forceFresh = forceFresh, silent = false)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1001 && grantResults.any { it == PackageManager.PERMISSION_GRANTED }) {
            fetchGps(forceFresh = true, silent = false)
        } else {
            Toast.makeText(this, "Location permission denied. Select city manually.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun fetchGps(forceFresh: Boolean, silent: Boolean) {
        if (!silent) Toast.makeText(this, "Detecting location...", Toast.LENGTH_SHORT).show()
        LocationHelper.requestLocation(this, forceFresh = forceFresh) { loc ->
            runOnUiThread {
                if (loc != null) {
                    getSharedPreferences("mrzn_settings", MODE_PRIVATE).edit().remove("manual_city").apply()
                    if (!silent) Toast.makeText(this, "Location: ${loc.cityName}", Toast.LENGTH_SHORT).show()
                    loadTimes()
                } else if (!silent) {
                    Toast.makeText(this, "Could not detect GPS. Select city manually.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun showSearchDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_search_city, null)
        val etSearch = dialogView.findViewById<EditText>(R.id.etCitySearch)
        val rvSuggestions = dialogView.findViewById<RecyclerView>(R.id.rvSuggestions)

        rvSuggestions.layoutManager = LinearLayoutManager(this)

        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .create()

        val currentResults = CityRepository.getAll()
        if (currentResults.isEmpty()) {
            Toast.makeText(this, "No cities loaded", Toast.LENGTH_SHORT).show()
            return
        }

        fun updateList(list: List<City>) {
            rvSuggestions.adapter = CitySuggestionAdapter(list) { city ->
                getSharedPreferences("mrzn_settings", MODE_PRIVATE)
                    .edit().putString("manual_city", city.displayName()).apply()
                dialog.dismiss()
                loadTimes()
            }
        }

        updateList(currentResults)

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val query = s.toString().trim()
                val results = if (query.isEmpty()) CityRepository.getAll() else CityRepository.search(query)
                updateList(results)
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        dialog.show()
    }

    private fun loadTimes() {
        val res = PrayerTimeManager.getTimes(this)
        latestResult = res
        val isBn = LanguageManager.isBangla(this)

        try {
            val (qLat, qLon) = PrayerTimeManager.getCoordinates(this)
            qiblaCompass?.setLocation(qLat, qLon)
        } catch (_: Exception) {}

        tvCityName?.let { tv ->
            tv.text = res.cityName
            M3IconHelper.setLeadingIcon(tv, R.drawable.ic_m3_location_on, 0xFF00E676.toInt(), 15, 5)
        }
        currentTimeZone = TimeZone.getTimeZone(res.timeZoneId)
        updateLocalTime()

        tvNextPrayerName?.text = localizePrayer(res.nextName, isBn)
        tvNextPrayerTime?.text = res.nextTime
        updateCountdown()

        tvForbidden?.text = res.forbiddenTimes.joinToString("\n") { "• $it" }

        val box = prayerListBox ?: return
        box.removeAllViews()

        val rows = listOf(
            Triple(R.drawable.ic_m3_wb_twilight, res.fajr, res.currentActive == "Fajr"),
            Triple(R.drawable.ic_m3_light_mode, res.dhuhr, res.currentActive == "Dhuhr"),
            Triple(R.drawable.ic_m3_wb_sunny, res.asr, res.currentActive == "Asr"),
            Triple(R.drawable.ic_m3_wb_twilight, res.maghrib, res.currentActive == "Maghrib"),
            Triple(R.drawable.ic_m3_nights_stay, res.isha, res.currentActive == "Isha")
        )

        rows.forEach { (iconRes, info, isActive) ->
            val isSunrise = info.name.equals("Sunrise", ignoreCase = true)
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(15), dp(13), dp(15), dp(13))
                background = if (isActive) {
                    Tilt3DHelper.make3DButton(
                        topColor = 0xFF2BF090.toInt(),
                        bottomColor = 0xFF00B84C.toInt(),
                        borderColor = 0xAAB9F6CA.toInt(),
                        cornerPx = dp(16).toFloat(),
                        strokePx = dp(1)
                    )
                } else {
                    Tilt3DHelper.makeGlassCard(
                        topColor = if (isSunrise) 0xCC1A1B14.toInt() else 0xEE10241C.toInt(),
                        bottomColor = if (isSunrise) 0xCC0D0E0A.toInt() else 0xEE07110D.toInt(),
                        borderColor = if (isSunrise) 0x33FFD54F else 0x3A00E676,
                        cornerPx = dp(16).toFloat(),
                        strokePx = dp(1)
                    )
                }
                elevation = dp(if (isActive) 8 else 4).toFloat()
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
            }

            val iconTint = when {
                isActive -> 0xFF03140B.toInt()
                isSunrise -> 0xFFFFD54F.toInt()
                else -> 0xFF00E676.toInt()
            }
            card.addView(M3IconHelper.iconView(this, iconRes, iconTint, 22).apply {
                (layoutParams as LinearLayout.LayoutParams).rightMargin = dp(12)
            })
            val nameCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            nameCol.addView(TextView(this).apply {
                text = localizePrayer(info.name, isBn)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isSunrise) 13.5f else 15.5f)
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (isActive) 0xFF03140B.toInt() else if (isSunrise) 0xFFFFE082.toInt() else 0xFFFFFFFF.toInt())
            })
            if (isActive) {
                nameCol.addView(TextView(this).apply {
                    text = if (isBn) "চলমান ওয়াক্ত" else "Active Now"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(0xFF052E18.toInt())
                })
            }
            card.addView(nameCol)

            card.addView(TextView(this).apply {
                text = info.formatted
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isSunrise) 13.5f else 15.5f)
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (isActive) 0xFF03140B.toInt() else if (isSunrise) 0xFFFFD54F.toInt() else 0xFF00E676.toInt())
            })

            Tilt3DHelper.attachInteractiveTilt(card, maxTiltDeg = 4.5f, pressScale = 0.985f)
            box.addView(card)
        }
    }

    private fun localizePrayer(name: String, isBn: Boolean): String {
        if (!isBn) return name
        return when (name.lowercase(Locale.US)) {
            "fajr" -> "ফজর"
            "sunrise" -> "সূর্যোদয়"
            "dhuhr" -> "যোহর"
            "asr" -> "আসর"
            "maghrib" -> "মাগরিব"
            "isha" -> "এশা"
            else -> name
        }
    }

    private fun applyTheme(root: View) {
        try {
            val theme = ThemeManager.getSelected(this)
            if (theme == "theme_none") {
                root.setBackgroundColor(0xFF050A08.toInt())
                return
            }
            val res = ThemeManager.getDrawableRes(this, theme)
            if (res == 0) {
                root.setBackgroundColor(0xFF050A08.toInt())
                return
            }
            val img = ContextCompat.getDrawable(this, res)
            if (img == null) {
                root.setBackgroundColor(0xFF050A08.toInt())
                return
            }
            val overlay = ColorDrawable(0xB3000000.toInt())
            root.background = LayerDrawable(arrayOf(img, overlay))
        } catch (_: Exception) {
            root.setBackgroundColor(0xFF050A08.toInt())
        }
    }

    private fun dp(v: Int): Int = (v * dp).toInt()
}
