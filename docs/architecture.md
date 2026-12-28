# Sakuro Architecture And Stack

> Project: **Sakuro** (`com.rinwave.sakuro`)
> Updated: 2026-12-10
> Status: current architecture, with future work called out explicitly.
> Related: [design.md](product/design.md), [features.md](product/features.md), [brand.md](product/brand.md).

---

## 1. Recorded Decisions

| Area | Decision |
|---|---|
| Name | **Sakuro** |
| Package / namespace | **`com.rinwave.sakuro`**; modules use `com.rinwave.sakuro.*` |
| Platform / stack | **Kotlin Multiplatform (KMP)** with shared code and shared UI |
| Targets | **Android** as product, **Desktop/JVM** as UI sandbox, **iOS** after the Android pipeline stabilizes |
| UI | **Compose Multiplatform** across targets and engines |
| Navigation / components | **Decompose** for component-based navigation and lifecycle |
| DI | **Koin** multiplatform |
| Images / previews | **Coil 3** for Compose Multiplatform |
| Build | Gradle convention plugins in `:build-logic`, plus version catalog |
| Code quality | **detekt** + **ktlint** through convention plugins and CI |
| Adaptivity | Compose layouts and insets; broader window-size-class navigation remains a design goal |
| Platform base | **AndroidX**: Media3, lifecycle, core-ktx, etc. |
| Playback engine | **Media3 (ExoPlayer)** is the product runtime |
| Reference engine | **libmpv** is a developer/reference tool for shader comparison, capture, and parity testing |
| Abstraction | A single `PlayerEngine` interface keeps Media3, fake, and reference implementations testable |
| Upscaling | mpv-compatible shader families are evaluated with libmpv and ported into Media3 GLSL ES / `GlEffect` runtimes |
| Flavors | `foss` for F-Droid/product builds and `full` for developer/reference builds with libmpv |
| Distribution | F-Droid, GitHub Releases and Google Play use the Media3-only `foss` graph |
| License | GPL-3.0-only for this repository and its distributed app; `full` additionally links libmpv |
| Playback scope | Local media plus direct non-DRM network links (HLS, DASH, progressive http(s)); no DRM |
| Design | Premium media-player UI, strong typography, Lucide icons |

ExoPlayer is the player inside Media3, not a separate engine. "Product runtime" means Media3/ExoPlayer; libmpv is kept as a reference implementation and benchmark harness, not as the primary user-facing path.

## 2. Engine Strategy

The app focuses on Media3 because it is the Android-native runtime that best fits product UX, platform integration, and long-term maintainability. Shader work should start from proven mpv user shaders when useful, but the finished feature belongs in Media3.

- **Media3 (ExoPlayer)** is the product engine. It owns playback UX, user-facing upscale presets, adaptive control, debug stats, and release-readiness work. mpv shader ideas are ported here through `setVideoEffects()` and custom `GlEffect` / `GlShaderProgram` code.
- **libmpv** is the developer/reference engine. It can load upstream `.glsl` shaders out of the box, generate reference captures, compare quality and performance, and validate whether a Media3 port matches the expected mpv output. It should not drive product architecture or settings UX unless there is an explicit debug build need.

A shared `PlayerEngine` interface remains useful for tests and tooling, but the normal Android app should feel like a single Media3 player rather than a two-engine product.

## 3. Module Layout

```text
gradle/libs.versions.toml   version catalog
build-logic/                convention plugins and the module-graph rules (ModuleRules)
config/                     detekt config, module-graph allowlist (kept empty)

androidApp/                 Android entry point: Activity, Application, manifest, flavors,
                            signing, R8, engine + renderer registration (libmpv only in `full`)
desktopApp/                 desktop UI sandbox entry point and packaging (fake engine)
shared/                     composition root: RootComponent (navigation), HomeComponent (main
                            sections and their dock), Koin assembly, App()

feature/                    self-contained features: Decompose component + Compose screen
  feature-library/          local catalog: videos/folders, sorting, thumbnails
  feature-network/          saved servers, folder browser, direct links
  feature-opensubtitles/    subtitle search, OpenSubtitles account, downloaded files
  feature-player/           player screen, transport, gestures, session, diagnostics
  feature-settings/         settings stack: playback, upscale, controls, advanced, about
  feature-bench/            on-device benchmark and report bundle

core/                       KMP libraries
  core-model/               shared domain types; the bottom of the graph
  core-player/              PlayerEngine API, state, tracks, engine registry, surface output
  core-upscale/             presets, shader catalog, preset stores
  core-adaptive/            adaptive upscaling: device status, dropped frames, the loop
  core-detect/              content classification (file name, frame samples)
  core-media/               library model, MediaStore / desktop samples, history, prefs
  core-network/             saved servers, SMB/WebDAV/FTP/DLNA clients, credentials, discovery,
                            OpenSubtitles
  core-settings/            app settings (multiplatform-settings)
  core-designsystem/        theme, Inter typography, generic components and scaffolds
  core-ui/                  presentation helpers over domain types: labels, video-surface
                            contract, file pickers, PiP bridge, diagnostics sharing

engine/                     PlayerEngine implementations
  engine-media3/            product engine: Media3/ExoPlayer + GLSL ES effects
  engine-mpv/               reference libmpv engine (full flavor only)
  engine-fake/              fake engine for desktop and Android debug builds

lib/                        Vendored subtitle stack
  libass/                   :lib:lib_ass — libass and its native dependencies, built from source
  libass-kt/                Kotlin/JNI wrapper around libass
  libass-media/             Media3 ASS parser, renderer and subtitle overlay
```

### Dependency rules

The graph is flat and enforced by `./gradlew checkModuleGraph` (ModuleRules in
`build-logic`); `config/module-graph-allowlist.txt` holds temporary exceptions
and may only shrink.

| Module | May depend on |
|---|---|
| `core-model`, `core-designsystem` | no Sakuro project modules |
| `lib/*` | other `lib/*` modules only; no Sakuro `core`, `engine` or `feature` modules |
| other `core-*` | `core-model` |
| `core-adaptive` | `core-model`, `core-player`, `core-upscale` |
| `core-ui` | `core-model`, `core-player`, `core-upscale`, `core-designsystem` |
| `engine/*` | `core-model`, `core-player`, `core-upscale`, `lib/*` |
| `feature/*` | `core/*` only — never another feature or an engine |
| `shared` | `feature/*`, `core/*` |
| `androidApp`, `desktopApp` | `shared`, `engine/*`, `core/*` |

### Features and navigation

- A feature's public surface is its component, its `*ComponentFactory`, its
  `*Output` sealed interface, its screen and its Koin module. Kotlin explicit
  API mode (the `sakuro.feature` convention plugin) makes everything else
  `internal`.
- There are no `api`/`impl` module pairs. Add a `:feature:x:api` module only
  when another feature has to call into `x`.
- Features never navigate. They emit outputs (`OpenVideo`, `Finished`, `Back`,
  `OpenSettings`, `OpenBench`); their host in `shared` (`RootComponent` or
  `HomeComponent`) maps them to stack operations.
- Videos, Folders and Network look like tabs of one screen but belong to two
  features. `HomeComponent` in `shared` hosts both in a nested stack and is the
  only owner of `HomeSection` and the dock; `HomeScreen` draws the dock once,
  outside the section transition. Network sits on top of the library, so Back
  returns to the library.
- Features do not know about the dock or each other. They expose what they show
  (`LibraryComponent.tab`, `NetworkComponent.isInsideServer`), the host derives
  the selected section and dock visibility from it, and their screens take a
  `bottomInset` for the navigation that floats over them.
- Engine-specific code stays out of features: engines bind surfaces through
  `SurfaceVideoOutput`, the app registers one `VideoSurfaceRenderer` per engine,
  and device details reach features through core contracts such as
  `GpuInfoProvider`.
- Each Compose module owns its strings (`tools/ci/check-compose-strings.sh`
  requires `values-ru`/`values-ja` for every key and forbids a key in two modules).

### The local library

`MediaLibrary` is the platform scanner; features read it through
`MediaCatalogRepository`. The library screen refreshes the shared snapshot, and
the player takes the current folder from it. When there is no snapshot, or
`LibraryEvents` has signalled a change since, the player reads that one folder
from the platform instead of scanning everything.

### Inside the player

- `PlayerComponent` creates the engine and follows the lifecycle. What it owns is
  split by subject: `PlaybackControls` (play, seek, speed, quality),
  `UpscaleSession` (preset, live shader, content class),
  `PlaybackQueue` (neighbours, up next), `WatchProgress` (resume and history),
  `TrackControls` (audio and subtitles), `FolderMemory` (the choices that carry over
  to other episodes of the folder, kept in `FolderChoicesStore`). `PlayerComponentTest` covers them together
  through the component, over in-memory stores. The engine is private to the
  component: the screen sends commands to these parts, and only the video surface
  gets the engine itself.
- `PlayerScreen` only lays out the layers. What is open and what the finger is
  doing lives in `PlayerScreenState`; `PlayerScreenMode` says what PiP, the lock,
  a panel or a dialog leaves available. Touch is in `PlayerGestureLayer` and
  `gestures/`, keys are in `PlayerKeyboard`.
- `Media3PlayerEngine` owns the `ExoPlayer` and re-prepares it. `UpscaleChain`
  builds the effects, `SubtitleTracks` handles subtitle files and delays,
  `PlaybackRecovery` handles errors and reconnects, `LiveWindow` handles live
  offsets, `PlaybackStats` handles debug stats. `TrackMapping` holds pure functions.

### Dependency injection

`shared` exposes `appModules(platform)`: the shared stores, every feature's Koin
module and the platform module. Each app module provides the platform contract
documented on `appModules` (settings, media library, engine registry, device
monitor, classifier, shader store/inspector, GPU info, media cache, network
repository, server discovery, OpenSubtitles, video-surface renderers); `AppModulesTest`
resolves the whole graph against that contract.

### 3.1 JetBrains Alignment

- `shared` + `androidApp`/`desktopApp` (+ future `iosApp`) follows the KMP layout required by AGP 9: the application module does not apply `kotlin.multiplatform`.
- KMP libraries use AGP's `com.android.kotlin.multiplatform.library` plugin (convention `sakuro.kmp.library`); their Android namespace is derived from the module path and their Android unit tests run as `testAndroidHostTest`. Android-only modules use AGP 9's built-in Kotlin, without the `kotlin-android` plugin.
- The default hierarchy template owns intermediate source sets such as `appleMain`.
- Targets are `androidTarget()` and `jvm("desktop")`. An `iosApp` target is a
  later proposal, not part of the current build.
- Interfaces + DI are preferred over `expect/actual` unless a declaration is truly platform-specific.
- Version catalog + convention plugins keep repeated module configuration consistent.

### 3.2 Desktop Target

Desktop/JVM exists as a fast UI sandbox with Compose Hot Reload. It uses `FakePlayerEngine` by default, enough to exercise UI, navigation, player state, tracks, and the design system without native playback dependencies.

## 4. Engine Abstraction

```kotlin
interface PlayerEngine {
    val state: StateFlow<PlayerState>
    val debugStats: Flow<DebugStats>
    fun load(media: MediaSource)
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun setSpeed(speed: Float)
    fun selectTrack(track: TrackSelection)
    fun addExternalSubtitle(subtitle: ExternalSubtitle)
    fun applyUpscale(profile: UpscaleProfile)
    fun retry()
    fun release()
    // Also mute, audio delay and subtitle preferences. Members with an empty
    // default are optional: media session and background playback, quality and
    // queue navigation, live edge, scrubbing, comparison, display limit.
}

enum class EngineFeature { BACKGROUND_PLAYBACK, SUBTITLE_STYLE, UPSCALE_COMPARE }

enum class EngineType { MPV, MEDIA3, FAKE }
```

An engine's factory declares its `EngineFeature`s, and the UI offers only those.
What an engine reports through `PlayerState` (qualities, live, tracks) needs no flag.

The full contract is `core/core-player/.../PlayerEngine.kt`; `PlayerEngineFactory`
and `EngineRegistry` there pick an available engine per `EngineType`.

UI depends only on `PlayerEngine` and `PlayerState`. Product builds should normally bind that interface to Media3. `applyUpscale()` is the product application point for Media3 `GlEffect` chains, while libmpv can use the same preset metadata in benchmark/reference tooling to load upstream `.glsl` chains.

### Network Servers

- `:core:core-network` owns saved servers and their protocols. `ProtocolClient`
  is the internal contract behind `NetworkRepository`: WebDAV uses Ktor Client
  with the OkHttp engine, SMB 2/3 uses smbj, FTP uses Commons Net. Ktor has no
  SMB or FTP client. SMB 1 is not supported.
- Videos are addressed as `sakuro-net://<server id>/<path>` (`NetworkMediaUri`).
  The URI never contains a password, so it is safe in playback history.
- Engines do not know the protocols. `RemoteMedia` in `core-model` opens a
  stream at an offset; `RemoteMediaDataSource` adapts it to Media3, and the app
  module connects the two. These videos always use Media3 and bypass the
  stream cache.
- Passwords and the OpenSubtitles API key live in `CredentialVault`: AES-GCM
  with an Android Keystore key.
  `ServerTrust` keeps system certificate checks and accepts one extra
  certificate per server, pinned by SHA-256 after the user confirms it.
- `ServerDiscovery` searches only while the Network screen is open: Android NSD
  for announced servers, `SsdpServerDiscovery` for DLNA (also on desktop).
- `DlnaClient` maps title paths to the object IDs of a UPnP ContentDirectory and
  reads files over HTTP. `NetworkServer.device` identifies the server; when its
  address changes, the client finds it again and the repository saves the new one.
- Android 17 blocks the local network without `ACCESS_LOCAL_NETWORK`.
  `rememberLocalNetworkAccess()` in `core-ui` asks before the app connects to a
  host that looks local (`LocalHosts`) and before nearby search. After a "no" the
  app does not ask again until restart; failure screens offer an Allow button.
- Subtitles load from beside the video and from folders such as `Subs`, at most
  four folders per level and eight files, because each one is a request.

See the [design](specs/2026-12-24-network-sources-design.md) for the reasoning, and the [DLNA design](specs/2026-12-24-dlna-source-design.md).

### Network Streams And Background Playback

- `StreamNetwork` (engine-media3) is process-wide: browser-like default headers (reduced Chrome UA + `Sakuro/<version>`), a session `CookieManager`, and one `SimpleCache` with a runtime-resizable LRU evictor (dedicated `cacheDir/stream-cache`, opened on IO at app start and resolved lazily on loader threads, never on main; cache keys from `StreamCacheKey` drop signing/expiry query parameters). Manifests/playlists bypass the cache so live playlists never freeze; segments and progressive files are cached. Per-link headers ride in `MediaSource.headers` and are applied per request through a `ResolvingDataSource`.
- Failures: `StreamLoadErrorPolicy` retries loads inside Media3; the engine then reconnects with backoff (waiting for connectivity) and finally reports a classified `PlaybackError` (network, server, HTTP client, TLS, DRM, unsupported).
- Background playback follows Media3's session-service model while the engine keeps owning its `ExoPlayer` (video effects and decoder stats are ExoPlayer-only APIs). The player screen calls `attachMediaSession()`: the engine publishes its player to `PlaybackSessionRegistry` and binds a `MediaController` to `SakuroPlaybackService`, which wraps the published player in a `MediaSession`. Media3 then runs the foreground-service/notification cycle; `release()` withdraws the player and the service stops. When the activity stops with background playback on, the engine disables the video track (no decoding or effects without a surface) and re-enables it on start; chain rebuilds requested while hidden are deferred to that moment, pinned quality overrides survive, and `BackgroundAdaptiveGate` freezes the adaptive controller while hidden and ignores frame drops for 3 s after returning. Autoplay-created engines inherit the background state through `PlaybackSessionRegistry`. Closing PiP stops playback; swiping the task away pauses and stops the service.
- The component tree is retained across activity recreation (`retainedComponent` in `MainActivity`), so a language or font-size change rebuilds only the views while the player keeps running. Components must not hold an `Activity`, and renderers must detach their views from the engine on release. If the system destroys the activity for any other reason, playback ends and the saved position is offered next time.
- Live: the engine tracks a `liveStream` flag from the timeline (also read on loader threads to bypass the cache), uses `WAKE_MODE_NETWORK` for network items, keeps the first upscale chain on live (no rebuild on resolution changes; `LiveChainChangeLimiter` spaces automatic changes 60 s apart, user and thermal changes pass), reconnects and rebuilds at the live edge unless the viewer is back in a DVR window, clamps seeks to the window, ignores manual speed (Media3's live speed control holds latency), resumes a paused no-DVR stream at the edge and reports `liveEnded` for event streams. Media3 (1.8+) itself hides live positions and seeking from platform controllers.
- Subtitles: ASS/SSA go through libass (`:lib:lib_ass`, `:lib:libass-kt`, `:lib:libass-media`, built from the `third_party/libass-android` submodule; the native stack needs autotools, meson and nasm on the build host). The engine uses its `OVERLAY_OPEN_GL` mode: a view inside the PlayerView's subtitle layer, so it never touches the upscale effect chain (the effect-based modes would replace our `setVideoEffects`). Other text formats stay on Media3's renderer with the subtitle delay and style settings; external files in legacy code pages are re-encoded to UTF-8 first (`SubtitleCharset`).
- Audio: MediaCodec and passthrough come first, then FFmpeg for AC-3, E-AC-3, DTS, TrueHD, MP2 and ALAC the device cannot decode. An experimental setting puts FFmpeg first. See the [design](specs/2026-12-24-software-audio-design.md).
- libmpv is in compatibility mode: it plays links through mpv's own networking but has no cache, quality picker or media session.

## 5. Adaptive Upscaling

`AdaptiveController` takes the requested `UpscaleProfile`, thermal status,
battery level, power-save mode and the percentage of dropped frames. It reduces
processing in steps when conditions worsen, then restores the requested
profile after consecutive healthy samples. For explicit shader chains, the
first step drops bundled denoise and high-cost shaders; a second step disables
the chain. Critical thermal status disables processing. Device class, raw FPS
and GPU time are not direct inputs to this controller.

`AdaptiveUpscaler` in `core-adaptive` runs the loop: it measures dropped frames,
ignores them in the background and just after returning, and spaces out automatic
changes on live streams, where each one rebuffers. It gets the wanted profile and
the inputs as flows and knows nothing about the engine or the settings; the player
passes them in.

Four states are kept apart, because each may differ from the previous one:

1. requested: the profile the user chose;
2. recommended: what the controller advises (`AdaptiveController.Decision`); it equals
   the requested one when the level has nothing to remove from the preset;
3. applied: what the engine was given; on a live stream it can lag behind the
   recommendation in both directions (`UpscaleStatus`);
4. what the GPU did: `DebugStats.upscaleRuntimeState` and the screen limit.

The player's notice (`ProcessingNotice`) follows 3 and 4 only. The debug overlay also
shows a recommendation that waits or changes nothing.

## 6. Upscale Shader Families

Sakuro treats upscale presets as product-level intent, with Media3 as the final
runtime. libmpv is useful because it can run many upstream shaders unchanged,
so it becomes the reference path for comparing output, finding good candidates,
and building parity tests before porting the winning shader family into Media3.
Anime4K is the Media3 baseline. The
`io.github.lindevhard:media3-usershader` runtime from Maven Central
also runs supported imported mpv `.glsl`/`.hook` chains; CAS and RAVU variants
are bundled. Compatibility and performance still vary by shader and GPU.

| Family | Best fit | Media3 product path | libmpv reference path | License / source | Notes |
|---|---|---|---|---|---|
| Anime4K | Anime and cartoon line art | Bundled preset baseline on the generic runtime | Load upstream `.glsl` for parity captures | MIT, <https://github.com/bloc97/Anime4K> | Bundled baseline; real-device quality and cost still need broader validation. |
| ArtCNN | Anime and cartoon super-resolution | Candidate for import and evaluation; no bundled preset | Run upstream mpv GLSL first to choose variants | MIT, <https://github.com/Artoriuz/ArtCNN> | Evaluate output and mobile cost before bundling. |
| FSRCNN / FSRCNNX | General 2x reconstruction and compressed sources | FSRCNNX import has been exercised on an emulator; not bundled | Reference shader and quality captures | License varies by source, <https://github.com/igv/FSRCNN-TensorFlow> | FP16 and mobile GPU cost need device validation. |
| RAVU / NNEDI3 prescalers | General sharp luma prescaling | RAVU fragment/compute variants are bundled; NNEDI3 is a runtime fixture | Reference shaders for parity captures | LGPL-3.0 for bundled RAVU; source-specific review for others, <https://github.com/bjin/mpv-prescalers> | Compute variants require ES 3.1. |
| CfL chroma-from-luma | Chroma upsampling for 4:2:0 video | Possible complementary Media3 pass | Pair with reference luma scalers in mpv comparisons | MIT, <https://github.com/Artoriuz/glsl-chroma-from-luma-prediction> | Complementary pass, not a full-frame luma upscaler. It can be paired with another luma scaler. |
| Spatial fast scalers such as GSR / NIS / FSR-style passes | Low-cost mobile-friendly upscale and sharpening | Strong candidate for an early single-pass Media3 port | Use mpv for visual baselines where an implementation exists | Source varies by implementation | Good fallback class for weaker devices. These are less content-aware than CNN shaders but much easier to run in real time. |

Historical shader-family proposal (the generic runtime and RAVU bundling have
since landed; remaining choices require device evidence):

1. Add an explicit shader-family selector to built-in profiles, for example
   `AUTO`, `ANIME4K`, `ARTCNN`, `FSRCNNX`, `RAVU`, and `SPATIAL_FAST`, while
   keeping the existing `UpscalePass` list for target scale, sharpening, and
   denoise intent.
2. Generalize benchmark/reference tooling so libmpv can load versioned shader
   bundles from multiple families, each with its own license notice and asset
   version.
3. Use libmpv to establish reference images, performance envelopes, and visual
   failure cases before any Media3 port is accepted.
4. Port ArtCNN into Media3 first if its reference results beat Anime4K enough to
   justify the runtime work. It is the closest conceptual replacement and has
   the cleanest licensing story among the main alternatives.
5. Evaluate FSRCNNX, RAVU, and spatial fast scalers through libmpv-backed
   comparisons, then port only the variants that are viable on mobile GPUs.
6. Treat arbitrary mpv user-shader compatibility as a research tool, not a
   product promise. See [runtime coverage](plans/user-shader-runtime-plan.md)
   for implemented directives and known limits.

## 7. Flavors And F-Droid

The Android app has two product flavors:

- **`foss`** for F-Droid and normal product use, with no libmpv, Firebase, Crashlytics, Play Services, AdMob, or proprietary SDKs.
- **`full`** for developer/reference benchmarking; it adds the prebuilt libmpv AAR and mpv-specific UI integration.

F-Droid requirements are designed in from day one: FLOSS toolchain, reproducible build, dependency separation, and Media3-only product packaging without libmpv or prebuilt FFmpeg libraries. Our own `libsakuro_ffmpeg.so` (software HEVC and audio decoders) is built from the pinned `third_party/ffmpeg` sources.

## 8. Licensing

- libmpv linking makes any shipped app artifact that includes it GPL.
- Anime4K and ArtCNN are MIT; each vendored shader family must keep its original notice under `licenses/`.
- Media3 is Apache 2.0.
- Every additional community shader needs a source-specific license review
  before bundling; RAVU's notice is already in `licenses/ravu/`.

The repository and both app flavors remain GPL-3.0-only even though the `foss`
artifact excludes libmpv. Changing the project license would require a
separate contributor, dependency and distribution review.

## 9. Monetization

Supported options are donations, GitHub Sponsors, Open Collective, Liberapay, or an optional paid support/pro Play Store listing. Feature paywalls are intentionally avoided because this is FOSS.

## 10. Phases

- **Delivered:** Android Media3 playback for local files and direct HLS/DASH/HTTP(S)
  links; `foss`/`full` flavors; F-Droid, GitHub and Play distribution; desktop UI
  sandbox; imported shader chains, bundled Anime4K/CAS/RAVU, and adaptive control.
- **In progress:** real-device GPU and thermal budgets, shader parity/quality
  reports, and tuning adaptive choices against those measurements.
- **Later:** revisit iOS and network shares or richer source browsing after the
  Android pipeline is measured and stable.

## 11. Open Technical Questions

- Compose Multiplatform iOS stability before adding an iOS target.
- Media3 upscaling: output `Size` control in a `GlEffect` chain and workarounds for `setVideoEffects()` limitations.
- Portability limits of mpv user-shader directives, FP16 render targets, multi-pass graph planning, and mobile GPU cost inside Media3.
- Whether a future platform needs storage beyond the current
  `multiplatform-settings` implementation.

## 12. Stack Summary

| Library | Role | Notes |
|---|---|---|
| Kotlin Multiplatform | shared logic and UI | Android now, iOS later |
| Compose Multiplatform | declarative UI | shared across product and sandbox targets |
| Decompose | navigation and component lifecycle | correct back/state/process-death handling |
| Koin | dependency injection | multiplatform |
| Coil 3 | images and previews | thumbnails and covers |
| detekt + ktlint | code quality and style | convention plugin + CI |
| AndroidX | platform base | Media3, lifecycle, core-ktx |
| Media3 | Android product playback engine | `setVideoEffects()` + `GlEffect` |
| libmpv | developer/reference shader engine | GPL if shipped; native `.glsl` support for comparison tooling |

All dependencies in the `foss` flavor must be free software and free of proprietary transitive SDKs.

## 13. Code Quality And Tooling

- detekt runs static analysis through `config/detekt/detekt.yml`.
- ktlint formatting rules run through `detekt-formatting` in the
  `sakuro.detekt` convention plugin; auto-correction is opt-in.
- The convention plugin applies detekt consistently to project modules.
- The Android workflow runs the quality gate on pushes and pull requests;
  whether it blocks merges depends on repository branch protection settings.
- A pre-commit hook may run fast checks on changed files.
- Compose-specific detekt rules are a possible future addition; the current
  configuration uses detekt defaults with project overrides.
- `.editorconfig` is the single style source for ktlint.
