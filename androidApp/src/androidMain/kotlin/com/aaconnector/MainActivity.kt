package com.aaconnector

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import com.aaconnector.screens.HomeScreen
import com.aaconnector.theme.AppTheme
import com.aaconnector.service.UsbLinkForegroundService

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as ConnectorApplication

        setContent {
            AppTheme {
                HomeScreen(
                    manager = app.connectionManager,
                    onConnectUsb = { startUsbService() },
                    onConnectWireless = { startUsbService(wireless = true) },
                    onDisconnect = { stopService(Intent(this, UsbLinkForegroundService::class.java)) },
                    onNavigateSettings = { startActivity(Intent(this, com.aaconnector.settings.SettingsActivity::class.java)) },
                    onNavigateDiagnostics = { startActivity(Intent(this, com.aaconnector.diagnostics.ConnectionDiagnosticsActivity::class.java)) }
                )
            }
        }
    }

    private fun startUsbService(wireless: Boolean = false) {
        val intent = Intent(this, UsbLinkForegroundService::class.java)
        if (wireless) intent.action = UsbLinkForegroundService.ACTION_START_WIRELESS
        startForegroundService(intent)
    }
}
