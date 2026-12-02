package com.aaconnector

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.aaconnector.App
import com.aaconnector.service.UsbLinkForegroundService

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as ConnectorApplication

        setContent {
            App(
                connectionManager = app.connectionManager,
                settingsStore = app.settingsStore,
                onConnectUsb = { startUsbService(wireless = false) },
                onConnectWireless = { startUsbService(wireless = true) },
                                onDisconnect = {
                    val stopIntent = Intent(this, UsbLinkForegroundService::class.java).apply {
                        action = UsbLinkForegroundService.ACTION_STOP
                    }
                    startService(stopIntent)
                    app.connectionManager.disconnect()
                }
            )
        }
    }

    private fun startUsbService(wireless: Boolean = false) {
        val intent = Intent(this, UsbLinkForegroundService::class.java)
        if (wireless) intent.action = UsbLinkForegroundService.ACTION_START_WIRELESS
        startForegroundService(intent)

        // Update ConnectionManager state so UI reflects the change
        val app = application as ConnectorApplication
        if (wireless) {
            app.connectionManager.connectWireless()
        } else {
            app.connectionManager.connectUsb()
        }
    }
}
