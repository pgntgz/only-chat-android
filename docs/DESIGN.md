# OnlyChat Design System

OnlyChat follows **Material Design 3 (MD3)** with custom expressive spring motion tokens (`Motion.kt`) on stable `material3 1.4.0` (note: `MaterialExpressiveTheme`/`MotionScheme` are still `internal` in 1.4.0), with Android 12+ Dynamic Color and a clean surface hierarchy inspired by sing-box for Android (SFA).

## 1. Color & Surfaces
- **Seed Color (fallback)**: Indigo `#4F46E5` → `#8B7CF6` launcher gradient.
  - Light: `primary #5250C4`, `onPrimary #FFFFFF`, `primaryContainer #E2DFFF`, `onPrimaryContainer #0E0069`.
  - Dark: `primary #C3C0FF`, `onPrimary #2A1FA0`, `primaryContainer #413DB0`, `onPrimaryContainer #E2DFFF`.
- **Dynamic Color**: Enabled by default on API 31+; configurable in Settings.
- **Pure Black (OLED)**: Optional dark-mode override setting `background`/`surface` to `#000000` and stepping `surfaceContainer*` accordingly.
- **Window Splash**: `values/themes.xml` (`#FFFBFF`) and `values-night/themes.xml` (`#131316`) prevent white flash on cold start.

## 2. Typography
- Pure MD3 default `Typography()` scale (`bodyLarge` 16/24sp, `titleLarge` 22sp Regular, `labelLarge` 14sp Medium). Do not shrink defaults.
- **`CodeTextStyle`**: `FontFamily.Monospace`, 13sp / 20sp line height — used for code blocks, wire IDs, model slugs, headers, and JSON payloads.

## 3. Shapes & Grouped Cards
- Global `OnlyChatShapes`: `extraSmall` 4dp, `small` 8dp, `medium` 16dp, `large` 24dp, `extraLarge` 32dp.
- **Connected Grouped Lists** (`SettingsGroup` / `groupItemShape`):
  - Single item: 20dp all corners.
  - First item: 20dp top, 4dp bottom.
  - Middle item: 4dp all corners.
  - Last item: 4dp top, 20dp bottom.
  - 2dp gap between items on `surfaceContainer`.
- **Bubbles & Containers**:
  - User message bubble: `(20, 20, 6, 20)`dp, `primaryContainer`, max width 85% of screen.
  - Composer pill: 28dp rounded `surfaceContainerHigh`.
  - Code blocks & thinking cards: 16dp rounded `surfaceContainerLow` (code header `surfaceContainerHigh`).

## 4. Motion Tokens (`ui/theme/Motion.kt`)
| Token | Damping | Stiffness | Usage |
|---|---|---|---|
| `spatialFast` | 0.9 | 1400 | Small positional shifts (variant ticker) |
| `spatialDefault` | 0.9 | 700 | Nav transitions, list placement, expand/collapse |
| `spatialSlow` | 0.9 | 300 | Large layout transitions |
| `expressiveFast` | 0.6 | 800 | Send/stop morph, FAB, press-scale (`0.96f`) |
| `expressiveDefault` | 0.8 | 380 | Empty state stagger, focal cards |
| `expressiveSlow` | 0.8 | 200 | Hero transitions |
| `effectsFast` | 1.0 | 3800 | Opacity/color snaps (copy check, choice bg) |
| `effectsDefault` | 1.0 | 1600 | Fade in/out on nav and list items |
| `effectsSlow` | 1.0 | 800 | Ambient fades |

## 5. Haptic Feedback (`ui/common/Haptics.kt`)
Respects `UiPrefs.haptics` toggle (via `LocalHapticsEnabled`).

| Event | Method | Android Constant (API 34+ / fallback) |
|---|---|---|
| Selection / chip / tab / variant / chevron / model picker open / stream finish | `tick()` | `SEGMENT_TICK` / `CLOCK_TICK` |
| Send / copy / save / apply policy | `confirm()` | `CONFIRM` / `VIRTUAL_KEY` |
| Stop / reset / delete confirm / stream error | `reject()` | `REJECT` / `LONG_PRESS` |
| Any `Switch` toggle | `toggle(on)` | `TOGGLE_ON` / `TOGGLE_OFF` / `CLOCK_TICK` |
| Drawer conversation long-press | `longPress()` | `LONG_PRESS` |

## 6. Iconography
- Source: **Material Symbols Rounded** (`24px.svg` converted to VectorDrawable). Zero hand-drawn UI icons.
- **Filled = Active**: Use `_filled` variants for pinned items, expanded thinking, selected model checkmark, and always for `stop_filled`.
- **Sizing Rules**:
  - Standalone `IconButton`: 24dp icon inside default 48dp touch target.
  - Inside chips & buttons: 18dp.
  - Leading icons in `ListItem`: 24dp.

## 7. Component Selection Rules
- **Routing Suffixes (with description + wire badge)**: `ChoiceItem` radio list.
- **Short discrete options (2–5 items, ≤6 chars each)**: `SingleChoiceSegmentedButtonRow` via `SegmentedChoice`; automatically falls back to `FilterChip` `FlowRow` when longer.
- **Boolean API/App settings**: `SwitchItem` with check thumb icon and wire parameter name in monospace.
- **Numeric sampling parameters (`temperature`, `top_p`)**: `SliderItem` with explicit default/custom toggle.
- **Primary separation of concerns**:
  - Model picker (`ModelPickerSheet`): Top bar model pill.
  - API Policy (`PolicyBottomSheet`): Top bar `tune` button (tabs: 路由 / 生成 / 高级).
  - System Prompt (`SystemPromptDialog`): Overflow menu or top-of-list chip when set.
  - Wire Inspector (`WireInspectorSheet`): Footer info button or overflow menu (tabs: 请求 / 响应 / 请求头).
