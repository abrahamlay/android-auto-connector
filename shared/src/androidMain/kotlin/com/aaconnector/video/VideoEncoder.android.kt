package com.aaconnector.video

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import java.nio.ByteBuffer

/**
 * Android actual: uses MediaCodec with adaptive bitrate via
 * [MediaCodec.PARAMETER_KEY_VIDEO_BITRATE] dynamic reconfiguration.
 */
actual class VideoEncoder actual constructor(private val config: VideoConfig) {

    private var codec: MediaCodec? = null
    private var currentBitrate: Int = config.initialBitrateKbps * 1000

    actual fun start() {
        val mime = if (config.codec == VideoConfig.Codec.H265)
            MediaFormat.MIMETYPE_VIDEO_HEVC else MediaFormat.MIMETYPE_VIDEO_AVC

        val format = MediaFormat.createVideoFormat(mime, config.width, config.height).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, currentBitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, config.frameRate)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
        }

        codec = MediaCodec.createEncoderByType(mime).apply {
            configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            start()
        }
    }

    actual fun encodeFrame(data: ByteArray, timestampUs: Long) {
        val c = codec ?: return
        val index = c.dequeueInputBuffer(10_000)
        if (index >= 0) {
            val buffer: ByteBuffer = c.getInputBuffer(index) ?: return
            buffer.clear()
            buffer.put(data)
            c.queueInputBuffer(index, 0, data.size, timestampUs, 0)
        }
    }

    actual fun requestBitrateChange(targetKbps: Int) {
        if (!config.adaptiveBitrate) return
        val clamped = targetKbps.coerceIn(config.minBitrateKbps, config.maxBitrateKbps)
        currentBitrate = clamped * 1000

        val params = android.os.Bundle().apply {
            putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE, currentBitrate)
        }
        codec?.setParameters(params)
    }

    actual fun stop() {
        codec?.stop()
        codec?.release()
        codec = null
    }
}
