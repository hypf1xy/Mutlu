# Metrics Log (`v0.9.0`, `arm64-v8a`, `core schema v4`)
## Phase 4 (`extended-system-overlays-2027`, 2026-12-29)
- `offline` preview APK (`com.mutlu.launcher.preview`): `4,694,447 B` (`4.48 MiB`) | `classes.dex`: `3,227,804 B` | `liblauncher_core.so`: `1,019,888 B`
- `extended` preview APK (`com.mutlu.launcher.extended.preview`): `5,143,722 B` (`4.91 MiB`) | `classes.dex`: `3,614,700 B` | `liblauncher_core.so`: `1,019,888 B`
- 500-app cached search (debug): `p50 = 380 us`, `p95 = 2,131 us` (prior baseline; re-benchmark on device pending)
- Rust tests: `55 passed (2 ignored)` | `cargo fmt`, `cargo clippy -D warnings`: passed | `cargo deny`: passed (0 errors; `syn` duplicate warning)
- Kotlin tests: `offlineDebug 59/59`, `extendedDebug 82/82` | Lint: `offlineDebug 0 errors / 13 warnings`, `extendedDebug 0 errors / 25 warnings` (`0 MissingTranslation` in both)
- 16 KB ELF alignment & `zipalign -P 16`: `[OK]` (2 native `.so` in both flavors)
- Per-flavor permission allowlist: `[OK]` (`offline` allows base permissions only and rejects `SYSTEM_ALERT_WINDOW` / `RECEIVE_BOOT_COMPLETED`; `extended` allows base + `INTERNET`, `ACCESS_NETWORK_STATE`, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `SYSTEM_ALERT_WINDOW`; forbidden permissions absent in both)
- R8 Config Analyzer: `r8-config-analyzer-offlineRelease.html` & `r8-config-analyzer-extendedRelease.html` generated
- Signed release APKs (`v0.9.0`, `versionCode 9`, `com.mutlu.launcher` / `com.mutlu.launcher.extended`): `4,694,439 B` offline / `5,147,806 B` extended; `apksigner` v2 verified with certificate SHA-256 `9A:DF:78:6F:8C:3D:5C:EE:6C:18:42:C8:2D:E2:7C:07:85:03:22:EF:35:64:17:05:83:36:44:10:50:BE:9E:E1`
- On-device `TOTAL PSS`, `Anonymous RSS + Swap`, cold startup `Displayed`, Baseline Profile: PENDING

## Phase 3 (`extended-flavor-connected-mcp`, 2026-12-28)
- `offline` preview APK (`com.mutlu.launcher.preview`): `4,694,447 B` (`4.48 MiB`) | `classes.dex`: `3,226,740 B` | `liblauncher_core.so`: `1,019,888 B`
- `extended` preview APK (`com.mutlu.launcher.extended.preview`): `5,081,294 B` (`4.85 MiB`) | `classes.dex`: `3,565,528 B` | `liblauncher_core.so`: `1,019,888 B`
- 500-app cached search (debug): `p50 = 380 us`, `p95 = 2,131 us` (prior baseline; re-benchmark on device pending)
- Rust tests: `55 passed (2 ignored)` | `cargo deny`: passed (0 errors; `syn` duplicate warning)
- Kotlin tests: `offlineDebug 54/54`, `extendedDebug 66/66` | Lint: `offlineDebug 0 errors / 13 warnings`, `extendedDebug 0 errors / 24 warnings` (`0 MissingTranslation` in both)
- 16 KB ELF alignment & `zipalign -P 16`: `[OK]` (2 native `.so` in both flavors) | Per-flavor permission allowlist: `[OK]` (`offline` rejects `extended` APK)
- R8 Config Analyzer: `r8-config-analyzer-offlineRelease.html` & `r8-config-analyzer-extendedRelease.html` generated
- On-device `TOTAL PSS`, `Anonymous RSS + Swap`, cold startup `Displayed`, Baseline Profile: PENDING
