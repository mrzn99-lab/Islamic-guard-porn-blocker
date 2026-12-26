/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.graphics.Bitmap

data class LiveStatus(
    val tripwire: List<String> = emptyList(),
    val captureOk: Boolean = false,
    val lastFrame: Bitmap? = null,
    val lastScore: Float = -1f,
    val lastUpdate: Long = 0L,
    val message: String = "অপেক্ষা করছে..."
)

object StatusBus {
    @Volatile var current = LiveStatus()
        private set
    private val listeners = mutableListOf<() -> Unit>()

    fun update(status: LiveStatus) {
        current = status
        listeners.forEach { it() }
    }

    fun addListener(l: () -> Unit) { listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }
}
