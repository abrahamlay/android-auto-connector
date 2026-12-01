package com.aaconnector.carplay

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbManager
import android.content.Context

/**
 * P0: Reads UVC video endpoint from CarPlay MFi dongle via USB Host API.
 * The dongle enumerates as a composite USB device with:
 * - Interface class 0x0E (Video) for UVC stream
 * - Interface class 0x01 (Audio) for PCM audio
 *
 * Full UVC parsing requires a library like libuvccamera; this provides
 * the detection and raw bulk transfer foundation.
 */
actual class DongleReader {

    private var context: Context? = null
    private var connection: UsbDeviceConnection? = null
    private var running = false

    fun init(ctx: Context) {
        context = ctx
    }

    actual fun isDongleConnected(vendorId: Int, productId: Int): Boolean {
        val mgr = context?.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return false
        return mgr.deviceList.values.any { it.vendorId == vendorId && it.productId == productId }
    }

    actual suspend fun startReading(
        onVideoFrame: (ByteArray, Long) -> Unit,
        onAudioFrame: (ByteArray, Long) -> Unit
    ) {
        val ctx = context ?: return
        val mgr = ctx.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return
        running = true

        // Find first UVC-capable device (video class interface)
        val device: UsbDevice = mgr.deviceList.values.firstOrNull { dev ->
            (0 until dev.interfaceCount).any { i ->
                dev.getInterface(i).interfaceClass == UsbConstants.USB_CLASS_VIDEO
            }
        } ?: run { running = false; return }

        if (!mgr.hasPermission(device)) {
            running = false
            return
        }

        connection = mgr.openDevice(device)
        val conn = connection ?: run { running = false; return }

        // Claim video interface
        val videoIface = (0 until device.interfaceCount).map { device.getInterface(it) }
            .first { it.interfaceClass == UsbConstants.USB_CLASS_VIDEO }
        conn.claimInterface(videoIface, true)

        val endpoint = videoIface.getEndpoint(0)
        val buffer = ByteArray(endpoint.maxPacketSize * 16)

        while (running) {
            val read = conn.bulkTransfer(endpoint, buffer, buffer.size, 1000)
            if (read > 0) {
                val frame = buffer.copyOf(read)
                val ts = System.nanoTime() / 1000
                onVideoFrame(frame, ts)
            }
        }
    }

    actual fun sendTouchEvent(x: Float, y: Float, action: TouchAction) {
        // CarPlay dongle touch protocol: typically HID report over control endpoint.
        // Implementation depends on specific dongle's HID descriptor.
        // Placeholder for reverse-engineered protocol per dongle model.
    }

    actual fun stop() {
        running = false
        connection?.close()
        connection = null
    }
}
