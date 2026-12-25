package com.rinwave.sakuro.core.media

import com.rinwave.sakuro.core.model.VideoFileName

/**
 * The title for lists: the file name without its video extension. Playback keeps using
 * [VideoItem.title], because content detection and subtitle matching read the file name.
 */
val VideoItem.displayTitle: String get() = VideoFileName.title(title)
