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

## First priority

- [ ] Compare CPU-cached non-coherent Vulkan memory with explicit flushes
  against coherent memory and GLES uploads. Check reference picture integrity,
  CPU time and frame delivery. The Pixel's coherent memory lacked the cached
  flag. Its impact remains a hypothesis.
- [ ] Choose the software output path using measured performance. Include
  devices that support Vulkan but deliver fewer frames than GLES.
- [ ] Review the display-size limit for 4K sources. Avoid unnecessary upscale
  passes while preserving intentional effects and comparison controls.

## Further optimization and validation

- [ ] Benchmark multiple in-flight submissions with separate fences and
  descriptor sets. Stress seek, drain, rotation and surface replacement.
- [ ] Compare decoder thread counts across resolutions and CPU topologies.
- [ ] Repeat long runs on Mali and Adreno with representative content.
  Record frame times, audio sync, battery power, thermal status and image parity.
- [ ] Recheck the original report if a sample becomes available. Evaluate HDR
  separately before extending the SDR fallback.
