# Metrics Log (`v0.8.0-preview`, `arm64-v8a`, `core schema v4`)
- Preview APK: `4,694,447 B` (`4.48 MiB`) | `classes.dex`: `3,224,300 B` | `liblauncher_core.so`: `1,019,888 B`
- 500-app cached search (debug): `p50 = 380 us`, `p95 = 2,131 us` (prior baseline; re-benchmark on device pending)
- Rust tests: `55 passed (2 ignored)` | Kotlin tests: `54/54` | `lintDebug`: `0 errors, 13 warnings` (`0 MissingTranslation`)
- 16 KB ELF alignment & `zipalign -P 16`: `[OK]` (2 native `.so`) | Permission allowlist: `[OK]`
- On-device `TOTAL PSS`, `Anonymous RSS + Swap`, cold startup `Displayed`, Baseline Profile: PENDING
