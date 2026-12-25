package com.rinwave.sakuro.feature.opensubtitles

import androidx.compose.runtime.Composable

@Composable
public actual fun SubtitleSearchRow(search: SubtitleSearch): Unit = Unit

@Composable
public actual fun SubtitleSearchDialogs(search: SubtitleSearch): Unit = Unit

@Composable
public actual fun openSubtitlesSettings(account: SubtitleAccount): (() -> Unit)? = null
