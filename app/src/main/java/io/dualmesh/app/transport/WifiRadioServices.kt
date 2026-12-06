package io.dualmesh.app.transport

import io.dualmesh.app.model.MeshNetwork

/** A radio announced on the local network over mDNS / DNS-SD. */
data class DiscoveredWifiRadio(
    val network: MeshNetwork,
    val name: String,
    val host: String,
    val port: Int,
    /** Node number in DualMesh's node-ID form (unsigned decimal), from Meshtastic's TXT `id`; null if unknown. */
    val nodeId: String? = null,
) {
    /** Same "host:port" form DualMeshManager.connectTcp saves, so saved radios are recognised. */
    val address: String get() = if (host.contains(':')) "[$host]:$port" else "$host:$port"
}

/** Service types radio firmware announces, and how to turn an NSD result into a radio. */
internal object WifiRadioServices {
    /**
     * Meshtastic firmware announces its TCP API (port 4403) as `_meshtastic._tcp` with TXT `shortname`
     * and `id` (firmware src/mesh/wifi/WiFiAPClient.cpp). MeshCore Wi-Fi companion builds compiled with
     * ENABLE_ESP_MDNS announce `_meshcore._tcp` (port 5000) with TXT `node-name`
     * (examples/companion_radio/main.cpp); other MeshCore builds are still added by IP.
     */
    val serviceTypes: Map<String, MeshNetwork> = mapOf(
        "_meshtastic._tcp" to MeshNetwork.MESHTASTIC,
        "_meshcore._tcp" to MeshNetwork.MESHCORE,
    )

    /** NSD reports types with surrounding dots ("._meshtastic._tcp" or "_meshtastic._tcp."). */
    fun networkFor(serviceType: String): MeshNetwork? = serviceTypes[serviceType.trim('.').lowercase()]

    fun radio(serviceType: String, serviceName: String, host: String?, port: Int, txt: Map<String, String> = emptyMap()): DiscoveredWifiRadio? {
        val network = networkFor(serviceType) ?: return null
        val address = host?.substringBefore('%')?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (port !in 1..65_535) return null
        val name = displayName(network, txt) ?: unescape(serviceName).ifBlank { address }
        return DiscoveredWifiRadio(network, name, address, port, nodeId(network, txt))
    }

    /**
     * Every Meshtastic radio announces the same instance name ("Meshtastic"), so its TXT short name and
     * node ID tell radios apart, as the Meshtastic app shows them. MeshCore sends its node name.
     */
    /**
     * True when a discovered radio is already saved: the same Meshtastic node (it may be saved by hostname,
     * an older DHCP address or over Bluetooth), or a saved Wi-Fi radio on the same host.
     */
    fun alreadySaved(found: DiscoveredWifiRadio, savedTcpHosts: Set<String>, savedNodeIds: Set<String>): Boolean =
        (found.nodeId != null && found.nodeId in savedNodeIds) || savedTcpHosts.any { it.equals(found.host, ignoreCase = true) }

    /** Host part of a saved "host:port" or "[ipv6]:port" address. */
    fun hostOf(address: String): String? {
        val value = address.trim()
        if (value.startsWith("[")) return value.substringAfter('[').substringBefore(']').takeIf { it.isNotEmpty() }
        return value.substringBeforeLast(':', value).takeIf { it.isNotEmpty() }
    }

    /** Meshtastic's TXT `id` is "!hex"; DualMesh stores Meshtastic node IDs as unsigned decimal. */
    private fun nodeId(network: MeshNetwork, txt: Map<String, String>): String? {
        if (network != MeshNetwork.MESHTASTIC) return null
        val hex = txt.entries.firstOrNull { it.key.equals("id", true) }?.value?.trim()?.removePrefix("!") ?: return null
        return hex.toUIntOrNull(16)?.toString()
    }

    private fun displayName(network: MeshNetwork, txt: Map<String, String>): String? {
        fun value(key: String) = txt.entries.firstOrNull { it.key.equals(key, true) }?.value?.trim()?.takeIf { it.isNotEmpty() }
        return when (network) {
            MeshNetwork.MESHTASTIC -> listOfNotNull(value("shortname"), value("id")).takeIf { it.isNotEmpty() }?.joinToString(" · ")
            MeshNetwork.MESHCORE -> value("node-name")
        }
    }

    /** DNS-SD escapes spaces and punctuation in instance names as `\DDD` decimal byte codes. */
    fun unescape(name: String): String {
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < name.length) {
            val digits = if (name[i] == '\\' && i + 3 < name.length) name.substring(i + 1, i + 4) else null
            val code = digits?.takeIf { d -> d.all(Char::isDigit) }?.toInt()?.takeIf { it <= 255 }
            if (code != null) {
                out.write(code); i += 4
            } else {
                val cp = name.codePointAt(i)
                out.write(String(Character.toChars(cp)).toByteArray(Charsets.UTF_8)); i += Character.charCount(cp)
            }
        }
        return out.toString(Charsets.UTF_8.name()).trim()
    }
}
