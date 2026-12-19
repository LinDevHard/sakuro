# Media3 user shaders

`:lib:media3-usershader` runs mpv/libplacebo-style user shaders in an Android
Media3 video pipeline. It parses `.glsl`/`.hook` source into a render graph and
exposes the whole graph as one `GlEffect`. It can also process a `Bitmap` in an
offscreen GL context. The module is used as a Gradle project dependency; it is
not published as a separate artifact.

## Add to an Android module

```kotlin
dependencies {
    implementation(project(":lib:media3-usershader"))
    implementation(libs.media3.exoplayer) // if the consumer creates an ExoPlayer
}
```

The library exports `media3-common` and `media3-effect`. Use the same Media3
version throughout the application. The API package is
`com.rinwave.media3.usershader`.

## Minimal video example

Given an existing `ExoPlayer` and shader text loaded by the application:

```kotlin
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.rinwave.media3.usershader.MpvUserShaderParser
import com.rinwave.media3.usershader.ShaderCheck
import com.rinwave.media3.usershader.UserShaderGlEffect
import com.rinwave.media3.usershader.UserShaderValidator

@UnstableApi
fun applyUserShader(player: ExoPlayer, source: String) {
    val document = MpvUserShaderParser.parse(source)
    when (val check = UserShaderValidator.check(document)) {
        ShaderCheck.Ok -> player.setVideoEffects(listOf(UserShaderGlEffect(document)))
        is ShaderCheck.Invalid -> error(check.reason)
        is ShaderCheck.Unsupported -> error(check.reason)
    }
}
```

For example, `source` can be read from an asset containing this copy pass:

```glsl
//!DESC copy
//!HOOK MAIN
//!BIND HOOKED
vec4 hook() { return HOOKED_tex(HOOKED_pos); }
```

`check(document)` validates the shader against the runtime's full ES 3.1
capability set; it does **not** verify the current device. To check a device,
call `GpuCapabilities.probe()` off the main thread and pass the result to
`check(document, gpu)`. A null probe result means an ES 3 context could not be
created. Inspect `ShaderCheck.Invalid` and `ShaderCheck.Unsupported` separately:
the former is a malformed or unplannable graph, while the latter needs GPU
features this device lacks.

## Public API

| API | Purpose |
| --- | --- |
| `MpvUserShaderParser.parse(source)` | Parse one shader file into a `ShaderDocument`; throws `UserShaderException` for malformed input. |
| `ShaderDocument.merge(documents, parameterValues)` | Concatenate files in order; optional per-file parameter overrides are index-aligned. `EMPTY`, `params`, `passCount` and `isEmpty` are also public. |
| `UserShaderValidator.validate(source)` | Return an error string for an invalid graph, or `null`; does not check device support. |
| `UserShaderValidator.check(source/document, gpu)` | Return `ShaderCheck.Ok`, `Invalid(reason)` or `Unsupported(reason)`. |
| `GpuCapabilities.probe()` | Inspect ES version and FP16 framebuffer support in an offscreen context; may return `null`. |
| `UserShaderGlEffect(document, paramValues, targetSize, onConfigured)` | Supply one Media3 `GlEffect` for a complete chain. `onConfigured` receives `ShaderGraphRuntimeStats` on the Media3 GL thread. |
| `UserShaderImageProcessor(document, paramValues, targetSize)` | Process a `Bitmap` without a player; `process(input)` returns a `UserShaderImageResult` with the output bitmap and graph stats. Close the processor after use. |

`ShaderDocument` is created through parsing or merging, not through its
constructor. `ShaderParam` exposes parameter metadata and `effective(override)`.
`ShaderGraphRuntimeStats` reports output size, executed passes and an optional
`degradedReason`; a non-null reason means the graph fell back to a plain copy.

Parameter overrides (`Map<String, Float>`) and `targetSize` are fixed for an
effect's lifetime. Build a new effect to change them. `targetSize` is Media3's
display size for `OUTPUT` and `target_size` expressions, **not** a final resize
operation. When omitted, `OUTPUT` is assumed to be 4× the input so upscale
conditions remain open. Pass a positive `Size` when the display size is known.

## Supported shader format

The parser accepts mpv user-shader blocks with contiguous `//!` directives
followed by GLSL. The runtime supports:

- Pass directives `//!DESC`, `//!HOOK` (including several hooks per pass),
  `//!BIND`, `//!SAVE`, `//!WIDTH`, `//!HEIGHT`, `//!WHEN`, `//!COMPONENTS` and
  `//!OFFSET` (coordinates or `ALIGN`). Size and condition expressions use
  the supported RPN operators `+ - * / % > < = !`.
- Frame hooks and virtual `RGB`, `LUMA`, `CHROMA`, `ALPHA` planes, including
  scaled variants. Per-bind texture helpers and the common frame, size and
  colour conversion globals are available; texture gather needs ES 3.1.
- `//!TEXTURE` blocks with `//!SIZE`, `//!FORMAT`, `//!FILTER`, `//!BORDER` and
  hex texel data for 1D/2D textures; `//!STORAGE` images need ES 3.1.
- `//!PARAM` blocks with `//!TYPE` (`ENUM`, `DYNAMIC`, `CONSTANT`, `DEFINE`),
  `//!MINIMUM`, `//!MAXIMUM` and a default value.
- `//!COMPUTE` passes and `//!BUFFER` blocks with `//!VAR` and optional
  `//!STORAGE` on ES 3.1.

See the [runtime plan](../../docs/plans/user-shader-runtime-plan.md)
for the full feature matrix and implementation details.

## Known limits

- Android OpenGL ES 3.0 with renderable FP16 targets is the minimum. Compute,
  storage images, SSBOs and texture gather require ES 3.1. A chain that cannot
  run on the current GPU falls back to a plain copy; inspect
  `ShaderGraphRuntimeStats.degradedReason` and device logs.
- 3D `//!TEXTURE` data is unsupported. `XYZ`-only hooks are skipped. Virtual
  luma/chroma planes are reconstructed from Media3's RGB frames, so chroma
  processing can differ from mpv's decoder-plane hooks.
- The image processor treats input as sRGB and returns opaque output: alpha is
  lost. Run its blocking `process()` off the main thread, keep input/output
  within `GL_MAX_TEXTURE_SIZE`, and close it when finished.
- Broad physical-device performance and mpv image-parity validation remain
  open. See [remaining work](../../docs/plans/user-shader-runtime-plan.md).

## Checks

From the repository root:

```bash
./gradlew :lib:media3-usershader:testDebugUnitTest
./gradlew :lib:media3-usershader:connectedDebugAndroidTest
```

The second command needs a connected Android device or emulator and covers
the actual GL path.
