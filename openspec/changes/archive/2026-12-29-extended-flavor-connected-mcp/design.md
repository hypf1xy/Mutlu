# Design

## Context

Mutlu Launcher currently ships a single Android flavor (`com.mutlu.launcher`) backed by a Rust 2024 core (`core/`, `SCHEMA_VERSION = 4`, `CoreCommand` `0..42`) and a thin Jetpack Compose Material 3 shell (`app/src/main/kotlin/com/hafif/launcher/`). All state mutations are serialized in Kotlin through `CoreTxCoordinator` (`app/src/main/kotlin/com/hafif/launcher/bridge/RustCore.kt`), which is JVM-testable without loading `liblauncher_core.so`. See `proposal.md` for motivation and scope.

Phase 3 must add connected capabilities (`extended` flavor) without polluting `offline`'s manifest, classpath, APK size, or `.lcfg` v2 backup compatibility.

## Goals / Non-Goals

**Goals:**
- Introduce `flavorDimensions += "edition"` with `offline` (default) and `extended` (opt-in, `com.mutlu.launcher.extended`, side-by-side installable).
- Isolate all `extended`-only behavior, resources, dependencies, manifest permissions, and services behind a minimal `ExtendedFeatureProvider` seam.
- Keep `core/` Rust schema at `SCHEMA_VERSION = 4` with zero new Cargo dependencies and zero `.lcfg` v2 backup format changes.
- Minimize third-party Gradle dependencies: add only `androidx.work:work-runtime-ktx` scoped strictly to `extendedImplementation`.
- Keep all MCP writes strictly serialized through `CoreTxCoordinator` with strong loopback-only security defaults.

**Non-Goals:**
- System-wide overlays (`SYSTEM_ALERT_WINDOW`, system-wide Dynamic Island / Assistive Touch / Chat Bubbles) — deferred to Phase 4.
- Modifying `PROTOCOL.md`, `BACKUP_FORMAT.md`, or `core/src/schema_v*.rs`.
- Self-installing APK updates (`REQUEST_INSTALL_PACKAGES`) or GPS/location permissions.
- Remote/LAN MCP access or unauthenticated MCP endpoints.

## Decisions

### 1. Flavor isolation via `ExtendedFeatureProvider` seam
- **Choice:** Define a thin `ExtendedFeatureProvider` interface in `app/src/main/kotlin/com/hafif/launcher/extended/ExtendedFeatureProvider.kt` injected once in `AppContainer`. Provide:
  - `src/offline/.../ExtendedFeatureProviderImpl.kt`: stateless no-op singleton (empty `@Composable` slots, `isExtended = false`, `initialize()`/`shutdown()` no-ops).
  - `src/extended/.../ExtendedFeatureProviderImpl.kt`: wires `ExtendedPreferences`, `UpdateChecker`, `WeatherRepository`, `ExtendedMediaController`, and `McpServerController`.
- **Rationale:** Avoids scattering `BuildConfig.FLAVOR` branches across `main/` (`buildConfig` stays `false` in `app/build.gradle.kts`!), keeps R8 dead-code elimination clean, and guarantees zero `extended` classes exist in `offline`.
- **Alternative considered:** Single APK with runtime feature flags — rejected because `INTERNET` and `FOREGROUND_SERVICE*` would appear in the default offline manifest, violating the core product guarantee.

### 2. Minimal dependency footprint (`HttpURLConnection` + `org.json` + bounded `ServerSocket`)
- **Choice:**
  - Use Android's built-in `HttpURLConnection` + `org.json.JSONObject` behind an injectable `HttpFetcher` interface for GitHub Releases and Open-Meteo (strict TLS 1.3 via Conscrypt, `usesCleartextTraffic="false"`, explicit connect/read timeouts, streaming `256 KiB` body cap).
  - Add only `androidx.work:work-runtime-ktx` via `extendedImplementation` for reliable battery/network-aware daily update scheduling (`ExistingPeriodicWorkPolicy.KEEP` / `CANCEL`).
  - Implement the loopback-only Streamable HTTP MCP server (`2025-03-26`) on `java.net.ServerSocket(port, 8, InetAddress.getByName("127.0.0.1"))` with a bounded executor pool (e.g., max 4 concurrent connections), strict header/body/timeout caps, and pure-JVM unit testability.
- **Rationale:** Zero new Rust Cargo dependencies (`cargo-deny` stays clean, `liblauncher_core.so` unchanged), ~0 KB impact on `offline`, minimal APK growth on `extended`, and far smaller CVE/R8 attack surface than pulling Ktor/Netty/OkHttp.
- **Alternative considered:** Ktor CIO / OkHttp + kotlinx.serialization — rejected because it adds megabytes of bytecode, extra R8 rules, and unnecessary supply-chain surface for two simple GET endpoints and one loopback JSON-RPC endpoint.

### 3. Flavor-local storage & backup boundary
- **Choice:** Store `extended` toggles, ETag/update state, weather city/coords/cache, and MCP port/consent/token in a dedicated `SharedPreferences` file (`mutlu_extended_prefs`, `MODE_PRIVATE`) inside `src/extended/`.
- **Rationale:** Keeps `SCHEMA_VERSION = 4` untouched so `.lcfg` v2 backups remain 100% interchangeable between `offline` and `extended` and guarantees sensitive MCP Bearer tokens can never be exported into backup archives.
- **Note on token storage:** Store the 256-bit CSPRNG token in Android Keystore–wrapped AES-GCM ciphertext inside `mutlu_extended_prefs` (or `AndroidKeyStore` symmetric key wrapping the token), with pure-JVM fallback interface for unit tests so no external `security-crypto` alpha/deprecated library is needed.

### 4. GitHub Releases & Open-Meteo endpoints
- **Update checker endpoint:** `https://api.github.com/repos/hypf1xy/Mutlu/releases/latest` (derived from repository remote `origin`). Validates `html_url` host is `github.com` and path starts with `/hypf1xy/Mutlu/releases/` before handing off via `Intent.ACTION_VIEW`.
- **Weather endpoints:**
  - Geocoding: `https://geocoding-api.open-meteo.com/v1/search?name=...&count=8&language=<en|tr>&format=json`
  - Forecast: `https://api.open-meteo.com/v1/forecast?latitude=...&longitude=...&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m,is_day&hourly=temperature_2m,precipitation_probability,weather_code&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&forecast_days=1&timezone=auto`
  - Manual city/coords only — zero location permissions. Cache parsed JSON locally; convert `°C ↔ °F` purely in memory.

### 5. Media Player via existing `NotificationDotService` component
- **Choice:** In `src/extended/`, query `MediaSessionManager.getActiveSessions(ComponentName(context, NotificationDotService::class.java))` and register `OnActiveSessionsChangedListener` **only** when the user enables Media Player AND `NotificationDotService.isPermissionGranted(context)` is true.
- **Rationale:** Reuses the existing user-granted `NotificationListenerService` component without adding any new manifest permission or modifying `offline` behavior (`offline` never instantiates `MediaSessionManager` or reads notification content).
- **Note:** Prefer `PLAYING` sessions over `PAUSED`/`BUFFERING`; extract title, artist, album art (downscaled/bounded bitmap), duration, position, and `PlaybackState` actions (`ACTION_SEEK_TO`, etc.); clear immediately on permission loss or toggle-off.

### 6. Loopback Streamable HTTP MCP Server & `CoreTxCoordinator` integration
- **Choice:**
  - Bind strictly to `127.0.0.1:<port>` (default `47821`, user-configurable `1024..65535`).
  - Run inside `McpServerService` (`android:exported="false"`, `android:foregroundServiceType="specialUse"`, `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`) started only after explicit user consent and stopped immediately on toggle-off or notification Stop action.
  - Enforce in order on every HTTP request:
    1. Method check (`POST /mcp`, optional `DELETE /mcp` returning `405` or `204`; `OPTIONS` returns `403` — no wildcard CORS).
    2. `Host` header must equal `127.0.0.1:<port>` or `localhost:<port>`.
    3. If `Origin` header is present, its host must be `127.0.0.1` or `localhost` (otherwise `403`).
    4. `Authorization: Bearer <token>` verified via `MessageDigest.isEqual` (otherwise `401`).
    5. `Content-Length` / streamed body strictly `<= 256 KiB` (otherwise `413`); reject `Transfer-Encoding: chunked` beyond cap cleanly.
  - Tool dispatch routes exclusively through a `McpToolDispatcher` backed by `CoreTxCoordinator` (read snapshots via `getStateSnapshot()`, searches via `RustCore.search` / `searchSettings`, writes via `mutateAndPersist(stateFile.absolutePath, cmd)` followed by `LauncherStateHolder.applyExternalSnapshot(snapshot)` so open UI updates live!).
  - **Curated tool allowlist (18 tools: 4 read, 14 write):**
    - Read: `launcher_get_state`, `launcher_search_apps`, `launcher_search_settings`, `launcher_list_pages`
    - Write (all via `CoreTxCoordinator`): `launcher_set_workspace_mode`, `launcher_set_app_hidden`, `launcher_set_custom_label`, `launcher_place_home_item`, `launcher_move_home_item`, `launcher_remove_home_item`, `launcher_create_folder`, `launcher_rename_folder`, `launcher_set_dock_item`, `launcher_set_at_a_glance`, `launcher_place_builtin_widget`, `launcher_update_builtin_widget`, `launcher_reorder_pages`, `launcher_set_app_locale`
    - Excluded (never exposed): `LoadState`, `SaveState`, `ImportBackup`, `ImportBackupFull`, `ExportBackupFull`.
  - Keep `CoreTxCoordinator` visibility internal/public within `app` as needed so `src/extended/` calls it directly without duplicating mutex/revision logic.

### 7. Verification & release-report flavor awareness
- Update `scripts/release-report.sh` to accept optional `--flavor offline|extended` (auto-detecting `extended` if the APK filename contains `extended`, defaulting to strict `offline`).
- Keep `offline` regex unchanged (`EXPAND_STATUS_BAR|ACCESS_HIDDEN_PROFILES|SET_WALLPAPER|REQUEST_DELETE_PACKAGES|DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`).
- Add `extended` regex allowing additionally `INTERNET|ACCESS_NETWORK_STATE|WAKE_LOCK|RECEIVE_BOOT_COMPLETED|FOREGROUND_SERVICE|FOREGROUND_SERVICE_SPECIAL_USE` (and still failing on `QUERY_ALL_PACKAGES`, `READ_MEDIA_IMAGES`, `REQUEST_INSTALL_PACKAGES`, `CAMERA`, `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `SYSTEM_ALERT_WINDOW`).
- Update `.github/workflows/ci.yml` to build and verify both `offline` and `extended` variants (`assembleOfflinePreview`, `assembleExtendedPreview`, unit tests, lint, R8 config analysis, and `release-report.sh` on both APKs).

### 8. Placement of UI entry points without modifying `SettingsRouteId`
- Add optional composable slots in `ExtendedFeatureProvider`:
  - `AtAGlanceWeatherSlot(modifier)` in `AtAGlanceBar`
  - `ControlPanelExtendedSection(modifier)` in `ControlPanelSheet` (Weather card + Modern Media Player card)
  - `DynamicIslandMediaChip(modifier)` in `InLauncherShells`
  - `SettingsConnectedEntryCard(onOpenConnected)` and `SettingsConnectedScreen(onBack)` rendered inside `SettingsScreen` via a local `SettingsRoute.Connected` sealed branch (no core `SettingsRouteId` ordinal change!)
  - `SettingsAboutExtendedSection()` in `About` (edition badge + Update Checker status/toggle/check-now/open/dismiss)

## Risks / Trade-offs

- **[Risk] `androidx.work:work-runtime-ktx` merges extra manifest permissions (`ACCESS_NETWORK_STATE`, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE`)** → Mitigation: strictly scope dependency to `extendedImplementation`, verify `offline` merged manifest has none of them via `release-report.sh`, and explicitly document all merged permissions in `PERMISSIONS.md` under `extended`.
- **[Risk] Android 14+ foreground service limits or notification suppression on API 37** → Mitigation: declare `foregroundServiceType="specialUse"` with `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`, start only from user gesture after consent dialog, provide instant Stop action, and handle `ForegroundServiceStartNotAllowedException` gracefully with a clear UI error.
- **[Risk] AGP flavor rename breaks existing Gradle CLI habits (`assemblePreview` builds both flavors)** → Mitigation: mark `offline` as `isDefault = true`, document `:app:assembleOfflinePreview` / `:app:assembleExtendedPreview` / `:app:testOfflineDebugUnitTest` / `:app:testExtendedDebugUnitTest`, and update `.github/workflows/ci.yml` and `AGENTS.md` / `RELEASE_CHECKLIST.md` notes if needed.
- **[Risk] GitHub API unauthenticated rate limit (60 req/hr per IP)** → Mitigation: daily schedule + `If-None-Match` ETag conditional requests (304 responses don't consume rate limit) + graceful `403`/`429` messaging.
- **[Risk] Concurrent UI edits while an MCP write tool executes** → Mitigation: route every write through `CoreTxCoordinator` (`Mutex` + revision counter) and push returned `CoreSnapshot` to `LauncherStateHolder` on `Dispatchers.Main`.
- **[Risk] Album art bitmap memory spike in Media Player** → Mitigation: downscale extracted artwork to max `256x256` before holding in state and recycle/clear immediately when playback stops or listener access is revoked.
- **[Risk] Token theft or DNS rebinding against `127.0.0.1` MCP** → Mitigation: CSPRNG 256-bit token encrypted at rest with Android Keystore key, constant-time compare, strict `Host`/`Origin` validation, no wildcard CORS, no backup export, default OFF with explicit consent dialog.
