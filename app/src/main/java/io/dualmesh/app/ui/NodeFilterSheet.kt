package io.dualmesh.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.dualmesh.app.model.MeshNetwork
import io.dualmesh.app.model.MeshNode

/** Bottom sheet of node filters, grouped into section cards. Applies to both the node list and map. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NodeFilterSheet(
    filters: NodeMapFilters,
    query: String,
    radios: List<Pair<String, String>>,
    roles: List<MeshNode>,
    onUpdate: (NodeMapFilters) -> Unit,
    onClearQuery: () -> Unit,
    onDismiss: () -> Unit,
) {
    val active = activeFilterCount(filters, query)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(0.88f).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Filter nodes", style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (active == 0) "Showing everything · your radios always stay visible" else "$active active · your radios always stay visible",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(onClick = { onUpdate(NodeMapFilters().copy(showLabels = filters.showLabels, darkTiles = filters.darkTiles, clusterNodes = filters.clusterNodes)); onClearQuery() }, enabled = active > 0) { Text("Reset") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = onDismiss) { Text("Done") }
            }
            if (query.isNotEmpty()) InputChip(selected = true, onClick = onClearQuery, label = { Text("Search: $query  ✕") })

            NodeDetailSection("Networks") {
                ChipFlow {
                    FilterChip(selected = filters.meshCore, onClick = { onUpdate(filters.copy(meshCore = !filters.meshCore)) }, label = { Text("MC · MeshCore") })
                    FilterChip(selected = filters.meshtastic, onClick = { onUpdate(filters.copy(meshtastic = !filters.meshtastic)) }, label = { Text("MT · Meshtastic") })
                    FilterChip(selected = filters.onlyFavorites, onClick = { onUpdate(filters.copy(onlyFavorites = !filters.onlyFavorites)) }, label = { Text("★ Favorites") })
                }
            }
            NodeDetailSection("Activity") {
                Text("Last heard", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ChipFlow {
                    listOf(0 to "Any time", 1 to "1 hour", 24 to "24 hours", 168 to "7 days").forEach { (hours, label) ->
                        FilterChip(selected = filters.lastHeardHours == hours, onClick = { onUpdate(filters.copy(lastHeardHours = hours)) }, label = { Text(label) })
                    }
                }
                FilterSwitch("Hide offline nodes", "Keep nodes heard within the last two hours.", filters.onlyOnline) { onUpdate(filters.copy(onlyOnline = it)) }
                FilterSwitch("Hide unheard nodes", "Require a recorded last-heard time.", filters.hideUnheard) { onUpdate(filters.copy(hideUnheard = it)) }
                FilterSwitch("Include unknown", "MT: no short name yet. MC: no advertised name.", filters.includeUnknown) { onUpdate(filters.copy(includeUnknown = it)) }
            }
            NodeDetailSection("Signal & source") {
                FilterSwitch("Only show direct nodes", "Known zero-hop RF nodes; unknown hop counts are hidden.", filters.onlyDirect) { onUpdate(filters.copy(onlyDirect = it)) }
                FilterSwitch("Exclude MQTT", "Hide nodes reported via MQTT.", filters.excludeMqtt) { onUpdate(filters.copy(excludeMqtt = it)) }
                FilterSwitch("Exclude infrastructure", "Hide routers, repeaters, and room servers.", filters.excludeInfrastructure) { onUpdate(filters.copy(excludeInfrastructure = it)) }
            }
            if (radios.isNotEmpty()) NodeDetailSection("Radio") {
                ChipFlow {
                    FilterChip(selected = filters.radioId == null, onClick = { onUpdate(filters.copy(radioId = null)) }, label = { Text("All radios") })
                    radios.forEach { (id, name) ->
                        FilterChip(selected = filters.radioId == id, onClick = { onUpdate(filters.copy(radioId = id)) }, label = { Text(name) })
                    }
                }
            }
            if (roles.isNotEmpty()) NodeDetailSection("Roles") {
                Text("Selected roles are shown.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ChipFlow {
                    FilterChip(selected = filters.excludedRoles.isEmpty(), onClick = { onUpdate(filters.copy(excludedRoles = emptySet())) }, label = { Text("All roles") })
                    roles.forEach { node ->
                        val key = mapRoleKey(node)
                        FilterChip(
                            selected = key !in filters.excludedRoles,
                            onClick = { onUpdate(filters.copy(excludedRoles = if (key in filters.excludedRoles) filters.excludedRoles - key else filters.excludedRoles + key)) },
                            label = { Text("${if (node.network == MeshNetwork.MESHCORE) "MC" else "MT"} · ${node.role}") },
                        )
                    }
                }
            }
            NodeDetailSection("Map display") {
                FilterSwitch("Node labels", "Show short names on the map.", filters.showLabels) { onUpdate(filters.copy(showLabels = it)) }
                FilterSwitch("Dark map", "Use darker street tiles.", filters.darkTiles) { onUpdate(filters.copy(darkTiles = it)) }
                FilterSwitch("Group nearby nodes", "Combine close markers into numbered bubbles. Turn off to show every node.", filters.clusterNodes) { onUpdate(filters.copy(clusterNodes = it)) }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ChipFlow(content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
private fun FilterSwitch(label: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
