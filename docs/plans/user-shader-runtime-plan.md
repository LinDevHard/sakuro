# Universal mpv user-shader runtime on Media3 — parity plan

Original goal: evolve the Anime4K-specific runtime in `engine-media3` into a
generic library for mpv user shaders (FSRCNNX, ravu, KrigBilateral, AMD
FSR/CAS ports, NNEDI3, Adaptive Sharpen, ArtCNN, …), targeting functional
parity with the mpv/libplacebo `.hook` format (the
[custom-shader specification](https://libplacebo.org/custom-shaders/)). The
library extraction and phases 1–6d are complete. Performance and broad parity
validation in phases 7–8 remain open; arbitrary shader compatibility is not
guaranteed.

The Anime4K port (package `engine/engine-media3/.../anime4k/`) already validated the hard
parts on device: multi-pass FP16 graph inside one `BaseGlShaderProgram`, RPN size planning,
`//!WHEN` gating, HOOKED aliasing. VMAF parity with mpv confirmed by sakuro-bench. That
runtime becomes the seed of the generic one.

## Spec coverage (updated 2026-12-10)

The phase narratives below record what was true when each phase finished. This
table reflects the current runtime in `:lib:media3-usershader`.

| Feature | mpv/libplacebo | Current runtime | Delivered in |
|---|---|---|---|
| `//!DESC/BIND/SAVE/WIDTH/HEIGHT/WHEN/COMPONENTS` | ✓ | ✓ | — |
| `//!HOOK` multiple per pass | up to 16 | supported | 1 |
| RPN ops | `+ - * / % > < = !` (fuzzy `=`) | supported | 1 |
| Per-bind symbols | `_tex _texOff _raw _pos _size _pt _off _mul _rot _map _gather` | supported; gather requires ES 3.1 | 1, 5 |
| Globals | `frame random input_size target_size tex_offset linearize() delinearize()` | supported for the implemented stages | 1–3 |
| `//!OFFSET <x y \| ALIGN>` | ✓ | supported | 2 |
| Hook points | `RGB LUMA CHROMA ALPHA XYZ CHROMA_SCALED ALPHA_SCALED NATIVE MAIN MAINPRESUB LINEAR SIGMOID PREKERNEL POSTKERNEL SCALED PREOUTPUT OUTPUT` | frame stages and virtual RGB/luma/chroma/alpha planes; XYZ-only hooks are skipped | 2–3 |
| `//!TEXTURE` blocks (`SIZE FORMAT FILTER BORDER DATA`) | ✓ | 1D/2D and storage textures; 3D unsupported | 4–5 |
| `//!COMPUTE` (compute shaders, `out_image`) | ✓ | supported on ES 3.1; physical-device validation remains | 5 |
| `//!BUFFER` blocks (UBO/SSBO, `VAR`, `STORAGE`) | ✓ | supported in ES 3.1 compute passes | 5b |
| `//!PARAM` blocks (tunables, ENUM/DYNAMIC/CONSTANT/DEFINE) | ✓ | supported; `DYNAMIC` values change live, others are baked per effect; UI controls | 6b–6e |
| User shader files (not just vendored assets) | `glsl-shaders=` | import and bundled registry | 6–6c |

## Architecture decisions

**Placement.** Phase 1 creates package `engine/engine-media3/.../usershader/` (generic,
no Anime4K knowledge). `anime4k/` shrinks to preset policy (`Anime4KChain`: profile →
`.glsl` files). Extraction into a standalone Gradle module (potentially open-sourceable
`media3-mpv-shaders`) is deferred until the API stabilizes — cheap to do later.
**Update 2026-12-24:** the module now lives in its own repository,
[media3-usershader](https://github.com/LinDevHard/media3-usershader), with its tests
and libplacebo oracle. Sakuro uses the Maven Central artifact.

**Update 2026-11-09:** extracted into `:lib:media3-usershader` (package
`com.rinwave.media3.usershader`, Kotlin explicit API mode). Public surface:
`MpvUserShaderParser.parse`, `ShaderDocument` (`merge`, `params`, `isEmpty`,
`passCount`), `ShaderParam`, `UserShaderGlEffect`, `ShaderGraphRuntimeStats`,
`UserShaderValidator`, `UserShaderException`; everything else stays `internal`.
Shader assets (Anime4K, bundled CAS/ravu) stay in engine-media3; the library's
tests read them from there as a regression corpus.
`UserShaderGlEffect(targetSize = …)` sets the `OUTPUT` pseudo-texture and the
`target_size` uniform to the real display size, so `//!WHEN`-gated upscalers
skip themselves when the screen is not larger than the source. Without it,
`OUTPUT` stays 4× the input (every upscale gate open).
Sakuro applies the screen limit itself (`DisplayUpscaleLimit` in core-upscale,
setting "Limit upscaling to screen", on by default): for preset chains it lowers
or drops the `Upscale` pass so its `Presentation` never renders past the panel;
for explicit shader chains it passes the fit-to-screen size as `targetSize`. The
panel size comes from `Display.Mode` (Android TV renders UI at 1080p on 4K
panels). The engine default is unlimited, so the on-device bench is unaffected;
the player shows a short banner when the limit kicks in.
**Device capabilities (2026-11-09):** `GpuCapabilities.probe()` reads the ES
version, renderer and FP16 render-target support once in an offscreen context
(`DeviceGpu` in engine-media3, warmed at app start).
`UserShaderValidator.check(source|document, gpu)` returns `Ok`, `Invalid` (broken
everywhere — import rejects it) or `Unsupported` (valid, but this GPU lacks ES 3.1
or FP16 — import keeps it with a warning, since mpv or another device may run
it). `ShaderInspector.support()` feeds the preset editor chips and the imported
list; the debug overlay and the bench bundle (`device.gpu`) show the probe.
**Still images (2026-11-09):** `UserShaderImageProcessor(document, paramValues,
targetSize)` runs the same graph on a `Bitmap` in its own offscreen ES 3 context
(`OffscreenEgl`, shared with the GPU probe) and returns
`UserShaderImageResult(bitmap, stats)`. It is `Closeable`, serialized, and meant
for a background thread. Output alpha is 1 (transparency is dropped), input is
treated as sRGB, and both sides must fit `GL_MAX_TEXTURE_SIZE`. The library's
first instrumented tests (`src/androidTest`, `connectedDebugAndroidTest`) cover
orientation and colours, ×2 passes, real ravu-r3 and the `targetSize` gate on
the device GPU, and `UserShaderOracleTest` compares against libplacebo (phase 8);
they reuse `src/test/resources` as assets.

**Stage model.** Media3 hands us one RGB texture after decode; mpv hooks a richer pipeline.
Mapping:

- `MAIN`/`MAINPRESUB`/`NATIVE`/`PREKERNEL` — one evolving frame slot (today's
  canonicalization), since our runtime *is* the scaler and there is no subtitle blending
  inside the video pipeline.
- `LINEAR`/`SIGMOID` — emulated: when a pass hooks them, the planner inserts
  linearize/sigmoidize passes around it (transfer function of the SDR working space;
  Media3 SDR effects see electrical RGB — verified by the Anime4K port).
- `POSTKERNEL`/`SCALED`/`PREOUTPUT`/`OUTPUT` — run at present stage, after the frame slot
  reaches final size. `OUTPUT` size = Media3 output size.
- `LUMA`/`CHROMA`/`RGB`/`ALPHA` (+`_SCALED`) — **virtual planes**: decompose the RGB input
  (BT.709/601 by video colorspace) into a full-res luma texture and a chroma texture, run
  plane-hooked passes at plane resolution, recombine before `MAIN` passes. *Known
  deviation from mpv*: mpv hooks real decoder planes before chroma upsampling; Media3's
  EGL sampling already upscaled chroma. Functionally equivalent for luma-driven shaders
  (FSRCNNX/ravu/ArtCNN hook LUMA); chroma shaders (KrigBilateral) get already-upsampled
  chroma — documented, benchmarked in phase 8.
- `XYZ` — not emulated (no XYZ sources in scope); passes hooking only XYZ are skipped,
  same as mpv skips hooks for absent textures.

**Capability tiers.** ES 3.0 is the floor (FP16 render targets — already probed).
`//!COMPUTE`, `//!BUFFER` SSBO, `textureGather`, `TEXTURE STORAGE` need ES 3.1: probe the
actual context version at `configure()` (Android returns the highest 3.x for
`EGL_CONTEXT_CLIENT_VERSION 3`), emit `#version 310 es` and `NAME_gather` only when
available. A shader needing unavailable features degrades per-chain to passthrough with a
log tag (existing pattern), never breaks playback.

**Execution.** Keep the single-`BaseGlShaderProgram` render-graph design: Media3 sees one
effect; all passes (fragment or compute) run in `drawFrame` on internal FP16 FBOs / images.
`configure()` re-plans on size change; `//!WHEN` with `PARAM`s that change at runtime
re-plans on demand.

## Phases

1. ✅ **Generalize the core** (2026-07-08) — runtime moved to `usershader/`
   (`UserShaderProgram`, `ShaderGraphPlanner`, …); block-based parser returns a
   `ShaderDocument` (passes + TEXTURE/BUFFER/PARAM blocks parsed, execution later);
   multi-`//!HOOK`; full RPN op set; full per-bind symbol set + globals; frame
   counter/random uniforms. Unsupported executor features fail the plan with
   `UserShaderException` → passthrough. Log tag is now `UserShader`.
2. ✅ **Frame-stage graph** (2026-07-08) — full frame-stage hook set with mpv
   pipeline firing order (`NATIVE→MAIN→LINEAR→SIGMOID→PREKERNEL→POST…`), post-scale
   slot presented after MAIN, synthetic linearize/sigmoidize brackets,
   `//!OFFSET`/`ALIGN` accumulation compensated at present, resizability
   enforcement, `NATIVE_CROPPED` pseudo-texture. *Acceptance checked statically:
   adaptive-sharpen and SSimSuperRes parse+plan unmodified (test fixtures in
   `src/test/resources/usershader/`); Anime4K graph verified on emulator
   (854×480→1708×960, no passthrough). Note: Anime4K De-Ring-Clamp now fires last
   (true mpv order) — re-bench in phase 8.*
3. ✅ **Virtual planes** (2026-07-09) — LUMA (full-res Y) and CHROMA (half-res
   CbCr, BT.709 full-range) synthesized on demand from the RGB frame, plane
   hooks fire first and may resize their plane, `CHROMA_SCALED` via a synthetic
   upscale, planes merged back into MAIN at the final LUMA size only when a
   hooked pass wrote a plane in place (no chroma round-trip otherwise); binding
   a plane from any pass forces extraction. *Acceptance: FSRCNNX x2 plans to a
   ×2 frame through the LUMA plane, KrigBilateral plans with chroma upscaled to
   the luma size (fixtures in `src/test/resources/usershader/`); all 28
   generated fragments for the four fixture chains validate as GLSL ES 3.00
   with glslang (see `FragmentDumpTest`). On-device visual check pending a way
   to select these chains in the app (phase 6).*
4. ✅ **`//!TEXTURE`** (2026-07-09) — LUT upload at configure (1D/2D; float and
   unorm formats via `ShaderTextureFormats`, validated data size at plan time),
   FILTER/BORDER mapping, samplers named by the bare bind name (mpv-style:
   `texture(ravu_lut3, …)` works), `texOff` is a macro with `vec2()` conversion
   as in mpv. Classic-mpv `16f` formats carry float32 payload (ravu), `16hf` are
   true halves. 3D and `STORAGE` textures still degrade (phase 5+).
   *Acceptance: ravu-r3 (fragment) parses+plans (×2 through LUMA, OFFSET −0.5)
   and all 35 generated fragments for the five fixture chains validate with
   glslang.*
5. ✅ **ES 3.1 tier — gather + compute** (2026-07-10) — `RuntimeCapabilities`
   probed from the GL context at configure; `NAME_gather` macros and
   `#version 310 es` when available; `//!COMPUTE` passes compile as compute
   shaders (`out_image` at binding 0, `NAME_pos` maps `gl_GlobalInvocationID`,
   dispatch by block size, memory barriers), render targets are immutable
   (`glTexStorage2D`) as image load/store requires. Chains needing compute on an
   ES 3.0 context degrade to passthrough. *Acceptance: ravu-lite-r3
   (compute + LUT) plans to ×2 and its generated compute shader validates with
   glslang alongside all 39 fixture shaders.*
   **5b** ✅ (2026-07-10) — `//!BUFFER` blocks (std430 SSBOs and std140 UBOs,
   zero-initialized, persistent across frames, deterministic binding points via
   `ShaderBindings`, sizes from `BufferLayout`) and `//!TEXTURE … STORAGE`
   images (immutable, persistent, memory qualifiers derived from how each pass
   body uses the image — ES 3.1 demands `readonly`/`writeonly` except `r32f`).
   Both are compute-pass-only, matching the ES 3.1 stage guarantees; fragment
   or ES 3.0 use degrades honestly. nnedi3 (2× compute doublings with half-texel
   offsets) and a synthetic stats fixture (SSBO histogram + pooled storage
   image) plan and validate; **45 generated shaders** across 8 fixtures are
   glslang-clean. *Known gap kept deliberately: 3D `//!TEXTURE` (no known user
   shaders use it; Media3's `GlProgram` cannot bind `sampler3D`).*
6. ✅ **User-facing** (2026-07-10) — `.glsl`/`.hook` import via SAF into
   `filesDir/shaders/user` (shared by both engines), validated at import time by
   `UserShaderValidator` with the rejection reason shown in the UI;
   `UpscaleProfile.shaderChain` (ordered file names) with an ordered chip picker
   in the preset editor; Media3 loads the chain through the generic runtime,
   mpv gets the same files as `glsl-shaders` paths. *Verified end-to-end on the
   emulator: FSRCNNX imported through the system picker, chained into a preset,
   14 passes load and render (pixel-diff vs Off: 23% of the video band).*
   **Later resolved:** the debug overlay's target size initially ignored
   chains. `EffectChainTelemetry` now reports configured graph output and
   passes; see `engine/engine-media3/.../EffectChainTelemetry.kt`.
   **6b** ✅ **`//!PARAM` runtime** (2026-07-11) — effective values (overrides
   clamped to `//!MINIMUM`/`//!MAXIMUM`, defaults otherwise) are baked into the
   generated GLSL as constants/defines and feed the planner's RPN resolver, so
   `//!WHEN` gates react to values; values are fixed per effect instance —
   changing one rebuilds the effect, like mpv recompiling on a
   `glsl-shader-opts` change (`UserShaderGlEffect(document, paramValues)`).
   engine-mpv runs classic `vo=gpu`, which predates `//!PARAM`:
   `MpvShaderMaterializer` strips the blocks and bakes per-pass `#define`s with
   the same clamped values, so one canonical `.glsl` serves both engines (and
   imported `//!PARAM` shaders now work on mpv at all). A live tunables UI
   was deferred here and delivered in phase 6d below.
   **6c** ✅ **Bundled shader registry + parametric passes** (2026-07-11) —
   `BundledShaders` (core-upscale): vendored shaders addressable in
   `shaderChain` by file name next to imports (an import shadows a bundled
   name); registry rows carry role/cost/ES-tier/`strengthParam`. Vendored:
   AMD FidelityFX CAS (MIT, modified: no-scale `//!WHEN` gates removed,
   `SHARPENING` → `//!PARAM`), ravu-r3 + ravu-lite-r3 (LGPL-3.0, unmodified),
   Sakuro_Denoise_Bilateral (own, `//!PARAM intensity`), plus the Anime4K set
   exposed for manual chains. The abstract Denoise/Upscale/Sharpen passes now
   resolve through `ParametricChain` (one table for both engines): denoise →
   Sakuro bilateral, upscale → ravu-r3 ×2 (+`Presentation` trim to the exact
   factor on Media3), sharpen → CAS; slider strengths map 1:1 onto `//!PARAM`s,
   so the sliders finally change the picture continuously and identically on
   both engines. The legacy single-pass ES 1.00 Sharpen/Denoise effects and the
   mpv `sharpen` property path are gone (the property survives only in the
   shaders-unavailable degrade path). *Verified: unit tests across core-upscale
   (`ParametricChainTest`), engine-media3 (`BundledShaderAssetTest`, planner
   param gates), engine-mpv (materializer, render config); on-device visual
   check pending phase 8 benching.*
   **6d** ✅ **Tunables UI + shader without a preset** (2026-08-16) —
   `ShaderInspector` (core contract, implemented by `Media3ShaderInspector`
   over the same parser the runtime uses) reports each shader's `//!PARAM`
   blocks; `UpscaleProfile.shaderParams` stores per-shader overrides and both
   engines bake them in. The preset editor draws a slider per tunable of the
   chain; the player's preset sheet can apply a single shader with no preset
   at all and move its values while the video plays. *Verified on the
   emulator end to end: a slider at 0.68 reached the mpv-deployed file as
   `#define SHARPENING 0.6771589`.*
   **6e** ✅ **Live `DYNAMIC` params** (2026-12-28) — a profile that differs from
   the running one only in `DYNAMIC` values updates `UserShaderGlEffect.parameters`
   instead of re-preparing the player (`LiveShaderParams` in engine-media3). The
   bundled CAS and denoise declare their strength `DYNAMIC`, so parametric
   strengths are live too. Static params, params that size or gate a pass, and a
   name declared by several files of one chain still rebuild; the player applies
   those when the slider is released. Parsed files are kept in
   `ShaderDocumentCache`. engine-mpv still bakes every value.
7. **Perf & adaptivity** — early FP16/3.1 probing, RTT budget per chain,
   `AdaptiveController` degradation (drop passes like mpv never does — our advantage),
   profiling on real hardware.
8. **Validation** — sakuro-bench matrix: each supported shader on Media3 vs the same chain
   on engine-mpv (VMAF/ringing/SSIM), plus on-device visual checks. Parity report kept in
   this doc.
   *Pixel oracle (2026-12-04):* `UserShaderOracleTest` (androidTest) holds the
   runtime to libplacebo's own renderer. `tools/shader-oracle/placebo_oracle.c`
   runs a shader through `pl_mpv_user_shader_parse` + `pl_render_image`
   (Vulkan/MoltenVK), and `make-fixtures.sh` regenerates the reference PNGs in
   `src/androidTest/assets/oracle/`. The cases live in one file,
   `src/androidTest/assets/oracle-cases.txt` (one line per shader: input,
   scale, planes, `pixels`/`geometry` checks, tolerances); the script and the
   parameterized test both read it, and `OracleCasesTest` (JVM) fails when a
   case lacks its reference or a reference outlives its case.
   Results on the emulator (8-bit steps):

   | Case | max | mean | pixels > 2 |
   |---|---|---|---|
   | Anime4K Upscale CNN x2 S (MAIN) | 1 | 0.021 | 0 |
   | Anime4K Restore CNN S (MAIN) | 1 | 0.015 | 0 |
   | FSRCNNX x2 (LUMA) | 1 | 0.035 | 0 |
   | adaptive-sharpen (OUTPUT) | 17 | 0.061 | 0.99% |
   | ravu-lite-r3 (LUMA, compute + LUT) | 14 | 0.111 | 1.31% |

   The last two deviate along edges only; the cause is not yet known.
   ravu-r3 and nnedi3 (LUMA doublers with `//!OFFSET -0.5`) have no
   libplacebo reference: given YCbCr planes, libplacebo leaves their output
   about half a pixel off (bar edges at −0.48 / −0.56 px, where a bilinear
   2x and its own offset-free ravu-lite land at 0.00), probably through its
   plane-alignment rounding in `pass_read_image`. Ours lands at 0.00 / −0.04,
   and the test checks the edge geometry of all four luma doublers instead.
   Samplers now read level 0 explicitly (`textureLod`), as libplacebo does.

## Risks / open questions

- Media3 working color space for HDR input differs (linear); plane emulation and
  `linearize()` must branch on `useHdr` — HDR shader support is explicitly *after* SDR parity.
- Emulator `glReadPixels` 1282 (found and worked around 2026-12-04): in the full
  androidTest suite, `keepsGeometry[ravu-lite-r3]` failed about every other run
  with `GL error 1282` after `glReadPixels` in `UserShaderImageProcessor`. Cause:
  a gfxstream guest-encoder bug, not our GL use. The encoder validates
  `glReadPixels` against a per-texture `type` that only `glTexImage*` sets;
  `glTexStorage2D` leaves it uninitialized, so a fresh RGBA8 storage texture
  often inherits the `GL_FLOAT` of a freed record (here the previous ravu
  processor's LUT). Host queries report a correct RGBA8 attachment, yet
  `UNSIGNED_BYTE` reads fail while spec-invalid `FLOAT` reads pass. A pure-GLES
  repro (free `GL_FLOAT`-uploaded textures in one context, read a `glTexStorage2D`
  RGBA8 texture in a new one) fails 92–96/100; with `glTexImage2D` it fails 0/100.
  The `glGetError`-everywhere probes likely hid it by changing heap reuse.
  Workaround: the processor allocates its readback target with `glTexImage2D`
  (`allocateReadbackStorage`); `ReadbackStorageTest` guards it. FP16 pass targets
  keep `glTexStorage2D` (image store needs it) and are never read back. Not yet
  seen on a physical device; real drivers do no such client-side check.
- Compute-shader dispatch inside Media3's GL thread is untested on-device (context is
  shared; `glDispatchCompute` + `glMemoryBarrier` should be safe — verify early in phase 5).
- `//!WHEN` referencing `PARAM`s makes plans dynamic; cache plans per (size, param-set).
- Chroma deviation (see stage model) may hurt chroma-only shaders; measure, don't guess.
