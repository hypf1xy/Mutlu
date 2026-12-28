use std::fs::{self, File};
use std::io::Write;
use std::path::{Path, PathBuf};
use std::time::{SystemTime, UNIX_EPOCH};

use crate::error::CoreError;
use crate::model::{LauncherState, RecoveryStatus, SCHEMA_VERSION, decode_and_migrate_state};

const STATE_MAGIC: &[u8; 4] = b"HLCF";
const HEADER_LEN: usize = 12; // magic(4) + schema_version(4) + crc32(4)
const MAX_STATE_BYTES: usize = 8 * 1024 * 1024;

/// Sifir bagimlilikli IEEE CRC-32 (storage ve backup modullerince paylasilir).
pub(crate) fn crc32(data: &[u8]) -> u32 {
    let mut crc: u32 = 0xFFFF_FFFF;
    for &byte in data {
        crc ^= u32::from(byte);
        for _ in 0..8 {
            let mask = (crc & 1).wrapping_neg();
            crc = (crc >> 1) ^ (0xEDB8_8320 & mask);
        }
    }
    !crc
}

fn backup_path(path: &Path) -> PathBuf {
    let mut s = path.as_os_str().to_os_string();
    s.push(".bak");
    PathBuf::from(s)
}

fn backup_tmp_path(path: &Path) -> PathBuf {
    let mut s = path.as_os_str().to_os_string();
    s.push(".bak.tmp");
    PathBuf::from(s)
}

fn tmp_path(path: &Path) -> PathBuf {
    let mut s = path.as_os_str().to_os_string();
    s.push(".tmp");
    PathBuf::from(s)
}

fn preserve_copy(path: &Path, tag: &str) {
    let ts = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis())
        .unwrap_or(0);
    for attempt in 0u32..100 {
        let mut s = path.as_os_str().to_os_string();
        if attempt == 0 {
            s.push(format!(".{tag}-{ts}.hlcf"));
        } else {
            s.push(format!(".{tag}-{ts}_{attempt}.hlcf"));
        }
        let candidate = PathBuf::from(s);
        if !candidate.exists() {
            if fs::copy(path, &candidate).is_ok()
                && let Ok(f) = File::open(&candidate)
            {
                let _ = f.sync_all();
            }
            return;
        }
    }
}

pub(crate) fn encode_frame_with_version(
    schema_version: u32,
    payload: &[u8],
) -> Result<Vec<u8>, CoreError> {
    if payload.len() > MAX_STATE_BYTES {
        return Err(CoreError::PayloadTooLarge);
    }
    let checksum = crc32(payload);
    let mut out = Vec::with_capacity(HEADER_LEN + payload.len());
    out.extend_from_slice(STATE_MAGIC);
    out.extend_from_slice(&schema_version.to_le_bytes());
    out.extend_from_slice(&checksum.to_le_bytes());
    out.extend_from_slice(payload);
    Ok(out)
}

fn encode_frame(state: &LauncherState) -> Result<Vec<u8>, CoreError> {
    let payload = postcard::to_allocvec(state)?;
    encode_frame_with_version(SCHEMA_VERSION, &payload)
}

pub(crate) fn decode_frame(bytes: &[u8]) -> Result<LauncherState, CoreError> {
    if bytes.len() < HEADER_LEN || bytes.len() > HEADER_LEN + MAX_STATE_BYTES {
        return Err(CoreError::CorruptState(
            "dosya uzunlugu gecersiz".to_owned(),
        ));
    }
    if &bytes[0..4] != STATE_MAGIC {
        return Err(CoreError::CorruptState(
            "sihirli baslik uyusmuyor".to_owned(),
        ));
    }
    let version = u32::from_le_bytes([bytes[4], bytes[5], bytes[6], bytes[7]]);
    let stored_crc = u32::from_le_bytes([bytes[8], bytes[9], bytes[10], bytes[11]]);
    let payload = &bytes[HEADER_LEN..];
    if crc32(payload) != stored_crc {
        return Err(CoreError::CorruptState(
            "CRC-32 dogrulamasi basarisiz".to_owned(),
        ));
    }
    if version > SCHEMA_VERSION {
        return Err(CoreError::NewerSchema(version));
    }
    decode_and_migrate_state(version, payload)
}

fn read_valid_file(path: &Path) -> Result<LauncherState, CoreError> {
    let bytes = fs::read(path)?;
    decode_frame(&bytes)
}

/// Atomik kayit: tmp yaz -> sync_all -> saglam mevcut dosyayi atomik .bak yap -> rename -> dizin sync_all.
#[optimize(size)]
pub fn save_atomic(path: &Path, state: &LauncherState) -> Result<(), CoreError> {
    if let Some(parent) = path.parent()
        && !parent.as_os_str().is_empty()
    {
        fs::create_dir_all(parent)?;
    }

    let bytes = encode_frame(state)?;
    let tmp = tmp_path(path);
    {
        let mut file = File::create(&tmp)?;
        file.write_all(&bytes)?;
        file.sync_all()?;
    }

    if path.exists() && read_valid_file(path).is_ok() {
        let bak = backup_path(path);
        let bak_tmp = backup_tmp_path(path);
        fs::copy(path, &bak_tmp)?;
        {
            let bak_file = File::open(&bak_tmp)?;
            bak_file.sync_all()?;
        }
        fs::rename(&bak_tmp, &bak)?;
    }

    fs::rename(&tmp, path)?;

    if let Some(parent) = path.parent()
        && !parent.as_os_str().is_empty()
        && let Ok(dir) = File::open(parent)
    {
        let _ = dir.sync_all();
    }

    Ok(())
}

/// Bozuk veya daha yeni surumlu dosyayi asla sessizce ezmez; zaman damgali kopya saklar.
#[optimize(size)]
pub fn load_with_recovery_detail(path: &Path) -> (LauncherState, RecoveryStatus, Option<u32>) {
    let primary_exists = path.exists();
    if primary_exists {
        match read_valid_file(path) {
            Ok(state) => return (state, RecoveryStatus::Clean, None),
            Err(CoreError::NewerSchema(ver)) => {
                preserve_copy(path, &format!("newer-v{ver}"));
                return (
                    LauncherState::default(),
                    RecoveryStatus::NewerSchema,
                    Some(ver),
                );
            }
            Err(_) => {
                preserve_copy(path, "corrupt");
            }
        }
    }

    let bak = backup_path(path);
    if bak.exists() {
        match read_valid_file(&bak) {
            Ok(state) => {
                let _ = save_atomic(path, &state);
                return (state, RecoveryStatus::RecoveredFromBackup, None);
            }
            Err(CoreError::NewerSchema(ver)) => {
                preserve_copy(&bak, &format!("newer-v{ver}"));
                return (
                    LauncherState::default(),
                    RecoveryStatus::NewerSchema,
                    Some(ver),
                );
            }
            Err(_) => {
                preserve_copy(&bak, "corrupt");
            }
        }
        return (
            LauncherState::default(),
            RecoveryStatus::PreservedCorrupt,
            None,
        );
    }

    if primary_exists {
        return (
            LauncherState::default(),
            RecoveryStatus::PreservedCorrupt,
            None,
        );
    }

    (
        LauncherState::default(),
        RecoveryStatus::CreatedDefault,
        None,
    )
}

pub fn load_with_recovery(path: &Path) -> (LauncherState, RecoveryStatus) {
    let (state, status, _) = load_with_recovery_detail(path);
    (state, status)
}

#[cfg(test)]
#[allow(clippy::unwrap_used, clippy::expect_used)]
mod tests {
    use super::*;
    use crate::model::{AppEntry, AppKey};
    use crate::schema_v1;
    use std::sync::atomic::{AtomicU64, Ordering};

    static COUNTER: AtomicU64 = AtomicU64::new(0);

    fn temp_state_path(name: &str) -> PathBuf {
        let id = COUNTER.fetch_add(1, Ordering::Relaxed);
        std::env::temp_dir()
            .join(format!("hafif_launcher_test_{}_{}", std::process::id(), id))
            .join(name)
    }

    fn sample_state() -> LauncherState {
        let mut s = LauncherState::default();
        s.settings.show_home_labels = false;
        s.apps.push(crate::model::AppCatalogEntry {
            key: AppKey::from_entry(&AppEntry {
                package_name: "tr.ornek.app".to_owned(),
                activity_name: ".Main".to_owned(),
                label: "Iletisim".to_owned(),
                user_serial: 0,
                is_archived: false,
            }),
            label: "Iletisim".to_owned(),
            custom_label: None,
            is_archived: false,
            is_hidden: false,
            last_update_time_ms: 100,
        });
        s
    }

    #[test]
    fn crc32_standard_vector() {
        assert_eq!(crc32(b"123456789"), 0xCBF4_3926);
    }

    #[test]
    fn atomic_save_and_load_clean() {
        let path = temp_state_path("state.bin");
        let original = sample_state();
        save_atomic(&path, &original).unwrap();
        let (loaded, status) = load_with_recovery(&path);
        assert_eq!(status, RecoveryStatus::Clean);
        assert_eq!(loaded, original);
        assert!(!tmp_path(&path).exists());
        assert!(!backup_tmp_path(&path).exists());
        let _ = fs::remove_dir_all(path.parent().unwrap());
    }

    #[test]
    fn corrupt_primary_recovers_from_backup_and_preserves_corrupt_copy() {
        let path = temp_state_path("state.bin");
        let v1 = sample_state();
        save_atomic(&path, &v1).unwrap();

        let mut v2 = v1.clone();
        v2.settings.blur_enabled = false;
        save_atomic(&path, &v2).unwrap();

        fs::write(&path, b"corrupt_garbage_data").unwrap();
        let (recovered, status) = load_with_recovery(&path);
        assert_eq!(status, RecoveryStatus::RecoveredFromBackup);
        assert_eq!(
            recovered.settings.show_home_labels,
            v1.settings.show_home_labels
        );
        assert!(recovered.settings.blur_enabled);

        let preserved = fs::read_dir(path.parent().unwrap())
            .unwrap()
            .filter_map(Result::ok)
            .any(|e| e.file_name().to_string_lossy().contains(".corrupt-"));
        assert!(preserved);
        let _ = fs::remove_dir_all(path.parent().unwrap());
    }

    #[test]
    fn missing_returns_created_default_and_both_corrupt_returns_preserved_corrupt() {
        let path = temp_state_path("state.bin");
        let (s1, st1) = load_with_recovery(&path);
        assert_eq!(st1, RecoveryStatus::CreatedDefault);
        assert_eq!(s1, LauncherState::default());

        fs::create_dir_all(path.parent().unwrap()).unwrap();
        fs::write(&path, b"bad").unwrap();
        fs::write(backup_path(&path), b"also_bad").unwrap();
        let (_, st2) = load_with_recovery(&path);
        assert_eq!(st2, RecoveryStatus::PreservedCorrupt);

        let count = fs::read_dir(path.parent().unwrap())
            .unwrap()
            .filter_map(Result::ok)
            .filter(|e| e.file_name().to_string_lossy().contains(".corrupt-"))
            .count();
        assert_eq!(count, 2);
        let _ = fs::remove_dir_all(path.parent().unwrap());
    }

    #[test]
    fn newer_schema_file_is_preserved_and_never_overwritten() {
        let path = temp_state_path("future.hlcf");
        fs::create_dir_all(path.parent().unwrap()).unwrap();
        let future_frame = encode_frame_with_version(99, b"future_payload").unwrap();
        fs::write(&path, &future_frame).unwrap();

        let (_, status, ver) = load_with_recovery_detail(&path);
        assert_eq!(status, RecoveryStatus::NewerSchema);
        assert_eq!(ver, Some(99));
        assert_eq!(fs::read(&path).unwrap(), future_frame);

        let preserved = fs::read_dir(path.parent().unwrap())
            .unwrap()
            .filter_map(Result::ok)
            .any(|e| e.file_name().to_string_lossy().contains(".newer-v99-"));
        assert!(preserved);
        let _ = fs::remove_dir_all(path.parent().unwrap());
    }

    #[test]
    fn v1_hlcf_file_migrates_to_v2_cleanly() {
        let path = temp_state_path("v1.hlcf");
        fs::create_dir_all(path.parent().unwrap()).unwrap();
        let old = schema_v1::LauncherStateV1 {
            schema_version: 1,
            grid: schema_v1::GridConfigV1 {
                columns: 5,
                rows: 6,
                dock_slots: 4,
            },
            settings: schema_v1::LauncherSettingsV1 {
                show_drawer_labels: false,
                ..Default::default()
            },
            apps: Vec::new(),
            home_items: Vec::new(),
            dock_items: vec![None; 4],
            usage: Vec::new(),
            next_id: 7,
        };
        let payload = postcard::to_allocvec(&old).unwrap();
        let frame = encode_frame_with_version(1, &payload).unwrap();
        fs::write(&path, frame).unwrap();

        let (loaded, status) = load_with_recovery(&path);
        assert_eq!(status, RecoveryStatus::Clean);
        assert_eq!(loaded.schema_version, SCHEMA_VERSION);
        assert_eq!(loaded.grid.columns, 5);
        assert!(!loaded.settings.show_drawer_labels);
        assert_eq!(loaded.dock_rows, 1);
        assert_eq!(loaded.page_count, 1);
        assert_eq!(loaded.default_page, 0);
        assert_eq!(loaded.next_id, 7);
        let _ = fs::remove_dir_all(path.parent().unwrap());
    }
}
