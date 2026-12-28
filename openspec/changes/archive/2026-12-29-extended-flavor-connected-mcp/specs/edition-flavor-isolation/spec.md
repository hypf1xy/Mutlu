# edition-flavor-isolation Specification

## Purpose
Define the strict product-flavor boundary between the default `offline` edition and the opt-in `extended` edition so offline privacy, binary size, and permission guarantees remain untouched while allowing side-by-side installation of `extended`.

## ADDED Requirements

### Requirement: Default offline and opt-in extended product flavors
The build SHALL define an `edition` flavor dimension with `offline` (default, application ID `com.mutlu.launcher`) and `extended` (opt-in, application ID `com.mutlu.launcher.extended`), allowing both editions to coexist on the same device with independent app data and build-type suffixes (`.debug`, `.preview`, `.fast`).

#### Scenario: Side-by-side installation of offline and extended
- **WHEN** both `offline` and `extended` APKs of the same build type are installed on a single device
- **THEN** they use distinct application IDs (`com.mutlu.launcher*` vs `com.mutlu.launcher.extended*`), store independent state and preferences, and display their edition clearly in Settings → About.

### Requirement: Strict offline manifest and dependency isolation
The `offline` flavor SHALL retain the exact Phase 1/2 permission allowlist (`EXPAND_STATUS_BAR`, `ACCESS_HIDDEN_PROFILES`, `SET_WALLPAPER`, `REQUEST_DELETE_PACKAGES`) and SHALL NOT contain `INTERNET`, `ACCESS_NETWORK_STATE`, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `SYSTEM_ALERT_WINDOW`, or any networking, scheduler, media-session, or MCP classes/dependencies.

#### Scenario: Verifying offline merged manifest and classpath
- **WHEN** an `offline` APK is built and verified with the release report script
- **THEN** zero networking/service permissions appear in the merged manifest and all flavor-specific extension hooks resolve to no-op stubs without allocating background work or network sockets.

### Requirement: Separate strict permission allowlist for extended
The `extended` flavor SHALL permit only `INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, and scheduler-merged `ACCESS_NETWORK_STATE`, `WAKE_LOCK`, and `RECEIVE_BOOT_COMPLETED` in addition to the base allowlist, SHALL enforce HTTPS-only outbound traffic, and SHALL continue forbidding `QUERY_ALL_PACKAGES`, `READ_MEDIA_IMAGES`, `REQUEST_INSTALL_PACKAGES`, `CAMERA`, `ACCESS_FINE_LOCATION`, and `ACCESS_COARSE_LOCATION` in both flavors.

#### Scenario: Release report enforces flavor-appropriate allowlist
- **WHEN** the release verification script inspects an `offline` APK or an `extended` APK
- **THEN** it checks each APK against its respective strict allowlist and fails immediately if any disallowed permission (including `INTERNET` in `offline` or `REQUEST_INSTALL_PACKAGES` / location permissions in either flavor) is present.

### Requirement: Backup and schema compatibility across editions
Both editions SHALL share `SCHEMA_VERSION = 4` and the `.lcfg` v2 backup format (`HLCB v2`, IEEE `CRC-32`, `8 MiB` streaming cap), and `extended`-only settings, weather/update caches, and MCP authentication tokens SHALL NEVER be exported into or required by `.lcfg` v2 backups.

#### Scenario: Migrating a layout backup between offline and extended
- **WHEN** a user exports an `.lcfg` v2 backup from `offline` and imports it into `extended` (or vice versa)
- **THEN** the layout, folders, widgets, and shared preferences restore cleanly, and no MCP token or flavor-private cache leaks into the backup archive.
