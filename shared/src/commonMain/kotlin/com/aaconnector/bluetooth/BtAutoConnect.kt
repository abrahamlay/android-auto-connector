package com.aaconnector.bluetooth

/**
 * P0: Auto-connect Bluetooth when USB/WiFi connection established.
 * Handles A2DP (media) and HFP (calls) profiles.
 */
expect class BtAutoConnect {
    fun isBluetoothEnabled(): Boolean
    fun isPairedWithCar(carMac: String): Boolean
    suspend fun connectA2dp(carMac: String): Boolean
    suspend fun connectHfp(carMac: String): Boolean
    fun disconnectAll()
}
