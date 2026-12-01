package com.aaconnector.video

/**
 * P0: adaptive bitrate watchdog. Samples the mirror pipeline's frame counter;
 * when throughput stays under [FPS_THRESHOLD] for [TRIGGER_SAMPLES] consecutive
 * seconds it steps the bitrate down by [STEP_KBPS], and after recovery holds it
 * steps back up. Purely local: reads PerfStats the app already records.
 */
object AdaptiveBitrate {

    private const val FPS_THRESHOLD = 12f
    private const val TRIGGER_SAMPLES = 5
    private const val STEP_KBPS = 1000
    private const val START_KBPS_DEFAULT = 6000

    @Volatile private var currentKbps = START_KBPS_DEFAULT
    private var lowStreak = 0
    private var highStreak = 0

    /**
     * Feed the current mirror FPS once per second. Returns the new target
     * bitrate when it changed, or null to keep the current one.
     */
    fun onSample(fps: Float, encoder: CarVideoEncoder): Int? {
        if (fps <= 0f) return null // pipeline idle, not a slowdown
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
            // 20 healthy seconds in a row: try climbing back one step.
            if (highStreak >= TRIGGER_SAMPLES * 4 && currentKbps < CarVideoEncoder.MAX_BITRATE_KBPS) {
                currentKbps = (currentKbps + STEP_KBPS).coerceAtMost(CarVideoEncoder.MAX_BITRATE_KBPS)
                highStreak = 0
                currentKbps
            } else null
        }
    }

    /** New session: start from the user's setting again. */
    fun reset(startKbps: Int) {
        currentKbps = startKbps.coerceIn(CarVideoEncoder.MIN_BITRATE_KBPS, CarVideoEncoder.MAX_BITRATE_KBPS)
        lowStreak = 0
        highStreak = 0
    }
}
