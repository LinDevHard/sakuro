package com.rinwave.sakuro.di

import com.rinwave.sakuro.core.adaptive.DeviceStatusMonitor
import com.rinwave.sakuro.core.adaptive.StaticDeviceStatusMonitor
import com.rinwave.sakuro.core.detect.ContentClassifier
import com.rinwave.sakuro.core.detect.FilenameContentClassifier
import com.rinwave.sakuro.core.media.MediaLibrary
import com.rinwave.sakuro.core.media.SampleVideoLibrary
import com.rinwave.sakuro.core.model.EngineType
import com.rinwave.sakuro.core.model.GpuInfoProvider
import com.rinwave.sakuro.core.network.InMemoryCredentialVault
import com.rinwave.sakuro.core.network.NetworkRepository
import com.rinwave.sakuro.core.network.OpenSubtitles
import com.rinwave.sakuro.core.network.ServerDiscovery
import com.rinwave.sakuro.core.network.networkRepository
import com.rinwave.sakuro.core.network.openSubtitles
import com.rinwave.sakuro.core.player.EngineFeature
import com.rinwave.sakuro.core.player.EngineRegistry
import com.rinwave.sakuro.core.player.MediaCache
import com.rinwave.sakuro.core.player.NoMediaCache
import com.rinwave.sakuro.core.player.PlayerEngine
import com.rinwave.sakuro.core.player.PlayerEngineFactory
import com.rinwave.sakuro.core.settings.SakuroSettings
import com.rinwave.sakuro.core.ui.VideoSurfaceRenderer
import com.rinwave.sakuro.core.upscale.NoopShaderInspector
import com.rinwave.sakuro.core.upscale.NoopUserShaderStore
import com.rinwave.sakuro.core.upscale.ShaderInspector
import com.rinwave.sakuro.core.upscale.UserShaderStore
import com.russhwolf.settings.MapSettings
import com.russhwolf.settings.Settings
import org.koin.core.module.Module
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import java.io.File
import kotlin.test.Test
import kotlin.test.assertNotNull

/**
 * The DI graph is assembled at app start; a feature asking for something no
 * platform module provides would only crash there. This resolves the whole
 * graph with a platform module that provides exactly the documented contract.
 */
class AppModulesTest {

    /** Registry contents are irrelevant here; the factory is never invoked. */
    private object UnusedEngineFactory : PlayerEngineFactory {
        override val type = EngineType.FAKE
        override val features = emptySet<EngineFeature>()
        override fun create(): PlayerEngine = error("not used")
    }

    private object InMemorySettings : Settings.Factory {
        override fun create(name: String?): Settings = MapSettings()
    }

    private val platform: Module = module {
        single { SakuroSettings(defaultEngine = EngineType.FAKE) }
        single<Settings.Factory> { InMemorySettings }
        single<MediaLibrary> { SampleVideoLibrary() }
        single { EngineRegistry(listOf(UnusedEngineFactory)) }
        single<DeviceStatusMonitor> { StaticDeviceStatusMonitor() }
        single<ContentClassifier> { FilenameContentClassifier() }
        single<UserShaderStore> { NoopUserShaderStore() }
        single<ShaderInspector> { NoopShaderInspector() }
        single { GpuInfoProvider { null } }
        single<MediaCache> { NoMediaCache() }
        single<NetworkRepository> { networkRepository(get(), InMemoryCredentialVault()) }
        single<ServerDiscovery> { ServerDiscovery.None }
        single<OpenSubtitles> { openSubtitles(InMemoryCredentialVault(), MapSettings(), File("unused"), "test") }
        single<List<VideoSurfaceRenderer>>(VideoSurfaceRenderers) { emptyList() }
    }

    @Test
    fun resolvesEveryFeatureFactoryFromTheDocumentedPlatformContract() {
        val koin = koinApplication { modules(appModules(platform)) }.koin

        val factories = koin.get<RootFactories>()

        assertNotNull(factories.library)
        assertNotNull(factories.network)
        assertNotNull(factories.player)
        assertNotNull(factories.settings)
        assertNotNull(factories.bench)
    }
}
