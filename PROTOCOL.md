# IPC & Storage Contract
- `SCHEMA_VERSION = 3` (`v1 -> v2 -> v3 -> live`), `IPC_PROTOCOL_VERSION = 1`, `postcard 1.2.0` (trailing bytes rejected).
- State (`HLCF`): `12 B` header (`magic + schema_ver + crc32`).
- Backup (`HLCB`): v1 `18 B`, v2 `22 B` (`+ min_launcher_ver`, state + Base64 `UiPreferences`).
- `CoreCommand`: `0..28` frozen, `29..31` Folder Studio, `32..33` Widget Stack, `34..35` Full Backup v2.
