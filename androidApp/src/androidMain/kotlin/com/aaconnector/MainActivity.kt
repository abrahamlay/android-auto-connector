package com.aaconnector

import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbAccessory
import android.hardware.usb.UsbManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.aaconnector.permission.PermissionHelper
import com.aaconnector.service.UsbLinkForegroundService
import com.aaconnector.screens.DiagnosticsData

class MainActivity : ComponentActivity() {

    private var testResults: List<String> = emptyList()
    private var testRunning = false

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
        handleUsbAccessory(intent)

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
                diagnosticsData = { currentDiagnostics() },
                onExportLogs = { shareLogs() },
                onOpenBatterySettings = { openBatteryOptimizationSettings() },
                onTestConnection = { runConnectionTest() },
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
        val accessory = (getSystemService(USB_SERVICE) as? UsbManager)?.accessoryList?.firstOrNull()
        if (accessory != null) {
            startAccessorySession(accessory)
            return
        }

        val intent = Intent(this, UsbLinkForegroundService::class.java).apply {
            action = UsbLinkForegroundService.ACTION_START_WIRELESS
        }
        try {
            startForegroundService(intent)
        } catch (e: RuntimeException) {
            com.aaconnector.diagnostics.DiagnosticLogger(this, "phone").log("start wireless service failed: ${e.message}")
        }

        val app = application as ConnectorApplication
        app.connectionManager.connectAutoDetect()
    }

    private fun startAccessorySession(accessory: UsbAccessory) {
        val intent = Intent(this, UsbLinkForegroundService::class.java).apply {
            action = UsbLinkForegroundService.ACTION_START_SESSION
            putExtra(UsbManager.EXTRA_ACCESSORY, accessory)
        }
        try {
            startForegroundService(intent)
        } catch (e: RuntimeException) {
            com.aaconnector.diagnostics.DiagnosticLogger(this, "phone").log("start USB service failed: ${e.message}")
        }
    }

    private fun handleUsbAccessory(intent: Intent?) {
        if (intent?.action != UsbManager.ACTION_USB_ACCESSORY_ATTACHED) return
        @Suppress("DEPRECATION")
        val accessory = intent.getParcelableExtra<UsbAccessory>(UsbManager.EXTRA_ACCESSORY) ?: return
        startAccessorySession(accessory)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetConnect(intent)
        handleUsbAccessory(intent)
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

    private fun currentDiagnostics(): com.aaconnector.screens.DiagnosticsData {
        val snapshot = com.aaconnector.connection.ConnectionStateHolder.snapshot
        val mirrorFps = com.aaconnector.diagnostics.PerfStats.mirrorFps()
        val health = when {
            snapshot.phase == com.aaconnector.connection.ConnectionPhase.STREAMING && mirrorFps >= 20f -> "Excellent"
            snapshot.phase == com.aaconnector.connection.ConnectionPhase.STREAMING -> "Unstable"
            snapshot.phase == com.aaconnector.connection.ConnectionPhase.RECONNECTING -> "Reconnecting"
            snapshot.phase == com.aaconnector.connection.ConnectionPhase.ERROR -> "Failed"
            else -> "Not connected"
        }
        return com.aaconnector.screens.DiagnosticsData(
            connection = snapshot.phase.name.lowercase().replace('_', ' '),
            link = snapshot.link.name.lowercase(),
            car = snapshot.carName ?: snapshot.target?.name ?: "--",
            health = health,
            mirrorFps = mirrorFps.toInt(),
            mirrorKbps = com.aaconnector.diagnostics.PerfStats.mirrorKbps().toInt(),
            aaFps = com.aaconnector.diagnostics.PerfStats.aaFps().toInt(),
            aaKbps = com.aaconnector.diagnostics.PerfStats.aaKbps().toInt(),
            framesDropped = com.aaconnector.diagnostics.PerfStats.mirrorFramesDropped,
            decoderMisses = com.aaconnector.diagnostics.PerfStats.aaDecoderMisses,
            reconnects = com.aaconnector.diagnostics.PerfStats.aaReconnects,
            bytesRead = snapshot.bytesRead,
            lastError = snapshot.lastError ?: "--",
            history = com.aaconnector.diagnostics.ConnectionHistory.recent(this).map { it.summary() },
            testResults = testResults,
            testRunning = testRunning,
        )
    }

    private fun shareLogs() {
        val intent = com.aaconnector.diagnostics.DiagnosticLogger(this, "export").shareAllLogsIntent()
        startActivity(Intent.createChooser(intent, "Export connection logs"))
    }

    private fun runConnectionTest() {
        testRunning = true
        testResults = listOf("Running connection checks…")
        window.decorView.post {
            val results = mutableListOf<String>()
            val missing = PermissionHelper.getMissingPermissions(this)
            results += if (missing.isEmpty()) "✓ Runtime permissions granted" else "✗ Missing permissions: ${missing.joinToString()}"
            results += if (isUsbAccessoryConnected()) "✓ USB accessory detected" else "– USB accessory not detected"
            val connectivity = getSystemService(ConnectivityManager::class.java)
            val network = connectivity?.activeNetwork
            val caps = network?.let { connectivity.getNetworkCapabilities(it) }
            val wifi = getSystemService(WifiManager::class.java)
            val wifiReady = wifi?.isWifiEnabled == true || caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            results += if (wifiReady) "✓ Wi-Fi is enabled" else "✗ Wi-Fi is disabled"
            val bluetooth = BluetoothAdapter.getDefaultAdapter()
            results += when {
                bluetooth == null -> "– Bluetooth is not supported"
                bluetooth.isEnabled -> "✓ Bluetooth is enabled"
                else -> "✗ Bluetooth is disabled"
            }
            results += if (com.aaconnector.aa.AndroidAutoServer.isRunning()) "✓ Android Auto Server is listening on 5277" else "✗ Android Auto Server is not listening on 5277"
            val power = getSystemService(PowerManager::class.java)
            results += if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || power.isIgnoringBatteryOptimizations(packageName)) "✓ Battery optimization is not restricting the app" else "! Battery optimization may stop reconnecting"
            testResults = results
            testRunning = false
        }
    }

    private fun openBatteryOptimizationSettings() {
        startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }

    companion object {
        const val ACTION_WIDGET_CONNECT = "com.aaconnector.action.WIDGET_CONNECT"
    }
}
