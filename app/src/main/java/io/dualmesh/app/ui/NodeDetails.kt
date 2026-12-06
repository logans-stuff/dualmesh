package io.dualmesh.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.dualmesh.app.model.*
import java.text.DateFormat
import java.util.Date

@Composable
internal fun NodeDetailContent(
    node: MeshNode, favorite: Boolean, onFavorite: () -> Unit,
    traces: List<TraceRouteResult>, traceEnabled: Boolean, onTrace: () -> Unit,
    onMap: () -> Unit, onStats: (() -> Unit)?, onRoute: (() -> Unit)?,
) {
    val latestTrace = traces.lastOrNull()
    val tracing = latestTrace?.state == TraceRouteState.PENDING
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        NodeDetailHeader(node, favorite, onFavorite)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = onTrace, enabled = traceEnabled && !tracing) { Text(if (tracing) "Tracing…" else "Trace route") }
            if (node.hasValidMapPosition()) FilledTonalButton(onClick = onMap) { Text("Show on map") }
            onStats?.let { FilledTonalButton(onClick = it) { Text("Request stats") } }
            onRoute?.let { FilledTonalButton(onClick = it) { Text("Set route") } }
        }
        if (!node.localRadio) NodeDetailSection("Signal") {
            DetailGrid(listOfNotNull(
                nodeHopLabel(node)?.let { "Route" to it },
                node.snr?.let { "SNR" to "%.1f dB".format(it) },
                node.rssi?.let { "RSSI" to "$it dBm" },
                nodeSignalQuality(node)?.let { "Quality" to it.label },
                "Transport" to when (node.viaMqtt) { true -> "MQTT"; false -> "Radio"; null -> "Not reported" },
                "Last heard" to (node.lastHeardMillis.takeIf { it > 0 }?.let(::nodeTimestamp) ?: "Unknown"),
            ))
        }
        NodeDetailSection("Node info") {
            DetailGrid(listOfNotNull(
                node.shortName?.let { "Short name" to it },
                node.role?.let { "Role" to it },
                node.hardware?.takeUnless { it == "UNSET" }?.let { "Hardware" to it },
                batteryLabel(node)?.let { "Battery" to it },
                "Node ID" to nodeDisplayId(node),
                messagingLabel(node)?.let { "Messaging" to it },
                node.flags?.let { "Flags" to "0x${it.toString(16)}" },
                node.publicKey?.takeUnless { it.equals(node.id, ignoreCase = true) }?.let { "Public key" to it },
            ))
        }
        NodeDetailSection("Location") {
            if (node.hasValidMapPosition()) {
                DetailGrid(listOfNotNull(
                    "Coordinates" to "%.6f, %.6f".format(node.latitude, node.longitude),
                    node.altitudeMeters?.let { "Altitude" to "$it m" },
                    node.precisionBits?.let { "Precision" to "$it bits" },
                    node.positionTimeMillis?.let { "Updated" to nodeTimestamp(it) },
                ))
            } else Text("No location reported", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        NodeDetailSection("Source") {
            DetailGrid(listOfNotNull(
                "Network" to node.network.label,
                "Radio" to node.deviceName.ifBlank { "Saved radio" },
                "Reported by" to node.source,
                node.channel?.let { "Channel" to "$it" },
            ))
        }
        if (node.network == MeshNetwork.MESHCORE) NodeDetailSection("Route") {
            Text("Choose a direct path, flood, or an ordered repeater route on the source radio.", style = MaterialTheme.typography.bodyMedium)
            if (onRoute == null) Text("Connect the source radio to manage this route.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        NodeDetailSection("Traceroute") {
            if (latestTrace == null) Text("No traceroutes yet", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else TraceRouteStatus(latestTrace)
            var expanded by remember(node.deviceId, node.id) { mutableStateOf(false) }
            if (traces.size > 1) {
                TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Hide history" else "History (${traces.size - 1})") }
                if (expanded) traces.dropLast(1).asReversed().take(10).forEach { TraceRouteStatus(it) }
            }
        }
    }
}

/** Identity-tinted header: big chip, name, mesh tag, last heard and favourite. */
@Composable
private fun NodeDetailHeader(node: MeshNode, favorite: Boolean, onFavorite: () -> Unit) {
    val identity = nodeColor(node)
    val online = nodeIsOnline(node, System.currentTimeMillis())
    Surface(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp),
        color = lerp(ModalSurface, identity, 0.14f),
        border = BorderStroke(1.5.dp, identity.copy(alpha = if (online) 0.65f else 0.3f)),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            NodeChip(node, Modifier.defaultMinSize(minWidth = 76.dp, minHeight = 40.dp))
            Column(Modifier.weight(1f).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(node.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MeshTag(node.network)
                    Text(
                        if (node.localRadio) "This radio" else nodeLastSeenLabel(node).removePrefix("Last heard ").replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (online || node.localRadio) SignalGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            FavoriteNodeButton(favorite, onFavorite)
        }
    }
}

@Composable
internal fun NodeDetailSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

/** Two-column label-over-value grid; long values (keys, coordinates) take the full width. */
@Composable
private fun DetailGrid(values: List<Pair<String, String>>) {
    FlowRow(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), maxItemsInEachRow = 2) {
        values.forEach { (label, value) ->
            val wide = value.length > 22
            Column(Modifier.fillMaxWidth(if (wide) 1f else 0.5f).padding(end = 8.dp)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SelectionContainer { Text(value, style = MaterialTheme.typography.bodyLarge) }
            }
        }
    }
}

internal fun nodeDisplayId(node: MeshNode): String = if (node.network == MeshNetwork.MESHTASTIC)
    runCatching { "!${node.id.toUInt().toString(16).padStart(8, '0')}" }.getOrDefault(node.id) else node.id
private fun nodeTimestamp(time: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(time))

/**
 * Traceroute only needs a connected source radio and a remote target. Messaging opt-outs
 * (e.g. Meshtastic routers with is_unmessagable set) still answer route discovery.
 */
internal fun traceAvailable(node: MeshNode, radioConnected: Boolean): Boolean =
    radioConnected && !node.localRadio

internal fun messagingLabel(node: MeshNode): String? = when {
    node.localRadio -> "This radio"
    node.messageable == true -> "Available"
    node.messageable == false -> "Unavailable (node opted out)"
    else -> null
}
