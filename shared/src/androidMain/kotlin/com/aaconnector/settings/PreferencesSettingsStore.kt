package com.aaconnector.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager

/**
 * Android implementation of [SettingsStore] backed by SharedPreferences.
 */
class PreferencesSettingsStore(context: Context) : SettingsStore {
    private val prefs: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)

    override fun getProfiles(): List<CarProfile> {
        // TODO: full JSON serialization for profiles
        return emptyList()
    }

    override fun saveProfile(profile: CarProfile) {
        // TODO: serialize to JSON and persist
    }

    override fun deleteProfile(id: String) {
        // TODO: remove from serialized list
    }

    override fun getActiveProfileId(): String? =
        prefs.getString("active_profile_id", null)

    override fun setActiveProfileId(id: String) {
        prefs.edit().putString("active_profile_id", id).apply()
    }

    override fun isSetupComplete(): Boolean =
        prefs.getBoolean("setup_complete", false)

    override fun setSetupComplete(value: Boolean) {
        prefs.edit().putBoolean("setup_complete", value).apply()
    }

    override fun isAutoStartAAServer(): Boolean =
        prefs.getBoolean("auto_start_aa_server", true)

    override fun setAutoStartAAServer(value: Boolean) {
        prefs.edit().putBoolean("auto_start_aa_server", value).apply()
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
}
