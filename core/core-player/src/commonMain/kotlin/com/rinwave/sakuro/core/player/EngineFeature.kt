package com.rinwave.sakuro.core.player

/**
 * What an engine may lack and the app has to know before offering it. Things the engine reports
 * through [PlayerState] (qualities, live streams, tracks) need no flag: without data there is
 * nothing to show.
 */
enum class EngineFeature {
    /** Sound goes on behind other apps, with a media notification to control it. */
    BACKGROUND_PLAYBACK,

    /** Subtitles follow the size, position and background the user set, not only the delay. */
    SUBTITLE_STYLE,

    /** The unprocessed frame can be shown next to the processed one. */
    UPSCALE_COMPARE,
}
