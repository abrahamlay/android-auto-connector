package com.aaconnector.geocoding

import android.content.Context
import android.location.Geocoder
import java.util.Locale

/**
 * Android actual: uses platform Geocoder to fill address fields that
 * AA-Bridge left empty in CarFeatures.gps().
 */
actual class ReverseGeocoder {

    private var context: Context? = null

    fun init(ctx: Context) {
        context = ctx
    }

    @Suppress("DEPRECATION")
    actual suspend fun resolve(latitude: Double, longitude: Double): GeoAddress? {
        val ctx = context ?: return null
        if (!Geocoder.isPresent()) return null

        return try {
            val geocoder = Geocoder(ctx, Locale.getDefault())
            val results = geocoder.getFromLocation(latitude, longitude, 1)
            val addr = results?.firstOrNull() ?: return null

            GeoAddress(
                province = addr.adminArea ?: "",
                city = addr.locality ?: addr.subAdminArea ?: "",
                district = addr.subLocality ?: "",
                road = addr.thoroughfare ?: "",
                number = addr.subThoroughfare ?: "",
                poiName = addr.featureName ?: ""
            )
        } catch (_: Exception) {
            null
        }
    }
}
