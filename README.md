# Mutlu Launcher

[![CI](https://github.com/hypf1xy/mutlu/actions/workflows/ci.yml/badge.svg)](https://github.com/hypf1xy/mutlu/actions/workflows/ci.yml)
[![License: GPL-3.0-or-later](https://img.shields.io/badge/License-GPL--3.0--or--later-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-10%2B%20(targetSdk%2037)-3DDC84.svg)](BASELINE.md)
[![Offline](https://img.shields.io/badge/Network-No%20INTERNET-0F766E.svg)](PERMISSIONS.md)

**A lightweight Android home screen launcher built from scratch with Rust 2024 and Jetpack Compose (Material 3).**

Two editions ship from the same codebase:
- **Offline (`offline`, default, `com.mutlu.launcher`):** zero `INTERNET` permission, fully local.
- **Extended (`extended`, opt-in, `com.mutlu.launcher.extended`):** adds opt-in GitHub update checks, Open-Meteo weather, media controls, loopback-only MCP, and system-wide overlays. All connected/overlay features are off by default.

*Türkçe özet:* **Mutlu**, varsayılan `offline` sürümde sıfır `INTERNET` izni ile tamamen çevrimdışı çalışan; durumu ve aramayı **Rust 2024 (`postcard`)** çekirdeğinde, arayüzü ise ince bir **Jetpack Compose (Material 3)** kabuğunda yürüten hafif bir Android ana ekran (launcher) uygulamasıdır. İsteğe bağlı `extended` sürümü bağlantılı özellikleri ve sistem kaplamalarını açık onayla sunar.

---

## Install / Kurulum
1. Download the latest APK for **`arm64-v8a`** (Android 10+ / API 29+) from [GitHub Releases](https://github.com/hypf1xy/mutlu/releases): `Mutlu-v0.9.0-arm64-v8a.apk` for `offline`, or `Mutlu-Extended-v0.9.0-arm64-v8a.apk` for `extended`.
2. Install the APK and open **Mutlu** → tap **"Set as default home"** (*Varsayılan ana ekran yap*) or choose it in Android's **Default Home app** settings.
3. **Upgrading from debug-signed `v0.8.0-preview`:** Release-signed builds cannot be installed directly over the debug-signed `v0.8.0-preview` package (`com.mutlu.launcher.preview` vs `com.mutlu.launcher`). Export a `.lcfg` v2 backup first, install the new build, and import your `.lcfg` file.
4. Always verify the APK `SHA-256` against `SHA256SUMS.txt` attached to each release.

## Privacy & Permissions / Gizlilik ve İzinler
The default `offline` edition never requests `INTERNET`. Both editions never request `QUERY_ALL_PACKAGES`, `READ_MEDIA_IMAGES`, `REQUEST_INSTALL_PACKAGES`, `CAMERA`, or location permissions. The opt-in `extended` edition adds only the permissions listed in [`PERMISSIONS.md`](PERMISSIONS.md) (including `INTERNET`, foreground services, and opt-in `SYSTEM_ALERT_WINDOW` for system overlays).

| Permission / Service | Purpose | Required? | Data / Content Read |
| :--- | :--- | :--- | :--- |
| `EXPAND_STATUS_BAR` | Optional swipe-down notification shade gesture | No | None |
| `ACCESS_HIDDEN_PROFILES` | Private Space profile listing & lock toggle (Android 15+) | No | Profile lock state only |
| `SET_WALLPAPER` | Built-in photo crop & AMOLED/gradient wallpaper setter | No | Uses Android Photo Picker (zero storage permission) |
| `NotificationDotService` | Optional icon notification dots / counts (`Off / Dot / Count`) | Opt-in | Package name & count only; **never reads titles or text** |
| `LockAccessibilityService` | Optional home double-tap screen lock | Opt-in | Zero screen content read; zero data collected |

See [`PERMISSIONS.md`](PERMISSIONS.md) for the full allowlist policy.

## Features
- **Crash-safe Rust core (`postcard`):** Atomic writes, `.bak` recovery, `CRC-32` integrity checks, timestamped preservation of corrupt or newer-schema files, frozen `v1 -> v2 -> v3` migrations, golden-byte cross-language fixtures, and serialized `Mutex` transactions (`CoreTxCoordinator`).
- **Fast search & offline tools:** Cached index (`500` apps: `p50 = 0.38 ms`, `p95 = 2.13 ms` in **debug** Rust core benchmark), diacritic folding, acronyms, typo tolerance, arithmetic calculator, percentage expressions (`2500 * %18`, `1000 + %18`, `1000 - %20`), unit converter (`50 km mi`, `100 c f`, `2.5 kg lb`, `2 gb mb`), inline App Shortcuts, and Settings jump chips.
- **Folder Studio:** `2x2` / `3x3` / Cover modes, custom shape/color/opacity, `3-5` open columns, sorting, multi-app editor, in-folder search, and auto-dissolve.
- **Drawer & ergonomics:** Custom color tags, offline `ApplicationInfo.category` suggestions, optional one-handed bottom-aligned mode, and fast alphabetical index rail.
- **Widgets & shortcuts:** Browser "Add to home screen" (`CONFIRM_PIN_SHORTCUT` / `CONFIRM_PIN_APPWIDGET`), Widget Stacks (`beyondViewportPageCount = 0`), Layout Lock, density-aware widget span calculation, and missing-widget recovery cards.
- **Large screens & Android 15–17:** Adaptive dual-pane Settings (`sw >= 600dp`, `material3-adaptive:1.3.0`), Private Space support (API 35+), and 16 KB ELF page alignment (`arm64-v8a`, `zipalign -P 16`).
- **Full local backup (`.lcfg` v2):** Layout + preferences with `CRC-32`, 8 MiB streaming size cap, backward-compatible with `v1/v2/v3` backups, automatic atomic rollback on failed restore, and missing app/widget report.

## Known Limitations
- On Android, third-party launchers are restricted by the OS from owning the system Recents / Quickstep transition animations (root/Magisk QuickSwitch is explicitly out of scope).
- On-device benchmarks and Android version test matrix are tracked in [`BASELINE.md`](BASELINE.md). Screenshots will be added during the on-device field testing phase.

## Build
Requires JDK 17, Android SDK API 37.1, Build Tools 37.0.0, NDK r30 (`30.0.16248370`), Rust `1.101.0`, `cargo-ndk 4.1.2`, and `cargo-deny 0.22.3`.
```bash
(cd core && cargo fmt --all -- --check && cargo clippy --all-targets -- -D warnings && cargo test --locked)
cargo deny --config core/deny.toml --manifest-path core/Cargo.toml --locked check advisories bans licenses sources
./gradlew :app:assemblePreview -PrustReleaseAbis=arm64-v8a testDebugUnitTest lintDebug :app:analyzeReleaseR8Config
./scripts/release-report.sh app/build/outputs/apk/preview/app-preview.apk
```

## License
Licensed under **[GNU GPL v3.0 or later (`GPL-3.0-or-later`)](LICENSE)**. See [`PERMISSIONS.md`](PERMISSIONS.md), [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md), [`SECURITY.md`](SECURITY.md), and [`CONTRIBUTING.md`](CONTRIBUTING.md).
