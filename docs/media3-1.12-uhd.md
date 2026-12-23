# Media3 1.12.0-rc02 UHD playback check

Pixel 9 Pro XL, Android 17, debug instrumentation, local HEVC Main 8-bit
4:2:0 at 3840 × 2160, 30 fps, 24.17 Mbit/s. Each run used a fresh
Media3PlayerEngine with default effects and the c2.exynos.hevc.decoder
hardware decoder. The synthetic clip contains 600 frames and no audio.

```sh
ffmpeg -f lavfi -i testsrc2=size=3840x2160:rate=30 -t 20 \
  -c:v hevc_videotoolbox -b:v 24M -tag:v hvc1 sakuro-uhd30.mp4
```

| Run | First frame (ms) | Total (ms) | Output frames | Dropped | Rebuffers | Process CPU (ms) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Plain 1 | 406 | 20406 | 600 | 0 | 0 | 13945 |
| Plain 2 | 335 | 20318 | 599 | 1 | 0 | 10993 |
| External SRT | 322 | 20296 | 600 | 0 | 0 | 12099 |

The temporary test harness attached a SurfaceHolder with an explicit UHD
frame to a 3840 × 2160 RGBA ImageReader. It counted acquired images at
STATE_ENDED, measured elapsed realtime from load to onRenderedFirstFrame
and end, and counted STATE_BUFFERING transitions after first frame.
CPU time includes image acquisition and test overhead. The second run
reported one dropped buffer even though the decoder reported 600 rendered
buffers. Output counts above come from the reader.

The SRT run added a cue spanning 1–15 seconds at startup and alternated
−500 and +500 ms every 2.5 seconds for six changes. The paused refresh
fallback was added after this benchmark. SubtitleSyncTest separately checks
cue timing during playback and on pause.

This measures short offscreen playback, without the application UI, display
compositor, network, HDR or an upscale preset. It cannot establish sustained
thermal behavior, 4K60 performance or a speedup over 1.11.1.
