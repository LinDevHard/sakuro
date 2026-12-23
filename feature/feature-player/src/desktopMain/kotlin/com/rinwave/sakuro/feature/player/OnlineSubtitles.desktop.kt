package com.rinwave.sakuro.feature.player

import androidx.compose.runtime.Composable

@Composable
internal actual fun OnlineSubtitles(component: PlayerComponent) = Unit

@Composable
public actual fun rememberOpenSubtitlesSettings(): (() -> Unit)? = null
