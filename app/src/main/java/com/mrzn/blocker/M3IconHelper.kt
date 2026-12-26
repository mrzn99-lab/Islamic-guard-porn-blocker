/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat

/**
 * Shared Material 3 VectorDrawable helper replacing all emoji glyphs with crisp,
 * theme-tinted icons and tonal Material 3 icon containers.
 */
object M3IconHelper {

    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    fun tintedDrawable(
        ctx: Context,
        @DrawableRes resId: Int,
        color: Int,
        sizeDp: Int = 20
    ): Drawable? {
        val raw = ContextCompat.getDrawable(ctx, resId) ?: return null
        val wrapped = DrawableCompat.wrap(raw.mutate())
        DrawableCompat.setTint(wrapped, color)
        val px = dp(ctx, sizeDp)
        wrapped.setBounds(0, 0, px, px)
        return wrapped
    }

    fun setLeadingIcon(
        tv: TextView,
        @DrawableRes resId: Int,
        color: Int,
        sizeDp: Int = 16,
        padDp: Int = 6
    ) {
        val d = tintedDrawable(tv.context, resId, color, sizeDp)
        val end = tv.compoundDrawablesRelative[2]
        tv.setCompoundDrawablesRelative(d, null, end, null)
        tv.compoundDrawablePadding = dp(tv.context, padDp)
    }

    fun setTrailingIcon(
        tv: TextView,
        @DrawableRes resId: Int,
        color: Int,
        sizeDp: Int = 16,
        padDp: Int = 6
    ) {
        val start = tv.compoundDrawablesRelative[0]
        val d = tintedDrawable(tv.context, resId, color, sizeDp)
        tv.setCompoundDrawablesRelative(start, null, d, null)
        tv.compoundDrawablePadding = dp(tv.context, padDp)
    }

    fun clearIcons(tv: TextView) {
        tv.setCompoundDrawablesRelative(null, null, null, null)
    }

    fun iconView(
        ctx: Context,
        @DrawableRes resId: Int,
        color: Int,
        sizeDp: Int = 22
    ): ImageView = ImageView(ctx).apply {
        val px = dp(ctx, sizeDp)
        layoutParams = LinearLayout.LayoutParams(px, px)
        scaleType = ImageView.ScaleType.FIT_CENTER
        setImageResource(resId)
        imageTintList = ColorStateList.valueOf(color)
    }

    fun iconBadge(
        ctx: Context,
        @DrawableRes resId: Int,
        accent: Int,
        boxDp: Int = 40,
        iconDp: Int = 21,
        cornerDp: Int = 12
    ): FrameLayout = FrameLayout(ctx).apply {
        val boxPx = dp(ctx, boxDp)
        layoutParams = LinearLayout.LayoutParams(boxPx, boxPx)
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(ctx, cornerDp).toFloat()
            setColor(Tilt3DHelper.blendAlpha(accent, 34))
            setStroke(dp(ctx, 1), Tilt3DHelper.blendAlpha(accent, 90))
        }
        val iv = ImageView(ctx).apply {
            val iconPx = dp(ctx, iconDp)
            layoutParams = FrameLayout.LayoutParams(iconPx, iconPx, Gravity.CENTER)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageResource(resId)
            imageTintList = ColorStateList.valueOf(accent)
        }
        addView(iv)
    }
}
