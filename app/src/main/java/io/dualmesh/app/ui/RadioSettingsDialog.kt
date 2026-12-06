package io.dualmesh.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.dualmesh.app.R
import io.dualmesh.app.model.MeshNetwork
import io.dualmesh.app.settings.RadioSetting
import io.dualmesh.app.settings.RadioSettingsAccess
import io.dualmesh.app.settings.RadioSettingsSection
import io.dualmesh.app.settings.SettingKind

@Composable
internal fun RadioSettingsDialog(
    access: RadioSettingsAccess,
    network: MeshNetwork,
    radioName: String,
    connected: Boolean,
    onDismiss: () -> Unit,
) {
    val state by access.radioSettings.collectAsStateWithLifecycle()
    var selected by remember(access) { mutableStateOf<SettingsEntry.Section?>(null) }
    var channelsOpen by remember(access) { mutableStateOf(false) }
    var editRevision by remember(access) { mutableLongStateOf(0) }
    var query by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val navigateBack: () -> Unit = {
        when {
            selected != null -> { selected = null; error = null }
            channelsOpen -> channelsOpen = false
            else -> onDismiss()
        }
    }
    LaunchedEffect(access) { access.ensureSettingsLoaded().onFailure { error = it.message } }
    LaunchedEffect(state.busy, state.status) {
        if (saving && !state.busy) {
            saving = false
            if (state.error == null) selected = null
        }
    }
    val groups = remember(state.sections, network) { settingsCatalog(network, state.sections) }
    val open: (SettingsEntry.Section) -> Unit = { selected = it; editRevision = state.revision; error = null }
    // The dialog owns Android's back callback. Both the edge gesture and toolbar navigate
    // up one settings page; only backing out of the section list closes settings.
    Dialog(
        onDismissRequest = navigateBack,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        MaterialTheme(
            typography = Typography(),
            shapes = Shapes(small = RoundedCornerShape(8.dp), medium = RoundedCornerShape(12.dp), large = RoundedCornerShape(16.dp)),
        ) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = navigateBack) {
                            Icon(painterResource(R.drawable.ic_set_back), contentDescription = "Back")
                        }
                        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                            Text(selected?.title ?: if (channelsOpen) "Channels" else radioName,
                                style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (selected == null && !channelsOpen) "${network.label} settings" else "$radioName · ${network.label}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (selected == null) IconButton(enabled = connected && !state.busy, onClick = {
                            error = null
                            access.refreshSettings().onFailure { error = it.message }
                        }) { Icon(painterResource(R.drawable.ic_set_refresh), contentDescription = "Refresh") }
                    }
                    if (!connected || state.busy || state.status.startsWith("Saved")) {
                        Text(
                            if (connected) state.status else "Disconnected. Reconnect and refresh to save.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        )
                    }
                    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    (error ?: state.error)?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                    }
                    val current = selected
                    if (current == null) {
                        val enabled = connected && !state.busy
                        if (!channelsOpen) OutlinedTextField(
                            value = query, onValueChange = { query = it }, placeholder = { Text("Search settings") },
                            singleLine = true, textStyle = MaterialTheme.typography.bodyMedium, shape = RoundedCornerShape(28.dp),
                            leadingIcon = { Icon(painterResource(R.drawable.ic_set_search), contentDescription = null) },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            trailingIcon = { if (query.isNotEmpty()) TextButton(onClick = { query = "" }) { Text("Clear") } },
                        )
                        LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(bottom = 16.dp)) {
                            when {
                                channelsOpen -> {
                                    val channels = groups.flatMap { it.entries }.filterIsInstance<SettingsEntry.Channels>().firstOrNull()?.sections.orEmpty()
                                    item { SectionEntries(null, channels, enabled, open) }
                                }
                                query.isNotBlank() -> {
                                    val matches = searchSettings(groups, query)
                                    if (matches.isNotEmpty()) item { SectionEntries("Results", matches, enabled, open) }
                                    else item { Text("No settings match “$query”.", Modifier.padding(20.dp), style = MaterialTheme.typography.bodyMedium) }
                                }
                                else -> items(groups, key = { it.title }) { group ->
                                    SettingsGroupCard(group.title) {
                                        group.entries.forEach { entry ->
                                            when (entry) {
                                                is SettingsEntry.Section -> SettingsRow(entry.title, entry.icon.drawable(), enabled = enabled, onClick = { open(entry) })
                                                is SettingsEntry.Channels -> SettingsRow(entry.title, entry.icon.drawable(),
                                                    summary = "${entry.sections.size} channel${if (entry.sections.size == 1) "" else "s"}",
                                                    enabled = enabled, onClick = { channelsOpen = true })
                                            }
                                        }
                                    }
                                }
                            }
                            if (state.sections.isEmpty() && !state.busy) item {
                                Text("No settings available. Connect the radio and tap Refresh.", Modifier.padding(20.dp), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    } else {
                        key(current.section.id, editRevision) {
                            RadioSettingsEditor(
                                section = current.section,
                                enabled = connected && !state.busy && !saving,
                                onSave = { changes ->
                                    error = null
                                    access.saveSettings(current.section.id, changes, editRevision)
                                        .onSuccess { saving = true }
                                        .onFailure { error = it.message ?: "Could not save settings" }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Channel row summary: its name when the title lacks it (MeshCore titles are just "Channel N"),
 * otherwise Meshtastic's role, since an unnamed primary uses the modem preset's name.
 */
internal fun channelSummary(entry: SettingsEntry.Section): String? {
    if (!entry.section.id.startsWith("channel:")) return null
    val fields = entry.section.fields
    val name = fields.firstOrNull { it.id == "name" || it.id.endsWith(".name") }?.value?.takeIf { it.isNotBlank() }
    val role = fields.firstOrNull { it.id == "role" }?.value
    return when {
        role == "DISABLED" -> "Disabled"
        name != null -> name.takeUnless { entry.title.contains(it) } ?: role?.lowercase()?.replaceFirstChar(Char::uppercase)
        role == "PRIMARY" -> "Primary · modem preset name"
        else -> "Unnamed"
    }
}

@Composable
private fun SectionEntries(title: String?, entries: List<SettingsEntry.Section>, enabled: Boolean, open: (SettingsEntry.Section) -> Unit) {
    SettingsGroupCard(title) {
        entries.forEach { entry -> SettingsRow(entry.title, entry.icon.drawable(), summary = channelSummary(entry), enabled = enabled, onClick = { open(entry) }) }
    }
}

@Composable
private fun ColumnScope.RadioSettingsEditor(section: RadioSettingsSection, enabled: Boolean, onSave: (Map<String, String>) -> Unit) {
    var values by remember(section) { mutableStateOf(section.fields.associate { it.id to it.value }) }
    var editing by remember(section) { mutableStateOf<RadioSetting?>(null) }
    val changes = values.filter { (id, value) -> section.fields.first { it.id == id }.value != value }
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 4.dp)) {
        item {
            SettingsGroupCard(null) {
                section.fields.forEach { field ->
                    FieldRow(field, values[field.id].orEmpty(), enabled,
                        onToggle = { values = values + (field.id to it.toString()) }, onEdit = { editing = field })
                    // As in the Meshtastic app: test the broker straight from the address being edited.
                    if (section.id == "module:mqtt" && field.id == "address") MqttTestRow(values, enabled)
                }
            }
        }
        item {
            Text("Changes apply when you tap Save. Radio changes may disconnect the node.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
        }
    }
    HorizontalDivider()
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(enabled = enabled && changes.isNotEmpty(), onClick = { values = section.fields.associate { it.id to it.value } }) { Text("Reset edits") }
        Spacer(Modifier.weight(1f))
        Button(enabled = enabled && changes.isNotEmpty(), onClick = { onSave(changes) }) { Text("Save") }
    }
    editing?.let { field ->
        RadioFieldEditor(field, values[field.id].orEmpty(), onDismiss = { editing = null }) { value ->
            values = values + (field.id to value)
            editing = null
        }
    }
}

@Composable
private fun FieldRow(field: RadioSetting, value: String, enabled: Boolean, onToggle: (Boolean) -> Unit, onEdit: () -> Unit) {
    if (field.kind == SettingKind.BOOLEAN) {
        val checked = value == "true"
        SettingsRow(field.label, icon = null, summary = field.help.ifEmpty { null }, enabled = enabled, checked = checked, onToggle = onToggle) {
            Switch(checked = checked, onCheckedChange = null, enabled = enabled)
        }
        return
    }
    val summary = when {
        field.kind == SettingKind.SECRET && value.isNotEmpty() -> "••••••••"
        value.isEmpty() -> "Not set"
        else -> value.replace('\n', ' ')
    }
    val editable = field.kind != SettingKind.READ_ONLY
    SettingsRow(field.label, icon = null, summary = summary, enabled = enabled && editable, onClick = if (editable) onEdit else null)
}

@Composable
private fun RadioFieldEditor(field: RadioSetting, initialValue: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var value by remember(field.id) { mutableStateOf(initialValue) }
    var revealed by remember(field.id) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(field.label, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (field.kind == SettingKind.CHOICE) {
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(field.choices) { choice ->
                            Row(Modifier.fillMaxWidth().toggleable(value == choice, role = Role.RadioButton, onValueChange = { value = choice }).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = value == choice, onClick = null)
                                Text(choice, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = value, onValueChange = { value = it }, modifier = Modifier.fillMaxWidth(),
                        singleLine = !field.help.startsWith("One value per line"),
                        visualTransformation = if (field.kind == SettingKind.SECRET && !revealed) PasswordVisualTransformation() else VisualTransformation.None,
                        keyboardOptions = KeyboardOptions(keyboardType = when (field.kind) {
                            SettingKind.NUMBER -> KeyboardType.Text
                            SettingKind.SECRET -> KeyboardType.Password
                            else -> KeyboardType.Text
                        }),
                        trailingIcon = { if (field.kind == SettingKind.SECRET) TextButton(onClick = { revealed = !revealed }) { Text(if (revealed) "Hide" else "Show") } },
                    )
                }
                if (field.help.isNotBlank()) Text(field.help, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { onDone(value) }) { Text("Done") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Meshtastic's MQTT "Test connection": the phone connects to the broker with the draft address, TLS
 * and credentials, then disconnects. A result is shown only while those inputs are unchanged.
 */
@Composable
private fun MqttTestRow(values: Map<String, String>, enabled: Boolean) {
    val probe = mqttProbeInputs(values)
    var result by remember { mutableStateOf<Pair<MqttProbeInputs, io.dualmesh.app.transport.MqttProbeResult>?>(null) }
    var probing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(enabled = enabled && !probing, onClick = {
            probing = true
            scope.launch {
                val outcome = io.dualmesh.app.transport.MqttBrokerProbe.probe(probe.address, probe.tls, probe.username, probe.password)
                result = probe to outcome
                probing = false
            }
        }) { Text(if (probing) "Testing…" else "Test connection") }
        Spacer(Modifier.width(12.dp))
        val shown = result?.takeIf { it.first == probe }?.second
        when {
            probing -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            shown != null -> Text(
                shown.message, style = MaterialTheme.typography.bodySmall,
                color = if (shown is io.dualmesh.app.transport.MqttProbeResult.Reachable) SignalGreen else MaterialTheme.colorScheme.error,
            )
            probe.defaultBroker -> Text("Blank address: tests mqtt.meshtastic.org with the firmware's default login.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

internal data class MqttProbeInputs(val address: String, val tls: Boolean, val username: String, val password: String, val defaultBroker: Boolean) {
    override fun toString(): String = "MqttProbeInputs($address, tls=$tls, <credentials redacted>)"
}

/** Mirrors the firmware: a blank address means the public broker with its published default login. */
internal fun mqttProbeInputs(values: Map<String, String>): MqttProbeInputs {
    val address = values["address"].orEmpty().trim()
    val tls = values["tls_enabled"] == "true"
    return if (address.isEmpty()) MqttProbeInputs("", tls, "meshdev", "large4cats", defaultBroker = true)
    else MqttProbeInputs(address, tls, values["username"].orEmpty(), values["password"].orEmpty(), defaultBroker = false)
}

