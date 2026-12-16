package io.dualmesh.app.nodes

import io.dualmesh.app.backend.MultiDeviceBackend.DeviceConnection
import io.dualmesh.app.connection.ConnectionProfileStore
import io.dualmesh.app.model.ConnectionState
import io.dualmesh.app.model.MeshNetwork
import io.dualmesh.app.model.MeshNode
import org.junit.Assert.assertEquals
import org.junit.Test

class NewNodeDetectorTest {
    private fun profile(address: String = "AA:BB", network: MeshNetwork = MeshNetwork.MESHTASTIC) =
        ConnectionProfileStore.Profile(network, ConnectionProfileStore.Transport.BLE, address, "Radio $address")

    private fun node(
        id: String,
        name: String = "Node $id",
        shortName: String? = id.take(4),
        network: MeshNetwork = MeshNetwork.MESHTASTIC,
        localRadio: Boolean = false,
    ) = MeshNode(network = network, id = id, name = name, shortName = shortName, localRadio = localRadio, source = "test")

    private fun connection(
        nodes: List<MeshNode>,
        state: ConnectionState = ConnectionState.CONNECTED,
        synced: Boolean = true,
        address: String = "AA:BB",
    ) = DeviceConnection(
        profile = profile(address),
        state = state,
        isOutbound = true,
        channels = emptyList(),
        contacts = emptyList(),
        nodes = nodes,
        nodesSynced = synced,
    )

    private fun ids(nodes: List<MeshNode>) = nodes.map(MeshNode::id)

    @Test
    fun nodesFromTheInitialSyncNeverAlert() {
        val detector = NewNodeDetector()
        val dump = listOf(node("1"), node("2"), node("3"))

        assertEquals(emptyList<String>(), ids(detector.update(listOf(connection(dump.take(1), synced = false)))))
        assertEquals(emptyList<String>(), ids(detector.update(listOf(connection(dump, synced = true)))))
    }

    @Test
    fun conflatedSnapshotHoldingTheWholeSyncDoesNotAlert() {
        val detector = NewNodeDetector()
        // The collector missed every syncing snapshot and first sees the finished one.
        val result = detector.update(listOf(connection(listOf(node("1"), node("2")))))
        assertEquals(emptyList<String>(), ids(result))
    }

    @Test
    fun nodeHeardAfterSyncAlertsExactlyOnce() {
        val detector = NewNodeDetector()
        detector.update(listOf(connection(listOf(node("1")))))

        val withNew = listOf(node("1"), node("2"))
        assertEquals(listOf("2"), ids(detector.update(listOf(connection(withNew)))))
        assertEquals(emptyList<String>(), ids(detector.update(listOf(connection(withNew)))))
    }

    @Test
    fun nodesAlreadyInTheDirectoryDoNotAlert() {
        val detector = NewNodeDetector().apply { remember(listOf(node("2"))) }
        detector.update(listOf(connection(listOf(node("1")))))

        assertEquals(emptyList<String>(), ids(detector.update(listOf(connection(listOf(node("1"), node("2")))))))
    }

    @Test
    fun placeholderNodeAlertsOnceItsNameArrives() {
        val detector = NewNodeDetector()
        detector.update(listOf(connection(emptyList())))

        val placeholder = node("2", name = "!0000abcd", shortName = null)
        assertEquals(emptyList<String>(), ids(detector.update(listOf(connection(listOf(placeholder))))))
        val named = node("2", name = "Hilltop", shortName = "HILL")
        assertEquals(listOf("2"), ids(detector.update(listOf(connection(listOf(named))))))
    }

    @Test
    fun ownRadioAndNodesSeenByAnotherRadioDoNotAlert() {
        val detector = NewNodeDetector()
        detector.update(listOf(connection(emptyList()), connection(listOf(node("5")), address = "CC:DD")))

        val own = node("9", localRadio = true)
        val update = listOf(connection(listOf(own, node("5"))), connection(listOf(node("5")), address = "CC:DD"))
        assertEquals(emptyList<String>(), ids(detector.update(update)))
    }

    @Test
    fun reconnectingBaselinesAgainInsteadOfAlertingOnTheResync() {
        val detector = NewNodeDetector()
        detector.update(listOf(connection(listOf(node("1")))))
        detector.update(listOf(connection(emptyList(), state = ConnectionState.DISCONNECTED)))

        // While away the radio's NodeDB picked up node 7; its resync is not a live sighting.
        val resync = listOf(node("1"), node("7"))
        assertEquals(emptyList<String>(), ids(detector.update(listOf(connection(resync, synced = false)))))
        assertEquals(emptyList<String>(), ids(detector.update(listOf(connection(resync)))))
        assertEquals(listOf("8"), ids(detector.update(listOf(connection(resync + node("8"))))))
    }

    @Test
    fun connectedButStillSyncingDoesNotAlert() {
        val detector = NewNodeDetector()
        detector.update(listOf(connection(emptyList(), synced = false)))
        // MeshCore reports CONNECTED at self info, before the contact list arrives.
        assertEquals(emptyList<String>(), ids(detector.update(listOf(connection(listOf(node("1")), synced = false)))))
        assertEquals(emptyList<String>(), ids(detector.update(listOf(connection(listOf(node("1")))))))
    }

    @Test
    fun nodeInAStillSyncingRadioStillAlertsWhenASyncedRadioHearsIt() {
        val detector = NewNodeDetector()
        detector.update(listOf(connection(emptyList()), connection(emptyList(), synced = false, address = "CC:DD")))

        val syncingB = connection(listOf(node("X")), synced = false, address = "CC:DD")
        assertEquals(emptyList<String>(), ids(detector.update(listOf(connection(emptyList()), syncingB))))
        assertEquals(listOf("X"), ids(detector.update(listOf(connection(listOf(node("X"))), syncingB))))
    }

    @Test
    fun radioFinishingItsSyncDoesNotAlertForNodesAnotherRadioHearsInTheSameSnapshot() {
        val detector = NewNodeDetector()
        detector.update(listOf(connection(emptyList()), connection(emptyList(), synced = false, address = "CC:DD")))

        val update = listOf(connection(listOf(node("X"))), connection(listOf(node("X")), address = "CC:DD"))
        assertEquals(emptyList<String>(), ids(detector.update(update)))
    }

    @Test
    fun meshCoreContactNamedWithBangStillAlerts() {
        val detector = NewNodeDetector()
        val meshCore = { nodes: List<MeshNode> ->
            DeviceConnection(profile(network = MeshNetwork.MESHCORE), ConnectionState.CONNECTED, true,
                emptyList(), emptyList(), nodes, nodesSynced = true)
        }
        detector.update(listOf(meshCore(emptyList())))
        val relay = node("ab", name = "!Relay", shortName = null, network = MeshNetwork.MESHCORE)
        assertEquals(listOf("ab"), ids(detector.update(listOf(meshCore(listOf(relay))))))
    }
}

class NewNodeAlertTest {
    @Test
    fun alertUsesShortNameTitleAndLongNameText() {
        val alert = newNodeAlert(
            MeshNode(
                network = MeshNetwork.MESHTASTIC,
                deviceName = "Base T-Beam",
                id = "1",
                name = "Hilltop Repeater",
                shortName = "HILL",
                hardware = "RAK4631",
                hopsAway = 2,
                viaMqtt = true,
                source = "test",
            ),
        )
        assertEquals("New node seen: HILL", alert.title)
        assertEquals("Hilltop Repeater", alert.text)
        assertEquals("Meshtastic · via Base T-Beam · RAK4631 · 2 hops · MQTT", alert.details)
    }

    @Test
    fun meshCoreContactWithoutShortNameUsesItsName() {
        val alert = newNodeAlert(
            MeshNode(network = MeshNetwork.MESHCORE, id = "ab", name = "Ridge", hardware = "UNSET", hopsAway = 0, source = "test"),
        )
        assertEquals("New node seen: Ridge", alert.title)
        assertEquals("MeshCore · direct", alert.details)
    }
}
