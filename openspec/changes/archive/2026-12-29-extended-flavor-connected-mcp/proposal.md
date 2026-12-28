# Proposal

## Why

Mutlu Launcher's Phase 1 (`modern-ux-perf-offline`) and Phase 2 (`core-v4-modes-widgets-i18n`) delivered a modern, offline-first launcher on Rust `schema_v4` with zero extra permissions. Users who explicitly want connected conveniences—daily GitHub release update checks, weather forecasts, rich media playback controls, and local AI/automation control via MCP—need a clean opt-in path without weakening the strict offline privacy guarantee or bloating the default `offline` APK.

## What Changes

- **Product flavor split (`offline` default vs `extended` opt-in):**
  - Introduce `flavorDimensions += "edition"` in `app/build.gradle.kts` with `offline` (`isDefault = true`, `applicationId = "com.mutlu.launcher"`) and `extended` (`applicationId = "com.mutlu.launcher.extended"`, side-by-side installable).
  - Keep `offline` 100% isolated via an `ExtendedFeatureProvider` seam (`src/offline/` no-op stubs vs `src/extended/` implementations) and `extendedImplementation` dependency scoping so zero networking, WorkManager, media-session, or MCP code or permissions enter `offline`.
  - Update `scripts/release-report.sh` to enforce separate strict permission allowlists for `offline` (unchanged) and `extended`.
  - Keep `core/` Rust schema at `SCHEMA_VERSION = 4` (`CoreCommand` `0..42`, `HomeItemKind` `0..5`, `SettingsRouteId` `0..8`) with zero `.lcfg` v2 backup format changes; store `extended` runtime state, caches, and sensitive tokens strictly in device-local `extended` storage (never exported in `.lcfg` v2).
- **Daily GitHub Releases update checker (`extended` only):**
  - Poll `https://api.github.com/repos/hypf1xy/Mutlu/releases/latest` daily via `WorkManager` (`androidx.work:work-runtime-ktx`, `extendedImplementation` only) with `If-None-Match` ETag caching, strict HTTPS (`usesCleartextTraffic="false"`), response size cap, and semantic version comparison.
  - Enabled by default inside `extended` with a user toggle to disable; exposes a "Check now" action, dismissable update banner/badge in Settings → About / Connected, and opens the GitHub release URL in the browser via `Intent.ACTION_VIEW` (no self-installing).
- **Weather forecast (`extended` only):**
  - Use **Open-Meteo** (`https://api.open-meteo.com/v1/forecast` and `https://geocoding-api.open-meteo.com/v1/search`, no API key required) with **manual city search or coordinates only** (zero location permissions).
  - Default OFF until the user enables Weather and selects a location; cache forecasts locally with graceful offline/stale display, Celsius/Fahrenheit toggle, and render inside an optional compact At-a-Glance pill and Control Panel Weather card.
- **Modern Media Player (`extended` only):**
  - Opt-in modern Media Player card (Control Panel) and compact now-playing controls in the in-launcher Dynamic Island using `MediaSessionManager` bound through the existing user-granted `NotificationDotService` component (`NotificationListenerService`).
  - Default OFF in `extended` (and completely absent/no-op in `offline`), supporting title, artist, album art thumbnail, progress/seek, play/pause, previous, and next, plus graceful empty/permission-needed states.
- **Local `127.0.0.1` Streamable HTTP MCP server (`extended` only):**
  - Opt-in local MCP server implementing Streamable HTTP (`2025-03-26`, JSON-RPC 2.0) strictly bound to loopback `127.0.0.1` (default port `47821`, configurable).
  - Default **OFF**; requires an explicit consent confirmation dialog on enable, generates a CSPRNG 256-bit Bearer token (rotatable/revocable, never backed up in `.lcfg` v2), checks `Authorization: Bearer <token>` in constant time, rejects invalid `Host`/`Origin` headers against DNS rebinding, enforces body size/concurrency caps, and runs in an opt-in `extended` foreground service (`specialUse`) with an instant Stop action.
  - Routes **every** MCP write mutation exclusively through `CoreTxCoordinator` (reusing existing `CoreCommand` operations) and refreshes launcher UI state; excludes destructive/path-taking commands (`LoadState`, `SaveState`, `ImportBackup`, `ImportBackupFull`, `ExportBackupFull`).
- **Localization & verification:**
  - Add English (`app/src/main/res/values/strings.xml`) and Turkish (`app/src/main/res/values-tr/strings.xml`) strings (including `src/extended/res/` for flavor-only labels) with zero `MissingTranslation` lint errors.
  - Add pure JVM unit tests for version comparison, Open-Meteo JSON parsing/caching, media snapshot mapping, MCP auth/Host/Origin/JSON-RPC/tool dispatch via fake `CoreTxCoordinator`, and flavor isolation.

## Capabilities

### New Capabilities
- `edition-flavor-isolation`: Defines the `offline` (default, strict allowlist, zero network deps) and `extended` (opt-in, `com.mutlu.launcher.extended`) flavor split, `ExtendedFeatureProvider` seam, manifest/dependency isolation, and dual-allowlist release report checks.
- `github-update-checker`: Defines daily opt-out GitHub Releases update checking (`hypf1xy/Mutlu`), ETag/size-capped HTTPS fetching, semver comparison, dismissable in-launcher notice, and browser-only download handoff.
- `weather-forecast-card`: Defines opt-in Open-Meteo weather forecasting with manual city/coordinate setup (zero location permissions), local caching, unit toggle, and graceful offline fallback UI.
- `extended-media-player`: Defines opt-in modern media playback controls and artwork/metadata display via `MediaSessionManager` over the existing notification listener component, strictly isolated to `extended`.
- `local-mcp-server`: Defines the opt-in, default-OFF loopback-only `127.0.0.1` Streamable HTTP MCP server with explicit consent, rotatable Bearer token, DNS-rebinding defenses, bounded limits, and `CoreTxCoordinator`-serialized tool execution.

### Modified Capabilities
<!-- None. Existing 13 Phase 1/2 capabilities remain intact; extended features attach through zero-overhead optional slots in offline. -->

## Impact

- **Contracts:**
  - `PERMISSIONS.md`: Updated to document the separate `extended` flavor allowlist (`INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, plus WorkManager-merged `ACCESS_NETWORK_STATE`, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`). The `offline` allowlist remains **unchanged**.
  - `openspec/config.yaml`: Updated during implementation to note the `offline` vs `extended` flavor split.
  - `PROTOCOL.md`: **Unchanged** (`SCHEMA_VERSION = 4`, `CoreCommand` `0..42`, `HomeItemKind` `0..5`, `SettingsRouteId` `0..8`).
  - `BACKUP_FORMAT.md`: **Unchanged** (`HLCB v2`, `CRC-32`, `8 MiB` cap, `v1..v4` schemas); MCP tokens and extended caches are strictly excluded from backups.
  - `BASELINE.md`: Updated after verification with measured `offline` and `extended` APK sizes, test counts, lint, and 16 KB ELF alignment reports.
  - **Forbidden permissions confirmation:** Zero forbidden permissions (`QUERY_ALL_PACKAGES`, `READ_MEDIA_IMAGES`, `REQUEST_INSTALL_PACKAGES`, `CAMERA`) and zero location permissions (`ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`) are added to **either** flavor. `INTERNET` and `FOREGROUND_SERVICE*` are added **only** to `extended`, never `offline`.
- **Code & build:**
  - `app/build.gradle.kts`, `gradle/libs.versions.toml` (adds `androidx.work:work-runtime-ktx` scoped strictly to `extendedImplementation`; zero new Rust Cargo dependencies).
  - `app/src/offline/**` (no-op `ExtendedFeatureProvider` stub + offline strings/resources).
  - `app/src/extended/**` (manifest, `network_security_config.xml`, `ExtendedFeatureProvider` impl, update checker, Open-Meteo weather client/store/UI, `MediaSession` controller/UI, loopback Streamable HTTP MCP server & `McpServerService`, Connected/MCP settings panel, strings, unit tests).
  - `app/src/main/**` (thin `ExtendedFeatureProvider` interface & injection in `AppContainer`, optional UI slots in `AtAGlanceBar`, `ControlPanelSheet`, `InLauncherShells`, `SettingsScreen`).
  - `scripts/release-report.sh` and `.github/workflows/ci.yml` (flavor-aware verification for both `offline` and `extended`).
- **Explicitly Out of Scope:**
  - System-wide overlays (`SYSTEM_ALERT_WINDOW`, system-wide Dynamic Island, Assistive Touch, Chat Bubbles) — reserved for **Phase 4 (`extended-system-overlays-2027`)**.
  - Remote/LAN MCP binding (`0.0.0.0` or non-loopback interfaces), mDNS/discovery, or unauthenticated MCP access.
  - In-app APK downloading or self-installing (`REQUEST_INSTALL_PACKAGES`).
  - GPS / network-based location permissions for Weather.
  - Rust `core/` schema changes (`SCHEMA_VERSION = 5`) or `.lcfg` v2 backup format changes.
  - Root/Magisk QuickSwitch Recents integration.
