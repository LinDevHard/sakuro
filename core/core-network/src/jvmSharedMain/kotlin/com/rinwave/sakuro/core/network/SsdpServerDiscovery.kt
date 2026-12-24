package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.RemoteMediaException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** Finds DLNA media servers by asking for them again and again, so late ones appear and lost ones go. */
class SsdpServerDiscovery internal constructor(
    private val ssdp: SsdpClient,
    private val pauseMs: Long = PAUSE_MS,
) : ServerDiscovery {

    constructor(multicast: MulticastGuard = MulticastGuard.None) : this(SsdpClient(multicast))

    private data class Sighting(val location: HttpUrl, val server: DiscoveredServer, val round: Int)

    override fun servers(): Flow<List<DiscoveredServer>> = channelFlow {
        send(emptyList())
        val http = UpnpHttp()
        val found = ConcurrentHashMap<String, Sighting>()
        try {
            var round = 0
            while (true) {
                round++
                search(http, found, round)
                found.values.removeAll { it.round < round - MISSED_ROUNDS }
                publish(found)
                delay(pauseMs)
            }
        } finally {
            http.close()
        }
    }.distinctUntilChanged().flowOn(Dispatchers.IO)

    private suspend fun ProducerScope<List<DiscoveredServer>>.search(
        http: UpnpHttp,
        found: ConcurrentHashMap<String, Sighting>,
        round: Int,
    ) = coroutineScope {
        val asked = mutableSetOf<HttpUrl>()
        try {
            runInterruptible(Dispatchers.IO) {
                ssdp.search(listOf(SsdpClient.MEDIA_SERVER)) { reply ->
                    val known = found[reply.udn]
                    if (known?.location == reply.location) {
                        found[reply.udn] = known.copy(round = round)
                    } else if (known?.round != round && asked.size < MAX_DEVICES && asked.add(reply.location)) {
                        launch {
                            describe(http, reply)?.let { found[reply.udn] = Sighting(reply.location, it, round) }
                            publish(found)
                        }
                    }
                    true
                }
            }
        } catch (_: IOException) {
            // No network right now; the next round tries again.
        }
    }

    /** Null for a device that answers but has no files to browse. */
    private suspend fun describe(http: UpnpHttp, reply: SsdpReply): DiscoveredServer? = try {
        val directory = runInterruptible { http.describe(reply.location, reply.udn) }
        DiscoveredServer(
            name = directory.serverName,
            protocol = NetworkProtocol.DLNA,
            host = reply.location.host,
            port = reply.location.port,
            device = UpnpDevice(reply.udn, reply.location.pathAndQuery()),
        )
    } catch (_: RemoteMediaException) {
        null
    }

    private suspend fun SendChannel<List<DiscoveredServer>>.publish(found: Map<String, Sighting>) =
        send(found.values.map { it.server }.sortedWith(compareBy({ it.name.lowercase() }, { it.device?.udn })))

    private companion object {
        const val PAUSE_MS = 7_000L

        /** A single lost packet must not make a server blink. */
        const val MISSED_ROUNDS = 2

        /** Bounds what a misbehaving device can make the app fetch in one round. */
        const val MAX_DEVICES = 64
    }
}
