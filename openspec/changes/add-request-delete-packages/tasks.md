# Tasks

- [x] 1.1 Add `android.permission.REQUEST_DELETE_PACKAGES` to `PERMISSIONS.md`, `app/src/main/AndroidManifest.xml`, and `scripts/release-report.sh`.
- [x] 1.2 Add `isUserUninstallablePackage` and `LauncherAppsManager.canUninstall(key)` + profile-aware `requestUninstall(key)`.
- [x] 1.3 Gate `menu_uninstall` in `QuickMenuDialog.kt` via `stateHolder.canUninstall(entry)` and report failures in `LauncherStateHolder.uninstallApp`.
- [x] 1.4 Add JVM unit tests for `isUserUninstallablePackage` and run `release-report.sh` permission allowlist verification.
