# Design

## Context

`PERMISSIONS.md` and `scripts/release-report.sh` enforce a strict manifest permission allowlist. Android 9+ (`API 28+`, `minSdk 29`) requires `android.permission.REQUEST_DELETE_PACKAGES` for `Intent.ACTION_DELETE` to open the system package uninstaller dialog.

## Goals / Non-Goals

- **Goals**:
  - Enable `Intent.ACTION_DELETE` uninstall prompts across Android 10–17 (`API 29–37`) and work/private profiles (`Intent.EXTRA_USER`).
  - Keep `core/` Rust schema untouched by evaluating package flags in the Android platform layer (`LauncherAppsManager.canUninstall`).
  - Unit-test the pure package flag/self-package filter rule in JVM unit tests.
- **Non-Goals**:
  - Adding `QUERY_ALL_PACKAGES` or batch uninstallation.

## Decisions

- Add a pure helper `isUserUninstallablePackage(packageName, selfPackageName, appFlags)` in `LauncherAppsManager.kt` so it is directly unit-tested without mocking `PackageManager`.
- `LauncherAppsManager.canUninstall(key)` resolves `ApplicationInfo` flags for the target user/package via `LauncherApps.getApplicationInfo(pkg, 0, user)` (profile-aware!) with fallback to `PackageManager.getApplicationInfo`.
- `QuickMenuDialog` only renders `menu_uninstall` when `stateHolder.canUninstall(entry)` returns `true`.

## Risks / Trade-offs

- Some OEM ROMs may still restrict uninstalling preloaded vendor apps; `FLAG_SYSTEM or FLAG_UPDATED_SYSTEM_APP` handles standard cases, and `requestUninstall` wraps `startActivity` in `runCatching` so failures surface cleanly as a status message.
