use crate::error::CoreError;
use crate::model::{LauncherState, SCHEMA_VERSION, decode_and_migrate_state};
use crate::storage::crc32;

const fn parse_u32_or(raw: Option<&str>, fallback: u32) -> u32 {
    let Some(s) = raw else {
        return fallback;
    };
    let bytes = s.as_bytes();
    if bytes.is_empty() {
        return fallback;
    }
    let mut acc: u32 = 0;
    let mut i = 0;
    while i < bytes.len() {
        let b = bytes[i];
        if !b.is_ascii_digit() {
            return fallback;
        }
        let digit = (b - b'0') as u32;
        let Some(mul) = acc.checked_mul(10) else {
            return fallback;
        };
        let Some(next) = mul.checked_add(digit) else {
            return fallback;
        };
        acc = next;
        i += 1;
    }
    acc
}

const BACKUP_MAGIC: &[u8; 4] = b"HLCB";
const BACKUP_FORMAT_V1: u16 = 1;
const BACKUP_FORMAT_V2: u16 = 2;
/// Gradle `defaultConfig.versionCode` ile hizalanan guncel launcher surum kodu.
/// `MUTLU_VERSION_CODE` ortam degiskeninden okunur; bagimsiz `cargo` testlerinde 8'dir.
const CURRENT_LAUNCHER_VERSION_CODE: u32 = parse_u32_or(option_env!("MUTLU_VERSION_CODE"), 8);
/// Mevcut `.lcfg` v2 yedek bicimini okuyabilen en dusuk launcher surum kodu.
const MIN_BACKUP_READER_VERSION: u32 = 1;
const HEADER_V1_LEN: usize = 18; // magic(4) + fmt_ver(2) + schema_ver(4) + payload_len(4) + crc32(4)
const HEADER_V2_LEN: usize = 22; // + min_launcher_ver(4)
const MAX_BACKUP_BYTES: usize = 8 * 1024 * 1024;
const MAX_PREFS_BYTES: usize = 256 * 1024;

pub(crate) fn encode_backup_with_version(
    schema_version: u32,
    payload: &[u8],
) -> Result<Vec<u8>, CoreError> {
    if payload.len() > MAX_BACKUP_BYTES {
        return Err(CoreError::PayloadTooLarge);
    }
    let payload_len = u32::try_from(payload.len()).map_err(|_| CoreError::PayloadTooLarge)?;
    let checksum = crc32(payload);

    let mut out = Vec::with_capacity(HEADER_V1_LEN + payload.len());
    out.extend_from_slice(BACKUP_MAGIC);
    out.extend_from_slice(&BACKUP_FORMAT_V1.to_le_bytes());
    out.extend_from_slice(&schema_version.to_le_bytes());
    out.extend_from_slice(&payload_len.to_le_bytes());
    out.extend_from_slice(&checksum.to_le_bytes());
    out.extend_from_slice(payload);
    Ok(out)
}

pub fn export_backup(state: &LauncherState) -> Result<Vec<u8>, CoreError> {
    let payload = postcard::to_allocvec(state)?;
    encode_backup_with_version(SCHEMA_VERSION, &payload)
}

/// Tam .lcfg v2 paketi: duzen + UiPreferences + format surumu + min launcher surumu + CRC-32.
/// Not: CRC-32 yalniz bozulma tespiti icindir; kriptografik imza degildir.
#[optimize(size)]
pub fn export_backup_full(
    state: &LauncherState,
    ui_prefs_blob: &str,
) -> Result<Vec<u8>, CoreError> {
    let state_bytes = postcard::to_allocvec(state)?;
    let prefs_bytes = ui_prefs_blob.as_bytes();
    if prefs_bytes.len() > MAX_PREFS_BYTES {
        return Err(CoreError::PayloadTooLarge);
    }
    let state_len = u32::try_from(state_bytes.len()).map_err(|_| CoreError::PayloadTooLarge)?;
    let prefs_len = u32::try_from(prefs_bytes.len()).map_err(|_| CoreError::PayloadTooLarge)?;

    let mut payload = Vec::with_capacity(8 + state_bytes.len() + prefs_bytes.len());
    payload.extend_from_slice(&state_len.to_le_bytes());
    payload.extend_from_slice(&state_bytes);
    payload.extend_from_slice(&prefs_len.to_le_bytes());
    payload.extend_from_slice(prefs_bytes);

    if payload.len() > MAX_BACKUP_BYTES {
        return Err(CoreError::PayloadTooLarge);
    }
    let payload_len = u32::try_from(payload.len()).map_err(|_| CoreError::PayloadTooLarge)?;
    let checksum = crc32(&payload);

    let mut out = Vec::with_capacity(HEADER_V2_LEN + payload.len());
    out.extend_from_slice(BACKUP_MAGIC);
    out.extend_from_slice(&BACKUP_FORMAT_V2.to_le_bytes());
    out.extend_from_slice(&SCHEMA_VERSION.to_le_bytes());
    out.extend_from_slice(&MIN_BACKUP_READER_VERSION.to_le_bytes());
    out.extend_from_slice(&payload_len.to_le_bytes());
    out.extend_from_slice(&checksum.to_le_bytes());
    out.extend_from_slice(&payload);
    Ok(out)
}

#[optimize(size)]
pub fn import_backup_full(bytes: &[u8]) -> Result<(LauncherState, Option<String>), CoreError> {
    if bytes.len() < HEADER_V1_LEN || bytes.len() > HEADER_V2_LEN + MAX_BACKUP_BYTES {
        return Err(CoreError::BackupInvalid("yedek boyutu gecersiz".to_owned()));
    }
    if &bytes[0..4] != BACKUP_MAGIC {
        return Err(CoreError::BackupInvalid(
            "gecersiz .lcfg dosya basligi".to_owned(),
        ));
    }
    let fmt_ver = u16::from_le_bytes([bytes[4], bytes[5]]);
    match fmt_ver {
        BACKUP_FORMAT_V1 => {
            let state = import_backup(bytes)?;
            Ok((state, None))
        }
        BACKUP_FORMAT_V2 => {
            if bytes.len() < HEADER_V2_LEN {
                return Err(CoreError::BackupInvalid("v2 basligi eksik".to_owned()));
            }
            let schema_ver = u32::from_le_bytes([bytes[6], bytes[7], bytes[8], bytes[9]]);
            let min_launcher_ver = u32::from_le_bytes([bytes[10], bytes[11], bytes[12], bytes[13]]);
            let payload_len =
                u32::from_le_bytes([bytes[14], bytes[15], bytes[16], bytes[17]]) as usize;
            let stored_crc = u32::from_le_bytes([bytes[18], bytes[19], bytes[20], bytes[21]]);

            if min_launcher_ver > CURRENT_LAUNCHER_VERSION_CODE {
                return Err(CoreError::BackupInvalid(format!(
                    "bu yedek daha yeni bir launcher surumu gerektiriyor: {min_launcher_ver}"
                )));
            }
            let payload = &bytes[HEADER_V2_LEN..];
            if payload.len() != payload_len {
                return Err(CoreError::BackupInvalid(
                    "yedek uzunlugu baslikla uyusmuyor".to_owned(),
                ));
            }
            if crc32(payload) != stored_crc {
                return Err(CoreError::BackupInvalid(
                    "yedek checksum (CRC-32) bozuk".to_owned(),
                ));
            }
            if schema_ver > SCHEMA_VERSION {
                return Err(CoreError::NewerSchema(schema_ver));
            }
            if payload.len() < 8 {
                return Err(CoreError::BackupInvalid("v2 icerigi kesik".to_owned()));
            }
            let state_len =
                u32::from_le_bytes([payload[0], payload[1], payload[2], payload[3]]) as usize;
            let state_end = 4usize
                .checked_add(state_len)
                .ok_or_else(|| CoreError::BackupInvalid("gecersiz durum uzunlugu".to_owned()))?;
            let prefs_len_end = state_end
                .checked_add(4)
                .ok_or_else(|| CoreError::BackupInvalid("gecersiz tercih uzunlugu".to_owned()))?;
            if prefs_len_end > payload.len() {
                return Err(CoreError::BackupInvalid("v2 durum bolumu kesik".to_owned()));
            }
            let prefs_len = u32::from_le_bytes([
                payload[state_end],
                payload[state_end + 1],
                payload[state_end + 2],
                payload[state_end + 3],
            ]) as usize;
            let total_end = prefs_len_end
                .checked_add(prefs_len)
                .ok_or_else(|| CoreError::BackupInvalid("gecersiz tercih boyutu".to_owned()))?;
            if prefs_len > MAX_PREFS_BYTES || total_end != payload.len() {
                return Err(CoreError::BackupInvalid(
                    "v2 tercih bolumu uyumsuz".to_owned(),
                ));
            }
            let state = decode_and_migrate_state(schema_ver, &payload[4..state_end])?;
            let prefs_str = std::str::from_utf8(&payload[prefs_len_end..total_end])
                .map_err(|_| CoreError::BackupInvalid("v2 tercih UTF-8 bozuk".to_owned()))?
                .to_owned();
            Ok((state, Some(prefs_str)))
        }
        other => Err(CoreError::BackupInvalid(format!(
            "desteklenmeyen yedek surumu: {other}"
        ))),
    }
}

#[optimize(size)]
pub fn import_backup(bytes: &[u8]) -> Result<LauncherState, CoreError> {
    if bytes.len() < HEADER_V1_LEN || bytes.len() > HEADER_V1_LEN + MAX_BACKUP_BYTES {
        return Err(CoreError::BackupInvalid("yedek boyutu gecersiz".to_owned()));
    }
    if &bytes[0..4] != BACKUP_MAGIC {
        return Err(CoreError::BackupInvalid(
            "gecersiz .lcfg dosya basligi".to_owned(),
        ));
    }
    let fmt_ver = u16::from_le_bytes([bytes[4], bytes[5]]);
    if fmt_ver != BACKUP_FORMAT_V1 {
        return Err(CoreError::BackupInvalid(format!(
            "desteklenmeyen yedek surumu: {fmt_ver}"
        )));
    }
    let schema_ver = u32::from_le_bytes([bytes[6], bytes[7], bytes[8], bytes[9]]);
    let payload_len = u32::from_le_bytes([bytes[10], bytes[11], bytes[12], bytes[13]]) as usize;
    let stored_crc = u32::from_le_bytes([bytes[14], bytes[15], bytes[16], bytes[17]]);

    let payload = &bytes[HEADER_V1_LEN..];
    if payload.len() != payload_len {
        return Err(CoreError::BackupInvalid(
            "yedek uzunlugu baslikla uyusmuyor".to_owned(),
        ));
    }
    if crc32(payload) != stored_crc {
        return Err(CoreError::BackupInvalid(
            "yedek checksum (CRC-32) bozuk".to_owned(),
        ));
    }
    if schema_ver > SCHEMA_VERSION {
        return Err(CoreError::NewerSchema(schema_ver));
    }

    decode_and_migrate_state(schema_ver, payload)
}

#[cfg(test)]
#[allow(clippy::unwrap_used, clippy::expect_used)]
mod tests {
    use super::*;
    use crate::schema_v1;

    #[test]
    fn backup_round_trip_and_tamper_detection() {
        let mut s = LauncherState::default();
        s.settings.icon_scale_percent = 115;
        s.dock_rows = 2;
        s.normalize_invariants();
        let bytes = export_backup(&s).unwrap();
        let restored = import_backup(&bytes).unwrap();
        assert_eq!(restored, s);

        let mut tampered = bytes.clone();
        let last = tampered.len() - 1;
        tampered[last] ^= 0x01;
        assert!(import_backup(&tampered).is_err());

        let future = encode_backup_with_version(99, b"future").unwrap();
        assert!(matches!(
            import_backup(&future),
            Err(CoreError::NewerSchema(99))
        ));
    }

    #[test]
    fn full_v2_backup_round_trip_and_rejections() {
        let mut s = LauncherState::default();
        s.settings.layout_locked = true;
        let prefs = "drawer_bottom_aligned=Boolean:true
dock_style=String:dark";
        let bytes = export_backup_full(&s, prefs).unwrap();
        let (restored, restored_prefs) = import_backup_full(&bytes).unwrap();
        assert_eq!(restored, s);
        assert_eq!(restored_prefs.as_deref(), Some(prefs));

        // Corrupt CRC rejected
        let mut bad = bytes.clone();
        let last = bad.len() - 1;
        bad[last] ^= 0x80;
        assert!(import_backup_full(&bad).is_err());

        // Truncated rejected
        assert!(import_backup_full(&bytes[..bytes.len() - 3]).is_err());

        // Higher min_launcher_version rejected
        let mut newer_app = bytes.clone();
        newer_app[10..14].copy_from_slice(&99u32.to_le_bytes());
        assert!(import_backup_full(&newer_app).is_err());

        // Legacy v1 still loads cleanly with None prefs
        let v1_bytes = export_backup(&s).unwrap();
        let (r1, p1) = import_backup_full(&v1_bytes).unwrap();
        assert_eq!(r1, s);
        assert!(p1.is_none());
    }

    #[test]
    fn v1_lcfg_backup_migrates_to_v2_cleanly() {
        let old = schema_v1::LauncherStateV1 {
            schema_version: 1,
            grid: schema_v1::GridConfigV1 {
                columns: 4,
                rows: 5,
                dock_slots: 5,
            },
            settings: schema_v1::LauncherSettingsV1 {
                icon_scale_percent: 110,
                ..Default::default()
            },
            apps: Vec::new(),
            home_items: Vec::new(),
            dock_items: vec![None; 5],
            usage: Vec::new(),
            next_id: 9,
        };
        let payload = postcard::to_allocvec(&old).unwrap();
        let bytes = encode_backup_with_version(1, &payload).unwrap();

        let restored = import_backup(&bytes).unwrap();
        assert_eq!(restored.schema_version, SCHEMA_VERSION);
        assert_eq!(restored.grid.dock_slots, 5);
        assert_eq!(restored.settings.icon_scale_percent, 110);
        assert_eq!(restored.dock_items.len(), 5);
        assert_eq!(restored.dock_rows, 1);
    }

    #[test]
    fn v4_lcfg_v2_backup_round_trip_with_theme_studio_and_builtin_widget() {
        let mut s = LauncherState::default();
        s.settings.workspace_mode = crate::model::WorkspaceMode::HomeOnly;
        s.settings.accent_palette = crate::model::AccentPalette::Rose;
        s.settings.dock_style = crate::model::DockStyle::Pill;
        s.settings.app_locale = "tr".to_owned();
        let item_id = s.alloc_id();
        let bw_id = s.alloc_id();
        s.home_items.push(crate::model::HomeItem {
            id: item_id,
            pos: crate::model::GridPos {
                page: 0,
                col: 0,
                row: 0,
                span_x: 2,
                span_y: 1,
            },
            kind: crate::model::HomeItemKind::BuiltinWidget(crate::model::BuiltinWidgetItem {
                id: bw_id,
                kind: crate::model::BuiltinWidgetKind::QuickNote,
                style: crate::model::BuiltinWidgetStyle::Glass,
                label: "Note".to_owned(),
                note: "Backup ok".to_owned(),
                target_epoch_ms: None,
            }),
        });
        s.normalize_invariants();

        let prefs = "core_v4_prefs_seeded=Boolean:true";
        let bytes = export_backup_full(&s, prefs).unwrap();
        assert_eq!(
            u32::from_le_bytes([bytes[6], bytes[7], bytes[8], bytes[9]]),
            4
        );
        let (restored, restored_prefs) = import_backup_full(&bytes).unwrap();
        assert_eq!(restored, s);
        assert_eq!(restored_prefs.as_deref(), Some(prefs));

        let mut flipped = bytes.clone();
        let last = flipped.len() - 1;
        flipped[last] ^= 0x04;
        assert!(import_backup_full(&flipped).is_err());
    }
}
