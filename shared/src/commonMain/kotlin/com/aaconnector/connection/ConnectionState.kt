package com.aaconnector.connection

/**
 * Unified connection state for both Android Auto and CarPlay (via dongle).
 * Single state machine drives the entire UI regardless of source protocol.
 */
sealed class ConnectionState {
    data object Idle : ConnectionState()
    data object SearchingForCar : ConnectionState()
    data object ConnectingUsb : ConnectionState()
    data object ConnectingWireless : ConnectionState()
    data object Reconnecting : ConnectionState()
    data object StartingAAServer : ConnectionState()
    data object Handshaking : ConnectionState()
    data class Connected(val mode: ConnectionMode, val carName: String) : ConnectionState()
    data class Error(val message: String, val recoverable: Boolean) : ConnectionState()
}

enum class ConnectionMode {
    ANDROID_AUTO_USB,
    ANDROID_AUTO_WIRELESS,
    CARPLAY_DONGLE_USB,
    UNKNOWN
}
