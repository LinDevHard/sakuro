package com.rinwave.sakuro.feature.network

import com.rinwave.sakuro.core.model.RemoteCertificate
import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.model.RemoteMediaException
import com.rinwave.sakuro.core.network.NetworkProtocol
import com.rinwave.sakuro.core.network.NetworkServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ServerEditorTest {

    private val repository = FakeRepository()
    private var opened: NetworkServer? = null

    private fun CoroutineScope.editor(draft: ServerDraft = ServerDraft()) =
        ServerEditor(draft, repository, this) { opened = it }

    @Test
    fun aPastedLinkFillsTheForm() = runTest(UnconfinedTestDispatcher()) {
        val editor = backgroundScope.editor()
        editor.setAddress("https://me@cloud.example.com:8443/remote.php/dav")
        val draft = editor.state.value.draft
        assertEquals("cloud.example.com", draft.address)
        assertEquals(NetworkProtocol.WEBDAV, draft.protocol)
        assertEquals("8443", draft.port)
        assertEquals("me", draft.username)
        assertTrue(draft.secure)

        editor.submit()
        assertEquals("/remote.php/dav", opened?.rootPath)
        assertEquals(8443, opened?.port)
    }

    @Test
    fun typingALinkIsNotInterrupted() = runTest(UnconfinedTestDispatcher()) {
        val editor = backgroundScope.editor()
        "ftp://nas".indices.forEach { editor.setAddress("ftp://nas".take(it + 1)) }
        assertEquals("ftp://nas", editor.state.value.draft.address)
        editor.submit()
        assertEquals("nas", opened?.host)
        assertEquals(NetworkProtocol.FTP, opened?.protocol)
    }

    @Test
    fun refusesUnusableInput() = runTest(UnconfinedTestDispatcher()) {
        val editor = backgroundScope.editor(ServerDraft(address = "my nas"))
        editor.submit()
        assertTrue(editor.state.value.badAddress)
        editor.edit { it.copy(address = "nas", port = "70000") }
        editor.submit()
        assertTrue(editor.state.value.badPort)
        assertNull(opened)
    }

    @Test
    fun savesOnlyWhatAnsweredUnlessToldOtherwise() = runTest(UnconfinedTestDispatcher()) {
        repository.checkError = { RemoteMediaException(RemoteFailure.UNREACHABLE) }
        val editor = backgroundScope.editor(ServerDraft(address = "nas", password = "secret"))
        editor.submit()
        assertTrue(editor.state.value.canSaveAnyway)
        assertTrue(repository.saved.isEmpty())
        editor.saveAnyway()
        assertEquals("secret", repository.saved.single().second)
    }

    @Test
    fun trustsACertificateOnlyForTheServerThatShowedIt() = runTest(UnconfinedTestDispatcher()) {
        repository.checkError = { server ->
            RemoteMediaException(RemoteFailure.CERTIFICATE, certificate = RemoteCertificate("ab", "CN=nas"))
                .takeIf { server.trustedCertificate != "ab" }
        }
        val draft = ServerDraft(protocol = NetworkProtocol.WEBDAV, address = "nas", secure = true)
        val editor = backgroundScope.editor(draft)
        editor.submit()
        assertEquals("ab", editor.state.value.certificate?.sha256)
        editor.trustAndSubmit()
        assertEquals("ab", opened?.trustedCertificate)

        val again = backgroundScope.editor(ServerDraft.of(checkNotNull(opened)))
        again.edit { it.copy(name = "Home") }
        assertEquals("ab", again.state.value.draft.trustedCertificate)
        again.edit { it.copy(address = "other") }
        assertNull(again.state.value.draft.trustedCertificate)
    }

    @Test
    fun keepsTheSavedPasswordWhenItIsNotRetyped() = runTest(UnconfinedTestDispatcher()) {
        val server = NetworkServer("1", "NAS", NetworkProtocol.SMB, "nas", username = "me")
        val editor = backgroundScope.editor(ServerDraft.of(server))
        editor.edit { it.copy(name = "Home") }
        editor.submit()
        assertEquals(server.copy(name = "Home") to null, repository.saved.single())
    }
}
