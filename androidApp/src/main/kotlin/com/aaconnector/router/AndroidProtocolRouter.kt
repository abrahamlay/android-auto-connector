package com.aaconnector.router

import android.content.Context
import com.aaconnector.connection.ConnectionMode
import com.aaconnector.connection.ProtocolRouter
import com.aaconnector.connection.TransportInfo

/**
 * Android-specific protocol router implementation.
 * Delegates to CarbitLink bridge or CarPlay dongle reader based on detection.
 */
class AndroidProtocolRouter(private val context: Context) : ProtocolRouter {

    override suspend fun detectSource(transportInfo: TransportInfo): ConnectionMode {
        return when {
            transportInfo.isKnownCarPlayDongle() -> ConnectionMode.CARPLAY_DONGLE_USB
            transportInfo.isUsb -> ConnectionMode.ANDROID_AUTO_USB
            !transportInfo.isUsb && transportInfo.wifiDirectDeviceName != null -> ConnectionMode.ANDROID_AUTO_WIRELESS
            else -> ConnectionMode.UNKNOWN
        }
    }

    override suspend fun route(mode: ConnectionMode, transport: Any) {
        when (mode) {
            ConnectionMode.ANDROID_AUTO_USB -> {
                // Initialize CarbitLink/QDLink USB bridge
                // Reuse AA-Bridge's AdbTransport + PxcChannel logic
            }
            ConnectionMode.ANDROID_AUTO_WIRELESS -> {
                // Initialize WiFi Direct connection
                // Reuse AA-Bridge's WirelessLink logic
            }
            ConnectionMode.CARPLAY_DONGLE_USB -> {
                // Initialize UVC reader from dongle
                // Forward decoded frames through same video pipeline
            }
            ConnectionMode.UNKNOWN -> {
                throw IllegalStateException("Cannot route unknown connection mode")
            }
        }
    }

    override fun stop() {
        // Cleanup all transports
    }
}
