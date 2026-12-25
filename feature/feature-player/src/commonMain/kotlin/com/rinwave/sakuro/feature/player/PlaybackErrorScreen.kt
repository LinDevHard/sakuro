package com.rinwave.sakuro.feature.player

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Ban
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.FileX
import com.composables.icons.lucide.Link2Off
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Radio
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.ServerCrash
import com.composables.icons.lucide.ShieldAlert
import com.composables.icons.lucide.TriangleAlert
import com.composables.icons.lucide.Wifi
import com.composables.icons.lucide.WifiOff
import com.rinwave.sakuro.core.designsystem.SakuroAction
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroSecondaryAction
import com.rinwave.sakuro.core.designsystem.SakuroStatusScreen
import com.rinwave.sakuro.core.designsystem.SakuroStrings
import com.rinwave.sakuro.core.player.PlaybackError
import com.rinwave.sakuro.core.player.PlaybackErrorKind
import com.rinwave.sakuro.core.player.PlaybackStatus
import com.rinwave.sakuro.core.player.PlayerState
import com.rinwave.sakuro.core.ui.SharedStrings
import com.rinwave.sakuro.core.ui.rememberLocalNetworkAccess
import com.rinwave.sakuro.core.ui.rememberVideoFilePicker
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.session_copy_link
import com.rinwave.sakuro.feature.player.resources.session_diagnostics
import com.rinwave.sakuro.feature.player.resources.session_error
import com.rinwave.sakuro.feature.player.resources.session_error_401_hint
import com.rinwave.sakuro.feature.player.resources.session_error_401_title
import com.rinwave.sakuro.feature.player.resources.session_error_403_hint
import com.rinwave.sakuro.feature.player.resources.session_error_403_title
import com.rinwave.sakuro.feature.player.resources.session_error_404_hint
import com.rinwave.sakuro.feature.player.resources.session_error_404_title
import com.rinwave.sakuro.feature.player.resources.session_error_drm_hint
import com.rinwave.sakuro.feature.player.resources.session_error_drm_title
import com.rinwave.sakuro.feature.player.resources.session_error_file_format_hint
import com.rinwave.sakuro.feature.player.resources.session_error_file_format_title
import com.rinwave.sakuro.feature.player.resources.session_error_file_hint
import com.rinwave.sakuro.feature.player.resources.session_error_file_title
import com.rinwave.sakuro.feature.player.resources.session_error_format_hint
import com.rinwave.sakuro.feature.player.resources.session_error_format_title
import com.rinwave.sakuro.feature.player.resources.session_error_hint
import com.rinwave.sakuro.feature.player.resources.session_error_insecure_hint
import com.rinwave.sakuro.feature.player.resources.session_error_insecure_title
import com.rinwave.sakuro.feature.player.resources.session_error_link_hint
import com.rinwave.sakuro.feature.player.resources.session_error_link_title
import com.rinwave.sakuro.feature.player.resources.session_error_nas_access_hint
import com.rinwave.sakuro.feature.player.resources.session_error_nas_access_title
import com.rinwave.sakuro.feature.player.resources.session_error_nas_certificate_hint
import com.rinwave.sakuro.feature.player.resources.session_error_nas_missing_hint
import com.rinwave.sakuro.feature.player.resources.session_error_nas_missing_title
import com.rinwave.sakuro.feature.player.resources.session_error_nas_offline_hint
import com.rinwave.sakuro.feature.player.resources.session_error_nas_offline_title
import com.rinwave.sakuro.feature.player.resources.session_error_network_hint
import com.rinwave.sakuro.feature.player.resources.session_error_network_title
import com.rinwave.sakuro.feature.player.resources.session_error_server_hint
import com.rinwave.sakuro.feature.player.resources.session_error_server_title
import com.rinwave.sakuro.feature.player.resources.session_link_copied
import com.rinwave.sakuro.feature.player.resources.session_live_ended_hint
import com.rinwave.sakuro.feature.player.resources.session_live_ended_title
import com.rinwave.sakuro.feature.player.resources.session_live_replay
import com.rinwave.sakuro.feature.player.resources.session_reselect_file
import com.rinwave.sakuro.feature.player.resources.session_retry_plain
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * A full-screen failure state instead of a dialog: an illustration for the kind of failure,
 * plain-language explanation and the actions that can actually help.
 */
@Suppress("DEPRECATION")
@Composable
internal fun PlaybackErrorScreen(
    component: PlayerComponent,
    error: PlaybackError?,
    onDiagnostics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val unavailableFile = !component.isStreamed && error?.kind == PlaybackErrorKind.SOURCE
    val localNetwork = rememberLocalNetworkAccess()
    val blocked = !localNetwork.granted && component.mayBeLocal &&
        (error == null || error.kind == PlaybackErrorKind.NETWORK)
    val copy = if (blocked) {
        FailureCopy(
            Lucide.Wifi, SharedStrings.localNetworkTitle, SharedStrings.localNetworkHint,
            FailureAction.NONE,
        )
    } else if (unavailableFile) {
        FailureCopy(
            Lucide.FileX, Res.string.session_error_file_title, Res.string.session_error_file_hint, FailureAction.NONE,
        )
    } else {
        (if (component.isOnServer) serverFailureCopy(error) else null)
            ?: failureCopy(error, isLink = component.isRemote)
    }
    val reselectFile = rememberVideoFilePicker(component::reopenLocalFile)
    val clipboard = LocalClipboardManager.current
    var copied by remember(error) { mutableStateOf(false) }
    SakuroStatusScreen(
        icon = copy.icon,
        title = stringResource(copy.title),
        message = stringResource(copy.hint),
        modifier = modifier,
        badge = error?.httpStatus?.let { "HTTP $it" },
        onBack = component::onBack,
    ) {
        when {
            blocked -> PrimaryAction(
                SharedStrings.localNetworkAllow,
                onClick = { localNetwork.allow {} },
                icon = Lucide.Wifi,
            )
            unavailableFile -> PrimaryAction(Res.string.session_reselect_file, reselectFile)
            copy.action == FailureAction.RETRY -> PrimaryAction(SakuroStrings.retry, component::retry)
            copy.action == FailureAction.RETRY_WITHOUT_PROCESSING ->
                PrimaryAction(Res.string.session_retry_plain, component::retryWithoutProcessing)
            else -> PrimaryAction(SakuroStrings.back, component::onBack, Lucide.ArrowLeft)
        }
        if (component.isRemote) {
            Spacer(Modifier.height(10.dp))
            SakuroSecondaryAction(
                title = stringResource(
                    if (copied) Res.string.session_link_copied else Res.string.session_copy_link,
                ),
                icon = Lucide.Copy,
            ) {
                clipboard.setText(AnnotatedString(component.media.uri))
                copied = true
            }
        }
        Spacer(Modifier.height(6.dp))
        TextButton(onClick = onDiagnostics) {
            Text(stringResource(Res.string.session_diagnostics), color = SakuroColors.TextMuted)
        }
    }
}

/** An event stream reached its announced end: say so instead of a frozen last frame. */
@Composable
internal fun LiveEndedScreen(component: PlayerComponent, canReplay: Boolean, modifier: Modifier = Modifier) {
    SakuroStatusScreen(
        icon = Lucide.Radio,
        title = stringResource(Res.string.session_live_ended_title),
        message = stringResource(Res.string.session_live_ended_hint),
        modifier = modifier,
    ) {
        PrimaryAction(SakuroStrings.back, component::onBack, Lucide.ArrowLeft)
        if (canReplay) {
            Spacer(Modifier.height(10.dp))
            SakuroSecondaryAction(
                title = stringResource(Res.string.session_live_replay),
                icon = Lucide.RefreshCw,
            ) { component.playback.play() }
        }
    }
}

@Composable
private fun PrimaryAction(label: StringResource, onClick: () -> Unit, icon: ImageVector = Lucide.RefreshCw) =
    SakuroAction(stringResource(label), icon = icon, onClick = onClick)

internal enum class FailureAction { RETRY, RETRY_WITHOUT_PROCESSING, NONE }

internal data class FailureCopy(
    val icon: ImageVector,
    val title: StringResource,
    val hint: StringResource,
    val action: FailureAction,
)

private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_FORBIDDEN = 403
private const val HTTP_NOT_FOUND = 404
private const val HTTP_GONE = 410

/**
 * DRM and dead links get no retry: retrying cannot help and only confuses. Only a video the
 * user opened by link ([isLink]) can turn out to be a web page; a file is damaged or unsupported.
 */
internal fun failureCopy(error: PlaybackError?, isLink: Boolean): FailureCopy = when (error?.kind) {
    PlaybackErrorKind.DRM -> FailureCopy(
        Lucide.Lock, Res.string.session_error_drm_title, Res.string.session_error_drm_hint, FailureAction.NONE,
    )
    PlaybackErrorKind.NETWORK -> FailureCopy(
        Lucide.WifiOff, Res.string.session_error_network_title, Res.string.session_error_network_hint,
        FailureAction.RETRY,
    )
    PlaybackErrorKind.SERVER -> FailureCopy(
        Lucide.ServerCrash, Res.string.session_error_server_title, Res.string.session_error_server_hint,
        FailureAction.RETRY,
    )
    PlaybackErrorKind.HTTP_CLIENT -> when (error.httpStatus) {
        HTTP_NOT_FOUND, HTTP_GONE -> FailureCopy(
            Lucide.Link2Off, Res.string.session_error_404_title, Res.string.session_error_404_hint, FailureAction.NONE,
        )
        HTTP_FORBIDDEN -> FailureCopy(
            Lucide.Ban, Res.string.session_error_403_title, Res.string.session_error_403_hint, FailureAction.NONE,
        )
        HTTP_UNAUTHORIZED -> FailureCopy(
            Lucide.Lock, Res.string.session_error_401_title, Res.string.session_error_401_hint, FailureAction.NONE,
        )
        else -> FailureCopy(
            Lucide.Link2Off, Res.string.session_error_link_title, Res.string.session_error_link_hint,
            FailureAction.NONE,
        )
    }
    PlaybackErrorKind.INSECURE -> FailureCopy(
        Lucide.ShieldAlert, Res.string.session_error_insecure_title, Res.string.session_error_insecure_hint,
        FailureAction.RETRY,
    )
    PlaybackErrorKind.UNSUPPORTED -> FailureCopy(
        Lucide.FileX,
        if (isLink) Res.string.session_error_format_title else Res.string.session_error_file_format_title,
        if (isLink) Res.string.session_error_format_hint else Res.string.session_error_file_format_hint,
        FailureAction.RETRY_WITHOUT_PROCESSING,
    )
    PlaybackErrorKind.SOURCE, PlaybackErrorKind.ACCESS, PlaybackErrorKind.UNKNOWN, null -> FailureCopy(
        Lucide.TriangleAlert, Res.string.session_error, Res.string.session_error_hint,
        FailureAction.RETRY_WITHOUT_PROCESSING,
    )
}

/**
 * Nothing has loaded and nothing will: explain at once instead of spinning through every
 * reconnect. A video that does play, over a VPN for example, needs no permission.
 */
internal fun PlayerState.waitsForLocalNetwork(denied: Boolean): Boolean =
    denied && durationMs <= 0 && (status == PlaybackStatus.IDLE || status == PlaybackStatus.BUFFERING)

/** Files on saved servers: the fix is on the network or in the server's settings, not in a link. */
private fun serverFailureCopy(error: PlaybackError?): FailureCopy? = when (error?.kind) {
    PlaybackErrorKind.NETWORK, PlaybackErrorKind.SERVER -> FailureCopy(
        Lucide.WifiOff, Res.string.session_error_nas_offline_title, Res.string.session_error_nas_offline_hint,
        FailureAction.RETRY,
    )
    PlaybackErrorKind.ACCESS -> FailureCopy(
        Lucide.Lock, Res.string.session_error_nas_access_title, Res.string.session_error_nas_access_hint,
        FailureAction.NONE,
    )
    PlaybackErrorKind.SOURCE -> FailureCopy(
        Lucide.FileX, Res.string.session_error_nas_missing_title, Res.string.session_error_nas_missing_hint,
        FailureAction.NONE,
    )
    PlaybackErrorKind.INSECURE -> FailureCopy(
        Lucide.ShieldAlert, Res.string.session_error_insecure_title, Res.string.session_error_nas_certificate_hint,
        FailureAction.NONE,
    )
    else -> null
}
