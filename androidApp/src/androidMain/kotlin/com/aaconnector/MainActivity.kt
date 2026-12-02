package com.aaconnector

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
                onConnect = { startAutoDetectService() },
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

    /**
     * Start the foreground service and let ConnectionManager auto-detect
     * USB vs Wireless transport.
     */
    private fun startAutoDetectService() {
        val intent = Intent(this, UsbLinkForegroundService::class.java)
        startForegroundService(intent)

        val app = application as ConnectorApplication
        app.connectionManager.connectAutoDetect()
    }
}
