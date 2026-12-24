package com.rinwave.sakuro.feature.network

import com.arkivanov.decompose.ComponentContext
import com.rinwave.sakuro.core.media.PlaybackHistoryStore
import com.rinwave.sakuro.core.network.NetworkRepository
import com.rinwave.sakuro.core.network.ServerDiscovery
import com.rinwave.sakuro.core.ui.HomeSection
import org.koin.core.module.Module
import org.koin.dsl.module

/** What the network section asks its host to do; the host owns navigation. */
public sealed interface NetworkOutput {
    public data class OpenVideo(
        val uri: String,
        val title: String,
        /** Request headers for a stream link (User-Agent, Referer, Cookie). */
        val headers: Map<String, String> = emptyMap(),
    ) : NetworkOutput

    /** The dock was used to leave the network for another section. */
    public data class OpenSection(val section: HomeSection) : NetworkOutput
}

/** Creates [NetworkComponent]s; the only way to build one outside this module. */
public fun interface NetworkComponentFactory {
    public fun create(context: ComponentContext, onOutput: (NetworkOutput) -> Unit): NetworkComponent
}

public fun NetworkComponentFactory(
    repository: NetworkRepository,
    discovery: ServerDiscovery,
    history: PlaybackHistoryStore,
): NetworkComponentFactory = NetworkComponentFactory { context, onOutput ->
    NetworkComponent(context, repository, discovery, history, onOutput)
}

/** Registers [NetworkComponentFactory]; platform modules provide the repository and discovery. */
public val networkFeatureModule: Module = module {
    single { NetworkComponentFactory(get(), get(), get()) }
}
