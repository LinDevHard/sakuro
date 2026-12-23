package com.rinwave.sakuro.feature.settings

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.DelicateDecomposeApi
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.childStack
import com.arkivanov.decompose.router.stack.pop
import com.arkivanov.decompose.router.stack.push
import com.arkivanov.decompose.value.Value
import com.rinwave.sakuro.core.media.LibraryPreferencesStore
import com.rinwave.sakuro.core.player.EngineRegistry
import com.rinwave.sakuro.core.player.MediaCache
import com.rinwave.sakuro.core.settings.SakuroSettings
import com.rinwave.sakuro.core.settings.SupportReminders
import com.rinwave.sakuro.core.ui.AppInfo
import com.rinwave.sakuro.core.upscale.PresetStores
import com.rinwave.sakuro.core.upscale.ShaderInspector
import com.rinwave.sakuro.core.upscale.UserShaderStore
import kotlinx.serialization.Serializable

/**
 * Parent of the settings feature. The root is a menu that lists sections; tapping a
 * section pushes its own screen onto an inner stack (drill-down navigation). Each
 * section is a dedicated Decompose child with its own state and lifecycle.
 */
@Suppress("LongParameterList") // Injected services and navigation callbacks.
public class SettingsComponent internal constructor(
    componentContext: ComponentContext,
    private val settings: SakuroSettings,
    private val engineRegistry: EngineRegistry,
    private val presetStores: PresetStores,
    private val userShaderStore: UserShaderStore,
    private val shaderInspector: ShaderInspector,
    private val mediaCache: MediaCache,
    private val library: LibraryPreferencesStore,
    private val onOutput: (SettingsOutput) -> Unit,
) : ComponentContext by componentContext {

    internal val onBack: () -> Unit = { onOutput(SettingsOutput.Back) }

    @Serializable
    private sealed interface Config {
        @Serializable
        data object Menu : Config

        @Serializable
        data object Library : Config

        @Serializable
        data object Playback : Config

        @Serializable
        data object Upscale : Config

        @Serializable
        data object Controls : Config

        @Serializable
        data object Advanced : Config

        @Serializable
        data object About : Config

        @Serializable
        data object Support : Config
    }

    internal sealed interface Child {
        class Menu(val component: SettingsMenuComponent) : Child
        class Library(val store: LibraryPreferencesStore) : Child
        class Playback(val component: PlaybackSettingsComponent) : Child
        class Upscale(val component: UpscaleSettingsComponent) : Child
        class Controls(val component: ControlsSettingsComponent) : Child
        class Advanced(val component: AdvancedSettingsComponent) : Child
        class Support(val reminders: SupportReminders) : Child
        class About(val component: AboutSettingsComponent) : Child
    }

    private val navigation = StackNavigation<Config>()

    internal val stack: Value<ChildStack<*, Child>> = childStack(
        source = navigation,
        serializer = Config.serializer(),
        initialConfiguration = Config.Menu,
        handleBackButton = true,
        childFactory = ::createChild,
    )

    @OptIn(DelicateDecomposeApi::class)
    private fun createChild(config: Config, componentContext: ComponentContext): Child = when (config) {
        is Config.Menu -> Child.Menu(
            SettingsMenuComponent(
                componentContext = componentContext,
                version = AppInfo.VERSION,
                onBack = onBack,
                onOpenLibrary = { navigation.push(Config.Library) },
                onOpenPlayback = { navigation.push(Config.Playback) },
                onOpenUpscale = { navigation.push(Config.Upscale) },
                onOpenControls = { navigation.push(Config.Controls) },
                onOpenAdvanced = { navigation.push(Config.Advanced) },
                onOpenAbout = { navigation.push(Config.About) },
            ),
        )

        is Config.Library -> Child.Library(library)
        is Config.Playback -> Child.Playback(
            PlaybackSettingsComponent(componentContext, settings, engineRegistry, mediaCache),
        )
        is Config.Upscale ->
            Child.Upscale(
                UpscaleSettingsComponent(
                    componentContext = componentContext,
                    settings = settings,
                    presetStores = presetStores,
                    userShaderStore = userShaderStore,
                    shaderInspector = shaderInspector,
                ),
            )
        is Config.Controls -> Child.Controls(ControlsSettingsComponent(componentContext, settings))
        is Config.Advanced -> Child.Advanced(
            AdvancedSettingsComponent(
                componentContext = componentContext,
                settings = settings,
                onOpenBench = { onOutput(SettingsOutput.OpenBench) },
            ),
        )

        is Config.About -> Child.About(
            AboutSettingsComponent(componentContext, ::openSupport),
        )
        is Config.Support -> Child.Support(settings.supportReminders)
    }

    @OptIn(DelicateDecomposeApi::class)
    public fun openSupport() {
        navigation.push(Config.Support)
    }

    internal fun pop() {
        navigation.pop()
    }
}
