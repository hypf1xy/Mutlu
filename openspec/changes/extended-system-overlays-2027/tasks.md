# Tasks

## 1. Permission, Manifest, and Release-Script Contracts

- [x] 1.1 Update `PERMISSIONS.md` so `SYSTEM_ALERT_WINDOW` is documented as `extended`-only explicit opt-in and `RECEIVE_BOOT_COMPLETED` documents explicit overlay boot restore, keeping `offline` and both-edition forbidden lists intact; verify with `rg` that the Phase 4 deferral note is removed and forbidden permissions remain listed.
- [x] 1.2 Update `app/src/extended/AndroidManifest.xml` with `SYSTEM_ALERT_WINDOW`, explicit `RECEIVE_BOOT_COMPLETED`, non-exported `SystemOverlayService` (`foregroundServiceType="specialUse"` + subtype property), and `OverlayBootReceiver` for `BOOT_COMPLETED`; verify the `offline`/main manifests contain none of these entries after assembling.
- [x] 1.3 Update `scripts/release-report.sh` allowlist logic to accept `SYSTEM_ALERT_WINDOW` only for `extended`, allow explicit `RECEIVE_BOOT_COMPLETED` for `extended`, and reject `SYSTEM_ALERT_WINDOW` for `offline`; verify with `bash -n scripts/release-report.sh` and policy branch checks.

## 2. Overlay Preferences and Pure Policy Logic

- [x] 2.1 Extend `ExtendedPreferences` in `app/src/extended/kotlin/com/hafif/launcher/extended/core/ExtendedPreferences.kt` with overlay consent, per-surface toggles, and Assistive Touch/bubble edge and vertical position keys (defaults off/safe), keeping them device-local; verify with unit tests covering defaults, persistence, and clamping.
- [x] 2.2 Implement pure overlay policy/state logic (consent gate, overlay-permission gate, active-surface resolution, boot-restore eligibility, Stop resets toggles, revocation keeps desired toggles, position clamp/snap) under the extended overlay package; verify with JVM unit tests in `app/src/testExtended/kotlin/com/hafif/launcher/extended/ExtendedOverlayTest.kt`.
- [x] 2.3 Implement the overlay controller that syncs preferences/permission state with service start/stop/refresh and exposes observable state for settings; verify with unit tests for start/stop/revoke/return-from-settings transitions and `./gradlew :app:compileExtendedDebugKotlin`.

## 3. Foreground Service, Windows, and System-Wide Surfaces

- [x] 3.1 Implement `SystemOverlayService` as a non-exported `specialUse` foreground service with notification channel, persistent summary notification, Stop action, permission guards, error handling, and full window/listener cleanup; verify targeted command/notification state tests pass and `:app:compileExtendedDebugKotlin` succeeds.
- [x] 3.2 Implement `OverlayComposeHost` and the WindowManager host using non-focusable wrap-content `TYPE_APPLICATION_OVERLAY` windows with lifecycle/saved-state owners and safe add/update/remove handling; verify geometry/window-spec unit tests pass and extended Kotlin compiles.
- [x] 3.3 Implement the system-wide Dynamic Island surface (date/time, battery, torch state, unread count, expandable quick actions) and integrate the compact media strip only when Media Player is enabled and notification-listener access is granted; verify state-mapping/media-gating unit tests pass and extended Kotlin compiles.
- [x] 3.4 Implement the system-wide Assistive Touch surface (translucent draggable button, edge snap, persisted position, Search/Control Panel/Notifications/Torch/Lock/Restart actions with graceful unavailable handling); verify edge-snap/clamp/position-persistence unit tests pass and extended Kotlin compiles.
- [x] 3.5 Implement the count-only notification/chat bubble surface using `NotificationDotService` package counts and `LauncherApps` app lookup/launch (no notification content, no `QUERY_ALL_PACKAGES`), hiding immediately on zero counts or revoked access; verify count-summary/launch-target unit tests pass and extended Kotlin compiles.
- [x] 3.6 Implement `OverlayBootReceiver` to restore the overlay service after reboot only when toggles are enabled and overlay permission is granted, catching foreground-service start restrictions without crashing; verify boot-eligibility unit tests pass and extended Kotlin compiles.

## 4. Settings UI, Consent, and Launcher Action Dispatch

- [x] 4.1 Extend `ExtendedFeatureProvider` with the system-overlay settings surface and lifecycle sync hook, implement it in `RealExtendedFeatureProvider`, and keep `NoOpExtendedFeatureProvider` empty; verify both `:app:compileOfflineDebugKotlin` and `:app:compileExtendedDebugKotlin` succeed.
- [x] 4.2 Add the System Overlays settings section in `SettingsConnectedScreen` with first-enable consent dialog, overlay-permission status/open-settings action, three default-off toggles, Stop/status controls, and English/Turkish strings in both resource sets; verify both flavors compile and `lintExtendedDebug` reports zero `MissingTranslation`.
- [x] 4.3 Add a generic launcher intent/action dispatcher so overlay Search, Control Panel, Notifications, Lock, and Restart actions route through existing launcher handlers without importing extended classes into `main`; verify action-mapping unit tests pass and both flavors compile.

## 5. Documentation and 2027 Release Gates

- [x] 5.1 Update `RELEASE_CHECKLIST.md` with system-overlay permission/consent, offline isolation, and manual on-device overlay checks; verify the checklist names both flavors and the release commands.
- [x] 5.2 Update `BASELINE.md` with actual Phase 4 APK sizes/tests/lint/R8/16 KB/permission results and mark on-device Baseline Profile/PSS/cold-start measurements as PENDING if no device is available; verify values match recorded command output.
- [x] 5.3 Run Rust core gates (`(cd core && cargo fmt --all -- --check && cargo clippy --all-targets -- -D warnings && cargo test --locked)`) and dependency policy (`cargo deny --config core/deny.toml --manifest-path core/Cargo.toml --locked check advisories bans licenses sources`); verify all exit zero.
- [x] 5.4 Run the Android CI gate `./gradlew :app:assembleOfflinePreview :app:assembleExtendedPreview -PrustReleaseAbis=arm64-v8a testOfflineDebugUnitTest testExtendedDebugUnitTest lintOfflineDebug lintExtendedDebug :app:analyzeOfflineReleaseR8Config :app:analyzeExtendedReleaseR8Config`; verify all tasks succeed with zero test/lint errors.
- [x] 5.5 Run `./scripts/release-report.sh --flavor offline app/build/outputs/apk/offline/preview/app-offline-preview.apk` and `./scripts/release-report.sh --flavor extended app/build/outputs/apk/extended/preview/app-extended-preview.apk`; verify 16 KB ELF/`zipalign -P 16` and flavor-specific permission allowlists pass for both.
- [x] 5.6 Update `openspec/ROADMAP_2027.md` Phase 4 status/session log with actual verification results and archive/commit follow-up state; verify the table reflects `done` or the agreed final state.

## Workflow follow-up

- After implementation and verification, run `openspec validate extended-system-overlays-2027 --strict`, review `git diff`, and obtain user approval.
- Sync the delta specs into `openspec/specs/` and archive the change under `openspec/changes/archive/` using the `openspec-archive-change` flow.
- Commit and push only after user instruction, leaving `animation.md` and `task_prompt.md` untracked unless requested otherwise.
