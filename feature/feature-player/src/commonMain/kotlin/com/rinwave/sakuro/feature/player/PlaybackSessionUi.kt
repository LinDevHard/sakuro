package com.rinwave.sakuro.feature.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.rinwave.sakuro.core.designsystem.SakuroAlertDialog
import com.rinwave.sakuro.core.designsystem.formatTime
import com.rinwave.sakuro.core.player.PlaybackStatus
import com.rinwave.sakuro.core.player.PlayerState
import com.rinwave.sakuro.core.ui.rememberShareDiagnosticReport
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.player_keyboard_shortcuts
import com.rinwave.sakuro.feature.player.resources.session_autoplay
import com.rinwave.sakuro.feature.player.resources.session_close
import com.rinwave.sakuro.feature.player.resources.session_continue
import com.rinwave.sakuro.feature.player.resources.session_copied
import com.rinwave.sakuro.feature.player.resources.session_copy
import com.rinwave.sakuro.feature.player.resources.session_diagnostics
import com.rinwave.sakuro.feature.player.resources.session_diagnostics_hint
import com.rinwave.sakuro.feature.player.resources.session_processing_off
import com.rinwave.sakuro.feature.player.resources.session_restart
import com.rinwave.sakuro.feature.player.resources.session_resume
import com.rinwave.sakuro.feature.player.resources.session_resume_at
import com.rinwave.sakuro.feature.player.resources.session_resume_unavailable
import com.rinwave.sakuro.feature.player.resources.session_retry_plain
import com.rinwave.sakuro.feature.player.resources.session_share
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PlaybackSessionUi(
    component: PlayerComponent,
    report: String?,
    onDismissReport: () -> Unit,
    onDiagnostics: () -> Unit,
) {
    val state by component.engine.state.collectAsState()
    val resumePosition by component.resumePosition.collectAsState()
    val localNetworkDenied by component.localNetworkDenied.collectAsState()
    when {
        report != null -> DiagnosticPreview(checkNotNull(report), onDismiss = onDismissReport)
        state.status == PlaybackStatus.ERROR || state.waitsForLocalNetwork(localNetworkDenied) ->
            PlaybackErrorScreen(component, state.error, onDiagnostics)
        state.status == PlaybackStatus.ENDED && state.liveEnded ->
            LiveEndedScreen(component, canReplay = state.durationMs > 0)
        resumePosition != null -> ResumeDialog(checkNotNull(resumePosition), component, state)
    }
}

@Composable
private fun ResumeDialog(positionMs: Long, component: PlayerComponent, state: PlayerState) {
    val ready = state.status == PlaybackStatus.READY
    val unavailable = !component.isStreamed && ready && !state.isSeekable
    SakuroAlertDialog(
        onDismissRequest = component::onBack,
        title = { Text(stringResource(Res.string.session_resume)) },
        text = {
            Text(
                if (unavailable) {
                    stringResource(Res.string.session_resume_unavailable)
                } else {
                    stringResource(Res.string.session_resume_at, formatTime(positionMs))
                },
            )
        },
        confirmButton = {
            TextButton(
                onClick = { component.chooseResume(true) },
                enabled = component.isStreamed || (ready && state.isSeekable && state.durationMs > 0),
            ) {
                Text(stringResource(Res.string.session_continue))
            }
        },
        dismissButton = {
            TextButton(onClick = { component.chooseResume(false) }) {
                Text(stringResource(Res.string.session_restart))
            }
        },
    )
}

@Composable
internal fun PlaybackTools(
    component: PlayerComponent,
    onDismiss: () -> Unit,
    onShowShortcuts: () -> Unit,
) {
    val autoPlay by component.autoPlayNext.collectAsState()
    val processingDisabled by component.processingDisabled.collectAsState()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(Res.string.session_autoplay), Modifier.weight(1f))
        Switch(checked = autoPlay, onCheckedChange = component::setAutoPlayNext)
    }
    TextButton(
        onClick = {
            onDismiss()
            component.retryWithoutProcessing()
        },
        enabled = !processingDisabled,
    ) {
        val label = if (processingDisabled) Res.string.session_processing_off else Res.string.session_retry_plain
        Text(stringResource(label))
    }
    TextButton(onClick = onShowShortcuts) { Text(stringResource(Res.string.player_keyboard_shortcuts)) }
}

@Suppress("DEPRECATION")
@Composable
private fun DiagnosticPreview(report: String, onDismiss: () -> Unit) {
    val share = rememberShareDiagnosticReport()
    val clipboard = LocalClipboardManager.current
    var copied by remember(report) { mutableStateOf(false) }
    SakuroAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.session_diagnostics)) },
        text = {
            Column {
                Text(stringResource(Res.string.session_diagnostics_hint))
                SelectionContainer {
                    Text(
                        report,
                        modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(report))
                    copied = true
                }) {
                    Text(stringResource(if (copied) Res.string.session_copied else Res.string.session_copy))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { share(report) }) { Text(stringResource(Res.string.session_share)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.session_close)) } },
    )
}
