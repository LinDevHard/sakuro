package com.rinwave.sakuro.feature.player

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import com.rinwave.sakuro.core.designsystem.SakuroAlertDialog
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroDialog
import com.rinwave.sakuro.core.designsystem.SakuroSize
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.online_cancel
import com.rinwave.sakuro.feature.player.resources.online_delete
import com.rinwave.sakuro.feature.player.resources.online_delete_all
import com.rinwave.sakuro.feature.player.resources.online_delete_note
import com.rinwave.sakuro.feature.player.resources.online_disk_error
import com.rinwave.sakuro.feature.player.resources.online_downloads
import com.rinwave.sakuro.feature.player.resources.online_no_files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import java.io.File
import java.io.IOException

private data class Download(val file: File, val title: String, val bytes: Long, val links: List<File>)

private fun downloads(folder: File): List<Download> {
    if (!folder.exists()) return emptyList()
    val entries = folder.listFiles() ?: throw IOException()
    val links = entries.filter { it.isFile && it.name.matches(Regex("[a-f0-9]{64}-[0-9]+")) }
        .groupBy { it.name.substringAfterLast('-') }
    return entries.filter { it.isFile && it.extension == "srt" && it.nameWithoutExtension.toLongOrNull() != null }
        .sortedByDescending { it.lastModified() }.map {
            val refs = links[it.nameWithoutExtension].orEmpty()
            Download(it, refs.firstOrNull()?.readText() ?: it.name, it.length(), refs)
        }
}

@Composable
internal fun SubtitleDownloads(folder: File, changed: () -> Unit) {
    val context = LocalContext.current
    var files by remember { mutableStateOf(emptyList<Download>()) }
    var open by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(emptyList<Download>()) }
    var deleting by remember { mutableStateOf(emptyList<Download>(), neverEqualPolicy()) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(folder, deleting) {
        busy = true
        val targets = deleting
        try {
            failed = withContext(Dispatchers.IO) {
                val errors = targets.flatMap { listOf(it.file) + it.links }.map { it.exists() && !it.delete() }
                errors.any { it }
            }
            files = withContext(Dispatchers.IO) { downloads(folder) }
        } catch (_: IOException) {
            failed = true
        } finally {
            busy = false
            if (targets.isNotEmpty()) changed()
        }
    }
    val title = stringResource(Res.string.online_downloads)
    val summary = if (files.isEmpty()) {
        stringResource(Res.string.online_no_files)
    } else {
        "${files.size} · ${Formatter.formatShortFileSize(context, files.sumOf { it.bytes })}"
    }
    Surface(onClick = { open = true }, shape = MaterialTheme.shapes.large, color = SakuroColors.SurfaceElevated) {
        Row(
            Modifier.fillMaxWidth().padding(SakuroSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Lucide.Folder, null, Modifier.size(SakuroSize.icon), tint = SakuroColors.AccentSakura)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium)
                Text(summary, style = MaterialTheme.typography.bodySmall, color = SakuroColors.TextMuted)
            }
            Icon(Lucide.ChevronRight, null, Modifier.size(SakuroSize.icon))
        }
    }
    if (!open) return
    SakuroDialog(title, Lucide.Folder, { open = false }, compact = files.size < 6) {
        if (failed) Text(stringResource(Res.string.online_disk_error), color = MaterialTheme.colorScheme.error)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(summary, Modifier.weight(1f), color = SakuroColors.TextMuted)
            if (files.isNotEmpty()) {
                TextButton(enabled = !busy, onClick = { confirm = files }) {
                    Text(stringResource(Res.string.online_delete_all))
                }
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(SakuroSpacing.sm)) {
            items(files, key = { it.file.name }) { item ->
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
                        Icon(Lucide.Trash2, stringResource(Res.string.online_delete), Modifier.size(SakuroSize.icon))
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
                    deleting = confirm
                    confirm = emptyList()
                }) { Text(stringResource(Res.string.online_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = emptyList() }) { Text(stringResource(Res.string.online_cancel)) }
            },
        )
    }
}
