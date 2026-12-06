package io.dualmesh.app.ui

import io.dualmesh.app.ConversationKey
import io.dualmesh.app.addUnread
import io.dualmesh.app.markConversationRead
import io.dualmesh.app.model.DeliveryState
import io.dualmesh.app.model.MeshNetwork
import io.dualmesh.app.model.MeshNode
import io.dualmesh.app.model.UnifiedMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryAndUnreadTest {
    private val node = MeshNode(MeshNetwork.MESHTASTIC, id = "1", name = "N", source = "t")

    @Test fun `lithium voltage maps to an estimated percentage`() {
        assertEquals(100, batteryPercentFromMillivolts(4250))
        assertEquals(100, batteryPercentFromMillivolts(4200))
        assertEquals(0, batteryPercentFromMillivolts(3000))
        assertEquals(0, batteryPercentFromMillivolts(2500))
        val mid = batteryPercentFromMillivolts(3800)
        assertTrue("3.8 V should be mid-range, was $mid", mid in 40..70)
        assertTrue(batteryPercentFromMillivolts(3900) > batteryPercentFromMillivolts(3700))
    }

    @Test fun `battery label covers percent, external power, voltage only and unknown`() {
        assertEquals("87%", batteryLabel(node.copy(batteryLevel = 87)))
        assertEquals("Powered", batteryLabel(node.copy(batteryLevel = 101)))
        assertEquals("3.92 V", batteryLabel(node.copy(batteryVoltage = 3.92f)))
        assertEquals("87% · 4.01 V", batteryLabel(node.copy(batteryLevel = 87, batteryVoltage = 4.01f)))
        assertNull(batteryLabel(node))
        assertNull(batteryLabel(node.copy(batteryLevel = 0, batteryVoltage = 0f)))
    }

    private fun msg(id: String, conversation: String = "channel:0", outgoing: Boolean = false, reaction: Boolean = false) = UnifiedMessage(
        id = id, network = MeshNetwork.MESHTASTIC, conversationId = conversation, sender = "A", text = "hi",
        timestampMillis = 1, outgoing = outgoing, deliveryState = DeliveryState.RECEIVED, deviceId = "mt",
        reactionToMessageId = if (reaction) "x" else null, reactionEmoji = if (reaction) "👍" else null,
    )

    @Test fun `only new incoming non-reaction messages count as unread, once each`() {
        var unread = emptyMap<ConversationKey, Set<String>>()
        unread = addUnread(unread, msg("1"))
        unread = addUnread(unread, msg("1"))
        unread = addUnread(unread, msg("2", conversation = "contact:abc"))
        unread = addUnread(unread, msg("3", outgoing = true))
        unread = addUnread(unread, msg("4", reaction = true))
        assertEquals(2, unread.values.sumOf { it.size })
    }

    @Test fun `marking a conversation read clears only that conversation`() {
        var unread = emptyMap<ConversationKey, Set<String>>()
        unread = addUnread(unread, msg("1"))
        unread = addUnread(unread, msg("2", conversation = "contact:abc"))
        unread = markConversationRead(unread, MeshNetwork.MESHTASTIC, "mt", "channel:0")
        assertEquals(mapOf(ConversationKey(MeshNetwork.MESHTASTIC, "mt", "contact:abc") to setOf("2")), unread)
    }
}
