# Tasks

> **Note:** Phase 1 makes no Rust `core/` schema or `PROTOCOL.md`/`BACKUP_FORMAT.md`/`PERMISSIONS.md` changes. All implementation tasks live in `app/`.

## 1. Preferences, Motion & Compact Density Foundations (`app/`)

- [x] 1.1 Extend `app/src/main/kotlin/com/hafif/launcher/platform/UiPreferences.kt` with Phase 1 keys and defaults (`ui_density_scale`, `show_folder_chrome_in_open = false`, `hide_all_labels = false`, `dock_alpha_percent`, `dock_bottom_offset_dp`, `DockStyle.Transparent` and `DockStyle.Pill`, `animation_preset`, `animation_speed_percent`, `adaptive_normalize_icons = true`, `split_swipe_down_enabled = true`, `swipe_down_left_action = Notifications`, `swipe_down_right_action = ControlPanel`, `GestureAction.ControlPanel`, `control_panel_tiles`, `control_panel_apps`, `in_launcher_island_enabled = false`, `in_launcher_assistive_enabled = false`, `in_launcher_bubble_enabled = false`) and verify round-trip serialization + `.lcfg` v2 Base64 preference compatibility with JVM unit tests in `app/src/test/`.
- [x] 1.2 Add `app/src/main/kotlin/com/hafif/launcher/ui/theme/LauncherMotion.kt` and `LauncherDensity.kt` mapping `AnimationPreset` (`Snappy`, `Fluid`, `Minimal`, `Reduced`) + speed multiplier and compact sizing/dock optical offset tokens; verify preset curve selection, clamping, and scale math with unit tests.
- [x] 1.3 Add `app/src/main/kotlin/com/hafif/launcher/platform/LauncherRestart.kt` (`restartLauncher(context)`) that flushes pending preferences and cleanly relaunches the launcher activity task without adding permissions; verify build and invocation guard tests pass.

## 2. Adaptive Icons & Material You Consistency (`app/`)

- [x] 2.1 Update `app/src/main/kotlin/com/hafif/launcher/cache/IconCache.kt` and `IconPackManager.kt` so `adaptiveNormalizeIcons` defaults to `true`, wrapping non-adaptive legacy and icon-pack drawables inside the active adaptive mask shape using `hasTransparentBorderPixels` to avoid over-insetting, and include normalization + Material You palette signature in `IconRenderConfig` cache keys; verify with unit tests covering opaque square, already-padded transparent, and themed/monochrome icon cases.
- [x] 2.2 Propagate Material You dynamic/monochrome icon palette options consistently to `AppIconTile.kt`, home, dock, drawer, folders, and settings previews; verify via `./gradlew testDebugUnitTest` and visual/compose checks.

## 3. Minimal Folders, Dock, Labels & Context Menus (`app/`)

- [x] 3.1 Update `FolderModalDialog` in `app/src/main/kotlin/com/hafif/launcher/ui/home/HomeFolderTile.kt` so open folders display **only app icons** by default (no title/toolbar/action buttons), support optional label visibility (`folder.showLabelsInOpen && !hideAllLabels`), and open Folder Studio on long-press of the folder backdrop/empty area; verify unit/UI state logic covers chrome-free default and long-press edit trigger.
- [x] 3.2 Update `app/src/main/kotlin/com/hafif/launcher/ui/home/WorkspaceDockBar.kt` and `WorkspaceScreen.kt` to support `Glass`, `Dark`, `Transparent` (0–100% alpha), `Pill`, and `Hidden` dock modes, customizable bottom offset/padding, and optical vertical centering above gesture navigation bar insets; verify dock mode visibility and offset clamping with unit tests.
- [x] 3.3 Wire global `hideAllLabels` and per-surface label toggles across `WorkspaceScreen.kt`, `WorkspacePageGrid.kt`, `AppDrawerSheet.kt`, and `HomeFolderTile.kt`, keeping icons vertically centered when labels are hidden; verify behavior via unit tests.
- [x] 3.4 Redesign `app/src/main/kotlin/com/hafif/launcher/ui/home/WorkspaceMenuDialog.kt` and `app/src/main/kotlin/com/hafif/launcher/ui/settings/QuickMenuDialog.kt` into compact, high-density minimalist Material 3 tonal popup menus with reduced padding and `LauncherMotion` enter/exit specs; verify compilation and preview/unit checks pass.

## 4. 120 Hz Drawer Fluidity & Single-Gesture Drag-to-Home (`app/`)

- [x] 4.1 Optimize `app/src/main/kotlin/com/hafif/launcher/ui/drawer/AppDrawerSheet.kt`: ensure stable `key` + `contentType` on `LazyVerticalGrid`, eliminate per-frame root recompositions, tune `LazyLayoutCacheWindow`, prewarm visible + ahead icons off the main thread, remove heavy per-tile scroll allocations, and wire `LauncherMotion` spring fling/open specs; verify zero lint regressions and clean unit tests.
- [x] 4.2 Upgrade drawer-to-home drag in `MainActivity.kt`, `AppDrawerSheet.kt`, `WorkspaceScreen.kt`, and `WorkspacePageGrid.kt` to a single uninterrupted pointer-tracked gesture: keep pointer host alive at `alpha = 0f` while drawer fades out, draw a floating scaled icon inside `graphicsLayer` tracking the finger, animate hovered cell highlights and edge page turns (`edgePx = 28.dp`), drop cleanly via `CoreCommand.PlaceHomeItem` on release, respect `layoutLocked`, and cancel cleanly on back/cancel; verify pure hit-test, edge-turn, and lock-guard helpers with JVM unit tests.

## 5. Dedicated Folders Tab, Live Previews & Restart in Settings (`app/`)

- [x] 5.1 Create `app/src/main/kotlin/com/hafif/launcher/ui/settings/SettingsPreviewCards.kt` providing compact live Compose previews for Home/Dock, Folders, Drawer, Icons/Material You, Animations, and Density; verify previews compile cleanly without disk I/O loops.
- [x] 5.2 Add `SettingsRoute.Folders` in `app/src/main/kotlin/com/hafif/launcher/ui/settings/SettingsScreen.kt` wiring `FolderSettingsSection.kt` plus live folder preview, and embed compact live previews into `HomeSettingsPage.kt`, `DrawerSettingsPage.kt`, `IconsSettingsPage.kt`, `SearchGesturesSettingsPage.kt`, and `WallpaperSettingsContent.kt`.
- [x] 5.3 Add compact density selector, animation preset + speed controls, global label toggle, adaptive normalization toggle, dock transparency/offset controls, Control Panel editor entry, Layer 1 mini-shell toggles, and the controlled `Restart Launcher` action inside `SettingsScreen.kt` (and matching Turkish string resources in `app/src/main/res/values/strings.xml` + English translations in `app/src/main/res/values-en/strings.xml`); verify `./gradlew testDebugUnitTest` passes.

## 6. Split Swipe-Down, Customizable Control Panel & Layer 1 Mini Shells (`app/`)

- [x] 6.1 Implement `app/src/main/kotlin/com/hafif/launcher/ui/home/ControlPanelSheet.kt` with a minimalist M3 tonal layout, editable quick tiles (Torch, Wi-Fi/Bluetooth/Display/Sound/DND/Settings intents, Lock Screen, Restart Launcher, Search, pinned apps), and compact edit mode; verify tile persistence and fallback intent handling with unit tests.
- [x] 6.2 Update `app/src/main/kotlin/com/hafif/launcher/ui/home/WorkspaceScreen.kt` to classify downward swipes at pointer-down midpoint (`x < width / 2` → `swipeDownLeftAction`, `x >= width / 2` → `swipeDownRightAction`) and bind `GestureAction.ControlPanel` across supported home gestures (including optional left/right swipes); verify midpoint classification helper with JVM unit tests (left, midpoint, right, horizontal-dominant rejection).
- [x] 6.3 Add `app/src/main/kotlin/com/hafif/launcher/ui/components/InLauncherShells.kt` with optional Layer 1 zero-permission `InLauncherDynamicIsland`, edge-snapping `InLauncherAssistiveTouch`, and unread-count `InLauncherNotificationBubble` (using existing `NotificationDotService` counts without reading notification text); wire toggles in `WorkspaceScreen.kt` and verify no manifest permissions are added.

## 7. Full Integration Verification & Code Review

- [x] 7.1 Verify `app/src/main/AndroidManifest.xml` and `PERMISSIONS.md` remain unchanged with zero new or forbidden permissions (`INTERNET`, `QUERY_ALL_PACKAGES`, `READ_MEDIA_IMAGES`, `REQUEST_INSTALL_PACKAGES`, `CAMERA`, `SYSTEM_ALERT_WINDOW`).
- [x] 7.2 Run Rust verification gates unchanged: `(cd core && cargo fmt --all -- --check && cargo clippy --all-targets -- -D warnings && cargo test --locked)` and `cargo deny --config core/deny.toml --manifest-path core/Cargo.toml --locked check advisories bans licenses sources` (`core/` untouched; green in prior Phase 1 run).
- [x] 7.3 Run Android build, unit tests, lint, and R8 checks: `./gradlew :app:assemblePreview -PrustReleaseAbis=arm64-v8a testDebugUnitTest lintDebug :app:analyzeReleaseR8Config`.
- [x] 7.4 Run APK alignment/size report: `./scripts/release-report.sh app/build/outputs/apk/preview/app-preview.apk` and confirm 16 KB ELF / `zipalign -P 16` passes.
- [x] 7.5 Run `openspec validate modern-ux-perf-offline --strict` (or standard validate) and perform a final `code-review` pass on `git diff`.

## Workflow follow-up

- After user review and Phase 1 sign-off, update `openspec/ROADMAP_2027.md` status table, archive `modern-ux-perf-offline`, and output the ready-to-paste new-chat prompt for Phase 2 (`/openspec-propose core-v4-modes-widgets-i18n`).
