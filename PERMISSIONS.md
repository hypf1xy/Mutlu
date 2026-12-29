# Permissions & Services

## `offline` Edition (Default — `com.mutlu.launcher`)
Strict offline allowlist (unchanged):
- `EXPAND_STATUS_BAR`: optional swipe-down to open notifications.
- `ACCESS_HIDDEN_PROFILES`: API 35+ Private Space control (only while holding `ROLE_HOME`; zero leak when locked).
- `SET_WALLPAPER`: apply wallpapers via Photo Picker (no storage permission).
- `REQUEST_DELETE_PACKAGES`: optional user-initiated app uninstall prompt via `Intent.ACTION_DELETE` (never shown for system apps or Mutlu itself).
- Optional services: `LockAccessibilityService` (double-tap lock only, no content reading) and `NotificationDotService` (per-package count only, no content reading).
- **Forbidden in `offline`:** `INTERNET`, `ACCESS_NETWORK_STATE`, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `SYSTEM_ALERT_WINDOW`, `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `QUERY_ALL_PACKAGES`, `REQUEST_INSTALL_PACKAGES`, `READ_MEDIA_IMAGES`, `CAMERA`.

## `extended` Edition (Opt-In — `com.mutlu.launcher.extended`)
Includes the base `offline` allowlist above, plus:
- `INTERNET`: HTTPS-only outbound requests (`usesCleartextTraffic="false"`) for opt-out daily GitHub Releases update checks (`hypf1xy/Mutlu`) and opt-in Open-Meteo weather forecasts (manual city/coords only), and local loopback-only (`127.0.0.1`) Streamable HTTP MCP server.
- `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_SPECIAL_USE`: opt-in `McpServerService` (`android:exported="false"`, default OFF, explicit consent dialog + instant Stop action) and the single opt-in `SystemOverlayService` (`android:exported="false"`, `foregroundServiceType="specialUse"`, default OFF, explicit consent dialog + persistent summary notification with instant Stop action).
- `SYSTEM_ALERT_WINDOW`: **explicit opt-in only** for system-wide Dynamic Island, Assistive Touch, and count-only notification/chat bubble overlays (`Settings.canDrawOverlays` checked before every window add/update; all overlay toggles default OFF). Never requested in `offline`.
- Explicit `RECEIVE_BOOT_COMPLETED`: used only by `OverlayBootReceiver` to restore previously enabled system overlays after reboot when overlay permission is still granted (no notification content or screen content is read).
- `ACCESS_NETWORK_STATE`, `WAKE_LOCK`: WorkManager-merged (`extendedImplementation` only) for battery/network-aware daily update checks.
- Existing `NotificationDotService` component: reused strictly in `extended` when the user explicitly enables the opt-in Media Player card (`MediaSessionManager` active session metadata/controls only) or the count-only system notification bubble (per-package counts only; titles, text, and screen content are never read).
- **Forbidden in BOTH editions (`offline` and `extended`):** `QUERY_ALL_PACKAGES`, `REQUEST_INSTALL_PACKAGES`, `READ_MEDIA_IMAGES`, `CAMERA`, `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`.
