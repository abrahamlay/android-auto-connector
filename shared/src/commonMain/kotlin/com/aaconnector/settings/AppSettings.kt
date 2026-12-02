package com.aaconnector.settings

/**
 * P0: Multi-car profile support.
 * Each car gets its own resolution, orientation, bitrate, and audio config.
 */
data class CarProfile(
    val id: String,
    val name: String,
    val macAddress: String? = null,
    val usbVidPid: Pair<Int, Int>? = null,
    val resolutionWidth: Int = 1920,
    val resolutionHeight: Int = 720,
    val frameRate: Int = 30,
    val bitrateKbps: Int = 6000,
    val orientation: Orientation = Orientation.AUTO,
    val fillMode: FillMode = FillMode.FIT,
    val audioRoute: String = "bt_preferred",
    val adaptiveBitrate: Boolean = true
) {
    enum class Orientation { AUTO, LANDSCAPE, PORTRAIT }
    enum class FillMode { FIT, FILL }
}

/**
 * Common settings interface. Platform actuals persist via SharedPreferences (Android)
 * or other storage.
 */
interface SettingsStore {
    fun getProfiles(): List<CarProfile>
    fun saveProfile(profile: CarProfile)
    fun deleteProfile(id: String)
    fun getActiveProfileId(): String?
    fun setActiveProfileId(id: String)
    fun isSetupComplete(): Boolean
    fun setSetupComplete(value: Boolean)
    fun isAutoStartAAServer(): Boolean
    fun setAutoStartAAServer(value: Boolean)
    fun isAutoConnectBluetooth(): Boolean
    fun setAutoConnectBluetooth(value: Boolean)
    fun isVerboseLogging(): Boolean
    fun setVerboseLogging(value: Boolean)
    fun isAutoReconnect(): Boolean
    fun setAutoReconnect(value: Boolean)
}
