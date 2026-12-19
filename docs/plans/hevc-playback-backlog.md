# Android HEVC playback backlog

[Issue #30](https://github.com/LinDevHard/sakuro/issues/30) covers playback
compatibility. These performance and validation tasks follow the
[software decoder integration](../../engine/engine-media3/HEVC.md).

## Pixel 9 Pro XL baseline

Android 17, Tensor G4, Mali-G715. Each synthetic HEVC Main 10 SDR clip
contained 240 frames at 24 fps. The table counts frames received by an
offscreen ImageReader during one run per configuration.

| Input | Effects | MediaCodec | FFmpeg GLES | FFmpeg Vulkan |
| --- | --- | ---: | ---: | ---: |
| 1080p | Off | 240 | 230 | 233 |
| 1080p | Anime HD | 240 | 231 | 239 |
| 2160p | Off | 240 | 239 | 40 |
| 2160p | Anime HD | 107 | 172 | 47 |

MediaCodec with effects used an explicitly sized SurfaceHolder after the
unsized test surface received no frames. Other runs used a raw Surface.
Repeat with identical surfaces and warm-up before setting device defaults.
These short runs do not establish sustained throughput or energy use.

## Pixel 9 Pro XL follow-up with cached Vulkan buffers

The same device ran synthetic Main 10 SDR clips for 10 seconds each at
24 fps (240 frames). The test forced FFmpeg and used a source-sized
SurfaceHolder backed by an offscreen ImageReader. Anime HD was applied
directly, bypassing the app's display limit.

| Input | Effects | Received | Vulkan submissions | GLES submissions | Renderer drops | First frame (ms) |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| 2160p run 1 | Off | 240 | 240 | 0 | 0 | 1085 |
| 2160p run 2 | Off | 240 | 240 | 0 | 0 | 743 |
| 1080p | Off | 240 | 240 | 0 | 0 | 387 |
| 1080p | Anime HD | 239 | 239 | 0 | 1 | 645 |
| 2160p | Anime HD | 120 | 13 | 144 | 83 | 1772 |

GLES counts are inferred by subtracting successful Vulkan submissions
from Media3's rendered count. With Anime HD at 2160p, the renderer submitted
157 frames across the switch to GLES. The reader observed 120. The cause
of the 37-frame difference is unknown.

Both 2160p runs without effects delivered all 240 frames, up from 40 in
the earlier Vulkan run. The surface setup also changed, so these results
cannot isolate the effect of caching. All eight device instrumentation
tests passed with shared buffers required, including a forced switch to GLES.

## First priority

- [x] Require cached Vulkan mappings and flush non-coherent slots before submission.
- [x] Switch to GLES after two consecutive windows with at least 25% dropped
  frames (24 samples each). Verify recovery with a forced transition on the emulator.
- [x] Defer built-in upscaling until the source size is known when the display
  limit is enabled. Preserve explicit shader chains and non-upscale effects.

### Device validation still needed

- [ ] Trace timestamps through the effect processor and ImageReader to account
  for the 37 missing observations at 2160p with forced Anime HD. Repeat with
  the app's display limit enabled and check the final drain.

- [ ] Compare CPU-cached non-coherent Vulkan memory with explicit flushes
  against coherent memory and GLES uploads. Check reference picture integrity,
  CPU time and frame delivery. The Pixel's coherent memory lacked the cached
  flag. Its impact remains a hypothesis.
- [ ] Tune the drop threshold on physical devices. Compare identical surfaces,
  presets and warm-up runs. Confirm that the transition does not introduce
  visible artifacts or audio drift on real 4K clips.

## Further optimization and validation

- [ ] Benchmark multiple in-flight submissions with separate fences and
  descriptor sets. Stress seek, drain, rotation and surface replacement.
- [ ] Compare decoder thread counts across resolutions and CPU topologies.
- [ ] Repeat long runs on Mali and Adreno with representative content.
  Record frame times, audio sync, battery power, thermal status and image parity.
- [ ] Recheck the original report if a sample becomes available. Evaluate HDR
  separately before extending the SDR fallback.
