package com.rinwave.sakuro.navigation

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.childStack
import com.arkivanov.decompose.router.stack.pop
import com.arkivanov.decompose.router.stack.pushNew
import com.arkivanov.decompose.router.stack.replaceCurrent
import com.arkivanov.decompose.value.Value
import com.rinwave.sakuro.core.model.MediaSource
import com.rinwave.sakuro.core.model.StreamFormat
import com.rinwave.sakuro.di.RootFactories
import com.rinwave.sakuro.feature.bench.BenchComponent
import com.rinwave.sakuro.feature.bench.BenchOutput
import com.rinwave.sakuro.feature.opensubtitles.SubtitleAccount
import com.rinwave.sakuro.feature.opensubtitles.SubtitleSearch
import com.rinwave.sakuro.feature.player.PlayerComponent
import com.rinwave.sakuro.feature.player.PlayerOutput
import com.rinwave.sakuro.feature.settings.SettingsComponent
import com.rinwave.sakuro.feature.settings.SettingsOutput
import com.rinwave.sakuro.home.HomeComponent
import com.rinwave.sakuro.home.HomeOutput
import kotlinx.serialization.Serializable

/** The Decompose navigation root: Home ↔ Player / Settings. */
class RootComponent(
    componentContext: ComponentContext,
    private val factories: RootFactories,
) : ComponentContext by componentContext {

    @Serializable
    private sealed interface Config {
        @Serializable
        data object Home : Config

        @Serializable
        data class Player(
            val uri: String,
            val title: String,
            val headers: Map<String, String> = emptyMap(),
            val reopenCount: Int = 0,
            val streamFormat: StreamFormat? = null,
            /** Go on from the saved position without asking. */
            val resume: Boolean = false,
        ) : Config

        @Serializable
        data object Settings : Config

        @Serializable
        data object Bench : Config
    }

    sealed interface Child {
        class Home(val component: HomeComponent) : Child
        class Player(val component: PlayerComponent, val subtitles: SubtitleSearch) : Child
        class Settings(val component: SettingsComponent) : Child
        class Bench(val component: BenchComponent) : Child
    }

    /** OpenSubtitles settings, opened from the settings menu. */
    val subtitleAccount: SubtitleAccount = factories.openSubtitles.account(this)

    private fun openSupport() {
        if (stack.value.active.instance !is Child.Home) return
        navigation.pushNew(Config.Settings) {
            (stack.value.active.instance as? Child.Settings)?.component?.openSupport()
        }
    }

    private val navigation = StackNavigation<Config>()

    val stack: Value<ChildStack<*, Child>> = childStack(
        source = navigation,
        serializer = Config.serializer(),
        initialConfiguration = Config.Home,
        // The stack before Home had other configurations; its saved state must not be restored here.
        key = "RootStack",
        handleBackButton = true,
        childFactory = ::createChild,
    )

    internal fun pop() = navigation.pop()

    /** Entry point shared by the library, external intents and folder navigation. */
    fun openVideo(
        uri: String,
        title: String,
        headers: Map<String, String> = emptyMap(),
        streamFormat: StreamFormat? = null,
        resume: Boolean = false,
    ) {
        val config = Config.Player(uri, title, headers, streamFormat = streamFormat, resume = resume)
        val current = stack.value.active.instance
        if (current is Child.Player) {
            val media = current.component.media
            if (media.uri != uri || media.headers != headers || media.streamFormat != streamFormat) {
                navigation.replaceCurrent(config)
            }
        } else {
            navigation.pushNew(config)
        }
    }

    private fun createChild(config: Config, componentContext: ComponentContext): Child = when (config) {
        is Config.Home -> homeChild(componentContext)
        is Config.Player -> playerChild(config, componentContext)
        is Config.Settings -> settingsChild(componentContext)
        is Config.Bench -> benchChild(componentContext)
    }

    private fun homeChild(componentContext: ComponentContext): Child = Child.Home(
        HomeComponent(
            componentContext,
            factories.library,
            factories.network,
            factories.preferences.supportReminders,
        ) { output ->
            when (output) {
                is HomeOutput.OpenVideo -> openVideo(output.uri, output.title, output.headers, resume = output.resume)
                HomeOutput.OpenSettings -> navigation.pushNew(Config.Settings)
                HomeOutput.OpenSupport -> openSupport()
            }
        },
    )

    private fun playerChild(config: Config.Player, componentContext: ComponentContext): Child {
        val media = MediaSource(config.uri, config.title, config.headers, config.streamFormat)
        val player = factories.player.create(componentContext, media, config.resume) { output ->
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
        }
        val subtitles = factories.openSubtitles.search(componentContext, media) { file ->
            player.attachSubtitle(file.uri, file.title)
        }
        return Child.Player(player, subtitles)
    }

    private fun settingsChild(componentContext: ComponentContext): Child = Child.Settings(
        factories.settings.create(componentContext) { output ->
            when (output) {
                SettingsOutput.Back -> navigation.pop()
                SettingsOutput.OpenBench -> navigation.pushNew(Config.Bench)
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
