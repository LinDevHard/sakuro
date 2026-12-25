package com.rinwave.sakuro.feature.opensubtitles

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.UserRound
import com.rinwave.sakuro.core.designsystem.SakuroAction
import com.rinwave.sakuro.core.designsystem.SakuroAlertDialog
import com.rinwave.sakuro.core.designsystem.SakuroCard
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroPasswordField
import com.rinwave.sakuro.core.designsystem.SakuroSecondaryAction
import com.rinwave.sakuro.core.designsystem.SakuroSize
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.SakuroStrings
import com.rinwave.sakuro.core.designsystem.SakuroTextField
import com.rinwave.sakuro.core.designsystem.SettingsDetailScaffold
import com.rinwave.sakuro.core.network.OpenSubtitlesFailure
import com.rinwave.sakuro.feature.opensubtitles.resources.Res
import com.rinwave.sakuro.feature.opensubtitles.resources.online_account
import com.rinwave.sakuro.feature.opensubtitles.resources.online_confirm
import com.rinwave.sakuro.feature.opensubtitles.resources.online_connection
import com.rinwave.sakuro.feature.opensubtitles.resources.online_denied
import com.rinwave.sakuro.feature.opensubtitles.resources.online_failed
import com.rinwave.sakuro.feature.opensubtitles.resources.online_getkey
import com.rinwave.sakuro.feature.opensubtitles.resources.online_key
import com.rinwave.sakuro.feature.opensubtitles.resources.online_key_hint
import com.rinwave.sakuro.feature.opensubtitles.resources.online_limit
import com.rinwave.sakuro.feature.opensubtitles.resources.online_login
import com.rinwave.sakuro.feature.opensubtitles.resources.online_logout
import com.rinwave.sakuro.feature.opensubtitles.resources.online_optional
import com.rinwave.sakuro.feature.opensubtitles.resources.online_remaining
import com.rinwave.sakuro.feature.opensubtitles.resources.online_remove
import com.rinwave.sakuro.feature.opensubtitles.resources.online_save
import com.rinwave.sakuro.feature.opensubtitles.resources.online_saved
import com.rinwave.sakuro.feature.opensubtitles.resources.online_signed
import com.rinwave.sakuro.feature.opensubtitles.resources.online_user
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
public actual fun openSubtitlesSettings(account: SubtitleAccount): (() -> Unit)? {
    SubtitleAccountDialog(account)
    return account::open
}

@Composable
internal fun SubtitleAccountDialog(account: SubtitleAccount) {
    val state by account.state.collectAsState()
    val loaded by account.service.state.collectAsState()
    val service = loaded ?: return
    if (!state.open) return
    Dialog(onDismissRequest = account::close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        SettingsDetailScaffold("OpenSubtitles", account::close) {
            Column(
                Modifier.widthIn(max = 600.dp).align(Alignment.CenterHorizontally)
                    .fillMaxWidth().padding(SakuroSpacing.md),
                verticalArrangement = Arrangement.spacedBy(SakuroSpacing.md),
            ) {
                var confirm by remember { mutableStateOf(false) }
                SakuroCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
                    ) {
                        Icon(Lucide.KeyRound, null, Modifier.size(SakuroSize.icon), tint = SakuroColors.AccentSakura)
                        val title = if (service.configured) Res.string.online_saved else Res.string.online_connection
                        Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        if (service.configured) {
                            IconButton(enabled = !state.signingIn, onClick = { confirm = true }) {
                                Icon(
                                    Lucide.Trash2,
                                    stringResource(Res.string.online_remove),
                                    Modifier.size(SakuroSize.icon),
                                )
                            }
                        }
                    }
                    if (state.keyFailed) Text(stringResource(Res.string.online_failed))
                    if (service.configured) Quota(service.remaining) else KeyEntry(account::saveKey)
                }
                LanguagePicker(account.language(service), true, account::selectLanguage)
                if (service.configured) {
                    SakuroCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Lucide.UserRound,
                                null,
                                Modifier.size(SakuroSize.icon),
                                tint = SakuroColors.AccentSakura,
                            )
                            Text(
                                stringResource(Res.string.online_account),
                                Modifier.padding(start = SakuroSpacing.sm),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        if (!service.signedIn) {
                            Note(stringResource(Res.string.online_optional))
                            var expanded by remember { mutableStateOf(false) }
                            if (!expanded) {
                                SakuroSecondaryAction(stringResource(Res.string.online_login)) { expanded = true }
                            }
                            AnimatedVisibility(expanded) {
                                Column(verticalArrangement = Arrangement.spacedBy(SakuroSpacing.xs)) {
                                    LoginFields(!state.signingIn, account::signIn)
                                    if (state.signingIn) LinearProgressIndicator(Modifier.fillMaxWidth())
                                    state.signInFailure?.let {
                                        Text(stringResource(it.label()), color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        } else {
                            Note(stringResource(Res.string.online_signed))
                            TextButton(onClick = account::signOut) { Text(stringResource(Res.string.online_logout)) }
                        }
                    }
                }
                SubtitleDownloads(state, account::delete)
                if (confirm) {
                    SakuroAlertDialog(
                        onDismissRequest = { confirm = false },
                        title = { Text(stringResource(Res.string.online_remove)) },
                        text = { Text(stringResource(Res.string.online_confirm)) },
                        confirmButton = {
                            TextButton(onClick = {
                                confirm = false
                                account.removeKey()
                            }) {
                                Text(stringResource(Res.string.online_remove), color = MaterialTheme.colorScheme.error)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { confirm = false }) { Text(stringResource(SakuroStrings.cancel)) }
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun Note(text: String) {
    Text(text, color = SakuroColors.TextMuted, style = MaterialTheme.typography.bodyMedium)
}

@Composable
internal fun Quota(remaining: Int?) {
    remaining?.let {
        Text(
            stringResource(Res.string.online_remaining, it),
            modifier = Modifier.background(SakuroColors.AccentSakura.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
                .padding(horizontal = SakuroSpacing.sm, vertical = SakuroSpacing.xxs),
            color = SakuroColors.TextMuted,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** The message under a problem's title. */
internal fun OpenSubtitlesFailure.label(): StringResource = when (this) {
    OpenSubtitlesFailure.DENIED -> Res.string.online_denied
    OpenSubtitlesFailure.LIMIT -> Res.string.online_limit
    OpenSubtitlesFailure.FAILED -> Res.string.online_failed
}

@Composable
private fun KeyEntry(save: (String) -> Unit) {
    var input by remember { mutableStateOf("") }
    val browser = LocalUriHandler.current
    Note(stringResource(Res.string.online_key_hint))
    SakuroPasswordField(
        value = input,
        onValueChange = { input = it.trim() },
        label = stringResource(Res.string.online_key),
    )
    SakuroAction(stringResource(Res.string.online_save), input.matches(Regex("[!-~]{1,256}"))) {
        save(input)
    }
    TextButton(
        onClick = { browser.openUri("https://www.opensubtitles.com/en/consumers") },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(Res.string.online_getkey))
        Icon(Lucide.ExternalLink, null, Modifier.padding(start = SakuroSpacing.xs).size(16.dp))
    }
}

@Composable
private fun LoginFields(idle: Boolean, submit: (user: String, password: String) -> Unit) {
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    SakuroTextField(
        value = user,
        onValueChange = { user = it },
        label = stringResource(Res.string.online_user),
        enabled = idle,
    )
    SakuroPasswordField(
        value = password,
        onValueChange = { password = it },
        label = stringResource(SakuroStrings.password),
        enabled = idle,
    )
    SakuroAction(stringResource(Res.string.online_login), idle && user.isNotBlank() && password.isNotEmpty()) {
        submit(user.trim(), password)
        password = ""
    }
}
