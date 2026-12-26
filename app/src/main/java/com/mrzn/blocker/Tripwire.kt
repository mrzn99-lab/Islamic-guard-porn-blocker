package com.mrzn.blocker

import android.content.Context
import android.media.AudioManager

object Tripwire {
    fun activeReasons(c: Context): List<String> {
        val list = mutableListOf<String>()
        if (isAudioActive(c)) list.add("audio")
        return list
    }

    fun isAnyTriggerActive(c: Context): Boolean = activeReasons(c).isNotEmpty()

    private fun isAudioActive(c: Context): Boolean {
        return try {
            val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.isMusicActive
        } catch (_: Exception) { false }
    }
}
