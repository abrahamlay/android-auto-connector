package com.aaconnector.carplay

/**
 * P0: Read UVC video + USB audio stream from CarPlay MFi dongle.
 * The dongle appears as a standard USB device after iPhone connects wirelessly to it.
 */
expect class DongleReader {
    fun isDongleConnected(vendorId: Int, productId: Int): Boolean
    suspend fun startReading(onVideoFrame: (ByteArray, Long) -> Unit, onAudioFrame: (ByteArray, Long) -> Unit)
    fun sendTouchEvent(x: Float, y: Float, action: TouchAction)
    fun stop()
}

enum class TouchAction { DOWN, MOVE, UP }
