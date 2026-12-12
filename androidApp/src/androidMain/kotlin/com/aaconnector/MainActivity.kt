package com.aaconnector

import android.Manifest
import android.app.PendingIntent
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbAccessory
import android.hardware.usb.UsbManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.aaconnector.aa.AndroidAutoServer
import com.aaconnector.connection.CarLink
import com.aaconnector.connection.ConnectionMode
import com.aaconnector.connection.ConnectionPhase
import com.aaconnector.connection.ConnectionSnapshot
import com.aaconnector.connection.ConnectionState
import com.aaconnector.connection.ConnectionStateHolder
import com.aaconnector.connection.ProjectionPhase
import com.aaconnector.connection.WirelessPhase
import com.aaconnector.diagnostics.DiagnosticLogger
import com.aaconnector.permission.PermissionHelper
import com.aaconnector.service.UsbLinkForegroundService
import com.aaconnector.usb.matchesDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val usb by lazy { getSystemService(UsbManager::class.java) }
    private var testResults: List<String> = emptyList()
    private var testRunning = false
    private var exportRunning = false
    private var permissionLabels by mutableStateOf(emptyList<String>())
    private var connectOnResume = false
    private var connectAfterPermissions = false
    private var requestedAccessory: UsbAccessory? = null
    private var grantedAccessory: UsbAccessory? = null
    private var usbRequestInProgress by mutableStateOf(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshPermissions()
        if (connectAfterPermissions) {
            connectAfterPermissions = false
            if (supportedAccessory() != null || PermissionHelper.missingWirelessPermissions(this).isEmpty()) {
                connectOnResume = true
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) connect()
            } else {
                reportError("Izin Wi-Fi Direct belum diberikan. Coba lagi atau buka pengaturan izin.")
            }
        }
    }

    private val usbPermissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val accessory = requestedAccessory ?: return
            requestedAccessory = null
            usbRequestInProgress = false
            if (supportedAccessory(accessory) == null || usb?.hasPermission(accessory) != true) {
                reportError("Izin aksesori USB belum diberikan atau kabel terlepas. Coba lagi.")
                return
            }
            grantedAccessory = accessory
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) launchGrantedUsb()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        connectAfterPermissions = savedInstanceState?.getBoolean("connectAfterPermissions") == true
        connectOnResume = savedInstanceState?.getBoolean("connectOnResume") == true
        @Suppress("DEPRECATION")
        val savedAccessory = savedInstanceState?.getParcelable<UsbAccessory>("usbRequest")
        requestedAccessory = savedAccessory
        usbRequestInProgress = savedAccessory != null
        ContextCompat.registerReceiver(this, usbPermissionReceiver, IntentFilter(ACTION_USB_PERMISSION),
            ContextCompat.RECEIVER_NOT_EXPORTED)
        if (savedInstanceState == null) handleLaunchIntent(intent)
        refreshPermissions()

        val app = application as ConnectorApplication
        setContent {
            val snapshot by ConnectionStateHolder.snapshots.collectAsState()
            var screen by rememberSaveable { mutableStateOf(Screen.Home) }
            BackHandler(enabled = screen != Screen.Home) { screen = Screen.Home }
            App(
                screen = screen,
                onNavigate = { screen = it },
                state = snapshot.toUiState(),
                projectionStatus = when (snapshot.projection) {
                    ProjectionPhase.IDLE -> null
                    ProjectionPhase.STARTING -> "Android Auto sedang dimulai…"
                    ProjectionPhase.WAITING -> "Aktifkan Start head unit server di pengaturan Android Auto."
                    ProjectionPhase.READY -> "Video Android Auto diterima."
                    ProjectionPhase.FAILED -> "Android Auto tidak merespons. Coba hentikan dan mulai ulang head unit server."
                },
                peers = if (snapshot.wireless in setOf(WirelessPhase.SEARCHING, WirelessPhase.RECONNECTING)) {
                    snapshot.peers.map { it.address to it.name }
                } else emptyList(),
                onSelectHeadUnit = { address ->
                    startConnection(UsbLinkForegroundService.ACTION_START_WIRELESS) {
                        putExtra(UsbLinkForegroundService.EXTRA_CAR_ADDRESS, address)
                    }
                },
                settingsStore = app.settingsStore,
                missingPermissions = permissionLabels,
                requestingUsb = usbRequestInProgress,
                onRequestPermissions = { requestPermissions(PermissionHelper.missingPermissions(this)) },
                onOpenAppSettings = { openAppSettings() },
                onOpenAndroidAutoSettings = {
                    if (!AndroidAutoServer.openSettings(this)) {
                        Toast.makeText(this, "Pengaturan Android Auto tidak tersedia.", Toast.LENGTH_SHORT).show()
                    }
                },
                onConnect = { connect() },
                diagnosticsData = { currentDiagnostics() },
                onExportLogs = { shareLogs() },
                onOpenBatterySettings = { openBatteryOptimizationSettings() },
                onTestConnection = { runConnectionTest() },
                onDisconnect = {
                    connectOnResume = false
                    requestedAccessory = null
                    grantedAccessory = null
                    usbRequestInProgress = false
                    stopService(Intent(this, UsbLinkForegroundService::class.java))
                    ConnectionStateHolder.update { ConnectionSnapshot() }
                }
            )
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("connectAfterPermissions", connectAfterPermissions)
        outState.putBoolean("connectOnResume", connectOnResume)
        outState.putParcelable("usbRequest", requestedAccessory ?: grantedAccessory)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        unregisterReceiver(usbPermissionReceiver)
        super.onDestroy()
    }

    override fun onPostResume() {
        super.onPostResume()
        refreshPermissions()
        requestedAccessory?.takeIf { usb?.hasPermission(it) == true }?.let {
            requestedAccessory = null
            usbRequestInProgress = false
            grantedAccessory = it
        }
        launchGrantedUsb()
        if (connectOnResume) connect()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent) {
        if (intent.action == ACTION_WIDGET_CONNECT) connectOnResume = true
        if (intent.action != UsbManager.ACTION_USB_ACCESSORY_ATTACHED) return
        val accessory = IntentCompat.getParcelableExtra(intent, UsbManager.EXTRA_ACCESSORY, UsbAccessory::class.java)
        if (accessory != null && supportedAccessory(accessory) != null) connectOnResume = true
    }

    private fun supportedAccessory(expected: UsbAccessory? = null): UsbAccessory? =
        usb?.accessoryList?.firstOrNull { accessory ->
            (expected == null || accessory.matchesDescriptor(expected)) && when (accessory.manufacturer) {
                "Carbit" -> accessory.model == "CarbitDriverOversea"
                "Neusoft" -> accessory.model == "QDriveLink"
                "CarbitLink", "EasyConnection", "QDLink" -> true
                else -> false
            }
        }

    private fun isUsbAccessoryConnected() = supportedAccessory() != null

    private fun connect() {
        connectOnResume = false
        if (usbRequestInProgress) return
        val accessory = supportedAccessory()
        if (accessory != null) {
            if (usb?.hasPermission(accessory) == true) {
                startConnection(UsbLinkForegroundService.ACTION_START_SESSION) {
                    putExtra(UsbManager.EXTRA_ACCESSORY, accessory)
                }
            } else {
                requestedAccessory = accessory
                usbRequestInProgress = true
                val result = PendingIntent.getBroadcast(this, 0, Intent(ACTION_USB_PERMISSION).setPackage(packageName),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                runCatching { checkNotNull(usb).requestPermission(accessory, result) }.onFailure {
                    requestedAccessory = null
                    usbRequestInProgress = false
                    reportError("Permintaan izin aksesori USB gagal. Sambungkan ulang kabel dan coba lagi.")
                }
            }
            return
        }

        val missing = PermissionHelper.missingWirelessPermissions(this)
        if (missing.isNotEmpty()) {
            connectAfterPermissions = true
            requestPermissions(missing)
            return
        }
        startConnection(UsbLinkForegroundService.ACTION_START_WIRELESS)
    }

    private fun launchGrantedUsb() {
        val accessory = grantedAccessory ?: return
        grantedAccessory = null
        if (supportedAccessory(accessory) == null || usb?.hasPermission(accessory) != true) {
            reportError("Aksesori USB terlepas. Sambungkan ulang dan coba lagi.")
            return
        }
        startConnection(UsbLinkForegroundService.ACTION_START_SESSION) {
            putExtra(UsbManager.EXTRA_ACCESSORY, accessory)
        }
    }

    private fun startConnection(action: String, extras: Intent.() -> Unit = {}) {
        val request = Intent(this, UsbLinkForegroundService::class.java).setAction(action).apply(extras)
        runCatching { ContextCompat.startForegroundService(this, request) }.onFailure { error ->
            DiagnosticLogger(this, "phone").log("Could not start bridge service: ${error.message}")
            reportError("Layanan koneksi tidak dapat dimulai. Buka aplikasi di HP dan coba lagi.")
        }
    }

    private fun reportError(message: String) {
        if (ConnectionStateHolder.snapshot.link == CarLink.NONE) {
            ConnectionStateHolder.update { ConnectionSnapshot(phase = ConnectionPhase.ERROR, lastError = message) }
        } else {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun requestPermissions(permissions: Array<String>) {
        if (permissions.isNotEmpty()) permissionLauncher.launch(permissions)
    }

    private fun refreshPermissions() {
        permissionLabels = PermissionHelper.missingPermissions(this).map { permission ->
            when (permission) {
                Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION -> "Lokasi"
                Manifest.permission.RECORD_AUDIO -> "Mikrofon"
                Manifest.permission.BLUETOOTH_CONNECT -> "Bluetooth"
                Manifest.permission.NEARBY_WIFI_DEVICES -> "Perangkat Wi-Fi sekitar"
                Manifest.permission.POST_NOTIFICATIONS -> "Notifikasi"
                else -> permission
            }
        }.distinct()
    }

    private fun openAppSettings() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }

    private fun currentDiagnostics(): com.aaconnector.screens.DiagnosticsData {
        val snapshot = ConnectionStateHolder.snapshot
        val mirrorFps = com.aaconnector.diagnostics.PerfStats.mirrorFps()
        val health = when {
            snapshot.phase == ConnectionPhase.STREAMING && mirrorFps >= 20f -> "Excellent"
            snapshot.phase == ConnectionPhase.STREAMING -> "Unstable"
            snapshot.phase == ConnectionPhase.RECONNECTING -> "Reconnecting"
            snapshot.phase == ConnectionPhase.ERROR -> "Failed"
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
        if (exportRunning) return
        exportRunning = true
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    runCatching { DiagnosticLogger(applicationContext, "export").shareAllLogsIntent() }
                }
                if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@launch
                result.onSuccess { startActivity(Intent.createChooser(it, "Export connection logs")) }
                    .onFailure { Toast.makeText(this@MainActivity, "Gagal menyiapkan log.", Toast.LENGTH_SHORT).show() }
            } finally {
                exportRunning = false
            }
        }
    }

    private fun runConnectionTest() {
        testRunning = true
        testResults = listOf("Running connection checks…")
        window.decorView.post {
            val results = mutableListOf<String>()
            val missing = PermissionHelper.missingPermissions(this)
            results += if (missing.isEmpty()) "✓ Runtime permissions granted" else "✗ Missing permissions: ${missing.joinToString()}"
            results += if (isUsbAccessoryConnected()) "✓ USB accessory detected" else "– USB accessory not detected"
            val connectivity = getSystemService(ConnectivityManager::class.java)
            val network = connectivity?.activeNetwork
            val caps = network?.let { connectivity.getNetworkCapabilities(it) }
            val wifi = getSystemService(WifiManager::class.java)
            val wifiReady = wifi?.isWifiEnabled == true || caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            results += if (wifiReady) "✓ Wi-Fi is enabled" else "✗ Wi-Fi is disabled"
            val bluetooth = getSystemService(BluetoothManager::class.java)?.adapter
            results += when {
                bluetooth == null -> "– Bluetooth is not supported"
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !PermissionHelper.has(this, Manifest.permission.BLUETOOTH_CONNECT) -> "– Bluetooth permission is missing"
                bluetooth.isEnabled -> "✓ Bluetooth is enabled"
                else -> "✗ Bluetooth is disabled"
            }
            results += if (AndroidAutoServer.isRunning()) "✓ Android Auto Server is listening on 5277" else "✗ Android Auto Server is not listening on 5277"
            val power = getSystemService(PowerManager::class.java)
            results += if (power.isIgnoringBatteryOptimizations(packageName)) "✓ Battery optimization is not restricting the app" else "! Battery optimization may stop reconnecting"
            testResults = results
            testRunning = false
        }
    }

    private fun openBatteryOptimizationSettings() {
        runCatching { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
    }

    companion object {
        const val ACTION_WIDGET_CONNECT = "com.aaconnector.action.WIDGET_CONNECT"
        private const val ACTION_USB_PERMISSION = "com.aaconnector.action.USB_PERMISSION"
    }
}

private fun ConnectionSnapshot.toUiState(): ConnectionState = when {
    phase == ConnectionPhase.RECONNECTING || wireless == WirelessPhase.RECONNECTING -> ConnectionState.Reconnecting
    wireless == WirelessPhase.SEARCHING -> ConnectionState.SearchingForCar
    wireless == WirelessPhase.CONNECTING -> ConnectionState.ConnectingWireless
    wireless == WirelessPhase.WIFI_OFF -> ConnectionState.Error("Wi-Fi mati. Aktifkan Wi-Fi dan coba lagi.", true)
    wireless == WirelessPhase.NOT_FOUND -> ConnectionState.Error("Head unit tidak ditemukan. Buka CarbitLink di HUD dan coba lagi.", true)
    wireless == WirelessPhase.FAILED || phase == ConnectionPhase.ERROR ->
        ConnectionState.Error(lastError ?: "Koneksi terputus. Coba lagi.", true)
    phase == ConnectionPhase.ATTACHED || phase == ConnectionPhase.SNIFFING ->
        if (link == CarLink.WIRELESS) ConnectionState.ConnectingWireless else ConnectionState.ConnectingUsb
    phase == ConnectionPhase.STREAMING -> ConnectionState.Connected(
        mode = if (link == CarLink.WIRELESS) ConnectionMode.ANDROID_AUTO_WIRELESS else ConnectionMode.ANDROID_AUTO_USB,
        carName = carName ?: target?.name ?: accessoryManufacturer ?: "Head unit",
    )
    else -> ConnectionState.Idle
}
