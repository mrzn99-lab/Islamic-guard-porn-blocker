/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.app.Activity
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog

/** Trusted-person PIN dialogs with lifecycle safety checks */
object TrustedPinDialogs {

    private fun t(a: Activity, bn: String, en: String, hi: String = en) = LanguageManager.pick(a, bn, en, hi)

    private fun alive(a: Activity): Boolean = !a.isFinishing && !a.isDestroyed

    private fun pinField(a: Activity, hint: String) = EditText(a).apply {
        this.hint = hint
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        gravity = Gravity.CENTER
        textSize = 20f
        maxLines = 1
    }

    private fun box(a: Activity, vararg v: android.view.View) = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        val pad = (20 * a.resources.displayMetrics.density).toInt()
        setPadding(pad, pad / 2, pad, 0)
        v.forEach { addView(it) }
    }

    fun offerSetup(a: Activity, onDone: () -> Unit = {}) {
        if (!alive(a) || TrustedPinManager.hasPin(a) || TrustedPinManager.isSkipped(a)) {
            onDone()
            return
        }
        try {
            AlertDialog.Builder(a)
                .setIcon(M3IconHelper.tintedDrawable(a, R.drawable.ic_m3_lock, 0xFF00E676.toInt(), 24))
                .setTitle(t(a, "বিশ্বস্ত ব্যক্তির PIN", "Trusted person PIN", "भरोसेमंद व्यक्ति का PIN"))
                .setMessage(
                    t(
                        a,
                        "ফোনটি এমন কাউকে দিন যাকে আপনি বিশ্বাস করেন (বাবা-মা, বন্ধু, স্বামী/স্ত্রী) এবং তাকে একটি PIN দিতে বলুন। " +
                            "এরপর তার PIN ছাড়া অ্যাপ ব্লক বন্ধ বা পরিবর্তন করা যাবে না।\n\nচাইলে এখন skip করতে পারেন।",
                        "Hand the phone to someone you trust (parent, friend, spouse) and ask them to set a PIN. " +
                            "After that, app blocking can't be turned off or changed without their PIN.\n\nYou can skip this for now.",
                        "फ़ोन किसी भरोसेमंद व्यक्ति (माता-पिता, दोस्त, जीवनसाथी) को दें और उनसे PIN सेट करने को कहें। " +
                            "इसके बाद उनके PIN के बिना ऐप ब्लॉक बंद या बदला नहीं जा सकेगा।\n\nआप अभी छोड़ भी सकते हैं।"
                    )
                )
                .setCancelable(false)
                .setPositiveButton(t(a, "PIN সেট করুন", "Set PIN", "PIN सेट करें")) { _, _ ->
                    setNewPin(a, onDone)
                }
                .setNegativeButton(t(a, "Skip", "Skip", "छोड़ें")) { _, _ ->
                    TrustedPinManager.skip(a)
                    onDone()
                }
                .show()
        } catch (_: Exception) {
            onDone()
        }
    }

    fun setNewPin(a: Activity, onDone: () -> Unit = {}) {
        if (!alive(a)) return
        val p1 = pinField(a, t(a, "PIN (৪-৮ সংখ্যা)", "PIN (4-8 digits)", "PIN (4-8 अंक)"))
        val p2 = pinField(a, t(a, "আবার লিখুন", "Confirm PIN", "PIN दोबारा लिखें"))
        try {
            AlertDialog.Builder(a)
                .setTitle(t(a, "বিশ্বস্ত ব্যক্তি PIN দিন", "Trusted person: enter a PIN", "भरोसेमंद व्यक्ति PIN डालें"))
                .setView(box(a, p1, p2))
                .setCancelable(false)
                .setPositiveButton(t(a, "সেভ", "Save", "सेव")) { _, _ ->
                    val a1 = p1.text.toString()
                    val a2 = p2.text.toString()
                    if (a1.length in 4..8 && a1 == a2) {
                        TrustedPinManager.setPin(a, a1)
                        Toast.makeText(a, t(a, "PIN সেট হয়েছে", "PIN saved", "PIN सेव हुआ"), Toast.LENGTH_SHORT).show()
                        onDone()
                    } else {
                        Toast.makeText(a, t(a, "PIN মেলেনি বা খুব ছোট", "PINs don't match or too short", "PIN मेल नहीं खाए या बहुत छोटे हैं"), Toast.LENGTH_LONG).show()
                        setNewPin(a, onDone)
                    }
                }
                .setNegativeButton(t(a, "বাতিল", "Cancel", "रद्द")) { _, _ -> onDone() }
                .show()
        } catch (_: Exception) {}
    }

    fun requirePin(a: Activity, onFail: () -> Unit = {}, onOk: () -> Unit) {
        if (!TrustedPinManager.hasPin(a)) {
            onOk()
            return
        }
        if (!alive(a)) {
            onFail()
            return
        }

        val lock = TrustedPinManager.lockedForMs(a)
        if (lock > 0) {
            Toast.makeText(
                a,
                t(
                    a,
                    "অনেক ভুল চেষ্টা। ${lock / 60000 + 1} মিনিট পরে চেষ্টা করুন",
                    "Too many wrong attempts. Try again in ${lock / 60000 + 1} min",
                    "बहुत गलत प्रयास। ${lock / 60000 + 1} मिनट बाद कोशिश करें"
                ),
                Toast.LENGTH_LONG
            ).show()
            onFail()
            return
        }

        val pin = pinField(a, "PIN")
        val msg = TextView(a).apply {
            text = t(a, "বিশ্বস্ত ব্যক্তির PIN দিন", "Enter the trusted person's PIN", "भरोसेमंद व्यक्ति का PIN डालें")
            textSize = 14f
        }
        try {
            AlertDialog.Builder(a)
                .setIcon(M3IconHelper.tintedDrawable(a, R.drawable.ic_m3_lock, 0xFF00E676.toInt(), 24))
                .setTitle("PIN")
                .setView(box(a, msg, pin))
                .setCancelable(false)
                .setPositiveButton("OK") { _, _ ->
                    if (TrustedPinManager.verify(a, pin.text.toString())) onOk()
                    else {
                        Toast.makeText(a, t(a, "ভুল PIN", "Wrong PIN", "गलत PIN"), Toast.LENGTH_SHORT).show()
                        onFail()
                    }
                }
                .setNegativeButton(t(a, "বাতিল", "Cancel", "रद्द")) { _, _ -> onFail() }
                .show()
        } catch (_: Exception) {
            onFail()
        }
    }

    /**
     * Strict gate: requires Trusted Person PIN when set, or falls back to Protection Password
     * so timers & blocked apps can NEVER be bypassed without authentication.
     */
    fun requirePinOrPassword(a: Activity, onFail: () -> Unit = {}, onOk: () -> Unit) {
        if (TrustedPinManager.hasPin(a)) {
            requirePin(a, onFail, onOk)
            return
        }
        if (!alive(a)) {
            onFail()
            return
        }
        val pwd = EditText(a).apply {
            hint = t(a, "সুরক্ষা পাসওয়ার্ড দিন", "Enter Protection Password", "सुरक्षा पासवर्ड डालें")
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            gravity = Gravity.CENTER
            textSize = 16f
            maxLines = 1
        }
        val msg = TextView(a).apply {
            text = t(
                a,
                "Trusted PIN সেট করা নেই — আনলক করতে সুরক্ষা পাসওয়ার্ড দিন।",
                "No Trusted PIN set — enter Protection Password to unlock.",
                "Trusted PIN सेट नहीं है — अनलॉक करने के लिए सुरक्षा पासवर्ड डालें।"
            )
            textSize = 13f
        }
        try {
            AlertDialog.Builder(a)
                .setIcon(M3IconHelper.tintedDrawable(a, R.drawable.ic_m3_lock, 0xFF00E5FF.toInt(), 24))
                .setTitle(t(a, "পাসওয়ার্ড প্রয়োজন", "Password Required", "पासवर्ड आवश्यक"))
                .setView(box(a, msg, pwd))
                .setCancelable(false)
                .setPositiveButton("OK") { _, _ ->
                    val entered = pwd.text.toString().trim()
                    if (ProtectionOffActivity.isValidPassword(entered)) {
                        onOk()
                    } else {
                        Toast.makeText(a, t(a, "ভুল পাসওয়ার্ড", "Wrong password", "गलत पासवर्ड"), Toast.LENGTH_SHORT).show()
                        onFail()
                    }
                }
                .setNegativeButton(t(a, "বাতিল", "Cancel", "रद्द")) { _, _ -> onFail() }
                .show()
        } catch (_: Exception) {
            onFail()
        }
    }

    fun manage(a: Activity, onChanged: () -> Unit = {}) {
        if (!alive(a)) return
        if (!TrustedPinManager.hasPin(a)) {
            setNewPin(a, onChanged)
            return
        }
        val items = arrayOf(
            t(a, "PIN পরিবর্তন করুন", "Change PIN", "PIN बदलें"),
            t(a, "PIN মুছে ফেলুন", "Remove PIN", "PIN हटाएँ")
        )
        try {
            AlertDialog.Builder(a)
                .setIcon(M3IconHelper.tintedDrawable(a, R.drawable.ic_m3_lock, 0xFF00E676.toInt(), 24))
                .setTitle(t(a, "বিশ্বস্ত ব্যক্তির PIN", "Trusted person PIN", "भरोसेमंद व्यक्ति का PIN"))
                .setItems(items) { _, which ->
                    requirePin(a) {
                        if (which == 0) setNewPin(a, onChanged)
                        else {
                            TrustedPinManager.clear(a)
                            TrustedPinManager.skip(a)
                            onChanged()
                        }
                    }
                }
                .setNegativeButton(t(a, "বন্ধ", "Close", "बंद"), null)
                .show()
        } catch (_: Exception) {}
    }
}
