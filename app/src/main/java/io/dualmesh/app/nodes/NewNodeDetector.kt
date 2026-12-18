package io.dualmesh.app.nodes

import io.dualmesh.app.backend.MultiDeviceBackend
import io.dualmesh.app.connection.ConnectionProfileStore
import io.dualmesh.app.model.ConnectionState
import io.dualmesh.app.model.MeshNetwork
import io.dualmesh.app.model.MeshNode

/**
 * Picks out nodes heard for the first time, the way the Meshtastic app's "New node seen"
 * alert does: nodes a radio hands over in its initial NodeDB or contact sync are not new,
 * only nodes that turn up on the air after that sync finished are.
 *
 * Each radio is baselined in the first snapshot where it is connected and synced, so a
 * conflated snapshot that already holds the whole sync never alerts. Baselines are taken
 * before live radios are checked, so a node in one radio's sync never alerts on another. A node stays known
 * once seen on any radio of that mesh, or once stored in the node directory, so the same
 * node heard by a second radio or after a reconnect does not alert again.
 *
 * Nodes still named only by their id ("!1a2b3c4d", no short name) wait for their node
 * info, as Meshtastic does, and alert once the name arrives.
 */
class NewNodeDetector {
    private val known = mutableSetOf<Pair<MeshNetwork, String>>()
    private val baselined = mutableSetOf<DeviceKey>()

    private data class DeviceKey(
        val network: MeshNetwork,
        val transport: ConnectionProfileStore.Transport,
        val address: String,
    )

    /** Marks directory nodes as already known; call before the first [update]. */
    fun remember(nodes: List<MeshNode>) {
        nodes.filter(::identified).mapTo(known) { it.network to it.id }
    }

    /** Returns the nodes in [connections] that are new since each radio finished syncing. */
    fun update(connections: List<MultiDeviceBackend.DeviceConnection>): List<MeshNode> {
        val live = mutableListOf<MultiDeviceBackend.DeviceConnection>()
        connections.forEach { connection ->
            val profile = connection.profile
            val device = DeviceKey(profile.network, profile.transport, profile.address)
            val synced = connection.state == ConnectionState.CONNECTED && connection.nodesSynced
            when {
                // A radio still syncing proves nothing yet: its nodes neither alert nor hide
                // a node that another, synced radio hears live.
                !synced -> baselined -= device
                device !in baselined -> {
                    baselined += device
                    connection.nodes.filter(::identified).mapTo(known) { it.network to it.id }
                }
                else -> live += connection
            }
        }
        val fresh = mutableListOf<MeshNode>()
        live.forEach { connection ->
            connection.nodes
                .filter { identified(it) && !it.localRadio }
                .forEach { node -> if (known.add(node.network to node.id)) fresh += node }
        }
        return fresh
    }

    private fun identified(node: MeshNode): Boolean =
        node.network != MeshNetwork.MESHTASTIC || !(node.name.startsWith("!") && node.shortName == null)
}
