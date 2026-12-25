package com.rinwave.sakuro.engine.media3

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.rinwave.sakuro.core.model.MediaSource
import com.rinwave.sakuro.core.model.RemoteMediaReader
import com.rinwave.sakuro.core.model.SubtitlePreferences
import com.rinwave.sakuro.core.player.ExternalSubtitle
import com.rinwave.sakuro.core.player.TrackSelection
import com.rinwave.sakuro.core.player.TrackType
import io.github.peerless2012.ass.media.AssHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream

/** Offsets read on the playback thread, so they exist before the player does. */
internal class TrackDelays {
    @Volatile
    var subtitles = SubtitlePreferences()

    /** Read by [AudioDelaySink]. */
    @Volatile
    var audioUs = 0L
}

/** Subtitle files added to the current item, and the language and delay of all subtitles. */
@OptIn(UnstableApi::class)
@Suppress("LongParameterList")
internal class SubtitleTracks(
    private val context: Context,
    private val player: ExoPlayer,
    private val assHandler: AssHandler?,
    private val delays: TrackDelays,
    private val remoteMedia: RemoteMediaReader?,
    private val scope: CoroutineScope,
    private val currentMedia: () -> MediaSource?,
    /** Sets the item again at a position, without preparing it. */
    private val reopenAt: (MediaSource, Long) -> Unit,
    private val select: (TrackSelection) -> Unit,
) {
    private var pendingId: String? = null
    private val external = mutableListOf<ExternalSubtitle>()

    fun clear() {
        pendingId = null
        external.clear()
    }

    fun configurations(): List<MediaItem.SubtitleConfiguration> =
        external.mapIndexed { i, sub -> sub.toSubtitleConfiguration(i) }

    /** Selects the file added last once its track appears. */
    fun onTracksChanged(tracks: Tracks) {
        pendingId?.let { pending ->
            tracks.groups.forEachIndexed { groupIndex, group ->
                if (group.type != C.TRACK_TYPE_TEXT) return@forEachIndexed
                val index = (0 until group.length).firstOrNull {
                    externalSubtitleIdOf(group.getTrackFormat(it).id) == pending
                }
                if (index != null) {
                    pendingId = null
                    select(TrackSelection("$groupIndex:$index", TrackType.SUBTITLE))
                }
            }
        }
    }

    fun add(subtitles: List<ExternalSubtitle>) {
        val media = currentMedia() ?: return
        if (subtitles.isEmpty()) return
        scope.launch {
            val prepared = subtitles.map { subtitle ->
                // Media3 detects SRT in the parser. libass and other formats still need a UTF-8 copy.
                val mime = subtitleMimeType(subtitle.title, subtitle.uri)
                if (assHandler == null && mime == MimeTypes.APPLICATION_SUBRIP) return@map subtitle
                val utf8 = withContext(Dispatchers.IO) {
                    SubtitleCharset.normalizedCopy(context, subtitle.uri, subtitle.title, ::openSubtitle)
                }
                utf8?.let { subtitle.copy(uri = it) } ?: subtitle
            }
            if (currentMedia() === media) addPrepared(media, prepared)
        }
    }

    private fun openSubtitle(uri: String): InputStream? =
        if (remoteMedia?.canRead(uri) == true) {
            remoteMedia.open(uri).asInputStream()
        } else {
            context.contentResolver.openInputStream(Uri.parse(uri))
        }

    /** One re-prepare for the whole batch; the first subtitle becomes the selected one. */
    private fun addPrepared(media: MediaSource, subtitles: List<ExternalSubtitle>) {
        pendingId = subtitles.first().idFor(external.size)
        external += subtitles
        val resumePosition = player.currentPosition.coerceAtLeast(0)
        val wasPlaying = player.playWhenReady
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .build()
        player.stop()
        reopenAt(media, resumePosition)
        player.prepare()
        player.playWhenReady = wasPlaying
    }

    fun setPreferences(preferences: SubtitlePreferences) {
        val value = preferences.normalized()
        val delayChanged = value.delayMs != delays.subtitles.delayMs
        val languageChanged = value.preferredLanguage != delays.subtitles.preferredLanguage
        delays.subtitles = value
        if (languageChanged) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setPreferredTextLanguage(value.preferredLanguage.ifEmpty { null })
                .build()
        }
        if (delayChanged) refreshDelay()
    }

    private fun refreshDelay() {
        val item = player.currentMediaItem ?: return
        val configs = item.localConfiguration?.subtitleConfigurations.orEmpty()
        val selected = player.currentTracks.isTypeSelected(C.TRACK_TYPE_TEXT)
        val replacement = if (configs.any { usesNativeOffset(it.id) }) {
            val offsetUs = delays.subtitles.delayMs * US_PER_MS
            val updated = configs.map {
                if (usesNativeOffset(it.id)) it.buildUpon().setTimeOffsetUs(offsetUs).build() else it
            }
            item.buildUpon().setSubtitleConfigurations(updated).build()
        } else {
            item
        }
        val overlay = assHandler?.track != null
        val parsedTrack = selected && !overlay
        val paused = !player.playWhenReady && player.playbackState == Player.STATE_READY
        // Parsed cues must be read again on pause. The libass overlay can redraw in place.
        if (parsedTrack && paused && player.isCurrentMediaItemSeekable) {
            player.setMediaItem(replacement, player.currentPosition)
            player.prepare()
            return
        }
        if (replacement !== item) player.replaceMediaItem(player.currentMediaItemIndex, replacement)
        if (overlay) {
            val timeUs = delays.subtitles.subtitlePositionUs(player.currentPosition * US_PER_MS)
            assHandler.videoTimeCallback?.invoke(timeUs)
        } else if (parsedTrack) {
            // Re-read queued cues without stopping audio/video or losing the track override.
            val selection = player.trackSelectionParameters
            player.trackSelectionParameters = selection.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
            player.trackSelectionParameters = selection
        }
    }

    private fun ExternalSubtitle.idFor(index: Int) =
        externalSubtitleId(index, overlay = assHandler != null && subtitleMimeType(title, uri) == MimeTypes.TEXT_SSA)

    private fun ExternalSubtitle.toSubtitleConfiguration(index: Int): MediaItem.SubtitleConfiguration =
        MediaItem.SubtitleConfiguration.Builder(Uri.parse(uri))
            .setId(idFor(index))
            .setTimeOffsetUs(if (usesNativeOffset(idFor(index))) delays.subtitles.delayMs * US_PER_MS else 0L)
            .setMimeType(subtitleMimeType(title, uri))
            .setLabel(title)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()

    private companion object {
        const val US_PER_MS = 1000L
    }
}
