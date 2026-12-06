package io.dualmesh.app.ui

import io.dualmesh.app.model.DeliveryState
import io.dualmesh.app.model.MeshNetwork
import io.dualmesh.app.model.MeshNode
import io.dualmesh.app.model.UnifiedMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageAppearanceTest {
    private fun msg(sender: String, at: Long, outgoing: Boolean = false, network: MeshNetwork = MeshNetwork.MESHTASTIC) = UnifiedMessage(
        id = "$sender$at", network = network, conversationId = "channel:0", sender = sender, text = "hi",
        timestampMillis = at, outgoing = outgoing, deliveryState = DeliveryState.RECEIVED, deviceId = "mt",
    )
    private val westEnd = MeshNode(MeshNetwork.MESHTASTIC, deviceId = "mt", id = "1967976470", name = "West End", shortName = "WEMT", source = "t")
    private val me = MeshNode(MeshNetwork.MESHTASTIC, deviceId = "mt", id = "2055768126", name = "car", shortName = "KC", localRadio = true, source = "t")

    @Test fun `incoming senders resolve to the matching node by long or short name`() {
        assertEquals(westEnd, resolveSenderNode(msg("West End", 1), listOf(me, westEnd)))
        assertEquals(westEnd, resolveSenderNode(msg("wemt", 1), listOf(me, westEnd)))
    }

    @Test fun `outgoing messages resolve to the local radio`() {
        assertEquals(me, resolveSenderNode(msg("car", 1, outgoing = true), listOf(westEnd, me)))
    }

    @Test fun `unknown senders get a stable stand-in node with their own colour`() {
        val a = resolveSenderNode(msg("!1309d5ec", 1), listOf(westEnd))
        val b = resolveSenderNode(msg("!1309d5ec", 99), listOf(westEnd))
        assertEquals("!1309d5ec", a.name)
        assertEquals(nodeColorRgb(a), nodeColorRgb(b))
        assertNotEquals(nodeColorRgb(a), nodeColorRgb(resolveSenderNode(msg("Someone else", 1), emptyList())))
    }

    @Test fun `nodes from the other mesh never match`() {
        val mc = westEnd.copy(network = MeshNetwork.MESHCORE)
        assertEquals("West End", resolveSenderNode(msg("West End", 1), listOf(mc)).name)
        assertNotEquals(mc, resolveSenderNode(msg("West End", 1), listOf(mc)))
    }

    @Test fun `a new group starts on sender change, direction change or a five minute gap`() {
        val first = msg("A", 0)
        assertTrue(messageStartsGroup(null, first))
        assertFalse(messageStartsGroup(first, msg("A", 60_000)))
        assertTrue(messageStartsGroup(first, msg("B", 60_000)))
        assertTrue(messageStartsGroup(first, msg("A", 60_000, outgoing = true)))
        assertTrue(messageStartsGroup(first, msg("A", 6 * 60_000)))
    }

    @Test fun `meshtastic hex sender ids match the node with that number`() {
        // !754cf016 == 1967976470
        assertEquals(westEnd, resolveSenderNode(msg("!754cf016", 1), listOf(me, westEnd)))
        val unknown = resolveSenderNode(msg("!050c22c4", 1), emptyList())
        assertEquals(0x0c22c4, nodeColorRgb(unknown))
    }
}
