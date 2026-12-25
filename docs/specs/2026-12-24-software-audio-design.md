# Software audio decoding

Date: 2026-12-24. Status: implemented on `feature/software-audio`.

## Goal

Videos with DTS, TrueHD, ALAC or MP2 sound play silently on devices without a
platform decoder, and AC-3 depends on the vendor. Sakuro decodes them itself.

## Approaches considered

1. **Media3's FFmpeg audio extension on our FFmpeg (chosen).** One pinned FFmpeg
   and one library for HEVC and audio. We build and test the JNI layer against
   FFmpeg 8.0 ourselves; Media3 recommends 6.0.
2. The extension with its own FFmpeg 6.0. Matches upstream, but ships a second
   FFmpeg and a second submodule.
3. Prebuilt artifacts (nextlib, Jellyfin). Least work, but F-Droid needs
   everything built from source.

## Design

- `tools/native/build-ffmpeg.sh` enables `ac3`, `eac3`, `dca`, `truehd`, `mp3`
  (also layers I and II) and `alac` next to `hevc`, plus libswresample. The
  result is `libsakuro_ffmpeg.so`.
- `androidx.media3.decoder.ffmpeg` in `:engine:engine-media3` is Media3
  1.12.0-rc02 source with only the library name changed. The changes in
  `ffmpeg_audio.cc` are listed in its header.
- `SyncRenderersFactory` adds the FFmpeg renderer after MediaCodec. Platform
  decoders and passthrough win where they exist.
- Settings -> Player -> Audio has an experimental switch, off by default, that
  puts FFmpeg first. It disables passthrough for these formats on purpose: that
  helps when a receiver or headset claims a format and stays silent. It applies
  to the next video.

## Limits

- Atmos and DTS:X objects are not rendered; their channel-based core plays.
- No AC-4 and no protected tracks.
- A failing platform decoder does not fall back to FFmpeg by itself; the switch
  is the way around it.
- DTS-HD MA has no fixture: FFmpeg cannot encode it.
