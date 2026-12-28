# Privacy Policy

Sakuro is a local-first video player. The current app does not include accounts, analytics SDKs, advertising SDKs, crash reporting SDKs, cloud sync, or telemetry.

## Summary

- Sakuro reads local video metadata to build the on-device library.
- Sakuro stores settings, subtitle preferences and preset preferences locally.
- Playback progress for up to 200 recently watched video URIs (local files and stream links) is stored locally to offer resume playback.
- Debug information is shown locally in the app.
- `sakuro-bench` captures and reports are generated locally by the developer running the tool.
- Sakuro connects to the network to play a stream link you open. Playback may
  also contact redirect targets and servers referenced by its manifest or
  playlist.
- Sakuro connects to the SMB, WebDAV, FTP and DLNA servers you add. Searching for
  nearby servers also reads the description of DLNA servers that answer.
- If you set up OpenSubtitles, Sakuro sends it your search text when you search
  for subtitles. The text is prefilled from the video's file name.
- Sakuro does not send your media library, playback activity, settings, debug overlay data, benchmark captures, or reports to Sakuro/Rinwave servers.

## Android App Data

Sakuro may access local video files and video metadata through Android MediaStore and the system file picker.

This can include:

- video display name;
- content URI;
- duration;
- width and height;
- file size;
- date added;
- folder/bucket name;
- codec and playback information exposed by the selected playback engine.

This data is used to show the local library, open videos, choose presets, and display playback/debug information. It stays on the device.

## Permissions

The Android app currently requests these storage permissions:

- `READ_MEDIA_VIDEO` on modern Android versions;
- `READ_EXTERNAL_STORAGE` on Android 12 and older;
- `WRITE_EXTERNAL_STORAGE` on Android 8–9 only, asked the first time you save a
  player screenshot. Android 10 and newer save screenshots to
  `Pictures/Sakuro` without any permission.

Library permission is requested only when you choose to connect the media library. You can instead open an individual file with the system picker or another app without granting access to the whole library.

The app also requests `INTERNET` and `ACCESS_NETWORK_STATE` for network streams, servers and subtitle search (see below). Neither is used unless you open a stream link, use the Network screen, play a video from a server or use OpenSubtitles.

`FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK` keep playback alive in the background. While a video plays, Sakuro publishes a standard media session: the system media notification, lock screen, Bluetooth/headset buttons and companion devices (watch, car) can see the video title and control playback, as with any media app. Background playback can be turned off in Settings → Playback.

## Network Streams

You can paste a direct link to an HLS playlist, a DASH manifest or a video file, or open it in Sakuro from another Android app by sharing a link, selecting text or opening a media URL. Sakuro then makes ordinary HTTP(S) requests to that server, its redirect targets, and any media servers named by the playlist or manifest, with browser-like headers: Chrome's reduced user agent (a fixed Android version and no device model) tagged `Sakuro/<version>`, and your device language. It sends no accounts or identifiers of its own. Cookies a stream server sets are kept in memory for the app session and sent back according to the server's cookie scope; they are never written to disk. A User-Agent, Referer or Cookie you type under "Advanced" is applied to requests for that stream.

Downloaded parts of streams are cached in the app's cache directory (default limit 1 GB, adjustable or off in Settings → Playback, where it can also be cleared). Playlists and manifests are not cached. Android may also clear this directory when storage runs low. Plain `http://` links are allowed because many streams use them; such traffic is not encrypted and can be seen by your network operator.

The stream server sees your IP address and what you request, as with any web request; its own privacy policy applies. Connectivity state is read only to pause reconnect attempts while the device is offline. Stream links are kept on the device in the bounded playback history, like local URIs, and are excluded from diagnostic reports.

## Network Servers

On Android 17 and newer, Sakuro asks for access to the local network (`ACCESS_LOCAL_NETWORK`) when you open a server or link at a home address, or when you allow the search for nearby servers. Android words this as finding and connecting to nearby devices. Sakuro uses it only for these connections and that search. Everything else works without it.

When you add an SMB, WebDAV or FTP server, Sakuro stores its name, address, port, folder and user name on the device. The password is stored separately, encrypted with a key held in the Android Keystore. If a backup is restored on another device, that copy cannot be decrypted there and you enter the password again. Removing a server deletes its password.

Sakuro signs in to the server to list folders and read the videos and subtitle files you open. Playback progress uses the server's internal identifier and the file path, never the password. Plain FTP and WebDAV over `http://` send the password and videos unencrypted; turn on the secure connection when the server supports it. If you choose to trust a self-signed certificate, its fingerprint is saved for that server only.

While the Network screen is open, Sakuro searches the local network for servers that announce themselves (mDNS). Results are shown on screen and are not stored unless you add one.

The same search asks for DLNA media servers (SSDP) and reads the name of each one that answers. `CHANGE_WIFI_MULTICAST_STATE` lets the app receive such answers on Wi-Fi and is used only during a search. When you open a DLNA server, Sakuro saves its name, address and permanent device ID, and searches for that ID if the address changes. DLNA has no sign-in and no encryption: anyone on your network can see what is played.

## Online Subtitles

The Android app can search for subtitles on [OpenSubtitles](https://www.opensubtitles.com). This is off until you enter your own OpenSubtitles API key, and nothing is sent until you tap search, download or sign in.

- **Search** sends the text in the search field and the chosen subtitle language. Sakuro fills the field with a title taken from the video's file name; you can edit it first. The video itself, its path and its link are not sent.
- **Download** sends the number of the subtitle file you picked, then fetches the file from the address OpenSubtitles returns.
- **Signing in** is optional and sends your user name and password to OpenSubtitles. Sakuro keeps neither. The session token stays in memory until you sign out or the app closes.

Requests use HTTPS and carry the Sakuro version. Your API key goes with every request except the fetch of the file itself. OpenSubtitles also sees your IP address, and can link searches to the account that owns the key; its own privacy policy applies.

The API key is encrypted on the device with a key from the Android Keystore, like server passwords. A backup may contain the encrypted value, but it cannot be read on another device, so you will need to enter the key again there. A key saved by Sakuro 0.5.0 or earlier is encrypted, and its unencrypted copy deleted, the first time you open the subtitle search or its settings. You can remove it in Settings → OpenSubtitles. Downloaded subtitles are kept in the app's cache directory so they can be opened again without a new download; you can delete them in the same settings.

## Settings And Presets

Sakuro stores app settings locally through multiplatform settings. Stored values may include:

- selected playback engine;
- default upscale preset;
- debug overlay setting;
- adaptive mode setting;
- gesture settings;
- library sort preferences;
- user presets and pinned preset choices;
- the audio, subtitle, preset and sort choices of up to 200 folders, stored with the folder's system ID or name, or its path on a saved server;
- subtitle size, background, position, delay and preferred language;
- subtitle search language for OpenSubtitles;
- next-video autoplay, once you turn it on or off;
- whether the Auto preset has been offered;
- saved network servers without their passwords;
- bounded playback history containing local URI or stream link, position and duration.

These settings remain local to the device or desktop sandbox environment.

## Debug Overlay

The debug overlay can show technical playback data such as engine, decoder, codec, resolution, FPS, dropped frames, bitrate, audio information, active preset, detected content class, adaptive state, and device signals.

This information is displayed locally. If you share screenshots or logs publicly, review them first for private file names, folder names, or media details.

## Diagnostic Reports

The player can prepare a technical report for you to preview. It contains the app version, device/OS information, engine, canonical codec labels, resolutions, frame statistics, processing state and an error code. It excludes video titles, file paths, media URIs, raw logs, images and custom preset names.

Nothing is exported until you explicitly copy the preview or choose Share and select a destination in the system chooser. The receiving app handles any further transmission under its own privacy policy.

## sakuro-bench

`tools/sakuro-bench` is a local developer tool. It can use Android `adb screencap`, local images, local video frames, ffmpeg, mpv, and vendored shader files to create benchmark reports.

Generated captures and reports can contain visual content from your videos and metadata about the benchmark scenario. They are local artifacts and are ignored by git by default. Do not share benchmark reports publicly unless you have the right to share the captured media.

## Third Parties

Sakuro uses open-source libraries and platform APIs for playback, UI, settings, media scanning, and benchmarking. The current app build does not use third-party analytics, ads, cloud sync, or crash reporting services. OpenSubtitles is the only third-party service built into the app, and it is optional.

Future optional services, if added, must be documented here before release.

## Security Reports

For privacy or security issues, follow [SECURITY.md](../.github/SECURITY.md). Please do not publish sensitive reports as public issues before triage.
