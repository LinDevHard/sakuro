package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.NetworkMediaUri
import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.network.FakeMediaServer.Companion.folder
import com.rinwave.sakuro.core.network.FakeMediaServer.Companion.original
import com.rinwave.sakuro.core.network.FakeMediaServer.Companion.video
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DlnaClientTest {

    private val network = FakeNetwork()
    private val open = mutableListOf<AutoCloseable>(network)
    private val moved = mutableListOf<NetworkServer>()

    @AfterTest
    fun stop() = open.forEach { it.close() }

    private fun mediaServer(vararg top: String) = FakeMediaServer().also {
        open += it
        it.children["0"] = top.toList()
    }

    private fun client(server: NetworkServer) =
        DlnaClient(server, network.client()) { moved += it }.also { open += AutoCloseable { it.close() } }

    private fun names(vararg items: String): List<String> = client(mediaServer(*items).saved).list("/").map { it.name }

    @Test
    fun listsFoldersAndVideosAsFiles() {
        val media = mediaServer(folder("64", "Movies"), video("1", "Клип", "<dc:date>2026-12-01</dc:date>"))
        media.children["64"] = listOf(video("65", "Blade Runner"))
        val client = client(media.saved)
        assertEquals(
            listOf(
                NetworkEntry("Movies", "/Movies", true),
                NetworkEntry("Клип.mkv", "/Клип.mkv", false, 123, 1796083200000, 3_723_000),
            ),
            client.list("/"),
        )
        assertEquals("/Movies/Blade Runner.mkv", client.list("/Movies").single().path)
        assertTrue(client.list("/Movies").single().isVideo)
    }

    @Test
    fun opensAVideoFromHistoryWithoutListingFirst() {
        val media = mediaServer(folder("64", "Movies"))
        media.children["64"] = listOf(video("65", "Blade Runner"))
        val client = client(media.saved)
        assertContentEquals(CONTENT, client.open("/Movies/Blade Runner.mkv", 0).readAllAndClose())
        val middle = client.open("/Movies/Blade Runner.mkv", 200_001)
        assertEquals(CONTENT.size.toLong(), middle.totalBytes)
        assertContentEquals(CONTENT.copyOfRange(200_001, CONTENT.size), middle.readAllAndClose())
        // No range for the start, since converted streams refuse any; folders are looked up only once.
        assertEquals(listOf(null, "bytes=200001-"), media.ranges.toList())
        assertEquals(listOf("0", "64"), media.browsed.toList())
    }

    @Test
    fun turnsTitlesIntoUniqueFileNames() {
        assertEquals(
            listOf(
                "Extras", "Fate-Zero.mkv", "Extras (2)", "Pilot.mkv", "Pilot (2).mkv", "Mr. Robot.mkv",
                "a.MP4", "9.mkv",
            ),
            names(
                folder("1", "Extras"), video("2", "Fate/Zero"), folder("3", "Extras"), video("4", "Pilot"),
                video("5", "Pilot"), video("6", "Mr. Robot"), video("7", "a.MP4"), video("9", ""),
            ),
        )
    }

    @Test
    fun takesTheExtensionFromTheResource() {
        assertEquals(
            listOf("url.webm", "type.ts", "unknown.mp4"),
            names(
                video("1", "url", resources = original("/media/1.webm?x=a.b", "video/mp4")),
                video("2", "type", resources = original("/media/2", "video/vnd.dlna.mpeg-tts")),
                video("3", "unknown", resources = original("/media/3", "video/x-new")),
            ),
        )
    }

    @Test
    fun leavesOutWhatIsNotAVideo() {
        assertEquals(
            emptyList(),
            names(
                video("1", "Song", resources = original("/media/1.mp3", "audio/mpeg")),
                video("2", "Photo", resources = original("/media/2.jpg", "image/jpeg")),
                video("3", "Broken", resources = ""),
                video("4", "Other", resources = """<res protocolInfo="rtsp-rtp-udp:*:video/mp4:*">rtsp://a/b</res>"""),
            ),
        )
    }

    @Test
    fun prefersTheOriginalToConvertedVersions() {
        val media = mediaServer(
            video(
                "1", "Film",
                resources = original("/media/small.mp4", "video/mp4", "DLNA.ORG_OP=01;DLNA.ORG_CI=1") +
                    original("/media/live.mkv", flags = "DLNA.ORG_OP=00;DLNA.ORG_CI=0") +
                    original(flags = "DLNA.ORG_OP=01;DLNA.ORG_CI=0"),
            ),
        )
        assertContentEquals(CONTENT, client(media.saved).open("/Film.mkv", 0).readAllAndClose())
    }

    @Test
    fun offersSubtitlesAsFilesBesideTheVideo() {
        val url = "http://127.0.0.1/captions/1"
        val entries = client(
            mediaServer(
                video(
                    "1", "Film",
                    // The sec prefix is not declared, as on some servers.
                    """<sec:CaptionInfoEx sec:type="srt">$url.srt</sec:CaptionInfoEx>""",
                    original() + original("$url.srt", "text/srt") + original("$url.ass", "text/x-ssa") +
                        original("$url.smi", "smi/caption"),
                ),
                video("2", "Film 2"),
            ).saved,
        ).list("/")
        assertEquals(listOf("Film.srt", "Film.2.ssa"), entries.sidecarSubtitles("Film.mkv", "").map { it.name })
        assertEquals(emptyList(), entries.sidecarSubtitles("Film 2.mkv", ""))
    }

    @Test
    fun readsLongFoldersPageByPage() {
        val items = (1..120).map { video("$it", "Episode $it") }
        val media = mediaServer()
        media.children["0"] = items
        assertEquals(120, client(media.saved).list("/").size)
        assertEquals(3, media.browsed.size)
        media.reportTotal = false
        assertEquals(120, client(media.saved).list("/").size)
        // A server that always answers with its first page must not keep the client busy forever.
        media.ignoreStart = true
        assertEquals(50, client(media.saved).list("/").size)
    }

    @Test
    fun followsTheServerToItsNewAddress() {
        val media = mediaServer(video("1", "Film"))
        network.replies = listOf(media.ssdpReply("uuid:other"), media.ssdpReply())
        val old = media.saved.copy(host = "127.0.0.1", port = 1, name = "Home")
        assertContentEquals(CONTENT, client(old).open("/Film.mkv", 0).readAllAndClose())
        assertEquals(media.saved.copy(name = "Home"), moved.single())
        assertTrue(network.queries.any { "ST: ${media.udn}\r\n" in it })
        assertEquals(0, network.locksHeld)
    }

    @Test
    fun reconnectsWhenTheServerRestartsElsewhere() {
        val first = mediaServer(video("1", "Film"))
        val client = client(first.saved)
        client.list("/")
        first.close()
        val second = mediaServer(video("77", "Film"))
        network.replies = listOf(second.ssdpReply())
        assertContentEquals(CONTENT, client.open("/Film.mkv", 0).readAllAndClose())
        assertEquals(second.port, moved.single().port)
    }

    @Test
    fun looksUpObjectsAgainAfterARescan() {
        val media = mediaServer(folder("64", "Movies"))
        media.children["64"] = listOf(video("65", "Film"))
        val client = client(media.saved)
        client.list("/")
        media.children.remove("64")
        media.children["0"] = listOf(folder("99", "Movies"))
        media.children["99"] = listOf(video("100", "Film"))
        assertEquals(listOf("Film.mkv"), client.list("/Movies").map { it.name })
        assertTrue(moved.isEmpty())
    }

    @Test
    fun neverTakesAnotherServerForThisOne() {
        val stranger = mediaServer(video("1", "Film"))
        network.replies = listOf(stranger.ssdpReply())
        val mine = stranger.saved.copy(device = UpnpDevice("uuid:mine", "/desc.xml"))
        assertFailure(RemoteFailure.UNREACHABLE) { client(mine).list("/") }
        assertTrue(moved.isEmpty())
    }

    @Test
    fun explainsFailures() {
        val media = mediaServer(video("1", "Film", resources = original("/media/gone.mkv")))
        val client = client(media.saved)
        assertFailure(RemoteFailure.NOT_FOUND) { client.list("/Missing") }
        assertFailure(RemoteFailure.NOT_FOUND) { client.open("/Missing.mkv", 0) }
        assertFailure(RemoteFailure.NOT_FOUND) { client.open("/Film.mkv", 0) }
        media.children["0"] = listOf("<item><unclosed></item>")
        assertFailure(RemoteFailure.PROTOCOL) { client.list("/") }
    }

    @Test
    fun sendsCommandsOnlyToTheServerItself() {
        val media = mediaServer(video("1", "Film"))
        media.controlUrl = "http://192.0.2.1/control"
        assertFailure(RemoteFailure.UNREACHABLE) { client(media.saved).list("/") }
        assertTrue(media.browsed.isEmpty())
    }

    @Test
    fun survivesHostileXml() {
        val entity = """<?xml version="1.0"?><!DOCTYPE x [<!ENTITY e SYSTEM "file:///etc/hosts">]>"""
        val answer = "$entity<Envelope><Result>&e;</Result><NumberReturned>0</NumberReturned></Envelope>"
        assertEquals(emptyList(), BrowseMessages.parse(answer.encodeToByteArray()).objects)

        val levels = (1..9).joinToString("") { level -> "<!ENTITY e$level \"${"&e${level - 1};".repeat(10)}\">" }
        val bomb = "<!DOCTYPE x [<!ENTITY e0 \"${"a".repeat(100)}\">$levels]><Envelope><Result>&e9;</Result></Envelope>"
        assertFailure(RemoteFailure.PROTOCOL) { BrowseMessages.parse(bomb.encodeToByteArray()) }
    }

    @Test
    fun toleratesUnescapedAmpersandsInTitles() {
        assertEquals(listOf("Tom & Jerry.mkv", "A & B.mkv"), names(video("1", "Tom & Jerry"), video("2", "A &amp; B")))
    }

    @Test
    fun readsDurationsAndDates() {
        assertEquals(3_723_000, parseDuration("1:02:03.500"))
        listOf("", "12", "a:b:c", "-1:00:00", "NOT_IMPLEMENTED").forEach { assertEquals(0, parseDuration(it), it) }
        assertEquals(1796083200000, parseDate("2026-12-01T00:00:00"))
        assertEquals(1796083200000, parseDate("2026-12-01T03:00:00+03:00"))
        assertEquals(0, parseDate("last summer"))
    }

    @Test
    fun aMovedServerKeepsItsNameAndProgress() = runBlocking {
        val media = mediaServer(video("1", "Film"))
        network.replies = listOf(media.ssdpReply())
        val store = NetworkServerStore(MapSettings())
        val repository = DefaultNetworkRepository(
            store, InMemoryCredentialVault(), DefaultProtocolClientFactory(network.client()),
        )
        repository.save(media.saved.copy(name = "Home", port = 1), null)
        val uri = NetworkMediaUri("id", "/Film.mkv").toString()
        assertContentEquals(CONTENT, repository.open(uri, 0).readAllAndClose())
        assertEquals(media.saved.copy(name = "Home"), store.servers.value.single())
        repository.remove("id")
        assertEquals(emptyList(), store.servers.value)
    }
}
