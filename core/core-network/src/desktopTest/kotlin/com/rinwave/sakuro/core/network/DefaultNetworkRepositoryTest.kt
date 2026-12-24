package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.NetworkMediaUri
import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.model.RemoteMediaException
import com.rinwave.sakuro.core.model.RemoteMediaStream
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DefaultNetworkRepositoryTest {

    private class FakeClient(val server: NetworkServer, val password: String) : ProtocolClient {
        var closed = false
        override fun list(path: String) = listOf(NetworkEntry("a.mkv", "$path/a.mkv", false))
        override fun open(path: String, position: Long): RemoteMediaStream = error(path)
        override fun close() {
            closed = true
        }
    }

    private val created = mutableListOf<FakeClient>()
    private val vault = InMemoryCredentialVault()
    private val settings = MapSettings()
    private val repository = DefaultNetworkRepository(
        NetworkServerStore(settings),
        vault,
        { server, password, _ -> FakeClient(server, password).also { created += it } },
    )
    private val nas = NetworkServer("1", "NAS", NetworkProtocol.SMB, "nas", username = "me")

    @Test
    fun reusesOneClientUntilTheServerChanges() = runBlocking {
        repository.save(nas, "one")
        repeat(3) { repository.list("1", "/") }
        assertEquals(1, created.size)

        repository.save(nas.copy(host = "nas2"), password = null)
        assertEquals(true, created[0].closed)
        repository.list("1", "/")
        assertEquals("nas2" to "one", created[1].server.host to created[1].password)
    }

    @Test
    fun aCancelledListingIsNotAFailure() = runBlocking {
        val blocked = CompletableDeferred<Unit>()
        val slow = DefaultNetworkRepository(
            NetworkServerStore(MapSettings()), vault,
            { _, _, _ ->
                object : ProtocolClient {
                    override fun list(path: String): List<NetworkEntry> = remoteCall {
                        blocked.complete(Unit)
                        Thread.sleep(10_000)
                        emptyList()
                    }
                    override fun open(path: String, position: Long): RemoteMediaStream = error(path)
                    override fun close() = Unit
                }
            },
        )
        slow.save(nas, null)
        var failure: Throwable? = null
        val job = launch(Dispatchers.Default) {
            try {
                slow.list("1", "/")
            } catch (error: RemoteMediaException) {
                failure = error
            }
        }
        blocked.await()
        job.cancelAndJoin()
        assertNull(failure)
    }

    @Test
    fun checksADraftWithoutSavingIt() = runBlocking {
        repository.check(nas, "typed")
        assertEquals("typed", created.single().password)
        assertEquals(true, created.single().closed)
        assertEquals(emptyList(), repository.servers.value)
        assertNull(vault.read("1"))
    }

    @Test
    fun forgetsThePasswordWithTheServer() = runBlocking {
        repository.save(nas, "one")
        assertEquals(false, settings.keys.any { "one" in settings.getString(it, "") })
        repository.remove("1")
        assertNull(vault.read("1"))
        assertFailure(RemoteFailure.NOT_FOUND) { repository.open(NetworkMediaUri("1", "/a.mkv").toString(), 0) }
        Unit
    }
}
