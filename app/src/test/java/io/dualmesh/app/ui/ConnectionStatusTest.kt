package io.dualmesh.app.ui

import io.dualmesh.app.model.ConnectionState
import org.junit.Assert.assertEquals
import org.junit.Test

class ConnectionStatusTest {
    @Test fun `disabled radios read as off or available`() {
        assertEquals(ConnectionStatus("Automatic reconnect off", StatusTone.IDLE), connectionStatus(enabled = false, saved = true, state = null, retryAtMillis = null, nowMillis = 0))
        assertEquals(ConnectionStatus("Available", StatusTone.IDLE), connectionStatus(enabled = false, saved = false, state = null, retryAtMillis = null, nowMillis = 0))
    }

    @Test fun `enabled radios report connection progress`() {
        assertEquals(ConnectionStatus("Connected · reconnect enabled", StatusTone.GOOD), connectionStatus(true, true, ConnectionState.CONNECTED, null, 0))
        assertEquals(ConnectionStatus("Connecting…", StatusTone.BUSY), connectionStatus(true, true, ConnectionState.CONNECTING, null, 0))
        assertEquals(ConnectionStatus("Reconnect in 4s", StatusTone.BUSY), connectionStatus(true, true, ConnectionState.DISCONNECTED, 5_000, 1_000))
        assertEquals(ConnectionStatus("Reconnect in 0s", StatusTone.BUSY), connectionStatus(true, true, ConnectionState.DISCONNECTED, 500, 1_000))
        assertEquals(ConnectionStatus("Waiting to reconnect", StatusTone.WARN), connectionStatus(true, true, ConnectionState.DISCONNECTED, null, 0))
    }
}
