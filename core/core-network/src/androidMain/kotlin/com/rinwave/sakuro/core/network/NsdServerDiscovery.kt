package com.rinwave.sakuro.core.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import kotlin.coroutines.resume

/** mDNS/DNS-SD: NAS boxes, routers, macOS and Samba with Avahi announce themselves; Windows does not. */
class NsdServerDiscovery(context: Context) : ServerDiscovery {

    private val manager = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager

    private enum class ServiceType(val type: String, val protocol: NetworkProtocol, val secure: Boolean = false) {
        SMB("_smb._tcp", NetworkProtocol.SMB),
        WEBDAV("_webdav._tcp", NetworkProtocol.WEBDAV),
        WEBDAVS("_webdavs._tcp", NetworkProtocol.WEBDAV, secure = true),
        FTP("_ftp._tcp", NetworkProtocol.FTP),
    }

    private sealed interface Event {
        data class Found(val service: ServiceType, val info: NsdServiceInfo) : Event
        data class Lost(val service: ServiceType, val name: String) : Event
    }

    override fun servers(): Flow<List<DiscoveredServer>> = callbackFlow {
        send(emptyList())
        val nsd = manager
        if (nsd == null) {
            awaitClose()
            return@callbackFlow
        }
        // Before Android 14 only one resolve may run at a time, so events are handled in order.
        val events = Channel<Event>(Channel.UNLIMITED)
        val listeners = ServiceType.entries.mapNotNull { service ->
            val listener = listener(service, events)
            runCatching { nsd.discoverServices(service.type, NsdManager.PROTOCOL_DNS_SD, listener) }
                .map { listener }.getOrNull()
        }
        launch {
            val found = linkedMapOf<Pair<ServiceType, String>, DiscoveredServer>()
            for (event in events) {
                when (event) {
                    is Event.Lost -> found.remove(event.service to event.name)
                    is Event.Found -> withTimeoutOrNull(RESOLVE_TIMEOUT_MS) { nsd.resolve(event) }
                        ?.let { found[event.service to event.info.serviceName] = it }
                }
                send(found.values.distinct())
            }
        }
        awaitClose { listeners.forEach { runCatching { nsd.stopServiceDiscovery(it) } } }
    }

    private fun listener(service: ServiceType, events: Channel<Event>) = object : NsdManager.DiscoveryListener {
        override fun onServiceFound(info: NsdServiceInfo) {
            events.trySend(Event.Found(service, info))
        }

        override fun onServiceLost(info: NsdServiceInfo) {
            events.trySend(Event.Lost(service, info.serviceName))
        }

        override fun onDiscoveryStarted(serviceType: String) = Unit
        override fun onDiscoveryStopped(serviceType: String) = Unit
        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
    }

    @Suppress("DEPRECATION") // the replacement needs Android 14; this one works everywhere
    private suspend fun NsdManager.resolve(event: Event.Found): DiscoveredServer? =
        suspendCancellableCoroutine { continuation ->
            resolveService(
                event.info,
                object : NsdManager.ResolveListener {
                    override fun onServiceResolved(info: NsdServiceInfo) {
                        val address = info.host
                        // Link-local IPv6 needs an interface scope that a saved address cannot keep.
                        val usable = address is Inet4Address || address?.isLinkLocalAddress == false
                        val server = address?.hostAddress?.takeIf { usable }?.let {
                            DiscoveredServer(
                                name = info.serviceName,
                                protocol = event.service.protocol,
                                host = it,
                                port = info.port,
                                secure = event.service.secure,
                            )
                        }
                        if (continuation.isActive) continuation.resume(server)
                    }

                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                        if (continuation.isActive) continuation.resume(null)
                    }
                },
            )
        }

    private companion object {
        const val RESOLVE_TIMEOUT_MS = 5_000L
    }
}
