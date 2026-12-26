/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import java.io.BufferedReader
import java.io.InputStreamReader

object CustomIdManager {
    private const val ASSET_FILE = "custom_block_ids.txt"
    private var cachedIds: List<String>? = null

    fun getCustomIds(context: Context): List<String> {
        if (cachedIds != null) return cachedIds!!

        val list = mutableListOf<String>()
        try {
            val input = context.assets.open(ASSET_FILE)
            val reader = BufferedReader(InputStreamReader(input))
            reader.forEachLine { line ->
                val id = line.trim()
                if (id.isNotEmpty() && !id.startsWith("#")) {
                    list.add(id.lowercase())
                }
            }
            reader.close()
            AppLog.d("CUSTOM_IDS", "Loaded ${list.size} custom IDs")
        } catch (e: Exception) {
            AppLog.e("CUSTOM_IDS", "Failed to load: ${e.message}")
        }
        cachedIds = list
        return list
    }

    fun clearCache() {
        cachedIds = null
    }
}
