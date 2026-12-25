package com.rinwave.sakuro.feature.opensubtitles

import androidx.compose.runtime.Composable

/** Opens the search from the player's subtitle panel. */
@Composable
public expect fun SubtitleSearchRow(search: SubtitleSearch)

/** The search and its settings; they outlive the panel they were opened from. */
@Composable
public expect fun SubtitleSearchDialogs(search: SubtitleSearch)

/** Shows the OpenSubtitles settings while they are open. Returns how to open them, null where unsupported. */
@Composable
public expect fun openSubtitlesSettings(account: SubtitleAccount): (() -> Unit)?
