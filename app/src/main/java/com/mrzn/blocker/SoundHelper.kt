/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper

object SoundHelper {

    private var toneGenerator: ToneGenerator? = null
    private val handler = Handler(Looper.getMainLooper())

    private fun pickAudibleStream(context: Context): Int? {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return AudioManager.STREAM_MUSIC
        return try {
            val musicVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val notifVol = am.getStreamVolume(AudioManager.STREAM_NOTIFICATION)
            val alarmVol = am.getStreamVolume(AudioManager.STREAM_ALARM)
            val ringerNormal = am.ringerMode == AudioManager.RINGER_MODE_NORMAL

            when {
                musicVol > 0 -> AudioManager.STREAM_MUSIC
                ringerNormal && notifVol > 0 -> AudioManager.STREAM_NOTIFICATION
                alarmVol > 0 -> AudioManager.STREAM_ALARM
                else -> null
            }
        } catch (_: Exception) {
            AudioManager.STREAM_MUSIC
        }
    }

    fun playBlockSound(context: Context) {
        val appCtx = context.applicationContext ?: context
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post { playBlockSound(appCtx) }
            return
        }
        try {
            val prefs = appCtx.getSharedPreferences("mrzn_settings", Context.MODE_PRIVATE)
            if (!prefs.getBoolean("sound", true)) return

            val stream = pickAudibleStream(appCtx) ?: return
            stop()

            val tg = try {
                ToneGenerator(stream, 85)
            } catch (_: RuntimeException) {
                try {
                    ToneGenerator(AudioManager.STREAM_MUSIC, 85)
                } catch (_: Exception) {
                    null
                }
            } ?: return
            toneGenerator = tg

            // First alert tone (clear high beep)
            tg.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 220)

            // Second confirmation beep
            handler.postDelayed({
                try {
                    toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 280)
                } catch (_: Exception) {}
            }, 300L)

            // Release cleanly after playback completes
            handler.postDelayed({
                releaseGenerator()
            }, 720L)
        } catch (e: Exception) {
            AppLog.e("SOUND", "play fail: ${e.message}")
            releaseGenerator()
        }
    }

    fun playCelebrationSound(context: Context) {
        val appCtx = context.applicationContext ?: context
        try {
            val prefs = appCtx.getSharedPreferences("mrzn_settings", Context.MODE_PRIVATE)
            if (!prefs.getBoolean("sound", true)) return
            val stream = pickAudibleStream(appCtx) ?: return

            Thread {
                val sampleRate = 44100
                var track: android.media.AudioTrack? = null
                try {
                    // Ascending warm major-9th fanfare chime: C5, E5, G5, B5, C6
                    val notes = doubleArrayOf(523.25, 659.25, 783.99, 987.77, 1046.50)
                    val starts = doubleArrayOf(0.00, 0.11, 0.22, 0.34, 0.48)
                    val durations = doubleArrayOf(0.42, 0.42, 0.45, 0.48, 0.95)
                    val totalSec = 1.50
                    val totalSamples = (sampleRate * totalSec).toInt()
                    val pcm = ShortArray(totalSamples)

                    for (i in 0 until totalSamples) {
                        val t = i.toDouble() / sampleRate
                        var sample = 0.0
                        for (n in notes.indices) {
                            val local = t - starts[n]
                            if (local >= 0.0 && local <= durations[n]) {
                                val freq = notes[n]
                                val env = (1.0 - kotlin.math.exp(-local * 55.0)) *
                                    kotlin.math.exp(-local * (if (n == notes.lastIndex) 2.7 else 4.2))
                                val fundamental = kotlin.math.sin(2.0 * Math.PI * freq * local)
                                val shimmer = 0.30 * kotlin.math.sin(2.0 * Math.PI * freq * 2.0 * local)
                                val sparkle = 0.12 * kotlin.math.sin(2.0 * Math.PI * freq * 3.0 * local)
                                sample += env * (fundamental + shimmer + sparkle) * 0.32
                            }
                        }
                        val clamped = (sample * 32767.0).coerceIn(-32767.0, 32767.0)
                        pcm[i] = clamped.toInt().toShort()
                    }

                    val minBuf = android.media.AudioTrack.getMinBufferSize(
                        sampleRate,
                        android.media.AudioFormat.CHANNEL_OUT_MONO,
                        android.media.AudioFormat.ENCODING_PCM_16BIT
                    )
                    val bufBytes = maxOf(minBuf, pcm.size * 2)

                    @Suppress("DEPRECATION")
                    track = android.media.AudioTrack(
                        stream,
                        sampleRate,
                        android.media.AudioFormat.CHANNEL_OUT_MONO,
                        android.media.AudioFormat.ENCODING_PCM_16BIT,
                        bufBytes,
                        android.media.AudioTrack.MODE_STATIC
                    )
                    track.write(pcm, 0, pcm.size)
                    track.setVolume(0.9f)
                    track.play()
                    Thread.sleep((totalSec * 1000).toLong() + 180L)
                } catch (e: Exception) {
                    AppLog.e("SOUND", "celebration fail: ${e.message}")
                    handler.post {
                        try {
                            val tg = ToneGenerator(stream, 85)
                            tg.startTone(ToneGenerator.TONE_PROP_ACK, 260)
                            handler.postDelayed({
                                try { tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 320) } catch (_: Exception) {}
                            }, 220L)
                            handler.postDelayed({
                                try { tg.stopTone() } catch (_: Exception) {}
                                try { tg.release() } catch (_: Exception) {}
                            }, 700L)
                        } catch (_: Exception) {}
                    }
                } finally {
                    try { track?.stop() } catch (_: Exception) {}
                    try { track?.release() } catch (_: Exception) {}
                }
            }.start()
        } catch (e: Exception) {
            AppLog.e("SOUND", "celebration outer fail: ${e.message}")
        }
    }

    private fun releaseGenerator() {
        try {
            toneGenerator?.stopTone()
        } catch (_: Exception) {}
        try {
            toneGenerator?.release()
        } catch (_: Exception) {}
        toneGenerator = null
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        releaseGenerator()
    }
}
