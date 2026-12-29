# Design

## Context

See `proposal.md` for motivation. Phase 1 shipped zero-permission Layer 1 shells in `app/src/main/kotlin/com/hafif/launcher/ui/components/InLauncherShells.kt` and optional `NotificationDotService` package-count tracking (no notification text). Phase 3 established the `extended` flavor seam: `ExtendedFeatureProvider` in `main` with `NoOpExtendedFeatureProvider` for `offline` and `RealExtendedFeatureProvider` in `app/src/extended`, plus device-local `ExtendedPreferences`, `ExtendedMediaController`, `TorchController`, `LockAccessibilityService`, and `LauncherAppsManager`.

Today `SYSTEM_ALERT_WINDOW` is forbidden in both flavors (`PERMISSIONS.md`, `scripts/release-report.sh`), `extended` has no overlay component, and `RECEIVE_BOOT_COMPLETED` is only present through WorkManager merging. The change adds the first cross-app UI surface to `extended` without touching `offline` permissions, binary contents, or `.lcfg` v2 backups. No new Gradle/Cargo dependencies are planned.

## Goals / Non-Goals

**Goals:**
- Add default-off, explicitly consented `SYSTEM_ALERT_WINDOW` overlays exclusively to `extended`, backed by one `specialUse` foreground service.
- Reuse Layer 1 visuals/actions and existing privacy-preserving data sources (package counts, media controller, torch, accessibility lock, launcher app catalog).
- Keep `offline` free of overlay permissions, services, classes, and dependencies.
- Update permission allowlists, release reporting, documentation, and static 2027 release gates.

**Non-Goals:**
- New Rust core commands, schema changes, backup format changes, or new dependencies.
- Notification title/body or screen-content access.
- Root/Magisk Recents integration, real chat-head message previews, or app self-update installation.
- Changing Layer 1 in-launcher shells or `offline` behavior.

## Decisions

### 1. Keep all overlay implementation behind the existing flavor seam
- **Choice:** Place the overlay service, boot receiver, controller, Compose host/UI, and preference keys under `app/src/extended/kotlin/com/hafif/launcher/extended/overlay/` with manifest entries in `app/src/extended/AndroidManifest.xml`. Extend `ExtendedFeatureProvider` with an overlay settings composable entry (and lifecycle sync hook); `NoOpExtendedFeatureProvider` exposes nothing.
- **Rationale:** Preserves `offline` zero-permission and binary isolation, matching Phase 3's seam. The only `main` addition is a generic launcher intent/action dispatcher needed to bring launcher screens forward from overlay actions.
- **Alternative considered:** Shared overlay module in `main`; rejected because `offline` must not include overlay classes or permissions.

### 2. One foreground service owns all system overlay windows
- **Choice:** Use a single non-exported `SystemOverlayService` with `foregroundServiceType="specialUse"` and a descriptive `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`. Track active surfaces from preferences, start/stop it through a small controller, and handle `ACTION_START`/`ACTION_STOP`. The persistent notification summarizes active overlays and includes a Stop action that clears toggles, removes windows, and stops the service. Check `Settings.canDrawOverlays` before adding windows and on every start/reboot; catch `SecurityException`, `WindowManager.BadTokenException`, and `ForegroundServiceStartNotAllowedException` without crashing.
- **Rationale:** One notification, one lifecycle owner, and one cleanup path for all three overlays; avoids multiple foreground services and inconsistent state.
- **Alternative considered:** Separate services per surface or a background service without foreground notification; rejected for resource duplication and Android background execution limits.

### 3. Compose overlays with non-focusable wrap-content windows
- **Choice:** Host Compose in each overlay window using a small `OverlayComposeHost` providing `LifecycleOwner`/`SavedStateRegistryOwner` from existing lifecycle/savedstate APIs (no new dependency). Use `WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY` with `FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL`, translucent format, and wrap-content size; position the Dynamic Island top-center, and drag the Assistive Touch/bubble windows by updating layout params and persisting edge + vertical fraction. Intercept touches only on visible controls.
- **Rationale:** Preserves Material 3 visual parity with Layer 1 while keeping underlying apps interactive and keyboard/focus unaffected.
- **Alternative considered:** Classic Android Views with custom drawing; rejected for visual drift and extra maintenance. Full-screen overlay containers; rejected because they would block underlying touches.

### 4. Reuse existing privacy-preserving data sources only
- **Choice:** Reuse `NotificationDotService.activePackageCounts` for count-only bubble/island badges, `ExtendedMediaController` state for the Dynamic Island media strip when Media Player is enabled and notification-listener access is granted, `TorchController` for torch state/toggle, `LockAccessibilityService` only for the opt-in Lock/Notifications actions, sticky battery broadcast for battery percentage, and `LauncherApps`/`LauncherAppsManager` to resolve labels/icons and launch apps. Never inspect notification extras or accessibility screen content, and never use package-query permissions.
- **Rationale:** Reuses already-approved privacy boundaries and avoids new permissions such as `QUERY_ALL_PACKAGES`.
- **Alternative considered:** Reading notification metadata for richer bubbles; rejected by the project's no-content invariant.

### 5. Settings, consent, permission, and boot lifecycle
- **Choice:** Add an "System overlays" section in extended Settings → Connected with per-surface toggles (Dynamic Island, Assistive Touch, Notification Bubble), consent dialog on first enable, permission-required state with `Settings.ACTION_MANAGE_OVERLAY_PERMISSION`, and clear status. Persist consent/toggles/positions in `ExtendedPreferences` (`mutlu_extended_prefs`), which is extended-private and excluded from `.lcfg` v2. On permission revocation, remove windows and stop the service while preserving the desired toggles so returning from system settings can restart them; the Stop notification action explicitly turns toggles off. `OverlayBootReceiver` with explicit `RECEIVE_BOOT_COMPLETED` restores the service only when at least one toggle is on and permission is granted.
- **Rationale:** Matches the user's confirmed choices and Android's special-access model; fail-safe behavior on revocation and boot restrictions.
- **Alternative considered:** No boot restore; rejected by user choice. Storing overlay state in core `.lcfg`; rejected because overlay settings are device-local extended preferences.

### 6. Contract and verification updates
- **Choice:** Update `PERMISSIONS.md` to move `SYSTEM_ALERT_WINDOW` to the extended-only allowlist and document explicit `RECEIVE_BOOT_COMPLETED` for boot restore. Update `scripts/release-report.sh` so `SYSTEM_ALERT_WINDOW` is rejected for `offline` and accepted only for `extended`, with `RECEIVE_BOOT_COMPLETED` allowed in extended. Keep `PROTOCOL.md`, `BACKUP_FORMAT.md`, and `.lcfg` invariants untouched. Add JVM unit tests for overlay state/position/permission gating/count-only behavior, run existing Rust/Android gates for both flavors, update `BASELINE.md` and `RELEASE_CHECKLIST.md`, and leave on-device Baseline Profile/PSS measurements marked PENDING when no device is available.
- **Rationale:** Enforces the permission boundary mechanically and satisfies the roadmap's final 2027 release gates without introducing unrelated dependencies.

## Risks / Trade-offs

- [OEM restrictions on starting foreground services from boot or keeping overlays alive] → Catch start exceptions, re-sync on launcher resume/settings return, and document best-effort boot restore in settings/checklist.
- [ComposeView lifecycle leaks or crashes inside a service] → Dedicated lifecycle/saved-state host per window, remove views and clear owners in `onDestroy`, guard all window operations with permission checks and runCatching.
- [Overlay windows blocking touches/IME or leaking focus] → Use wrap-content non-focusable windows, no full-screen scrim, and verify touch/focus behavior in unit/UI design checks.
- [Permission drift between flavors or R8 stripping] → Keep manifest entries extended-only, update release-report allowlists, run R8 config analyzer and manifest check for both flavors.
- [Notification/media listener revocation causing stale data or SecurityException] → Re-check listener grants before reading media/counts, catch `SecurityException`, and clear/hide surfaces immediately on revocation.
- [APK size growth in extended] → Keep overlays in extended flavor only and record new sizes in `BASELINE.md`.

## Migration Plan

No data or schema migration is required. Existing installs start with all overlay toggles off because new preference keys default to false. Rollback is disabling the overlays (and removing the extended-only service/receiver/permission entries if reverting the feature); `offline` state and `.lcfg` v2 backups are unaffected.

## Open Questions

None. On-device Baseline Profile and memory/startup measurements remain manual verification items, tracked as PENDING in `BASELINE.md` when no device is attached.
