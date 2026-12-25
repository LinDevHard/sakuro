# Contributing To Sakuro

Thanks for taking the time to improve Sakuro. The project is still early, so the most useful contributions are focused, reproducible, and easy to review.

## Branches and CI

Start feature, fix, performance and refactoring branches from `develop` and open PRs
against it. Both `develop` and `main` require a passing check and a PR. No approval
is required. Force pushes and branch deletion are disabled.

- `fast-verify` runs the module graph check, Android host and JVM tests, detekt and
  Compose string checks. Run `bundle exec fastlane android fast_ci` locally.
  Documentation-only changes skip Gradle. Native source changes run the full suite.
- At 02:17 UTC the default branch (`develop`) runs the full suite. Merging a feature
  does not trigger a second fast run. Merging a change to the build files does run
  `Warm Gradle cache`, so later PRs do not start with a cold dependency cache.
- Promote `develop` to `main` by PR using a merge commit to preserve shared history.
  The required `verify` check runs `bundle exec fastlane android ci`, including release
  lint, license checks and unsigned F-Droid APK assembly and validation. Pushes to
  `main` also run this suite. Merge urgent main fixes back into develop via PR.
- Tag releases on `main` only. For manual publishing select `main` and supply the
  existing version tag. Release jobs build native code from source without restoring
  verification intermediates.

## Good First Contributions

- Documentation corrections.
- Build or setup fixes.
- Small UI polish with screenshots.
- Reproducible playback bugs with device details.
- Test-backed fixes in `core/*`.
- `sakuro-bench` methodology, report, or metric improvements.

Large engine changes, dependency swaps, architecture changes, and new product surfaces should start as an issue or discussion before a pull request.

## Development Setup

Requirements:

- JDK 21. Gradle runs on it whatever `JAVA_HOME` points at (`gradle/gradle-daemon-jvm.properties`); the code still compiles to Java 17 bytecode.
- Android SDK with `local.properties` pointing to `sdk.dir`.
- Python 3, ffmpeg with libvmaf, and mpv only when working on `tools/sakuro-bench`.

Useful commands:

```bash
./gradlew :androidApp:assembleFossDebug
./gradlew :androidApp:assembleFossRelease
./gradlew test
./gradlew detekt
# let ktlint rules fix formatting in place
./gradlew detekt -Psakuro.detekt.autoCorrect=true
```

Installing on one device or emulator from the command line, build only its ABI instead of all three (AGP does this on its own when you run from Android Studio):

```bash
adb shell getprop ro.product.cpu.abi   # e.g. arm64-v8a, x86_64
./gradlew :androidApp:installFossDebug -Pandroid.injected.build.abi=arm64-v8a
```

### Native libass cache

`:lib:lib_ass` builds libass and its native stack (freetype, harfbuzz, fribidi, fontconfig, expat, libunibreak) from the `third_party/libass-android` submodules, which takes several minutes per checkout. The first debug build stores the resulting debug AAR in `~/.gradle/caches/sakuro-prebuilt/maven`, keyed on the checked-out submodule commits, `tools/native/prepare-libass.sh`, the libass build scripts and the AGP/NDK/CMake versions. Debug builds in any other checkout or git worktree with the same key use that AAR and skip the native build (the build log prints `libass: debug builds use the prebuilt ...`).

- Release builds (`assembleFossRelease`, F-Droid, the fastlane lanes) never use the cache: they always build every native byte from source.
- The cache is off on CI (`CI` set) and with `-Psakuro.libass.prebuilt=false`. Pass that flag when you edit files inside `third_party/libass-android`, since uncommitted submodule edits are not part of the key.
- Delete `~/.gradle/caches/sakuro-prebuilt` to drop every cached build.

Desktop UI sandbox:

```bash
./gradlew :desktopApp:run
```

Benchmark tooling:

```bash
cd tools/sakuro-bench
./sakuro-bench --version
```

## Pull Request Expectations

- Keep the scope narrow.
- Describe the user-visible change and the risk.
- Include tests when changing core logic, parsing, presets, detection, settings, or benchmark metrics.
- Include screenshots or short screen recordings for UI changes.
- Include device, Android version, engine, codec, resolution, and preset details for playback changes.
- Update docs when behavior, commands, supported modes, or public workflows change.
- Do not include generated artifacts, local captures, APKs, reports, `.venv`, `.gradle`, or IDE files.

## Code Style

- Follow the existing Kotlin and Compose style.
- Prefer small functions and explicit state over cleverness.
- Keep platform-specific behavior in the correct source set.
- Keep `core/*` free of UI dependencies.
- Use `PlayerEngine` and shared abstractions instead of reaching into concrete engines from UI.
- For shader and benchmark work, document assumptions and limitations.

## Testing Guidance

Run the smallest useful check first, then broaden when the change touches shared behavior.

- Pure Kotlin logic: relevant module test plus `./gradlew test` before submitting.
- Android engine or app wiring: at least `./gradlew :androidApp:assembleFossDebug`.
- Release-sensitive changes: `./gradlew :androidApp:assembleFossRelease`.
- Static/style cleanup: `./gradlew detekt`.
- Upscale quality changes: include `sakuro-bench` output or explain why it is not applicable.

## Licensing

By contributing, you agree that your contribution is provided under the repository license. Do not submit code, assets, shaders, models, or generated files unless you have the right to license them for inclusion in this project.

Third-party assets must include their source, license, and any required attribution.

## Conduct

All participation is covered by the [Code of Conduct](CODE_OF_CONDUCT.md).
