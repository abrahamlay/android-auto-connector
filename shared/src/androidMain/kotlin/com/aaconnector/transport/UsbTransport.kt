package com.aaconnector.transport

import android.content.Context
import android.hardware.usb.UsbAccessory
import android.hardware.usb.UsbManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * USB Accessory transport for CarbitLink/QDLink head unit communication.
 * Phone acts as USB accessory; head unit is USB host.
 */
class UsbTransport(private val context: Context) {

    private var inputStream: InputStream? = null
    private var outputStream: OutputStream? = null
    private var accessory: UsbAccessory? = null

    suspend fun open(acc: UsbAccessory): Boolean = withContext(Dispatchers.IO) {
        val manager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return@withContext false
        if (!manager.hasPermission(acc)) return@withContext false

        val fd = manager.openAccessory(acc) ?: return@withContext false
        accessory = acc
        inputStream = FileInputStream(fd.fileDescriptor)
        outputStream = FileOutputStream(fd.fileDescriptor)
        true
    }

    suspend fun write(data: ByteArray): Boolean = withContext(Dispatchers.IO) {
        try {
            outputStream?.write(data)
            outputStream?.flush()
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun read(buffer: ByteArray): Int = withContext(Dispatchers.IO) {
        try {
            inputStream?.read(buffer) ?: -1
        } catch (_: Exception) {
            -1
        }
    }

    fun close() {
        try { inputStream?.close() } catch (_: Exception) {}
        try { outputStream?.close() } catch (_: Exception) {}
        accessory = null
    }
}
