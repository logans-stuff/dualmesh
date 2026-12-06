package io.dualmesh.app.transport

import io.dualmesh.app.model.MeshNetwork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WifiRadioServicesTest {
    @Test
    fun recognisesMeshtasticServiceInEveryFormNsdReports() {
        listOf("_meshtastic._tcp", "_meshtastic._tcp.", "._meshtastic._tcp", "_MESHTASTIC._tcp.").forEach {
            assertEquals(it, MeshNetwork.MESHTASTIC, WifiRadioServices.networkFor(it))
        }
        assertEquals(MeshNetwork.MESHCORE, WifiRadioServices.networkFor("_meshcore._tcp."))
        assertNull(WifiRadioServices.networkFor("_http._tcp."))
    }

    @Test
    fun resolvedServiceBecomesTheAddressConnectTcpSaves() {
        val radio = WifiRadioServices.radio("_meshtastic._tcp.", "Meshtastic\\032c0ffee", "192.168.1.42", 4403)!!
        assertEquals(MeshNetwork.MESHTASTIC, radio.network)
        assertEquals("Meshtastic c0ffee", radio.name)
        assertEquals("192.168.1.42:4403", radio.address)
    }

    @Test
    fun ipv6HostsAreBracketedAndScopeIdsDropped() {
        val radio = WifiRadioServices.radio("_meshtastic._tcp", "node", "fe80::1%wlan0", 4403)!!
        assertEquals("[fe80::1]:4403", radio.address)
    }

    @Test
    fun rejectsUnknownTypesMissingHostsAndBadPorts() {
        assertNull(WifiRadioServices.radio("_http._tcp", "x", "10.0.0.1", 80))
        assertNull(WifiRadioServices.radio("_meshtastic._tcp", "x", null, 4403))
        assertNull(WifiRadioServices.radio("_meshtastic._tcp", "x", " ", 4403))
        assertNull(WifiRadioServices.radio("_meshtastic._tcp", "x", "10.0.0.1", 0))
    }

    @Test
    fun meshtasticTxtShortNameAndIdNameRadiosThatAllAnnounceAsMeshtastic() {
        val txt = mapOf("shortname" to "KC", "id" to "!754cf016", "pio_env" to "heltec-v3")
        assertEquals("KC · !754cf016", WifiRadioServices.radio("_meshtastic._tcp", "Meshtastic", "10.0.0.5", 4403, txt)!!.name)
        assertEquals("KC", WifiRadioServices.radio("_meshtastic._tcp", "Meshtastic", "10.0.0.5", 4403, mapOf("shortname" to "KC"))!!.name)
        assertEquals("Meshtastic", WifiRadioServices.radio("_meshtastic._tcp", "Meshtastic", "10.0.0.5", 4403, mapOf("shortname" to " "))!!.name)
    }

    @Test
    fun meshcoreServiceUsesItsNodeName() {
        val radio = WifiRadioServices.radio("_meshcore._tcp.", "meshcore_basecamp", "10.0.0.9", 5000, mapOf("node-name" to "Base Camp", "firmware-version" to "v1.9"))!!
        assertEquals(MeshNetwork.MESHCORE, radio.network)
        assertEquals("Base Camp", radio.name)
        assertEquals("10.0.0.9:5000", radio.address)
    }

    @Test
    fun blankNameFallsBackToTheAddress() {
        assertEquals("10.0.0.7", WifiRadioServices.radio("_meshtastic._tcp", "", "10.0.0.7", 4403)!!.name)
    }

    @Test
    fun unescapesDnsSdNamesWithoutMangling() {
        assertEquals("Base Camp", WifiRadioServices.unescape("Base\\032Camp"))
        assertEquals("Café 📡", WifiRadioServices.unescape("Café\\032📡"))
        assertEquals("Ends with \\03", WifiRadioServices.unescape("Ends with \\03"))
        assertEquals("a\\x12b", WifiRadioServices.unescape("a\\x12b"))
        // Multi-byte UTF-8 written as escaped bytes: é = C3 A9 = \195\169
        assertEquals("é", WifiRadioServices.unescape("\\195\\169"))
    }
}

class WifiRadioDuplicateTest {
    private val found = WifiRadioServices.radio("_meshtastic._tcp", "Meshtastic", "192.168.1.183", 4403, mapOf("shortname" to "MMI", "id" to "!698520f4"))!!

    @Test
    fun meshtasticTxtIdBecomesTheDecimalNodeId() {
        assertEquals("1770332404", found.nodeId)
        assertNull(WifiRadioServices.radio("_meshcore._tcp", "x", "10.0.0.1", 5000, mapOf("id" to "!698520f4"))!!.nodeId)
    }

    @Test
    fun sameNodeSavedUnderAnotherAddressOrOverBluetoothIsHidden() {
        assertEquals(true, WifiRadioServices.alreadySaved(found, savedTcpHosts = setOf("meshtastic.lan"), savedNodeIds = setOf("1770332404")))
    }

    @Test
    fun sameHostOnAnyPortIsHidden() {
        assertEquals(true, WifiRadioServices.alreadySaved(found, savedTcpHosts = setOf("192.168.1.183"), savedNodeIds = emptySet()))
    }

    @Test
    fun otherRadiosStayListed() {
        assertEquals(false, WifiRadioServices.alreadySaved(found, savedTcpHosts = setOf("192.168.1.18"), savedNodeIds = setOf("1")))
    }

    @Test
    fun hostOfHandlesNamesIpv4AndBracketedIpv6() {
        assertEquals("radio.lan", WifiRadioServices.hostOf("radio.lan:4403"))
        assertEquals("192.168.1.5", WifiRadioServices.hostOf("192.168.1.5:5000"))
        assertEquals("fd00::5", WifiRadioServices.hostOf("[fd00::5]:4403"))
        assertEquals("radio.lan", WifiRadioServices.hostOf("radio.lan"))
    }
}
