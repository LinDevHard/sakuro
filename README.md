# Sakuro

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF.svg)](https://kotlinlang.org/)
[![Compose Multiplatform](https://img.shields.io/badge/Compose%20Multiplatform-1.12.2-4285F4.svg)](https://www.jetbrains.com/lp/compose-multiplatform/)
[![Android](https://img.shields.io/badge/Android-minSdk%2026-3DDC84.svg)](gradle/libs.versions.toml)
[![Status](https://img.shields.io/badge/status-early%20alpha-f5a623.svg)](#project-status)
[![FOSS](https://img.shields.io/badge/FOSS-friendly-2ea44f.svg)](#licensing)
[![F-Droid](https://img.shields.io/f-droid/v/com.rinwave.sakuro?logo=fdroid&label=F-Droid)](https://f-droid.org/packages/com.rinwave.sakuro/)
[![Google Play](https://img.shields.io/badge/Google_Play-Available-414141?logo=googleplay&logoColor=white)](https://play.google.com/store/apps/details?id=com.rinwave.sakuro)
[![GitHub release](https://img.shields.io/github/v/release/LinDevHard/sakuro?logo=github&label=GitHub)](https://github.com/LinDevHard/sakuro/releases/latest)

![Sakuro neon logo banner](tools/branding/sakuro-readme-banner.webp)

<p align="center">
  <a href="https://f-droid.org/packages/com.rinwave.sakuro/"><img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" alt="Get it on F-Droid" height="80"></a>
  <a href="https://play.google.com/store/apps/details?id=com.rinwave.sakuro"><img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" alt="Get it on Google Play" height="80"></a>
</p>

<p align="center">
  Or download the APK from <a href="https://github.com/LinDevHard/sakuro/releases/latest">GitHub Releases</a>.
  Both are signed with the same key, so you can switch between them without reinstalling.
</p>

Sakuro is a Kotlin Multiplatform video player focused on local Android playback and real-time upscaling through Media3.

The Android app is the main product target. The Desktop/JVM target is kept as a fast UI and architecture sandbox, using a fake player engine where native Android playback is unavailable. libmpv is kept as a developer/reference path for shader comparison and parity testing rather than the primary product runtime.

## Highlights

- Local video library on Android through MediaStore, plus manual file opening through the system picker.
- **Media3/ExoPlayer** as the Android product playback engine, with hardware decoding and GLSL ES effects through Media3 video effects.
- A shared `PlayerEngine` abstraction for Media3, fake desktop/testing, and libmpv reference workflows.
- **libmpv** reference tooling through `dev.jdtech.mpv:libmpv`, used to run upstream mpv `.glsl` shaders, capture comparison output, and guide Media3 ports.
- Real-time upscale presets for anime, cartoon, and live-action content.
- Media3 Anime4K shader runtime that parses mpv-style user shaders and executes a multi-pass render graph.
- Debug overlay with engine, decoder, codec, resolution, FPS, dropped frames, bitrate, audio, active preset, detection, adaptive state, and device signals.
- Content detection from filenames and sampled frames, with automatic preset selection and manual override.
- Adaptive playback controller for thermal, battery, power-save, and dropped-frame conditions.
- Gesture-first player controls: tap, double-tap seek, long-press speed, seek swipe, brightness/volume swipe, and pinch scale modes.
- Settings backed by multiplatform settings: default preset, debug overlay, adaptive mode, gesture controls, and preset import/export.
- `foss` and `full` Android flavors. `foss` is the FLOSS-only F-Droid build;
  `full` additionally contains the optional prebuilt libmpv reference engine.

## Project Status

Sakuro is an early Android-first open-source project. It is suitable for development, testing, and technical review, but the playback and shader pipeline should still be treated as young software.

Verified locally:

- Android debug and release builds.
- Unit tests across core modules, Media3 shader planning/parsing, mpv reference mapping, library organization, settings, gestures, detection, and adaptive control.
- Media3 playback with live preset switching and upscaled output on an emulator.

Known practical limits:

- Real-device profiling for the Media3 Anime4K path is still important before calling the shader runtime production-stable.
- libmpv should stay out of normal product packaging unless a specific distribution accepts the APK size and GPL tradeoff.
- DRM/protected streams are out of scope because decoded frames are not available to custom effects.
- Desktop is a UI sandbox, not a full desktop media player.

## Screens And Experience

The app is designed around a quiet full-screen player, a focused local library, and advanced controls that stay out of the way until needed. The visual system uses Compose Material 3, custom Sakuro colors, Inter typography, and Lucide icons.

Useful project documents:

- [architecture.md](docs/architecture.md) - module boundaries, engine strategy, flavors, and licensing notes.
- [features.md](docs/product/features.md) - product feature map and implementation ownership.
- [design.md](docs/product/design.md) - interface principles, layout direction, and visual tokens.
- [brand.md](docs/product/brand.md) - name, voice, logo, palette, and asset rules.
- [CHANGELOG.md](CHANGELOG.md) - notable changes by version.
- [privacy.md](docs/privacy.md) - local data handling and benchmark privacy notes.
- [Release pipeline](docs/release/releasing.md) - versioning, licenses, signing, R8, and store artifacts.

## Build And Run

Requirements:

- JDK 21. Gradle runs on it whatever `JAVA_HOME` points at (`gradle/gradle-daemon-jvm.properties`); the code still compiles to Java 17 bytecode.
- Android SDK.
- `local.properties` with `sdk.dir=...` for Android builds.

Build the Android app:

```bash
./gradlew :androidApp:assembleFossDebug
```

Install the debug APK:

```bash
adb install -r androidApp/build/outputs/apk/foss/debug/androidApp-foss-debug.apk
```

Build a release APK:

```bash
./gradlew :androidApp:assembleFossRelease
```

Run the complete F-Droid quality and packaging pipeline:

```bash
bundle install
bundle exec fastlane android ci
```

See [docs/release/fdroid.md](docs/release/fdroid.md) for metadata, tagging and submission details.

Run the desktop UI sandbox:

```bash
./gradlew :desktopApp:run
```

Run tests:

```bash
./gradlew test
```

Run static analysis:

```bash
./gradlew detekt
# let ktlint rules fix formatting in place
./gradlew detekt -Psakuro.detekt.autoCorrect=true
```

## Benchmarking

Sakuro includes `tools/sakuro-bench`, a local benchmark and comparison utility for shader work. It is useful when checking Media3 output against mpv-based reference renders and when measuring whether an upscale path actually improves objective quality instead of only adding GPU cost.

```bash
cd tools/sakuro-bench
python -m venv .venv
. .venv/bin/activate
pip install -r requirements.txt
python -m sakuro_bench --help
```

Generated captures and reports are local artifacts and are ignored by git.

See [tools/sakuro-bench/README.md](tools/sakuro-bench/README.md) for the full methodology, metric definitions, capture workflow, report format, and limitations.

## Module Layout

```text
androidApp/            Android entry point: Activity, Application, flavors, signing, R8
desktopApp/            Desktop UI sandbox entry point and packaging
shared/                Composition root: navigation (RootComponent), Koin assembly, App()
feature/feature-*/     Library, player, settings and benchmark features
core/core-designsystem/ Theme, typography and generic components
core/core-ui/          Shared presentation helpers: labels, video surfaces, pickers, PiP
core/core-model/       Shared domain types (profiles, content class, engine type, media source)
core/core-player/      PlayerEngine API, state, tracks, debug stats, engine registry
core/core-upscale/     Upscale profiles, built-in presets, stores, adaptive controller
core/core-media/       Media library model, Android MediaStore integration, desktop samples
core/core-detect/      Filename and frame-sample content classification
core/core-settings/    Persisted app settings
engine/engine-media3/  Media3/ExoPlayer engine and GLSL ES upscale effects
engine/engine-mpv/     Developer/reference libmpv path, shader store, mpv property mapping
engine/engine-fake/    Fake engine for desktop UI and tests
lib/media3-usershader/ Standalone mpv user-shader runtime for Media3 (no Sakuro deps)
build-logic/           Shared Gradle convention plugins
config/                detekt config, module-graph allowlist, dependency license policy
docs/                  Architecture, product (features, design, brand), privacy, release, plans
tools/ci/              Release and quality gate scripts used by fastlane/CI
tools/branding/        Source branding assets and the app icon generator
tools/sakuro-bench/    Local benchmark utility for shader/output comparisons
licenses/              Third-party license texts for vendored assets
```

## Licensing

Sakuro is currently distributed under the [GNU General Public License v3.0](LICENSE) because libmpv is present in the repository. Product builds should avoid shipping libmpv unless that GPL and APK-size tradeoff is intentional. Vendored Anime4K shaders and Inter font assets keep their original licenses under [licenses/](licenses).

Review [architecture.md](docs/architecture.md) for licensing notes around engines, flavors, and third-party dependencies.

## Contributing

Small, focused contributions are welcome: build issues, documentation corrections, reproducible playback bugs, benchmark improvements, and test-backed engine fixes are easiest to review.

Before opening a pull request, read [CONTRIBUTING.md](.github/CONTRIBUTING.md) and the [Code of Conduct](.github/CODE_OF_CONDUCT.md).

For security reports, please follow [SECURITY.md](.github/SECURITY.md) and do not open a public issue.

When reporting playback or quality problems, include:

- Device/OS details for playback and shader issues.
- Whether the issue is in the Media3 product path or the libmpv reference path.
- Video codec, resolution, and container when relevant.
- Logs or screenshots for visual/rendering bugs.
