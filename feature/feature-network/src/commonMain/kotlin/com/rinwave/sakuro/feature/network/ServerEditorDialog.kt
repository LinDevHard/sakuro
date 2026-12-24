package com.rinwave.sakuro.feature.network

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.rinwave.sakuro.core.designsystem.SakuroAction
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroDialog
import com.rinwave.sakuro.core.designsystem.SakuroNotice
import com.rinwave.sakuro.core.designsystem.SakuroPasswordField
import com.rinwave.sakuro.core.designsystem.SakuroSegment
import com.rinwave.sakuro.core.designsystem.SakuroSegmented
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.SakuroTextField
import com.rinwave.sakuro.core.designsystem.SettingSwitchRow
import com.rinwave.sakuro.core.model.RemoteCertificate
import com.rinwave.sakuro.core.network.NetworkProtocol
import com.rinwave.sakuro.core.network.ServerAddress
import com.rinwave.sakuro.core.ui.LocalNetworkAccess
import com.rinwave.sakuro.core.ui.before
import com.rinwave.sakuro.feature.network.resources.Res
import com.rinwave.sakuro.feature.network.resources.network_certificate_fingerprint
import com.rinwave.sakuro.feature.network.resources.network_certificate_subject
import com.rinwave.sakuro.feature.network.resources.network_clear_warning
import com.rinwave.sakuro.feature.network.resources.network_connect
import com.rinwave.sakuro.feature.network.resources.network_connecting
import com.rinwave.sakuro.feature.network.resources.network_editor_edit
import com.rinwave.sakuro.feature.network.resources.network_editor_new
import com.rinwave.sakuro.feature.network.resources.network_error_address
import com.rinwave.sakuro.feature.network.resources.network_error_port
import com.rinwave.sakuro.feature.network.resources.network_field_address
import com.rinwave.sakuro.feature.network.resources.network_field_address_hint
import com.rinwave.sakuro.feature.network.resources.network_field_folder
import com.rinwave.sakuro.feature.network.resources.network_field_name
import com.rinwave.sakuro.feature.network.resources.network_field_password
import com.rinwave.sakuro.feature.network.resources.network_field_port
import com.rinwave.sakuro.feature.network.resources.network_field_user
import com.rinwave.sakuro.feature.network.resources.network_field_user_hint
import com.rinwave.sakuro.feature.network.resources.network_password_kept
import com.rinwave.sakuro.feature.network.resources.network_save_anyway
import com.rinwave.sakuro.feature.network.resources.network_secure
import com.rinwave.sakuro.feature.network.resources.network_secure_ftps
import com.rinwave.sakuro.feature.network.resources.network_secure_https
import com.rinwave.sakuro.feature.network.resources.network_trust
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ServerEditorDialog(editor: ServerEditor, localNetwork: LocalNetworkAccess, onDismiss: () -> Unit) {
    val state by editor.state.collectAsState()
    val scroll = rememberScrollState()
    val connect = { localNetwork.before(ServerAddress.parse(state.draft.address)?.host, editor::submit) }
    // The answer appears under the fields: bring it into view.
    LaunchedEffect(state.failure, scroll.maxValue) {
        if (state.failure != null) scroll.animateScrollTo(scroll.maxValue)
    }
    SakuroDialog(
        title = stringResource(if (editor.isNew) Res.string.network_editor_new else Res.string.network_editor_edit),
        icon = state.draft.protocol.icon,
        close = onDismiss,
        compact = true,
        closeOnOutsideTap = false,
    ) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(scroll).imePadding(),
            verticalArrangement = Arrangement.spacedBy(SakuroSpacing.xs),
        ) {
            SakuroSegmented(
                segments = NetworkProtocol.entries.filter { it.isAddedByAddress }
                    .map { SakuroSegment(it, it.label, it.icon) },
                selected = state.draft.protocol,
                onSelect = { protocol -> editor.edit { it.copy(protocol = protocol) } },
                enabled = !state.isChecking,
            )
            ConnectionFields(editor, state)
            AccountFields(editor, state, connect)
            OptionalFields(editor, state)
            state.failure?.let { failure ->
                val text = failure.text(localNetwork)
                SakuroNotice(text.icon, stringResource(text.title), stringResource(text.hint), error = true) {
                    state.certificate?.let { Certificate(it) }
                    if (failure.blockedBy(localNetwork)) AllowLocalNetwork(localNetwork, editor::submit)
                }
            }
        }
        Buttons(editor, state, connect)
    }
}

@Composable
private fun ConnectionFields(editor: ServerEditor, state: ServerEditor.State) {
    val draft = state.draft
    val enabled = !state.isChecking
    Row(horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.xs)) {
        SakuroTextField(
            value = draft.address,
            onValueChange = editor::setAddress,
            label = stringResource(Res.string.network_field_address),
            placeholder = "192.168.1.10",
            supporting = stringResource(Res.string.network_field_address_hint),
            error = if (state.badAddress) stringResource(Res.string.network_error_address) else null,
            enabled = enabled,
            keyboardOptions = plainText(KeyboardType.Uri),
            modifier = Modifier.weight(1f),
        )
        SakuroTextField(
            value = draft.port,
            onValueChange = { port -> editor.edit { it.copy(port = port.filter(Char::isDigit)) } },
            label = stringResource(Res.string.network_field_port),
            placeholder = draft.protocol.defaultPort(draft.secure).toString(),
            error = if (state.badPort) stringResource(Res.string.network_error_port) else null,
            enabled = enabled,
            keyboardOptions = plainText(KeyboardType.Number),
            modifier = Modifier.width(104.dp),
        )
    }
}

@Composable
private fun AccountFields(editor: ServerEditor, state: ServerEditor.State, onConnect: () -> Unit) {
    val draft = state.draft
    SakuroTextField(
        value = draft.username,
        onValueChange = { name -> editor.edit { it.copy(username = name) } },
        label = stringResource(Res.string.network_field_user),
        supporting = stringResource(Res.string.network_field_user_hint),
        enabled = !state.isChecking,
        keyboardOptions = plainText(KeyboardType.Text),
    )
    SakuroPasswordField(
        value = draft.password.orEmpty(),
        onValueChange = { password -> editor.edit { it.copy(password = password) } },
        label = stringResource(Res.string.network_field_password),
        placeholder = if (draft.password == null && !editor.isNew) {
            stringResource(Res.string.network_password_kept)
        } else {
            null
        },
        enabled = !state.isChecking,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onConnect() }),
    )
    AnimatedVisibility(draft.protocol.supportsTls) {
        val scheme = if (draft.protocol == NetworkProtocol.FTP) {
            Res.string.network_secure_ftps
        } else {
            Res.string.network_secure_https
        }
        SettingSwitchRow(
            title = stringResource(Res.string.network_secure),
            subtitle = stringResource(
                if (draft.sendsPasswordInTheClear) Res.string.network_clear_warning else scheme,
            ),
            checked = draft.secure,
            onCheckedChange = { secure -> editor.edit { it.copy(secure = secure) } },
            enabled = !state.isChecking,
        )
    }
}

/** What works without an answer comes last. */
@Composable
private fun OptionalFields(editor: ServerEditor, state: ServerEditor.State) {
    val draft = state.draft
    val enabled = !state.isChecking
    SakuroTextField(
        value = draft.path,
        onValueChange = { path -> editor.edit { it.copy(path = path) } },
        label = stringResource(Res.string.network_field_folder),
        placeholder = if (draft.protocol == NetworkProtocol.WEBDAV) "remote.php/dav" else "Videos/Anime",
        enabled = enabled,
        keyboardOptions = plainText(KeyboardType.Uri),
    )
    SakuroTextField(
        value = draft.name,
        onValueChange = { name -> editor.edit { it.copy(name = name) } },
        label = stringResource(Res.string.network_field_name),
        placeholder = draft.address.ifBlank { "NAS" },
        enabled = enabled,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
    )
}

@Composable
private fun Certificate(certificate: RemoteCertificate) {
    Text(
        stringResource(Res.string.network_certificate_subject, certificate.subject),
        style = MaterialTheme.typography.bodySmall,
        color = SakuroColors.TextMuted,
    )
    Column(
        Modifier.fillMaxWidth()
            .background(SakuroColors.Background.copy(alpha = 0.6f), MaterialTheme.shapes.small)
            .padding(SakuroSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(SakuroSpacing.xxs),
    ) {
        Text(
            stringResource(Res.string.network_certificate_fingerprint),
            style = MaterialTheme.typography.labelSmall,
            color = SakuroColors.TextMuted,
        )
        Text(
            certificate.sha256.uppercase().chunked(2).joinToString(":"),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = SakuroColors.TextPrimary,
        )
    }
}

@Composable
private fun Buttons(editor: ServerEditor, state: ServerEditor.State, onConnect: () -> Unit) {
    Column(Modifier.padding(top = SakuroSpacing.sm), verticalArrangement = Arrangement.spacedBy(SakuroSpacing.xxs)) {
        if (state.isChecking) {
            LinearProgressIndicator(
                Modifier.fillMaxWidth(),
                color = state.draft.protocol.accent,
                trackColor = SakuroColors.Background,
            )
        }
        when {
            state.isChecking ->
                SakuroAction(stringResource(Res.string.network_connecting), enabled = false, onClick = {})
            state.certificate != null ->
                SakuroAction(stringResource(Res.string.network_trust), enabled = true, onClick = editor::trustAndSubmit)
            else -> SakuroAction(
                stringResource(Res.string.network_connect),
                enabled = state.draft.address.isNotBlank(),
                onClick = onConnect,
            )
        }
        if (state.canSaveAnyway) {
            TextButton(onClick = editor::saveAnyway, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.network_save_anyway), color = SakuroColors.TextMuted)
            }
        }
    }
}

/** Addresses and account names: no capital letters, no corrections. */
private fun plainText(type: KeyboardType) =
    KeyboardOptions(keyboardType = type, imeAction = ImeAction.Next, autoCorrectEnabled = false)
