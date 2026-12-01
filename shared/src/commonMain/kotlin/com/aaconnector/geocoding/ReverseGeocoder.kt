package com.aaconnector.geocoding

/**
 * P0: Reverse geocoding for GPS coordinates.
 * AA-Bridge left address fields empty; we fill them.
 */
expect class ReverseGeocoder {
    suspend fun resolve(latitude: Double, longitude: Double): GeoAddress?
}

data class GeoAddress(
    val province: String = "",
    val city: String = "",
    val district: String = "",
    val road: String = "",
    val number: String = "",
    val poiName: String = ""
)
