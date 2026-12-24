package com.rinwave.sakuro.feature.network

import com.rinwave.sakuro.core.model.RemoteCertificate
import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.model.RemoteMediaException
import com.rinwave.sakuro.core.network.DiscoveredServer
import com.rinwave.sakuro.core.network.NetworkProtocol
import com.rinwave.sakuro.core.network.NetworkRepository
import com.rinwave.sakuro.core.network.NetworkServer
import com.rinwave.sakuro.core.network.ServerAddress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** The server form as typed. */
internal data class ServerDraft(
    /** Null for a new server. */
    val id: String? = null,
    val protocol: NetworkProtocol = NetworkProtocol.SMB,
    val address: String = "",
    val port: String = "",
    val path: String = "",
    val name: String = "",
    val username: String = "",
    /** Null keeps the saved password. */
    val password: String? = null,
    val secure: Boolean = false,
    val trustedCertificate: String? = null,
) {
    /** The password would cross the network readable: WebDAV and FTP protect it only with TLS. */
    val sendsPasswordInTheClear: Boolean get() = protocol.supportsTls && !secure && username.isNotBlank()

    /**
     * Spreads a full link (`https://host:8443/dav`, `\\nas\Movies`) over the fields it mentions.
     * Null when the address is not usable.
     */
    fun withParsedAddress(): ServerDraft? {
        val parsed = ServerAddress.parse(address) ?: return null
        return copy(
            address = parsed.host,
            protocol = parsed.protocol ?: protocol,
            port = parsed.port?.toString() ?: port,
            path = parsed.path?.trim('/') ?: path,
            username = parsed.username ?: username,
            secure = parsed.secure ?: secure,
        )
    }

    companion object {
        fun of(server: NetworkServer) = ServerDraft(
            id = server.id,
            protocol = server.protocol,
            address = server.host,
            port = server.port?.toString().orEmpty(),
            path = server.rootPath.trim('/'),
            name = server.name,
            username = server.username,
            secure = server.secure,
            trustedCertificate = server.trustedCertificate,
        )

        fun of(found: DiscoveredServer) = ServerDraft(
            protocol = found.protocol,
            address = found.host,
            port = found.port.takeIf { it != found.protocol.defaultPort(found.secure) }?.toString().orEmpty(),
            name = found.name,
            secure = found.secure,
        )
    }
}

/** Fills in one server and saves it once it answers. */
internal class ServerEditor(
    draft: ServerDraft,
    private val repository: NetworkRepository,
    private val scope: CoroutineScope,
    private val onSaved: (NetworkServer) -> Unit,
) {
    data class State(
        val draft: ServerDraft,
        val isChecking: Boolean = false,
        val badAddress: Boolean = false,
        val badPort: Boolean = false,
        val failure: RemoteFailure? = null,
        /** The certificate the server showed that nobody vouches for: the user may trust it. */
        val certificate: RemoteCertificate? = null,
    ) {
        /** Worth keeping although it does not answer now: a NAS that sleeps, a VPN that is off. */
        val canSaveAnyway: Boolean get() = failure == RemoteFailure.UNREACHABLE || failure == RemoteFailure.TIMEOUT
    }

    val isNew = draft.id == null

    @OptIn(ExperimentalUuidApi::class)
    private val id = draft.id ?: Uuid.random().toString()
    private var checking: Job? = null

    private val _state = MutableStateFlow(State(draft))
    val state: StateFlow<State> = _state.asStateFlow()

    fun edit(change: (ServerDraft) -> ServerDraft) {
        _state.update { current ->
            val next = change(current.draft)
            val sameServer = next.address == current.draft.address && next.port == current.draft.port &&
                next.protocol == current.draft.protocol
            // Trust belongs to the server it was given to, not to whatever is typed next.
            State(if (sameServer) next else next.copy(trustedCertificate = null))
        }
    }

    /** A pasted link fills the other fields at once; typing is left alone until the form is sent. */
    fun setAddress(text: String) = edit { draft ->
        val changed = draft.copy(address = text)
        val pasted = text.length - draft.address.length > 1 && ("://" in text || text.startsWith("\\\\"))
        if (pasted) changed.withParsedAddress() ?: changed else changed
    }

    fun submit() {
        val server = validate() ?: return
        val password = _state.value.draft.password
        checking?.cancel()
        _state.update { it.copy(isChecking = true, failure = null, certificate = null) }
        checking = scope.launch {
            try {
                repository.check(server, password)
                repository.save(server, password)
                onSaved(server)
            } catch (error: RemoteMediaException) {
                _state.update {
                    it.copy(isChecking = false, failure = error.failure, certificate = error.certificate)
                }
            }
        }
    }

    fun trustAndSubmit() {
        val certificate = _state.value.certificate ?: return
        _state.update { it.copy(draft = it.draft.copy(trustedCertificate = certificate.sha256)) }
        submit()
    }

    fun saveAnyway() {
        val server = validate() ?: return
        val password = _state.value.draft.password
        checking = scope.launch {
            repository.save(server, password)
            onSaved(server)
        }
    }

    fun cancel() {
        checking?.cancel()
    }

    private fun validate(): NetworkServer? {
        val typed = _state.value.draft
        val draft = typed.withParsedAddress()
        val port = draft?.port?.trim().orEmpty()
        val portNumber = port.toIntOrNull()?.takeIf { it in 1..MAX_PORT }
        val badPort = port.isNotEmpty() && portNumber == null
        if (draft == null || badPort) {
            _state.update { it.copy(badAddress = draft == null, badPort = badPort) }
            return null
        }
        _state.update { it.copy(draft = draft, badAddress = false, badPort = false) }
        return NetworkServer(
            id = id,
            name = draft.name.trim(),
            protocol = draft.protocol,
            host = draft.address,
            port = portNumber,
            rootPath = "/" + draft.path.trim().replace('\\', '/').trim('/'),
            username = draft.username.trim(),
            secure = draft.secure && draft.protocol.supportsTls,
            trustedCertificate = draft.trustedCertificate,
        )
    }

    private companion object {
        const val MAX_PORT = 65535
    }
}
