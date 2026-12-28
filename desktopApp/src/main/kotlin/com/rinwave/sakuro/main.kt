package com.rinwave.sakuro

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.extensions.compose.lifecycle.LifecycleController
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.rinwave.sakuro.core.adaptive.DeviceStatusMonitor
import com.rinwave.sakuro.core.adaptive.StaticDeviceStatusMonitor
import com.rinwave.sakuro.core.detect.CompositeContentClassifier
import com.rinwave.sakuro.core.detect.ContentClassifier
import com.rinwave.sakuro.core.detect.FfmpegFrameSampler
import com.rinwave.sakuro.core.detect.FilenameContentClassifier
import com.rinwave.sakuro.core.detect.FrameContentClassifier
import com.rinwave.sakuro.core.detect.FrameDetectionCache
import com.rinwave.sakuro.core.media.MediaLibrary
import com.rinwave.sakuro.core.media.SampleVideoLibrary
import com.rinwave.sakuro.core.model.EngineType
import com.rinwave.sakuro.core.model.GpuInfoProvider
import com.rinwave.sakuro.core.network.CredentialVault
import com.rinwave.sakuro.core.network.InMemoryCredentialVault
import com.rinwave.sakuro.core.network.NetworkRepository
import com.rinwave.sakuro.core.network.OpenSubtitles
import com.rinwave.sakuro.core.network.ServerDiscovery
import com.rinwave.sakuro.core.network.SsdpServerDiscovery
import com.rinwave.sakuro.core.network.networkRepository
import com.rinwave.sakuro.core.network.openSubtitles
import com.rinwave.sakuro.core.player.EngineRegistry
import com.rinwave.sakuro.core.player.MediaCache
import com.rinwave.sakuro.core.player.NoMediaCache
import com.rinwave.sakuro.core.settings.SakuroSettings
import com.rinwave.sakuro.core.ui.VideoSurfaceRenderer
import com.rinwave.sakuro.core.upscale.NoopShaderInspector
import com.rinwave.sakuro.core.upscale.NoopUserShaderStore
import com.rinwave.sakuro.core.upscale.ShaderInspector
import com.rinwave.sakuro.core.upscale.UserShaderStore
import com.rinwave.sakuro.di.VideoSurfaceRenderers
import com.rinwave.sakuro.di.appModules
import com.rinwave.sakuro.engine.fake.FakeEngineFactory
import com.rinwave.sakuro.navigation.RootComponent
import com.russhwolf.settings.PreferencesSettings
import com.russhwolf.settings.Settings
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.dsl.module
import java.io.File
import java.util.prefs.Preferences
import javax.swing.SwingUtilities

/** The graph requires it, but the subtitle search has no desktop screens yet. */
private fun subtitleService(vault: CredentialVault): OpenSubtitles = openSubtitles(
    vault = vault,
    settings = PreferencesSettings(Preferences.userRoot().node("com.rinwave.sakuro.opensubtitles")),
    folder = File(System.getProperty("java.io.tmpdir"), "sakuro-subtitles"),
    userAgent = "Sakuro",
)

/**
 * Desktop target — a sandbox for fast UI iteration (docs/architecture.md §3.2):
 * there is no real playback, the engine is FakePlayerEngine.
 */
fun main() {
    startKoin {
        modules(
            appModules(
                module {
                    single { SakuroSettings(defaultEngine = EngineType.FAKE) }
                    single<Settings.Factory> { PreferencesSettings.Factory() }
                    single<MediaLibrary> { SampleVideoLibrary() }
                    single { EngineRegistry(listOf(FakeEngineFactory())) }
                    single<DeviceStatusMonitor> { StaticDeviceStatusMonitor() }
                    // As on Android: the file name answers immediately, frames (system
                    // ffmpeg, if present) replace the result with a more confident one.
                    single<ContentClassifier> {
                        CompositeContentClassifier(
                            FilenameContentClassifier(),
                            FrameContentClassifier(FfmpegFrameSampler(), cache = FrameDetectionCache()),
                        )
                    }
                    single<UserShaderStore> { NoopUserShaderStore() }
                    single<ShaderInspector> { NoopShaderInspector() }
                    single { GpuInfoProvider { null } }
                    single<MediaCache> { NoMediaCache() }
                    single<CredentialVault> { InMemoryCredentialVault() }
                    single<NetworkRepository> { networkRepository(get(), get()) }
                    single<OpenSubtitles> { subtitleService(get()) }
                    single<ServerDiscovery> { SsdpServerDiscovery() }
                    // No renderers: the fake engine falls back to the synthetic surface.
                    single<List<VideoSurfaceRenderer>>(VideoSurfaceRenderers) { emptyList() }
                },
            ),
        )
    }

    val lifecycle = LifecycleRegistry()
    // Decompose components must be created on the UI thread, like everything that
    // touches their lifecycle and navigation afterwards.
    val root = onUiThread {
        RootComponent(
            componentContext = DefaultComponentContext(lifecycle),
            factories = GlobalContext.get().get(),
        )
    }

    application {
        val windowState = rememberWindowState(width = 1100.dp, height = 760.dp)
        LifecycleController(lifecycle, windowState)
        Window(
            onCloseRequest = ::exitApplication,
            state = windowState,
            title = "Sakuro",
        ) {
            val fullscreen = remember(windowState) { PlayerFullscreen(windowState) }
            DisposableEffect(root, fullscreen) {
                val subscription = root.stack.subscribe {
                    if (it.active.instance !is RootComponent.Child.Player) fullscreen.exit()
                }
                onDispose { subscription.cancel() }
            }
            App(
                root,
                onToggleFullscreen = fullscreen::toggle,
                onExitFullscreen = if (windowState.placement == WindowPlacement.Fullscreen) fullscreen::exit else null,
            )
        }
    }
}

private class PlayerFullscreen(private val window: WindowState) {
    private var previousPlacement = WindowPlacement.Floating

    fun toggle() {
        if (window.placement == WindowPlacement.Fullscreen) {
            exit()
        } else {
            previousPlacement = window.placement
            window.placement = WindowPlacement.Fullscreen
        }
    }

    fun exit() {
        if (window.placement == WindowPlacement.Fullscreen) window.placement = previousPlacement
    }
}

/** Runs [block] on the Swing event dispatch thread and returns its result. */
private fun <T> onUiThread(block: () -> T): T {
    if (SwingUtilities.isEventDispatchThread()) return block()
    var result: Result<T>? = null
    SwingUtilities.invokeAndWait { result = runCatching(block) }
    return checkNotNull(result).getOrThrow()
}
