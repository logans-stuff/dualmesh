package io.dualmesh.app.ui

import io.dualmesh.app.model.MeshNetwork
import io.dualmesh.app.model.MeshNode
import org.junit.Assert.assertEquals
import org.junit.Test

class NodeListSortTest {
    @Test fun sortsKnownHopsAndSignalAheadOfUnknownAndBreaksTiesDeterministically() {
        val nodes = listOf(
            MeshNode(MeshNetwork.MESHCORE, id = "a", name = "Zulu", source = "test"),
            MeshNode(MeshNetwork.MESHTASTIC, id = "b", name = "bravo", source = "test", hopsAway = 0, snr = -5f, lastHeardMillis = 40),
            MeshNode(MeshNetwork.MESHCORE, id = "c", name = "Alpha", source = "test", hopsAway = 2, snr = 3f, lastHeardMillis = 50),
        )
        assertEquals(listOf("c", "b", "a"), sortNodeList(nodes, NodeSort.NAME).map { it.id })
        assertEquals(listOf("b", "c", "a"), sortNodeList(nodes, NodeSort.HOPS).map { it.id })
        assertEquals(listOf("c", "b", "a"), sortNodeList(nodes, NodeSort.SIGNAL).map { it.id })
        assertEquals(listOf("c", "b", "a"), sortNodeList(nodes, NodeSort.LAST_HEARD).map { it.id })
    }
}

class OwnNodeSectionTest {
    private val own = MeshNode(MeshNetwork.MESHTASTIC, deviceId = "mt", id = "1", name = "car", localRadio = true, source = "t")
    private val ownMc = own.copy(network = MeshNetwork.MESHCORE, deviceId = "mc", id = "ab", name = "Base")
    private val remote = own.copy(id = "2", name = "Alpha", localRadio = false)

    @Test fun `own radios are listed separately whatever the filters show`() {
        val split = splitOwnNodes(all = listOf(remote, own, ownMc), visible = listOf(remote), radioIds = setOf("mt", "mc"))
        assertEquals(listOf(ownMc, own), split.own)
        assertEquals(listOf(remote), split.others)
    }

    @Test fun `own radios never appear in the remote list`() {
        val split = splitOwnNodes(all = listOf(remote, own), visible = listOf(own, remote), radioIds = setOf("mt"))
        assertEquals(listOf(own), split.own)
        assertEquals(listOf(remote), split.others)
    }

    @Test fun `radios without a saved connection are not pinned`() {
        val split = splitOwnNodes(all = listOf(own, ownMc), visible = emptyList(), radioIds = setOf("mt"))
        assertEquals(listOf(own), split.own)
    }

    @Test fun `an own radio heard through another radio is not listed twice`() {
        val heardByOther = ownMc.copy(deviceId = "mt-2", localRadio = false)
        val split = splitOwnNodes(all = listOf(ownMc, heardByOther), visible = listOf(heardByOther, remote), radioIds = setOf("mc"))
        assertEquals(listOf(ownMc), split.own)
        assertEquals(listOf(remote), split.others)
    }

    @Test fun `a lingering old identity on the same radio is not pinned twice`() {
        val old = own.copy(id = "old", lastHeardMillis = 10)
        val current = own.copy(lastHeardMillis = 99)
        val split = splitOwnNodes(all = listOf(old, current), visible = emptyList(), radioIds = setOf("mt"))
        assertEquals(listOf(current), split.own)
        assertEquals(current, ownNodeFor(listOf(old, current), "mt"))
    }
}
