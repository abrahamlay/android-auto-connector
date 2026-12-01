package com.aaconnector.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/**
 * Adaptive bitrate state machine: steps down after 5 consecutive low-FPS
 * samples, back up after 20 healthy ones, clamped to encoder bounds.
 * Pure logic — no Android classes involved.
 */
class AdaptiveBitrateTest {

    @Before
    fun reset() = AdaptiveBitrate.reset(6000)

    private fun sampleLow() = AdaptiveBitrate.onSample(8f)
    private fun sampleHigh() = AdaptiveBitrate.onSample(25f)

    @Test
    fun `idle pipeline is ignored`() {
        assertNull(AdaptiveBitrate.onSample(0f))
        assertNull(AdaptiveBitrate.onSample(-1f))
        assertEquals(6000, AdaptiveBitrate.current())
    }

    @Test
    fun `steps down after 5 consecutive low samples`() {
        repeat(4) { assertNull("sample ${it + 1} should not trigger", sampleLow()) }
        assertEquals(5000, sampleLow())
    }

    @Test
    fun `low streak survives only consecutively`() {
        repeat(4) { sampleLow() }
        assertNull(sampleHigh()) // streak cleared
        repeat(5) { sampleLow() }
        assertEquals(5000, AdaptiveBitrate.current())
    }

    @Test
    fun `never goes below minimum`() {
        AdaptiveBitrate.reset(1500)
        repeat(20) { sampleLow() }
        assertEquals(CarVideoEncoder.MIN_BITRATE_KBPS, AdaptiveBitrate.current())
    }

    @Test
    fun `steps up after 20 healthy samples`() {
        AdaptiveBitrate.reset(5000)
        repeat(19) { assertNull(sampleHigh()) }
        assertEquals(6000, sampleHigh())
    }

    @Test
    fun `never goes above maximum`() {
        AdaptiveBitrate.reset(9800)
        repeat(20) { sampleHigh() }
        repeat(20) { sampleHigh() }
        assertEquals(CarVideoEncoder.MAX_BITRATE_KBPS, AdaptiveBitrate.current())
    }

    @Test
    fun `reset clamps start value`() {
        AdaptiveBitrate.reset(999999)
        assertEquals(CarVideoEncoder.MAX_BITRATE_KBPS, AdaptiveBitrate.current())
        AdaptiveBitrate.reset(0)
        assertEquals(CarVideoEncoder.MIN_BITRATE_KBPS, AdaptiveBitrate.current())
    }
}
