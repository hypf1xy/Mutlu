# Proposal

## Why

Phase 1 delivered modern visual polish, animations, adaptive icon normalization, minimal folders, split Control Panel, and in-launcher mini shells solely via `UiPreferences.kt` while keeping Rust `core/` frozen at `SCHEMA_VERSION = 3`. Phase 2 (`core-v4-modes-widgets-i18n`) upgrades the Rust core to `SCHEMA_VERSION = 4` so 2027 defaults, workspace modes, page management, At-a-Glance slots, built-in offline widgets, Theme Studio preferences, and per-app locale persist atomically inside `LauncherState` and travel cleanly in `.lcfg` v2 backups—with zero new permissions and zero new dependencies.

## What Changes

- **Rust `core/` schema v4 & migration pipeline (`schema_v4.rs`)**:
  - Keep `schema_v1.rs`, `schema_v2.rs`, and `schema_v3.rs` frozen and untouched; add self-contained `core/src/schema_v4.rs` and bump `SCHEMA_VERSION` from `3` to `4`.
  - Extend migration chain to `v1 -> v2 -> v3 -> v4 -> live`, preserving all existing `v1`/`v2`/`v3` golden-byte fixtures and adding `v4` fixtures (`state_v4_sample.bin`, `hlcf_v4_frame.bin`, `lcfg_v4_backup.bin`).
  - Keep `.lcfg` v2 `22 B` header, IEEE `CRC-32`, and `8 MiB` streaming cap (`MAX_BACKUP_BYTES`, `MAX_STATE_BYTES`, `MAX_IPC_PAYLOAD_BYTES`) unchanged.
  - Freeze `CoreCommand` discriminants `0..35` strictly; append new Phase 2 commands starting at `36` (`SetWorkspaceMode = 36`, `SetAtAGlanceConfig = 37`, `PlaceBuiltinWidget = 38`, `UpdateBuiltinWidget = 39`, `ReorderPages = 40`, `DeletePageWithRelocate = 41`, `SetAppLocale = 42`).
  - Append `HomeItemKind::BuiltinWidget = 5` (keeping ordinals `0..4` untouched) and `SettingsRouteId::ThemeStudio = 8` (keeping ordinals `0..7` untouched).
  - Lock **2027 core defaults** for **new installations only** (`LauncherSettings::default()`): `workspace_mode = Drawer`, `icon_scale_percent = 88`, `ui_density_scale = Compact`, `use_dynamic_color = true`, `adaptive_normalize_icons = true`, `themed_icons = true`, `show_folder_chrome_in_open = false`, `dock_style = Glass` (`dock_alpha_percent = 55`, `dock_bottom_offset_dp = 6`), `split_swipe_down_enabled = true`, `animation_preset = Fluid` (`animation_speed_percent = 100`). Migrations from `v1`/`v2`/`v3` preserve prior user values and only fill newly added v4 fields with backward-compatible defaults.
- **Page add / delete / reorder management**:
  - Retain frozen `AddEmptyPage (24)`, `DeleteEmptyPage (25)`, and `SetDefaultPage (23)` commands; add `ReorderPages (40)` and `DeletePageWithRelocate (41)` so non-empty pages can be deleted atomically after moving items to a target page (or rejected without partial mutation).
  - Add an in-workspace Page Manager sheet reachable from the workspace menu alongside the existing Settings controls.
- **Dual workspace modes (`Drawer` / `HomeOnly`)**:
  - Add `WorkspaceMode { Drawer = 0, HomeOnly = 1 }` in core.
  - Switching `Drawer -> HomeOnly` atomically places visible catalog apps that are missing from home/folders/dock onto available home pages (adding pages up to `MAX_PAGES = 12`).
  - Switching `HomeOnly -> Drawer` is non-destructive and restores the app drawer swipe gesture.
  - In `HomeOnly`, catalog sync auto-places newly installed non-hidden apps onto home pages; Search remains available.
- **Configurable At-a-Glance slots**:
  - Replace hardcoded pills with ordered, zero-permission core-persisted `AtAGlanceSlot` items (`Date`, `Battery`, `NextAlarm`, `Flashlight`, `DigitalClock`, `DayProgress`, `SearchShortcut`), capped at 5 deduplicated slots with toggle/reorder UI and live preview.
- **Built-in offline widgets (zero extra permissions)**:
  - Add `BuiltinWidgetItem` (`Clock`, `Calendar`, `Battery`, `Countdown`, `QuickNote`, `FlashlightTile`) with styles (`Minimal`, `Tonal`, `Glass`), stored directly in `LauncherState` without `AppWidgetHost` binding or extra permissions.
  - Expose a "Built-in" section inside `WidgetPickerDialog` and an inline edit dialog for `Countdown` (label + target timestamp) and `QuickNote` (capped at 512 UTF-8 chars).
- **Theme Studio (persistent core settings)**:
  - Add dedicated top-level `ThemeStudio` Settings route unifying theme mode, Material You / accent palette, themed icon color, themed-over-pack, density scale, icon scale, adaptive normalization, dock style/alpha/offset, animation preset/speed, minimal folder chrome default, hide-all-labels, split swipe-down, and wallpaper dim — all backed by `LauncherSettings` in Rust core and portable via `.lcfg` v2.
- **English default + Turkish localization & per-app locale selector**:
  - Move Turkish strings from `app/src/main/res/values/strings.xml` to `app/src/main/res/values-tr/strings.xml` and English strings from `app/src/main/res/values-en/strings.xml` to `app/src/main/res/values/strings.xml` (removing the redundant `values-en/` folder upon user-approved implementation).
  - Add `app/src/main/res/xml/locales_config.xml` (`en`, `tr`) and wire `android:localeConfig="@xml/locales_config"` on `<application>` in `AndroidManifest.xml`.
  - Implement a zero-dependency per-app locale selector (`System`, `English`, `Türkçe`) backed by `LauncherSettings.app_locale`: API 33+ uses framework `LocaleManager`; API 29–32 uses `createConfigurationContext` in `MainActivity.attachBaseContext`.
  - Replace hardcoded Turkish percentage formatting (`"%$pct"`) in `AtAGlanceBar` with locale-aware formatting.

### Contract Impact
- **`PROTOCOL.md`**: Updated during apply to document `SCHEMA_VERSION = 4` (`v1 -> v2 -> v3 -> v4 -> live`), `CoreCommand` `36..42` (`0..35` frozen), `HomeItemKind::BuiltinWidget = 5`, and `SettingsRouteId::ThemeStudio = 8`.
- **`BACKUP_FORMAT.md`**: Updated during apply to reflect that `HLCB v1/v2` now supports schema `v1/v2/v3/v4`; `22 B` header, IEEE `CRC-32`, Base64 `UiPreferences`, and `8 MiB` cap remain **unchanged**.
- **`PERMISSIONS.md`**: **Unchanged.** Zero new permissions are added; `INTERNET`, `SYSTEM_ALERT_WINDOW`, `QUERY_ALL_PACKAGES`, `READ_MEDIA_IMAGES`, `REQUEST_INSTALL_PACKAGES`, and `CAMERA` remain strictly forbidden.
- **`BASELINE.md`**: Re-measured during apply verification (APK size, `liblauncher_core.so`, Rust/Kotlin test counts, lint, 16 KB alignment). No regression targets loosened.

### Out of Scope
- `offline` / `extended` Gradle product flavors (Phase 3).
- GitHub update checker, Weather / network widgets, Media player integration, and local `127.0.0.1` Streamable HTTP MCP server (Phase 3).
- System-wide overlays (`SYSTEM_ALERT_WINDOW`) for Chat Bubbles, Dynamic Island, or Assistive Touch (Phase 4).
- Adding new Gradle or Cargo dependencies (e.g., `androidx.appcompat` is explicitly NOT added).
- Root/Magisk QuickSwitch Recents integration.
- File deletions outside approved implementation (specifically replacing `values-en/` after moving to `values/`), `git commit`, `git push`, and OpenSpec archiving (all require explicit user approval).

## Capabilities

### New Capabilities
- `core-schema-v4`: Frozen `schema_v4.rs` wire contract, `v1 -> v2 -> v3 -> v4 -> live` migration pipeline, golden-byte fixture preservation, `CoreCommand` `36..42` extensions, `.lcfg` v2 compatibility, and 2027 core defaults for new installations.
- `workspace-modes-and-pages`: Dual workspace modes (`Drawer` and `HomeOnly`) with atomic catalog reconciliation, plus page add, reorder, default selection, and empty/relocated deletion across Settings and an in-workspace Page Manager.
- `at-a-glance-slots`: Core-persisted, ordered, customizable zero-permission At-a-Glance slots (`Date`, `Battery`, `NextAlarm`, `Flashlight`, `DigitalClock`, `DayProgress`, `SearchShortcut`).
- `builtin-offline-widgets`: Zero-permission built-in offline home widgets (`Clock`, `Calendar`, `Battery`, `Countdown`, `QuickNote`, `FlashlightTile`) with `Minimal`/`Tonal`/`Glass` styles, persisted in `LauncherState` and editable in place.
- `theme-studio`: Persistent core-backed Theme Studio unifying visual, icon, dock, folder-chrome, gesture, and motion settings with live preview and `.lcfg` v2 backup portability.
- `localization-i18n`: English default resource fallback (`values/`), Turkish translation (`values-tr/`), Android 13+ `locales_config.xml`, zero-dependency per-app locale selector (`System` / `en` / `tr`) on API 29–37, and locale-aware date/percentage formatting.

### Modified Capabilities
- None. All existing Phase 1 capability specs (`adaptive-material-icons`, `compact-visual-system`, `drawer-fluidity-animations`, `in-launcher-mini-shells`, `minimal-folder-studio`, `settings-live-previews`, `split-control-panel`) remain valid without requirement changes; Phase 2 persists and defaults their configuration inside Rust `core/`.

## Impact

- **Rust core (`core/`)**: New `src/schema_v4.rs`; updates to `src/lib.rs`, `src/model.rs`, `src/engine.rs`, `src/layout.rs`, `src/catalog.rs`, `src/backup.rs` (doc/version alignment only; wire header/CRC/cap unchanged), `src/settings_search.rs`; new `tests/fixtures/*_v4_*.bin`.
- **Android bridge (`app/.../bridge/`)**: Updates to `PostcardCodec.kt` (matching `v4` DTOs, `CoreCommand` `36..42`, `HomeItemKind::BuiltinWidget`, `SettingsRouteId::ThemeStudio`) and unit tests. `RustCore.kt` JNI signatures stay **unchanged** (`nativeDispatch` carries all commands).
- **Android platform & resources (`app/src/main/`)**: Swap `values/` (TR) → `values-tr/` and `values-en/` (EN) → `values/`; add `res/xml/locales_config.xml`; add `android:localeConfig` in `AndroidManifest.xml`; add `platform/LocaleHelper.kt`; update `MainActivity.kt` (`attachBaseContext` for API 29–32), `UiPreferences.kt` (one-time migration seed to core v4; keep transient/UI-only keys).
- **Android UI (`app/.../ui/`)**: New `ui/home/PageManagerSheet.kt`, `ui/home/BuiltinWidgets.kt`, `ui/home/BuiltinWidgetEditDialog.kt`, `ui/settings/ThemeStudioPage.kt`, `ui/settings/AtAGlanceSettingsSection.kt`; updates to `LauncherStateHolder.kt`, `WorkspaceScreen.kt`, `WorkspaceMenuDialog.kt`, `WidgetPickerDialog.kt`, `AtAGlanceBar.kt`, `SettingsScreen.kt`, `HomeSettingsPage.kt`, `DrawerSettingsPage.kt`, `IconsSettingsPage.kt`, `SearchGesturesSettingsPage.kt`, `LauncherDensity.kt`, `LauncherTheme.kt`.
- **Dependencies & Permissions**: **Zero** new Cargo or Gradle dependencies; **zero** new Android permissions.
- **Note on file moves**: Moving `values-en/strings.xml` to `values/strings.xml` and `values/strings.xml` to `values-tr/strings.xml` removes the obsolete `values-en/` directory; this will only be executed after explicit user approval during the apply step.
