package io.dualmesh.app.ui

import io.dualmesh.app.model.MeshNetwork
import io.dualmesh.app.settings.RadioSetting
import io.dualmesh.app.settings.RadioSettingsSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsCatalogTest {
    private fun section(id: String, title: String = id, vararg fields: String) =
        RadioSettingsSection(id, title, fields.map { RadioSetting(it, it, "") })

    @Test
    fun meshtasticFollowsTheAppsRadioThenModuleOrder() {
        // Arrive in the controller's order (owner, lora first, then the rest) to prove the catalog reorders.
        val groups = settingsCatalog(MeshNetwork.MESHTASTIC, listOf(
            section("owner", "Identity"), section("config:lora", "LoRa"), section("config:bluetooth"), section("config:device"),
            section("channel:1", "Channel 1 · Trail"), section("channel:0", "Channel 0"),
            section("module:telemetry"), section("module:mqtt"), section("module:store_forward"),
            section("config:sessionkey", "Sessionkey"), section("config:mystery", "Mystery"),
        ))
        assertEquals(listOf("Radio configuration", "Module configuration"), groups.map { it.title })
        assertEquals(listOf("User", "Channels", "Device", "LoRa", "Bluetooth", "Session Key", "Mystery"), groups[0].entries.map { it.title })
        assertEquals(listOf("MQTT", "Store & Forward", "Telemetry"), groups[1].entries.map { it.title })
        val channels = groups[0].entries[1] as SettingsEntry.Channels
        assertEquals(listOf("channel:0", "channel:1"), channels.sections.map { it.section.id })
        assertEquals(SettingsIcon.PERSON, groups[0].entries[0].icon)
        assertEquals(SettingsIcon.LORA, groups[0].entries[3].icon)
    }

    @Test
    fun meshcoreKeepsItsOwnSectionsInMeshCoreGroups() {
        val groups = settingsCatalog(MeshNetwork.MESHCORE, listOf(
            section("identity", "Identity"), section("radio", "Radio"), section("location", "Location"), section("privacy", "Privacy and telemetry"),
            section("bluetooth", "Bluetooth PIN"), section("path", "Path hashes"), section("tuning", "Radio tuning"),
            section("contacts", "Automatic contacts"), section("sensors", "GPS and sensors"), section("channel:0", "Channel 0"),
            section("future", "Future thing"),
        ))
        assertEquals(listOf("Node", "Radio", "Contacts & privacy", "Device", "Other"), groups.map { it.title })
        assertEquals(listOf("Identity", "Location", "Channels"), groups[0].entries.map { it.title })
        assertEquals(listOf("Radio", "Radio tuning", "Path hashes"), groups[1].entries.map { it.title })
        assertEquals(listOf("Automatic contacts", "Privacy and telemetry"), groups[2].entries.map { it.title })
        assertEquals(listOf("Bluetooth PIN", "GPS and sensors"), groups[3].entries.map { it.title })
        assertEquals(listOf("Future thing"), groups[4].entries.map { it.title })
    }

    @Test
    fun everySectionAppearsExactlyOnce() {
        val sections = listOf(section("owner"), section("config:x"), section("module:y"), section("channel:2"), section("channel:5"))
        val listed = settingsCatalog(MeshNetwork.MESHTASTIC, sections).flatMap { it.entries }
            .flatMap { if (it is SettingsEntry.Channels) it.sections else listOf(it as SettingsEntry.Section) }
            .map { it.section.id }
        assertEquals(sections.map { it.id }.sorted(), listed.sorted())
    }

    @Test
    fun searchReachesChannelsAndFieldLabels() {
        val groups = settingsCatalog(MeshNetwork.MESHTASTIC, listOf(
            section("config:lora", "LoRa", "Hop Limit"), section("channel:0", "Channel 0 · LongFast", "Name"), section("module:mqtt", "Module · MQTT"),
        ))
        assertEquals(listOf("config:lora"), searchSettings(groups, "hop").map { it.section.id })
        assertEquals(listOf("channel:0"), searchSettings(groups, "longfast").map { it.section.id })
        assertTrue(searchSettings(groups, "nothing-here").isEmpty())
    }
}

class SettingsLabelTest {
    @Test
    fun unitsAndAcronymsKeepTheirCase() {
        assertEquals("Frequency MHz", io.dualmesh.app.settings.ProtoSettings.label("frequency_mhz"))
        assertEquals("Bandwidth kHz", io.dualmesh.app.settings.ProtoSettings.label("bandwidth_khz"))
        assertEquals("TX Power dBm", io.dualmesh.app.settings.ProtoSettings.label("tx_power_dbm"))
    }

    @Test
    fun channelRowsShowTheNameOnlyWhenTheTitleLacksIt() {
        fun entry(title: String, name: String) = SettingsEntry.Section(
            io.dualmesh.app.settings.RadioSettingsSection("channel:1", title, listOf(io.dualmesh.app.settings.RadioSetting("name", "Name", name))),
            title, SettingsIcon.CHANNELS)
        assertEquals("Camp", channelSummary(entry("Channel 1", "Camp")))
        assertEquals(null, channelSummary(entry("Channel 1 · Camp", "Camp")))
        assertEquals("Unnamed", channelSummary(entry("Channel 1", "")))
    }

    @Test
    fun meshtasticChannelRowsShowTheirRole() {
        fun entry(title: String, name: String, role: String) = SettingsEntry.Section(
            io.dualmesh.app.settings.RadioSettingsSection("channel:0", title, listOf(
                io.dualmesh.app.settings.RadioSetting("settings.name", "Name", name), io.dualmesh.app.settings.RadioSetting("role", "Role", role))),
            title, SettingsIcon.CHANNELS)
        assertEquals("Primary · modem preset name", channelSummary(entry("Channel 0", "", "PRIMARY")))
        assertEquals("Secondary", channelSummary(entry("Channel 1 · Trail", "Trail", "SECONDARY")))
        assertEquals("Disabled", channelSummary(entry("Channel 5", "", "DISABLED")))
    }
}
