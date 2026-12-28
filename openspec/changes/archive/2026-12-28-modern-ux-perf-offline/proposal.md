# Proposal

## Why

Mutlu Launcher's core architecture and Rust persistence layer are solid, yet daily ergonomics lag behind modern launchers: open folders display extra chrome instead of just apps, long-press menus and spacing feel oversized, dock/icon/label/animation tuning is limited, dragging an app from the drawer onto the home screen requires a disjointed second tap with no floating animation, and users lack live setting previews, a split notification/control-panel swipe gesture, and a quick in-app restart control. This change (`modern-ux-perf-offline`, Phase 1 of the 2027 roadmap) delivers a comprehensive offline UX, minimalism, and 120 Hz fluidity overhaul without adding any permissions or altering frozen backup/IPC contracts.

## What Changes

- **Minimal Folder Open & Folder Settings Tab**: Open folders show **only app icons** by default (no header, action buttons, or chrome); long-pressing a folder icon or inside an open folder opens its customization controls (Folder Studio). Add a dedicated `Folders` route/tab in `SettingsScreen` with live preview.
- **Live Previews & App Restart**: Add compact live preview cards across applicable `SettingsScreen` sections (Home Screen, Folders, Dock, Drawer, Icons, Animations, Appearance) and add a controlled **Restart Launcher** action in Settings.
- **Minimalist Context Menus**: Redesign `WorkspaceMenuDialog` and `QuickMenuDialog` into compact, high-density Material 3 tonal popup menus with cleaner hierarchy and reduced footprint.
- **Compact Sizing, Labels & Adaptive/Material You Icons**: Tighten default spacing/component sizing with user-adjustable compactness options. Make adaptive icon wrapping/normalization default-on for legacy icons and icon packs in `IconCache`/`IconPackManager`, apply Material You dynamic/monochrome tinting consistently across home, dock, drawer, and folders, and support hiding labels everywhere (home, drawer, and open folders, plus a single global toggle).
- **Dock Customization & Vertical Alignment Fix**: Extend dock configuration with `hidden`, `transparent` (0–100% alpha), `glass`, `dark`, and `pill` styles, vertical offset/bottom-padding tuning, and fix downward item drift so dock icons stay optically centered.
- **Fluid Animations & Drawer Smoothness**: Introduce animation presets (`Snappy`, `Fluid`, `Minimal`, `Reduced`) with motion scale control across drawer, folder, page transitions, and press feedback. Optimize `AppDrawerSheet` (stable keys, deferred state reads, `LazyLayoutCacheWindow` tuning, icon prewarm, spring fling) for silky 120 Hz scrolling.
- **Single-Gesture Drawer-to-Home Drag & Drop**: Upgrade `drawer-drag-drop` so long-press + drag past slop smoothly fades/closes the drawer while a floating icon continuously tracks the finger over `WorkspacePageGrid`, highlighting target cells with live animation and dropping directly on pointer release (supporting edge page turns and `layoutLocked`).
- **Split Middle Swipe-Down & Customizable Control Panel**: Split home downward swipe at `x = width / 2` (left half expands notification shade via existing `EXPAND_STATUS_BAR`; right half opens a new in-app minimalist `ControlPanelSheet`). Add `ControlPanel` to `GestureAction` (including left/right swipe-down bindings) with user-customizable shortcuts, toggles (torch, system settings intents), pinned apps, lock, and restart.
- **Layer 1 In-Launcher Mini Shells (Zero New Permissions)**: Add optional, minimalist in-launcher previews/shells for Dynamic Island (date/torch/battery/notification-count pill), Assistive Touch (compact draggable launcher quick button), and minimal notification bubble chip—strictly scoped inside the launcher with no `SYSTEM_ALERT_WINDOW` or notification-content reading.

## Capabilities

### New Capabilities
- `minimal-folder-studio`: Minimal chrome-free open folder view, long-press configuration access, and dedicated `Folders` settings tab with live preview.
- `settings-live-previews`: Compact live preview cards across Settings routes plus controlled launcher restart action.
- `compact-visual-system`: Reduced minimalist sizing/density options, redesigned compact long-press menus, global and per-surface icon label hiding, and customizable transparent/pill/hidden dock with alignment fix.
- `adaptive-material-icons`: Default-on adaptive icon normalization for legacy apps and icon packs with consistent Material You dynamic/monochrome tinting across all surfaces.
- `drawer-fluidity-animations`: Configurable animation presets (`Snappy`, `Fluid`, `Minimal`, `Reduced`), 120 Hz drawer scrolling optimizations, and single-gesture pointer-tracked drawer-to-home drag-and-drop with floating preview animation.
- `split-control-panel`: Mid-screen split swipe-down (left notifications, right Control Panel) and customizable minimalist in-app Control Panel bound via `GestureAction`.
- `in-launcher-mini-shells`: Optional zero-permission Layer 1 in-launcher Dynamic Island pill, Assistive Touch quick button, and minimal notification bubble indicator.

### Modified Capabilities
- `drawer-drag-drop` (in-flight change `openspec/changes/drawer-to-home-drag-drop`): Replaced conceptually by single-gesture pointer-tracked drag in `drawer-fluidity-animations` (no formal spec exists in `openspec/specs/` yet).

## Impact

- **Contracts affected**:
  - `PERMISSIONS.md`: **Unchanged** — zero new permissions added; all five forbidden permissions (`INTERNET`, `QUERY_ALL_PACKAGES`, `READ_MEDIA_IMAGES`, `REQUEST_INSTALL_PACKAGES`, `CAMERA`) remain absent, and no `SYSTEM_ALERT_WINDOW` is added.
  - `PROTOCOL.md`: **Unchanged** — reuses existing `CoreCommand` variants (`0..35`), including `UpdateFolderStyle` and `PlaceHomeItem`.
  - `BACKUP_FORMAT.md`: **Unchanged** — frozen `v1 -> v2 -> v3` migrations, `.lcfg` v2 `CRC-32`, 8 MiB streaming cap, and golden-byte fixtures remain untouched. New UI-only preferences live in `UiPreferences` (automatically included in Base64 `UiPreferences` inside `.lcfg` v2).
  - `BASELINE.md`: **Unchanged** — API 29–37 (`targetSdk 37`), 16 KB ELF alignment, and R8 configuration remain enforced; drawer frame-time and APK size deltas will be measured.
- **Rust core (`core/`)**: No schema version bump or breaking migration required in Phase 1 (deferred to Phase 2 `schema_v4`).
- **Android UI (`app/`)**: `UiPreferences.kt`, `IconCache.kt`, `IconPackManager.kt`, `MainActivity.kt`, `LauncherStateHolder.kt`, `WorkspaceScreen.kt`, `WorkspacePageGrid.kt`, `WorkspaceDockBar.kt`, `FolderModalDialog` (in `ui/home/`), `AppDrawerSheet.kt`, `SettingsScreen.kt` (and sub-routes), `WorkspaceMenuDialog.kt`, `QuickMenuDialog.kt`, new `ControlPanelSheet.kt`, new `SettingsPreviewCards.kt`, new `InLauncherShells.kt`.
- **Out of scope**:
  - `extended` product flavor, `INTERNET`, GitHub update checker, weather API, live `MediaSessionManager` card, local MCP HTTP server (Phase 3).
  - System-wide overlays (`SYSTEM_ALERT_WINDOW`) or notification content reading (Phase 4).
  - Rust `schema_v4`, `HomeOnly` mode, full page-manager UI, At-a-Glance slot builder, full Theme Studio presets, and English `values/` / `values-tr/` split (Phase 2).
  - Root/Magisk QuickSwitch Recents integration.
