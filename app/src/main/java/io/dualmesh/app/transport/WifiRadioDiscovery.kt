package io.dualmesh.app.transport

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address
import java.net.InetAddress

/**
 * Finds radios that announce themselves on the local network, as the Meshtastic app does. Uses the
 * system's mDNS responder through NsdManager, so no multicast lock is needed. All state changes run on
 * the main thread; NSD callbacks arrive on a binder thread and are posted back.
 */
class WifiRadioDiscovery(context: Context) {
    private val nsd: NsdManager? = context.getSystemService(NsdManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val listeners = mutableMapOf<String, NsdManager.DiscoveryListener>()
    private val pending = ArrayDeque<NsdServiceInfo>()
    private val found = linkedMapOf<String, DiscoveredWifiRadio>()

    /** The resolve in flight. Callbacks for any other (stale or timed-out) resolve are ignored. */
    private var inFlight: InFlight? = null
    private class InFlight(val key: String, val listener: NsdManager.ResolveListener) {
        var lost = false
    }

    private val _radios = MutableStateFlow<List<DiscoveredWifiRadio>>(emptyList())
    val radios: StateFlow<List<DiscoveredWifiRadio>> = _radios.asStateFlow()

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    fun start() {
        val manager = nsd ?: return
        if (listeners.isNotEmpty()) return
        WifiRadioServices.serviceTypes.keys.forEach { type ->
            val listener = discoveryListener(type)
            listeners[type] = listener
            runCatching { manager.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener) }
                .onFailure { listeners.remove(type) }
        }
        _searching.value = listeners.isNotEmpty()
    }

    /** Stops browsing and forgets results, so a radio that left the network does not linger. */
    fun stop() {
        listeners.values.forEach { listener -> runCatching { nsd?.stopServiceDiscovery(listener) } }
        listeners.clear()
        cancelInFlight()
        pending.clear()
        found.clear()
        _radios.value = emptyList()
        _searching.value = false
    }

    private fun key(info: NsdServiceInfo) = "${info.serviceType.trim('.').lowercase()}/${info.serviceName}"

    private fun discoveryListener(type: String): NsdManager.DiscoveryListener = object : NsdManager.DiscoveryListener {
        override fun onServiceFound(info: NsdServiceInfo) { main.post { enqueue(info) } }
        override fun onServiceLost(info: NsdServiceInfo) { main.post { remove(info) } }
        override fun onDiscoveryStarted(serviceType: String) = Unit
        override fun onDiscoveryStopped(serviceType: String) = Unit
        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
            // Only drop this listener; a late failure must not remove one from a newer start().
            main.post { if (listeners[type] === this) listeners.remove(type); _searching.value = listeners.isNotEmpty() }
        }
        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
    }

    private fun enqueue(info: NsdServiceInfo) {
        if (listeners.isEmpty() || WifiRadioServices.networkFor(info.serviceType) == null) return
        if (pending.none { key(it) == key(info) }) pending.addLast(info)
        resolveNext()
    }

    private fun remove(info: NsdServiceInfo) {
        val key = key(info)
        pending.removeAll { key(it) == key }
        inFlight?.takeIf { it.key == key }?.lost = true
        if (found.remove(key) != null) publish()
    }

    /** Before Android 14 NsdManager resolves one service at a time, so resolve serially on every version. */
    @Suppress("DEPRECATION")
    private fun resolveNext() {
        val manager = nsd ?: return
        if (inFlight != null) return
        val next = pending.removeFirstOrNull() ?: return
        lateinit var current: InFlight
        val listener = object : NsdManager.ResolveListener {
            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) { main.post { resolved(current, null, next) } }
            override fun onServiceResolved(info: NsdServiceInfo) { main.post { resolved(current, info, next) } }
        }
        current = InFlight(key(next), listener)
        inFlight = current
        // resolveService has no timeout; a radio that leaves mid-resolve must not stall discovery for good.
        main.postDelayed({ if (inFlight === current) { cancelInFlight(); resolveNext() } }, RESOLVE_TIMEOUT_MS)
        runCatching { manager.resolveService(next, listener) }.onFailure { inFlight = null; resolveNext() }
    }

    private fun cancelInFlight() {
        val current = inFlight ?: return
        inFlight = null
        if (Build.VERSION.SDK_INT >= 34) runCatching { nsd?.stopServiceResolution(current.listener) }
    }

    private fun resolved(attempt: InFlight, info: NsdServiceInfo?, requested: NsdServiceInfo) {
        if (inFlight !== attempt) return
        inFlight = null
        if (info != null && listeners.isNotEmpty() && !attempt.lost) {
            val txt = runCatching { info.attributes.mapValues { (_, v) -> v?.toString(Charsets.UTF_8).orEmpty() } }.getOrDefault(emptyMap())
            WifiRadioServices.radio(requested.serviceType, info.serviceName ?: requested.serviceName, hostOf(info), info.port, txt)
                ?.let { found[attempt.key] = it; publish() }
        }
        resolveNext()
    }

    /**
     * Prefer IPv4, then a routable IPv6 address. A link-local IPv6 address needs an interface scope
     * that a saved "host:port" cannot carry, so a radio offering only that is skipped.
     */
    @Suppress("DEPRECATION")
    private fun hostOf(info: NsdServiceInfo): String? {
        val addresses: List<InetAddress> = if (Build.VERSION.SDK_INT >= 34) info.hostAddresses else listOfNotNull(info.host)
        val usable = addresses.filterNot { it.isLinkLocalAddress || it.isLoopbackAddress }
        return (usable.firstOrNull { it is Inet4Address } ?: usable.firstOrNull())?.hostAddress
    }

    private fun publish() {
        _radios.value = found.values.sortedBy { it.name.lowercase() }
    }

    private companion object {
        const val RESOLVE_TIMEOUT_MS = 10_000L
    }
}
