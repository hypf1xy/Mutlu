# Design

## Context

See `proposal.md` for motivation and scope. Relevant observed codebase facts:
- `core/src/model.rs` already defines `FolderItem` (`preview_style`, `shape`, `bg_color_argb`, `bg_alpha_percent`, `open_columns`, `show_labels_in_open`, `sort_mode`), `ThemeMode`, `IconShape` (10 shapes), and `CoreCommand::UpdateFolderStyle` / `PlaceHomeItem` — no Rust schema bump is needed in Phase 1.
- `UiPreferences.kt` stores UI-only preferences (`GestureAction`, `PageTransitionEffect`, `DockStyle`, `NotificationBadgeMode`, `drawer_*`, `accent_palette`, `themed_icon_color`, `themed_over_pack`) and is already serialized inside `.lcfg` v2 backups.
- `HomeFolderTile.kt` hosts `FolderModalDialog`; `WorkspaceDockBar.kt` renders the dock (`RoundedCornerShape(32.dp)`); `WorkspaceMenuDialog.kt` and `QuickMenuDialog.kt` render long-press dialogs; `SettingsScreen.kt` routes (`Home`, `HomeScreen`, `Wallpaper`, `Drawer`, `Icons`, `Search`, `Gestures`, `Backup`, `About`) already exist alongside `FolderSettingsSection.kt`.
- `openspec/changes/drawer-to-home-drag-drop` improved pull physics via `drawerProgressProvider` and added a two-step tap-to-drop flow (`draggingDrawerApp`), which closes `AppDrawerSheet` immediately on drag start and loses continuous pointer tracking.
- Hard constraints: zero new permissions (`PERMISSIONS.md` untouched), zero `core/` breaking changes (`PROTOCOL.md`, `BACKUP_FORMAT.md` untouched), preserve 16 KB ELF alignment and R8 config (`BASELINE.md`).

## Goals / Non-Goals

**Goals:**
- Keep all Phase 1 changes strictly inside `app/` (`UiPreferences`, `IconCache`, `IconPackManager`, Compose UI, and JVM unit tests).
- Deliver 120 Hz-friendly drawer scrolling and genuine single-gesture floating drag-and-drop from drawer to home.
- Reuse existing `CoreCommand` dispatch paths (`UpdateFolderStyle`, `PlaceHomeItem`, `UpdateSettings`) for persisted workspace state.
- Centralize animation specs, sizing/density tokens, and live preview cards so settings changes are immediately visible and reusable across Phase 2 themes.

**Non-Goals:**
- Rust `schema_v4`, `HomeOnly` mode, full page-manager UI, At-a-Glance custom slots, full Theme Studio presets, and English `values/` split (Phase 2).
- `extended` flavor, `INTERNET`, GitHub updater, weather, live `MediaSessionManager`, local MCP HTTP server (Phase 3).
- System-wide `SYSTEM_ALERT_WINDOW` overlays or notification content reading (Phase 4).

## Decisions

### 1. Store Phase 1 UI options in `UiPreferences` (no Rust schema bump)
- **Choice:** Add new Phase 1 keys (`ui_density_scale`, `show_folder_chrome_in_open`, `hide_all_labels`, `dock_alpha_percent`, `dock_bottom_offset_dp`, `animation_preset`, `animation_speed_percent`, `adaptive_normalize_icons`, `split_swipe_down_enabled`, `swipe_down_left_action`, `swipe_down_right_action`, `control_panel_tiles`, `control_panel_apps`, `in_launcher_island_enabled`, `in_launcher_assistive_enabled`, `in_launcher_bubble_enabled`) to `UiPreferences.kt`.
- **Rationale:** Zero migration risk to `v1 -> v2 -> v3` or `.lcfg` v2 fixtures; `UiPreferences` is already backed up and restored atomically via `.lcfg` v2.
- **Alternative considered:** Bump `core/` to `SCHEMA_VERSION = 4` now. Rejected because Phase 2 already needs a coordinated `schema_v4` migration for `HomeOnly`, `at_a_glance_slots`, and themes; doing one clean `v4` bump avoids double migrations.

### 2. True single-gesture drawer-to-home drag overlay at `MainActivity` root
- **Choice:** Lift pointer tracking state (`DrawerDragSession(app, pointerRootOffset, active)`) to the root container above both `WorkspaceScreen` and `AppDrawerSheet` (or intercept pointer events in a shared `Modifier.pointerInput` overlay). When `detectDragGesturesAfterLongPress` passes touch slop in `AppDrawerSheet`:
  1. Start `DrawerDragSession` at the current root coordinates.
  2. Animate `drawerProgress` smoothly to `0f` (alpha/translation out) **without disposing the pointer session host** by keeping pointer ownership at the root overlay or routing `onDrag`/`onDragEnd` callbacks through a remembered stable state object before `AppDrawerSheet` leaves composition (delay full unmount until pointer release, fading sheet `alpha = 0f` and disabling hit-testing with `graphicsLayer`).
  3. Render a floating `AppIconTile` (`scale = 1.12f`, soft elevation, shadow) tracking `pointerRootOffset` inside `graphicsLayer { translationX/Y = ... }` (zero per-frame recomposition).
  4. Hit-test `WorkspacePageGrid` bounds for live cell highlight animation and edge page-turn timer (`edgePx = 28.dp`, ~550 ms dwell).
  5. On pointer release, invoke existing `stateHolder.dropDraggingDrawerAppOnCell(target)` (`CoreCommand.PlaceHomeItem`), animate drop-snap into the cell, and then unmount the drawer cleanly.
- **Rationale:** Keeping the originating `pointerInput` mounted (visually hidden at `alpha = 0f` until `onDragEnd`/`onDragCancel`) is the most reliable cross-API way in Compose to prevent Android/Compose from cancelling the pointer stream when the sheet closes!
- **Alternative considered:** Using platform `View.startDragAndDrop`. Rejected because it introduces inconsistent OEM drag shadows and harder custom cell/edge animations.

### 3. Minimal open folder + long-press Studio trigger
- **Choice:** In `FolderModalDialog` (`HomeFolderTile.kt`), default `showChrome = false`: render only the padded rounded container and the grid of app icons (labels follow `folder.showLabelsInOpen && !hideAllLabels`). Attach `combinedClickable(onLongClick = ...)` on the folder modal backdrop/container padding to open Folder Studio. Promote existing `FolderSettingsSection.kt` to a dedicated `SettingsRoute.Folders` route in `SettingsScreen.kt` with a live preview card at the top.
- **Rationale:** Reuses existing `FolderItem` fields and `CoreCommand.UpdateFolderStyle` without duplicating logic.

### 4. Centralized `LauncherMotion.kt` and `LauncherDensity.kt`
- **Choice:** Add two small, focused files under `ui/theme/` (or `ui/components/`):
  - `LauncherMotion.kt`: maps `AnimationPreset` (`Snappy`, `Fluid`, `Minimal`, `Reduced`) + `animationSpeedPercent` (50–150%) to Compose `SpringSpec` / `TweenSpec` factories used across drawer, folder, page transitions, context menus, and press feedback.
  - `LauncherDensity.kt`: computes compact baseline metrics (smaller icon padding, tighter menu rows, refined typography scale, dock optical vertical offset accounting for `WindowInsets.navigationBars`) scaled by `uiDensityScale` (`Compact` 85%, `Balanced` 92%, `Default` 100%).
- **Rationale:** Single source of truth keeps live previews in Settings 100% faithful to actual workspace rendering.

### 5. Adaptive icon normalization & Material You consistency in `IconCache.kt`
- **Choice:** Default `adaptiveNormalizeIcons = true` in `IconCache.kt` / `IconRenderConfig`. When an app or icon pack drawable is non-adaptive (or has irregular opaque bounds), scale it to ~68–72% safe area inside a synthesized adaptive background (sampled edge/dominant tonal color, or Material You `surfaceContainerHigh`/`primaryContainer` when `themedIcons` is on) and clip with the active `IconShape`. Include `adaptiveNormalizeIcons` and Material You palette signature in cache keys so changes invalidate cleanly.
- **Rationale:** Fixes mismatched square/shrunk/oversized icons across both raw icons and third-party packs while keeping rendering off the main thread in `IconCache`.

### 6. Split swipe-down + minimalist `ControlPanelSheet`
- **Choice:** In `WorkspaceScreen.kt`, read the initial `down.position.x` relative to container width in vertical drag detection. When `splitSwipeDownEnabled` is true and drag delta exceeds slop downward, dispatch `swipeDownLeftAction` (default `Notifications`) if `x < width / 2`, or `swipeDownRightAction` (default `ControlPanel`) if `x >= width / 2`. Implement `ui/home/ControlPanelSheet.kt` as a sleek M3 tonal bottom/top-anchored modal overlay with editable quick tiles (torch, Wi-Fi/Bluetooth/Display/Sound/DND/System settings intents, lock screen, restart launcher, search, pinned apps). Also extend `GestureAction` with `ControlPanel` and allow horizontal/left-right swipe gesture opt-in when configured.
- **Rationale:** Strictly uses existing `EXPAND_STATUS_BAR` and standard Android `Settings.ACTION_*` intents — zero new permissions.

### 7. Layer 1 in-launcher mini shells (`InLauncherShells.kt`)
- **Choice:** Three lightweight, default-off (or opt-in toggle) composables hosted strictly inside `WorkspaceScreen`'s overlay box:
  - `InLauncherDynamicIsland`: top capsule showing date, torch state, battery level (`BatteryManager` sticky broadcast), and unread dot count; expands cleanly on tap.
  - `InLauncherAssistiveTouch`: draggable edge-snapping minimal circle button opening a compact action popover (`Home`, `Control Panel`, `Notifications`, `Torch`, `Lock`, `Restart`).
  - `InLauncherNotificationBubble`: floating unread-count chip using existing `NotificationDotService` package counts (never reads notification text).
- **Rationale:** Gives users immediate utility in the `offline` flavor and sets up shared UI components for Phase 4 system-wide overlays in `extended`.

### 8. Controlled launcher restart helper
- **Choice:** Extract `restartLauncher(context: Context)` in `platform/LauncherRestart.kt`: flushes pending `UiPreferences` (`commit()`), creates a launch `Intent` with `FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_CLEAR_TASK`, starts it, and calls `finishAndRemoveTask()` / exits cleanly (`Process.killProcess` optional fallback via confirmation). Guard against restart loops.
- **Rationale:** Reliable across API 29–37 without background receivers or special permissions.

### 9. Live preview components (`SettingsPreviewCards.kt`)
- **Choice:** Build lightweight, reusable Compose preview cards reusing the real `AppIconTile`, `WorkspaceDockBar` mini-rendering, `Folder` mini-tile, and `LauncherMotion` animated sample dot/card so every Settings section visually mirrors live toggles without heavy off-screen bitmaps.

### 10. Drawer 120 Hz scroll optimization
- **Choice:** Audit `AppDrawerSheet.kt` to ensure:
  - Stable `key` + `contentType` on `LazyVerticalGrid` items.
  - Zero per-frame state reads outside `graphicsLayer` / `derivedStateOf`.
  - Prewarm visible + 1-screen-ahead icons on a background dispatcher when the drawer opens.
  - Tune `LazyLayoutCacheWindow` and custom spring fling spec matched to `LauncherMotion`.
  - Avoid unnecessary `Modifier.blur` or per-tile allocations during active scrolling.

## Risks / Trade-offs

- **[Risk] Pointer stream cancellation during single-gesture drawer drag when hiding `AppDrawerSheet`** → Mitigation: Do not unmount `AppDrawerSheet` until `onDragEnd`/`onDragCancel`; fade via `graphicsLayer { alpha = 0f }` and suppress hit-testing on inactive children while keeping the drag gesture coroutine alive.
- **[Risk] Split swipe-down conflicts with edge gesture or horizontal page swiping** → Mitigation: Only classify downward swipe after vertical delta dominates horizontal delta by a clear ratio and exceeds touch slop; record `startX` strictly at pointer-down.
- **[Risk] Adaptive icon normalization over-insets already-padded transparent icons** → Mitigation: Inspect transparent border ratios (`hasTransparentBorderPixels` already exists in `IconCache.kt`) before applying inset scaling, and add unit tests for boundary cases.
- **[Risk] Restart action leaves stale JNI singleton or corrupts mid-write state** → Mitigation: Wait for active `CoreTxCoordinator` transaction / `commit()` preferences before relaunching, and verify clean reopen on API 29–37.
- **[Risk] Live previews slow down Settings screen open** → Mitigation: Keep preview cards pure Compose with small fixed item counts (4–6 cached sample icons), no extra disk I/O or background loops.
