package com.aaconnector.aa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Verifies the AA wire framing helpers against the byte layouts documented in
 * aasdk (channel id + flags byte, u16 frame size, optional u32 total size,
 * big-endian). No Android dependencies — runs on the JVM.
 */
class AaFramingTest {

    @Test
    fun `u16 roundtrip`() {
        val buf = ByteArray(2)
        AaFraming.putU16(buf, 0, 0xABCD)
        assertEquals(0xABCD, AaFraming.u16(buf, 0))
        assertEquals(0xABCD, AaFraming.u16(buf, 0))
    }

    @Test
    fun `u32 roundtrip`() {
        val buf = ByteArray(4)
        AaFraming.putU32(buf, 0, 0x12345678)
        assertEquals(0x12345678, AaFraming.u32(buf, 0))
    }

    @Test
    fun `control message frame layout`() {
        val body = byteArrayOf(1, 2, 3)
        val frame = AaFraming.controlMessage(AaFraming.MSG_VERSION_REQUEST, body)
        // header: channel(1) flags(1) size(2) [BE] then payload: msgId(2)+body
        val channelId = frame[0].toInt() and 0xFF
        val flags = frame[1].toInt() and 0xFF
        val size = ((frame[2].toInt() and 0xFF) shl 8) or (frame[3].toInt() and 0xFF)
        assertEquals(AaFraming.CHANNEL_CONTROL, channelId)
        assertEquals(AaFraming.MESSAGE_SPECIFIC, flags and AaFraming.MESSAGE_SPECIFIC)
        assertEquals(2 + body.size, size)
        val msgId = ((frame[4].toInt() and 0xFF) shl 8) or (frame[5].toInt() and 0xFF)
        assertEquals(AaFraming.MSG_VERSION_REQUEST, msgId)
        assertTrue(frame.size == 6 + body.size)
    }

    @Test
    fun `version request is plaintext control channel`() {
        val frame = AaFraming.controlMessage(AaFraming.MSG_VERSION_REQUEST, ByteArray(0))
        assertEquals(AaFraming.ENCRYPTION_PLAIN, frame[1].toInt() and 0x08) // plain = 0x00
    }

    private fun ByteBuffer.le() = order(ByteOrder.LITTLE_ENDIAN)
}
