package com.aaconnector.connection

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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

    fun connect(transportInfo: TransportInfo) {
        scope.launch {
            try {
                _state.value = if (transportInfo.isUsb)
                    ConnectionState.ConnectingUsb else ConnectionState.ConnectingWireless

                val mode = router.detectSource(transportInfo)
                _state.value = ConnectionState.Handshaking

                // Platform-specific transport will be injected via actual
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
