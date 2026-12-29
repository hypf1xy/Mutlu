# Release Checklist

## Automated Gates (both `offline` and `extended`)
- [ ] Rust core: `(cd core && cargo fmt --all -- --check && cargo clippy --all-targets -- -D warnings && cargo test --locked)`
- [ ] Rust dependency policy: `cargo deny --config core/deny.toml --manifest-path core/Cargo.toml --locked check advisories bans licenses sources`
- [ ] Android both flavors: `./gradlew :app:assembleOfflinePreview :app:assembleExtendedPreview -PrustReleaseAbis=arm64-v8a testOfflineDebugUnitTest testExtendedDebugUnitTest lintOfflineDebug lintExtendedDebug :app:analyzeOfflineReleaseR8Config :app:analyzeExtendedReleaseR8Config`
- [ ] APK report + allowlist + 16 KB ELF checks (both flavors):
  - [ ] `./scripts/release-report.sh --flavor offline app/build/outputs/apk/offline/preview/app-offline-preview.apk`
  - [ ] `./scripts/release-report.sh --flavor extended app/build/outputs/apk/extended/preview/app-extended-preview.apk`
- [ ] OpenSpec changelog validation: `openspec validate extended-system-overlays-2027 --strict`
- [ ] `git diff` review complete; `animation.md` and `task_prompt.md` remain untracked.

## System-Overlay Permission, Consent, and Isolation (`extended` only)
- [ ] `extended` manifest lists `SYSTEM_ALERT_WINDOW` and explicit `RECEIVE_BOOT_COMPLETED`; `offline` merged manifest contains neither.
- [ ] `extended` allowlist accepts `SYSTEM_ALERT_WINDOW` / `RECEIVE_BOOT_COMPLETED`; `offline` report rejects both; both reject `QUERY_ALL_PACKAGES`, `READ_MEDIA_IMAGES`, `REQUEST_INSTALL_PACKAGES`, `CAMERA`, and location permissions.
- [ ] Fresh install: all three overlay toggles default OFF; no overlay consent dialog appears until the user enables a toggle.
- [ ] First enable without consent shows the consent dialog; Cancel persists nothing; Agree opens/redirects to overlay permission when missing.
- [ ] Missing or revoked `SYSTEM_ALERT_WINDOW` shows permission-required status, starts no overlay window, and stops/removes active overlays without crashing while preserving desired toggles.
- [ ] Enabling overlays with consent + permission starts one `specialUse` foreground service with a persistent notification summarizing active surfaces and a Stop action; turning off the last toggle stops the service and removes the notification.
- [ ] Notification Stop action removes every window immediately, stops the service, and resets all overlay toggles to OFF.
- [ ] Notification titles/text and screen content are never read; notification bubble/badge uses package counts only, and media strip appears only when Media Player + Notification Access are enabled.

## Manual On-Device Overlay Checks (`extended`, when device available)
- [ ] Dynamic Island renders top-center above other apps with date/time, battery, torch state, and count-only badge; expands quick actions safely; non-focusable and underlying app touches outside controls still work.
- [ ] Assistive Touch drags and snaps to nearest edge, persists edge/Y position across service restart and reboot, and routes Search, Control Panel, Notifications, Torch, Lock, and Restart gracefully (unavailable Lock/Torch shown as status without crash).
- [ ] Count-only bubble hides immediately on zero counts or revoked Notification Access, updates counts without content, and launches the matching app from catalog without `QUERY_ALL_PACKAGES`.
- [ ] Reboot with at least one toggle ON + permission granted restores enabled overlays and saved positions with the foreground notification; reboot with permission revoked starts no window and shows permission-required on settings.
- [ ] `offline` Settings exposes no system overlay toggle, consent dialog, service, or overlay permission.

## Device, UI, and Release Hardening
- [ ] On-device verification: TalkBack, font scales `1.0x-2.0x`, rotation, tablet (`sw >= 600dp`), process death, Private Space, widgets, backup rollback.
- [ ] Baseline Profile / cold startup / PSS measurements recorded in `BASELINE.md` (or explicitly marked PENDING).
- [ ] Production signing: hybrid APK Signature Scheme v3.2 (`JDK 24+ keytool`, `Build Tools 37.0.0+ apksigner`, fresh classical key + `ML-DSA-65/87`, zipalign `-P 16` before signing).
