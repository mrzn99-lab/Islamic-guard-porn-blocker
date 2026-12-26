/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class Goal(
    val id: String,
    val name: String,
    val targetDays: Int,
    val startTime: Long,
    val color: Int,
    val completed: Boolean = false
) {
    fun progressDays(): Int {
        if (completed) return targetDays
        val diff = System.currentTimeMillis() - startTime
        return (diff / (24 * 60 * 60 * 1000L)).toInt().coerceAtLeast(0)
    }

    fun progressPct(): Float {
        if (targetDays <= 0) return 0f
        return (progressDays().toFloat() / targetDays).coerceIn(0f, 1f)
    }

    fun isCompleted(): Boolean = progressDays() >= targetDays
}

object GoalsManager {

    private const val PREF = "iron_goals"
    private const val KEY = "goals"

    private fun prefs(c: Context): SharedPreferences =
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun getAll(c: Context): List<Goal> {
        return try {
            val raw = prefs(c).getString(KEY, "[]") ?: "[]"
            val arr = JSONArray(raw)
            val list = ArrayList<Goal>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(Goal(
                    id = o.optString("id", ""),
                    name = o.optString("name", ""),
                    targetDays = o.optInt("target", 30),
                    startTime = o.optLong("start", System.currentTimeMillis()),
                    color = o.optInt("color", 0xFF00E676.toInt()),
                    completed = o.optBoolean("completed", false)
                ))
            }
            list
        } catch (_: Exception) { emptyList() }
    }

    fun add(c: Context, name: String, targetDays: Int, color: Int = 0xFF00E676.toInt()) {
        try {
            if (targetDays <= 0) return
            val list = getAll(c).toMutableList()
            val id = System.currentTimeMillis().toString()
            list.add(Goal(id, name, targetDays, System.currentTimeMillis(), color, false))
            save(c, list)
        } catch (_: Exception) {}
    }

    fun delete(c: Context, id: String) {
        try {
            val list = getAll(c).filter { it.id != id }
            save(c, list)
        } catch (_: Exception) {}
    }

    fun markCompleted(c: Context, id: String) {
        try {
            val list = getAll(c).map { 
                if (it.id == id) it.copy(completed = true) else it
            }
            save(c, list)
        } catch (_: Exception) {}
    }

    // ★ স্ট্রিক রিসেট হলে সব গোলের startTime আপডেট হবে
    fun resetAllGoalsStartTime(c: Context) {
        try {
            val now = System.currentTimeMillis()
            val list = getAll(c).map { 
                if (!it.completed) it.copy(startTime = now) else it 
            }
            save(c, list)
            AppLog.d("GOALS", "All goals startTime reset")
        } catch (_: Exception) {}
    }

    private fun save(c: Context, list: List<Goal>) {
        try {
            val arr = JSONArray()
            list.forEach { g ->
                val o = JSONObject()
                o.put("id", g.id)
                o.put("name", g.name)
                o.put("target", g.targetDays)
                o.put("start", g.startTime)
                o.put("color", g.color)
                o.put("completed", g.completed || g.isCompleted())
                arr.put(o)
            }
            prefs(c).edit().putString(KEY, arr.toString()).apply()
        } catch (_: Exception) {}
    }
}
