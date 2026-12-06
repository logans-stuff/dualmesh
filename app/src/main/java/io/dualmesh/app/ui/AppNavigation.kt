package io.dualmesh.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.dualmesh.app.DualMeshManager
import io.dualmesh.app.backend.MultiDeviceBackend
import io.dualmesh.app.model.ConnectionState
import io.dualmesh.app.model.MeshNetwork

internal enum class AppDestination(val label: String) {
    CHANNELS("Channels"), NODES("Nodes"), MAP("Map"), SETTINGS("Settings"), CONNECTIONS("Connections"),
}

@Composable
internal fun DestinationIcon(destination: AppDestination) {
    val icon = when (destination) {
        AppDestination.CHANNELS -> io.dualmesh.app.R.drawable.ic_nav_forum
        AppDestination.NODES -> io.dualmesh.app.R.drawable.ic_nav_nodes
        AppDestination.MAP -> io.dualmesh.app.R.drawable.ic_nav_map
        AppDestination.SETTINGS -> io.dualmesh.app.R.drawable.ic_nav_settings
        AppDestination.CONNECTIONS -> io.dualmesh.app.R.drawable.ic_map_radio
    }
    // Unselected tabs hide their text label, so the icon carries the name for accessibility.
    Icon(androidx.compose.ui.res.painterResource(icon), contentDescription = destination.label, modifier = Modifier.size(24.dp))
}

@Composable
internal fun RadioSettingsScreen(manager: DualMeshManager, layout: PhoneLayoutMode,
    onLayoutChange: (PhoneLayoutMode) -> Unit, onPacketLogs: () -> Unit) {
    val mc by manager.meshCore.deviceConnections.collectAsStateWithLifecycle()
    val mt by manager.meshtastic.deviceConnections.collectAsStateWithLifecycle()
    val connections = mt + mc
    val nodes by manager.nodes.collectAsStateWithLifecycle()
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item { Text("Settings", Modifier.padding(start = 20.dp, top = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.titleLarge) }
        item {
            SettingsGroupCard("Radio configuration") {
                if (connections.isEmpty()) SettingsRow("No radios yet", io.dualmesh.app.R.drawable.ic_map_radio,
                    summary = "Choose a radio in Connections to view its settings.", enabled = false)
                connections.forEach { connection ->
                    val id = MultiDeviceBackend.targetId(connection.profile)
                    val connected = connection.state == ConnectionState.CONNECTED
                    RadioSettingsRow(connection, ownNodeFor(nodes, id), connected) { editingId = id }
                }
            }
        }
        item {
            SettingsGroupCard("App") {
                SettingsRow("Phone layout", io.dualmesh.app.R.drawable.ic_set_dashboard,
                    summary = "Focused shows one mesh; Stacked shows both. Tablets use side by side.")
                Row(Modifier.padding(start = 56.dp, end = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhoneLayoutMode.entries.forEach { mode ->
                        FilterChip(selected = layout == mode, onClick = { onLayoutChange(mode) }, label = { Text(mode.label) })
                    }
                }
                SettingsRow("Packet logs", io.dualmesh.app.R.drawable.ic_set_code,
                    summary = "Inspect or record protocol traffic", onClick = onPacketLogs)
            }
        }
    }
    val editing = connections.firstOrNull { MultiDeviceBackend.targetId(it.profile) == editingId }
    if (editing != null) {
        val backend = if (editing.profile.network == MeshNetwork.MESHCORE) manager.meshCore else manager.meshtastic
        val access = backend.settingsFor(editingId!!)
        if (access != null) RadioSettingsDialog(access, editing.profile.network, editing.profile.name, editing.state == ConnectionState.CONNECTED, onDismiss = { editingId = null })
    }
}

/** One radio in the Settings list: its own node chip (or mesh tag), name, link state and a chevron. */
@Composable
private fun RadioSettingsRow(connection: MultiDeviceBackend.DeviceConnection, ownNode: io.dualmesh.app.model.MeshNode?, connected: Boolean, onOpen: () -> Unit) {
    val state = connection.state.name.lowercase().replaceFirstChar { it.uppercase() }
    Row(
        Modifier.fillMaxWidth().clickable(enabled = connected, onClick = onOpen).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        if (ownNode != null) NodeChip(ownNode) else MeshTag(connection.profile.network)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(connection.profile.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                "${connection.profile.network.label} · ${connection.profile.transport.displayName()} · $state",
                style = MaterialTheme.typography.bodySmall, color = if (connected) SignalGreen else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (connected) Icon(androidx.compose.ui.res.painterResource(io.dualmesh.app.R.drawable.ic_set_chevron), contentDescription = "Configure",
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
