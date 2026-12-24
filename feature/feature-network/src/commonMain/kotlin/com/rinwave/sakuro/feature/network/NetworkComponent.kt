package com.rinwave.sakuro.feature.network

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.doOnStart
import com.arkivanov.essenty.lifecycle.doOnStop
import com.rinwave.sakuro.core.media.PlaybackHistoryStore
import com.rinwave.sakuro.core.media.PlaybackProgress
import com.rinwave.sakuro.core.model.NetworkMediaUri
import com.rinwave.sakuro.core.model.StreamHeaders
import com.rinwave.sakuro.core.model.StreamUrl
import com.rinwave.sakuro.core.network.DiscoveredServer
import com.rinwave.sakuro.core.network.NetworkEntry
import com.rinwave.sakuro.core.network.NetworkRepository
import com.rinwave.sakuro.core.network.NetworkServer
import com.rinwave.sakuro.core.network.ServerDiscovery
import com.rinwave.sakuro.core.ui.componentScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** The network section: the hub with saved and nearby servers, and the folder browser of one server. */
@OptIn(ExperimentalCoroutinesApi::class)
public class NetworkComponent internal constructor(
    componentContext: ComponentContext,
    private val repository: NetworkRepository,
    discovery: ServerDiscovery,
    history: PlaybackHistoryStore,
    private val onOutput: (NetworkOutput) -> Unit,
) : ComponentContext by componentContext {

    /** An unfinished video on a saved server. */
    internal data class Recent(val media: NetworkMediaUri, val server: NetworkServer, val progress: PlaybackProgress)

    @Serializable
    private data class SavedLocation(val serverId: String, val path: String)

    private val scope = componentScope()

    internal val servers: StateFlow<List<NetworkServer>> = repository.servers
    internal val progress: StateFlow<Map<String, PlaybackProgress>> = history.entries

    private val _browser = MutableStateFlow<FolderBrowser?>(null)

    /** The open server, or null on the hub. */
    internal val browser: StateFlow<FolderBrowser?> = _browser.asStateFlow()

    /** Whether a server is open. Its folders take the whole window, so the host hides its navigation. */
    public val isInsideServer: StateFlow<Boolean> =
        _browser.map { it != null }.stateIn(scope, SharingStarted.Eagerly, false)

    private val _editor = MutableStateFlow<ServerEditor?>(null)
    internal val editor: StateFlow<ServerEditor?> = _editor.asStateFlow()

    private val visible = MutableStateFlow(false)
    private val localNetworkGranted = MutableStateFlow(false)

    /** Multicast queries cost battery, so they run only while the hub is on screen. */
    internal val nearby: StateFlow<List<DiscoveredServer>> =
        combine(visible, localNetworkGranted, _browser) { isVisible, granted, open ->
            isVisible && granted && open == null
        }
            .distinctUntilChanged()
            .flatMapLatest { search -> if (search) discovery.servers() else flowOf(emptyList()) }
            .combine(servers) { found, saved ->
                found.filterNot { server -> saved.any { it.isSameAs(server) } }
            }
            .stateIn(scope, SharingStarted.Eagerly, emptyList())

    internal val recent: StateFlow<List<Recent>> =
        combine(history.recentUnfinishedUris, history.entries, servers) { uris, entries, saved ->
            uris.mapNotNull { uri ->
                val media = NetworkMediaUri.parse(uri) ?: return@mapNotNull null
                val server = saved.firstOrNull { it.id == media.serverId } ?: return@mapNotNull null
                entries[uri]?.let { Recent(media, server, it) }
            }.take(MAX_RECENT)
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    private var adding: Job? = null

    private val backCallback = BackCallback(isEnabled = false) { onBack() }

    init {
        backHandler.register(backCallback)
        lifecycle.doOnStart { visible.value = true }
        lifecycle.doOnStop { visible.value = false }
        stateKeeper.consume(KEY_LOCATION, SavedLocation.serializer())?.let { saved ->
            servers.value.firstOrNull { it.id == saved.serverId }?.let { browse(it, saved.path) }
        }
        stateKeeper.register(KEY_LOCATION, SavedLocation.serializer()) {
            _browser.value?.let { SavedLocation(it.server.id, it.state.value.path) }
        }
    }

    internal fun setLocalNetworkGranted(granted: Boolean) {
        localNetworkGranted.value = granted
    }

    internal fun openServer(server: NetworkServer) = browse(server, server.rootPath)

    private fun browse(server: NetworkServer, path: String) {
        _browser.value?.close()
        _browser.value = FolderBrowser(server, path, repository, scope)
        backCallback.isEnabled = true
    }

    /** Out of the search, one folder up, then out of the server, then out of the section. */
    internal fun onBack() {
        val open = _browser.value ?: return
        when {
            open.state.value.query != null -> open.search(null)
            !open.up() -> onBackToHub()
        }
    }

    internal fun onBackToHub() {
        _browser.value?.close()
        _browser.value = null
        backCallback.isEnabled = false
    }

    internal fun addServer() = edit(ServerDraft())

    /** A media server leaves nothing to fill in, so it is saved and opened right away. */
    internal fun addServer(found: DiscoveredServer) {
        if (found.protocol.isAddedByAddress) edit(ServerDraft.of(found)) else open(found)
    }

    @OptIn(ExperimentalUuidApi::class)
    private fun open(found: DiscoveredServer) {
        // A second tap while the first one is being saved must not add the server twice.
        if (adding?.isActive == true) return
        adding = scope.launch {
            val server = NetworkServer(
                id = Uuid.random().toString(),
                name = found.name,
                protocol = found.protocol,
                host = found.host,
                port = found.port,
                device = found.device,
            )
            repository.save(server, password = null)
            openServer(server)
        }
    }

    /** An empty [name] shows the address instead. */
    internal fun renameServer(server: NetworkServer, name: String) {
        // The address may have changed since the dialog was opened.
        val saved = servers.value.firstOrNull { it.id == server.id } ?: return
        scope.launch { repository.save(saved.copy(name = name.trim()), password = null) }
    }

    internal fun editServer(server: NetworkServer) = edit(ServerDraft.of(server))

    private fun edit(draft: ServerDraft) {
        _editor.value = ServerEditor(draft, repository, scope) { saved ->
            _editor.value = null
            openServer(saved)
        }
    }

    internal fun closeEditor() {
        _editor.value?.cancel()
        _editor.value = null
    }

    internal fun removeServer(server: NetworkServer) {
        scope.launch { repository.remove(server.id) }
    }

    internal fun play(server: NetworkServer, video: NetworkEntry) =
        play(NetworkMediaUri(server.id, video.path))

    internal fun play(media: NetworkMediaUri) =
        onOutput(NetworkOutput.OpenVideo(media.toString(), media.fileName))

    internal fun playLink(url: StreamUrl, headers: Map<String, String>) =
        onOutput(NetworkOutput.OpenVideo(url.value, url.title, StreamHeaders.sanitize(headers)))

    /** One machine may run several media servers, and each may change its address. */
    private fun NetworkServer.isSameAs(found: DiscoveredServer): Boolean =
        protocol == found.protocol &&
            if (protocol.isAddedByAddress) host == found.host else device?.udn == found.device?.udn

    private companion object {
        const val KEY_LOCATION = "network_location"
        const val MAX_RECENT = 10
    }
}
