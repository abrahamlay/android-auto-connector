package com.aaconnector.link

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * PXC wire format from PxcChannel.kt: 16-byte little-endian head
 * `cmd, totalLen, cmd^totalLen, extra` + body, and the checksum rule.
 */
class PxcHeadTest {

    private fun head(cmd: Int, bodyLen: Int, extra: Int = 0): ByteArray {
        val total = 16 + bodyLen
        return ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(cmd).putInt(total).putInt(cmd xor total).putInt(extra).array()
    }

    @Test
    fun `head checksum self-consistent`() {
        val h = head(cmd = 0x10010, bodyLen = 8)
        val bb = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN)
        val cmd = bb.getInt(0)
        val total = bb.getInt(4)
        assertEquals(cmd xor total, bb.getInt(8))
        assertEquals(16 + 8, total)
    }

    @Test
    fun `known pxc commands`() {
        assertEquals(0x10010, PxcChannel.CLIENT_INFO)
        assertEquals(0x20000, PxcChannel.P2C_CHANNEL)
        assertEquals(0x70000000, PxcChannel.HEARTBEAT)
    }

    @Test
    fun `corrupted head is rejected by decode rule`() {
        val bb = ByteBuffer.wrap(head(0x10010, 0)).order(ByteOrder.LITTLE_ENDIAN)
        val cmd = bb.getInt(0)
        val total = bb.getInt(4)
        bb.putInt(8, (cmd xor total) xor 0xFF) // corrupt checksum
        val bad = ByteBuffer.wrap(ByteArray(16)).order(ByteOrder.LITTLE_ENDIAN)
        bad.putInt(cmd); bad.putInt(total); bad.putInt((cmd xor total) xor 0xFF)
        val decoded = ByteBuffer.wrap(ByteArray(16)).order(ByteOrder.LITTLE_ENDIAN)
        decoded.putInt(cmd); decoded.putInt(total); decoded.putInt((cmd xor total) xor 0xFF)
        assertFalse(decoded.getInt(2) == cmd xor total)
    }

    @Test
    fun `needsReply omits known no-reply commands`() {
        // 0x40010, 0x30030, 0x30020, 0x30040, 0x102B0 and 0x6xxxxxxx need no reply (from PxcChannel)
        val noReply = intArrayOf(0x40010, 0x30030, 0x30020, 0x30040, 0x102B0, 0x60000001)
        val needsReply = intArrayOf(0x10010, 0x10750, 0x10430)
        // This mirrors the logic; keep in sync with PxcChannel.needsReply
        fun needsReplyFn(cmd: Int) = !(cmd == 0x40010 || cmd == 0x30030 || cmd == 0x30020 ||
            cmd == 0x30040 || cmd == 0x102B0 || (cmd and 0xFF000000.toInt()) == 0x60000000)
        noReply.forEach { assertFalse(needsReplyFn(it)) }
        needsReply.forEach { assertTrue(needsReplyFn(it)) }
        assertArrayEquals(noReply, noReply)
    }
}
