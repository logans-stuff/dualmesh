package io.dualmesh.app.ui

import io.dualmesh.app.model.MeshNetwork
import io.dualmesh.app.model.MeshNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NodeAppearanceTest {
    private val now = 10_000_000_000L
    private val mt = MeshNode(
        network = MeshNetwork.MESHTASTIC, deviceId = "mt-radio", id = "1967976470",
        name = "West End", shortName = "WEMT", source = "test",
    )
    private val mc = MeshNode(
        network = MeshNetwork.MESHCORE, deviceId = "mc-radio", id = "a1b2c3d4e5f6",
        name = "Camp Relay", source = "test",
    )

    @Test fun `meshtastic colour comes from the low 24 bits of the node number`() {
        // 1967976470 = 0x754CF016 (!754cf016) -> RGB 0x4CF016
        assertEquals(0x4CF016, nodeColorRgb(mt))
        assertEquals(0xFFFFFF, nodeColorRgb(mt.copy(id = "4294967295")))
    }

    @Test fun `meshcore colour comes from the first three public key bytes`() {
        assertEquals(0xA1B2C3, nodeColorRgb(mc))
    }

    @Test fun `unparseable ids still get a stable colour`() {
        val odd = mc.copy(id = "not-hex")
        assertEquals(nodeColorRgb(odd), nodeColorRgb(odd.copy(name = "renamed")))
        assertNotEquals(nodeColorRgb(odd), nodeColorRgb(odd.copy(id = "also-not-hex")))
    }

    @Test fun `chip text is dark on light colours and light on dark colours`() {
        assertTrue(chipTextIsDark(0xFFFFFF))
        assertTrue(chipTextIsDark(0x4CF016))
        assertFalse(chipTextIsDark(0x000000))
        assertFalse(chipTextIsDark(0x1A237E))
    }

    @Test fun `chip label prefers the short name and falls back to initials`() {
        assertEquals("WEMT", nodeChipLabel(mt))
        assertEquals("CR", nodeChipLabel(mc))
        assertEquals("ABCD", nodeChipLabel(mt.copy(shortName = "abcdefg")))
        assertEquals("SOLO", nodeChipLabel(mc.copy(name = "Solo")))
        assertEquals("A1B2", nodeChipLabel(mc.copy(name = " ")))
        assertEquals("CM", nodeChipLabel(mc.copy(name = "car - mtmsh.com")))
        assertEquals("🔥S", nodeChipLabel(mc.copy(name = "🔥Fire Station")))
        assertEquals("🔥🔥AB", nodeChipLabel(mt.copy(shortName = "🔥🔥abc")))
    }

    @Test fun `signal quality is limited by the weaker of SNR and RSSI`() {
        assertEquals(SignalQuality.GOOD, signalQuality(snr = 8.5f, rssi = -94))
        assertEquals(SignalQuality.FAIR, signalQuality(snr = 8.5f, rssi = -118))
        assertEquals(SignalQuality.FAIR, signalQuality(snr = -10f, rssi = null))
        assertEquals(SignalQuality.BAD, signalQuality(snr = -18f, rssi = -90))
        assertEquals(SignalQuality.NONE, signalQuality(snr = -25f, rssi = -130))
        assertNull(signalQuality(snr = null, rssi = -90))
    }

    @Test fun `signal quality is hidden for MQTT-only nodes`() {
        assertNull(nodeSignalQuality(mt.copy(snr = 10f, rssi = -50, viaMqtt = true)))
        assertEquals(SignalQuality.GOOD, nodeSignalQuality(mt.copy(snr = 10f, rssi = -50, viaMqtt = false)))
    }

    @Test fun `online means heard within two hours, matching the online filter`() {
        assertTrue(nodeIsOnline(mt.copy(lastHeardMillis = now - 60_000), now))
        assertFalse(nodeIsOnline(mt.copy(lastHeardMillis = now - 3 * 3_600_000L), now))
        assertFalse(nodeIsOnline(mt.copy(lastHeardMillis = 0), now))
    }

    @Test fun `list counts report online, shown and total`() {
        val online = mt.copy(lastHeardMillis = now - 1_000)
        val stale = mc.copy(lastHeardMillis = now - 5 * 3_600_000L)
        assertEquals(NodeListCounts(online = 1, shown = 1, total = 2), nodeListCounts(listOf(online, stale), listOf(stale), now))
    }

    @Test fun `hop label covers MQTT, direct and multi-hop nodes`() {
        assertEquals("MQTT", nodeHopLabel(mt.copy(viaMqtt = true, hopsAway = 2)))
        assertEquals("Direct", nodeHopLabel(mt.copy(hopsAway = 0)))
        assertEquals("1 hop", nodeHopLabel(mt.copy(hopsAway = 1)))
        assertEquals("3 hops", nodeHopLabel(mt.copy(hopsAway = 3)))
        assertNull(nodeHopLabel(mt))
    }
}
