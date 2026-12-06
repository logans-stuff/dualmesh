package io.dualmesh.app.ui

import io.dualmesh.app.model.MeshNetwork
import io.dualmesh.app.model.MeshNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapMarkerIdsTest {
    private val node = MeshNode(MeshNetwork.MESHTASTIC, deviceId = "mt", id = "1967976470", name = "West End", shortName = "WEMT", source = "t")

    @Test fun `cluster image ids round-trip their point count`() {
        assertEquals("dm-cluster-12", clusterImageId(12))
        assertEquals(12, clusterCountFromImageId("dm-cluster-12"))
        assertEquals(1500, clusterCountFromImageId(clusterImageId(1500)))
    }

    @Test fun `non-cluster or malformed image ids are ignored`() {
        assertNull(clusterCountFromImageId("dm-node-abc"))
        assertNull(clusterCountFromImageId("dm-cluster-"))
        assertNull(clusterCountFromImageId("dm-cluster-0"))
        assertNull(clusterCountFromImageId("dm-cluster-x1"))
    }

    @Test fun `node image ids change with anything that changes the drawn chip`() {
        val base = nodeMarkerImageId(node, labels = true)
        assertEquals(base, nodeMarkerImageId(node.copy(lastHeardMillis = 99, snr = 3f), labels = true))
        assertNotEquals(base, nodeMarkerImageId(node, labels = false))
        assertNotEquals(base, nodeMarkerImageId(node.copy(localRadio = true), labels = true))
        assertNotEquals(base, nodeMarkerImageId(node.copy(shortName = "WEST"), labels = true))
        assertNotEquals(base, nodeMarkerImageId(node.copy(id = "1"), labels = true))
    }

    @Test fun `cluster labels abbreviate large counts`() {
        assertEquals("7", clusterLabel(7))
        assertEquals("999", clusterLabel(999))
        assertEquals("1k+", clusterLabel(1500))
    }
}
