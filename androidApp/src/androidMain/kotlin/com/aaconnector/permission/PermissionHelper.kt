package com.aaconnector.permission

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Manages runtime permission checks for Android Auto Connector.
 * All permissions are already declared in AndroidManifest.xml;
 * this helper checks which ones need runtime approval.
 */
object PermissionHelper {

    /**
     * Returns the list of permissions that must be requested at runtime
     * based on the current Android version.
     */
    fun getRequiredPermissions(): List<String> {
        val perms = mutableListOf<String>()

        // Location needed for Wi-Fi scanning on all API levels
        perms.add(Manifest.permission.ACCESS_FINE_LOCATION)
        perms.add(Manifest.permission.ACCESS_COARSE_LOCATION)

        // Bluetooth Connect required from API 31+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms.add(Manifest.permission.BLUETOOTH_CONNECT)
        }

        // Nearby Wi-Fi devices required from API 33+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.NEARBY_WIFI_DEVICES)
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        return perms
    }

    /**
     * Check if all required runtime permissions are currently granted.
     */
    fun hasAllPermissions(context: Context): Boolean {
        return getMissingPermissions(context).isEmpty()
    }

    /**
     * Returns only the permissions that are NOT yet granted.
     * Pass this to the permission launcher.
     */
    fun getMissingPermissions(context: Context): Array<String> {
        return getRequiredPermissions()
            .filter { perm ->
                ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
            }
            .toTypedArray()
    }

    /**
     * Human-readable explanation of why each permission group is needed,
     * shown to the user before requesting.
     */
    fun getPermissionExplanation(permission: String): String = when (permission) {
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION ->
            "Dibutuhkan untuk menemukan head unit via Wi-Fi dan Bluetooth."
        Manifest.permission.BLUETOOTH_CONNECT ->
            "Dibutuhkan untuk terhubung otomatis ke head unit via Bluetooth."
        Manifest.permission.NEARBY_WIFI_DEVICES ->
            "Dibutuhkan untuk koneksi nirkabel langsung ke head unit tanpa router."
        Manifest.permission.POST_NOTIFICATIONS ->
            "Dibutuhkan untuk menampilkan status koneksi di notifikasi HP Anda."
        else -> "Dibutuhkan agar aplikasi berfungsi dengan baik."
    }
}
