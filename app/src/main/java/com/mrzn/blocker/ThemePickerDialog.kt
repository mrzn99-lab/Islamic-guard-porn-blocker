/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog

object ThemePickerDialog {

    fun show(context: Context, onSelected: () -> Unit) {
        val scroll = ScrollView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (context.resources.displayMetrics.heightPixels * 0.7).toInt())
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(30, 30, 30, 30)
        }
        scroll.addView(container)

        val current = ThemeManager.getSelected(context)

        ThemeManager.ALL_THEMES.forEach { themeName ->
            if (themeName != "theme_none" &&
                !ThemeManager.themeExists(context, themeName)) return@forEach

            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(20, 20, 20, 20)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(0, 0, 0, 20)
                }
                background = GradientDrawable().apply {
                    cornerRadius = 24f
                    setStroke(2, if (themeName == current)
                        0xFF00E676.toInt() else 0x335C6F66.toInt())
                    setColor(0xFF0F1F18.toInt())
                }
                isClickable = true
                isFocusable = true
            }

            val preview = ImageView(context).apply {
                layoutParams = LinearLayout.LayoutParams(140, 140)
                if (themeName == "theme_none") {
                    setBackgroundColor(0xFF050A08.toInt())
                } else {
                    val res = ThemeManager.getDrawableRes(context, themeName)
                    if (res != 0) {
                        setImageResource(res)
                        scaleType = ImageView.ScaleType.CENTER_CROP
                    }
                }
                background = GradientDrawable().apply {
                    cornerRadius = 16f
                    setStroke(1, 0x335C6F66.toInt())
                    setColor(0xFF050A08.toInt())
                }
                clipToOutline = true
            }
            row.addView(preview)

            val col = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(30, 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }

            col.addView(TextView(context).apply {
                text = ThemeManager.label(themeName)
                setTextColor(0xFFFFFFFF.toInt())
                textSize = 16f
            })

            if (themeName == current) {
                col.addView(TextView(context).apply {
                    text = "ACTIVE"
                    setTextColor(0xFF00E676.toInt())
                    textSize = 11f
                    setPadding(0, 8, 0, 0)
                })
            } else {
                col.addView(TextView(context).apply {
                    text = "Tap to apply"
                    setTextColor(0xFF8FA39A.toInt())
                    textSize = 11f
                    setPadding(0, 8, 0, 0)
                })
            }
            row.addView(col)

            row.setOnClickListener {
                ThemeManager.setSelected(context, themeName)
                onSelected()
            }

            container.addView(row)
        }

        AlertDialog.Builder(context)
            .setTitle("Choose Theme")
            .setView(scroll)
            .setNegativeButton("Close", null)
            .show()
    }
}
