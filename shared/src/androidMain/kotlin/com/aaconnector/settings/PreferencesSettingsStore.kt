package com.aaconnector.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager

/**
 * Android implementation of [SettingsStore] backed by SharedPreferences.
 */
class PreferencesSettingsStore(private val context: Context) : SettingsStore {
    private val prefs: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)

    override fun getProfiles(): List<CarProfile> {
        val raw = prefs.getString(PROFILES_KEY, null) ?: return emptyList()
        return runCatching {
            val array = org.json.JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                runCatching { decodeProfile(array.getJSONObject(index)) }.getOrNull()
            }
        }.getOrDefault(emptyList())
    }

    override fun saveProfile(profile: CarProfile) {
        val profiles = getProfiles().filterNot { it.id == profile.id } + profile
        prefs.edit().putString(PROFILES_KEY, org.json.JSONArray(profiles.map(::encodeProfile)).toString()).apply()
    }

    override fun deleteProfile(id: String) {
        val profiles = getProfiles().filterNot { it.id == id }
        prefs.edit().putString(PROFILES_KEY, org.json.JSONArray(profiles.map(::encodeProfile)).toString())
            .removeIfActive(id)
            .apply()
    }

    override fun getActiveProfileId(): String? =
        prefs.getString("active_profile_id", null)

    override fun setActiveProfileId(id: String) {
        prefs.edit().putString("active_profile_id", id).apply()
    }

    internal fun applyActiveProfile() {
        val profile = getProfiles().firstOrNull { it.id == getActiveProfileId() }
        if (profile == null) {
            CarProfiles.applyDefaultIfAny(context)
            return
        }
        prefs.edit()
            .putString("video_resolution_mode", "custom")
            .putString("video_resolution_custom_width", profile.resolutionWidth.coerceIn(640, 3840).toString())
            .putString("video_resolution_custom_height", profile.resolutionHeight.coerceIn(360, 2160).toString())
            .putString("video_frame_rate", profile.frameRate.coerceIn(24, 60).toString())
            .putString("video_bitrate_kbps", profile.bitrateKbps.coerceIn(1000, 10000).toString())
            .putString("car_orientation", profile.orientation.name.lowercase())
            .putString("aa_fill_mode", profile.fillMode.name.lowercase())
            .putString("aa_audio_route", profile.audioRoute)
            .putBoolean("adaptive_bitrate", profile.adaptiveBitrate)
            .apply()
    }

    override fun isSetupComplete(): Boolean =
        prefs.getBoolean("setup_complete", false)

    override fun setSetupComplete(value: Boolean) {
        prefs.edit().putBoolean("setup_complete", value).apply()
    }

    override fun isAutoConnectBluetooth(): Boolean =
        prefs.getBoolean("auto_connect_bluetooth", true)

    override fun setAutoConnectBluetooth(value: Boolean) {
        prefs.edit().putBoolean("auto_connect_bluetooth", value).apply()
    }

    override fun isVerboseLogging(): Boolean =
        prefs.getBoolean("debug_verbose_logging", false)

    override fun setVerboseLogging(value: Boolean) {
        prefs.edit().putBoolean("debug_verbose_logging", value).apply()
    }

    override fun isAutoReconnect(): Boolean =
        prefs.getBoolean("auto_reconnect_usb", true)

    override fun setAutoReconnect(value: Boolean) {
        prefs.edit().putBoolean("auto_reconnect_usb", value).apply()
    }

    private fun encodeProfile(profile: CarProfile): org.json.JSONObject = org.json.JSONObject().apply {
        put("id", profile.id)
        put("name", profile.name)
        put("macAddress", profile.macAddress)
        profile.usbVidPid?.let {
            put("usbVid", it.first)
            put("usbPid", it.second)
        }
        put("resolutionWidth", profile.resolutionWidth)
        put("resolutionHeight", profile.resolutionHeight)
        put("frameRate", profile.frameRate)
        put("bitrateKbps", profile.bitrateKbps)
        put("orientation", profile.orientation.name)
        put("fillMode", profile.fillMode.name)
        put("audioRoute", profile.audioRoute)
        put("adaptiveBitrate", profile.adaptiveBitrate)
    }

    private fun decodeProfile(json: org.json.JSONObject): CarProfile = CarProfile(
        id = json.getString("id"),
        name = json.getString("name"),
        macAddress = json.optString("macAddress").takeUnless { it.isBlank() },
        usbVidPid = if (json.has("usbVid") && json.has("usbPid")) {
            json.getInt("usbVid") to json.getInt("usbPid")
        } else null,
        resolutionWidth = json.optInt("resolutionWidth", 1920),
        resolutionHeight = json.optInt("resolutionHeight", 720),
        frameRate = json.optInt("frameRate", 30),
        bitrateKbps = json.optInt("bitrateKbps", 6000),
        orientation = runCatching { CarProfile.Orientation.valueOf(json.optString("orientation", "AUTO")) }
            .getOrDefault(CarProfile.Orientation.AUTO),
        fillMode = runCatching { CarProfile.FillMode.valueOf(json.optString("fillMode", "FIT")) }
            .getOrDefault(CarProfile.FillMode.FIT),
        audioRoute = json.optString("audioRoute", "bt_preferred"),
        adaptiveBitrate = json.optBoolean("adaptiveBitrate", true),
    )

    private fun SharedPreferences.Editor.removeIfActive(id: String): SharedPreferences.Editor =
        if (getActiveProfileId() == id) remove("active_profile_id") else this

    private companion object {
        const val PROFILES_KEY = "car_profiles_json"
    }
}
