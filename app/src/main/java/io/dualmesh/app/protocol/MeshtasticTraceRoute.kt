package io.dualmesh.app.protocol

import org.meshtastic.proto.Data
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum

/** Meshtastic firmware's default hop limit, used until the radio reports its LoRa config. */
internal const val MESHTASTIC_DEFAULT_HOP_LIMIT = 3
private const val MESHTASTIC_MAX_HOP_LIMIT = 7

/** The radio's configured hop limit clamped to the protocol's 0..7 range, or the firmware default if unknown. */
internal fun meshtasticHopLimit(configured: Int?): Int =
    (configured ?: MESHTASTIC_DEFAULT_HOP_LIMIT).coerceIn(0, MESHTASTIC_MAX_HOP_LIMIT)

/**
 * Route discovery request. It travels as far as the radio's configured hop limit, so traces reach
 * the same nodes that messages do; a fixed limit made routers beyond three hops time out.
 */
internal fun meshtasticTraceRoutePacket(from: Int, destination: Int, channel: Int, packetId: Int, hopLimit: Int): MeshPacket {
    require(hopLimit in 0..MESHTASTIC_MAX_HOP_LIMIT) { "Hop limit must be between 0 and $MESHTASTIC_MAX_HOP_LIMIT" }
    return MeshPacket(
        from = from,
        to = destination,
        channel = channel,
        decoded = Data(portnum = PortNum.TRACEROUTE_APP, want_response = true, dest = destination),
        id = packetId,
        hop_limit = hopLimit,
        hop_start = hopLimit,
        want_ack = true,
    )
}
