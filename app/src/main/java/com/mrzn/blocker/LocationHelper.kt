/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import java.util.Locale
import java.util.concurrent.Executors

object LocationHelper {

    data class LocResult(val lat: Double, val lon: Double, val cityName: String)

    private const val PREFS = "mrzn_settings"
    private const val TIMEOUT_MS = 18_000L
    private const val FRESH_AGE_MS = 30L * 60 * 1000L
    private val geoExecutor = Executors.newSingleThreadExecutor()

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun requestLocation(context: Context, forceFresh: Boolean = false, callback: (LocResult?) -> Unit) {
        val appCtx = context.applicationContext
        if (!hasLocationPermission(appCtx)) {
            callback(getSavedLocation(appCtx))
            return
        }

        val lm = appCtx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (lm == null) {
            callback(getSavedLocation(appCtx))
            return
        }

        val mainHandler = Handler(Looper.getMainLooper())
        var isDone = false
        var bestLastKnown: Location? = null

        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }

        for (p in providers) {
            try {
                val loc = lm.getLastKnownLocation(p)
                if (loc != null && isBetterLocation(loc, bestLastKnown)) {
                    bestLastKnown = loc
                }
            } catch (_: SecurityException) {
            } catch (_: Exception) {}
        }

        // If we have a recent (< 30 min) location and caller didn't explicitly tap Refresh, return immediately
        if (!forceFresh && bestLastKnown != null &&
            System.currentTimeMillis() - bestLastKnown.time < FRESH_AGE_MS
        ) {
            processLocation(appCtx, bestLastKnown, callback)
            return
        }

        val cancelSignal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) CancellationSignal() else null
        var activeListener: LocationListener? = null

        fun finishWith(location: Location?) {
            if (isDone) return
            isDone = true
            mainHandler.removeCallbacksAndMessages(null)
            try { activeListener?.let { lm.removeUpdates(it) } } catch (_: Exception) {}
            try { cancelSignal?.cancel() } catch (_: Exception) {}
            if (location != null) {
                processLocation(appCtx, location, callback)
            } else if (bestLastKnown != null) {
                processLocation(appCtx, bestLastKnown, callback)
            } else {
                callback(getSavedLocation(appCtx))
            }
        }

        val timeoutRunnable = Runnable { finishWith(null) }
        mainHandler.postDelayed(timeoutRunnable, TIMEOUT_MS)

        // Android 11+ modern single-shot fused/network/gps lookup
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val targetProvider = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && isProviderEnabledSafe(lm, LocationManager.FUSED_PROVIDER) ->
                    LocationManager.FUSED_PROVIDER
                isProviderEnabledSafe(lm, LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                isProviderEnabledSafe(lm, LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                else -> null
            }
            if (targetProvider != null) {
                try {
                    lm.getCurrentLocation(
                        targetProvider,
                        cancelSignal,
                        appCtx.mainExecutor
                    ) { loc ->
                        if (loc != null) finishWith(loc)
                    }
                } catch (_: SecurityException) {
                } catch (_: Exception) {}
            }
        }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                finishWith(location)
            }
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        activeListener = listener

        var requested = false
        for (p in providers) {
            if (p == LocationManager.PASSIVE_PROVIDER) continue
            try {
                if (isProviderEnabledSafe(lm, p)) {
                    lm.requestLocationUpdates(p, 1000L, 0f, listener, Looper.getMainLooper())
                    requested = true
                }
            } catch (_: SecurityException) {
            } catch (_: Exception) {}
        }

        if (!requested && Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            mainHandler.removeCallbacks(timeoutRunnable)
            finishWith(bestLastKnown)
        }
    }

    private fun isProviderEnabledSafe(lm: LocationManager, provider: String): Boolean {
        return try { lm.isProviderEnabled(provider) } catch (_: Exception) { false }
    }

    private fun isBetterLocation(candidate: Location, currentBest: Location?): Boolean {
        if (currentBest == null) return true
        val timeDelta = candidate.time - currentBest.time
        if (timeDelta > 2 * 60_000L) return true
        if (timeDelta < -2 * 60_000L) return false
        return candidate.accuracy <= currentBest.accuracy
    }

    private fun processLocation(context: Context, location: Location, callback: (LocResult?) -> Unit) {
        val mainHandler = Handler(Looper.getMainLooper())
        val lat = location.latitude
        val lon = location.longitude

        // Persist immediately with full double precision + legacy float keys
        saveCoordinates(context, lat, lon, "My Location")

        geoExecutor.execute {
            var city = ""
            try {
                val geocoder = Geocoder(context, Locale.getDefault())
                @Suppress("DEPRECATION")
                val addresses = geocoder.getFromLocation(lat, lon, 1)
                if (!addresses.isNullOrEmpty()) {
                    val a = addresses[0]
                    city = a.locality ?: a.subAdminArea ?: a.adminArea ?: a.countryName ?: ""
                }
            } catch (_: Exception) {}

            if (city.isBlank()) {
                try {
                    val nearest = CityRepository.getNearestCity(lat, lon)
                    if (nearest != null) city = nearest.displayName()
                } catch (_: Exception) {}
            }
            if (city.isBlank()) {
                city = String.format(Locale.US, "%.4f, %.4f", lat, lon)
            }

            saveCoordinates(context, lat, lon, city)
            val result = LocResult(lat, lon, city)
            mainHandler.post { callback(result) }
        }
    }

    private fun saveCoordinates(context: Context, lat: Double, lon: Double, city: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong("user_lat_bits", java.lang.Double.doubleToRawLongBits(lat))
            .putLong("user_lon_bits", java.lang.Double.doubleToRawLongBits(lon))
            .putFloat("user_lat", lat.toFloat())
            .putFloat("user_lon", lon.toFloat())
            .putString("user_city", city)
            .putLong("user_loc_time", System.currentTimeMillis())
            .apply()
    }

    fun getSavedLocation(context: Context): LocResult? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val lat: Double
        val lon: Double
        if (prefs.contains("user_lat_bits") && prefs.contains("user_lon_bits")) {
            lat = java.lang.Double.longBitsToDouble(prefs.getLong("user_lat_bits", 0L))
            lon = java.lang.Double.longBitsToDouble(prefs.getLong("user_lon_bits", 0L))
        } else {
            lat = prefs.getFloat("user_lat", 0f).toDouble()
            lon = prefs.getFloat("user_lon", 0f).toDouble()
        }
        if (lat == 0.0 && lon == 0.0) return null
        val city = prefs.getString("user_city", "My Location") ?: "My Location"
        return LocResult(lat, lon, city)
    }
}
