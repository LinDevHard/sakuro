package com.rinwave.sakuro.feature.opensubtitles

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import com.rinwave.sakuro.core.designsystem.SakuroAlertDialog
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroDialog
import com.rinwave.sakuro.core.designsystem.SakuroPickerRow
import com.rinwave.sakuro.core.designsystem.SakuroSize
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.SakuroStrings
import com.rinwave.sakuro.core.network.SubtitleDownload
import com.rinwave.sakuro.feature.opensubtitles.resources.Res
import com.rinwave.sakuro.feature.opensubtitles.resources.online_delete_all
import com.rinwave.sakuro.feature.opensubtitles.resources.online_delete_note
import com.rinwave.sakuro.feature.opensubtitles.resources.online_disk_error
import com.rinwave.sakuro.feature.opensubtitles.resources.online_downloads
import com.rinwave.sakuro.feature.opensubtitles.resources.online_no_files
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SubtitleDownloads(state: SubtitleAccount.State, delete: (List<SubtitleDownload>) -> Unit) {
    val context = LocalContext.current
    val files = state.downloads
    val busy = state.downloadsBusy
    var open by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(emptyList<SubtitleDownload>()) }
    val title = stringResource(Res.string.online_downloads)
    val summary = if (files.isEmpty()) {
        stringResource(Res.string.online_no_files)
    } else {
        "${files.size} · ${Formatter.formatShortFileSize(context, files.sumOf { it.bytes })}"
    }
    SakuroPickerRow(title = title, subtitle = summary, icon = Lucide.Folder, onClick = { open = true })
    if (!open) return
    SakuroDialog(title, Lucide.Folder, { open = false }, compact = files.size < 6) {
        if (state.downloadsFailed) {
            Text(stringResource(Res.string.online_disk_error), color = MaterialTheme.colorScheme.error)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(summary, Modifier.weight(1f), color = SakuroColors.TextMuted)
            if (files.isNotEmpty()) {
                TextButton(enabled = !busy, onClick = { confirm = files }) {
                    Text(stringResource(Res.string.online_delete_all))
                }
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(SakuroSpacing.sm)) {
            items(files, key = { it.id }) { item ->
                Row(Modifier.padding(vertical = SakuroSpacing.xxs), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            Formatter.formatShortFileSize(context, item.bytes),
                            style = MaterialTheme.typography.bodySmall,
                            color = SakuroColors.TextMuted,
                        )
                    }
                    IconButton(enabled = !busy, onClick = { confirm = listOf(item) }) {
                        Icon(Lucide.Trash2, stringResource(SakuroStrings.delete), Modifier.size(SakuroSize.icon))
                    }
                }
            }
        }
    }
    if (confirm.isNotEmpty()) {
        SakuroAlertDialog(
            onDismissRequest = { confirm = emptyList() },
            title = { Text(confirm.singleOrNull()?.title ?: title, maxLines = 3, overflow = TextOverflow.Ellipsis) },
            text = { Text(stringResource(Res.string.online_delete_note)) },
            confirmButton = {
                TextButton(onClick = {
                    delete(confirm)
                    confirm = emptyList()
                }) { Text(stringResource(SakuroStrings.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = emptyList() }) { Text(stringResource(SakuroStrings.cancel)) }
            },
        )
    }
}
