package io.dualmesh.app.ui

import io.dualmesh.app.model.MeshNode
import io.dualmesh.app.model.UnifiedMessage

/** Messages closer together than this from the same sender share one header. */
private const val MESSAGE_GROUP_GAP_MILLIS = 5 * 60_000L

/**
 * Node used to draw a message's sender chip and bubble tint. Outgoing messages use the local radio;
 * incoming ones match a node on the same mesh by long or short name, preferring the receiving radio.
 * Unknown senders get a stand-in node so their colour stays stable across messages.
 */
internal fun resolveSenderNode(message: UnifiedMessage, nodes: List<MeshNode>): MeshNode {
    val sameMesh = nodes.filter { it.network == message.network }
    val preferRadio = compareByDescending<MeshNode> { it.deviceId == message.deviceId }.thenByDescending { it.lastHeardMillis }
    val match = if (message.outgoing) {
        sameMesh.filter { it.localRadio }.sortedWith(preferRadio).firstOrNull()
    } else {
        val senderNum = meshtasticSenderNumber(message)
        sameMesh.filter {
            !it.localRadio && (it.name.equals(message.sender, ignoreCase = true) ||
                it.shortName?.equals(message.sender, ignoreCase = true) == true ||
                (senderNum != null && it.id == senderNum))
        }.sortedWith(preferRadio).firstOrNull()
    }
    return match ?: MeshNode(
        network = message.network,
        deviceId = message.deviceId,
        id = meshtasticSenderNumber(message) ?: "sender:${message.sender}",
        name = message.sender,
        source = "message sender",
    )
}

internal fun messageStartsGroup(previous: UnifiedMessage?, current: UnifiedMessage): Boolean =
    previous == null ||
        previous.outgoing != current.outgoing ||
        previous.sender != current.sender ||
        current.timestampMillis - previous.timestampMillis > MESSAGE_GROUP_GAP_MILLIS

/** "!754cf016"-style Meshtastic senders as the decimal node number used for node ids. */
private fun meshtasticSenderNumber(message: UnifiedMessage): String? =
    message.sender.takeIf { message.network == io.dualmesh.app.model.MeshNetwork.MESHTASTIC && it.startsWith("!") && it.length == 9 }
        ?.drop(1)?.toUIntOrNull(16)?.toString()
