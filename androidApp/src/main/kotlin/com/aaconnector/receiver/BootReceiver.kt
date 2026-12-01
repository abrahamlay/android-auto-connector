package com.aaconnector.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.aaconnector.transport.AutoStartAAServer

/**
 * P0: On boot, auto-start Android Auto head unit server if setting enabled.
 * Eliminates the manual "open AA → ⋮ → Start head unit server" step.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val prefs = context.getSharedPreferences("connector_settings", Context.MODE_PRIVATE)
        val autoStart = prefs.getBoolean("auto_start_aa_server", true)

        if (autoStart && AutoStartAAServer.isAAInstalled(context)) {
            AutoStartAAServer.startServer(context)
        }
    }
}
