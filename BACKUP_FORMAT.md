# `.lcfg` Backup Format
- `HLCB v1` (`18 B` header): legacy layout-only backup (`v1/v2/v3/v4` schemas).
- `HLCB v2` (`22 B` header): layout + `min_launcher_ver` + Base64 `UiPreferences` + IEEE `CRC-32` (corruption check only, `8 MiB` streaming cap, `v1/v2/v3/v4` schemas).
- Restore captures an automatic rollback snapshot and reports missing apps/widgets.
