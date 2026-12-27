# Contributing
Mutlu is licensed under `GPL-3.0-or-later`. Run before opening a PR:
- `(cd core && cargo fmt --check && cargo clippy --all-targets -- -D warnings && cargo test --locked)`
- `cargo deny --manifest-path core/Cargo.toml check advisories bans licenses sources`
- `./gradlew :app:assemblePreview -PrustReleaseAbis=arm64-v8a testDebugUnitTest lintDebug :app:analyzeReleaseR8Config`
- `./scripts/release-report.sh app/build/outputs/apk/preview/app-preview.apk`
Do not add `INTERNET`, `QUERY_ALL_PACKAGES`, `READ_MEDIA_IMAGES`, or `CAMERA`, and keep frozen `schema_v1..v3` modules unchanged.
