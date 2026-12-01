package com.aaconnector.audio

/**
 * Audio routing strategy shared across AA and CarPlay modes.
 */
enum class AudioRoute {
    BLUETOOTH_PREFERRED,
    USB_DIRECT,
    PHONE_SPEAKER,
    HEAD_UNIT_ONLY
}

data class AudioConfig(
    val sampleRateHz: Int = 48000,
    val channels: Int = 2,
    val route: AudioRoute = AudioRoute.BLUETOOTH_PREFERRED
)
