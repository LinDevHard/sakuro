# Sakuro Key Features

> Project: **Sakuro** (`com.rinwave.sakuro`)
> Date: 2026-07-02
> Status: product requirements and design direction; implementation status is
> summarized below. Requirements are not a claim that every item has shipped.
> Related: [architecture.md](../architecture.md), [design.md](design.md), [brand.md](brand.md).

This document records the features that should definitely exist in the product and how they map to the architecture.

## Current implementation (0.4.0)

- The library switches between Videos, Folders and Network from a dock, or a
  side rail in wide or short windows.
- Continue Watching lists unfinished videos. Settings → Library controls
  the initial tab, layout, thumbnails, metadata and visibility of watched videos.
- Android accepts direct video links via sharing, selected text and media
  intents. For unencrypted SDR H.265, Media3 can use the
  [software decoder](../../engine/engine-media3/HEVC.md) if platform decoding fails.
- Media3 decodes AC-3, E-AC-3, DTS, TrueHD, MP2 and ALAC sound
  [in software](../specs/2026-12-24-software-audio-design.md) when the device cannot.
- Settings → About → Support the project offers Ko-fi donations, GitHub
  stars and issue reporting.
- Network connects to SMB, WebDAV and FTP servers, finds announced ones and
  DLNA media servers nearby, and browses folders. Search filters the open folder. Server videos
  keep their progress, continue with the next file and load subtitle files
  that share their name, including those in `Subs` folders. They have no
  thumbnails, frame previews or frame-based content detection.
- Content detection uses filename heuristics and sparse frame samples. The
  proposed learned model, film-grain axis and per-folder class pinning are not
  implemented.
- A library folder where at least half of the videos are episodes of one series
  goes from the first episode to the last. Other folders follow the library's
  order. Sorting chosen inside a folder stays with that folder.
- An open library folder has a Continue button: the video played last there if
  unfinished, otherwise the next unwatched episode of its series, recognized by
  file name. It resumes without the question other ways of opening a video ask.
  Settings → Library → Continue Watching hides it too. Network folders have no
  such button.
- Until the user turns autoplay on or off, it is on when the next video belongs
  to the same series in such a folder, and off otherwise.
- The first local anime that is smaller than the screen offers the Auto preset,
  unless the user has already chosen a preset. The offer appears once.
- The audio track, subtitles and preset chosen last in a folder apply to its
  other videos. A preset pinned to a file wins over the folder's, and the
  folder's wins over the default.
- Built-in and user presets, shader import, parameter controls, manual
  override and adaptive reduction are present. Color, tonemapping and
  dithering controls described below remain proposals.
- The listed player gestures and debug overlay exist. Some optional device
  metrics in section 4, including GPU time, are not collected.
- See [architecture](../architecture.md) and the
  [shader runtime plan](../plans/user-shader-runtime-plan.md) for current
  module ownership and shader limits.

## 1. Content Type Detection

Sakuro should detect content type automatically and choose a suitable upscale preset: **anime / cartoon / live-action / movie**.

### 1.1 Taxonomy

The categories overlap: a movie is often live-action, but can also be animated. The preferred model uses two axes:

- **Visual style**, which matters most for upscaling: `anime`, `cartoon`, or `live_action`.
- **Source character**, which is an additional preset signal: `film` / `movie` with film grain and 24 fps versus regular video.

The detector should emit the primary style plus flags such as film grain and frame rate. "Movie" is interpreted as live-action plus a film profile unless the taxonomy is revised later.

### 1.2 Detection Approach

- Use a lightweight on-device classifier over sampled frames with temporal smoothing and a confidence threshold.
- Anime/cartoon features are usually separable: flat fills, line art, limited palette, and characteristic edges.
- Cheap heuristics can be used as prefilter or fallback: metadata, file name, genre, resolution/aspect ratio, and film grain.
- Battery budget matters: classification should be sparse and cheap, and should slow down or disable itself under thermal or power-saving pressure.
- The `foss` flavor needs a freely licensed model and portable format such as ONNX or TFLite.

### 1.3 Behavior

- Detection selects the preset and exposes the detected class and confidence.
- Manual override is always available and has priority over automatic selection.
- The chosen class can be pinned per file or folder.
- Class and confidence appear in the debug overlay.

### 1.4 Implementation

- `:core:core-detect` owns the KMP `ContentClassifier` interface and platform implementations.
- It works from frame samples/previews and does not depend on the playback engine.
- It emits `Flow<ContentDetection>` (class, confidence and source); the player
  selects the matching preset through `core-upscale`.
- It runs only while the result is used: the Auto preset, the debug overlay or
  the one-time offer of Auto, which looks at local files only.
- Frame analysis results are cached per file and reused until its size or
  modification time changes.

## 2. Presets

A preset is a named set of processing parameters applied during playback.

### 2.1 Preset Contents

- Upscale shader chain: Anime4K modes, ArtCNN variants, Ani4K, and similar options, with Media3 as the product runtime.
- Denoise, deblocking, and sharpening.
- Scaling algorithm and target resolution.
- Optional color, tonemapping, and dithering settings.
- Content-class binding for automatic selection.

### 2.2 Preset Types

- Built-in presets for each content class: anime SD, anime HD, live-action light, off, and similar.
- User presets with create, edit, and save workflows.
- Import/export as a file or text string for FOSS community sharing.

### 2.3 Interaction

- Auto-detection selects a preset by class; users can override or pin the choice.
- `AdaptiveController` may temporarily reduce the active preset under heat or FPS drops without changing the user's saved choice.
- Presets are abstract, but product playback targets Media3. Media3 builds `GlEffect` chains for supported options; libmpv is used as a developer/reference path to load upstream `.glsl` chains, compare output, and guide ports. Unsupported product options degrade or hide.

### 2.4 Implementation

- `:core:core-upscale` owns `UpscaleProfile`, presets, built-ins, user store, and import/export serialization.
- Media3 applies presets through `PlayerEngine.applyUpscale(profile)` in product builds. Reference tools may reuse the same profile metadata to configure libmpv comparisons.

## 3. Player Gestures

The player needs a configurable and adaptive gesture set.

- Single tap toggles controls.
- Double tap left/right seeks by the seek step (5/10/15/30 s, default 10; the ±seek buttons use it too); double tap center toggles play/pause. Each double tap can be turned off.
- Vertical swipe controls brightness on the left and volume on the right.
- Horizontal swipe seeks with position preview.
- Long press temporarily speeds playback (1.5x/2x/3x, default 2x); it can be turned off.
- Pinch out to fill the screen, cropping the edges. Pinch again for free zoom
  around the midpoint between your fingers, or keep spreading past the stop.
  Pinching in stops at fill before returning to fit. If the frame already fills
  the screen or filling requires more than 4×, zoom is continuous up to 4×.
- Drag with two fingers to pan with momentum and soft edge resistance. With
  double taps enabled, double-tap the center while zoomed to reset. Side double
  taps retain seeking.
- Swipe down in the middle third enters PiP, even when paused (on by default, can be turned off). The side thirds keep brightness and volume.

Requirements: configurable sensitivity, safe interaction with system edge gestures and `WindowInsets`, good behavior across device sizes, and haptics for key actions: a swipe hitting its limit, a swipe down far enough to enter PiP, and double-tap play/pause. Haptics can be turned off in Settings → Controls.

Implementation belongs in the shared Compose UI through Compose gesture APIs so it is shared across the product runtime and sandbox targets. Desktop equivalents such as mouse wheel and drag are secondary.

### 3.1 Keyboard shortcuts

These controls are available with an external keyboard on Android and in the
Desktop UI sandbox.

| Keys | Action |
| --- | --- |
| `J` / `L` | Seek backward / forward 15 seconds. |
| `←` / `→` | Seek backward / forward by the step in Settings → Controls while the video has focus. Android D-pad arrows navigate the controls. |
| `K` | Play / pause. |
| `Space` | Play / pause while the video has focus. A focused button handles its own Space press. |
| `M` | Mute or restore the player's sound. |
| `C` | Hide subtitles or restore the last selected track if it is still available. |
| `F` | Show or hide the system bars on Android, or toggle fullscreen on Desktop. |
| `Esc` | Close the shortcut guide when it is open. In the player, show hidden Android bars or exit Desktop fullscreen. |
| `F1` | Open the shortcut guide. It is also available in Playback tools → Keyboard shortcuts. |

Play/pause, sound, subtitles and fullscreen changes show a short translucent
status card. Seeking shows a directional time indicator or explains why the
position could not move. Tap the guide, tap outside it, or press `Esc` to close it.

The player skips playback shortcuts while locked, in picture-in-picture, or
while a dialog or player sheet has priority. The shared shortcut definitions in
`feature-player` drive both key handling and the `F1` guide.

## 4. Debug Overlay

The "stats for nerds" overlay serves advanced users and upscale debugging.

It should show engine, decoder, codec, container, source-to-output resolution, display/video FPS, dropped and decoded frames, bitrate, pixel format, color space/HDR, audio details, active upscale preset and shader passes, optional GPU time, detected content class, confidence, thermal status, battery/power-saving mode, memory, CPU/GPU load when available, speed, buffering/cache, and timestamps.

The overlay is toggled through settings or gesture, uses a monospace style, and stays unobtrusive.

Implementation: `PlayerEngine.debugStats: Flow<DebugStats>` in `:core:core-player`; Media3 fills product stats from `AnalyticsListener` and decoder counters, libmpv fills reference stats from mpv properties, and shared modules add content and thermal data.

## 5. Module Impact

| Feature | Location |
|---|---|
| Content auto-detect | `:core:core-detect` with `ContentClassifier -> Flow<ContentDetection>` |
| Network servers | `:feature:feature-network` UI; `:core:core-network` protocols, storage and discovery |
| Online subtitles | `:feature:feature-opensubtitles` UI, attached to the player by `:shared`; `:core:core-network` client, key and cache |
| Presets | `:core:core-model` `UpscaleProfile`; `:core:core-upscale` built-ins and stores |
| Gestures and keyboard shortcuts | `:feature:feature-player` shared Compose input handling |
| Debug overlay | `PlayerEngine.debugStats: Flow<DebugStats>` plus UI overlay |
