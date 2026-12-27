# Release Checklist
- [ ] All Rust, `cargo-deny`, Gradle, lint, R8, and 16 KB `release-report.sh` gates green.
- [ ] On-device verification: TalkBack, font scales `1.0x-2.0x`, rotation, tablet (`sw >= 600dp`), process death, Private Space, widgets, backup rollback.
- [ ] Production signing: hybrid APK Signature Scheme v3.2 (`JDK 24+ keytool`, `Build Tools 37.0.0+ apksigner`, fresh classical key + `ML-DSA-65/87`, zipalign `-P 16` before signing).
