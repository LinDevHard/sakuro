package com.rinwave.sakuro.feature.network

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.Cloud
import com.composables.icons.lucide.CloudOff
import com.composables.icons.lucide.FolderX
import com.composables.icons.lucide.HardDrive
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Server
import com.composables.icons.lucide.ServerCrash
import com.composables.icons.lucide.ShieldAlert
import com.composables.icons.lucide.Tv
import com.composables.icons.lucide.Wifi
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.network.NetworkProtocol
import com.rinwave.sakuro.core.network.NetworkServer
import com.rinwave.sakuro.core.ui.LocalNetworkAccess
import com.rinwave.sakuro.feature.network.resources.Res
import com.rinwave.sakuro.feature.network.resources.network_fail_auth
import com.rinwave.sakuro.feature.network.resources.network_fail_auth_hint
import com.rinwave.sakuro.feature.network.resources.network_fail_certificate
import com.rinwave.sakuro.feature.network.resources.network_fail_certificate_hint
import com.rinwave.sakuro.feature.network.resources.network_fail_denied
import com.rinwave.sakuro.feature.network.resources.network_fail_denied_hint
import com.rinwave.sakuro.feature.network.resources.network_fail_missing
import com.rinwave.sakuro.feature.network.resources.network_fail_missing_hint
import com.rinwave.sakuro.feature.network.resources.network_fail_protocol
import com.rinwave.sakuro.feature.network.resources.network_fail_protocol_hint
import com.rinwave.sakuro.feature.network.resources.network_fail_unreachable
import com.rinwave.sakuro.feature.network.resources.network_fail_unreachable_hint
import com.rinwave.sakuro.feature.network.resources.network_local_hint
import com.rinwave.sakuro.feature.network.resources.network_local_title
import org.jetbrains.compose.resources.StringResource

/** Protocol names are proper names: the same in every language. */
internal val NetworkProtocol.label: String
    get() = when (this) {
        NetworkProtocol.SMB -> "SMB"
        NetworkProtocol.WEBDAV -> "WebDAV"
        NetworkProtocol.FTP -> "FTP"
        NetworkProtocol.DLNA -> "DLNA"
    }

internal val NetworkProtocol.icon: ImageVector
    get() = when (this) {
        NetworkProtocol.SMB -> Lucide.HardDrive
        NetworkProtocol.WEBDAV -> Lucide.Cloud
        NetworkProtocol.FTP -> Lucide.Server
        NetworkProtocol.DLNA -> Lucide.Tv
    }

/** Each protocol keeps one accent across cards, badges and the browser. */
internal val NetworkProtocol.accent: Color
    get() = when (this) {
        NetworkProtocol.SMB -> SakuroColors.AccentSakura
        NetworkProtocol.WEBDAV -> SakuroColors.AccentLavender
        NetworkProtocol.FTP -> SakuroColors.GlowMagenta
        NetworkProtocol.DLNA -> SakuroColors.AccentIris
    }

/** `nas.local:2121/Movies`: enough to tell two servers apart. */
internal fun NetworkServer.location(): String = buildString {
    append(host)
    // A media server picks its own port, and nobody ever types it.
    port?.takeIf { protocol.isAddedByAddress }?.let { append(':').append(it) }
    if (rootPath != "/") append(rootPath)
}

internal data class FailureText(val icon: ImageVector, val title: StringResource, val hint: StringResource)

/** Without the permission a server at home looks switched off, so that is named first. */
internal fun RemoteFailure.blockedBy(localNetwork: LocalNetworkAccess): Boolean =
    !localNetwork.granted && this in setOf(RemoteFailure.UNREACHABLE, RemoteFailure.TIMEOUT, RemoteFailure.UNKNOWN)

internal fun RemoteFailure.text(localNetwork: LocalNetworkAccess): FailureText =
    if (blockedBy(localNetwork)) {
        FailureText(Lucide.Wifi, Res.string.network_local_title, Res.string.network_local_hint)
    } else {
        text()
    }

private fun RemoteFailure.text(): FailureText = when (this) {
    RemoteFailure.UNREACHABLE, RemoteFailure.TIMEOUT, RemoteFailure.UNKNOWN ->
        FailureText(Lucide.CloudOff, Res.string.network_fail_unreachable, Res.string.network_fail_unreachable_hint)
    RemoteFailure.AUTHENTICATION ->
        FailureText(Lucide.Lock, Res.string.network_fail_auth, Res.string.network_fail_auth_hint)
    RemoteFailure.ACCESS_DENIED ->
        FailureText(Lucide.Lock, Res.string.network_fail_denied, Res.string.network_fail_denied_hint)
    RemoteFailure.NOT_FOUND ->
        FailureText(Lucide.FolderX, Res.string.network_fail_missing, Res.string.network_fail_missing_hint)
    RemoteFailure.CERTIFICATE ->
        FailureText(Lucide.ShieldAlert, Res.string.network_fail_certificate, Res.string.network_fail_certificate_hint)
    RemoteFailure.PROTOCOL, RemoteFailure.OUT_OF_RANGE ->
        FailureText(Lucide.ServerCrash, Res.string.network_fail_protocol, Res.string.network_fail_protocol_hint)
}
