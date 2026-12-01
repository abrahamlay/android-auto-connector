package com.aaconnector.video

/**
 * P0: Adaptive bitrate support built into the interface contract.
 * Platform actuals implement with MediaCodec (Android) or other APIs.
 */
expect class VideoEncoder(config: VideoConfig) {
    fun start()
    fun encodeFrame(data: ByteArray, timestampUs: Long)
    fun requestBitrateChange(targetKbps: Int)
    fun stop()
}

data class VideoConfig(
    val width: Int = 1920,
    val height: Int = 720,
    val frameRate: Int = 30,
    val initialBitrateKbps: Int = 6000,
    val minBitrateKbps: Int = 2000,
    val maxBitrateKbps: Int = 10000,
    val adaptiveBitrate: Boolean = true,
    val codec: Codec = Codec.H264
) {
    enum class Codec { H264, H265 }
}
