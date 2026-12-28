# Metrics Log (`v0.8.1-preview`, `arm64-v8a`, `core schema v4`)
- `offline` preview APK (`com.mutlu.launcher.preview`): `4,694,447 B` (`4.48 MiB`) | `classes.dex`: `3,226,740 B` | `liblauncher_core.so`: `1,019,888 B`
- `extended` preview APK (`com.mutlu.launcher.extended.preview`): `5,081,294 B` (`4.85 MiB`) | `classes.dex`: `3,565,528 B` | `liblauncher_core.so`: `1,019,888 B`
- 500-app cached search (debug): `p50 = 380 us`, `p95 = 2,131 us` (prior baseline; re-benchmark on device pending)
- Rust tests: `55 passed (2 ignored)` | `cargo deny`: passed (0 errors; `syn` duplicate warning)
- Kotlin tests: `offlineDebug 54/54`, `extendedDebug 66/66` | Lint: `offlineDebug 0 errors / 13 warnings`, `extendedDebug 0 errors / 24 warnings` (`0 MissingTranslation` in both)
- 16 KB ELF alignment & `zipalign -P 16`: `[OK]` (2 native `.so` in both flavors) | Per-flavor permission allowlist: `[OK]` (`offline` rejects `extended` APK)
- R8 Config Analyzer: `r8-config-analyzer-offlineRelease.html` & `r8-config-analyzer-extendedRelease.html` generated
- On-device `TOTAL PSS`, `Anonymous RSS + Swap`, cold startup `Displayed`, Baseline Profile: PENDING
