# Sakuro Design System

> Project: **Sakuro** (`com.rinwave.sakuro`)
> Date: 2026-07-02
> Status: design direction, including proposed layouts and responsive behavior.
> Related: [architecture.md](../architecture.md).

## 1. Direction

Sakuro should feel like a premium media player: dark plum twilight, sakura accents, chrome-pink highlights, careful typography, generous spacing, soft shadows/blur, and smooth transitions. The reference is a modern premium player or streaming app, not a hobbyist fork.

Principles:

- **Content over chrome:** UI does not compete with video and fades back during playback.
- **One product runtime:** users should experience Sakuro as a polished Media3 player; libmpv comparison tooling stays out of the normal UI.
- **Tactility:** gestures, micro-animations, and haptics should make actions feel responsive.

## 2. Icons

- Use **Lucide** as the single icon family.
- Compose Multiplatform uses **Compose Icons** (`br.com.devsrsouza.compose.icons:lucide`).
- Keep one outline style, consistent stroke weight, and context-appropriate sizes such as 24 dp in bars and 20 dp inline. Do not mix with Material Icons.

## 3. Typography

- Bundle variable or static app fonts instead of relying on system fonts.
- Primary UI/text font: Inter, because it is neutral and highly readable.
- Optional display accent: Geist or another free grotesk for titles and timeline numbers.
- Use a complete type scale and tabular figures for timecodes.
- Keep font licenses in the repository; OFL/free licensing matters for F-Droid.

## 4. Color And Theme

- Base: dark cinematic plum/twilight palette from [brand.md](brand.md).
- Material 3 is the token foundation, extended with brand colors:
  - `background #120A17`, `surface #1E1226`, `surfaceElevated #2A1A34`, `twilight #4A2A5A`
  - `outline #876799` for the edge of a control; `twilight` is too dark for that
  - `accentSakura #EC8FC0`, `accentLavender #A57FD6`, `accentIris #8C9BEF`, `glowMagenta #C94F9C`
  - text `#F3E9F2`, muted text `#B9A7C4`
- Accents are used sparingly for active preset, upscale-on state, and focus.
- Glow is restrained and should not read as neon.
- Video controls use translucent overlays and scrims with WCAG-minded contrast over arbitrary frames.
- The shortcut guide and player status cards use the shared
  [Sakuro overlay style](../../core/core-designsystem/src/commonMain/kotlin/com/rinwave/sakuro/core/designsystem/SakuroOverlay.kt)
  for the translucent plum gradient, fine border, soft shadow and circular
  icon accent. The guide uses individual keycaps. Status cards pair an icon
  with the resulting state and dismiss automatically.

### Player HUD

Every action in the player reports through one HUD system in
[`feature-player/hud`](../../feature/feature-player/src/commonMain/kotlin/com/rinwave/sakuro/feature/player/hud/HudSurface.kt).
`HudSurface` owns the look (Sakuro overlay, 22 dp corners, 44 dp thickness,
semibold label text with tabular figures) and `HudSlot` owns the motion (fade
with a slight scale). New indicators use both instead of styling their own.

| Action | HUD |
| --- | --- |
| Volume | Vertical capsule on the right |
| Brightness | Vertical capsule on the left |
| Zoom | Compact pill, `1.25×`; the icon marks fit and fill |
| Hold to speed up | Pill with running chevrons, `» 2×` |
| Seek | Frame preview with the target time and the offset. Streams show the times only |
| Lock | The unlock pill, whose shackle closes when the lock engages |

Double-tap seek, swipe to PiP, the held original and shortcut feedback share
the same surface. The top center shows one HUD at a time.

### Optional scene colors

The Android player can tint the edge scrims, transport button backgrounds and playback panel from a 32 × 18 sample of the video surface. The setting is off by default. Keep selection accents sakura and leave the video, text, subtitles and icons unchanged. Do not capture the window or persist sampled pixels.

Share one sample between controls and the playback panel while either is visible. Allow 180 ms to settle after seeking, wait 2.5 seconds between playback samples, and sample a paused frame once. Ignore dark bars, near-neutral pixels and isolated highlights. Fade meaningful changes over 950 ms and use the default scrims when a sample is unavailable.

### Shared Compose components

The common implementation lives in `core/core-designsystem`. Feature modules supply localized copy, actions and state. Keep playback, storage and network dependencies in the feature.

| Purpose | API | Usage |
| --- | --- | --- |
| Layout | `SakuroSpacing` | xxs 4, xs 8, sm 12, md 16, lg 24 and xl 32 dp. Use sm between related items and md for panel insets. |
| Icons | `SakuroSize` | Lucide outline at 20 dp inline and 24 dp in toolbars. Keep touch targets at least 48 dp. |
| Corners | `MaterialTheme.shapes` | Use medium for controls, large for cards and extraLarge for dialogs. Docked panels keep their bottom corners square. |
| Top-level navigation | `SakuroDock`, `SakuroRail`, `SakuroDestination` | Top-level destinations of a screen. Use the rail from `SakuroBreakpoints.mediumWidth` on and below `compactHeight`. |
| Main sections | `SakuroSectionScaffold`, `SakuroBarAction` | The top bar and insets of one section. The glow and the dock or rail around it belong to `HomeScreen` (`shared`), so a section never draws them. |
| Branding | `SakuroWordmark`, `Modifier.sakuroTwilight()` | Main sections only; the glow also backs the server folder browser. It paints over the page background, so place it on a screen that already has one. |
| Selection | `SakuroChoice`, `SakuroChip`, `SakuroChipGroup`, `SakuroDetailChip` | Use `SakuroChipGroup` for one choice out of a few short options and `SakuroDetailChip` when a chip needs a second line. Group mutually exclusive rows with selectableGroup. Key dynamic rows by stable ID to keep animation state attached to the correct item. |
| Surfaces | `SakuroDialog`, `SakuroAlertDialog`, `SakuroCard`, `SakuroDismissArea` | Use a dialog for an editor or picker and an alert for a short decision. Keep long forms scrollable with actions outside the scroll area. For a custom panel put `SakuroDismissArea` behind the content instead of a clickable scrim, and give the panel its own close button. |
| Forms | `SakuroTextField`, `SakuroPasswordField`, `SakuroSegmented` | Put required fields first and mark the rest optional in the label. Set `closeOnOutsideTap = false` on the dialog so a stray tap keeps the input. |
| Actions | `SakuroAction`, `SakuroSecondaryAction` | One main action per screen, card or dialog, with an outlined one next to it when needed. Set `fillWidth = false` in a row or among settings. |
| Navigation | `SakuroNavRow`, `SakuroNavCard`, `SakuroPickerRow` | A row inside a panel, a standalone card, and a filled row that opens a picker or dialog. Change `trailingIcon` when the row leaves the app. |
| Hidden content | `SakuroExpander`, `Modifier.expandable` | A button that shows or hides the content under it. It tells screen readers whether the content is open. |
| Settings rows | `SettingSwitchRow`, `SettingSliderRow`, `SettingChoiceRow`, `SakuroSlider` | Use them in settings and in the player panel instead of a bare `Switch` or `Slider`. The whole switch row is the touch target. Pass `subtitle = null` when the title says enough. |
| Lists | `SakuroListTile`, `SakuroGlyph`, `SakuroBadge`, `SakuroSectionHeader`, `SakuroBreadcrumbs` | One tile per server, folder or file. The glyph tint tells kinds apart; always repeat that meaning in text or a badge. |
| Empty screens | `SakuroEmptyState` | Say what the screen is for and offer one primary action. Short windows put the glyph beside the text. |
| Full-screen states | `SakuroStatusScreen` | Use it when a failure or the end of a stream replaces the content. Put the action most likely to help first. |
| Over video | `SakuroOverlayCard`, `SakuroScrimLabel`, `sakuroOverlay` | A card for a notice or suggestion, a small label that stays readable on any picture, and the surface of the player HUD. |
| Announcements | `Modifier.announced` | Makes screen readers speak a notice that appears on its own. Put it on the text, not around buttons. |
| Common labels | `SakuroStrings`, `SharedStrings` | Take Cancel, Save, Delete and similar labels from `SakuroStrings`, and app texts used by several features from `SharedStrings` in `core/core-ui`. Add a feature string only when its wording differs. |
| Feedback | `SakuroSkeleton`, `SakuroNotice` | Supply a localized loading label. Give empty results a useful next step and include a retry action only for recoverable errors. |

`SakuroMotion` defines selection, panel and loading timings. Selection feedback uses the current Compose haptic provider so the player can mute feedback for its entire subtree. Trigger haptics from user actions only.

## 5. Key Screens

- **Library:** local files as a grid, list or large cards under a twilight glow. A
  floating dock (a side rail in wide or short windows) switches between Videos,
  Folders and Network. The top bar holds the wordmark, Open file, View and
  sort, and a menu with Refresh and Settings; pull to refresh works too. Quick
  search is not implemented yet.
- **Player:** minimal chrome, gestures, upscale indicator, track/subtitle selection.
- **Network:** a section of the same dock, with Add server in the top bar. Continue watching from servers, saved servers, servers nearby, folder browser with breadcrumbs, direct links. The dock hides inside a server.
- **Settings:** default upscale preset, content auto-detect, gestures, theme, auto-hide behavior, and optional debug controls.
- **Preset manager:** built-in and user presets, create/edit, import/export.
- **Upscale overlay:** quick preset and status access.
- **Debug overlay:** unobtrusive monospace "stats for nerds".

UI iteration happens on the Desktop target with `FakePlayerEngine`, Compose Multiplatform, and Compose Hot Reload.

## 6. Motion

- Transitions are smooth, short, and stable.
- Controls fade out automatically during playback.
- Paused state can add a subtle dim.
- Switching upscale should include a small feedback animation so the feature feels real.

## 7. Adaptivity

The app must work across phones, tablets, foldables, resizable/multi-window, split-screen, and desktop windows. Avoid fixed sizes and portrait-only assumptions. The patterns below are design targets; the current app does not yet depend on Material3 Adaptive or implement every proposed pane/navigation layout.

- Use `WindowSizeClass` branches, not "phone/tablet" checks or hardcoded dp thresholds. Until Material3 Adaptive is added, `SakuroBreakpoints` holds the same boundaries.
- Use `calculateWindowSizeClass()` from Material3 Adaptive for shared Android/desktop/iOS behavior.
- Navigation can move from bottom bar to rail to wider drawer/rail as size grows.
- Library/player can use `ListDetailPaneScaffold` on larger screens and separate Decompose screens on compact screens.
- Library grids use adaptive columns, not fixed counts. Grid cards get wider from `SakuroBreakpoints.expandedWidth` on.
- Video surfaces fit the window and support portrait, landscape, and fullscreen.
- Controls scale with room: spacious on tablets/expanded layouts, compact on phones, with bottom sheets when needed.
- Respect safe areas, cutouts, rounded corners, and system bars through `WindowInsets`.
- Foldable and resizable changes must preserve state.
- The lower supported width should be around 320-360 dp; content scrolls, long text wraps, and critical actions remain reachable.
- Check layouts under larger system font sizes and high density.

## 8. Assets And Licenses

- Fonts must be free and bundled with the repository.
- Lucide icons are ISC licensed and compatible.
- The `foss` flavor must not include proprietary assets or fonts.
