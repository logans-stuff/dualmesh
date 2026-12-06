package io.dualmesh.app.ui

import io.dualmesh.app.model.MeshNetwork
import io.dualmesh.app.settings.RadioSettingsSection

/** Glyph shown at the start of a settings row; mapped to a drawable in SettingsChrome. */
internal enum class SettingsIcon {
    PERSON, CHANNELS, DEVICE, POSITION, POWER, NETWORK, DISPLAY, LORA, BLUETOOTH, SECURITY,
    MQTT, SERIAL, NOTIFICATION, STORE_FORWARD, RANGE_TEST, TELEMETRY, CANNED_MESSAGE, AUDIO,
    REMOTE_HARDWARE, NEIGHBORS, LIGHTING, DETECTION, PATHS, PRIVACY, SENSORS, TUNING,
}

internal sealed interface SettingsEntry {
    val title: String
    val icon: SettingsIcon

    data class Section(val section: RadioSettingsSection, override val title: String, override val icon: SettingsIcon) : SettingsEntry

    /** One "Channels" row that opens the per-channel sections, as Meshtastic does. */
    data class Channels(val sections: List<Section>) : SettingsEntry {
        override val title get() = "Channels"
        override val icon get() = SettingsIcon.CHANNELS
    }
}

internal data class SettingsGroup(val title: String, val entries: List<SettingsEntry>)

private data class Slot(val group: String, val title: String, val icon: SettingsIcon)

// Order and names follow the Meshtastic Android app's Radio and Module configuration lists.
private val MESHTASTIC = linkedMapOf(
    "owner" to Slot(RADIO_CONFIG, "User", SettingsIcon.PERSON),
    CHANNELS_KEY to Slot(RADIO_CONFIG, "Channels", SettingsIcon.CHANNELS),
    "config:device" to Slot(RADIO_CONFIG, "Device", SettingsIcon.DEVICE),
    "config:position" to Slot(RADIO_CONFIG, "Position", SettingsIcon.POSITION),
    "config:power" to Slot(RADIO_CONFIG, "Power", SettingsIcon.POWER),
    "config:network" to Slot(RADIO_CONFIG, "Network", SettingsIcon.NETWORK),
    "config:display" to Slot(RADIO_CONFIG, "Display", SettingsIcon.DISPLAY),
    "config:lora" to Slot(RADIO_CONFIG, "LoRa", SettingsIcon.LORA),
    "config:bluetooth" to Slot(RADIO_CONFIG, "Bluetooth", SettingsIcon.BLUETOOTH),
    "config:security" to Slot(RADIO_CONFIG, "Security", SettingsIcon.SECURITY),
    "config:device_ui" to Slot(RADIO_CONFIG, "Device UI", SettingsIcon.DISPLAY),
    "config:sessionkey" to Slot(RADIO_CONFIG, "Session Key", SettingsIcon.SECURITY),
    "module:mqtt" to Slot(MODULE_CONFIG, "MQTT", SettingsIcon.MQTT),
    "module:serial" to Slot(MODULE_CONFIG, "Serial", SettingsIcon.SERIAL),
    "module:external_notification" to Slot(MODULE_CONFIG, "External Notification", SettingsIcon.NOTIFICATION),
    "module:store_forward" to Slot(MODULE_CONFIG, "Store & Forward", SettingsIcon.STORE_FORWARD),
    "module:range_test" to Slot(MODULE_CONFIG, "Range Test", SettingsIcon.RANGE_TEST),
    "module:telemetry" to Slot(MODULE_CONFIG, "Telemetry", SettingsIcon.TELEMETRY),
    "module:canned_message" to Slot(MODULE_CONFIG, "Canned Message", SettingsIcon.CANNED_MESSAGE),
    "module:audio" to Slot(MODULE_CONFIG, "Audio", SettingsIcon.AUDIO),
    "module:remote_hardware" to Slot(MODULE_CONFIG, "Remote Hardware", SettingsIcon.REMOTE_HARDWARE),
    "module:neighbor_info" to Slot(MODULE_CONFIG, "Neighbor Info", SettingsIcon.NEIGHBORS),
    "module:ambient_lighting" to Slot(MODULE_CONFIG, "Ambient Lighting", SettingsIcon.LIGHTING),
    "module:detection_sensor" to Slot(MODULE_CONFIG, "Detection Sensor", SettingsIcon.DETECTION),
    "module:paxcounter" to Slot(MODULE_CONFIG, "Paxcounter", SettingsIcon.NEIGHBORS),
    "module:statusmessage" to Slot(MODULE_CONFIG, "Status Message", SettingsIcon.CANNED_MESSAGE),
    "module:tak" to Slot(MODULE_CONFIG, "TAK", SettingsIcon.NEIGHBORS),
)

// MeshCore keeps its own sections; they are only grouped and given icons.
private val MESHCORE = linkedMapOf(
    "identity" to Slot("Node", "Identity", SettingsIcon.PERSON),
    "location" to Slot("Node", "Location", SettingsIcon.POSITION),
    CHANNELS_KEY to Slot("Node", "Channels", SettingsIcon.CHANNELS),
    "radio" to Slot("Radio", "Radio", SettingsIcon.LORA),
    "tuning" to Slot("Radio", "Radio tuning", SettingsIcon.TUNING),
    "path" to Slot("Radio", "Path hashes", SettingsIcon.PATHS),
    "contacts" to Slot("Contacts & privacy", "Automatic contacts", SettingsIcon.NEIGHBORS),
    "privacy" to Slot("Contacts & privacy", "Privacy and telemetry", SettingsIcon.PRIVACY),
    "bluetooth" to Slot("Device", "Bluetooth PIN", SettingsIcon.BLUETOOTH),
    "sensors" to Slot("Device", "GPS and sensors", SettingsIcon.SENSORS),
)

private const val RADIO_CONFIG = "Radio configuration"
private const val MODULE_CONFIG = "Module configuration"
private const val CHANNELS_KEY = "channels"

/**
 * Groups a radio's settings sections the way that network's own app does. Channels collapse into
 * one row; sections the app has no slot for still appear, after the known ones, so nothing hides.
 */
internal fun settingsCatalog(network: MeshNetwork, sections: List<RadioSettingsSection>): List<SettingsGroup> {
    val slots = if (network == MeshNetwork.MESHTASTIC) MESHTASTIC else MESHCORE
    val keys = slots.keys.toList()
    val channels = sections.filter { it.id.startsWith("channel:") }
        .sortedBy { it.id.substringAfter(':').toIntOrNull() ?: Int.MAX_VALUE }
        .map { SettingsEntry.Section(it, it.title, SettingsIcon.CHANNELS) }
    val placed = buildList {
        sections.filterNot { it.id.startsWith("channel:") }.forEach { section ->
            val slot = slots[section.id] ?: fallbackSlot(network, section)
            add(Triple(keys.indexOf(section.id).let { if (it < 0) Int.MAX_VALUE else it }, slot, SettingsEntry.Section(section, slot.title, slot.icon)))
        }
        if (channels.isNotEmpty()) add(Triple(keys.indexOf(CHANNELS_KEY), slots.getValue(CHANNELS_KEY), SettingsEntry.Channels(channels)))
    }.sortedWith(compareBy({ groupOrder(network, it.second.group) }, { it.first }, { it.third.title }))
    return placed.groupBy { it.second.group }.map { (group, items) -> SettingsGroup(group, items.map { it.third }) }
}

private fun fallbackSlot(network: MeshNetwork, section: RadioSettingsSection): Slot {
    val group = when {
        network == MeshNetwork.MESHCORE -> "Other"
        section.id.startsWith("module:") -> MODULE_CONFIG
        else -> RADIO_CONFIG
    }
    return Slot(group, section.title.removePrefix("Module · "), SettingsIcon.TUNING)
}

private fun groupOrder(network: MeshNetwork, group: String): Int {
    val order = if (network == MeshNetwork.MESHTASTIC) listOf(RADIO_CONFIG, MODULE_CONFIG)
    else listOf("Node", "Radio", "Contacts & privacy", "Device", "Other")
    return order.indexOf(group).let { if (it < 0) order.size else it }
}

/** Flat search across every section, channels included; matches section names and field labels. */
internal fun searchSettings(groups: List<SettingsGroup>, query: String): List<SettingsEntry.Section> {
    val all = groups.flatMap { it.entries }.flatMap { if (it is SettingsEntry.Channels) it.sections else listOf(it as SettingsEntry.Section) }
    return all.filter { entry ->
        entry.title.contains(query, true) || entry.section.title.contains(query, true) ||
            entry.section.fields.any { it.label.contains(query, true) }
    }
}
