# Sakuro

[![Android CI](https://github.com/LinDevHard/sakuro/actions/workflows/android.yml/badge.svg)](https://github.com/LinDevHard/sakuro/actions/workflows/android.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.5.0-7F52FF.svg)](https://kotlinlang.org/)
[![Compose Multiplatform](https://img.shields.io/badge/Compose%20Multiplatform-1.13.0-4285F4.svg)](https://www.jetbrains.com/lp/compose-multiplatform/)
[![Android](https://img.shields.io/badge/Android-minSdk%2026-3DDC84.svg)](gradle/libs.versions.toml)
[![Status](https://img.shields.io/badge/status-early%20alpha-f5a623.svg)](#project-status)
[![FOSS](https://img.shields.io/badge/FOSS-friendly-2ea44f.svg)](#licensing)
[![F-Droid](https://img.shields.io/f-droid/v/com.rinwave.sakuro?logo=fdroid&label=F-Droid)](https://f-droid.org/packages/com.rinwave.sakuro/)
[![Google Play](https://img.shields.io/badge/Google_Play-Available-414141?logo=googleplay&logoColor=white)](https://play.google.com/store/apps/details?id=com.rinwave.sakuro)
[![GitHub release](https://img.shields.io/github/v/release/LinDevHard/sakuro?logo=github&label=GitHub)](https://github.com/LinDevHard/sakuro/releases/latest)
[![Translation status on Weblate](https://hosted.weblate.org/widget/sakuro/svg-badge.svg)](https://hosted.weblate.org/projects/sakuro/)

![Sakuro neon logo banner](tools/branding/sakuro-readme-banner.webp)

Sakuro is a free, local-first video player for Android. Play videos from your
device, from SMB, WebDAV, FTP and DLNA servers, or from direct HLS, DASH and HTTP(S)
links, then enhance the picture in real time with presets and custom shader chains. Playback uses Media3/ExoPlayer.

## Install

<p align="center">
  <a href="https://f-droid.org/packages/com.rinwave.sakuro/"><img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" alt="Get it on F-Droid" height="80"></a>
  <a href="https://play.google.com/store/apps/details?id=com.rinwave.sakuro"><img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" alt="Get it on Google Play" height="80"></a>
</p>

You can also download the APK from [GitHub Releases](https://github.com/LinDevHard/sakuro/releases/latest).
The GitHub and F-Droid APKs use the same signing key, so you can switch between
them without reinstalling.

## What Sakuro does

- **Play your videos:** browse the library or open a file with Android's
  picker. Paste a direct video link or share it from another app. Sakuro
  supports background playback, media controls and picture-in-picture.
- **Connect a server:** browse a NAS, computer or cloud over SMB 2/3, WebDAV
  or FTP, with TLS for WebDAV and FTP. Open DLNA media servers such as Plex or
  Jellyfin with one tap. Subtitle files next to a video or in
  a `Subs` folder load with it.
- **Find subtitles online:** search OpenSubtitles from the player with your own
  API key.
- **Continue watching:** resume unfinished videos, check watch status and
  choose a grid, list or large cards in the library.
- **Preview while seeking:** drag the timeline to see nearby frames in supported
  local videos on Android 8.1 and later.
- **Zoom and pan:** pinch to fill the screen or zoom up to 4×, then drag
  with two fingers to move the frame.
- **Enhance the picture:** choose anime, cartoon or live-action presets, import
  `.glsl`/`.hook` shaders, and tune their parameters. Compare the original and
  processed picture with a draggable split view.
- **Watch comfortably:** use ASS/SSA and other subtitle tracks, chapters,
  folder playlists, frame-rate matching, screen lock and configurable gestures.
- **Control playback from a keyboard:** skip 15 seconds with `J` / `L`, pause,
  mute and toggle subtitles. Press `F1` for the full list of
  [keyboard shortcuts](docs/product/features.md#31-keyboard-shortcuts).
- **Adapt to the device:** automatic content detection can select a preset;
  adaptive processing reduces work when frames drop or the device heats up.
- **Inspect the result:** a debug overlay shows playback and processing stats,
  while the in-app benchmark can export captures and performance measurements.

## Screenshots

<p align="center">
  <img src="docs/images/shader-comparison.png" alt="Split view of a 480p anime frame: the original on the left, the Anime SD preset on the right" width="92%">
  <br>
  <em>Before and after: 480p video, original and the Anime SD preset</em>
</p>

<p align="center">
  <img src="docs/images/scene-colors.png" alt="Player controls tinted blue to match the scene" width="92%">
  <br>
  <em>Scene colors tint the player controls to match the video</em>
</p>

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1-library.png" alt="Sakuro video library" width="30%">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2-player-presets.png" alt="Player with upscale presets" width="30%">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4-upscale.png" alt="Upscale settings" width="30%">
</p>

## Project Status

Sakuro is an early Android-first project. See
[GitHub Releases](https://github.com/LinDevHard/sakuro/releases/latest) for the
latest published version. This README describes the `develop` branch, so some
features may not be in that version yet; [Unreleased](CHANGELOG.md#unreleased)
lists them. The shader pipeline is still being validated
across devices and video content.

Current verification includes Android debug and release builds, unit tests,
Media3 playback with live preset switching on an emulator, and an Android CI
pipeline. [Upscaling shader measurements](docs/research/shader-upscaling.md) compare
chains on two phone GPUs. The [shader runtime plan](docs/plans/user-shader-runtime-plan.md)
tracks remaining performance and image-quality validation.

Practical limits:

- Real-device profiling and Media3/mpv image comparisons are still needed for
  broad shader performance and quality claims.
- Android can use [software HEVC decoding](engine/engine-media3/HEVC.md)
  for unencrypted SDR video when platform decoding fails or is unavailable.
  Playback speed depends on the device and video resolution.
- Android decodes AC-3, E-AC-3, DTS, TrueHD, MP2 and ALAC sound in software
  when the device cannot. Dolby Atmos and DTS:X play as regular surround.
- DRM-protected streams are unsupported.
- The Desktop/JVM target is a UI sandbox with a fake player, not a desktop
  media player.

## Build from source

Requirements: JDK 21 and the Android SDK. Add a `local.properties` file with
`sdk.dir=/path/to/your/android/sdk` if your SDK is not discovered automatically.
Gradle uses the configured JDK 21 daemon regardless of `JAVA_HOME`; the app
still compiles to Java 17 bytecode.

Android builds also compile libass and FFmpeg from the git submodules, so they
need NDK 28.2.13676358, CMake 3.22.1 and native build tools. On Debian or Ubuntu:

```bash
sudo apt-get install autoconf automake libtool autopoint gettext gperf make meson nasm ninja-build pkg-config
```

On macOS, install the same tools with Homebrew. The first build takes several
minutes longer; [CONTRIBUTING.md](.github/CONTRIBUTING.md) explains how later
debug builds reuse the compiled libass.

```bash
git submodule update --init --recursive
./gradlew :androidApp:assembleFossDebug
adb install -r androidApp/build/outputs/apk/foss/debug/androidApp-foss-debug.apk
```

The `foss` flavor is the product build and does not include libmpv. The `full`
flavor adds libmpv for reference and benchmark work. Release builds and store
artifacts are covered by the [release guide](docs/release/releasing.md).

### Developer commands

```bash
./gradlew test
./gradlew detekt
./gradlew :androidApp:assembleFossRelease
./gradlew :desktopApp:run
```

For the complete F-Droid quality and packaging pipeline, run
`bundle exec fastlane android ci` after `bundle install`. See the
[F-Droid guide](docs/release/fdroid.md) for release metadata and submission.

### Benchmarking

Sakuro includes `tools/sakuro-bench`, a local benchmark and comparison utility for shader work. It is useful when checking Media3 output against mpv-based reference renders and when measuring whether an upscale path actually improves objective quality instead of only adding GPU cost.

```bash
cd tools/sakuro-bench
python3 -m venv .venv
. .venv/bin/activate
pip install -r requirements.txt
./sakuro-bench --help
```

Generated captures and reports are local artifacts and are ignored by git.

See [tools/sakuro-bench/README.md](tools/sakuro-bench/README.md) for the full methodology, metric definitions, capture workflow, report format, and limitations.

## Project layout

```text
androidApp/            Android entry point and product flavors
desktopApp/            Desktop UI sandbox
shared/                Navigation and dependency injection
feature/               Library, network, player, settings and benchmark screens
core/                  Design system, models, network sources, settings,
                       detection and upscale logic
engine/                Media3, libmpv reference and fake player engines
lib/                   libass subtitle stack
third_party/           libass-android and FFmpeg submodules
tools/sakuro-bench/    Benchmark and image-comparison tool
```

See [architecture.md](docs/architecture.md) for module boundaries and engine
details, the [Media3 user-shader library](https://github.com/LinDevHard/media3-usershader) for its
API and shader support, [features.md](docs/product/features.md) for product
requirements, and [privacy.md](docs/privacy.md) for data handling.

## Licensing

Sakuro is distributed under the [GNU General Public License v3.0](LICENSE).
The `foss` product build excludes libmpv; the `full` reference build includes
it and is larger. Vendored shaders, the Inter font and the libass stack retain
their original licenses under [licenses/](licenses). FFmpeg's license files are
in its submodule.

Review [architecture.md](docs/architecture.md) for licensing notes around engines, flavors, and third-party dependencies.

## Translations

We use [Weblate](https://hosted.weblate.org/projects/sakuro/) to translate Sakuro.
Choose your language and a component to translate or review strings in your
browser. No coding experience is needed.

- **Player**, **Library** and **Settings** cover the main app interface.
- [Store Metadata](https://hosted.weblate.org/projects/sakuro/store-metadata/)
  includes the app title, short and full descriptions, and release notes.

Please keep placeholders like `%1$s` intact. If a string is unclear, leave a
comment in Weblate so we can explain where it appears.

## Contributing

Small, focused contributions are welcome: build issues, documentation corrections, reproducible playback bugs, benchmark improvements, and test-backed engine fixes are easiest to review.

Before opening a pull request, read [CONTRIBUTING.md](.github/CONTRIBUTING.md) and the [Code of Conduct](.github/CODE_OF_CONDUCT.md).

For security reports, please follow [SECURITY.md](.github/SECURITY.md) and do not open a public issue.

When reporting playback or quality problems, include:

- Device/OS details for playback and shader issues.
- Whether the issue is in the Media3 product path or the libmpv reference path.
- Video codec, resolution, and container when relevant.
- Logs or screenshots for visual/rendering bugs.
