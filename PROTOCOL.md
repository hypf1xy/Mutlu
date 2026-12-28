# IPC & Storage Contract
- `SCHEMA_VERSION = 4` (`v1 -> v2 -> v3 -> v4 -> live`), `IPC_PROTOCOL_VERSION = 1`, `postcard 1.2.0` (trailing bytes rejected).
- State (`HLCF`): `12 B` header (`magic + schema_ver + crc32`, `8 MiB` cap).
- Backup (`HLCB`): v1 `18 B`, v2 `22 B` (`+ min_launcher_ver`, state + Base64 `UiPreferences`, `8 MiB` cap, schemas `1..=4`).
- `HomeItemKind`: `0..4` frozen, `5` `BuiltinWidget`.
- `SettingsRouteId`: `0..7` frozen, `8` `ThemeStudio`.
- `CoreCommand`: `0..28` frozen, `29..31` Folder Studio, `32..33` Widget Stack, `34..35` Full Backup v2, `36` `SetWorkspaceMode`, `37` `SetAtAGlanceConfig`, `38` `PlaceBuiltinWidget`, `39` `UpdateBuiltinWidget`, `40` `ReorderPages`, `41` `DeletePageWithRelocate`, `42` `SetAppLocale`.
