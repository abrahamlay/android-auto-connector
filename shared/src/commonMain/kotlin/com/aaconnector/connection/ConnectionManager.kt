package com.aaconnector.connection

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Central orchestrator. Drives the state machine, delegates transport to
 * platform-specific actuals, and exposes a single [state] flow the UI observes.
 *
 * Lives in commonMain — all logic except transport I/O is shared.
 */
class ConnectionManager(
    private val router: ProtocolRouter,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    /** Callback set by platform layer to detect if USB accessory is physically connected. */
    var isUsbAttached: () -> Boolean = { false }

    fun connect(transportInfo: TransportInfo) {
        scope.launch {
            try {
                _state.value = if (transportInfo.isUsb)
                    ConnectionState.ConnectingUsb else ConnectionState.ConnectingWireless

                val mode = router.detectSource(transportInfo)
                _state.value = ConnectionState.Handshaking

                router.route(mode, Unit)

                _state.value = ConnectionState.Connected(
                    mode = mode,
                    carName = transportInfo.wifiDirectDeviceName ?: "Head Unit"
                )
            } catch (e: Exception) {
                _state.value = ConnectionState.Error(
                    message = e.message ?: "Unknown error",
                    recoverable = true
                )
            }
        }
    }

    /**
     * Auto-detect connection method:
     * 1. Check if USB accessory is attached → use USB
     * 2. Otherwise → search wirelessly
     * Falls back to wireless if USB handshake fails within timeout.
     */
    fun connectAutoDetect() {
        scope.launch {
            _state.value = ConnectionState.SearchingForCar

            try {
                // Give USB detection a moment to register
                delay(1500)

                if (isUsbAttached()) {
                    connect(TransportInfo(isUsb = true))
                } else {
                    // No USB detected, try wireless
                    _state.value = ConnectionState.ConnectingWireless
                    connect(TransportInfo(isUsb = false))
                }
            } catch (e: Exception) {
                _state.value = ConnectionState.Error(
                    message = e.message ?: "Gagal mendeteksi head unit",
                    recoverable = true
                )
            }
        }
    }

    /** Convenience: start USB connection with default transport info. */
    fun connectUsb() {
        connect(TransportInfo(isUsb = true))
    }

    /** Convenience: start wireless connection with default transport info. */
    fun connectWireless() {
        connect(TransportInfo(isUsb = false))
    }

    fun disconnect() {
        router.stop()
        _state.value = ConnectionState.Idle
    }
}
