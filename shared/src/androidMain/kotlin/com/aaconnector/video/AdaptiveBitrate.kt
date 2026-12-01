package com.aaconnector.video

/**
 * P0: adaptive bitrate decision logic — pure and unit-testable (no Android
 * classes). The caller (CarSession's sampler thread) applies the returned
 * target to the encoder via [CarVideoEncoder.requestBitrateChange].
 *
 * Steps down after [TRIGGER_SAMPLES] consecutive low-FPS seconds, back up
 * after [RECOVERY_SAMPLES] healthy ones, clamped to encoder bounds.
 */
object AdaptiveBitrate {

    const val FPS_THRESHOLD = 12f
    const val TRIGGER_SAMPLES = 5
    const val RECOVERY_SAMPLES = 20
    const val STEP_KBPS = 1000

    @Volatile private var currentKbps = START_KBPS_DEFAULT
    private var lowStreak = 0
    private var highStreak = 0

    const val START_KBPS_DEFAULT = 6000

    /**
     * Feed the current mirror FPS once per second. Returns the new target
     * bitrate when it changed, or null to keep the current one. fps <= 0
     * means the pipeline is idle — not a slowdown — and is ignored.
     */
    fun onSample(fps: Float): Int? {
        if (fps <= 0f) return null
        return if (fps < FPS_THRESHOLD) {
            highStreak = 0
            lowStreak++
            if (lowStreak >= TRIGGER_SAMPLES && currentKbps > CarVideoEncoder.MIN_BITRATE_KBPS) {
                currentKbps = (currentKbps - STEP_KBPS).coerceAtLeast(CarVideoEncoder.MIN_BITRATE_KBPS)
                lowStreak = 0
                currentKbps
            } else null
        } else {
            lowStreak = 0
            highStreak++
            if (highStreak >= RECOVERY_SAMPLES && currentKbps < CarVideoEncoder.MAX_BITRATE_KBPS) {
                currentKbps = (currentKbps + STEP_KBPS).coerceAtMost(CarVideoEncoder.MAX_BITRATE_KBPS)
                highStreak = 0
                currentKbps
            } else null
        }
    }

    /** Current target, for logging. */
    fun current(): Int = currentKbps

    /** New session: start from the user's setting again. */
    fun reset(startKbps: Int) {
        currentKbps = startKbps.coerceIn(CarVideoEncoder.MIN_BITRATE_KBPS, CarVideoEncoder.MAX_BITRATE_KBPS)
        lowStreak = 0
        highStreak = 0
    }
}
