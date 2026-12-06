package io.dualmesh.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.dualmesh.app.DualMeshManager
import io.dualmesh.app.backend.MultiDeviceBackend
import io.dualmesh.app.connection.ConnectionProfileStore
import io.dualmesh.app.model.*
import io.dualmesh.app.transport.UsbRadioCatalog
import io.dualmesh.app.transport.WifiRadioServices
import kotlinx.coroutines.delay

internal fun ConnectionProfileStore.Transport.displayName(): String = when (this) {
    ConnectionProfileStore.Transport.BLE -> "Bluetooth"
    ConnectionProfileStore.Transport.TCP -> "Wi-Fi / TCP"
    ConnectionProfileStore.Transport.USB -> "USB / serial"
}

@Composable
internal fun RadioConnectionsDialog(manager: DualMeshManager, initialNetwork: MeshNetwork? = null, requestScan: () -> Unit, embedded: Boolean = false, onDismiss: () -> Unit) {
    val history by manager.connectionHistory.collectAsStateWithLifecycle()
    val mc by manager.meshCore.deviceConnections.collectAsStateWithLifecycle()
    val mt by manager.meshtastic.deviceConnections.collectAsStateWithLifecycle()
    val nearby by manager.scanner.devices.collectAsStateWithLifecycle()
    val scanning by manager.scanner.scanning.collectAsStateWithLifecycle()
    val usb by manager.usbRadios.devices.collectAsStateWithLifecycle()
    val wifiFound by manager.wifiDiscovery.radios.collectAsStateWithLifecycle()
    val wifiSearching by manager.wifiDiscovery.searching.collectAsStateWithLifecycle()
    val localNetworkAccess by manager.localNetworkAccess.collectAsStateWithLifecycle()
    val connectionNotice by manager.connectionNotice.collectAsStateWithLifecycle()
    val usbMessage by manager.usbRadios.message.collectAsStateWithLifecycle()
    val nodes by manager.nodes.collectAsStateWithLifecycle()
    var transport by rememberSaveable { mutableStateOf<ConnectionProfileStore.Transport?>(null) }
    var network by rememberSaveable { mutableStateOf(initialNetwork) }
    var query by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var addTcp by rememberSaveable { mutableStateOf(false) }
    var usbChoice by remember { mutableStateOf<UsbRadioCatalog.Device?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { manager.usbRadios.refresh(); now = System.currentTimeMillis(); delay(1_000) } }
    // Browse the local network only while this screen is visible, as the Meshtastic app does. Restarting
    // on every start also picks up access granted in system settings while the app was away.
    androidx.lifecycle.compose.LifecycleStartEffect(manager) {
        manager.startWifiDiscovery()
        onStopOrDispose { manager.stopWifiDiscovery() }
    }
    val connections = mc + mt
    val saved = history.values.flatten().filter {
        (network == null || it.network == network) && (transport == null || it.transport == transport) &&
            (it.name.contains(query, true) || it.address.contains(query, true) || it.network.label.contains(query, true) ||
                (it.transport == ConnectionProfileStore.Transport.USB && io.dualmesh.app.transport.UsbRadioTarget.parse(it.address).getOrNull()?.serial?.contains(query, true) == true))
    }.sortedWith(compareByDescending<ConnectionProfileStore.Profile> { it.enabled }.thenBy { it.name.lowercase() })
    val knownIds = history.values.flatten().map { MultiDeviceBackend.targetId(it) }.toSet()
    val bluetooth = nearby.filter { (network == null || it.network == network) && (it.name.contains(query, true) || it.address.contains(query, true)) }
        .map { ConnectionProfileStore.Profile(it.network, ConnectionProfileStore.Transport.BLE, it.address, it.name) }
        .filter { MultiDeviceBackend.targetId(it) !in knownIds }
    val savedProfiles = history.values.flatten()
    val wifi = wifiFound.filter { (network == null || it.network == network) && (it.name.contains(query, true) || it.address.contains(query, true)) }
        .filterNot { found ->
            // Hide radios already saved under another address (a hostname, an old DHCP lease) or over Bluetooth,
            // so enabling them cannot open a second connection that fights the first.
            WifiRadioServices.alreadySaved(
                found,
                savedTcpHosts = savedProfiles.filter { it.transport == ConnectionProfileStore.Transport.TCP && it.network == found.network }
                    .mapNotNull { WifiRadioServices.hostOf(it.address) }.toSet(),
                savedNodeIds = savedProfiles.filter { it.network == found.network }
                    .mapNotNull { ownNodeFor(nodes, MultiDeviceBackend.targetId(it))?.id }.toSet(),
            )
        }
        .map { ConnectionProfileStore.Profile(it.network, ConnectionProfileStore.Transport.TCP, it.address, it.name) }
        .filter { MultiDeviceBackend.targetId(it) !in knownIds }
    val serial = usb.filter { device ->
        (device.name.contains(query, true) || device.target.serial?.contains(query, true) == true) &&
            history.values.flatten().none { it.transport == ConnectionProfileStore.Transport.USB && it.address == device.target.encode() }
    }
    fun enable(profile: ConnectionProfileStore.Profile) { error = manager.retryConnection(profile).exceptionOrNull()?.message }
    @Composable fun RadioRow(profile: ConnectionProfileStore.Profile, savedProfile: Boolean) {
        val targetId = MultiDeviceBackend.targetId(profile)
        val connection = connections.firstOrNull { MultiDeviceBackend.targetId(it.profile) == targetId }
        val ownNode = ownNodeFor(nodes, targetId)
        val status = connectionStatus(profile.enabled, savedProfile, connection?.state, connection?.retryAtMillis, now)
        val toneColor = when (status.tone) {
            StatusTone.GOOD -> SignalGreen
            StatusTone.BUSY -> WarningAmber
            StatusTone.WARN -> SignalRed
            StatusTone.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        Surface(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
            shape = RoundedCornerShape(16.dp),
            color = ModalSurface,
            border = BorderStroke(1.5.dp, if (status.tone == StatusTone.IDLE) MaterialTheme.colorScheme.outlineVariant else toneColor.copy(alpha = 0.6f)),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (ownNode != null) NodeChip(ownNode) else MeshTag(profile.network)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(profile.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        val detail = if (profile.transport != ConnectionProfileStore.Transport.USB) profile.address
                            else io.dualmesh.app.transport.UsbRadioTarget.parse(profile.address).getOrNull()?.let { target ->
                                "${target.serial ?: "%04x:%04x".format(target.vendor, target.product)} · port ${target.port + 1}"
                            }.orEmpty()
                        Text("${profile.network.label} · ${profile.transport.displayName()} · $detail", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    Switch(checked = profile.enabled, onCheckedChange = { value -> if (value) enable(profile) else manager.disconnect(profile) },
                        modifier = Modifier.semantics { contentDescription = "Enable ${profile.name} · ${profile.network.label} · ${profile.transport.displayName()}" })
                }
                Text(status.label, style = MaterialTheme.typography.labelLarge, color = toneColor)
                connection?.mqttProxyStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                connection?.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                    if (profile.enabled) {
                        if (connection?.state != ConnectionState.CONNECTED) OutlinedButton(onClick = { enable(profile) }) { Text("Retry") }
                        if (connection?.isOutbound == true) {
                            Text("✓ Used for messages", style = MaterialTheme.typography.labelLarge, color = SignalGreen)
                        } else {
                            FilledTonalButton(onClick = { error = manager.selectDevice(profile).exceptionOrNull()?.message }, enabled = connection != null) { Text("Use for messages") }
                        }
                    } else if (savedProfile) TextButton(onClick = { manager.forgetConnection(profile) }) { Text("Forget", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
    ScreenPresentation(embedded, onDismiss) {
        MaterialTheme(typography = Typography()) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize().then(if (embedded) Modifier else Modifier.safeDrawingPadding())) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!embedded) TextButton(onClick = onDismiss) { Text("‹ Back") }
                        Text("Connections", Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(transport == null, { transport = null }, label = { Text("All") })
                        ConnectionProfileStore.Transport.entries.forEach { value -> FilterChip(transport == value, { transport = value }, label = { Text(value.displayName()) }) }
                    }
                    Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(network == null, { network = null }, label = { Text("Both meshes") })
                        MeshNetwork.entries.forEach { value -> FilterChip(network == value, { network = value }, label = { Text(if (value == MeshNetwork.MESHCORE) "MC" else "MT") }) }
                    }
                    TextField(
                        query, { query = it }, placeholder = { Text("Find radio") }, singleLine = true, shape = RoundedCornerShape(50),
                        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (transport == null || transport == ConnectionProfileStore.Transport.BLE) FilledTonalButton(onClick = requestScan, enabled = !scanning) { Text(if (scanning) "Scanning…" else "Scan Bluetooth") }
                        if (transport == null || transport == ConnectionProfileStore.Transport.TCP) FilledTonalButton(onClick = { addTcp = true }) { Text("Add Wi-Fi radio") }
                        if (transport == ConnectionProfileStore.Transport.USB) FilledTonalButton(onClick = { manager.usbRadios.refresh() }) { Text("Refresh USB") }
                    }
                    Text("Enable up to four radios per mesh. Each receives independently; choose one per mesh for messages.", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
                    (error ?: connectionNotice ?: usbMessage)?.let { Text(it, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                    LazyColumn(Modifier.weight(1f)) {
                        if (saved.isNotEmpty()) item { NodeSectionHeader("Saved radios") }
                        items(saved, key = { "saved:${MultiDeviceBackend.targetId(it)}" }) { RadioRow(it, true) }
                        if (transport == null || transport == ConnectionProfileStore.Transport.BLE) {
                            if (bluetooth.isNotEmpty()) item { NodeSectionHeader("Nearby Bluetooth") }
                            items(bluetooth, key = { "ble:${it.address}" }) { RadioRow(it, false) }
                            if (transport == ConnectionProfileStore.Transport.BLE && bluetooth.isEmpty() && saved.isEmpty()) item { Text("No radios found. Turn on Bluetooth and scan, or check saved radio filters.", Modifier.padding(16.dp)) }
                        }
                        if (transport == null || transport == ConnectionProfileStore.Transport.TCP) {
                            if (!localNetworkAccess) item {
                                ListItem(
                                    headlineContent = { Text("Find radios on this network") },
                                    supportingContent = { Text("Android needs local network access to look for Wi-Fi radios.") },
                                    trailingContent = { TextButton(onClick = manager::requestLocalNetworkAccess) { Text("Allow") } },
                                )
                            }
                            if (wifi.isNotEmpty()) item { NodeSectionHeader("On this network") }
                            items(wifi, key = { "wifi:${it.address}" }) { RadioRow(it, false) }
                        }
                        if (transport == null || transport == ConnectionProfileStore.Transport.USB) {
                            if (serial.isNotEmpty()) item { NodeSectionHeader("Attached USB radios") }
                            items(serial, key = { "usb:${it.target.encode()}" }) { device ->
                                ListItem(headlineContent = { Text(device.name) }, supportingContent = { Text(if (device.authorized) "Choose the firmware protocol" else "USB access permission required") }, trailingContent = { TextButton(onClick = { usbChoice = device }) { Text("Connect") } })
                            }
                            if (transport == ConnectionProfileStore.Transport.USB && serial.isEmpty() && saved.isEmpty()) item { Text("Attach a USB serial radio to this phone using USB host/OTG. Supported serial adapters appear here.", Modifier.padding(16.dp)) }
                        }
                        if (transport == ConnectionProfileStore.Transport.TCP && saved.isEmpty() && wifi.isEmpty()) item {
                            Text(
                                (if (wifiSearching) "Looking for radios on this Wi-Fi network… " else "") +
                                    "You can also add a radio by hostname or IP. MeshCore companion TCP uses port 5000; Meshtastic uses 4403 by default.",
                                Modifier.padding(16.dp),
                            )
                        }
                    }
                }
            }
            if (addTcp) AddWifiRadioDialog(network ?: MeshNetwork.MESHCORE, onDismiss = { addTcp = false }, onAdd = { mesh, address, name ->
                val result = manager.connectTcp(mesh, address, name)
                if (result.isSuccess) addTcp = false
                result
            })
            usbChoice?.let { device -> AlertDialog(onDismissRequest = { usbChoice = null }, title = { Text("USB radio protocol") }, text = { Text("Choose the firmware running on ${device.name}.") },
                confirmButton = { TextButton(onClick = { manager.connectUsb(MeshNetwork.MESHCORE, device.target); usbChoice = null }) { Text("MeshCore") } },
                dismissButton = { TextButton(onClick = { manager.connectUsb(MeshNetwork.MESHTASTIC, device.target); usbChoice = null }) { Text("Meshtastic") } }) }
        }
    }
}

@Composable
private fun AddWifiRadioDialog(initialNetwork: MeshNetwork, onDismiss: () -> Unit, onAdd: (MeshNetwork, String, String) -> Result<Unit>) {
    var network by rememberSaveable { mutableStateOf(initialNetwork) }
    var endpoint by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Add Wi-Fi / TCP radio") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { MeshNetwork.entries.forEach { value -> FilterChip(network == value, { network = value }, label = { Text(value.label) }) } }
            OutlinedTextField(endpoint, { endpoint = it }, label = { Text("Hostname or IP[:port]") }, supportingText = { Text("Default port: ${if (network == MeshNetwork.MESHCORE) 5000 else 4403}") }, singleLine = true)
            OutlinedTextField(name, { name = it }, label = { Text("Radio name (optional)") }, singleLine = true)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }, confirmButton = { TextButton(onClick = { error = onAdd(network, endpoint, name).exceptionOrNull()?.message }) { Text("Connect") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
