package io.dualmesh.app.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class MeshCoreSelfInfoTest {
    private fun selfInfoFrame(name: String, latE6: Int, lonE6: Int, type: Int = 1): ByteArray {
        val nameBytes = name.encodeToByteArray()
        return ByteBuffer.allocate(58 + nameBytes.size).order(ByteOrder.LITTLE_ENDIAN).apply {
            put(5)                                   // RESP_SELF_INFO
            put(type.toByte())                       // advert type
            put(22); put(22)                         // tx power, max tx power
            put(ByteArray(32) { (0xA0 + it).toByte() }) // public key
            putInt(latE6); putInt(lonE6)
            put(ByteArray(4))                        // multi-acks, loc policy, telemetry, manual add
            putInt(910_525); putInt(62_500)          // frequency, bandwidth
            put(7); put(5)                           // spreading factor, coding rate
            put(nameBytes)
        }.array()
    }

    @Test fun `self info yields the radio's key, name, type and advert position`() {
        val info = MeshCoreProtocol.parseSelfInfo(selfInfoFrame("Kurwa Muskie", 45_796_557, -108_606_259))!!
        assertEquals("a0a1a2a3a4a5a6a7a8a9aaabacadaeafb0b1b2b3b4b5b6b7b8b9babbbcbdbebf", info.publicKey)
        assertEquals("Kurwa Muskie", info.name)
        assertEquals(1, info.type)
        assertEquals(45.796557, info.latitude!!, 1e-9)
        assertEquals(-108.606259, info.longitude!!, 1e-9)
    }

    @Test fun `zero position means the radio has no advert location`() {
        val info = MeshCoreProtocol.parseSelfInfo(selfInfoFrame("Base", 0, 0))!!
        assertNull(info.latitude)
        assertNull(info.longitude)
    }

    @Test fun `blank name falls back to a key prefix and other frames are rejected`() {
        assertEquals("a0a1a2a3a4a5", MeshCoreProtocol.parseSelfInfo(selfInfoFrame("", 0, 0))!!.name)
        assertNull(MeshCoreProtocol.parseSelfInfo(byteArrayOf(5, 1, 2)))
        assertNull(MeshCoreProtocol.parseSelfInfo(selfInfoFrame("x", 0, 0).also { it[0] = 3 }))
    }
}
