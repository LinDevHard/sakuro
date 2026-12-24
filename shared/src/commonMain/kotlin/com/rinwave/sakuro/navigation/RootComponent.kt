package com.rinwave.sakuro.navigation

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.DelicateDecomposeApi
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.childStack
import com.arkivanov.decompose.router.stack.pop
import com.arkivanov.decompose.router.stack.popWhile
import com.arkivanov.decompose.router.stack.push
import com.arkivanov.decompose.router.stack.pushNew
import com.arkivanov.decompose.router.stack.replaceCurrent
import com.arkivanov.decompose.value.Value
import com.rinwave.sakuro.core.model.MediaSource
import com.rinwave.sakuro.core.model.StreamFormat
import com.rinwave.sakuro.di.RootFactories
import com.rinwave.sakuro.feature.bench.BenchComponent
import com.rinwave.sakuro.feature.bench.BenchOutput
import com.rinwave.sakuro.feature.library.LibraryComponent
import com.rinwave.sakuro.feature.library.LibraryOutput
import com.rinwave.sakuro.feature.network.NetworkComponent
import com.rinwave.sakuro.feature.network.NetworkOutput
import com.rinwave.sakuro.feature.player.PlayerComponent
import com.rinwave.sakuro.feature.player.PlayerOutput
import com.rinwave.sakuro.feature.settings.SettingsComponent
import com.rinwave.sakuro.feature.settings.SettingsOutput
import kotlinx.serialization.Serializable

/** The Decompose navigation root: Library ↔ Network ↔ Player / Settings. */
class RootComponent(
    componentContext: ComponentContext,
    private val factories: RootFactories,
) : ComponentContext by componentContext {

    @Serializable
    private sealed interface Config {
        @Serializable
        data object Library : Config

        @Serializable
        data class Player(
            val uri: String,
            val title: String,
            val headers: Map<String, String> = emptyMap(),
            val reopenCount: Int = 0,
            val streamFormat: StreamFormat? = null,
        ) : Config

        @Serializable
        data object Network : Config

        @Serializable
        data object Settings : Config

        @Serializable
        data object Bench : Config
    }

    sealed interface Child {
        class Library(val component: LibraryComponent) : Child
        class Player(val component: PlayerComponent) : Child
        class Network(val component: NetworkComponent) : Child
        class Settings(val component: SettingsComponent) : Child
        class Bench(val component: BenchComponent) : Child

        /** Sections of the dock, which replace one another in place. */
        val isHome: Boolean get() = this is Library || this is Network
    }

    internal val reminders = factories.preferences.supportReminders

    @OptIn(DelicateDecomposeApi::class)
    internal fun openSupport() {
        if (stack.value.active.instance !is Child.Library) return
        navigation.push(Config.Settings) {
            (stack.value.active.instance as? Child.Settings)?.component?.openSupport()
        }
    }

    private val navigation = StackNavigation<Config>()

    val stack: Value<ChildStack<*, Child>> = childStack(
        source = navigation,
        serializer = Config.serializer(),
        initialConfiguration = Config.Library,
        handleBackButton = true,
        childFactory = ::createChild,
    )

    /** Entry point shared by the library, external intents and folder navigation. */
    fun openVideo(
        uri: String,
        title: String,
        headers: Map<String, String> = emptyMap(),
        streamFormat: StreamFormat? = null,
    ) {
        val config = Config.Player(uri, title, headers, streamFormat = streamFormat)
        val current = stack.value.active.instance
        if (current is Child.Player) {
            val media = current.component.media
            if (media.uri != uri || media.headers != headers || media.streamFormat != streamFormat) {
                navigation.replaceCurrent(config)
            }
        } else {
            navigation.push(config)
        }
    }

    private fun createChild(config: Config, componentContext: ComponentContext): Child = when (config) {
        is Config.Library -> libraryChild(componentContext)
        is Config.Player -> playerChild(config, componentContext)
        is Config.Network -> networkChild(componentContext)
        is Config.Settings -> settingsChild(componentContext)
        is Config.Bench -> benchChild(componentContext)
    }

    private fun libraryChild(componentContext: ComponentContext): Child = Child.Library(
        factories.library.create(componentContext) { output ->
            when (output) {
                is LibraryOutput.OpenVideo -> openVideo(output.uri, output.title)
                LibraryOutput.OpenNetwork -> navigation.pushNew(Config.Network)
                LibraryOutput.OpenSettings -> navigation.push(Config.Settings)
            }
        },
    )

    private fun playerChild(config: Config.Player, componentContext: ComponentContext): Child = Child.Player(
        factories.player.create(
            componentContext,
            MediaSource(config.uri, config.title, config.headers, config.streamFormat),
        ) { output ->
            when (output) {
                is PlayerOutput.OpenVideo -> {
                    if (output.reselected && output.uri == config.uri) {
                        navigation.replaceCurrent(
                            config.copy(title = output.title, reopenCount = config.reopenCount + 1),
                        )
                    } else {
                        openVideo(output.uri, output.title)
                    }
                }
                PlayerOutput.Finished -> navigation.pop()
            }
        },
    )

    private fun networkChild(componentContext: ComponentContext): Child = Child.Network(
        factories.network.create(componentContext) { output ->
            when (output) {
                is NetworkOutput.OpenVideo -> openVideo(output.uri, output.title, output.headers)
                is NetworkOutput.OpenSection -> navigation.popWhile({ it !is Config.Library }) {
                    (stack.value.active.instance as? Child.Library)?.component?.openSection(output.section)
                }
            }
        },
    )

    private fun settingsChild(componentContext: ComponentContext): Child = Child.Settings(
        factories.settings.create(componentContext) { output ->
            when (output) {
                SettingsOutput.Back -> navigation.pop()
                SettingsOutput.OpenBench -> navigation.push(Config.Bench)
            }
        },
    )

    private fun benchChild(componentContext: ComponentContext): Child = Child.Bench(
        factories.bench.create(componentContext) { output ->
            when (output) {
                BenchOutput.Back -> navigation.pop()
            }
        },
    )
}
