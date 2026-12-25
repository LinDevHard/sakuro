# HEVC playback on Android

MediaCodec stays first. For clear SDR HEVC with no capable platform renderer,
Media3 can map the video track to HevcRenderer. After a MediaCodec video
initialization or decoding failure the engine remaps the current item once,
excluding clear HEVC platform codecs. Loading another item restores defaults.
The debug overlay identifies this path as `FFmpeg HEVC (software)`.

The software renderer accepts Media3 Annex B samples and initialization data.
It drains reordered frames at EOS and flushes on seek.

## Shared YUV frames

For planar HEVC 4:2:0 Main and Main 10, FFmpeg's get_buffer2 callback
allocates reference pictures directly in persistently mapped Vulkan storage
buffers. The memory must be device-local, host-visible and CPU-cached. HEVC motion
compensation reads reference pictures repeatedly. Among cached mappings,
coherent memory is preferred. For non-coherent memory the renderer flushes
the entire dedicated slot after decoding and before GPU submission. The pool
grows on demand to 24 slots. An AVBufferRef retains the current submission
until its fence signals. FFmpeg references and the GPU must both finish before
the allocator can reuse a slot.

The fragment shader reads the same allocation using each plane's byte offset
and stride, reconstructs chroma and applies limited/full range and BT.601,
BT.709 or BT.2020 NCL coefficients. There is no CPU conversion, transfer
command or texture upload between the decoded frame and that shader.
The shader writes an 8-bit swapchain image to the Media3 processor Surface.
Media3 effects, the comparison stages and display composition still use
their own GPU render targets. The renderer schedules frames using media PTS.
Vulkan presentation uses producer timestamps, so time-dependent effects
can differ from the EGL path.

When Vulkan initialization, memory selection, allocation, input format or
presentation is unsuitable, the decoder switches to the GLES 3 upload path
for the rest of its lifetime. The same switch happens if Media3 drops
at least 6 of 24 output frames in two consecutive windows. A seek clears
an incomplete measurement. The switch waits for the outstanding submission
and recreates the processor with the existing effects. Queued Vulkan pictures
are copied into CPU storage on transition only, since uploading mapped
Vulkan pointers directly through GLES can stall some drivers. Subsequent
frames use the default FFmpeg allocator.

The GLES path uses glTexSubImage2D with R8 or RG8
textures and EGL_ANDROID_presentation_time where available. It copies YUV
planes but needs no CPU RGBA buffer.

HDR and DRM remain on the platform path.
The native pixel limit is 4096 × 2304. The limit does not guarantee real-time
playback. Test battery, frame drops, surface recreation and audio sync on phones
before shipping, especially at high resolutions.

## Build and test

Run `git submodule update --init --recursive` before building. The Gradle
buildFfmpeg task uses Bash, GNU Make and the project Android NDK. It builds
FFmpeg n8.0.4 from third_party/ffmpeg for the three NativeAbis targets.
See tools/native/build-ffmpeg.sh for configure flags. Only the HEVC decoder
and the [audio decoders](../../docs/specs/2026-12-24-software-audio-design.md) are enabled. The APK includes the LGPL 2.1 license in assets/licenses.
After changing NDK versions clean the engine build directory.

Run `./gradlew :engine:engine-media3:testDebugUnitTest :engine:engine-media3:connectedDebugAndroidTest`.
For a strict Vulkan run append
`-Pandroid.testInstrumentationRunnerArguments.requireShared=true`. This
checks the native shared-buffer presentation count against the displayed
frame count in each test. Verify the XML test counts for each device.
The device tests force the fallback selector, consume Surface frames and
check EOS, including replay after seek. They also switch to Anime HD mid-stream
and verify pixels on both sides of the comparison divider with a custom shader.
The 72-frame transition test deliberately drops alternate frames in the first
48, then checks that rendering continues through GLES until EOS. Test fixtures can be regenerated
from src/androidTest/assets with a host FFmpeg built with libx265.

```sh
for fmt in yuv420p yuv420p10le; do
    ffmpeg -f lavfi -i testsrc2=size=96x64:rate=10 -frames:v 10 -pix_fmt "$fmt" \
        -c:v libx265 -x265-params log-level=error:info=0:bframes=3 -tag:v hvc1 "$fmt.mp4"
done
ffmpeg -i yuv420p10le.mp4 -c copy main10.mkv
ffmpeg -f lavfi -i testsrc2=size=96x64:rate=24 -frames:v 72 -pix_fmt yuv420p10le \
    -c:v libx265 -x265-params log-level=error:info=0:bframes=3 -tag:v hvc1 switch10.mp4
ffmpeg -f lavfi -i 'nullsrc=s=96x64:r=10,format=yuv420p10le,geq=lum=512:cb=400:cr=640' \
    -frames:v 10 -color_range pc -colorspace bt709 -c:v libx265 \
    -x265-params log-level=error:info=0:lossless=1 -tag:v hvc1 full709.mp4
```

## Audio fixtures

SoftwareAudioTest expects one tone per channel: 300, 500, 700, 60, 1100 and
1300 Hz for 5.1, the first two for stereo.

```sh
s='0.25*sin(2*PI*300*t)|0.25*sin(2*PI*500*t)'
c="$s|0.25*sin(2*PI*700*t)|0.25*sin(2*PI*60*t)|0.25*sin(2*PI*1100*t)|0.25*sin(2*PI*1300*t):c=5.1:s=48000"
ffmpeg -f lavfi -i "aevalsrc=$c:d=2" -c:a ac3 -b:a 384k ac3.mkv
ffmpeg -f lavfi -i "aevalsrc=$c:d=2" -c:a eac3 -b:a 256k eac3.mkv
ffmpeg -f lavfi -i "aevalsrc=$c:d=2" -af 'aformat=channel_layouts=5.1(side)' \
    -c:a dca -strict -2 -b:a 1411200 dts.mkv
ffmpeg -f lavfi -i "aevalsrc=$c:d=1" -af 'aformat=channel_layouts=5.1(side)' \
    -c:a truehd -strict -2 truehd.mkv
ffmpeg -f lavfi -i "aevalsrc=$s:c=stereo:s=48000:d=2" -c:a mp2 -b:a 128k mp2.mkv
ffmpeg -f lavfi -i "aevalsrc=$s:c=stereo:s=48000:d=1" -c:a alac alac.mkv
ffmpeg -f lavfi -i "aevalsrc=$s:c=stereo:s=48000:d=1" -c:a libmp3lame -b:a 128k mp3.mkv
ffmpeg -f lavfi -i "aevalsrc=$s|0.25*sin(2*PI*700*t)|0.25*sin(2*PI*900*t):c=4.0:s=48000:d=2" \
    -c:a ac3 -b:a 256k ac3-4.0.mkv
# A layout change inside one track.
ffmpeg -f lavfi -i "aevalsrc=$s:c=stereo:s=48000:d=1" -c:a ac3 -b:a 192k 20.ac3
ffmpeg -t 1 -i ac3.mkv -c copy 51.ac3
cat 20.ac3 51.ac3 | ffmpeg -f ac3 -i - -c copy ac3-switch.mkv
cat 51.ac3 20.ac3 | ffmpeg -f ac3 -i - -c copy ac3-switch-down.mkv
```
