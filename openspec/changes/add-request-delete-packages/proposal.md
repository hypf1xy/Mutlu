# Proposal

## Why

The "Kaldır" (*Uninstall*) context menu action currently fails silently on Android 9+ (`API 28+`) because `AndroidManifest.xml` does not declare `android.permission.REQUEST_DELETE_PACKAGES`, and the menu displays "Kaldır" even for system apps and the launcher itself.

## What Changes

- Declare normal permission `android.permission.REQUEST_DELETE_PACKAGES` in `app/src/main/AndroidManifest.xml`.
- Update `PERMISSIONS.md` allowlist and `scripts/release-report.sh` APK permission verification allowlist to include `REQUEST_DELETE_PACKAGES`.
- Filter out non-removable targets (`FLAG_SYSTEM`, `FLAG_UPDATED_SYSTEM_APP`, and `context.packageName`) before showing "Kaldır" in `QuickMenuDialog`.
- Ensure `LauncherAppsManager.requestUninstall` passes `Intent.ACTION_DELETE`, `Intent.FLAG_ACTIVITY_NEW_TASK`, and profile `Intent.EXTRA_USER` safely, surfacing launch failures via status message.

## Capabilities

### New Capabilities
- `app-uninstall`: User-initiated app uninstallation via `REQUEST_DELETE_PACKAGES` and filtering of non-removable system/self packages.

### Modified Capabilities

## Impact

- **Contracts affected**: `PERMISSIONS.md` (normal permission `REQUEST_DELETE_PACKAGES` added; zero forbidden permissions `INTERNET`, `QUERY_ALL_PACKAGES`, `READ_MEDIA_IMAGES`, `REQUEST_INSTALL_PACKAGES`, `CAMERA`).
- **Out of scope**: Silent/device-owner uninstallation, `QUERY_ALL_PACKAGES`, or `core/` Rust schema changes.
- **Files**: `PERMISSIONS.md`, `app/src/main/AndroidManifest.xml`, `scripts/release-report.sh`, `LauncherAppsManager.kt`, `LauncherStateHolder.kt`, `QuickMenuDialog.kt`.
