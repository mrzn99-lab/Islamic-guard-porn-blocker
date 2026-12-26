/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

object TtsHelper {

    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: String? = null
    private var pendingLocale: Locale = Locale.US

    fun init(ctx: Context) {
        if (tts != null) return
        tts = TextToSpeech(ctx.applicationContext) { status ->
            ready = (status == TextToSpeech.SUCCESS)
            if (ready) {
                pending?.let { speakNow(it, pendingLocale) }
                pending = null
            }
        }
    }

    fun speak(ctx: Context, text: String, bangla: Boolean) {
        val loc = if (bangla) Locale("bn", "BD") else Locale.US
        init(ctx)

        val t = tts
        if (t == null || !ready) {
            pending = text
            pendingLocale = loc
            return
        }
        speakNow(text, loc)
    }

    private fun speakNow(text: String, loc: Locale) {
        val t = tts ?: return
        try {
            val result = t.setLanguage(loc)
            if (result == TextToSpeech.LANG_MISSING_DATA ||
                result == TextToSpeech.LANG_NOT_SUPPORTED) {
                // Bangla voice na thakle English e fallback
                t.setLanguage(Locale.US)
            }
            t.setSpeechRate(0.95f)
            t.setPitch(1.0f)
            t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "mrzn_dns")
        } catch (_: Exception) {}
    }

    fun stop() {
        try { tts?.stop() } catch (_: Exception) {}
    }

    fun shutdown() {
        try { tts?.stop() } catch (_: Exception) {}
        try { tts?.shutdown() } catch (_: Exception) {}
        tts = null
        ready = false
    }
}
