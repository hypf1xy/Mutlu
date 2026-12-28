# Design

## Context

Mutlu Launcher currently runs `SCHEMA_VERSION = 3` in Rust (`core/src/schema_v3.rs`, `core/src/model.rs`) with `CoreCommand` discriminants `0..35`, `HomeItemKind` ordinals `0..4`, and `SettingsRouteId` ordinals `0..7`. Phase 1 visual preferences live exclusively in `UiPreferences.kt`. Android string resources currently place Turkish in `res/values/strings.xml` and English in `res/values-en/strings.xml` (352 lines each, exact key parity verified). The app has **no** `androidx.appcompat` dependency and targets API 29–37 (`targetSdk = 37`).

See [proposal.md](proposal.md) for motivation, scope boundaries, and contract impact.

## Goals / Non-Goals

**Goals:**
- Upgrade Rust core wire contract to `SCHEMA_VERSION = 4` without touching `schema_v1.rs`, `schema_v2.rs`, `schema_v3.rs`, existing golden fixtures, `HLCB` v2 `22 B` header, `CRC-32`, or the `8 MiB` cap.
- Keep `CoreCommand` `0..35`, `HomeItemKind` `0..4`, and `SettingsRouteId` `0..7` strictly frozen; add Phase 2 extensions additively.
- Apply 2027 defaults to **new installs only** while keeping `v1/v2/v3` migrations lossless and preserving prior user settings.
- Achieve zero new dependencies and zero new Android permissions across API 29–37.

**Non-Goals:**
- Changing JNI signatures in `RustCore.kt` (`nativeDispatch` already carries every `CoreCommand`).
- Changing `offline`/`extended` product flavor structure (Phase 3) or introducing `SYSTEM_ALERT_WINDOW` / network code (Phase 3–4).
- Adding `androidx.appcompat` for per-app locales.

## Decisions

### 1. Frozen `schema_v4.rs` and `v1 -> v2 -> v3 -> v4 -> live` pipeline
- **Decision**: Create self-contained `core/src/schema_v4.rs` with zero imports from `model.rs` (same pattern as `schema_v1..v3.rs`). Bump `SCHEMA_VERSION` to `4` in `model.rs`. Extend `decode_and_migrate_state` with `migrate_v3_to_v4` and `v4_to_live`.
- **Rationale**: Preserves deterministic decoding of legacy `.hlcf` and `.lcfg` files even as live models evolve.
- **Alternative considered**: Adding `#[serde(default)]` directly to v3 structs — rejected because `postcard` is a non-self-describing binary format; adding fields breaks decoding of existing bytes.

### 2. Exact Wire Ordinals (Strictly Additive)
- **`CoreCommand` (`0..35` frozen)**:
  - `36`: `SetWorkspaceMode { mode: WorkspaceMode }` → returns `u16` (count of auto-placed apps).
  - `37`: `SetAtAGlanceConfig { enabled: bool, slots: Vec<AtAGlanceSlot> }` → returns `()`.
  - `38`: `PlaceBuiltinWidget { widget: BuiltinWidgetItem, preferred: GridPos }` → returns `(u64, GridPos)` (matches `PlaceHomeItem`).
  - `39`: `UpdateBuiltinWidget { home_item_id: u64, kind: BuiltinWidgetKind, style: BuiltinWidgetStyle, label: String, target_epoch_ms: Option<i64> }` → returns `()`.
  - `40`: `ReorderPages { order: Vec<u16> }` → returns `()`.
  - `41`: `DeletePageWithRelocate { page: u16, target_page: Option<u16> }` → returns `u16` (new `page_count`).
  - `42`: `SetAppLocale { locale_tag: String }` → returns `()`.
- **`HomeItemKind` (`0..4` frozen)**: `5`: `BuiltinWidget(BuiltinWidgetItem)`.
- **`SettingsRouteId` (`0..7` frozen)**: `8`: `ThemeStudio`.
- **New `schema_v4` enums (0-indexed ordinals frozen in v4)**:
  - `WorkspaceMode`: `Drawer = 0`, `HomeOnly = 1`.
  - `AtAGlanceSlot`: `Date = 0`, `Battery = 1`, `NextAlarm = 2`, `Flashlight = 3`, `DigitalClock = 4`, `DayProgress = 5`, `SearchShortcut = 6`.
  - `BuiltinWidgetKind`: `Clock = 0`, `Calendar = 1`, `Battery = 2`, `Countdown = 3`, `QuickNote = 4`, `FlashlightTile = 5`.
  - `BuiltinWidgetStyle`: `Minimal = 0`, `Tonal = 1`, `Glass = 2`.
  - `AccentPalette`: `Blue = 0`, `Teal = 1`, `Emerald = 2`, `Amber = 3`, `Rose = 4`, `Violet = 5`, `Slate = 6`.
  - `ThemedIconColor`: `Auto = 0`, `Blue = 1`, `Emerald = 2`, `Amber = 3`, `Rose = 4`, `Violet = 5`, `Mono = 6`.
  - `UiDensityScale`: `Compact = 0`, `Balanced = 1`, `Default = 2`.
  - `DockStyle`: `Glass = 0`, `Dark = 1`, `Transparent = 2`, `Pill = 3`, `Hidden = 4`.
  - `AnimationPreset`: `Snappy = 0`, `Fluid = 1`, `Minimal = 2`, `Reduced = 3`.
- **New `LauncherSettingsV4` fields (appended after existing v3 fields)**:
  - `workspace_mode: WorkspaceMode`
  - `accent_palette: AccentPalette`
  - `themed_icon_color: ThemedIconColor`
  - `themed_over_pack: bool`
  - `ui_density_scale: UiDensityScale`
  - `dock_style: DockStyle`
  - `dock_alpha_percent: u8` (`0..=100`)
  - `dock_bottom_offset_dp: u8` (`0..=32`)
  - `animation_preset: AnimationPreset`
  - `animation_speed_percent: u8` (`50..=150`)
  - `adaptive_normalize_icons: bool`
  - `hide_all_labels: bool`
  - `show_folder_chrome_in_open: bool`
  - `split_swipe_down_enabled: bool`
  - `at_a_glance_enabled: bool`
  - `at_a_glance_slots: Vec<AtAGlanceSlot>` (deduped, max 5)
  - `app_locale: String` (`""`, `"en"`, or `"tr"`)
  - `wallpaper_dim_percent: u8` (`0..=60`)
- **`BuiltinWidgetItem`**: `{ id: u64, kind: BuiltinWidgetKind, style: BuiltinWidgetStyle, label: String, target_epoch_ms: Option<i64> }`.
  - For `QuickNote`, `label` carries the note text (validated `<= 512` chars; other kinds enforce `<= 80` chars) — wait: to keep semantics unambiguous and self-documenting, store `label: String` (`<= 80` chars) and `note: String` (`<= 512` chars) explicitly? Let's keep `note: String`? Actually having separate `label` (`<= 80`) and `note` (`<= 512`) costs 1 byte (`0x00`) on wire for non-note widgets and avoids overloading `label`. Let's use `{ id: u64, kind: BuiltinWidgetKind, style: BuiltinWidgetStyle, label: String, note: String, target_epoch_ms: Option<i64> }` and include `note` in `UpdateBuiltinWidget` as well!

### 3. 2027 Core Defaults vs. Legacy Migration
- **Decision**:
  - `LauncherSettings::default()` (used for fresh installs and `CreatedDefault`):
    - `workspace_mode = Drawer`
    - `icon_scale_percent = 88`
    - `ui_density_scale = Compact`
    - `use_dynamic_color = true`
    - `adaptive_normalize_icons = true`
    - `themed_icons = true`
    - `show_folder_chrome_in_open = false`
    - `dock_style = Glass`, `dock_alpha_percent = 55`, `dock_bottom_offset_dp = 6`
    - `split_swipe_down_enabled = true`
    - `animation_preset = Fluid`, `animation_speed_percent = 100`
    - `at_a_glance_enabled = true`, `at_a_glance_slots = [Date, Battery, NextAlarm, Flashlight]`
    - `app_locale = ""`, `wallpaper_dim_percent = 0`
  - `migrate_v3_to_v4(old)`: copies **every** v3 field verbatim (e.g., if `old.settings.icon_scale_percent == 100` or `themed_icons == false`, they remain `100` / `false`), and initializes only the newly added v4 fields with neutral defaults (`workspace_mode = Drawer`, `at_a_glance_slots = [Date, Battery, NextAlarm, Flashlight]`, `app_locale = ""`, etc.).
- **Upgrade seeding on Android**: On the first launch under `schema_version = 4` (guarded by `UiPreferences.coreV4PrefsSeeded: Boolean`), read any existing Phase 1 `UiPreferences` Theme Studio values and dispatch a single `ReplaceSettings` + `SetAtAGlanceConfig` so Phase 1 users do not lose their customized dock/density/animation/palette settings. Afterward, `core/` is the single source of truth; `UiPreferences` keeps only non-core/UI-only keys (`controlPanelTiles`, `controlPanelApps`, `inLauncher*`, `drawerTags`, etc.) and mirrors `app_locale` only as a tiny synchronous read cache for `MainActivity.attachBaseContext` on API 29–32 before the Rust state finishes loading asynchronously.

### 4. `HomeOnly` Reconciliation & Page Management Atomicity
- **Decision**:
  - Add a shared `reconcile_home_only_apps(state: &mut LauncherState) -> Result<u16, CoreError>` helper in `layout.rs`: collects all `AppKey`s currently present in `home_items` (both direct `App` and inside `Folder`) and `dock_items` (both `App` and `Folder`). Iterates visible (`!is_archived` or keep archived? include `!is_hidden`, preserving existing catalog visibility) catalog apps in stable label order and places missing ones in the first free `1x1` cell starting from `default_page`, adding pages up to `MAX_PAGES = 12`. If `MAX_PAGES` is reached and space runs out, returns cleanly with the count placed (or atomic rollback? For `SetWorkspaceMode`, placing as many as fit and reporting the exact placed count avoids blocking users with >600 apps, while ensuring zero existing items are lost).
  - `SyncCatalog` triggers `reconcile_home_only_apps` only when `state.settings.workspace_mode == WorkspaceMode::HomeOnly`.
  - `DeletePageWithRelocate { page, target_page }`: clones `state.home_items` into a working buffer (or validates all placements before committing) so if the target page lacks space for every item being moved, the command returns `CoreError::LayoutInvalid` with **zero** partial mutation.
  - `ReorderPages { order }`: validates `order.len() == page_count` and exact permutation of `0..page_count` before remapping every item's `pos.page` and `default_page`.

### 5. Built-in Offline Widgets Rendering & Interaction
- **Decision**: Keep built-in widgets pure Jetpack Compose composables in `ui/home/BuiltinWidgets.kt`, driven by `HomeItemKind.BuiltinWidget` state and existing local Android broadcasts/flows (`Intent.ACTION_BATTERY_CHANGED`, `Intent.ACTION_TIME_TICK`, `TorchController`).
- **Rationale**: Zero `AppWidgetHost` overhead, zero IPC to external processes, zero extra permissions, instant 120 Hz rendering, and 100% `.lcfg` v2 portability.
- **Note**: Clicking a built-in widget performs a natural offline action (`Clock` → alarms, `Calendar` → calendar app, `Battery` → battery settings, `FlashlightTile` → toggle torch, `QuickNote`/`Countdown` → edit dialog).

### 6. Zero-Dependency Per-App Locale (API 29–37)
- **Decision**:
  - Swap `app/src/main/res/values/strings.xml` (TR) → `values-tr/strings.xml` and `values-en/strings.xml` (EN) → `values/strings.xml` (exact 352-line key parity confirmed).
  - Add `app/src/main/res/xml/locales_config.xml` listing `en` and `tr`, referenced via `android:localeConfig="@xml/locales_config"` in `AndroidManifest.xml`.
  - Create `platform/LocaleHelper.kt`:
    - API 33+: calls `context.getSystemService(LocaleManager::class.java).applicationLocales = if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)`.
    - API 29–32: caches `tag` in `UiPreferences` (purely for synchronous `attachBaseContext` startup before Rust loads) and wraps the base context via `createConfigurationContext`, calling `activity.recreate()` on change.
  - `AtAGlanceBar` and `BuiltinWidgets` format percentages via `NumberFormat.getPercentInstance(activeLocale)` (or string resources) instead of hardcoded `"%$pct"`.

### 7. Backup & Protocol Documentation Alignment
- `PROTOCOL.md` and `BACKUP_FORMAT.md` will be updated in lockstep during implementation. `backup.rs` wire format (`HLCB` v2 `22 B`, `CRC-32`, `MAX_BACKUP_BYTES = 8 MiB`, `MAX_PREFS_BYTES = 256 KiB`) does **not** change; only `SCHEMA_VERSION` written in the header advances to `4`, and `import_backup_full` continues accepting schema versions `1..=4`.
- `core/src/storage.rs` enforces the same `HLCF` `12 B` header and `8 MiB` cap, writing `SCHEMA_VERSION = 4` and refusing to overwrite files reporting `> 4`.

## Risks / Trade-offs

- **[Risk] Binary wire mismatch between Rust `schema_v4.rs` and Kotlin `PostcardCodec.kt`** → Mitigation: Add matching golden-byte round-trip tests in both `cargo test` (`*_v4_*.bin`) and `PostcardCodecTest.kt` before UI integration.
- **[Risk] Existing Phase 1 users losing `UiPreferences` customizations on upgrade to v4** → Mitigation: One-time `coreV4PrefsSeeded` migration seeds core v4 fields from `UiPreferences` on first launch after upgrade.
- **[Risk] Switching to `HomeOnly` on devices with hundreds of apps filling `MAX_PAGES`** → Mitigation: `reconcile_home_only_apps` skips duplicates, fills from `default_page`, never mutates existing items, returns exact placed count, and Search remains available for any overflow apps.
- **[Risk] `values-en/` removal during resource swap** → Mitigation: Explicitly documented as part of the approved implementation step; verify zero `MissingTranslation` lint errors after swapping.
- **[Risk] `themed_icons = true` default on fresh installs** → Mitigation: Some legacy apps lack monochrome layers, but Phase 1 adaptive fallback theming already handles them gracefully and Theme Studio exposes an immediate one-tap toggle.

## Migration Plan

1. Implement Rust `schema_v4.rs`, migrations, `CoreCommand` `36..42`, `layout.rs` helpers, `settings_search.rs` entries, and generate/lock `*_v4_*.bin` golden fixtures. Verify all `v1/v2/v3/v4` tests + `cargo clippy/fmt/deny`.
2. Update `PostcardCodec.kt` and JVM unit tests (`CoreTxCoordinator`, `PostcardCodecTest`). Verify `testDebugUnitTest`.
3. Swap resource directories (`values/` ↔ `values-tr/`, `values-en/` → `values/`), add `locales_config.xml`, `LocaleHelper.kt`, and `MainActivity.attachBaseContext`.
4. Implement one-time `UiPreferences` → core v4 upgrade seed and new UI surfaces (`PageManagerSheet`, `BuiltinWidgets`, `BuiltinWidgetEditDialog`, `ThemeStudioPage`, `AtAGlanceSettingsSection`).
5. Run full Rust, `cargo-deny`, Gradle (`assemblePreview`, `testDebugUnitTest`, `lintDebug`, `analyzeReleaseR8Config`), and `scripts/release-report.sh` checks. Update `PROTOCOL.md`, `BACKUP_FORMAT.md`, and `BASELINE.md`.
- **Rollback**: Pre-v4 `.hlcf` and `.lcfg` fixtures remain untouched in git and core keeps `.bak` atomic backup copies on every save. Note that once a user's live state is saved as `SCHEMA_VERSION = 4`, an older v3 binary would safely detect `NewerSchema(4)` and refuse to overwrite it.
