package io.dualmesh.app.ui

import io.dualmesh.app.model.MeshNetwork
import io.dualmesh.app.model.MeshNode
import java.util.Locale

/** Nodes heard within this window count as online; matches the "Online" map filter. */
internal const val ONLINE_WINDOW_MILLIS = 2 * 3_600_000L

internal enum class SignalQuality(val label: String) { GOOD("Good"), FAIR("Fair"), BAD("Bad"), NONE("None") }

internal data class NodeListCounts(val online: Int, val shown: Int, val total: Int)

/**
 * Stable 24-bit RGB identity colour for a node.
 * Meshtastic: the low 24 bits of the node number. MeshCore: the first three public-key bytes.
 * Anything unparseable falls back to a hash of the id so the colour is still stable.
 */
internal fun nodeColorRgb(node: MeshNode): Int {
    val parsed = when (node.network) {
        MeshNetwork.MESHTASTIC -> node.id.toULongOrNull()?.toLong()
        MeshNetwork.MESHCORE -> node.id.take(6).takeIf { it.length == 6 }?.toLongOrNull(16)
    }
    return ((parsed ?: node.id.hashCode().toLong()) and 0xFFFFFF).toInt()
}

/** True when black text reads better than white on [rgb] (weighted luminance above 0.5). */
internal fun chipTextIsDark(rgb: Int): Boolean {
    val r = (rgb shr 16) and 0xFF
    val g = (rgb shr 8) and 0xFF
    val b = rgb and 0xFF
    return (0.299 * r + 0.587 * g + 0.114 * b) / 255.0 > 0.5
}

internal fun nodeChipLabel(node: MeshNode): String {
    node.shortName?.trim()?.takeIf { it.isNotEmpty() }?.let { return it.takeCodePoints(4).uppercase(Locale.ROOT) }
    val words = node.name.trim().split(Regex("\\s+")).filter { word -> word.any(Char::isLetterOrDigit) }
    val label = when {
        words.size >= 2 -> words.take(4).joinToString("") { it.takeCodePoints(1) }
        words.size == 1 -> words.first().takeCodePoints(4)
        else -> node.id.take(4)
    }
    return label.uppercase(Locale.ROOT)
}

/** Weaker of the SNR and RSSI bands; null when there is no SNR to judge. */
internal fun signalQuality(snr: Float?, rssi: Int?): SignalQuality? {
    if (snr == null) return null
    val snrBand = when {
        snr > -7f -> SignalQuality.GOOD
        snr > -15f -> SignalQuality.FAIR
        snr > -20f -> SignalQuality.BAD
        else -> SignalQuality.NONE
    }
    val rssiBand = when {
        rssi == null || rssi > -115 -> SignalQuality.GOOD
        rssi > -120 -> SignalQuality.FAIR
        rssi > -126 -> SignalQuality.BAD
        else -> SignalQuality.NONE
    }
    return maxOf(snrBand, rssiBand)
}

/** RF quality for nodes heard over the radio; MQTT-relayed readings say nothing about our link. */
internal fun nodeSignalQuality(node: MeshNode): SignalQuality? =
    if (node.viaMqtt == true) null else signalQuality(node.snr, node.rssi)

internal fun nodeIsOnline(node: MeshNode, nowMillis: Long): Boolean =
    node.lastHeardMillis > 0 && (nowMillis - node.lastHeardMillis).coerceAtLeast(0) <= ONLINE_WINDOW_MILLIS

internal fun nodeListCounts(all: List<MeshNode>, shown: List<MeshNode>, nowMillis: Long) = NodeListCounts(
    online = all.count { nodeIsOnline(it, nowMillis) },
    shown = shown.size,
    total = all.size,
)

internal fun nodeHopLabel(node: MeshNode): String? = when {
    node.viaMqtt == true -> "MQTT"
    node.hopsAway == null -> null
    node.hopsAway == 0 -> "Direct"
    node.hopsAway == 1 -> "1 hop"
    else -> "${node.hopsAway} hops"
}

internal const val CLUSTER_IMAGE_PREFIX = "dm-cluster-"

/** Style image id for a cluster bubble; the map requests these on demand by point count. */
internal fun clusterImageId(count: Int): String = "$CLUSTER_IMAGE_PREFIX$count"

internal fun clusterCountFromImageId(id: String): Int? =
    id.takeIf { it.startsWith(CLUSTER_IMAGE_PREFIX) }?.removePrefix(CLUSTER_IMAGE_PREFIX)?.toIntOrNull()?.takeIf { it > 0 }

internal fun clusterLabel(count: Int): String = if (count < 1000) count.toString() else "${count / 1000}k+"

/** Style image id for a node chip; equal ids always draw identical bitmaps, so images are shared. */
internal fun nodeMarkerImageId(node: MeshNode, labels: Boolean): String =
    "dm-node-${nodeColorRgb(node).toString(16)}-${if (labels) nodeChipLabel(node) else "dot"}-${if (node.localRadio) "own" else "peer"}"

/** First [count] Unicode code points, so emoji and other surrogate pairs are never split. */
internal fun String.takeCodePoints(count: Int): String =
    substring(0, offsetByCodePoints(0, minOf(count, codePointCount(0, length))))

/** Resting single-cell lithium voltage (mV) to state of charge, interpolated between points. */
private val LITHIUM_CURVE = listOf(
    4200 to 100, 4100 to 90, 4000 to 79, 3900 to 66, 3800 to 52,
    3700 to 36, 3600 to 20, 3500 to 10, 3400 to 5, 3300 to 2, 3000 to 0,
)

internal fun batteryPercentFromMillivolts(millivolts: Int): Int {
    if (millivolts >= LITHIUM_CURVE.first().first) return 100
    if (millivolts <= LITHIUM_CURVE.last().first) return 0
    val (high, low) = LITHIUM_CURVE.zipWithNext().first { (high, low) -> millivolts <= high.first && millivolts >= low.first }
    val span = (high.first - low.first).toFloat()
    return (low.second + (millivolts - low.first) / span * (high.second - low.second)).toInt()
}

/** "87%", "Powered", "3.92 V" or "87% · 4.01 V"; null when nothing useful was reported. */
internal fun batteryLabel(node: MeshNode): String? {
    val level = node.batteryLevel?.takeIf { it > 0 }
    val voltage = node.batteryVoltage?.takeIf { it > 0f }?.let { "%.2f V".format(java.util.Locale.ROOT, it) }
    val percent = level?.let { if (it > 100) "Powered" else "$it%" }
    return listOfNotNull(percent, voltage.takeIf { level == null || level <= 100 }).joinToString(" · ").ifEmpty { null }
}
