package io.dualmesh.app.ui

import io.dualmesh.app.model.MeshNetwork
import io.dualmesh.app.model.MeshNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NodeTraceAvailabilityTest {
    private val router = MeshNode(
        network = MeshNetwork.MESHTASTIC, deviceId = "mt-radio", id = "1968500758",
        name = "Test router", role = "ROUTER", messageable = false, source = "test",
    )

    @Test fun `unmessageable infrastructure nodes can still be traced`() {
        assertTrue(traceAvailable(router, radioConnected = true))
    }

    @Test fun `the local radio cannot be traced`() {
        assertFalse(traceAvailable(router.copy(localRadio = true), radioConnected = true))
    }

    @Test fun `tracing needs the source radio to be connected`() {
        assertFalse(traceAvailable(router.copy(messageable = true), radioConnected = false))
    }

    @Test fun `messaging label distinguishes the local radio from opted-out nodes`() {
        assertEquals("Available", messagingLabel(router.copy(messageable = true)))
        assertEquals("Unavailable (node opted out)", messagingLabel(router))
        assertEquals("This radio", messagingLabel(router.copy(localRadio = true)))
        assertEquals(null, messagingLabel(router.copy(messageable = null)))
    }
}
