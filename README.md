# Mutlu

[![License: GPL-3.0-or-later](https://img.shields.io/badge/License-GPL--3.0--or--later-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-10--17-3DDC84.svg)](PERMISSIONS.md)
[![Offline](https://img.shields.io/badge/Network-No%20INTERNET-0F766E.svg)](PERMISSIONS.md)

**A lightweight, fully offline Android home screen launcher built from scratch with Rust 2024 and Jetpack Compose (Material 3).**

No ads. No trackers. No analytics. No `INTERNET` permission.

## Features
- **Offline & private:** Zero `INTERNET`, `QUERY_ALL_PACKAGES`, `READ_MEDIA_IMAGES`, or `CAMERA` permissions.
- **Crash-safe Rust core (`postcard`):** Atomic writes, `.bak` recovery, `CRC-32` integrity checks, timestamped preservation of corrupt or newer-schema files, frozen `v1 -> v2 -> v3` migrations, golden-byte cross-language fixtures, and serialized `Mutex` transactions.
- **Fast search & offline tools:** Cached index (`500` apps: `p50 = 0.38 ms`, `p95 = 2.13 ms` in debug), diacritic folding, acronyms, typo tolerance, arithmetic calculator, percentage expressions (`2500 * %18`, `1000 + %18`, `1000 - %20`), unit converter (`50 km mi`, `100 c f`, `2.5 kg lb`, `2 gb mb`), inline App Shortcuts, and Settings jump chips.
- **Folder Studio:** `2x2` / `3x3` / Cover modes, custom shape/color/opacity, `3-5` open columns, sorting, multi-app editor, in-folder search, and auto-dissolve.
- **Drawer & ergonomics:** Custom color tags, offline `ApplicationInfo.category` suggestions, optional one-handed bottom-aligned mode, and fast alphabetical index rail.
- **Widgets & shortcuts:** Browser "Add to home screen" (`CONFIRM_PIN_SHORTCUT` / `CONFIRM_PIN_APPWIDGET`), Widget Stacks (`beyondViewportPageCount = 0`), Layout Lock, and missing-widget recovery cards.
- **Large screens & Android 15-17:** Adaptive dual-pane Settings (`sw >= 600dp`, `material3-adaptive:1.3.0`), Private Space support (API 35+), optional numeric badges (`Off / Dot / Count`, zero content reading), and 16 KB ELF page alignment (`arm64-v8a`).
- **Full local backup (`.lcfg` v2):** Layout + preferences with `CRC-32`, backward-compatible with `v1/v2/v3` backups, automatic rollback on failed restore, and missing app/widget report.

## Metrics (`v0.8.0-preview`, `arm64-v8a`)
- Package ID: `com.mutlu.launcher` (`preview`: `.preview`)
- Preview APK: `4,158,318 B` (`3.97 MiB`) | `liblauncher_core.so`: `901,936 B` | 16 KB `zipalign -P 16` + `LOAD`: OK
- Tests: `46` Rust (`1` ignored fixture generator) + `22` Kotlin JVM | `lintDebug`: `0 errors, 18 warnings` | `cargo-deny`: OK
- On-device RAM, startup, and Baseline Profile benchmarks are tracked in [`BASELINE.md`](BASELINE.md).

## Build
Requires JDK 17, Android SDK API 37.1, Build Tools 37.0.0, NDK r30 (`30.0.16248370`), Rust 1.101.0, `cargo-ndk 4.1.2`, and `cargo-deny 0.22.3`.
```bash
(cd core && cargo fmt --check && cargo clippy --all-targets -- -D warnings && cargo test --locked)
cargo deny --manifest-path core/Cargo.toml check advisories bans licenses sources
./gradlew :app:assemblePreview -PrustReleaseAbis=arm64-v8a testDebugUnitTest lintDebug :app:analyzeReleaseR8Config
./scripts/release-report.sh app/build/outputs/apk/preview/app-preview.apk
```

## License
Licensed under **[GNU GPL v3.0 or later (`GPL-3.0-or-later`)](LICENSE)**. See [`PERMISSIONS.md`](PERMISSIONS.md), [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md), [`SECURITY.md`](SECURITY.md), and [`CONTRIBUTING.md`](CONTRIBUTING.md).
