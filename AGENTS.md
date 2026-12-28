# Mutlu Launcher — Workspace Rules

## Source Layout
- `core/` — Rust 2024 core (`postcard`, atomic storage, backup/migrations, search, `CoreTxCoordinator`)
- `app/src/main/kotlin/com/hafif/launcher/` — Thin Jetpack Compose (Material 3) shell (`bridge/RustCore.kt`, `ui/home/`, `ui/settings/`, `ui/components/`)
- `baselineprofile/` — Baseline Profile module
- `scripts/release-report.sh` — APK & alignment verification script

## Contract Documents (Read Before Changing)
- `PROTOCOL.md` — Rust core ↔ Android bridge protocol
- `BACKUP_FORMAT.md` — `.lcfg` v2, `CRC-32`, frozen `v1 -> v2 -> v3` migrations, atomic rollback
- `PERMISSIONS.md` — Permission allowlist (strictly enforced)
- `BASELINE.md` — API 29–37 (`targetSdk 37`) matrix and benchmarks
- `RELEASE_CHECKLIST.md` — Release verification steps

## Non-Negotiable Invariants
- Never request `INTERNET`, `QUERY_ALL_PACKAGES`, `READ_MEDIA_IMAGES`, `REQUEST_INSTALL_PACKAGES`, or `CAMERA`.
- Do not break `v1`/`v2`/`v3` backup compatibility, `CRC-32` / 8 MiB streaming cap, or golden-byte fixtures.
- Put state, persistence, backup, and search logic in `core/`; keep `app/` Compose files thin.
- For schema/migration, permission, or `RustCore.kt` bridge changes, plan with `/openspec-propose` first.
- Do not introduce root/Magisk QuickSwitch Recents workarounds.

## Verification Commands
- Rust core:
  `(cd core && cargo fmt --all -- --check && cargo clippy --all-targets -- -D warnings && cargo test --locked)`
- Rust dependency policy:
  `cargo deny --config core/deny.toml --manifest-path core/Cargo.toml --locked check advisories bans licenses sources`
- Android build/tests/lint/R8:
  `./gradlew :app:assemblePreview -PrustReleaseAbis=arm64-v8a testDebugUnitTest lintDebug :app:analyzeReleaseR8Config`
- APK report (16 KB ELF / `zipalign -P 16` check):
  `./scripts/release-report.sh app/build/outputs/apk/preview/app-preview.apk`
- Do not leave continuous `logcat` or watch commands running as background tasks in `agy`.

## Auto-Workflow (Default When Not Specified)
- Broad codebase/symbol/permission searches: delegate to the `mutlu-scanner` subagent (`flash_lite`) before reading many files yourself.
- Bugs, crashes, or regressions: follow the `diagnosing-bugs` discipline (reproduce with a failing check before editing).
- New Rust/core logic: apply `tdd` + `rust-patterns` + `rust-testing`; for UI/Kotlin changes apply `android-clean-architecture` + `kotlin-coroutines-flows`.
- After every code change: automatically run the matching Verification Commands above and do a `code-review` pass on `git diff` before reporting done.
- Only stop and ask me before: schema/migration/`PERMISSIONS.md`/`RustCore.kt` contract changes, new dependencies, deleting files, `git commit`/`push`, or anything outside allowlist.
