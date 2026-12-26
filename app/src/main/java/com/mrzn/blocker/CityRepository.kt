/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import org.json.JSONArray

data class City(
    val name: String,
    val country: String,
    val lat: Double,
    val lon: Double
) {
    fun displayName() = "$name, $country"
}

object CityRepository {
    private var cities: List<City> = emptyList()

    fun init(context: Context) {
        if (cities.isNotEmpty()) return
        try {
            val inputStream = context.assets.open("cities.json")
            val jsonStr = inputStream.bufferedReader().use { it.readText() }
            val arr = JSONArray(jsonStr)
            val list = mutableListOf<City>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(City(
                    name = obj.getString("name"),
                    country = obj.getString("country"),
                    lat = obj.getDouble("lat"),
                    lon = obj.getDouble("lon")
                ))
            }
            cities = list.sortedBy { it.name }
            AppLog.d("CITY", "Loaded ${cities.size} cities")
        } catch (e: Exception) {
            AppLog.e("CITY", "Failed to load cities: ${e.message}")
        }
    }

    fun search(query: String): List<City> {
        if (query.isBlank()) return emptyList()
        val lower = query.lowercase()
        return cities.filter { 
            it.name.lowercase().contains(lower) || 
            it.country.lowercase().contains(lower) 
        }
    }

    fun getAll(): List<City> = cities

    // ★ নিকটতম শহর বের করা (GPS লোকেশনের জন্য)
    fun getNearestCity(lat: Double, lon: Double): City? {
        if (cities.isEmpty()) return null
        var nearest: City? = null
        var minDist = Double.MAX_VALUE
        
        for (city in cities) {
            val r = 6371.0 // Earth radius in km
            val lat1 = Math.toRadians(lat)
            val lon1 = Math.toRadians(lon)
            val lat2 = Math.toRadians(city.lat)
            val lon2 = Math.toRadians(city.lon)
            
            val dLat = lat2 - lat1
            val dLon = lon2 - lon1
            val a = Math.sin(dLat/2) * Math.sin(dLat/2) +
                    Math.cos(lat1) * Math.cos(lat2) *
                    Math.sin(dLon/2) * Math.sin(dLon/2)
            val c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1-a))
            val dist = r * c
            
            if (dist < minDist) {
                minDist = dist
                nearest = city
            }
        }
        return nearest
    }
}
