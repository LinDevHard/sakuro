package com.rinwave.sakuro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.stack.Children
import com.arkivanov.decompose.extensions.compose.stack.animation.fade
import com.arkivanov.decompose.extensions.compose.stack.animation.predictiveback.predictiveBackAnimation
import com.arkivanov.decompose.extensions.compose.stack.animation.stackAnimation
import com.rinwave.sakuro.core.designsystem.SakuroTheme
import com.rinwave.sakuro.core.ui.LocalVideoSurfaceRenderers
import com.rinwave.sakuro.core.ui.VideoSurfaceRenderer
import com.rinwave.sakuro.feature.bench.BenchScreen
import com.rinwave.sakuro.feature.opensubtitles.SubtitleSearchDialogs
import com.rinwave.sakuro.feature.opensubtitles.SubtitleSearchRow
import com.rinwave.sakuro.feature.opensubtitles.openSubtitlesSettings
import com.rinwave.sakuro.feature.player.PlayerScreen
import com.rinwave.sakuro.feature.settings.SettingsScreen
import com.rinwave.sakuro.home.HomeScreen
import com.rinwave.sakuro.navigation.RootComponent

@Composable
fun App(
    root: RootComponent,
    videoSurfaceRenderers: List<VideoSurfaceRenderer> = emptyList(),
    onToggleFullscreen: (() -> Unit)? = null,
    onExitFullscreen: (() -> Unit)? = null,
) {
    CompositionLocalProvider(LocalVideoSurfaceRenderers provides videoSurfaceRenderers) {
        AppContent(root, onToggleFullscreen, onExitFullscreen)
    }
}

@OptIn(ExperimentalDecomposeApi::class) // the back gesture animation
@Composable
private fun AppContent(
    root: RootComponent,
    onToggleFullscreen: (() -> Unit)?,
    onExitFullscreen: (() -> Unit)?,
) {
    SakuroTheme {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Children(
                stack = root.stack,
                animation = predictiveBackAnimation(
                    backHandler = root.backHandler,
                    fallbackAnimation = stackAnimation(fade()),
                    onBack = root::pop,
                ),
            ) { child ->
                when (val instance = child.instance) {
                    is RootComponent.Child.Home -> HomeScreen(instance.component)
                    is RootComponent.Child.Player -> PlayerScreen(
                        instance.component,
                        onToggleFullscreen,
                        onExitFullscreen,
                        subtitleSearch = { SubtitleSearchRow(instance.subtitles) },
                        dialogs = { SubtitleSearchDialogs(instance.subtitles) },
                    )
                    is RootComponent.Child.Settings -> SettingsScreen(
                        instance.component,
                        onOpenSubtitles = openSubtitlesSettings(root.subtitleAccount),
                    )
                    is RootComponent.Child.Bench -> BenchScreen(instance.component)
                }
            }
        }
    }
}
