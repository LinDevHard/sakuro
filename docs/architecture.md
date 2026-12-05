# Sakuro Architecture And Stack

> Project: **Sakuro** (`com.rinwave.sakuro`)
> Date: 2026-07-02
> Status: recorded stack decisions.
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
| Adaptivity | Window size classes and canonical adaptive layouts for phones, tablets, resizable windows, and foldables |
| Platform base | **AndroidX**: Media3, DataStore, lifecycle, etc. |
| Playback engine | **Media3 (ExoPlayer)** is the product runtime |
| Reference engine | **libmpv** is a developer/reference tool for shader comparison, capture, and parity testing |
| Abstraction | A single `PlayerEngine` interface keeps Media3, fake, and reference implementations testable |
| Upscaling | mpv-compatible shader families are evaluated with libmpv and ported into Media3 GLSL ES / `GlEffect` runtimes |
| Flavors | `foss` for F-Droid/product builds and `full` for developer/reference builds with libmpv |
| Distribution | F-Droid first; any future Play build should reuse the Media3-only product dependency graph |
| License | GPL while libmpv remains linked in the repository; product packaging should avoid shipping libmpv unless that tradeoff is accepted |
| First phase | Local media plus direct non-DRM network links (HLS, DASH, progressive http(s)); no DRM |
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
shared/                     composition root: RootComponent (navigation), Koin assembly, App()

feature/                    self-contained features: Decompose component + Compose screen
  feature-library/          local catalog: videos/folders, sorting, thumbnails
  feature-player/           player screen, transport, gestures, session, diagnostics
  feature-settings/         settings stack: playback, upscale, controls, advanced, about
  feature-bench/            on-device benchmark and report bundle

core/                       KMP libraries
  core-model/               shared domain types; the bottom of the graph
  core-player/              PlayerEngine API, state, tracks, engine registry, surface output
  core-upscale/             presets, shader catalog, adaptive control, preset stores
  core-detect/              content classification (file name, frame samples)
  core-media/               library model, MediaStore / desktop samples, history, prefs
  core-settings/            app settings (multiplatform-settings)
  core-designsystem/        theme, Inter typography, generic components and scaffolds
  core-ui/                  presentation helpers over domain types: labels, video-surface
                            contract, file pickers, PiP bridge, diagnostics sharing

engine/                     PlayerEngine implementations
  engine-media3/            product engine: Media3/ExoPlayer + GLSL ES effects
  engine-mpv/               reference libmpv engine (full flavor only)
  engine-fake/              fake engine for desktop and tests

lib/                        Sakuro-independent libraries (candidates for standalone publishing)
  media3-usershader/        mpv user-shader runtime for Media3: parser, graph planner, one GlEffect
```

### Dependency rules

The graph is flat and enforced by `./gradlew checkModuleGraph` (ModuleRules in
`build-logic`); `config/module-graph-allowlist.txt` holds temporary exceptions
and may only shrink.

| Module | May depend on |
|---|---|
| `core-model`, `core-designsystem`, `lib/*` | nothing in Sakuro |
| other `core-*` | `core-model` |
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
  `OpenSettings`, `OpenBench`); `RootComponent` in `shared` maps them to stack
  operations.
- Engine-specific code stays out of features: engines bind surfaces through
  `SurfaceVideoOutput`, the app registers one `VideoSurfaceRenderer` per engine,
  and device details reach features through core contracts such as
  `GpuInfoProvider`.
- Each Compose module owns its strings (`tools/ci/check-compose-strings.sh`
  requires `values-ru`/`values-ja` for every key and forbids a key in two modules).

### Dependency injection

`shared` exposes `appModules(platform)`: the shared stores, every feature's Koin
module and the platform module. Each app module provides the platform contract
documented on `appModules` (settings, media library, engine registry, device
monitor, classifier, shader store/inspector, GPU info, video-surface renderers);
`AppModulesTest` resolves the whole graph against that contract.

### 3.1 JetBrains Alignment

- `shared` + `androidApp`/`desktopApp` (+ future `iosApp`) follows the KMP layout required by AGP 9: the application module does not apply `kotlin.multiplatform`.
- KMP libraries use AGP's `com.android.kotlin.multiplatform.library` plugin (convention `sakuro.kmp.library`); their Android namespace is derived from the module path and their Android unit tests run as `testAndroidHostTest`. Android-only modules use AGP 9's built-in Kotlin, without the `kotlin-android` plugin.
- The default hierarchy template owns intermediate source sets such as `appleMain`.
- Targets are `androidTarget()` and `jvm("desktop")`. iOS targets arrive with `iosApp` (Phase 3).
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
    fun release()
    // Plus optional hooks with no-op defaults: retry, media session and
    // background playback, quality and queue navigation, live edge, scrubbing,
    // audio delay, subtitle style, upscale display limit.
}

enum class EngineType { MPV, MEDIA3, FAKE }
```

The full contract is `core/core-player/.../PlayerEngine.kt`; `PlayerEngineFactory`
and `EngineRegistry` there pick an available engine per `EngineType`.

UI depends only on `PlayerEngine` and `PlayerState`. Product builds should normally bind that interface to Media3. `applyUpscale()` is the product application point for Media3 `GlEffect` chains, while libmpv can use the same preset metadata in benchmark/reference tooling to load upstream `.glsl` chains.

### Network Streams And Background Playback

- `StreamNetwork` (engine-media3) is process-wide: browser-like default headers (reduced Chrome UA + `Sakuro/<version>`), a session `CookieManager`, and one `SimpleCache` with a runtime-resizable LRU evictor (dedicated `cacheDir/stream-cache`, opened on IO at app start and resolved lazily on loader threads, never on main; cache keys from `StreamCacheKey` drop signing/expiry query parameters). Manifests/playlists bypass the cache so live playlists never freeze; segments and progressive files are cached. Per-link headers ride in `MediaSource.headers` and are applied per request through a `ResolvingDataSource`.
- Failures: `StreamLoadErrorPolicy` retries loads inside Media3; the engine then reconnects with backoff (waiting for connectivity) and finally reports a classified `PlaybackError` (network, server, HTTP client, TLS, DRM, unsupported).
- Background playback follows Media3's session-service model while the engine keeps owning its `ExoPlayer` (video effects and decoder stats are ExoPlayer-only APIs). The player screen calls `attachMediaSession()`: the engine publishes its player to `PlaybackSessionRegistry` and binds a `MediaController` to `SakuroPlaybackService`, which wraps the published player in a `MediaSession`. Media3 then runs the foreground-service/notification cycle; `release()` withdraws the player and the service stops. When the activity stops with background playback on, the engine disables the video track (no decoding or effects without a surface) and re-enables it on start; chain rebuilds requested while hidden are deferred to that moment, pinned quality overrides survive, and `BackgroundAdaptiveGate` freezes the adaptive controller while hidden and ignores frame drops for 3 s after returning. Autoplay-created engines inherit the background state through `PlaybackSessionRegistry`. Closing PiP stops playback; swiping the task away pauses and stops the service.
- Live: the engine tracks a `liveStream` flag from the timeline (also read on loader threads to bypass the cache), uses `WAKE_MODE_NETWORK` for network items, keeps the first upscale chain on live (no rebuild on resolution changes; `LiveChainChangeLimiter` spaces automatic changes 60 s apart, user and thermal changes pass), reconnects and rebuilds at the live edge unless the viewer is back in a DVR window, clamps seeks to the window, ignores manual speed (Media3's live speed control holds latency), resumes a paused no-DVR stream at the edge and reports `liveEnded` for event streams. Media3 (1.8+) itself hides live positions and seeking from platform controllers.
- Subtitles: ASS/SSA go through libass (`:lib:libass`, `:lib:libass-kt`, `:lib:libass-media`, built from the `third_party/libass-android` submodule; the native stack needs autotools, meson and nasm on the build host). The engine uses its `OVERLAY_OPEN_GL` mode: a view inside the PlayerView's subtitle layer, so it never touches the upscale effect chain (the effect-based modes would replace our `setVideoEffects`). Other text formats stay on Media3's renderer with the subtitle delay and style settings; external files in legacy code pages are re-encoded to UTF-8 first (`SubtitleCharset`).
- libmpv is in compatibility mode: it plays links through mpv's own networking but has no cache, quality picker or media session.

## 5. Adaptive Upscaling

`AdaptiveController` decides the active `UpscaleProfile` from device class, thermal status, battery/power-saving mode, actual FPS, and dropped frames. It can move to heavier presets when there is headroom, degrade to lighter Anime4K modes when the device heats up or drops frames, and disable processing under critical thermal pressure.

## 6. Upscale Shader Families

Sakuro treats upscale presets as product-level intent, with Media3 as the final
runtime. libmpv is useful because it can run many upstream shaders unchanged,
so it becomes the reference path for comparing output, finding good candidates,
and building parity tests before porting the winning shader family into Media3.
Anime4K is the current Media3 baseline, but the preset model should leave room
for other shader families instead of baking Anime4K into every upscale path.

| Family | Best fit | Media3 product path | libmpv reference path | License / source | Notes |
|---|---|---|---|---|---|
| Anime4K | Anime and cartoon line art | Current custom parser/runtime baseline | Load upstream `.glsl` unchanged for parity captures | MIT, <https://github.com/bloc97/Anime4K> | Current bundled baseline. Strong for drawn content, but it can look artificial on live-action material. |
| ArtCNN | Anime and cartoon super-resolution | Next likely port candidate; needs dedicated Media3 implementation or parser/runtime expansion | Run upstream mpv GLSL first to choose variants and capture expected output | MIT, <https://github.com/Artoriuz/ArtCNN> | Best first alternative to Anime4K. It provides mpv GLSL shaders aimed at real-time anime playback, with fast and quality variants. |
| FSRCNN / FSRCNNX | General 2x reconstruction and compressed sources | Experimental port after FP16/render-target feasibility checks | Use as reference first because it needs FP16 render targets such as `rgba16f`/`rgba16hf` | GPL-3.0/MIT mix, <https://github.com/igv/FSRCNN-TensorFlow> | Good general-purpose CNN candidate, but license and mobile GPU costs need review before product bundling. |
| RAVU / NNEDI3 prescalers | General sharp luma prescaling | Later Media3 port if general-content results beat simpler scalers | Mature mpv user shaders for reference comparisons | LGPL-3.0, <https://github.com/bjin/mpv-prescalers> | Useful for non-anime content, but LGPL distribution obligations must be handled deliberately. |
| CfL chroma-from-luma | Chroma upsampling for 4:2:0 video | Possible complementary Media3 pass | Pair with reference luma scalers in mpv comparisons | MIT, <https://github.com/Artoriuz/glsl-chroma-from-luma-prediction> | Complementary pass, not a full-frame luma upscaler. It can be paired with another luma scaler. |
| Spatial fast scalers such as GSR / NIS / FSR-style passes | Low-cost mobile-friendly upscale and sharpening | Strong candidate for an early single-pass Media3 port | Use mpv for visual baselines where an implementation exists | Source varies by implementation | Good fallback class for weaker devices. These are less content-aware than CNN shaders but much easier to run in real time. |

Recommended rollout:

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
   product promise. The current Media3 runtime supports only the subset of mpv
   user-shader directives needed by the bundled Anime4K shaders.

## 7. Flavors And F-Droid

The Android app has two product flavors:

- **`foss`** for F-Droid and normal product use, with no libmpv, Firebase, Crashlytics, Play Services, AdMob, or proprietary SDKs.
- **`full`** for developer/reference benchmarking; it adds the prebuilt libmpv AAR and mpv-specific UI integration.

F-Droid requirements are designed in from day one: FLOSS toolchain, reproducible build, dependency separation, and Media3-only product packaging without libmpv/FFmpeg native libraries.

## 8. Licensing

- libmpv linking makes any shipped app artifact that includes it GPL.
- Anime4K and ArtCNN are MIT; each vendored shader family must keep its original notice under `licenses/`.
- Media3 is Apache 2.0.
- FSRCNNX, RAVU, NNEDI3, and other community shader families require a license review before bundling.

The repository is currently GPLv3 because libmpv is present. If libmpv becomes dev-only and is excluded from product artifacts, licensing can be revisited, but that requires a deliberate dependency and distribution review.

## 9. Monetization

Supported options are donations, GitHub Sponsors, Open Collective, Liberapay, or an optional paid support/pro Play Store listing. Feature paywalls are intentionally avoided because this is FOSS.

## 10. Phases

- **Phase 1:** Android, local media only, Media3 product playback, current Anime4K Media3 runtime, premium Compose UI, `foss`/`full` flavors, F-Droid-ready packaging, desktop UI sandbox with `FakePlayerEngine`, and libmpv reference tooling for shader comparison.
- **Phase 2:** port selected mpv-proven shader families into Media3, adaptive controller for thermal/battery/FPS behavior, universal presets, and SoC-class optimization.
- **Phase 3:** revisit iOS and richer non-DRM streaming (playlists, headers, network shares) after the Android Media3 pipeline is mature.

## 11. Open Technical Questions

- Compose Multiplatform iOS stability by Phase 3.
- Keeping libmpv available for developer/reference workflows without coupling it to product packaging or settings UX.
- Media3 upscaling: output `Size` control in a `GlEffect` chain and workarounds for `setVideoEffects()` limitations.
- Portability limits of mpv user-shader directives, FP16 render targets, multi-pass graph planning, and mobile GPU cost inside Media3.
- Settings storage: `multiplatform-settings` versus DataStore on Android plus an iOS equivalent.

## 12. Stack Summary

| Library | Role | Notes |
|---|---|---|
| Kotlin Multiplatform | shared logic and UI | Android now, iOS later |
| Compose Multiplatform | declarative UI | shared across product and sandbox targets |
| Decompose | navigation and component lifecycle | correct back/state/process-death handling |
| Koin | dependency injection | multiplatform |
| Coil 3 | images and previews | thumbnails and covers |
| Material3 Adaptive | adaptive layouts | window size classes and navigation suites |
| detekt + ktlint | code quality and style | convention plugin + CI |
| AndroidX | platform base | Media3, DataStore, lifecycle, core-ktx |
| Media3 | Android product playback engine | `setVideoEffects()` + `GlEffect` |
| libmpv | developer/reference shader engine | GPL if shipped; native `.glsl` support for comparison tooling |

All dependencies in the `foss` flavor must be free software and free of proprietary transitive SDKs.

## 13. Code Quality And Tooling

- detekt runs static analysis through `config/detekt/detekt.yml`.
- ktlint formatting is provided through detekt-formatting or a single dedicated ktlint path; avoid duplicate rule systems.
- Both tools belong in convention plugins and apply consistently to every module.
- CI blocks merges on detekt and ktlint checks.
- A pre-commit hook may run fast checks on changed files.
- Compose-specific detekt rules should catch common composable naming, state, and modifier mistakes.
- `.editorconfig` is the single style source for ktlint.
