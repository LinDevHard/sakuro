package com.rinwave.sakuro

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.video.VideoFrameDecoder
import com.rinwave.sakuro.core.adaptive.AndroidDeviceStatusMonitor
import com.rinwave.sakuro.core.adaptive.DeviceStatusMonitor
import com.rinwave.sakuro.core.detect.CompositeContentClassifier
import com.rinwave.sakuro.core.detect.ContentClassifier
import com.rinwave.sakuro.core.detect.FilenameContentClassifier
import com.rinwave.sakuro.core.detect.FrameContentClassifier
import com.rinwave.sakuro.core.detect.FrameDetectionCache
import com.rinwave.sakuro.core.detect.RetrieverFrameSampler
import com.rinwave.sakuro.core.media.MediaLibrary
import com.rinwave.sakuro.core.media.MediaStoreVideoLibrary
import com.rinwave.sakuro.core.model.EngineType
import com.rinwave.sakuro.core.model.GpuInfo
import com.rinwave.sakuro.core.model.GpuInfoProvider
import com.rinwave.sakuro.core.network.CredentialVault
import com.rinwave.sakuro.core.network.KeystoreCredentialVault
import com.rinwave.sakuro.core.network.NetworkRepository
import com.rinwave.sakuro.core.network.NsdServerDiscovery
import com.rinwave.sakuro.core.network.OpenSubtitles
import com.rinwave.sakuro.core.network.ServerDiscovery
import com.rinwave.sakuro.core.network.SsdpServerDiscovery
import com.rinwave.sakuro.core.network.WifiMulticastGuard
import com.rinwave.sakuro.core.network.networkRepository
import com.rinwave.sakuro.core.network.openSubtitles
import com.rinwave.sakuro.core.player.EngineRegistry
import com.rinwave.sakuro.core.player.MediaCache
import com.rinwave.sakuro.core.settings.SakuroSettings
import com.rinwave.sakuro.core.ui.VideoSurfaceRenderer
import com.rinwave.sakuro.core.upscale.ShaderInspector
import com.rinwave.sakuro.core.upscale.UserShaderStore
import com.rinwave.sakuro.di.AndroidUserShaderStore
import com.rinwave.sakuro.di.VideoSurfaceRenderers
import com.rinwave.sakuro.di.appModules
import com.rinwave.sakuro.engine.media3.DeviceGpu
import com.rinwave.sakuro.engine.media3.Media3EngineFactory
import com.rinwave.sakuro.engine.media3.Media3ShaderInspector
import com.rinwave.sakuro.engine.media3.streamMediaCache
import com.rinwave.sakuro.engine.media3.warmUpStreamNetwork
import com.rinwave.sakuro.ui.Media3SurfaceRenderer
import com.russhwolf.settings.Settings
import com.russhwolf.settings.SharedPreferencesSettings
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.dsl.module
import java.io.File

class SakuroApplication : Application(), SingletonImageLoader.Factory {

    // Without VideoFrameDecoder, Coil cannot pull preview frames from video files.
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(VideoFrameDecoder.Factory()) }
            .build()

    override fun onCreate() {
        super.onCreate()
        // Shader pickers and import need the GPU capabilities; probe them off the main thread.
        DeviceGpu.warmUp()
        val app = this
        startKoin {
            modules(
                appModules(
                    module {
                        single { SakuroSettings(defaultEngine = EngineType.MEDIA3) }
                        single<Settings.Factory> { SharedPreferencesSettings.Factory(app) }
                        single<MediaLibrary> { MediaStoreVideoLibrary(app) }
                        // Media3 first — it is also the fallback when the preference is unavailable.
                        single {
                            EngineRegistry(
                                buildList {
                                    add(
                                        Media3EngineFactory(
                                            app,
                                            remoteMedia = get<NetworkRepository>(),
                                            preferSoftwareAudio = { get<SakuroSettings>().preferSoftwareAudio.value },
                                        ) {
                                            get<SakuroSettings>().assRenderer.value
                                        },
                                    )
                                    addAll(referenceEngineFactories(app))
                                    addAll(sandboxEngineFactories())
                                },
                            )
                        }
                        single<DeviceStatusMonitor> { AndroidDeviceStatusMonitor(app) }
                        // The file name answers instantly, frame analysis follows
                        // and replaces the result with a more confident one.
                        single<ContentClassifier> {
                            CompositeContentClassifier(
                                FilenameContentClassifier(),
                                FrameContentClassifier(RetrieverFrameSampler(app), cache = FrameDetectionCache()),
                            )
                        }
                        single<UserShaderStore> { AndroidUserShaderStore(app) }
                        single<ShaderInspector> { Media3ShaderInspector(app) }
                        single { GpuInfoProvider(::probeGpu) }
                        single<MediaCache> { streamMediaCache(app) }
                        single<CredentialVault> { KeystoreCredentialVault(app) }
                        single<NetworkRepository> { networkRepository(get(), get(), WifiMulticastGuard(app)) }
                        single<OpenSubtitles> { subtitleService(get()) }
                        single<ServerDiscovery> {
                            NsdServerDiscovery(app) + SsdpServerDiscovery(WifiMulticastGuard(app))
                        }
                        // Same order as the engines: Media3 first, then the flavor's reference engines.
                        single<List<VideoSurfaceRenderer>>(VideoSurfaceRenderers) {
                            val media3 = Media3SurfaceRenderer(get<SakuroSettings>().frameRateMatching)
                            listOf(media3) + referenceSurfaceRenderers()
                        }
                    },
                ),
            )
        }
        // The cache's size limit lives in settings; the cache itself is created on first use.
        val koin = GlobalContext.get()
        koin.get<MediaCache>().setLimitBytes(koin.get<SakuroSettings>().streamCacheLimitMb.value * MediaCache.MB)
        // SimpleCache reads its index in the constructor: open it (and the saved bandwidth
        // estimates) on IO before the first stream.
        warmUpStreamNetwork(app, openCache = koin.get<SakuroSettings>().streamCacheLimitMb.value > 0)
    }

    private fun subtitleService(vault: CredentialVault): OpenSubtitles = openSubtitles(
        vault = vault,
        settings = SharedPreferencesSettings(getSharedPreferences("opensubtitles", MODE_PRIVATE)),
        folder = File(cacheDir, "opensubtitles"),
        userAgent = "Sakuro v${packageManager.getPackageInfo(packageName, 0).versionName}",
        legacyKeyFile = File(noBackupFilesDir, "opensubtitles-key"),
    )
}

/** GPU details from the Media3 engine's shader-runtime probe (bench reports). */
private fun probeGpu(): GpuInfo? = DeviceGpu.capabilities?.let {
    GpuInfo(
        renderer = it.renderer,
        vendor = it.vendor,
        glVersion = it.glVersion,
        glesMajor = it.glesMajor,
        glesMinor = it.glesMinor,
        fp16Renderable = it.fp16Renderable,
        compute = it.es31,
    )
}
