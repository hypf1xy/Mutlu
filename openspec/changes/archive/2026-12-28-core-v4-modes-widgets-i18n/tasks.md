# Tasks

## 1. Rust Core Schema v4 & Migrations (`core/`)

- [x] 1.1 Create self-contained `core/src/schema_v4.rs` and expose `pub mod schema_v4;` in `core/src/lib.rs`, leaving `schema_v1.rs`, `schema_v2.rs`, and `schema_v3.rs` untouched; verify with `(cd core && cargo check --all-targets)`.
- [x] 1.2 Update `core/src/model.rs` to bump `SCHEMA_VERSION = 4`, add live v4 enums/structs (`WorkspaceMode`, `AtAGlanceSlot`, `BuiltinWidgetKind`, `BuiltinWidgetStyle`, `BuiltinWidgetItem`, `AccentPalette`, `ThemedIconColor`, `UiDensityScale`, `DockStyle`, `AnimationPreset`), append `HomeItemKind::BuiltinWidget = 5`, `SettingsRouteId::ThemeStudio = 8`, and `CoreCommand` `36..42` (freezing `0..35`), set 2027 defaults on `LauncherSettings::default()`, and implement `migrate_v3_to_v4` + `v4_to_live` in `decode_and_migrate_state`; verify existing `v1`/`v2`/`v3` golden fixtures migrate cleanly and `v3` values are preserved via `(cd core && cargo test --locked model::tests)`.
- [x] 1.3 Generate and commit `core/tests/fixtures/{state_v4_sample.bin,hlcf_v4_frame.bin,lcfg_v4_backup.bin}` (via an ignored fixture writer matching v3's pattern) and assert round-trip + trailing-byte + `NewerSchema` rejection in `model::tests`; verify with `(cd core && cargo test --locked)`.
- [x] 1.4 Verify `core/src/backup.rs` and `core/src/storage.rs` preserve `HLCB` v2 `22 B` header, IEEE `CRC-32`, `MAX_BACKUP_BYTES = 8 MiB`, `MAX_PREFS_BYTES = 256 KiB`, and accept schemas `1..=4`; add a v4 `.lcfg` v2 export/import/tamper test and verify with `(cd core && cargo test --locked backup::tests storage::tests)`.

## 2. Rust Core Commands, Layout & Settings Search (`core/`)

- [x] 2.1 Implement `reconcile_home_only_apps`, `set_workspace_mode`, `set_at_a_glance_config`, `place_builtin_widget`, `update_builtin_widget` (label `<= 80` chars, note `<= 512` chars), `reorder_pages`, `delete_page_with_relocate` (atomic, zero partial mutation on insufficient space), and `set_app_locale` (`""`/`"en"`/`"tr"`) in `core/src/layout.rs`, wire `SyncCatalog` auto-placement when in `HomeOnly`, and dispatch `CoreCommand` `36..42` in `core/src/engine.rs`; verify with focused unit tests covering valid, edge, and error cases via `(cd core && cargo test --locked layout::tests engine::tests)`.
- [x] 2.2 Add `ThemeStudio`, `WorkspaceMode`, `AtAGlance`, `BuiltinWidgets`, and `Language` entries to `core/src/settings_search.rs`; verify with `(cd core && cargo test --locked settings_search::tests)`.
- [x] 2.3 Run full Rust core verification gates: `(cd core && cargo fmt --all -- --check && cargo clippy --all-targets -- -D warnings && cargo test --locked)` and `cargo deny --config core/deny.toml --manifest-path core/Cargo.toml --locked check advisories bans licenses sources`.

## 3. Android Bridge & One-Time Upgrade Seed (`app/.../bridge/`, `platform/`)

- [x] 3.1 Update `app/src/main/kotlin/com/hafif/launcher/bridge/PostcardCodec.kt` for `schema_v4` `LauncherSettings`, `HomeItemKind.BuiltinWidget (5)`, `SettingsRouteId.ThemeStudio (8)`, and `CoreCommand` `36..42` (keeping `0..35` and `RustCore.kt` JNI signatures unchanged); add Kotlin codec round-trip and discriminant tests and verify with `./gradlew testDebugUnitTest`.
- [x] 3.2 Implement one-time `coreV4PrefsSeeded` migration in `UiPreferences.kt` / `LauncherStateHolder.kt` so existing Phase 1 Theme Studio customizations seed into core v4 on first upgrade without overwriting core values on subsequent launches; add unit test verifying seeding runs once and verify with `./gradlew testDebugUnitTest`.

## 4. Localization & Per-App Locale (`app/src/main/`)

- [x] 4.1 Swap string resources (with approved removal of redundant `values-en/` directory): move Turkish `app/src/main/res/values/strings.xml` to `app/src/main/res/values-tr/strings.xml` and English `app/src/main/res/values-en/strings.xml` to `app/src/main/res/values/strings.xml`, add all new Phase 2 EN/TR string keys with exact parity, and verify key parity + zero `MissingTranslation` errors.
- [x] 4.2 Add `app/src/main/res/xml/locales_config.xml` (`en`, `tr`), wire `android:localeConfig="@xml/locales_config"` in `app/src/main/AndroidManifest.xml` (no new permissions), create zero-dependency `platform/LocaleHelper.kt` (API 33+ `LocaleManager`, API 29–32 `createConfigurationContext` cache), and wire `MainActivity.attachBaseContext`; verify language switching behavior and `./gradlew lintDebug`.

## 5. Android UI: Modes, Pages, At-a-Glance, Built-in Widgets & Theme Studio (`app/.../ui/`)

- [x] 5.1 Wire `WorkspaceMode` (`Drawer` / `HomeOnly`) across `LauncherStateHolder.kt`, `WorkspaceScreen.kt`, and `HomeSettingsPage.kt` (suppressing drawer swipe-up in `HomeOnly`, keeping Search accessible, confirming/reporting placed count when switching to `HomeOnly`).
- [x] 5.2 Add `ui/home/PageManagerSheet.kt` reachable from `WorkspaceMenuDialog.kt` (plus Settings integration) supporting add, reorder, set-default, empty delete, and non-empty delete with explicit target-page relocation dialog.
- [x] 5.3 Update `ui/components/AtAGlanceBar.kt` to render ordered core `at_a_glance_slots` (`Date`, `Battery`, `NextAlarm`, `Flashlight`, `DigitalClock`, `DayProgress`, `SearchShortcut`) with locale-aware date/percentage formatting, and add `ui/settings/AtAGlanceSettingsSection.kt` to toggle and reorder slots with live preview.
- [x] 5.4 Create `ui/home/BuiltinWidgets.kt` and `ui/home/BuiltinWidgetEditDialog.kt` for `Clock`, `Calendar`, `Battery`, `Countdown`, `QuickNote`, and `FlashlightTile` (`Minimal`/`Tonal`/`Glass` styles, zero extra permissions, locale-aware formatting), and add a `Built-in` section to `ui/home/WidgetPickerDialog.kt`.
- [x] 5.5 Create `ui/settings/ThemeStudioPage.kt`, register `SettingsRouteId.ThemeStudio` in `SettingsScreen.kt` (plus per-app locale selector), and switch Theme Studio controls in `HomeSettingsPage.kt`, `DrawerSettingsPage.kt`, `IconsSettingsPage.kt`, `SearchGesturesSettingsPage.kt`, `LauncherTheme.kt`, and `LauncherDensity.kt` to read/write Rust core `LauncherSettings`.

## 6. Contracts, Final Verification & Handover

- [x] 6.1 Update `PROTOCOL.md` (`SCHEMA_VERSION = 4`, `CoreCommand` `36..42`, `HomeItemKind = 5`, `SettingsRouteId = 8`), `BACKUP_FORMAT.md` (`HLCB v1/v2` supporting `v1..v4`), and verify `PERMISSIONS.md` remains strictly unchanged.
- [x] 6.2 Run full Android build/test/lint/R8 and APK verification gates: `./gradlew :app:assemblePreview -PrustReleaseAbis=arm64-v8a testDebugUnitTest lintDebug :app:analyzeReleaseR8Config` and `./scripts/release-report.sh app/build/outputs/apk/preview/app-preview.apk` (confirming 16 KB ELF alignment, `zipalign -P 16`, and permission allowlist).
- [x] 6.3 Record updated metrics in `BASELINE.md`, update `openspec/ROADMAP_2027.md` Phase 2 status, and run a concise `code-review` pass on `git diff`.

## Workflow follow-up

- Archive `core-v4-modes-widgets-i18n` and sync specs into `openspec/specs/` only after explicit user approval.
- Commit/push changes only after explicit user approval.
