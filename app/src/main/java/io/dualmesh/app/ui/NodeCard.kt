package io.dualmesh.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.dualmesh.app.model.MeshNetwork
import io.dualmesh.app.model.MeshNode

internal fun nodeColor(node: MeshNode): Color = Color(0xFF000000 or nodeColorRgb(node).toLong())

/** Short-name badge filled with the node's identity colour. */
@Composable
internal fun NodeChip(node: MeshNode, modifier: Modifier = Modifier) {
    val rgb = nodeColorRgb(node)
    Surface(
        modifier = modifier.defaultMinSize(minWidth = 64.dp, minHeight = 28.dp),
        shape = RoundedCornerShape(8.dp),
        color = nodeColor(node),
        contentColor = if (chipTextIsDark(rgb)) Color.Black else Color.White,
    ) {
        Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
            Text(nodeChipLabel(node), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/** Small outlined MC/MT marker that keeps the two meshes distinguishable. */
@Composable
internal fun MeshTag(network: MeshNetwork) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Text(
            if (network == MeshNetwork.MESHCORE) "MC" else "MT",
            Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
        )
    }
}

private fun qualityColor(quality: SignalQuality): Color = when (quality) {
    SignalQuality.GOOD -> SignalGreen
    SignalQuality.FAIR -> WarningAmber
    SignalQuality.BAD -> Color(0xFFFF9F43)
    SignalQuality.NONE -> SignalRed
}

/** Node directory card: identity-tinted surface, chip header, signal row and hardware/role/ID footer. */
@Composable
internal fun NodeCard(
    node: MeshNode,
    nowMillis: Long,
    favorite: Boolean,
    onFavorite: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val identity = nodeColor(node)
    val online = nodeIsOnline(node, nowMillis)
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
        shape = RoundedCornerShape(16.dp),
        color = lerp(ModalSurface, identity, 0.10f),
        border = BorderStroke(1.5.dp, identity.copy(alpha = if (online) 0.65f else 0.3f)),
        onClick = onClick,
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            NodeCardHeader(node, online, favorite, onFavorite)
            if (!node.localRadio) NodeCardSignalRow(node)
            batteryLabel(node)?.let { NodeStat("Battery", it) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            NodeCardFooter(node)
        }
    }
}

@Composable
private fun NodeCardHeader(node: MeshNode, online: Boolean, favorite: Boolean, onFavorite: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        NodeChip(node)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp)) {
            Text(node.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (node.localRadio) "This radio" else nodeLastSeenLabel(node).removePrefix("Last heard ").replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.labelMedium,
                color = if (online) SignalGreen else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        MeshTag(node.network)
        FavoriteNodeButton(favorite, onFavorite)
    }
}

@Composable
private fun NodeCardSignalRow(node: MeshNode) {
    val hop = nodeHopLabel(node)
    val quality = nodeSignalQuality(node)
    val snr = node.snr?.takeIf { node.viaMqtt != true }
    val rssi = node.rssi?.takeIf { node.viaMqtt != true }
    if (hop == null && snr == null && rssi == null && node.altitudeMeters == null) return
    val tint = quality?.let(::qualityColor) ?: MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        hop?.let { NodeStat("Route", it) }
        snr?.let { Text("SNR %.1f dB".format(it), style = MaterialTheme.typography.labelLarge, color = tint) }
        rssi?.let { Text("RSSI $it dBm", style = MaterialTheme.typography.labelLarge, color = tint) }
        quality?.let { Text(it.label, style = MaterialTheme.typography.labelLarge, color = tint, fontWeight = FontWeight.Bold) }
        if (snr == null) node.altitudeMeters?.let { NodeStat("Altitude", "$it m") }
    }
}

@Composable
private fun NodeStat(label: String, value: String) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun NodeCardFooter(node: MeshNode) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        val style = MaterialTheme.typography.labelMedium
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        // MeshCore adverts carry no hardware model, so leave the slot empty rather than "unknown".
        Text(node.hardware?.takeUnless { it == "UNSET" }.orEmpty(), style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        node.role?.let { Text(it, style = style, color = color, maxLines = 1, modifier = Modifier.padding(horizontal = 8.dp)) }
        Text(nodeDisplayId(node).take(12), style = style, color = color, maxLines = 1)
    }
}

/** "N online  N shown  N total" summary above the node list. */
@Composable
internal fun NodeListSummary(counts: NodeListCounts, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        listOf("online" to counts.online, "shown" to counts.shown, "total" to counts.total).forEach { (label, value) ->
            Text("$value $label", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun NodeSectionHeader(title: String) {
    Text(
        title,
        Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}
