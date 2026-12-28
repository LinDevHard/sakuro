# Changelog

All notable changes to Sakuro are documented here.

This project follows a simple pre-1.0 changelog style: changes are grouped by version, and breaking behavior can still happen while the app is in early alpha.

## Unreleased

### Added

- Each folder remembers the audio track, the subtitles and the preset you chose
  last, so the next episode starts the same way. Subtitles you turned off stay
  off. Tracks are matched by language and name, since their order can differ
  between files. This works for videos on the device and on network servers.
- An open folder in the library offers to continue the series in one tap: the
  episode you left unfinished, from where you stopped, or the next one after
  the last you watched.
- When you play an anime that is smaller than the screen and have never chosen a
  preset, the player offers to turn on Auto. It asks once.

### Changed

- The next episode of a series starts by itself, with a countdown you can cancel.
  Autoplay stays off for other videos, and turning it on or off in the player
  applies to everything, as before.
- A folder with a series opens with the first episode on top instead of the
  newest file. Sorting chosen inside a folder now applies to that folder only
  and is remembered for it.
- Sorting by name puts episode 2 before episode 10. So do folder names.
- The back gesture now moves the screen with your finger and shows where you are
  going, in the player and in the settings.
- The video shrinks into picture-in-picture from its place on the screen, no
  longer hidden behind the app icon on the way.
- Videos are analyzed for the Auto preset only when it is selected, the debug
  overlay is on or Auto has not been offered yet, and the result is remembered until the file changes.
- Moving the CAS sharpness or Sakuro Denoise slider in the player changes the
  picture at once, without interrupting playback. The same goes for imported
  shaders whose parameters are `DYNAMIC`; other parameters are applied when you
  release the slider.
- Entering picture-in-picture and rotating the screen no longer blink black or
  interrupt the sound: the video keeps playing while its window changes size.
- Opening a video no longer re-reads the whole library to find the next and
  previous ones, which matters with thousands of files.

### Fixed

- The player no longer says that quality was reduced or processing was turned off
  when the picture did not change, and on live streams it says so only once the
  change really happens.
- All tabs of the Playback panel fit on a phone. With large text the row still
  scrolls, and its edge fades to show that there is more.
- Folders with the same name, such as DCIM on the phone and on an SD card, are no
  longer merged into one. Each now also shows where it is.
- Refreshing the library also looks for new videos on SD cards.
- If the system fails while Sakuro reads the library, the videos already listed
  stay instead of being replaced by an incomplete list.
- Sorting and grouping a large library no longer holds up the interface.
- A damaged or unsupported video file no longer gets an error about links and
  web pages.
- With the libmpv engine, playing without processing after an error works again,
  and leaving the app pauses the video instead of playing on without a media
  notification.
- Release builds no longer offer the fake engine, a development tool that plays
  nothing. If it was selected, Sakuro now uses Media3.
- Changing the system language or font size, or connecting a keyboard, no longer
  stops the video and asks whether to resume it.
- The OpenSubtitles API key is now encrypted with the Android Keystore, like
  server passwords. A saved key moves over by itself.

## 0.5.0

Watch videos from your own servers, browse a redesigned library and find
subtitles without leaving the player.

### Added

- Play videos from your NAS, computer or cloud over SMB, WebDAV and FTP.
  Open Network in the dock to add a server or pick one found
  nearby, then browse and search its folders. Resume, next episode and
  subtitle files, both next to the video and in a Subs folder, work too.
  Android 17 asks for access to the local network first. Opening a direct link
  has moved to the same screen.
- DLNA media servers such as Plex, Jellyfin and MiniDLNA appear under Nearby on
  the Network tab. Tap one to browse and play; there is nothing to set up.
  Sakuro finds the server again if its address changes.
- Sound in videos with DTS, DTS-HD, TrueHD, ALAC or MP2 audio on Android devices
  that cannot decode it themselves; AC-3 and E-AC-3 are covered too. If the
  device's own decoder misbehaves, try the experimental software audio decoding
  in Settings → Player → Audio.
- Search OpenSubtitles from the Android player with your own API key.
  Set a preferred language, optionally sign in and manage downloaded
  subtitles in Settings → OpenSubtitles.
- Enable Scene colors in Settings → Player → Display to tint the playback
  panel and controls to match the video. This is off by default.
- Drag the timeline to preview nearby frames in supported local videos
  on Android 8.1 and later. Slide your finger upward for finer control.
  Streams show the target time and offset without fetching preview frames.
- A dedicated support screen with links to Ko-fi, GitHub and translations.
  After you watch videos on five different days, Sakuro may invite you to
  support the project, at most once every 60 days. Choose **Don’t ask again**
  to turn the invitation off.
- The player works with TalkBack and a keyboard or remote: the timeline can be
  focused and adjusted, sliders speak their name and value, and controls stay on
  screen while a screen reader is on.
- Screen readers announce saved screenshots, reconnecting, processing changes and
  the next video, and give more time to cancel it. The before/after comparison
  works without touch, screens and panels have headings, and borders, buttons
  and small controls are easier to see and tap.

### Changed

- A redesigned library. Videos, Folders and Network sit in a dock at the bottom,
  or in a side panel on tablets, unfolded foldables and phones in landscape.
  They switch in place, and the dock steps aside while you browse a server.
  Continue watching has larger frames, folders show a collage of their videos,
  and titles no longer end in a file extension.
- Library view and sorting share one button. Opening a single file has moved to
  the top bar, and Refresh and Settings to the menu next to it. You can also pull
  the library down to refresh it.
- If you gave Sakuro access only to selected videos on Android 14 or later, the
  library says so and lets you change the selection.
- Updated Android playback to Media3 1.12.0-rc02. Adjusting subtitle
  delay during playback now keeps audio and video running.
- Find speed, quality, tracks, upscaling and playback tools in a single
  panel. Chapters appear only when the video has them.
- Choose Playback → Subtitles → Add subtitle file to load and select
  an external track. External files are listed separately from embedded tracks.
- Change the subtitle delay, size, background and position right in the player,
  under Playback → Subtitles. Before, this was only in Settings.
- The before/after comparison button sits above the timeline.
- The player shortens recognized episode file names, for example to
  "Series · S01E02 · Title".
- The timeline highlights opening and ending chapters and shows remaining
  time by default. Tap the time on the right to switch to total duration.
- Short buffering pauses no longer flash a spinner. Playback controls
  return when you close the settings panel.
- One HUD style for player actions: volume, brightness, zoom, hold to speed up,
  seeking and the screen lock share the same shape, translucency, text and
  motion. Swiping to seek now shows a frame preview for local videos on
  Android 8.1 and later, and the lock closes on screen.

### Fixed

- Moving to the next or previous video keeps the system bars hidden and the
  brightness you set with a swipe, and picture-in-picture stays available.
- Picture-in-picture no longer freezes on a black frame when upscaling is on. The
  same freeze could follow several quick upscaling changes in a row.
- Opening the same screen twice in quick succession no longer crashes the app.
- A library refresh no longer brings back an older list when scans overlap.
- Saving two screenshots in a row on Android 8–9 no longer loses the first one while
  the permission dialog is open.
- Closing the player while the mpv engine's statistics are shown can no longer
  read from an already closed player.
- The library returns to the tab and folder you left when Android closes the app
  in the background.
- Imported ArtCNN and CuNNy shaders now compile on OpenGL ES. Previously the video
  played without processing. Some of them, such as CuNNy fast DS, still draw noise
  on Adreno GPUs.
- ASS subtitles rendered by libass now follow the selected delay during
  playback and refresh when you adjust the delay or seek while paused.
- ASS subtitles keep their proportions when video effects are on. Previously
  they could stretch to fill the screen around a letterboxed video.
- Dragging the timeline after rotating the screen now uses the new track
  width, preventing unexpected jumps to the wrong position.

## 0.4.0

Pick up where you left off in the library, zoom and pan during playback,
and open video links shared from other Android apps.

### Added

- Continue watching and watch indicators in the video library. Switch between
  grid, list and large cards next to Sort, or customize thumbnails, startup
  tab, metadata and watched-video visibility in Settings → Library.
- Open direct HTTP(S) video links from the Android share sheet, selected
  text or another app. Sakuro uses HLS and DASH format hints when provided.
- Android can fall back to software decoding for unencrypted SDR HEVC
  (H.265) video when the device decoder is unavailable or fails.
- Open Settings → About → Support the project to donate via Ko-fi, star
  Sakuro on GitHub or report an issue.
- Pinch to fill the screen, then pinch again or keep spreading to zoom up
  to 4×. Drag with two fingers to pan. With double taps enabled, double-tap
  the center while zoomed to reset the frame.
- External keyboard shortcuts for playback. `J` / `L` jump back or forward
  15 seconds, while the arrow keys use the configured seek step when the
  video has focus. Use `K` or `Space` for play/pause, `M` for mute and `C`
  for subtitles. `F` toggles the system bars on Android and `Esc` shows them
  when hidden. Android D-pad arrows still move focus between controls.
- Press `F1` or open **Keyboard shortcuts** in Playback tools to see the
  full list. Brief on-screen feedback confirms playback, mute, subtitle and
  fullscreen changes. Keyboard seeks show the jump, or a message when
  the position cannot move.
- Swipe down in the middle of the player to shrink it into a picture-in-picture
  window, even when paused. It can be turned off in Settings → Controls; the
  sides of the screen still control brightness and volume.
- Haptic ticks when a brightness, volume or seek swipe hits its limit, when a
  swipe down is far enough to enter picture-in-picture, and on double-tap
  play/pause.
- Settings → Controls is split into Taps, Swipes and Feedback. New options:
  turn off double tap to seek or to pause, pick the seek step (5/10/15/30 s,
  also used by the seek buttons), turn off hold-to-speed-up or set its speed
  (1.5×/2×/3×), and turn off vibration in the player.

### Changed

- HEVC software playback uses cached Vulkan buffers on compatible devices
  and can switch to OpenGL ES if frames keep dropping.

### Fixed

- If a local file moved or access expired, you can select it again from
  the error screen. Files that cannot seek can play from the beginning.
- Library, settings and player controls now account for Android system
  bars and display cutouts in edge-to-edge mode.
- The optional `full` build now includes the C++ runtime required by libmpv.

## 0.3.0

Before/after comparison, a screen lock and the upscale gain in the player.

### Added

- Screen lock in the player: the lock button in the top bar ignores taps,
  swipes, pinch and the back gesture until you tap "Tap to unlock".
- The player header shows the resolution the active preset gains next to
  its name, e.g. "Anime4K · 480p→1440p"; before, only the debug overlay did.
- Before/after comparison in the player (Media3): the new button next to the
  preset splits the frame with a draggable divider (original on the left,
  processed on the right), and holding it shows the whole original. It works
  live and on pause without re-preparing, and screenshots capture it.
- The header names a shader picked without a preset instead of showing "Off".

### Fixed

- A long preset name in the player header no longer pushes the video title
  out: the preset chip has a maximum width and shortens only the name, so the
  resolution gain stays readable.
- About: the GitHub, issues and releases links opened a missing page, and
  Donate pointed to the wrong Ko-fi account.
- Adaptive processing reasons showed a doubled percent sign ("Dropped frames:
  100%%", "Low battery: 15%%") in every language.
- libmpv reference engine: untagged SD video narrower than 1280 px (for
  example 854×480) now uses the same colour matrix as Media3, so both engines
  show the same colours.

### Under the hood

- Targets Android 16 (API level 36), as Google Play requires; no behaviour
  changes were needed.
- Release builds are uploaded to Google Play from the tag job (as a draft by
  default), and GitHub release notes are built from this changelog.
- The mpv user-shader runtime is checked against libplacebo with a pixel
  oracle on the device (`UserShaderOracleTest`); image readback allocates its
  target with `glTexImage2D`.
- Gradle runs on JDK 21 locally and in CI; AGP 9.5.3, fastlane 2.242.0.
- The player screen code is split into smaller files; no visible change.
- The desktop sandbox creates its root component on the Swing UI thread, and
  `:shared` no longer declares unused Android dependencies.

## 0.2.0

Online playback, anime-grade subtitles and episode navigation.

### Online playback

- Live streams: Wi‑Fi stays awake for screen-off background streams; live
  segments skip the cache; the upscale chain is not rebuilt on resolution
  changes (ad breaks, discontinuities) and automatic chain changes are spaced
  60 s apart, while a rebuild keeps the DVR position; stuck playlists
  reconnect at the live edge; seek buttons, gestures and manual speed are
  hidden where they cannot work, DVR seeks are clamped to the window and a
  paused no-DVR stream resumes at the edge; event streams that end show a
  "broadcast has ended" screen; DVR positions show wall-clock time; the
  stats overlay shows live latency, target and catch-up speed; the media
  notification shows no progress bar for live without DVR.
- Added playback from a direct link (Library → link icon): HLS (`.m3u8`), DASH
  (`.mpd`) and progressive http(s) files such as MP4/MKV/WebM, with the same
  upscale presets as local video. Plain `http://` links are allowed.
- Network failures retry automatically with backoff and wait for connectivity
  to return; the player shows reconnect progress. Remaining failures are
  explained (connection, server, dead link, TLS, unsupported format), and
  DRM-protected streams are reported as unsupported instead of a black screen.
- Background playback through a Media3 `MediaSessionService`: media
  notification, lock-screen and headset controls; video decoding pauses while
  the app is hidden and resumes on return. Closing picture-in-picture stops
  playback. Can be turned off in Settings → Playback.
- Stream cache (LRU, 1 GB by default, adjustable/off/clearable in settings);
  live playlists and manifests always come from the network. Follows Reddit's
  ExoPlayer cache notes: dedicated internal directory, a single SimpleCache
  opened off the main thread, and cache keys that ignore URL signatures and
  expiry tokens so re-signed CDN links still hit the cache.
- Playback tuning from the same Reddit write-up: playback starts after 1 s of
  buffer (2 s after a stall) instead of 2.5 s/5 s (Media3's default since 1.9,
  which also keeps leaner buffers for local files), a busy hardware decoder
  falls back to another decoder instead of failing, and the last measured
  bandwidth per network type seeds the next session's first quality choice.
- Background playback keeps the upscale chain idle (no video decoded) and
  defers any chain change until the app is visible again; the adaptive
  controller is frozen while hidden and ignores the decoder warm-up drops for
  3 s after returning, so returning does not trigger a false downgrade.
- Quality picker for adaptive streams (Auto, 4K, 1080p, 720p …) and a LIVE
  badge with "behind live" time and a jump-to-live action.
- Browser-like request headers, a session cookie jar and optional per-link
  User-Agent / Referer / Cookie.
- Playback failures are shown as a full-screen state with an illustration and
  actions (retry, copy link, back), with dedicated copy for 404/403/401.
- The libmpv reference engine stays in compatibility mode: it plays links but
  has no cache, quality picker or media session.
- The app now requests `INTERNET`, `ACCESS_NETWORK_STATE` and the
  media-playback foreground service permissions (see docs/privacy.md).

### Player

- Player screenshots: a camera button in the top bar saves the current frame
  as PNG to Pictures/Sakuro, exactly as shown (after upscaling, at the
  screen's resolution, without subtitles or controls), with a preview and a
  Share action. Works with Media3 and mpv; Android 8–9 ask for storage write
  permission once.
- Folder playlist: previous/next buttons in the player for files in a library
  folder (natural episode order), also in the notification, on the lock
  screen and on headset/car controls. At the end of a video an "Up next" card
  offers the next file; with autoplay on it counts down 5 s and can be
  cancelled.
- Chapters from MKV and MP4 files (Media3 1.11 reads both; mpv's
  `chapter-list` in compatibility mode): gaps on the seek bar, the current
  chapter's name under it (following the finger while scrubbing), and a
  chapter list in the top bar to jump between them. A tap beside an open
  player sheet now closes it.
- Skip opening/ending: chapters named like an opening or ending (Opening, OP2,
  Intro, オープニング, Опенинг; Ending, ED, Credits, エンディング, Титры)
  show a "Skip" button for as long as they play. Skipping a final ending with
  autoplay on opens the next video at once. Episode-length files without such
  chapters get a "+85 s" button above the seek bar instead.
- Audio delay (±2 s in 50 ms steps) for headphones that lag behind the
  picture: in the player's audio and subtitles sheet and in Settings →
  Playback → Audio; global, since it belongs to the headphones. Media3 shifts
  its audio clock (no seek or rebuffer); mpv uses `audio-delay`.
- Media3 1.11.1 (from 1.6.1). Seeking on local files now previews frames
  while dragging the seek bar or swiping (Media3 scrubbing mode); the custom
  start-buffer LoadControl is gone because Media3 1.9+ ships the same
  streaming defaults plus leaner local-file buffers; live positions are hidden
  from system controls by Media3 itself.
- Frame-rate matching (Settings → Playback → Display): Off, Seamless only
  (default) or Always. The screen refresh rate follows the video, removing
  24p judder on 60 Hz panels; Always may switch display modes on TVs.

### Subtitles

- Full ASS/SSA subtitle rendering with libass (fonts embedded in MKV,
  positioning, karaoke, effects), drawn as an overlay above the upscaled
  video. libass and its native stack are built from pinned source submodules
  (`third_party/libass-android`); can be turned off in Settings → Playback.
- External SRT/ASS/VTT subtitles in legacy code pages (Windows-1251,
  Shift_JIS, GBK …) are detected with juniversalchardet and re-encoded to
  UTF-8 instead of showing mojibake; a weak Latin-1 guess yields to the
  device language's usual code page.

### Under the hood

- Dependencies: AGP 9.5.2, Gradle 9.9.2, Decompose 3.6.2, Koin 4.2.2,
  kotlinx.serialization 1.13.0, androidx.activity 1.13.0, androidx.annotation
  1.11.0, Lucide icons 2.2.1 (artifact `icons-lucide-cmp`), libmpv 1.1.0
  (end-of-file now reports mpv's error code), androidx.test 1.7.0/1.3.0.

## 0.1.4

- Rebuilt the Anime SD and Anime HD presets on Anime4K Upscale CNN x2 S and
  dropped their Sharpen pass (Restore CNN). On-device benchmarks scored plain
  Upscale S highest; the old Restore + Upscale chains mostly added
  oversharpening. Anime chains now always use the small Upscale CNN; the
  medium model stays available in custom shader chains.
- Restructured the project into feature modules (library, player, settings,
  benchmark) over a flat core layer, with entry points in `androidApp` and
  `desktopApp`. The Android module moved from `composeApp` to `androidApp`, so
  F-Droid builds now use `subdir: androidApp`. The module graph is enforced by
  `checkModuleGraph`.
- CI now runs Android Lint, strict detekt and a translation check.
- Added missing Japanese translations for the playback session and subtitle
  settings.

## 0.1.3

- Removed AGP dependency metadata from release signing blocks for F-Droid
  policy compatibility.
- Pinned Kotlin tooling metadata to JVM 17 so release APKs remain reproducible
  when F-Droid builds them on JDK 21.
- Hardened the signing workflow with protected release refs, immutable Action
  SHAs, certificate verification and complete stable-asset checksums.

## 0.1.2

- Added upstream-signed reproducible GitHub/F-Droid releases with a dedicated
  Sakuro signing key.
- Disabled AGP's nondeterministic compiled release baseline profiles so clean
  R8 builds produce byte-identical unsigned APKs.

## 0.1.1

- Added a gated release pipeline for unsigned F-Droid APKs and signed Play APK/AAB artifacts, including tag/version validation, dependency-license auditing, R8/resource shrinking, mapping retention, and SHA-256 manifests.

### Added

- Local resume history with library progress, natural-order folder navigation and optional autoplay.
- Opening videos from other Android apps, with library access requested only on demand.
- Subtitle appearance, timing and preferred-language settings for Media3.
- Session-only retry without processing and previewable privacy-filtered diagnostic reports with explicit sharing.
- Media3 audio focus and pause on disconnected headphones.

- Open-source project documentation: license, contributing guide, security policy, code of conduct, issue templates, pull request template, privacy policy, funding metadata, and code ownership.
- README badges and clearer public project status.
- Fastlane quality/release lanes, localized F-Droid store metadata, and CI packaging checks.

### Changed

- New app icon: eclipse ring, play button and sakura blossom, with a matching monochrome variant for Android 13+ themed icons. All icon assets are generated from one script (`tools/branding/generate_app_icon.py`).
- Media3 debug statistics now report the configured shader graph's actual output resolution and retained passes, including pending and passthrough degradation states.
- Adaptive quality now degrades explicit shader chains safely and keeps a localized player status visible while processing is reduced, pending, partially applied, or unavailable; transition logs include the requested/effective chains and runtime reason.
- Public README now reflects the current Android-first Media3/mpv architecture and links to benchmark methodology.
- Internal worklog/research notes are excluded from the public repository surface.
- The `foss` flavor excludes the prebuilt libmpv AAR and native mpv/FFmpeg libraries; the reference engine remains in `full` only.

## 0.1.0

Initial early-alpha Android-first build.

### Added

- Kotlin Multiplatform and Compose Multiplatform project structure.
- Android app target and Desktop/JVM UI sandbox.
- Local video library backed by Android MediaStore.
- Manual video opening through the system picker.
- Shared `PlayerEngine` abstraction and engine registry.
- Media3/ExoPlayer playback engine with GLSL ES video effects.
- libmpv playback engine with vendored Anime4K shader support.
- Fake player engine for desktop and tests.
- Built-in upscale presets and preset import/export primitives.
- Media3 Anime4K shader parser, graph planner, and multi-pass render runtime.
- Debug overlay for playback, engine, codec, resolution, FPS, dropped frames, bitrate, audio, detection, adaptive state, and active preset information.
- Filename and frame-sample content detection.
- Adaptive controller for thermal, battery, power-save, and dropped-frame conditions.
- Gesture controls for playback, seek, speed, brightness, volume, and scale mode.
- Settings backed by multiplatform settings.
- `foss` and `full` Android flavors.
- `tools/sakuro-bench` for frame-based upscale comparison and benchmark reports.
- Inter font and Sakuro branding assets.
- Unit tests for core logic, media library behavior, settings, detection, adaptive control, gestures, mpv mapping, and Media3 Anime4K planning/parsing.
