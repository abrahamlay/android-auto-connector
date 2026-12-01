package com.aaconnector.transport

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/**
 * P0: Auto-start Android Auto head unit server without manual user steps.
 *
 * AA-Bridge requires user to: open AA → ⋮ → Start head unit server every reboot.
 * This attempts to automate it via direct Intent launch.
 */
object AutoStartAAServer {

    private const val AA_PACKAGE = "com.google.android.projection.gearhead"
    private const val AA_SERVER_ACTIVITY = "com.google.android.projection.gearhead.companion.SwitchToDrivingActivity"

    /**
     * Check if Android Auto developer mode server can be started.
     */
    fun isAAInstalled(context: Context): Boolean {
        return try {
            context.packageManager.getPackageInfo(AA_PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    /**
     * Attempt to launch AA head unit server programmatically.
     * Requires AA developer mode to be enabled (tap version 10 times).
     *
     * Returns true if intent was dispatched, false if AA not available.
     */
    fun startServer(context: Context): Boolean {
        if (!isAAInstalled(context)) return false

        return try {
            // Method 1: Direct activity launch
            val intent = Intent().apply {
                component = ComponentName(AA_PACKAGE, AA_SERVER_ACTIVITY)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            try {
                // Method 2: Launch AA settings where user taps start
                val intent = context.packageManager.getLaunchIntentForPackage(AA_PACKAGE)
                intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (intent != null) {
                    context.startActivity(intent)
                    true
                } else false
            } catch (_: Exception) {
                false
            }
        }
    }

    /**
     * Use Accessibility Service to auto-tap "Start head unit server" menu item.
     * Requires user to grant accessibility permission to our app.
     * This is the most reliable automation method but needs setup.
     */
    fun isAccessibilityServiceEnabled(context: Context, serviceName: String): Boolean {
        val prefString = android.provider.Settings.Secure.getString(
            context.contentResolver,
            android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return prefString.split(':').any { it.contains(serviceName) }
    }
}
