package com.rinwave.sakuro.home

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.childStack
import com.arkivanov.decompose.router.stack.popTo
import com.arkivanov.decompose.router.stack.pushNew
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.rinwave.sakuro.core.settings.SupportReminders
import com.rinwave.sakuro.core.ui.componentScope
import com.rinwave.sakuro.feature.library.LibraryComponent
import com.rinwave.sakuro.feature.library.LibraryComponentFactory
import com.rinwave.sakuro.feature.library.LibraryOutput
import com.rinwave.sakuro.feature.library.LibraryTab
import com.rinwave.sakuro.feature.network.NetworkComponent
import com.rinwave.sakuro.feature.network.NetworkComponentFactory
import com.rinwave.sakuro.feature.network.NetworkOutput
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.Serializable

/** The top-level sections of the app, in the order the dock shows them. */
enum class HomeSection { Videos, Folders, Network }

/** What the main sections ask the root to do. */
sealed interface HomeOutput {
    data class OpenVideo(
        val uri: String,
        val title: String,
        val headers: Map<String, String> = emptyMap(),
        val resume: Boolean = false,
    ) : HomeOutput

    data object OpenSettings : HomeOutput

    data object OpenSupport : HomeOutput
}

/**
 * Hosts the main sections and is the only place that knows all of them: features report
 * what they show, and the dock is derived from it. Network sits on top of the library,
 * so Back returns to the library tab it was opened from.
 */
class HomeComponent(
    componentContext: ComponentContext,
    private val libraryFactory: LibraryComponentFactory,
    private val networkFactory: NetworkComponentFactory,
    internal val reminders: SupportReminders,
    private val onOutput: (HomeOutput) -> Unit,
) : ComponentContext by componentContext {

    @Serializable
    private sealed interface Config {
        @Serializable
        data object Library : Config

        @Serializable
        data object Network : Config
    }

    sealed interface Child {
        class Library(val component: LibraryComponent) : Child
        class Network(val component: NetworkComponent) : Child
    }

    data class State(val section: HomeSection, val isDockVisible: Boolean = true)

    private val navigation = StackNavigation<Config>()

    val stack: Value<ChildStack<*, Child>> = childStack(
        source = navigation,
        serializer = Config.serializer(),
        initialConfiguration = Config.Library,
        handleBackButton = true,
        childFactory = ::createChild,
    )

    private val activeChild = MutableStateFlow(stack.value.active.instance)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<State> = activeChild.flatMapLatest { it.state() }
        .stateIn(componentScope(), SharingStarted.Eagerly, State(HomeSection.Videos))

    init {
        val subscription = stack.subscribe { activeChild.value = it.active.instance }
        lifecycle.doOnDestroy(subscription::cancel)
    }

    fun openSection(section: HomeSection) = when (section) {
        HomeSection.Videos -> openLibrary(LibraryTab.Videos)
        HomeSection.Folders -> openLibrary(LibraryTab.Folders)
        HomeSection.Network -> navigation.pushNew(Config.Network)
    }

    /** Switches the tab first, so the previous one does not flash while the network closes. */
    private fun openLibrary(tab: LibraryTab) {
        stack.value.items.firstNotNullOf { it.instance as? Child.Library }.component.openTab(tab)
        navigation.popTo(index = 0)
    }

    internal fun openSupport() = onOutput(HomeOutput.OpenSupport)

    private fun Child.state(): Flow<State> = when (this) {
        is Child.Library -> component.tab.map { State(it.section) }
        is Child.Network -> component.isInsideServer.map { State(HomeSection.Network, isDockVisible = !it) }
    }

    private val LibraryTab.section: HomeSection
        get() = when (this) {
            LibraryTab.Videos -> HomeSection.Videos
            LibraryTab.Folders -> HomeSection.Folders
        }

    private fun createChild(config: Config, componentContext: ComponentContext): Child = when (config) {
        Config.Library -> Child.Library(libraryFactory.create(componentContext, ::onLibraryOutput))
        Config.Network -> Child.Network(networkFactory.create(componentContext, ::onNetworkOutput))
    }

    private fun onLibraryOutput(output: LibraryOutput) = when (output) {
        is LibraryOutput.OpenVideo -> onOutput(HomeOutput.OpenVideo(output.uri, output.title, resume = output.resume))
        LibraryOutput.OpenSettings -> onOutput(HomeOutput.OpenSettings)
    }

    private fun onNetworkOutput(output: NetworkOutput) = when (output) {
        is NetworkOutput.OpenVideo -> onOutput(HomeOutput.OpenVideo(output.uri, output.title, output.headers))
    }
}
