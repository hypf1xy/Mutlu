# core-schema-v4 Specification

## Purpose
Define the frozen `schema_v4` wire schema, lossless `v1 -> v2 -> v3 -> v4 -> live` migration pipeline, additive `CoreCommand`/`HomeItemKind`/`SettingsRouteId` ordinals, `.lcfg` v2 compatibility, and 2027 core defaults for new installations.

## Requirements

### Requirement: Frozen schema v4 DTO and migration pipeline
The core SHALL define a self-contained `schema_v4` wire schema and decode state payloads for schema versions `0/1`, `2`, `3`, and `4` via `v1 -> v2 -> v3 -> v4 -> live`, while keeping `schema_v1`, `schema_v2`, and `schema_v3` untouched and rejecting trailing bytes or higher schema versions.

#### Scenario: Migrating v1, v2, and v3 golden fixtures to v4
- **WHEN** the core decodes the existing `state_v{1,2,3}_sample.bin`, `hlcf_v{1,2,3}_frame.bin`, and `lcfg_v{1,2,3}_backup.bin` fixtures
- **THEN** all decode cleanly with `schema_version = 4`, retain prior fields verbatim, and populate only new v4 fields with backward-compatible defaults.

#### Scenario: Rejecting trailing bytes and newer schemas
- **WHEN** a v4 state payload contains trailing bytes or reports a schema version greater than `4`
- **THEN** decoding fails with a typed error (`CorruptState` or `NewerSchema`) and `SaveState` refuses to overwrite the newer file on disk.

### Requirement: Frozen CoreCommand ordinals with 36+ extensions
The core SHALL keep `CoreCommand` discriminants `0..35`, `HomeItemKind` ordinals `0..4`, and `SettingsRouteId` ordinals `0..7` unchanged, appending new Phase 2 commands strictly at `36..42`, `HomeItemKind::BuiltinWidget` at `5`, and `SettingsRouteId::ThemeStudio` at `8`.

#### Scenario: Dispatching legacy and new commands over IPC
- **WHEN** a client encodes any legacy command (`0..35`) or new command (`36..42`) with `postcard` and dispatches it
- **THEN** legacy commands behave identically and new commands execute deterministically within the `8 MiB` IPC payload cap.

### Requirement: Preserved lcfg v2 CRC-32 and 8 MiB streaming cap
Backup export and import SHALL continue using the `HLCB` v2 `22 B` header, IEEE `CRC-32` corruption check, Base64 `UiPreferences` section, and `8 MiB` streaming payload limit while accepting schema versions `1..4`.

#### Scenario: Round-tripping a v4 full backup and rejecting corruption
- **WHEN** a v4 state and UI preferences blob are exported as `.lcfg` v2 and re-imported
- **THEN** both restore identically, while a flipped bit, truncated payload, oversized stream (>8 MiB), or higher `min_launcher_ver` is rejected.

### Requirement: 2027 defaults applied only to new installations
New default states SHALL initialize `workspace_mode = Drawer`, `icon_scale_percent = 88`, `ui_density_scale = Compact`, `use_dynamic_color = true`, `adaptive_normalize_icons = true`, `themed_icons = true`, `show_folder_chrome_in_open = false`, `dock_style = Glass`, `dock_alpha_percent = 55`, `dock_bottom_offset_dp = 6`, `split_swipe_down_enabled = true`, and `animation_preset = Fluid`.

#### Scenario: Fresh install uses 2027 defaults while v3 migration preserves prior settings
- **WHEN** a fresh state is created with no persisted file
- **THEN** all 2027 core defaults above are active immediately.
- **WHEN** a v3 state with `icon_scale_percent = 100` and `themed_icons = false` migrates to v4
- **THEN** `icon_scale_percent` remains `100` and `themed_icons` remains `false`.
