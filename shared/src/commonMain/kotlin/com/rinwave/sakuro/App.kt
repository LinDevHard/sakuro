package com.rinwave.sakuro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.arkivanov.decompose.extensions.compose.stack.Children
import com.arkivanov.decompose.extensions.compose.stack.animation.fade
import com.arkivanov.decompose.extensions.compose.stack.animation.stackAnimation
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.rinwave.sakuro.core.designsystem.SakuroTheme
import com.rinwave.sakuro.core.ui.LocalVideoSurfaceRenderers
import com.rinwave.sakuro.core.ui.VideoSurfaceRenderer
import com.rinwave.sakuro.feature.bench.BenchScreen
import com.rinwave.sakuro.feature.library.LibraryScreen
import com.rinwave.sakuro.feature.network.NetworkScreen
import com.rinwave.sakuro.feature.player.PlayerScreen
import com.rinwave.sakuro.feature.player.rememberOpenSubtitlesSettings
import com.rinwave.sakuro.feature.settings.SettingsScreen
import com.rinwave.sakuro.feature.settings.SupportInvitation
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

@Composable
private fun AppContent(
    root: RootComponent,
    onToggleFullscreen: (() -> Unit)?,
    onExitFullscreen: (() -> Unit)?,
) {
    SakuroTheme {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            val stack by root.stack.subscribeAsState()
            if (stack.active.instance is RootComponent.Child.Library) {
                SupportInvitation(root.reminders, root::openSupport)
            }
            Children(
                stack = root.stack,
                // Both sections draw the same dock; a cross-fade would make it blink.
                animation = stackAnimation { child, other, _ ->
                    if (child.instance.isHome && other.instance.isHome) null else fade()
                },
            ) { child ->
                when (val instance = child.instance) {
                    is RootComponent.Child.Library -> LibraryScreen(instance.component)
                    is RootComponent.Child.Network -> NetworkScreen(instance.component)
                    is RootComponent.Child.Player -> PlayerScreen(
                        instance.component,
                        onToggleFullscreen,
                        onExitFullscreen,
                    )
                    is RootComponent.Child.Settings -> SettingsScreen(
                        instance.component,
                        onOpenSubtitles = rememberOpenSubtitlesSettings(),
                    )
                    is RootComponent.Child.Bench -> BenchScreen(instance.component)
                }
            }
        }
    }
}
