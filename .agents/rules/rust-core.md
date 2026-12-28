---
trigger: glob
globs: "**/core/**, BACKUP_FORMAT.md, PROTOCOL.md"
description: "Mutlu Rust 2024 core invariants (postcard, migrations, atomic storage)"
---
- Keep `postcard` wire formats and frozen `v1 -> v2 -> v3` migrations backward-compatible; never mutate historical golden-byte fixtures to make a failing test pass.
- Preserve atomic writes, `.bak` recovery, `CRC-32` checks, 8 MiB streaming cap, and `CoreTxCoordinator` locking.
- Keep `core/src/backup.rs`, `core/src/storage.rs`, and `core/src/settings_search.rs` changes covered by unit tests.
- Run `(cd core && cargo fmt --all -- --check && cargo clippy --all-targets -- -D warnings && cargo test --locked)` after edits.
