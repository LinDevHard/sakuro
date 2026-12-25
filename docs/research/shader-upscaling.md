# Upscaling shaders for the player: state and measurements

Research date: 24 December 2026. Runtime: `media3-usershader` 0.2.0 on Media3
1.12.0-rc02. This is the starting point for choosing and optimising shaders in
Sakuro. Every number in the tables comes from `sakuro-bench shader-run`; to
repeat them, see [Reproducing](#reproducing). Statements marked *hypothesis* were
not tested.

## Summary

- **Anime4K S is still a sound default.** At 720p to 1080p it costs 4 to 6 ms on both
  test GPUs. Nothing measured beats its quality by more than 1.6 VMAF-NEG points.
- **CuNNy fast DS is the best candidate for a better anime preset.** On compressed
  input it gains 0.8 to 1.0 points over Anime4K S. In the best build for each GPU it
  costs about 8 ms. It is LGPL-3.0 and is not shipped today.
- **SGSR 1 is the best candidate for weak devices.** It takes about 0.5 ms, roughly a
  tenth of Anime4K S, and is far better than bilinear.
- **ArtCNN is too heavy for these GPUs as published,** for
  little gain: only its DS build scores above CuNNy, by about half a point. C4F16 needs 69 ms per 720p frame on Mali and 378 ms on Adreno; a
  23.976 fps frame lasts 41.7 ms.
- **Half precision is the largest speed-up found:** 1.9 to 5.2 times for ArtCNN C4F16
  with almost no quality change. It does nothing for Anime4K, and the best build
  differs between GPU vendors.
- **A shader that runs without errors can still draw garbage.** Two chains did so on
  Adreno. No chain should ship before its picture has been compared on both vendors.
- **RAVU r3 loses quality in our output step.** See
  [Hazards](#hazards-and-defects-found).

## What Sakuro ships

- The anime presets run Anime4K Clamp Highlights and Upscale CNN x2 S. The
  bundled registry adds Upscale M, Restore S/M, RAVU, RAVU Lite, CAS and two
  bilateral denoisers. Users can import other mpv shaders.
- Chains run on OpenGL ES 3.1 inside the Media3 effect pipeline. Every
  intermediate texture is RGBA16F, and shader code defaults to `highp`.
- `AdaptiveController` steps a preset down on heat, low battery and dropped
  frames. For Anime HD (one 1.5× upscale pass) levels 1 and 2 change nothing, so
  the first effective step is level 3, processing off.
- The GPU model is not used to choose a preset.

## The field

| Solution | Kind | Licence | Fit for Sakuro |
| --- | --- | --- | --- |
| [Anime4K](https://github.com/bloc97/Anime4K) | Small CNNs, fragment | MIT | Shipped. Repository last updated in August 2024 |
| [RAVU](https://github.com/bjin/mpv-prescalers) | Trained filter, LUT | LGPL-3.0 | Shipped, for general content |
| [ArtCNN](https://github.com/Artoriuz/ArtCNN) | CNN, compute, luma | MIT | Active. C4F16 has about 12k parameters, C4F32 about 48k |
| [CuNNy](https://github.com/funnyplanter/CuNNy) | Tiny CNN, compute, luma | LGPL-3.0 | Many sizes; 8-bit `dp4a` builds need Vulkan |
| [SGSR 1](https://github.com/SnapdragonGameStudios/snapdragon-gsr) | One-pass filter with sharpening | BSD-3-Clause | Cheapest useful step |
| [FSR 1](https://github.com/GPUOpen-Effects/FidelityFX-FSR) | Two-pass filter with sharpening | MIT | Close to SGSR 1 in quality at about four times the cost |
| [FSRCNNX](https://github.com/igv/FSRCNN-TensorFlow) | CNN, luma | GPL-3.0 | Not updated since 2021, not measured here |
| [AnimeJaNai](https://github.com/the-database/mpv-AnimeJaNai) | Large ONNX models | see repository | Desktop only: its fastest profile asks for an RTX 3060 for 1080p to 4K |
| [Arm ASR](https://github.com/arm/accuracy-super-resolution), SGSR 2 | Temporal, for games | MIT, BSD-3-Clause | Not applicable: they need data from a game renderer, such as motion vectors |
| [Arm NSS](https://developer.arm.com/community/arm-community-blogs/b/mobile-graphics-and-gaming-blog/posts/how-to-access-arm-neural-super-sampling) | Neural, for games | — | Takes motion vectors and depth, and needs GPUs with neural accelerators due from late 2026 |

Among Android players, [mpvEx](https://github.com/marlboro-advance/mpvEx) builds
Anime4K modes into libmpv, and its users are asking for
[more upscalers](https://github.com/marlboro-advance/mpvEx/issues/784), NNEDI3 and
FSRCNNX by name.

Research on mobile super-resolution mostly targets single images. The
[NTIRE 2026 mobile challenge](https://arxiv.org/abs/2604.17306) scored speed on a
Dimensity 8400 from 128×128 to 512×512. That input has about 1.8 % of the pixels of a
720p frame, so its results do not carry over to video.

## Measurements

### Method

- **Devices.** Pixel 9 Pro XL (Tensor G4, Mali-G715, Android 17) and Xiaomi
  23046RP50C (Snapdragon 8+ Gen 1, SM8475, Adreno 730, Android 15). Both were
  charging, except for the FSR 1 rows: they were measured again after its precision fix,
  with the Pixel on battery.
- **Quality.** 20 frames spread over one 1080p anime episode, downscaled with
  Lanczos to 540p and 720p, clean or through x264 CRF 27, then upscaled on the
  device to 1080p. Chains double the size, so 720p input is rendered at 1440p and
  reduced bilinearly. VMAF-NEG is the main metric because it discounts gains made by
  sharpening alone. Brackets hold the mean difference to Anime4K S,
  paired per frame, and its 95 % bootstrap interval.
- **Cost.** Overlapping batches keep the GPU busy. Timing starts once the frame time
  stops improving, and the median of three rounds in random order is reported.
- **Playback pace.** One frame every 41.7 ms (23.976 fps), without decoding or display.
- **Self-checks.** Scores are compared between the two GPUs. The baseline is measured
  twice under two names. The master scored against itself gives 97.4 VMAF-NEG. A
  blank output after a run marks the result as failed. GPU timer queries check the wall
  clock.

`fp16` rows are our variant with `mediump` arithmetic and `highp` coordinates.
`fetch` rows read textures directly instead of copying them into `shared` memory.

### Quality

| Chain | 540p clean | 540p CRF 27 | 720p CRF 27 |
| --- | ---: | ---: | ---: |
| artcnn-c4f16-ds | 90.2 (-1.2, -1.9 to -0.1) | 81.7 (+1.2, +0.6 to +2.0) | 85.4 (+1.6, +1.2 to +2.0) |
| cunny-fast-ds-fp16 | 91.2 (-0.2, -0.6 to +0.2) | 81.3 (+0.8, +0.6 to +1.2) | 84.9 (+1.0, +0.8 to +1.2) |
| cunny-fast-ds-fetch-fp16 | 91.2 (-0.2, -0.6 to +0.2) | 81.3 (+0.8, +0.6 to +1.2) | 84.9 (+1.0, +0.8 to +1.2) |
| cunny-fast-ds | 91.2 (-0.2, -0.6 to +0.2) | 81.3 (+0.8, +0.5 to +1.2) | 84.9 (+1.0, +0.8 to +1.2) |
| cunny-fast-ds-fetch | 91.2 (-0.2, -0.6 to +0.2) | 81.3 (+0.8, +0.5 to +1.2) | 84.9 (+1.0, +0.8 to +1.2) |
| artcnn-c4f32-fp16 | 91.8 (+0.4, -0.3 to +1.3) | 81.3 (+0.8, +0.2 to +1.7) | 84.6 (+0.8, +0.5 to +1.1) |
| artcnn-c4f32-fetch-fp16 | 91.8 (+0.4, -0.3 to +1.3) | 81.3 (+0.8, +0.2 to +1.7) | 84.6 (+0.8, +0.5 to +1.1) |
| artcnn-c4f32 | 91.8 (+0.4, -0.3 to +1.3) | 81.3 (+0.8, +0.2 to +1.7) | 84.6 (+0.8, +0.5 to +1.1) |
| cunny-faster-ds-fp16 | 91.1 (-0.3, -0.7 to +0.2) | 81.2 (+0.7, +0.4 to +1.1) | 84.7 (+0.8, +0.6 to +1.0) |
| cunny-faster-ds-fetch-fp16 | 91.1 (-0.3, -0.7 to +0.2) | 81.2 (+0.7, +0.4 to +1.1) | 84.7 (+0.8, +0.6 to +1.0) |
| cunny-faster-ds-fetch | 91.1 (-0.3, -0.7 to +0.2) | 81.2 (+0.7, +0.4 to +1.1) | 84.7 (+0.8, +0.6 to +1.0) |
| cunny-faster-ds | 91.1 (-0.3, -0.7 to +0.2) | 81.2 (+0.7, +0.4 to +1.1) | 84.7 (+0.8, +0.6 to +1.0) |
| artcnn-c4f16 | 91.6 (+0.2, -0.3 to +1.0) | 81.1 (+0.6, +0.2 to +1.3) | 84.6 (+0.8, +0.6 to +1.0) |
| artcnn-c4f16-fetch | 91.6 (+0.2, -0.3 to +1.0) | 81.1 (+0.6, +0.2 to +1.3) | 84.6 (+0.8, +0.6 to +1.0) |
| artcnn-c4f16-fp16 | 91.6 (+0.2, -0.3 to +1.0) | 81.1 (+0.6, +0.2 to +1.3) | 84.6 (+0.7, +0.5 to +1.0) |
| artcnn-c4f16-fetch-fp16 | 91.6 (+0.2, -0.3 to +1.0) | 81.1 (+0.6, +0.2 to +1.3) | 84.6 (+0.7, +0.5 to +1.0) |
| anime4k-m | 91.9 (+0.5, +0.2 to +0.8) | 80.9 (+0.4, +0.1 to +0.7) | 83.8 (-0.0, -0.2 to +0.2) |
| anime4k-m-fp16 | 91.9 (+0.5, +0.2 to +0.8) | 80.9 (+0.4, +0.1 to +0.7) | 83.8 (-0.0, -0.2 to +0.2) |
| anime4k-s | 91.4 | 80.5 | 83.9 |
| anime4k-s-repeat | 91.4 (+0.0, +0.0 to +0.0) | 80.5 (+0.0, +0.0 to +0.0) | 83.9 (+0.0, +0.0 to +0.0) |
| anime4k-s-fp16 | 91.4 (-0.0, -0.0 to +0.0) | 80.5 (-0.0, -0.0 to +0.0) | 83.9 (-0.0, -0.0 to +0.0) |
| ravu-lite-r3 | 89.9 (-1.5, -1.9 to -1.1) | 79.9 (-0.6, -1.1 to -0.2) | 84.1 (+0.3, -0.0 to +0.5) |
| fsr1 | 85.7 (-5.7, -6.5 to -4.9) | 76.5 (-4.0, -5.1 to -2.8) | 83.1 (-0.8, -1.3 to -0.2) |
| sgsr1 | 84.0 (-7.4, -8.4 to -6.4) | 75.8 (-4.7, -6.1 to -3.3) | 83.3 (-0.6, -1.2 to +0.1) |
| ravu-r3 | 81.5 (-9.9, -11.1 to -8.6) | 71.2 (-9.3, -10.6 to -8.0) | 77.3 (-6.5, -7.5 to -5.6) |
| bilinear | 69.7 (-21.7, -23.7 to -19.6) | 61.3 (-19.2, -21.4 to -16.8) | 73.9 (-10.0, -11.2 to -8.7) |

Scores are from the Mali device; every chain that rendered correctly
on Adreno scored within 0.33 points there. On Adreno, CuNNy fast DS in `highp` and
ArtCNN C4F32 `fp16` drew garbage, and ArtCNN C4F32 lost the GPU context.

- `fp16` and `fetch` builds match their originals: the mean over all frames moved by at
  most 0.05 points and no single frame by more than 0.17.
- On clean 540p input the CNNs are within a point of each other. Compression, not
  network size, limits the result: the same chain loses about 10 points between clean
  and CRF 27 input.
- FSR 1 and SGSR 1 are close to each other. FSR 1 is 1.7 points ahead on clean 540p.
- SGSR 1 gets close to the CNNs at 720p but falls well behind at 540p.

### Cost at full load

Milliseconds per frame, output 1080p. Lower is better.

| Chain | Mali 540p | Mali 720p | Adreno 540p | Adreno 720p | Graph at 720p, MiB |
| --- | ---: | ---: | ---: | ---: | ---: |
| bilinear | 0.47 | 0.47 | 0.40 | 0.40 | 16 |
| sgsr1 | 0.55 | 0.51 | 0.40 | 0.41 | 16 |
| fsr1 | 1.96 | 1.96 | 1.78 | 1.78 | 32 |
| cunny-faster-ds-fetch-fp16 | 3.19 | 5.50 | 2.72 | 4.88 | 107 |
| ravu-lite-r3 | 3.21 | 5.55 | 1.85 | 3.57 | 65 |
| cunny-faster-ds-fp16 | 3.28 | 5.49 | 4.00 | 7.03 | 107 |
| ravu-r3 | 3.69 | 6.07 | 2.92 | 5.13 | 86 |
| anime4k-s-repeat | 3.85 | 5.79 | 2.33 | 4.10 | 77 |
| anime4k-s-fp16 | 3.85 | 4.76 | 2.42 | 4.17 | 77 |
| anime4k-s | 3.87 | 4.68 | 2.35 | 4.14 | 77 |
| cunny-fast-ds-fp16 | 4.63 | 8.41 | 9.83 | 17.4 | 121 |
| cunny-fast-ds-fetch-fp16 | 4.64 | 8.45 | 3.93 | 7.72 | 121 |
| cunny-faster-ds | 5.03 | 8.72 | 3.72 | 6.50 | 107 |
| cunny-faster-ds-fetch | 5.53 | 10.0 | 2.60 | 4.60 | 107 |
| anime4k-m | 6.88 | 9.10 | 3.93 | 7.23 | 120 |
| anime4k-m-fp16 | 6.92 | 8.31 | 4.09 | 6.80 | 120 |
| cunny-fast-ds | 9.98 | 17.6 | 7.01 † | 12.3 † | 121 |
| cunny-fast-ds-fetch | 11.1 | 19.2 | 5.14 | 10.5 | 121 |
| artcnn-c4f16-fp16 | 19.8 | 34.8 | 40.8 | 73.1 | 241 |
| artcnn-c4f16-fetch-fp16 | 26.5 | 48.5 | 35.6 | 78.2 | 241 |
| artcnn-c4f16 | 37.9 | 69.4 | 213 | 378 | 241 |
| artcnn-c4f16-ds | 40.1 | 65.8 | 213 | 378 | 241 |
| artcnn-c4f16-fetch | 87.9 | 143 | 47.7 | 83.1 | 241 |
| artcnn-c4f32-fp16 | 165 | 297 | 176 † | 322 † | 410 |
| artcnn-c4f32-fetch-fp16 | 232 | 409 | 382 | 670 | 410 |
| artcnn-c4f32 | 613 | 1140 | 1596 † | GPU hang | 410 |

The repeated baseline shows the noise: on the warm Pixel two runs of Anime4K S at 720p
differ by 24 %, elsewhere by about 1 %. Do not read smaller Mali differences as real.
† The picture was broken or blank on this GPU, so the time is not the cost of a working
shader. Graph memory excludes compiled programs and `shared` storage.

### At playback pace

720p to 1080p. "Late" is the share of frames that took longer than 41.7 ms.

| Chain | Mali median | Mali p95 | Mali late | Adreno median | Adreno p95 | Adreno late |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| bilinear | 5.05 | 6.35 | 1% | 2.81 | 4.72 | 0% |
| sgsr1 | 5.18 | 6.80 | 0% | 3.73 | 5.09 | 0% |
| fsr1 | 15.5 | 16.5 | 0% | 10.3 | 12.5 | 0% |
| anime4k-s | 18.3 | 31.4 | 0% | 16.3 | 18.3 | 0% |
| cunny-fast-ds-fetch-fp16 | 18.3 | 38.5 | 1% | 18.0 | 28.1 | 0% |
| anime4k-s-fp16 | 18.7 | 31.8 | 0% | 16.9 | 19.0 | 0% |
| ravu-lite-r3 | 18.7 | 34.0 | 0% | 14.0 | 15.8 | 0% |
| cunny-faster-ds-fetch-fp16 | 19.0 | 32.5 | 0% | 19.5 | 22.0 | 0% |
| cunny-faster-ds-fp16 | 20.4 | 33.1 | 0% | 28.0 | 30.0 | 0% |
| cunny-faster-ds | 20.7 | 38.5 | 3% | 26.2 | 28.0 | 0% |
| cunny-fast-ds-fp16 | 21.0 | 35.7 | 1% | 36.6 | 42.9 | 12% |
| anime4k-m | 21.3 | 31.3 | 0% | 23.8 | 26.3 | 0% |
| cunny-faster-ds-fetch | 21.7 | 32.9 | 2% | 18.8 | 20.9 | 0% |
| ravu-r3 | 22.5 | 37.0 | 0% | 19.7 | 21.7 | 0% |
| cunny-fast-ds-fetch | 24.1 | 29.3 | 0% | 33.6 | 35.4 | 1% |
| cunny-fast-ds | 25.7 | 34.1 | 0% | 34.8 † | 38.0 | 1% |
| anime4k-m-fp16 | 28.9 | 32.6 | 1% | 24.6 | 26.6 | 0% |
| artcnn-c4f16-fp16 | 38.5 | 40.5 | 3% | 76.7 | 94.0 | 100% |
| artcnn-c4f16-fetch-fp16 | 48.9 | 51.5 | 100% | 65.1 | 68.1 | 100% |
| artcnn-c4f16-ds | 69.3 | 77.5 | 100% | 380 | 380 | 100% |
| artcnn-c4f16 | 69.5 | 74.6 | 100% | 388 | 389 | 100% |
| artcnn-c4f16-fetch | 139 | 141 | 100% | 87.5 | 108 | 100% |
| artcnn-c4f32-fp16 | 304 | 306 | 100% | 365 † | 373 | 100% |
| artcnn-c4f32-fetch-fp16 | 401 | 402 | 100% | 685 | 691 | 100% |
| artcnn-c4f32 | 1137 | 1162 | 100% | GPU hang | — | — |

A paced time is not a cost. At this pace the Mali governor drops to 150 MHz for
light chains, out of 940 MHz available, so one-pass SGSR 1 takes 5 ms here and 0.5 ms
at full load. Use this table to ask whether a chain fits, and the previous one to
compare chains.

## What makes heavy shaders slow

1. **Half precision decides compute shaders.** Neither device's GLES driver offers
   `GL_EXT_shader_explicit_arithmetic_types_float16`, so ArtCNN and CuNNy fall back
   to 32-bit floats. With `mediump`, ArtCNN C4F16 became 1.9 times faster on
   Mali and 5.2 on Adreno; C4F32 gained 3.7 on Mali (540p).
   Anime4K gained nothing on either. [Arm recommends `mediump`](https://support.arm.com/documentation/101897/0304/Shader-code/Minimize-precision)
   for shaders that must run in both precisions.
2. **It is not a universal switch.** CuNNy fast DS on Adreno took 9.83 ms with
   `mediump` alone at 540p and 3.93 ms with direct reads as well. CuNNy faster DS gained
   nothing there from `mediump`. FSR 1 needs `highp`: the port we use asks for `mediump`,
   which cost it about 6 points on Mali and 20 on Adreno (clean 540p), so it is measured in `highp`.
3. **Shared memory helps Mali and hurts Adreno, in `highp`.** Direct texture reads made
   `highp` ArtCNN C4F16 4.5 times faster on Adreno and 2.3 times slower on Mali. This
   contradicts what a [community guide](https://github.com/azhirnov/cpu-gpu-arch/blob/main/gpu/ARM-Mali_Guide.md)
   compiled from Arm's advice suggests, namely that copying into shared memory does not
   pay off on Mali. In `mediump` the effect is small or mixed. *Hypothesis:* highp ArtCNN overflows a fast on-chip store on
   Adreno, since its workgroup arrays take about 16 KB in C4F16 and 32 KB in C4F32,
   and `mediump` halves them.
4. **Adreno fails to link depth-to-space passes in `mediump`,** with an empty log. The
   generated variants keep those passes in `highp`.
5. **Compilation is a separate cost.** The first frame of ArtCNN C4F32 took 9 to 27
   seconds, C4F16 up to 4 seconds, and Anime4K S up to 0.16 seconds.

### Hazards and defects found

- **A heavy shader can take the GPU context down.** ArtCNN C4F32 at 720p tripped the
  Adreno driver's hang detection. Timing calls then silently did nothing, and the
  rendering test process crashed. A user can import this shader today. What the
  player does in that case is untested.
- **Some chains draw garbage on Adreno and report no error.** CuNNy fast DS in `highp`
  fills whole workgroups with noise, on every frame and in repeated runs. ArtCNN C4F32
  `fp16` scores near zero too. Both render correctly with direct texture reads, so
  the fault seems tied to `shared` memory. Adding `memoryBarrierShared()` before each
  `barrier()` did not help. The cause is unknown.
- **RAVU r3 is blurred on the way out.** Its doubler shifts the picture by half a pixel,
  and the runtime undoes this with one bilinear read. That averages neighbouring
  pixels. Applying only this blur to the perfect master cuts its VMAF-NEG from 97.4 to
  86.4, which is about the gap between RAVU r3 and the CNNs. RAVU Lite has no such
  shift and scores 8 points higher. A sharper resampling filter in that step should
  recover most of the loss; this fix is untested. Any shader with `//!OFFSET` is affected.
- **GPU timers cannot guide shader selection on Adreno.** `TIME_ELAPSED` left compute
  passes out: it reported 0.51 ms for a chain that takes 213 ms. The
  [extension](https://registry.khronos.org/OpenGL/extensions/EXT/EXT_disjoint_timer_query.txt)
  does not mention compute dispatches. `ShaderDiagnostics.gpuTimeNs` therefore
  underreports ArtCNN, CuNNy and RAVU Lite there; a fence-based timing does not.

## What to do next

Ordered by expected value for the effort. Each step has a check that decides whether
to keep it.

| # | Step | Why | Keep it if |
| --- | --- | --- | --- |
| 1 | Add SGSR 1 as the cheap step of the adaptive ladder, and give Anime HD real intermediate levels | Weak devices now go from the full CNN straight to nothing ([issue 47](https://github.com/LinDevHard/sakuro/issues/47)) | A weak device holds 24 fps with fewer dropped frames |
| 2 | Refuse or warn about imported chains that are too heavy or draw garbage, and test GPU context loss in the player | Neither failure is reported today | Playback survives C4F32 at 720p on Adreno |
| 3 | Offer `mediump` compute as an opt-in in `media3-usershader` | The largest measured gain | Pixel difference stays within the fixture tolerance on both GPUs |
| 4 | Choose the chain with a short on-device benchmark, timed with fences | The best variant depends on the GPU, and timers miss compute | The choice matches the full benchmark |
| 5 | Replace the bilinear offset correction in `media3-usershader` with a sharper filter | It blurs RAVU r3 and any other `//!OFFSET` shader | RAVU r3 scores at least as high as RAVU Lite |
| 6 | Cache program binaries | Seconds of compilation for ArtCNN | The second start is measurably faster |
| 7 | Skip repeated frames | Anime often holds a drawing for two or three frames | Average GPU load falls with no visible judder |
| 8 | Merge passes and try narrower intermediate formats | Every pass writes a full RGBA16F texture | Time falls and quality stays within the noise |
| 9 | Vulkan backend with 8-bit `dp4a`, or a network trained for phones | [CuNNy's author](https://github.com/funnyplanter/CuNNy) reports large gains on suitable hardware | A prototype beats step 3 on both GPUs |

Steps 7 to 9 are ideas from the sources and the profile above. None is measured.

## Limits of this research

- One anime episode. Live action, film grain, old SD masters and HDR are not covered,
  and the master is itself a compressed AV1 file.
- Two fast GPUs. **There is no measurement on a weak one such as the Helio G99
  (Mali-G57 MC2)**, so no table here predicts its frame times.
- Still frames. Flicker between frames is not scored.
- VMAF-NEG is not a judge of taste. Preprocessing [can still raise it](https://arxiv.org/abs/2107.04510),
  and it was not designed for anime. Compare candidates by eye before changing a preset.
- The Adreno clock cannot be read without root. Its warm-up is adaptive for that reason.
- Without decoding, display, subtitles and UI, real playback has less headroom.
  Sustained heat over a whole episode was not measured.

## Reproducing

```bash
./gradlew :engine:engine-media3:assembleDebugAndroidTest
cd tools/sakuro-bench
./sakuro-bench shader-run --master master_1080.mkv --out report/shaders
```

Chains, pinned revisions and checksums are in
[`cases.json`](../../tools/sakuro-bench/shaders/cases.json); the method is described in
the [tool's README](../../tools/sakuro-bench/README.md). The source episode is not
distributed, so another master gives different quality scores but should keep the
order of costs. Add a chain to `cases.json` before proposing it for the app, and compare
its picture on both GPU vendors.
