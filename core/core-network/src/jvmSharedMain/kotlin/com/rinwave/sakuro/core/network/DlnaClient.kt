package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.model.RemoteMediaException
import com.rinwave.sakuro.core.model.RemoteMediaStream
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * A UPnP media server seen as a file system. Servers know objects by opaque IDs; paths are made of
 * titles and resolved folder by folder, because IDs may change whenever the server rescans.
 */
internal class DlnaClient(
    private val server: NetworkServer,
    private val ssdp: SsdpClient,
    private val onMoved: (NetworkServer) -> Unit,
) : ProtocolClient {

    private val device = server.device ?: throw RemoteMediaException(RemoteFailure.NOT_FOUND)
    private val http = UpnpHttp()

    private val lock = Any()

    @Volatile
    private var directory: ContentDirectory? = null

    @Volatile
    private var location: HttpUrl? = server.descriptionUrl()

    /** Listed folders by path. */
    private val folders = ConcurrentHashMap<String, List<UpnpFile>>()

    override fun list(path: String): List<NetworkEntry> = withFreshAddresses {
        val folder = path.trimEnd('/')
        browse(folder).map { it.toEntry(folder) }
    }

    override fun open(path: String, position: Long): RemoteMediaStream = withFreshAddresses {
        val url = find(path).url ?: throw RemoteMediaException(RemoteFailure.NOT_FOUND)
        val target = directory().controlUrl.resolve(url) ?: throw RemoteMediaException(RemoteFailure.PROTOCOL)
        http.open(target, position)
    }

    override fun close() = http.close()

    /** Remembered addresses and object IDs go stale when the server restarts or rescans: then look again, once. */
    private fun <T> withFreshAddresses(block: () -> T): T {
        val remembered = directory != null
        return try {
            block()
        } catch (error: RemoteMediaException) {
            if (!remembered || error.failure !in STALE) throw error
            directory = null
            folders.clear()
            block()
        }
    }

    private fun find(path: String): UpnpFile {
        val folder = path.substringBeforeLast('/')
        val name = path.substringAfterLast('/')
        val files = folders[folder] ?: browse(folder)
        return files.firstOrNull { it.name == name } ?: throw RemoteMediaException(RemoteFailure.NOT_FOUND)
    }

    /** [folder] has no trailing slash, so the top is empty. */
    private fun browse(folder: String): List<UpnpFile> {
        val id = if (folder.isEmpty()) ROOT_ID else find(folder).containerId
        val files = children(id ?: throw RemoteMediaException(RemoteFailure.NOT_FOUND)).toFiles()
        folders[folder] = files
        return files
    }

    private fun children(id: String): List<UpnpObject> {
        val found = LinkedHashMap<String, UpnpObject>()
        var start = 0
        while (found.size < MAX_CHILDREN) {
            val page = http.browse(directory(), id, start, PAGE_SIZE)
            val before = found.size
            page.objects.forEach { found.putIfAbsent(it.id, it) }
            start += maxOf(page.returned, page.objects.size)
            // A total of 0 means "unknown"; a server that ignores the start repeats its first page.
            if (found.size == before || page.total in 1..start) break
        }
        return found.values.toList()
    }

    private fun directory(): ContentDirectory = directory ?: synchronized(lock) {
        directory ?: connect().also { directory = it }
    }

    private fun connect(): ContentDirectory {
        val failure = try {
            location?.let { return http.describe(it, device.udn) }
        } catch (error: RemoteMediaException) {
            if (error.failure == RemoteFailure.UNKNOWN) throw error
            error
        }
        return rediscover() ?: throw RemoteMediaException(
            // Whatever answers at the old address now is not this server.
            if (failure?.failure == RemoteFailure.TIMEOUT) RemoteFailure.TIMEOUT else RemoteFailure.UNREACHABLE,
            failure,
        )
    }

    private fun rediscover(): ContentDirectory? {
        var found: ContentDirectory? = null
        val tried = mutableSetOf<HttpUrl>()
        remoteCall {
            // Not every server answers a search for its own ID.
            ssdp.search(listOf(device.udn, SsdpClient.MEDIA_SERVER)) { reply ->
                if (reply.udn == device.udn && tried.add(reply.location)) {
                    found = describeOrNull(reply.location)
                    if (found != null) {
                        location = reply.location
                        onMoved(server.at(reply.location))
                    }
                }
                found == null
            }
        }
        return found
    }

    private fun describeOrNull(location: HttpUrl): ContentDirectory? = try {
        http.describe(location, device.udn)
    } catch (_: RemoteMediaException) {
        null
    }

    private fun NetworkServer.at(location: HttpUrl) = copy(
        host = location.host,
        port = location.port,
        device = device?.copy(descriptionPath = location.pathAndQuery()),
    )

    private companion object {
        const val ROOT_ID = "0"
        const val PAGE_SIZE = 200
        const val MAX_CHILDREN = 20_000
        val STALE = setOf(
            RemoteFailure.UNREACHABLE, RemoteFailure.TIMEOUT, RemoteFailure.NOT_FOUND, RemoteFailure.PROTOCOL,
        )
    }
}

private fun NetworkServer.descriptionUrl(): HttpUrl? =
    device?.let { "http://$host:$effectivePort${it.descriptionPath}".toHttpUrlOrNull() }

internal fun HttpUrl.pathAndQuery(): String = encodedPath + encodedQuery?.let { "?$it" }.orEmpty()
