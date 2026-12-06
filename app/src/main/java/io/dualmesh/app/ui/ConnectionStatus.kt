package io.dualmesh.app.ui

import io.dualmesh.app.model.ConnectionState

internal enum class StatusTone { GOOD, BUSY, WARN, IDLE }

internal data class ConnectionStatus(val label: String, val tone: StatusTone)

/** Human status line for a radio profile on the Connections screen. */
internal fun connectionStatus(
    enabled: Boolean,
    saved: Boolean,
    state: ConnectionState?,
    retryAtMillis: Long?,
    nowMillis: Long,
): ConnectionStatus = when {
    !enabled -> ConnectionStatus(if (saved) "Automatic reconnect off" else "Available", StatusTone.IDLE)
    state == ConnectionState.CONNECTED -> ConnectionStatus("Connected · reconnect enabled", StatusTone.GOOD)
    state == ConnectionState.CONNECTING -> ConnectionStatus("Connecting…", StatusTone.BUSY)
    retryAtMillis != null -> ConnectionStatus("Reconnect in ${((retryAtMillis - nowMillis) / 1000).coerceAtLeast(0)}s", StatusTone.BUSY)
    else -> ConnectionStatus("Waiting to reconnect", StatusTone.WARN)
}
