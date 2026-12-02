package com.aaconnector

import android.content.Intent
import android.hardware.usb.UsbManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.aaconnector.permission.PermissionHelper
import com.aaconnector.service.UsbLinkForegroundService

class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.values.all { it }
        if (allGranted) {
            startAutoDetectService()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as ConnectorApplication

        handleWidgetConnect(intent)

        // Wire USB detection into ConnectionManager
        app.connectionManager.isUsbAttached = { isUsbAccessoryConnected() }

        setContent {
            App(
                connectionManager = app.connectionManager,
                settingsStore = app.settingsStore,
                hasPermissions = { PermissionHelper.hasAllPermissions(this) },
                onRequestPermissions = {
                    val missing = PermissionHelper.getMissingPermissions(this)
                    if (missing.isNotEmpty()) {
                        permissionLauncher.launch(missing)
                    }
                },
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

    private fun startAutoDetectService() {
        val intent = Intent(this, UsbLinkForegroundService::class.java)
        startForegroundService(intent)

        val app = application as ConnectorApplication
        app.connectionManager.connectAutoDetect()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetConnect(intent)
    }

    private fun handleWidgetConnect(intent: Intent?) {
        if (intent?.action != ACTION_WIDGET_CONNECT) return
        // Widget launches the Activity so the normal runtime-permission flow remains in control.
        val missing = PermissionHelper.getMissingPermissions(this)
        if (missing.isEmpty()) {
            startAutoDetectService()
        } else {
            permissionLauncher.launch(missing)
        }
    }

    private fun isUsbAccessoryConnected(): Boolean {
        val usbManager = getSystemService(USB_SERVICE) as? UsbManager ?: return false
        return usbManager.accessoryList?.isNotEmpty() == true
    }

    companion object {
        const val ACTION_WIDGET_CONNECT = "com.aaconnector.action.WIDGET_CONNECT"
    }
}
