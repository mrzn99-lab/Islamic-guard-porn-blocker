/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

/**
 * Audio/call gate for live screen scanning:
 *  - Always closes during active phone/VoIP calls to avoid false triggers.
 *  - Opens when active media audio is playing (isMusicActive at any volume),
 *    volume > 30%, or wired/Bluetooth headphones are connected.
 */
object AudioGate {

    private const val VOLUME_RATIO = 0.30f

    fun isInCall(c: Context): Boolean {
        return try {
            val am = c.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
            am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION
        } catch (_: Exception) {
            false
        }
    }

    fun isOpen(c: Context): Boolean {
        return try {
            val am = c.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return true
            if (am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION) {
                return false
            }
            if (am.isMusicActive) return true
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val vol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            (vol.toFloat() / max > VOLUME_RATIO) || privateOutputConnected(am)
        } catch (_: Exception) {
            true
        }
    }

    private fun privateOutputConnected(am: AudioManager): Boolean {
        val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        for (d in devices) {
            when (d.type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_USB_HEADSET -> return true
            }
            if (Build.VERSION.SDK_INT >= 28 && d.type == AudioDeviceInfo.TYPE_HEARING_AID) return true
            if (Build.VERSION.SDK_INT >= 31 &&
                (d.type == AudioDeviceInfo.TYPE_BLE_HEADSET || d.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
            ) return true
        }
        return false
    }
}
