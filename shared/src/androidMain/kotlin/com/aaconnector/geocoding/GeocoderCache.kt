package com.aaconnector.geocoding

import android.content.Context
import android.location.Geocoder
import android.os.Handler
import android.os.Looper
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

/**
 * P0: synchronous reverse geocoding with a position cache, callable from the
 * PXC reply path (a worker thread). Geocoder calls are throttled: one lookup
 * per [MIN_INTERVAL_MS] and only when the position moved [MIN_MOVE_M] meters,
 * because the head unit polls GPS every second.
 */
class GeocoderCache(private val context: Context) {

    data class Address(
        val province: String?, val city: String?, val district: String?,
        val road: String?, val number: String?, val poiName: String?,
    )

    private data class CacheEntry(val lon: Double, val lat: Double, val at: Long, val address: Address?)

    private val cache = AtomicReference<CacheEntry?>(null)
    private val main = Handler(Looper.getMainLooper())

    fun resolve(lon: Double, lat: Double): Address? {
        val now = System.currentTimeMillis()
        cache.get()?.let { hit ->
            val moved = movedMeters(hit.lon, hit.lat, lon, lat)
            if (now - hit.at < MIN_INTERVAL_MS && moved < MIN_MOVE_M) return hit.address
        }
        val address = lookup(lon, lat) ?: cache.get()?.address
        cache.set(CacheEntry(lon, lat, now, address))
        return address
    }

    /** Geocoder.getFromLocation blocks; run off the caller's PXC thread safely on any thread. */
    @Suppress("DEPRECATION")
    private fun lookup(lon: Double, lat: Double): Address? {
        if (!Geocoder.isPresent()) return null
        return try {
            val results = Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)
            val a = results?.firstOrNull() ?: return null
            Address(
                province = a.adminArea, city = a.locality ?: a.subAdminArea, district = a.subLocality,
                road = a.thoroughfare, number = a.subThoroughfare, poiName = a.featureName,
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun movedMeters(lon1: Double, lat1: Double, lon2: Double, lat2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val h = Math.sin(dLat / 2).pow2() + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2).pow2()
        return 2 * 6_371_000.0 * Math.asin(Math.sqrt(h))
    }

    private fun Double.pow2() = this * this

    private companion object {
        const val MIN_INTERVAL_MS = 30_000L
        const val MIN_MOVE_M = 50.0
    }
}
