package com.rinwave.sakuro.feature.network

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.EllipsisVertical
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Network
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Wifi
import com.rinwave.sakuro.core.designsystem.SakuroAction
import com.rinwave.sakuro.core.designsystem.SakuroAlertDialog
import com.rinwave.sakuro.core.designsystem.SakuroBadge
import com.rinwave.sakuro.core.designsystem.SakuroBarAction
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroEmptyState
import com.rinwave.sakuro.core.designsystem.SakuroGlyph
import com.rinwave.sakuro.core.designsystem.SakuroListTile
import com.rinwave.sakuro.core.designsystem.SakuroMotion
import com.rinwave.sakuro.core.designsystem.SakuroNotice
import com.rinwave.sakuro.core.designsystem.SakuroSectionHeader
import com.rinwave.sakuro.core.designsystem.SakuroSectionScaffold
import com.rinwave.sakuro.core.designsystem.SakuroSize
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.SakuroTextField
import com.rinwave.sakuro.core.media.PlaybackProgress
import com.rinwave.sakuro.core.model.StreamUrl
import com.rinwave.sakuro.core.model.VideoFileName
import com.rinwave.sakuro.core.network.DiscoveredServer
import com.rinwave.sakuro.core.network.NetworkProtocol
import com.rinwave.sakuro.core.network.NetworkServer
import com.rinwave.sakuro.core.ui.LocalNetworkAccess
import com.rinwave.sakuro.core.ui.before
import com.rinwave.sakuro.feature.network.resources.Res
import com.rinwave.sakuro.feature.network.resources.network_add
import com.rinwave.sakuro.feature.network.resources.network_cancel
import com.rinwave.sakuro.feature.network.resources.network_continue
import com.rinwave.sakuro.feature.network.resources.network_edit
import com.rinwave.sakuro.feature.network.resources.network_empty_message
import com.rinwave.sakuro.feature.network.resources.network_empty_title
import com.rinwave.sakuro.feature.network.resources.network_field_name
import com.rinwave.sakuro.feature.network.resources.network_link
import com.rinwave.sakuro.feature.network.resources.network_link_hint
import com.rinwave.sakuro.feature.network.resources.network_local_allow
import com.rinwave.sakuro.feature.network.resources.network_local_hint
import com.rinwave.sakuro.feature.network.resources.network_local_title
import com.rinwave.sakuro.feature.network.resources.network_minutes_left
import com.rinwave.sakuro.feature.network.resources.network_more
import com.rinwave.sakuro.feature.network.resources.network_nearby
import com.rinwave.sakuro.feature.network.resources.network_nearby_hint
import com.rinwave.sakuro.feature.network.resources.network_remove
import com.rinwave.sakuro.feature.network.resources.network_remove_message
import com.rinwave.sakuro.feature.network.resources.network_remove_title
import com.rinwave.sakuro.feature.network.resources.network_rename
import com.rinwave.sakuro.feature.network.resources.network_rename_title
import com.rinwave.sakuro.feature.network.resources.network_save
import com.rinwave.sakuro.feature.network.resources.network_searching
import com.rinwave.sakuro.feature.network.resources.network_servers
import org.jetbrains.compose.resources.stringResource

/** The section's start: what was being watched, saved servers, servers around and direct links. */
@Composable
internal fun NetworkHub(component: NetworkComponent, localNetwork: LocalNetworkAccess, bottomInset: Dp) {
    var linkOpen by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<NetworkServer?>(null) }
    var renaming by remember { mutableStateOf<NetworkServer?>(null) }

    val grid = rememberLazyGridState()
    SakuroSectionScaffold(
        bottomInset = bottomInset,
        isScrolled = { grid.canScrollBackward },
        actions = { SakuroBarAction(Lucide.Plus, stringResource(Res.string.network_add), component::addServer) },
    ) { insets ->
        HubGrid(
            component = component,
            localNetwork = localNetwork,
            state = grid,
            insets = insets,
            onOpenLink = { linkOpen = true },
            onRename = { renaming = it },
            onRemove = { removing = it },
        )
    }

    if (linkOpen) {
        OpenStreamDialog(
            onPlay = { url, headers ->
                linkOpen = false
                localNetwork.before(StreamUrl.hostOf(url.value)) { component.playLink(url, headers) }
            },
            onDismiss = { linkOpen = false },
        )
    }
    renaming?.let { server ->
        RenameDialog(server, onDismiss = { renaming = null }) { name ->
            renaming = null
            component.renameServer(server, name)
        }
    }
    removing?.let { server ->
        RemoveDialog(server, onDismiss = { removing = null }) {
            removing = null
            component.removeServer(server)
        }
    }
}

@Composable
private fun HubGrid(
    component: NetworkComponent,
    localNetwork: LocalNetworkAccess,
    state: LazyGridState,
    insets: PaddingValues,
    onOpenLink: () -> Unit,
    onRename: (NetworkServer) -> Unit,
    onRemove: (NetworkServer) -> Unit,
) {
    val servers by component.servers.collectAsState()
    val nearby by component.nearby.collectAsState()
    val recent by component.recent.collectAsState()
    val direction = LocalLayoutDirection.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(320.dp),
        state = state,
        contentPadding = PaddingValues(
            start = insets.calculateStartPadding(direction) + SakuroSpacing.md,
            top = insets.calculateTopPadding() + SakuroSpacing.xs,
            end = insets.calculateEndPadding(direction) + SakuroSpacing.md,
            bottom = insets.calculateBottomPadding() + SakuroSpacing.md,
        ),
        horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (recent.isNotEmpty()) {
            wide("recent-title") { SakuroSectionHeader(stringResource(Res.string.network_continue)) }
            wide("recent") {
                RecentRow(recent) { localNetwork.before(it.server.host) { component.play(it.media) } }
            }
        }
        if (servers.isEmpty()) {
            wide("empty") {
                SakuroEmptyState(
                    icon = Lucide.Network,
                    title = stringResource(Res.string.network_empty_title),
                    message = stringResource(Res.string.network_empty_message),
                ) {
                    SakuroAction(stringResource(Res.string.network_add), enabled = true, onClick = component::addServer)
                }
            }
        } else {
            wide("servers-title") { SakuroSectionHeader(stringResource(Res.string.network_servers)) }
            items(servers, key = { it.id }) { server ->
                ServerTile(
                    server = server,
                    onOpen = { localNetwork.before(server.host) { component.openServer(server) } },
                    onEdit = {
                        if (server.protocol.isAddedByAddress) component.editServer(server) else onRename(server)
                    },
                    onRemove = { onRemove(server) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
        wide("nearby-title") {
            SakuroSectionHeader(stringResource(Res.string.network_nearby)) {
                if (localNetwork.granted) SearchingMark()
            }
        }
        if (!localNetwork.granted) {
            wide("nearby-access") {
                SakuroNotice(
                    Lucide.Wifi,
                    stringResource(Res.string.network_local_title),
                    stringResource(Res.string.network_local_hint),
                ) { AllowLocalNetwork(localNetwork) }
            }
        } else if (nearby.isEmpty()) {
            wide("nearby-hint") {
                Text(
                    stringResource(Res.string.network_nearby_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = SakuroColors.TextMuted,
                )
            }
        }
        items(nearby, key = { "nearby:${it.protocol}:${it.host}:${it.port}:${it.name}:${it.device?.udn}" }) { found ->
            NearbyTile(found, Modifier.animateItem()) { component.addServer(found) }
        }
        wide("link") {
            SakuroListTile(
                title = stringResource(Res.string.network_link),
                onClick = onOpenLink,
                leading = { SakuroGlyph(Lucide.Link, accent = SakuroColors.TextMuted) },
            ) { Detail(stringResource(Res.string.network_link_hint)) }
        }
    }
}

/** Content scrolls under the navigation bar and ends above it. */
@Composable
internal fun listPadding(): PaddingValues = PaddingValues(
    start = SakuroSpacing.md,
    end = SakuroSpacing.md,
    top = SakuroSpacing.xs,
    bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + SakuroSpacing.lg,
)

private fun LazyGridScope.wide(key: String, content: @Composable LazyGridItemScope.() -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }, content = content)

@Composable
internal fun Detail(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier,
        style = MaterialTheme.typography.bodySmall,
        color = SakuroColors.TextMuted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Leads to the system's question, or to the app's settings once that was declined for good. */
@Composable
internal fun AllowLocalNetwork(localNetwork: LocalNetworkAccess, onGranted: () -> Unit = {}) {
    TextButton(onClick = { localNetwork.allow(onGranted) }) {
        Text(stringResource(Res.string.network_local_allow))
    }
}

@Composable
private fun ProtocolLine(protocol: NetworkProtocol, location: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.xs),
    ) {
        SakuroBadge(protocol.label, accent = protocol.accent)
        Detail(location)
    }
}

@Composable
private fun ServerTile(
    server: NetworkServer,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    SakuroListTile(
        title = server.displayName,
        titleLines = 1,
        onClick = onOpen,
        modifier = modifier,
        accent = server.protocol.accent,
        leading = { SakuroGlyph(server.protocol.icon, accent = server.protocol.accent) },
        trailing = {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        Lucide.EllipsisVertical,
                        stringResource(Res.string.network_more),
                        tint = SakuroColors.TextMuted,
                        modifier = Modifier.size(SakuroSize.icon),
                    )
                }
                DropdownMenu(menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = {
                            val byAddress = server.protocol.isAddedByAddress
                            Text(stringResource(if (byAddress) Res.string.network_edit else Res.string.network_rename))
                        },
                        leadingIcon = { Icon(Lucide.Pencil, null, Modifier.size(SakuroSize.icon)) },
                        onClick = {
                            menuOpen = false
                            onEdit()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.network_remove)) },
                        leadingIcon = { Icon(Lucide.Trash2, null, Modifier.size(SakuroSize.icon)) },
                        onClick = {
                            menuOpen = false
                            onRemove()
                        },
                    )
                }
            }
        },
    ) { ProtocolLine(server.protocol, server.location()) }
}

@Composable
private fun NearbyTile(found: DiscoveredServer, modifier: Modifier, onAdd: () -> Unit) {
    SakuroListTile(
        title = found.name,
        titleLines = 1,
        onClick = onAdd,
        modifier = modifier,
        leading = { SakuroGlyph(found.protocol.icon, accent = SakuroColors.TextMuted) },
        trailing = {
            // A plus leads to the form, an arrow straight to the files.
            val icon = if (found.protocol.isAddedByAddress) Lucide.Plus else Lucide.ChevronRight
            Icon(icon, null, tint = SakuroColors.TextMuted, modifier = Modifier.size(SakuroSize.icon))
        },
    ) { ProtocolLine(found.protocol, found.host) }
}

@Composable
private fun SearchingMark() {
    val pulse by rememberInfiniteTransition().animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(SakuroMotion.PulseMillis), RepeatMode.Reverse),
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.xs),
    ) {
        Box(
            Modifier.size(8.dp).graphicsLayer { alpha = pulse }
                .background(SakuroColors.AccentSakura, CircleShape),
        )
        Detail(stringResource(Res.string.network_searching))
    }
}

@Composable
private fun RecentRow(recent: List<NetworkComponent.Recent>, onPlay: (NetworkComponent.Recent) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm)) {
        items(recent, key = { it.media.toString() }) { item ->
            SakuroListTile(
                title = VideoFileName.title(item.media.fileName),
                titleLines = 1,
                onClick = { onPlay(item) },
                modifier = Modifier.width(296.dp).animateItem(),
                accent = item.server.protocol.accent,
                leading = { SakuroGlyph(Lucide.Play, accent = item.server.protocol.accent) },
            ) {
                val minutes = (item.progress.durationMs - item.progress.positionMs - 1) / MINUTE_MS + 1
                val left = stringResource(Res.string.network_minutes_left, minutes.toInt())
                Detail("${item.server.displayName} · $left")
                WatchLine(item.progress)
            }
        }
    }
}

@Composable
internal fun WatchLine(progress: PlaybackProgress) {
    LinearProgressIndicator(
        progress = { progress.fraction },
        modifier = Modifier.fillMaxWidth(),
        color = SakuroColors.AccentSakura,
        trackColor = SakuroColors.Twilight.copy(alpha = 0.5f),
        drawStopIndicator = {},
    )
}

@Composable
private fun RenameDialog(server: NetworkServer, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(server.name) }
    SakuroAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.network_rename_title)) },
        text = {
            SakuroTextField(
                value = name,
                onValueChange = { name = it },
                label = stringResource(Res.string.network_field_name),
                placeholder = server.host,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onConfirm(name) }),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(name) }) { Text(stringResource(Res.string.network_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.network_cancel)) } },
    )
}

@Composable
private fun RemoveDialog(server: NetworkServer, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    SakuroAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.network_remove_title, server.displayName)) },
        text = { Column { Text(stringResource(Res.string.network_remove_message)) } },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(Res.string.network_remove), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.network_cancel)) } },
    )
}

private const val MINUTE_MS = 60_000
