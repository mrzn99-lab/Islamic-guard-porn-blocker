/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * "বিশ্বস্ত ব্যক্তির PIN" — যিনি PIN দেন (বাবা-মা / বন্ধু / স্বামী-স্ত্রী) তিনি ছাড়া
 * অ্যাপ-ব্লক বন্ধ বা পরিবর্তন করা যাবে না। PIN সেট করা ঐচ্ছিক, চাইলে skip করা যায়।
 * PIN সরাসরি রাখা হয় না, salt সহ PBKDF2 হ্যাশ রাখা হয়।
 */
object TrustedPinManager {

    private const val PREF = "trusted_pin"
    private const val ITERATIONS = 20_000
    private const val MAX_ATTEMPTS = 5
    private const val LOCKOUT_MS = 5 * 60 * 1000L

    private fun p(c: Context) = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun hasPin(c: Context): Boolean = p(c).getString("hash", null) != null
    fun isSkipped(c: Context): Boolean = p(c).getBoolean("skipped", false)
    fun skip(c: Context) { p(c).edit().putBoolean("skipped", true).apply() }

    private fun hash(pin: String, salt: ByteArray): String {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, 256)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return Base64.encodeToString(key, Base64.NO_WRAP)
    }

    fun setPin(c: Context, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        p(c).edit()
            .putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("hash", hash(pin, salt))
            .putBoolean("skipped", false)
            .putInt("fails", 0).putLong("lock_until", 0L)
            .apply()
    }

    fun clear(c: Context) {
        p(c).edit().remove("hash").remove("salt").putInt("fails", 0).putLong("lock_until", 0L).apply()
    }

    /** ভুল চেষ্টা বেশি হলে বাকি লকআউট সময় (ms), না হলে 0 */
    fun lockedForMs(c: Context): Long =
        maxOf(0L, p(c).getLong("lock_until", 0L) - System.currentTimeMillis())

    fun verify(c: Context, pin: String): Boolean {
        if (!hasPin(c)) return true
        if (lockedForMs(c) > 0) return false
        val sp = p(c)
        val salt = Base64.decode(sp.getString("salt", "") ?: "", Base64.NO_WRAP)
        val expected = sp.getString("hash", "") ?: ""
        val ok = MessageDigest.isEqual(hash(pin, salt).toByteArray(), expected.toByteArray())
        if (ok) {
            sp.edit().putInt("fails", 0).apply()
        } else {
            val fails = sp.getInt("fails", 0) + 1
            val ed = sp.edit().putInt("fails", fails)
            if (fails >= MAX_ATTEMPTS) ed.putInt("fails", 0).putLong("lock_until", System.currentTimeMillis() + LOCKOUT_MS)
            ed.apply()
        }
        return ok
    }
}
