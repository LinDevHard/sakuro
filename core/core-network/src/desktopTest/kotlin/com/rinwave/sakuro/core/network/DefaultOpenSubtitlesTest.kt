package com.rinwave.sakuro.core.network

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.test.runTest
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DefaultOpenSubtitlesTest {

    private val root = Files.createTempDirectory("subtitles").toFile()
    private val folder = File(root, "cache")
    private val legacyKey = File(root, "opensubtitles-key")
    private val vault = InMemoryCredentialVault()
    private val settings = MapSettings()
    private val requests = mutableListOf<SubtitleHttpRequest>()
    private var respond: (SubtitleHttpRequest) -> SubtitleHttpResponse = { error("unexpected ${it.url}") }

    private fun service(vault: CredentialVault = this.vault) = DefaultOpenSubtitles(
        SubtitleKeyStore(vault, legacyKey), settings, SubtitleCache(folder), "Sakuro v1",
        http = { request ->
            requests += request
            respond(request)
        },
    )

    private fun ok(body: String) = SubtitleHttpResponse(200, body.encodeToByteArray())

    /** Answers like the service: a link for a download, the file itself behind the link. */
    private fun serveDownloads(remaining: Int = 7) {
        respond = { request ->
            when {
                request.url.endsWith("/download") -> ok("""{"link":"https://dl.example/1","remaining":$remaining}""")
                else -> ok("1\n00:00:01,000 --> 00:00:02,000\nHi")
            }
        }
    }

    @AfterTest
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun thePlainTextKeyMovesIntoTheVault() = runTest {
        legacyKey.writeText("old-key")

        val service = service().apply { load() }

        assertTrue(service.state.value!!.configured)
        assertEquals("old-key", vault.read("opensubtitles"))
        assertFalse(legacyKey.exists())
        assertTrue(service().apply { load() }.state.value!!.configured)
    }

    @Test
    fun aBrokenVaultNeitherLosesNorIgnoresTheOldKey() = runTest {
        legacyKey.writeText("old-key")
        val broken = object : CredentialVault {
            override fun read(id: String): String? = null
            override fun write(id: String, secret: String) = throw IOException("no keystore")
            override fun delete(id: String) = Unit
        }

        val service = service(broken).apply { load() }

        assertTrue(service.state.value!!.configured)
        assertEquals("old-key", legacyKey.readText())
        assertFailsWith<OpenSubtitlesException> { service.saveKey("new-key") }
        assertTrue(service.state.value!!.configured)
    }

    @Test
    fun removingTheKeyLeavesNoCopy() = runTest {
        val service = service()
        service.saveKey("key")
        service.removeKey()

        assertFalse(service.state.value!!.configured)
        assertNull(vault.read("opensubtitles"))
        assertFalse(service().apply { load() }.state.value!!.configured)
    }

    @Test
    fun searchSendsTheKeyAndACanonicalQuery() = runTest {
        val service = service().apply { saveKey("key") }
        respond = {
            ok(
                """{"data":[{"attributes":{"hearing_impaired":true,"machine_translated":false,"language":"ru",
                "files":[{"file_id":4,"file_name":"a.srt"},{"file_id":5},{"file_id":4}]}}]}""",
            )
        }

        val found = service.search("Don't Look (Up) é", "ru")

        assertEquals(
            listOf(
                OnlineSubtitle(4, "a.srt", sdh = true, machine = false),
                OnlineSubtitle(5, sdh = true, machine = false),
            ),
            found,
        )
        assertEquals(
            "https://api.opensubtitles.com/api/v1/subtitles?languages=ru&query=don't+look+(up)+%C3%A9",
            requests.single().url,
        )
        assertEquals("key", requests.single().headers["Api-Key"])
        assertFalse(requests.single().followRedirects)
    }

    @Test
    fun theDownloadHostNeverSeesTheKeyOrTheToken() = runTest {
        val service = service().apply { saveKey("key") }
        respond = { ok("""{"token":"secret-token","base_url":"vip-api.opensubtitles.com"}""") }
        service.signIn("me", "pass")
        requests.clear()
        serveDownloads()

        val file = service.download(OnlineSubtitle(1, "Show/Episode 1.srt"), "content://1")

        val (api, link) = requests
        assertEquals("https://vip-api.opensubtitles.com/api/v1/download", api.url)
        assertEquals("Bearer secret-token", api.headers["Authorization"])
        assertEquals("https://dl.example/1", link.url)
        assertEquals(setOf("User-Agent"), link.headers.keys)
        assertEquals("Episode 1.srt", file.title)
        assertEquals("file://${folder.absolutePath}/1.srt", file.uri)
        assertEquals(7, service.state.value!!.remaining)
    }

    @Test
    fun aForeignHostFromSignInIsIgnored() = runTest {
        val service = service().apply { saveKey("key") }
        respond = { ok("""{"token":"t","base_url":"opensubtitles.com.evil.example"}""") }
        service.signIn("me", "pass")
        respond = { ok("""{"data":[]}""") }

        service.search("x", "en")

        assertTrue(requests.last().url.startsWith("https://api.opensubtitles.com/"))
    }

    @Test
    fun failuresAreClassifiedAndAnExpiredSessionEnds() = runTest {
        val service = service().apply { saveKey("key") }
        respond = { ok("""{"token":"t"}""") }
        service.signIn("me", "pass")
        assertTrue(service.state.value!!.signedIn)

        suspend fun failure(status: Int): OpenSubtitlesFailure {
            respond = { SubtitleHttpResponse(status, ByteArray(0)) }
            return assertFailsWith<OpenSubtitlesException> { service.search("x", "en") }.failure
        }

        assertEquals(OpenSubtitlesFailure.FAILED, failure(500))
        assertEquals(OpenSubtitlesFailure.DENIED, failure(403))
        assertTrue(service.state.value!!.signedIn)
        assertEquals(OpenSubtitlesFailure.DENIED, failure(401))
        assertFalse(service.state.value!!.signedIn)
        assertEquals(OpenSubtitlesFailure.LIMIT, failure(406))
        assertEquals(0, service.state.value!!.remaining)
        respond = { ok("<html>") }
        assertEquals(
            OpenSubtitlesFailure.FAILED,
            assertFailsWith<OpenSubtitlesException> { service.search("x", "en") }.failure,
        )
    }

    @Test
    fun aPlainHttpLinkIsRefused() = runTest {
        val service = service().apply { saveKey("key") }
        respond = { ok("""{"link":"http://dl.example/1"}""") }

        assertFailsWith<OpenSubtitlesException> { service.download(OnlineSubtitle(1), "content://1") }

        assertEquals(1, requests.size)
    }

    @Test
    fun downloadsAreReusedListedAndDeleted() = runTest {
        val service = service().apply { saveKey("key") }
        serveDownloads()
        service.download(OnlineSubtitle(1, "One.srt"), "content://1")
        requests.clear()

        service.download(OnlineSubtitle(1, "One.srt"), "content://2")

        assertTrue(requests.isEmpty())
        assertEquals(listOf(OnlineSubtitle(1, "One.srt")), service.cached("content://1"))
        assertEquals(emptyList(), service.cached("content://3"))
        assertEquals(listOf(1L to "One.srt"), service.downloads().map { it.id to it.title })

        val revision = service.state.value!!.downloadsRevision
        service.delete(listOf(1))

        assertEquals(emptyList(), service.downloads())
        assertEquals(emptyList(), folder.list()!!.toList())
        assertTrue(service.state.value!!.downloadsRevision > revision)
    }

    @Test
    fun theSearchLanguageIsRemembered() = runTest {
        service().apply { load() }.selectLanguage("ja")

        assertEquals("ja", service().apply { load() }.state.value!!.language)
    }
}
