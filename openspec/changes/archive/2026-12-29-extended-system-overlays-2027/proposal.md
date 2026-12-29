# Proposal

## Why

Phase 3 delivered the opt-in `extended` edition with connected cards, media controls, and a loopback MCP server, while Phase 1 delivered zero-permission Layer 1 shells strictly inside the launcher process. Phase 4 completes the 2027 roadmap by bringing those shells over other apps through an explicitly opted-in `SYSTEM_ALERT_WINDOW` overlay service and closing the final release/optimization gates without weakening the default `offline` edition's privacy and permission guarantees.

## What Changes

- Add opt-in system-wide overlay support to the `extended` edition only: default OFF toggles, explicit consent dialog, `SYSTEM_ALERT_WINDOW` special-access guidance, and a persistent `specialUse` foreground service with an instant Stop action.
- Render three system-wide surfaces with Layer 1 visual parity:
  - Dynamic Island capsule (date/time, battery, unread count, expandable quick actions, and compact media strip when Media Player is enabled and notification-listener access is granted).
  - Edge-snapping draggable Assistive Touch button with the Layer 1 action set (Search, Control Panel, Notifications, Torch, Lock, Restart) routed safely to the launcher or existing opt-in services.
  - Count-only notification/chat bubble using `NotificationDotService` package counts only; tapping launches the corresponding app. Notification text and screen content are never read.
- Persist overlay toggles and window positions in `extended` private preferences, restore active overlays after reboot only when the user previously enabled them and overlay permission is still granted, and stop/clean up immediately when permission is revoked or the user disables overlays.
- Extend `extended` manifest and `PERMISSIONS.md` allowlist with `SYSTEM_ALERT_WINDOW` and explicit `RECEIVE_BOOT_COMPLETED` for overlay boot restore; keep both absent from `offline` and keep all other forbidden permissions forbidden.
- Update `scripts/release-report.sh` so `offline` rejects `SYSTEM_ALERT_WINDOW` / `RECEIVE_BOOT_COMPLETED` while `extended` accepts only its updated allowlist.
- Close the final 2027 release gates: Rust/Android test/lint/R8/release-report checks for both flavors, 16 KB ELF/`zipalign -P 16` verification, Baseline Profile generator scaffolding where feasible, and `BASELINE.md` / `RELEASE_CHECKLIST.md` updates (on-device Baseline Profile and PSS/startup measurements remain manual PENDING when no device is attached).

## Capabilities

### New Capabilities

- `system-overlay-access`: Opt-in `extended`-only system overlay consent, permission flow, foreground service lifecycle, boot restore, revocation cleanup, and settings controls.
- `system-wide-mini-shells`: System-wide Dynamic Island, Assistive Touch, and count-only notification/chat bubble behavior, actions, positioning, and data-source constraints.

### Modified Capabilities

- `edition-flavor-isolation`: `extended` permission allowlist gains `SYSTEM_ALERT_WINDOW` and explicit `RECEIVE_BOOT_COMPLETED` for system overlays; `offline` remains strictly free of overlay permissions, services, and classes; backup compatibility stays unchanged.

## Contracts

- `PERMISSIONS.md`: **affected** — add `SYSTEM_ALERT_WINDOW` (extended only, explicit opt-in) and document explicit `RECEIVE_BOOT_COMPLETED` use for overlay restart; keep it forbidden in `offline` and keep all other forbidden permissions unchanged.
- `BASELINE.md`: **affected** — record Phase 4 verification results and mark on-device metrics as PENDING if unavailable.
- `RELEASE_CHECKLIST.md`: **affected** — add Phase 4 overlay permission and release-gate checks.
- `PROTOCOL.md`: **not affected** — no Rust core command or wire protocol changes.
- `BACKUP_FORMAT.md`: **not affected** — `.lcfg` v2, `SCHEMA_VERSION = 4`, CRC-32, 8 MiB cap, and golden fixtures remain untouched; overlay preferences are device-local and never exported.
- Zero new forbidden permissions: `QUERY_ALL_PACKAGES`, `REQUEST_INSTALL_PACKAGES`, `READ_MEDIA_IMAGES`, `CAMERA`, `ACCESS_FINE_LOCATION`, and `ACCESS_COARSE_LOCATION` remain forbidden in both editions. `offline` gains zero new permissions and zero new dependencies.

## Out of Scope

- Root/Magisk QuickSwitch Recents workarounds.
- Reading notification titles/text or screen content from any opt-in service.
- New Rust core commands, schema migrations, or backup format changes.
- Real chat-head content previews or self-installing app updates.
- Changing Layer 1 in-launcher shells or `offline` behavior.

## Impact

- `app/src/extended/`: new overlay permission/controller, foreground service, boot receiver, overlay Compose host/UI, and preferences additions.
- `app/src/extended/AndroidManifest.xml`: overlay service, boot receiver, and updated `extended` permissions.
- `app/src/main/kotlin/com/hafif/launcher/extended/ExtendedFeatureProvider.kt` and extended provider implementation: settings Surface and lifecycle hooks for overlay controls.
- `app/src/main/res/` and `app/src/extended/res/`: localized English/Turkish strings for consent, controls, and notifications.
- `PERMISSIONS.md`, `scripts/release-report.sh`, `BASELINE.md`, `RELEASE_CHECKLIST.md`, and `openspec/ROADMAP_2027.md`.
- No new Gradle/Cargo dependencies are planned; any dependency addition requires explicit user approval first.
