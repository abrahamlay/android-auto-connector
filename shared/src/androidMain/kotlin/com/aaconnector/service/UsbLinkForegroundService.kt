package com.aaconnector.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.LocationManager
import com.aaconnector.link.CarSession
import android.hardware.usb.UsbAccessory
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.aaconnector.connection.ConnectionPhase
import com.aaconnector.connection.ConnectionSnapshot
import com.aaconnector.connection.ConnectionStateHolder
import com.aaconnector.connection.ProjectionPhase
import com.aaconnector.shared.R
import com.aaconnector.settings.AppSettings
import com.aaconnector.usb.matchesDescriptor
import com.aaconnector.connection.CarLink
import com.aaconnector.connection.WirelessPhase
import com.aaconnector.diagnostics.AdbHandshakeProbe
import com.aaconnector.diagnostics.DiagnosticLogger
import com.aaconnector.link.QdTransport
import com.aaconnector.link.SocketTransport
import com.aaconnector.wireless.CarHello
import com.aaconnector.wireless.CarMatch
import com.aaconnector.wireless.NearbyDevice
import com.aaconnector.wireless.RememberedCar
import com.aaconnector.wireless.WirelessLink
import com.aaconnector.wireless.findCar
import com.aaconnector.wireless.listOrder
import java.net.InetAddress
import com.aaconnector.diagnostics.UsbSnifferDiagnostic

/** Owns the head-unit transport, its foreground notification and all reconnect work. */
class UsbLinkForegroundService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var wakeLock: PowerManager.WakeLock? = null
    private var sniffer: UsbSnifferDiagnostic? = null
    private var adbProbe: AdbHandshakeProbe? = null
    private var session: CarSession? = null
    private var pendingAccessory: UsbAccessory? = null
    private var cableTimeout: Runnable? = null
    private var foreground = false
    private var transportReconnectAttempts = 0
    private var transportReconnectRunnable: Runnable? = null
    private var stopping = false

    private val wirelessLog by lazy { DiagnosticLogger(this, "wireless") }
    private val phoneLog by lazy { DiagnosticLogger(this, "phone") }
    private var wirelessLink: WirelessLink? = null
    private var wirelessTarget: RememberedCar? = null
    private var connectingTo: String? = null
    private var carHost: Pair<String, InetAddress?>? = null
    private var helloThread: Thread? = null
    private var wirelessStreamed = false
    private var wirelessTimeout: Runnable? = null
    private var reconnectUntil = 0L

    private var bluetoothReconnectAttempts = 0
    private var bluetoothReconnectRunnable: Runnable? = null
    private var bluetoothStreaming = false
    private var bluetoothJob: kotlinx.coroutines.Job? = null
    private var historySessionActive = false

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!bluetoothStreaming || stopping) return
            val device = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            if (!BtAutoConnect.isCarAudioDevice(context, device)) return
            when (intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1)) {
                BluetoothProfile.STATE_CONNECTED -> {
                    bluetoothReconnectAttempts = 0
                    bluetoothReconnectRunnable?.let(handler::removeCallbacks)
                    bluetoothReconnectRunnable = null
                    wirelessLog.log("Car A2DP connected")
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (intent.getIntExtra(BluetoothProfile.EXTRA_PREVIOUS_STATE, -1) == BluetoothProfile.STATE_CONNECTED) {
                        scheduleBluetoothReconnect()
                    }
                }
            }
        }
    }

    private val stateListener: (ConnectionSnapshot) -> Unit = { snapshot ->
        handler.post {
            if (!foreground || stopping || ConnectionStateHolder.snapshot != snapshot) return@post
            updateNotification(snapshot)
            if (snapshot.phase == ConnectionPhase.STREAMING) {
                cancelCableTimeout()
                transportReconnectAttempts = 0
                if (snapshot.link == CarLink.WIRELESS && snapshot.wireless != WirelessPhase.IDLE) {
                    onWirelessStreaming()
                }
                if (!historySessionActive) {
                    com.aaconnector.diagnostics.ConnectionHistory.recordStart(this, snapshot)
                    historySessionActive = true
                }
                if (!bluetoothStreaming) {
                    bluetoothStreaming = true
                    bluetoothReconnectAttempts = 0
                    connectBluetooth()
                }
                if (!AppSettings.carConnectedOnce(this)) AppSettings.setCarConnectedOnce(this)
            } else if (snapshot.phase == ConnectionPhase.ERROR && session == null && pendingAccessory != null &&
                transportReconnectRunnable == null) {
                stopSelfCleanly()
            }
        }
    }

    private val detachReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val accessory = IntentCompat.getParcelableExtra(intent, UsbManager.EXTRA_ACCESSORY, UsbAccessory::class.java)
            val pending = pendingAccessory ?: return
            if (accessory == null || !pending.matchesDescriptor(accessory)) return
            val manager = getSystemService(UsbManager::class.java)
            if (manager?.accessoryList?.any { it.matchesDescriptor(pending) && manager.hasPermission(it) } == true) {
                return
            }
            Log.i(TAG, "Head unit USB detached")
            stopSelfCleanly(resetState = true)
        }
    }

    // Testers report car blackouts on screen lock; this puts the lock next to them in the log.
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) =
            phoneLog.log(intent.action.orEmpty().substringAfterLast('.'))
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        registerReceiver(screenReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF).apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        })
        ConnectionStateHolder.addListener(stateListener)
        val bluetoothFilter = IntentFilter(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
        ContextCompat.registerReceiver(this, bluetoothReceiver, bluetoothFilter, ContextCompat.RECEIVER_EXPORTED)
        ContextCompat.registerReceiver(this, detachReceiver, IntentFilter(UsbManager.ACTION_USB_ACCESSORY_DETACHED),
            ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        Log.i(TAG, "onStartCommand: action=$action")
        if (action == ACTION_STOP) {
            stopSelfCleanly(resetState = true)
            return START_NOT_STICKY
        }
        if (intent == null || action !in START_ACTIONS) {
            if (!foreground) stopSelfResult(startId)
            return START_NOT_STICKY
        }
        try {
            if (!foreground) startForegroundConnection()
            when (action) {
                ACTION_START_SNIFFER -> handleUsbStart(intent, ::beginSniffing)
                ACTION_START_ADB_PROBE -> handleUsbStart(intent, ::beginAdbProbe)
                ACTION_START_SESSION -> {
                    handleUsbStart(intent, ::beginSession, skipActiveSession = true)
                }
                ACTION_START_WIRELESS -> {
                    val address = intent.getStringExtra(EXTRA_CAR_ADDRESS)
                    val chosen = ConnectionStateHolder.snapshot.peers
                        .firstOrNull { it.address.equals(address, ignoreCase = true) }
                    if (address == null || chosen != null) {
                        beginWireless(chosen?.let { RememberedCar(it.name, it.address) } ?: AppSettings.wirelessCar(this))
                    }
                }
            }
        } catch (e: RuntimeException) {
            Log.e(TAG, "connection start failed", e)
            fail("Layanan koneksi gagal dimulai. Buka aplikasi di HP dan coba lagi.")
        }
        return START_NOT_STICKY
    }

    private fun handleUsbStart(
        intent: Intent,
        begin: (UsbAccessory) -> Unit,
        skipActiveSession: Boolean = false,
    ) {
        val accessory = IntentCompat.getParcelableExtra(intent, UsbManager.EXTRA_ACCESSORY, UsbAccessory::class.java)
        val manager = getSystemService(UsbManager::class.java)
        if (accessory == null || manager?.accessoryList?.any { it.matchesDescriptor(accessory) } != true || !manager.hasPermission(accessory)) {
            if (session == null && wirelessLink == null) {
                fail("Aksesori USB terlepas atau izin akses belum diberikan. Sambungkan ulang dan coba lagi.")
            }
            return
        }
        if (skipActiveSession && pendingAccessory?.matchesDescriptor(accessory) == true && session != null) return
        closeWireless()
        releaseSession()
        cancelCableTimeout()
        transportReconnectRunnable?.let(handler::removeCallbacks)
        transportReconnectRunnable = null
        transportReconnectAttempts = 0
        pendingAccessory = accessory
        stopping = false
        acquireWakeLock()
        ConnectionStateHolder.update { ConnectionSnapshot(phase = ConnectionPhase.ATTACHED, link = CarLink.CABLE,
            accessoryManufacturer = accessory.manufacturer, accessoryModel = accessory.model) }
        begin(accessory)
    }

    private fun beginSniffing(accessory: UsbAccessory) {
        Log.i(TAG, "beginSniffing: ${accessory.manufacturer}/${accessory.model}")
        adbProbe?.stop()
        sniffer?.stop()
        val s = UsbSnifferDiagnostic(this)
        sniffer = s
        s.start(accessory)
    }

    private fun beginAdbProbe(accessory: UsbAccessory) {
        Log.i(TAG, "beginAdbProbe: ${accessory.manufacturer}/${accessory.model}")
        sniffer?.stop()
        adbProbe?.stop()
        val p = AdbHandshakeProbe(this)
        adbProbe = p
        p.start(accessory)
    }

    private fun beginSession(accessory: UsbAccessory) {
        cancelCableTimeout()
        releaseSession()
        ConnectionStateHolder.update { it.copy(link = CarLink.CABLE, wireless = WirelessPhase.IDLE,
            projection = ProjectionPhase.IDLE, peers = emptyList(), suggestion = null) }
        Log.i(TAG, "beginSession: ${accessory.manufacturer}/${accessory.model}")
        sniffer?.stop()
        sniffer = null
        adbProbe?.stop()
        adbProbe = null
        lateinit var s: CarSession
        s = CarSession(this, accessory) { reason ->
            handler.post {
                Log.i(TAG, "session ended: $reason")
                // A replaced session's end must not stop the service under the new one.
                if (session !== s) return@post
                session = null
                cancelCableTimeout()
                ConnectionStateHolder.update { it.copy(phase = ConnectionPhase.ERROR, lastError = reason, projection = ProjectionPhase.IDLE) }
                if (!stopping && isTransportIoFailure(reason) && pendingAccessory != null) {
                    scheduleTransportReconnect()
                } else {
                    stopSelfCleanly()
                }
            }
        }
        session = s
        if (s.start()) {
            val timeout = Runnable {
                if (session !== s || ConnectionStateHolder.snapshot.phase == ConnectionPhase.STREAMING) return@Runnable
                releaseSession()
                ConnectionStateHolder.update { it.copy(phase = ConnectionPhase.ERROR, lastError = it.lastError ?: "Head unit USB tidak mengirim permintaan video.") }
                scheduleTransportReconnect()
            }
            cableTimeout = timeout
            handler.postDelayed(timeout, CONNECT_TIMEOUT_MS)
        } else {
            releaseSession()
            ConnectionStateHolder.update { it.copy(phase = ConnectionPhase.ERROR, lastError = "Aksesori USB tidak dapat dibuka.") }
            scheduleTransportReconnect()
        }
    }

    private fun releaseSession() {
        val previous = session
        session = null
        previous?.stop()
    }

    private fun cancelCableTimeout() {
        cableTimeout?.let(handler::removeCallbacks)
        cableTimeout = null
    }

    override fun onDestroy() {
        ConnectionStateHolder.removeListener(stateListener)
        if (!stopping) cleanUp(resetState = true)
        handler.removeCallbacksAndMessages(null)
        unregisterReceiver(bluetoothReceiver)
        unregisterReceiver(detachReceiver)
        unregisterReceiver(screenReceiver)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundConnection() {
        val notification = buildNotification(ConnectionStateHolder.snapshot)
        val base = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        val location = if (hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else 0
        val mic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasPermission(Manifest.permission.RECORD_AUDIO)) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else 0
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, base or location or mic)
        } catch (e: SecurityException) {
            if (location == 0 && mic == 0) throw e
            Log.w(TAG, "Optional foreground service types unavailable", e)
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, base)
        }
        foreground = true
    }

    private fun hasPermission(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun needsLocationForWifiDirect() = Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2

    private fun hasFineLocation() = hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)

    // --- wireless ---

    private fun beginWireless(target: RememberedCar?) {
        if (pendingAccessory != null) return
        val isSearching = ConnectionStateHolder.snapshot.wireless == WirelessPhase.SEARCHING ||
            ConnectionStateHolder.snapshot.wireless == WirelessPhase.RECONNECTING
        if (wirelessLink != null && isSearching) {
            if (target != null && target.address != wirelessTarget?.address) {
                wirelessTarget = target
                ConnectionStateHolder.update { it.copy(target = target) }
                attemptWirelessPeer(ConnectionStateHolder.snapshot.peers)
            }
            return
        }
        if (wirelessLink != null) return
        if (needsLocationForWifiDirect() &&
            (!hasFineLocation() || !getSystemService(LocationManager::class.java).isLocationEnabledCompat())) {
            fail("Wi-Fi Direct memerlukan izin lokasi presisi dan layanan lokasi aktif.")
            return
        }
        if (getSystemService(android.net.wifi.WifiManager::class.java)?.isWifiEnabled == false) {
            endWireless(WirelessPhase.WIFI_OFF)
            return
        }
        if (!needsLocationForWifiDirect() && !hasPermission(Manifest.permission.NEARBY_WIFI_DEVICES)) {
            fail("Izinkan perangkat Wi-Fi sekitar di pengaturan HP lalu coba lagi.")
            return
        }
        wirelessLog.log("start wireless: ${target?.name ?: "discovering compatible devices"}")
        stopping = false
        acquireWakeLock()
        wirelessTarget = target
        wirelessStreamed = false
        ConnectionStateHolder.update { ConnectionSnapshot(link = CarLink.WIRELESS, wireless = WirelessPhase.SEARCHING, target = target) }
        wirelessLink = WirelessLink(this, wirelessLog, wirelessListener)
        wirelessLink?.scan()
        armWirelessTimeout(SEARCH_TIMEOUT_MS) { endWireless(WirelessPhase.NOT_FOUND) }
    }

    private fun startWirelessSession(): Boolean {
        releaseSession()
        lateinit var newSession: CarSession
        newSession = CarSession(this, null, keepAndroidAuto = true) { reason ->
            handler.post { if (session === newSession) onWirelessSessionEnded(reason) }
        }
        session = newSession
        return newSession.startWireless()
    }

    private fun LocationManager.isLocationEnabledCompat(): Boolean =
        androidx.core.location.LocationManagerCompat.isLocationEnabled(this)

    private fun attemptWirelessPeer(peers: List<NearbyDevice>) {
        val target = wirelessTarget ?: return
        if (connectingTo != null || carHost != null) return
        when (val match = findCar(peers, target)) {
            is CarMatch.Found -> {
                connectingTo = match.device.address
                val found = target.copy(name = match.device.name)
                wirelessTarget = found
                val reconnecting = reconnectUntil > 0
                ConnectionStateHolder.update {
                    it.copy(wireless = if (reconnecting) WirelessPhase.RECONNECTING else WirelessPhase.CONNECTING,
                        suggestion = null, target = found)
                }
                wirelessLink?.connect(match.device.address)
                if (!reconnecting) armWirelessTimeout(CONNECT_TIMEOUT_MS) { onAttemptFailed() }
            }
            is CarMatch.SameName -> ConnectionStateHolder.update { it.copy(suggestion = match.device) }
            CarMatch.None -> Unit
        }
    }

    private val wirelessListener = object : WirelessLink.Listener {
        override fun onPeers(peers: List<NearbyDevice>) {
            if (stopping) return
            val available = listOrder(peers, wirelessTarget).distinctBy { it.address }
            ConnectionStateHolder.update { it.copy(peers = available) }
            attemptWirelessPeer(available)
        }

        override fun onCarReachable(host: String, local: InetAddress?) {
            if (stopping || connectingTo == null || wirelessLink == null) return
            carHost = host to local
            if (!startWirelessSession()) {
                fail("Port koneksi Wi-Fi Direct sedang dipakai. Coba lagi.")
                return
            }
            val remaining = if (reconnectUntil > 0L) reconnectUntil - android.os.SystemClock.elapsedRealtime() else CONNECT_TIMEOUT_MS
            armWirelessTimeout(remaining.coerceIn(0L, CONNECT_TIMEOUT_MS)) { onAttemptFailed() }
            sendHello(host, local)
        }

        override fun onGroupLost() {
            cancelHello()
            carHost = null
            connectingTo = null
            releaseSession()
            if (stopping || wirelessTarget == null) return
            if (reconnectUntil > 0L) {
                wirelessLink?.scan()
                return
            }
            if (!wirelessStreamed) {
                ConnectionStateHolder.update { it.copy(wireless = WirelessPhase.SEARCHING, phase = ConnectionPhase.DISCONNECTED) }
                wirelessLink?.scan()
                armWirelessTimeout(SEARCH_TIMEOUT_MS) { endWireless(WirelessPhase.NOT_FOUND) }
                return
            }
            if (needsLocationForWifiDirect() && !hasFineLocation()) {
                notifyOpenToReconnect()
                endWireless(WirelessPhase.IDLE)
                return
            }
            wirelessLog.log("link lost -- reconnecting for up to ${RECONNECT_WINDOW_MS / 1000}s")
            reconnectUntil = android.os.SystemClock.elapsedRealtime() + RECONNECT_WINDOW_MS
            ConnectionStateHolder.update { it.copy(wireless = WirelessPhase.RECONNECTING) }
            wirelessLink?.scan()
            armWirelessTimeout(RECONNECT_WINDOW_MS) { endWireless(WirelessPhase.FAILED) }
        }

        override fun onWifiOff() = endWireless(WirelessPhase.WIFI_OFF)
        override fun onUnavailable() = fail("Wi-Fi Direct tidak tersedia atau izin dicabut. Coba lagi.")
    }

    /** Our own name first; CarbitLink's only if the car hasn't connected back within 3 s. */
    private fun sendHello(host: String, local: InetAddress?) {
        cancelHello()
        val connection = carHost
        helloThread = Thread({
            try {
                performHello(host, local, connection)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }, "car-hello").also { it.start() }
    }

    private fun performHello(host: String, local: InetAddress?, connection: Pair<String, InetAddress?>?) {
        val before = SocketTransport.accepted
        for ((label, pkg) in listOf("own" to packageName, "carbitlink" to CarHello.CARBITLINK_PACKAGE)) {
            if (Thread.currentThread().isInterrupted) return
            val answered = CarHello.send(host, local, pkg)
            val until = android.os.SystemClock.elapsedRealtime() + HELLO_WAIT_MS
            while (SocketTransport.accepted == before && android.os.SystemClock.elapsedRealtime() < until) Thread.sleep(100)
            if (SocketTransport.accepted > before) {
                wirelessLog.log("hello answered: $label (reply=$answered)")
                return
            }
            wirelessLog.log("hello as $label: no connect-back (reply=$answered)")
        }
        handler.post { if (!stopping && carHost === connection) onAttemptFailed() }
    }

    private fun cancelHello() {
        helloThread?.interrupt()
        helloThread = null
    }

    /** Gives up, or inside the reconnect window drops the attempt and scans again. */
    private fun onAttemptFailed() {
        val phase = afterFailedAttempt(reconnectUntil, android.os.SystemClock.elapsedRealtime())
        if (phase != null) {
            endWireless(phase)
            return
        }
        wirelessLog.log("attempt failed -- scanning again inside the reconnect window")
        cancelHello()
        connectingTo = null
        carHost = null
        releaseSession()
        wirelessLink?.disconnect()
        wirelessLink?.scan()
        val remaining = reconnectUntil - android.os.SystemClock.elapsedRealtime()
        armWirelessTimeout(remaining.coerceAtLeast(0L)) { endWireless(WirelessPhase.FAILED) }
    }

    private fun onWirelessStreaming() {
        val target = wirelessTarget ?: return
        cancelWirelessTimeout()
        reconnectUntil = 0L
        wirelessStreamed = true
        AppSettings.setWirelessCar(this, target)
        ConnectionStateHolder.update { it.copy(wireless = WirelessPhase.IDLE, suggestion = null) }
        wirelessLog.log("streaming to '${target.name}' -- remembered")
    }

    /** The car closed its connections; a group that is still up gets a fresh session and one more hello. */
    private fun onWirelessSessionEnded(reason: String) {
        session = null
        if (stopping || wirelessLink == null) return
        wirelessLog.log("wireless session ended: $reason")
        ConnectionStateHolder.update { it.copy(phase = ConnectionPhase.ERROR, lastError = reason, projection = ProjectionPhase.IDLE) }
        val host = carHost ?: return
        if (reconnectUntil != 0L) {
            onAttemptFailed()
            return
        }
        reconnectUntil = android.os.SystemClock.elapsedRealtime() + RECONNECT_WINDOW_MS
        ConnectionStateHolder.update { it.copy(wireless = WirelessPhase.RECONNECTING) }
        if (!startWirelessSession()) {
            fail("Port koneksi Wi-Fi Direct tidak dapat dibuka. Coba lagi.")
            return
        }
        armWirelessTimeout(CONNECT_TIMEOUT_MS) { onAttemptFailed() }
        sendHello(host.first, host.second)
    }

    private fun scheduleBluetoothReconnect() {
        if (!bluetoothStreaming || stopping || bluetoothReconnectRunnable != null) return
        if (bluetoothReconnectAttempts >= MAX_BLUETOOTH_RECONNECT_ATTEMPTS) {
            wirelessLog.log("Bluetooth reconnect gave up after $bluetoothReconnectAttempts attempts")
            return
        }
        bluetoothReconnectAttempts++
        val delayMs = BLUETOOTH_RECONNECT_DELAYS_MS[
            minOf(bluetoothReconnectAttempts, BLUETOOTH_RECONNECT_DELAYS_MS.size) - 1
        ]
        wirelessLog.log("Car A2DP disconnected; retry $bluetoothReconnectAttempts in ${delayMs}ms")
        val runnable = Runnable {
            bluetoothReconnectRunnable = null
            if (bluetoothStreaming && !stopping) {
                connectBluetooth()
                scheduleBluetoothReconnect()
            }
        }
        bluetoothReconnectRunnable = runnable
        handler.postDelayed(runnable, delayMs)
    }

    private fun connectBluetooth() {
        if (bluetoothJob?.isActive == true) return
        bluetoothJob = BtAutoConnect.connectPairedCar(this) {
            com.aaconnector.diagnostics.DiagnosticLogger(this, "bt").log(it)
        }
    }

    private fun stopBluetoothReconnect() {
        bluetoothStreaming = false
        bluetoothJob?.cancel()
        bluetoothJob = null
        bluetoothReconnectAttempts = 0
        bluetoothReconnectRunnable?.let { handler.removeCallbacks(it) }
        bluetoothReconnectRunnable = null
    }

    private fun endWireless(phase: WirelessPhase) {
        wirelessLog.log("wireless ended: $phase")
        ConnectionStateHolder.update { it.copy(wireless = phase) }
        stopSelfCleanly()
    }

    private fun closeWireless() {
        cancelWirelessTimeout()
        cancelHello()
        wirelessLink?.let {
            if (connectingTo != null) it.disconnect()
            it.close()
        }
        wirelessLink = null
        wirelessTarget = null
        connectingTo = null
        carHost = null
        reconnectUntil = 0L
    }

    private fun armWirelessTimeout(ms: Long, onTimeout: () -> Unit) {
        cancelWirelessTimeout()
        val r = Runnable { wirelessTimeout = null; onTimeout() }
        wirelessTimeout = r
        handler.postDelayed(r, ms)
    }

    private fun cancelWirelessTimeout() {
        wirelessTimeout?.let { handler.removeCallbacks(it) }
        wirelessTimeout = null
    }

    private fun notifyOpenToReconnect() {
        val name = wirelessTarget?.name ?: return
        val open = PendingIntent.getActivity(this, 0, Intent(Intent.ACTION_MAIN).setClassName(packageName, "com.aaconnector.MainActivity"), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_bridge)
            .setContentTitle(getString(R.string.app_name))
            .setSubText(getString(R.string.made_by))
            .setContentText(getString(R.string.wireless_open_to_reconnect, name))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { getSystemService(NotificationManager::class.java).notify(OPEN_TO_RECONNECT_ID, n) }
    }

    /** Transport-level read/write failure, as opposed to a clean close or a real unplug. */
    private fun isTransportIoFailure(reason: String): Boolean =
        reason.contains("read failed", ignoreCase = true) || reason.contains("write failed", ignoreCase = true) ||
            reason.startsWith("watchdog")

    private fun scheduleTransportReconnect() {
        if (!AppSettings.autoReconnectUsb(this)) {
            Log.i(TAG, "auto-reconnect disabled; stopping after transport failure")
            stopSelfCleanly()
            return
        }
        val accessory = pendingAccessory ?: return
        val usb = getSystemService(UsbManager::class.java)
        if (usb?.accessoryList?.any { it.matchesDescriptor(accessory) } != true || !usb.hasPermission(accessory)) {
            stopSelfCleanly(resetState = true)
            return
        }
        val qd = accessory.manufacturer == QdTransport.MANUFACTURER
        if (transportReconnectAttempts >= MAX_TRANSPORT_RECONNECT_ATTEMPTS) {
            Log.w(TAG, "scheduleTransportReconnect: giving up after $transportReconnectAttempts attempts")
            stopSelfCleanly()
            return
        }
        transportReconnectAttempts++
        ConnectionStateHolder.update { it.copy(phase = ConnectionPhase.RECONNECTING, reconnectAttempts = transportReconnectAttempts) }
        val delayMs = if (qd) QD_RECONNECT_DELAYS_MS[minOf(transportReconnectAttempts, QD_RECONNECT_DELAYS_MS.size) - 1]
            else TRANSPORT_RECONNECT_BASE_DELAY_MS * (1L shl (transportReconnectAttempts - 1))
        Log.i(TAG, "scheduleTransportReconnect: attempt $transportReconnectAttempts in ${delayMs}ms")
        val runnable = Runnable {
            transportReconnectRunnable = null
            if (!stopping) beginSession(accessory)
        }
        transportReconnectRunnable = runnable
        handler.postDelayed(runnable, delayMs)
    }

    private fun fail(message: String) {
        ConnectionStateHolder.update { it.copy(phase = ConnectionPhase.ERROR, lastError = message) }
        stopSelfCleanly()
    }

    private fun stopSelfCleanly(resetState: Boolean = false) {
        if (stopping) return
        cleanUp(resetState)
        stopSelf()
    }

    private fun cleanUp(resetState: Boolean) {
        stopping = true
        val last = ConnectionStateHolder.snapshot
        if (historySessionActive) {
            com.aaconnector.diagnostics.ConnectionHistory.recordEnd(this, last)
            historySessionActive = false
        }
        transportReconnectRunnable?.let(handler::removeCallbacks)
        transportReconnectRunnable = null
        cancelCableTimeout()
        pendingAccessory = null
        stopBluetoothReconnect()
        closeWireless()
        releaseSession()
        com.aaconnector.aa.AaSessionProbe.active?.stop()
        sniffer?.stop()
        sniffer = null
        adbProbe?.stop()
        adbProbe = null
        releaseWakeLock()
        foreground = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        ConnectionStateHolder.update {
            if (resetState) ConnectionSnapshot()
            else ConnectionSnapshot(
                phase = if (last.lastError == null) ConnectionPhase.DISCONNECTED else ConnectionPhase.ERROR,
                lastError = last.lastError,
                wireless = when (last.wireless) {
                    WirelessPhase.NOT_FOUND, WirelessPhase.FAILED, WirelessPhase.WIFI_OFF -> last.wireless
                    else -> WirelessPhase.IDLE
                },
                target = last.target,
            )
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "caraalink:usb-link").apply {
            setReferenceCounted(false)
            acquire(/* no timeout — released explicitly on stop/destroy */)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(CHANNEL_ID, getString(R.string.fgs_channel), NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun updateNotification(snapshot: ConnectionSnapshot) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(snapshot))
    }

    private fun buildNotification(snapshot: ConnectionSnapshot): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this, 0,
            Intent(Intent.ACTION_MAIN).setClassName(packageName, "com.aaconnector.MainActivity"),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this, 0,
            Intent(this, UsbLinkForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )

        // Drivers see this on every drive, so plain words; the raw error stays in the logs.
        val carName = wirelessTarget?.name ?: snapshot.carName ?: ""
        val statusText = when {
            snapshot.link == CarLink.WIRELESS && snapshot.wireless == WirelessPhase.RECONNECTING ->
                getString(R.string.fgs_reconnecting_wireless, carName)
            snapshot.link == CarLink.WIRELESS && snapshot.phase == ConnectionPhase.STREAMING ->
                getString(R.string.fgs_connected_wireless, carName)
            else -> cableStatus(snapshot)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_bridge)
            .setContentTitle(getString(R.string.app_name))
            .setSubText(getString(R.string.made_by))
            .setContentText(statusText)
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .addAction(0, getString(R.string.fgs_stop), stopIntent)
            .build()
    }

    private fun cableStatus(snapshot: ConnectionSnapshot): String = when (snapshot.phase) {
        ConnectionPhase.STREAMING -> getString(R.string.fgs_connected)
        ConnectionPhase.ERROR -> getString(R.string.fgs_problem)
        ConnectionPhase.SNIFFING -> "Diagnostic sniffer running (${snapshot.bytesRead} bytes)"
        else -> getString(R.string.fgs_connecting)
    }

    companion object {
        private const val TAG = "UsbLinkForegroundService"
        private const val CHANNEL_ID = "usb_link"
        private const val NOTIFICATION_ID = 1
        private const val MAX_TRANSPORT_RECONNECT_ATTEMPTS = 4
        private const val TRANSPORT_RECONNECT_BASE_DELAY_MS = 2_000L
        /** QDLink ignores a cable session within 6 s of the last one (Shams-eldin's Emgrand Auto, from QDLink's code). */
        private val QD_RECONNECT_DELAYS_MS = longArrayOf(6_000, 6_000, 10_000, 30_000, 60_000)
        private const val OPEN_TO_RECONNECT_ID = 4
        private const val SEARCH_TIMEOUT_MS = 30_000L
        private const val CONNECT_TIMEOUT_MS = 30_000L
        private const val RECONNECT_WINDOW_MS = 120_000L
        private const val MAX_BLUETOOTH_RECONNECT_ATTEMPTS = 6
        private val BLUETOOTH_RECONNECT_DELAYS_MS = longArrayOf(2_000L, 5_000L, 10_000L, 20_000L, 30_000L, 60_000L)
        private const val HELLO_WAIT_MS = 3_000L

        const val ACTION_START_SNIFFER = "com.aaconnector.service.action.START_SNIFFER"
        const val ACTION_START_ADB_PROBE = "com.aaconnector.service.action.START_ADB_PROBE"
        const val ACTION_STOP = "com.aaconnector.service.action.STOP"
        const val ACTION_START_SESSION = "com.aaconnector.service.action.START_SESSION"
        /** Null keeps trying: inside the mid-drive window a failed attempt goes back to scanning. */
        internal fun afterFailedAttempt(reconnectUntil: Long, now: Long): WirelessPhase? =
            if (now < reconnectUntil) null else WirelessPhase.FAILED

        const val ACTION_START_WIRELESS = "com.aaconnector.service.action.START_WIRELESS"
        const val EXTRA_CAR_ADDRESS = "car_address"
        private val START_ACTIONS = setOf(ACTION_START_SESSION, ACTION_START_WIRELESS, ACTION_START_SNIFFER, ACTION_START_ADB_PROBE)
    }
}
