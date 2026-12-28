# App Uninstall Specification

## ADDED Requirements

### Requirement: Permission allowlist compliance
The app SHALL declare only `android.permission.REQUEST_DELETE_PACKAGES` in addition to the existing allowlisted permissions in `PERMISSIONS.md` and `scripts/release-report.sh`, and SHALL NOT declare any forbidden permission.

#### Scenario: APK permission check passes
- **WHEN** `scripts/release-report.sh` inspects the built APK with `aapt2 dump permissions`
- **THEN** `android.permission.REQUEST_DELETE_PACKAGES` is accepted and zero forbidden permissions are present

### Requirement: User-removable package filtering
The launcher SHALL display the "Kaldır" context menu option only when the target package is neither the launcher itself nor flagged as `ApplicationInfo.FLAG_SYSTEM` or `ApplicationInfo.FLAG_UPDATED_SYSTEM_APP`.

#### Scenario: System app hides uninstall action
- **WHEN** the user long-presses a preinstalled system app or updated system app
- **THEN** the "Kaldır" row is not shown in `QuickMenuDialog`

#### Scenario: User app shows and launches uninstall prompt
- **WHEN** the user long-presses a third-party user-installed app and taps "Kaldır"
- **THEN** `LauncherAppsManager.requestUninstall` starts `Intent.ACTION_DELETE` with `FLAG_ACTIVITY_NEW_TASK` and `Intent.EXTRA_USER` for the app's profile
