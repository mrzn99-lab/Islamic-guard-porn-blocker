/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import java.io.ByteArrayOutputStream

object ProfileManager {

    private const val PREF = "my_profile"
    private const val KEY_NAME = "name"
    private const val KEY_PHOTO = "photo_b64"
    
    private fun prefs(c: Context) =
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun getName(c: Context): String =
        prefs(c).getString(KEY_NAME, "") ?: ""

    fun setName(c: Context, name: String) {
        prefs(c).edit().putString(KEY_NAME, name.trim()).apply()
    }

    fun getPhoto(c: Context): Bitmap? {
        return try {
            val b64 = prefs(c).getString(KEY_PHOTO, null) ?: return null
            if (b64.isBlank()) return null
            val bytes = Base64.decode(b64, Base64.NO_WRAP)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) { null }
    }

    

    

    fun getPhotoBase64(c: Context): String =
        prefs(c).getString(KEY_PHOTO, "") ?: ""

    fun setPhoto(c: Context, bmp: Bitmap) {
        try {
            val scaled = Bitmap.createScaledBitmap(bmp, 96, 96, true)
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 80, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            prefs(c).edit().putString(KEY_PHOTO, b64).apply()
            if (scaled != bmp) scaled.recycle()
        } catch (_: Exception) {}
    }

    fun setPhotoBase64(c: Context, b64: String) {
        prefs(c).edit().putString(KEY_PHOTO, b64).apply()
    }

    fun clearPhoto(c: Context) {
        prefs(c).edit().remove(KEY_PHOTO).apply()
    }
}
