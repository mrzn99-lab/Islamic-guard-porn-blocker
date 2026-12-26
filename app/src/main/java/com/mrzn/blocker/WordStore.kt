/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object WordStore {
    @Volatile private var app: Context? = null
    private val cache = ConcurrentHashMap<String, List<String>>()

    fun init(ctx: Context) {
        if (app == null) app = ctx.applicationContext
    }

    fun list(ctx: Context, name: String): List<String> {
        init(ctx)
        return list(name)
    }

    fun list(name: String): List<String> {
        cache[name]?.let { return it }
        val c = app ?: return emptyList()
        val out = try {
            c.assets.open("$name.txt").bufferedReader().useLines { seq ->
                seq.map { it.trim() }
                    .filter { it.isNotEmpty() && !it.startsWith("#") }
                    .map { it.lowercase(Locale.ROOT) }
                    .distinct()
                    .toList()
            }
        } catch (_: Exception) {
            emptyList()
        }
        if (out.isNotEmpty()) cache[name] = out
        return out
    }

    fun reload() = cache.clear()
}
