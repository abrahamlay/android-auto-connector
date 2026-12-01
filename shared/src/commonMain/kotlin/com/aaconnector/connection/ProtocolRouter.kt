package com.aaconnector.connection

/**
 * Detects whether the connected source is native Android Auto or a
 * CarPlay USB dongle (UVC + audio class), then routes to the correct handler.
 *
 * P0 feature: auto-detect so user never has to pick a mode manually.
 */
interface ProtocolRouter {
    /** Inspect USB descriptors or Wi-Fi service records to determine source. */
    suspend fun detectSource(transportInfo: TransportInfo): ConnectionMode

    /** Start forwarding frames from detected source to head unit bridge. */
    suspend fun route(mode: ConnectionMode, transport: Any)

    fun stop()
}

data class TransportInfo(
    val isUsb: Boolean,
    val vendorId: Int? = null,
    val productId: Int? = null,
    val usbClass: Int? = null,
    val wifiDirectDeviceName: String? = null
) {
    /** Known CarPlay dongle VID/PIDs (Carlinkit, Autokit, etc.) */
    fun isKnownCarPlayDongle(): Boolean {
        if (vendorId == null || productId == null) return false
        return (vendorId to productId) in CARPLAY_DONGLE_IDS
    }

    companion object {
        // Add known dongle identifiers here as they are reverse-engineered
        private val CARPLAY_DONGLE_IDS = setOf(
            0x1314 to 0x1520, // Example: Carlinkit CCPA
            0x0BDA to 0x5411  // Generic UVC hub used by some dongles
        )
    }
}
