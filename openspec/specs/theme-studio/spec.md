# theme-studio Specification

## Purpose
Unify visual, icon, dock, folder-chrome, gesture, and motion configuration under a core-persisted Theme Studio route with live preview, `.lcfg` v2 backup portability, and one-time upgrade seeding from legacy `UiPreferences`.

## Requirements

### Requirement: Core-persisted Theme Studio settings
The launcher SHALL persist `accent_palette`, `themed_icon_color`, `themed_over_pack`, `ui_density_scale`, `dock_style`, `dock_alpha_percent`, `dock_bottom_offset_dp`, `animation_preset`, `animation_speed_percent`, `adaptive_normalize_icons`, `hide_all_labels`, `show_folder_chrome_in_open`, `split_swipe_down_enabled`, and `wallpaper_dim_percent` inside Rust core `LauncherSettings` with strict range clamping.

#### Scenario: Theme Studio changes persist across reinstall backup restore
- **WHEN** the user adjusts palette, density, dock style/opacity, animation preset, or folder chrome in Theme Studio and exports/imports a `.lcfg` v2 backup
- **THEN** all Theme Studio values restore identically from the core state even when `UiPreferences` is empty.

### Requirement: Dedicated Theme Studio route with live preview
Settings SHALL expose a top-level `Theme Studio` route (`SettingsRouteId::ThemeStudio = 8`) displaying a compact live workspace preview (wallpaper tint, icons, minimal folder, floating dock, and sample At-a-Glance pill) that updates in real time as options change.

#### Scenario: Adjusting Theme Studio updates preview and home surface
- **WHEN** the user modifies theme mode, Material You dynamic color, accent palette, themed icon color, dock opacity, or density inside Theme Studio
- **THEN** the live preview updates immediately and returning home reflects the persisted core settings without restart.

### Requirement: One-time upgrade seeding from legacy UiPreferences
On first launch after upgrading from schema v3 to schema v4, the app SHALL seed newly introduced core Theme Studio fields from any existing user-customized `UiPreferences` values once, without overwriting them on subsequent launches.

#### Scenario: Upgrading from Phase 1 preserves user customizations
- **WHEN** a user with `UiPreferences` set to `DockStyle.Pill` and `AnimationPreset.Snappy` upgrades to schema v4
- **THEN** the first upgrade run seeds core state with `Pill` and `Snappy`, marks seeding complete, and subsequent reads use core state as the single source of truth.
