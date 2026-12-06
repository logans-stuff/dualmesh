package io.dualmesh.app.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.ToRadio

class MeshtasticTraceRouteTest {
    @Test
    fun traceCarriesTheConfiguredHopLimitOnTheWire() {
        val packet = meshtasticTraceRoutePacket(from = 0x11111111, destination = 0x754cf016, channel = 1, packetId = 42, hopLimit = 6)
        // Round-trip through the radio encoding so the test checks the bytes the radio receives.
        val sent = ToRadio.ADAPTER.decode(ToRadio(packet = packet).encode()).packet!!
        assertEquals(6, sent.hop_limit)
        assertEquals(6, sent.hop_start)
        assertEquals(0x754cf016, sent.to)
        assertEquals(1, sent.channel)
        assertEquals(PortNum.TRACEROUTE_APP, sent.decoded!!.portnum)
        assertTrue(sent.decoded!!.want_response)
    }

    @Test
    fun hopLimitFollowsRadioConfigAndStaysInProtocolRange() {
        assertEquals(MESHTASTIC_DEFAULT_HOP_LIMIT, meshtasticHopLimit(null))
        assertEquals(0, meshtasticHopLimit(0))
        assertEquals(5, meshtasticHopLimit(5))
        assertEquals(7, meshtasticHopLimit(7))
        assertEquals(7, meshtasticHopLimit(12))
        assertEquals(0, meshtasticHopLimit(-1))
    }

    @Test(expected = IllegalArgumentException::class)
    fun traceRejectsOutOfRangeHopLimit() {
        meshtasticTraceRoutePacket(1, 2, 0, 3, hopLimit = 8)
    }
}
