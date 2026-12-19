package com.rinwave.sakuro.feature.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.player.TrackInfo
import com.rinwave.sakuro.core.player.TrackSelection
import com.rinwave.sakuro.core.player.TrackType
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.player_audio_delay
import com.rinwave.sakuro.feature.player.resources.player_audio_delay_hint
import com.rinwave.sakuro.feature.player.resources.player_audio_earlier
import com.rinwave.sakuro.feature.player.resources.player_audio_later
import com.rinwave.sakuro.feature.player.resources.player_audio_reset
import com.rinwave.sakuro.feature.player.resources.player_audio_tracks
import com.rinwave.sakuro.feature.player.resources.player_subtitle_tracks
import com.rinwave.sakuro.feature.player.resources.player_subtitles_off
import com.rinwave.sakuro.feature.player.resources.player_subtitles_open_file
import com.rinwave.sakuro.feature.player.resources.player_tracks
import org.jetbrains.compose.resources.stringResource

private const val AUDIO_DELAY_STEP_MS = 50

@Composable
internal fun TracksSheet(
    tracks: List<TrackInfo>,
    audioDelayMs: Int,
    onAudioDelayChange: (Int) -> Unit,
    onExternalSubtitleClick: () -> Unit,
    onTrackSelected: (TrackSelection) -> Unit,
) {
    val audioTracks = tracks.filter { it.type == TrackType.AUDIO }
    val subtitleTracks = tracks.filter { it.type == TrackType.SUBTITLE }

    Surface(
        color = SakuroColors.SurfaceElevated,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        modifier = Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
    ) {
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(vertical = 12.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                stringResource(Res.string.player_tracks),
                style = MaterialTheme.typography.titleMedium,
                color = SakuroColors.TextPrimary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            if (audioTracks.size > 1) {
                TrackSectionTitle(stringResource(Res.string.player_audio_tracks))
                audioTracks.forEachIndexed { index, track ->
                    TrackOptionRow(
                        label = track.displayTrackLabel(index),
                        secondary = track.language,
                        selected = track.selected,
                        onClick = { onTrackSelected(TrackSelection(track.id, TrackType.AUDIO)) },
                    )
                }
            }
            AudioDelayRow(audioDelayMs, onAudioDelayChange)
            TrackSectionTitle(stringResource(Res.string.player_subtitle_tracks))
            if (subtitleTracks.isNotEmpty()) {
                TrackOptionRow(
                    label = stringResource(Res.string.player_subtitles_off),
                    secondary = null,
                    selected = subtitleTracks.none { it.selected },
                    onClick = { onTrackSelected(TrackSelection(null, TrackType.SUBTITLE)) },
                )
                subtitleTracks.forEachIndexed { index, track ->
                    TrackOptionRow(
                        label = track.displayTrackLabel(index),
                        secondary = track.language,
                        selected = track.selected,
                        onClick = { onTrackSelected(TrackSelection(track.id, TrackType.SUBTITLE)) },
                    )
                }
            }
            TrackOptionRow(
                label = stringResource(Res.string.player_subtitles_open_file),
                secondary = null,
                selected = false,
                onClick = onExternalSubtitleClick,
            )
        }
    }
}

@Composable
private fun AudioDelayRow(delayMs: Int, onChange: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(
            stringResource(Res.string.player_audio_delay, formatSignedMs(delayMs)),
            color = SakuroColors.TextPrimary,
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            stringResource(Res.string.player_audio_delay_hint),
            color = SakuroColors.TextMuted,
            style = MaterialTheme.typography.bodySmall,
        )
        Row {
            TextButton(onClick = { onChange(delayMs - AUDIO_DELAY_STEP_MS) }) {
                Text(stringResource(Res.string.player_audio_earlier), color = SakuroColors.TextPrimary)
            }
            TextButton(onClick = { onChange(0) }, enabled = delayMs != 0) {
                Text(stringResource(Res.string.player_audio_reset))
            }
            TextButton(onClick = { onChange(delayMs + AUDIO_DELAY_STEP_MS) }) {
                Text(stringResource(Res.string.player_audio_later), color = SakuroColors.TextPrimary)
            }
        }
    }
}

/** "+150", "−150", "0": the sign says which way the sound moves. */
private fun formatSignedMs(ms: Int): String = when {
    ms > 0 -> "+$ms"
    ms < 0 -> "\u2212${-ms}"
    else -> "0"
}

@Composable
private fun TrackSectionTitle(text: String) {
    Text(
        text = text,
        color = SakuroColors.TextMuted,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    )
}

@Composable
private fun TrackOptionRow(
    label: String,
    secondary: String?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                label,
                color = SakuroColors.TextPrimary,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!secondary.isNullOrBlank()) {
                Text(
                    secondary,
                    color = SakuroColors.TextMuted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected) {
            Icon(Lucide.Check, null, tint = SakuroColors.AccentSakura, modifier = Modifier.size(18.dp))
        }
    }
}

private fun TrackInfo.displayTrackLabel(index: Int): String =
    label.takeIf { it.isNotBlank() } ?: "#${index + 1}"
