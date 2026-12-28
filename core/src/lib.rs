pub mod backup;
pub mod catalog;
pub mod engine;
pub mod error;
pub mod icon_parser;
pub mod layout;
pub mod model;
pub mod ranking;
pub mod schema_v1;
pub mod schema_v2;
pub mod schema_v3;
pub mod schema_v4;
pub mod search;
pub mod settings_search;
pub mod storage;

use std::sync::{Mutex, OnceLock};

use engine::{CORE_VERSION_BANNER, CoreSession};
use jni::EnvUnowned;
use jni::errors::LogErrorAndDefault;
use jni::objects::{JByteArray, JClass, JString};
use jni::sys::jbyte;
use model::{AppEntry, ResponseEnvelope};

const MAX_IPC_PAYLOAD_BYTES: usize = 8 * 1024 * 1024;

static SESSION: OnceLock<Mutex<CoreSession>> = OnceLock::new();

fn session() -> &'static Mutex<CoreSession> {
    SESSION.get_or_init(|| Mutex::new(CoreSession::default()))
}

#[optimize(size)]
pub fn ping_message() -> &'static str {
    CORE_VERSION_BANNER
}

pub fn echo_apps_postcard(input: &[u8]) -> Result<Vec<u8>, postcard::Error> {
    let entries: Vec<AppEntry> = postcard::from_bytes(input)?;
    postcard::to_allocvec(&entries)
}

fn jbytes_to_u8(input: &[jbyte]) -> Vec<u8> {
    input.iter().map(|&b| b as u8).collect()
}

fn u8_to_jbytes(input: &[u8]) -> Vec<jbyte> {
    input.iter().map(|&b| b as jbyte).collect()
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_hafif_launcher_bridge_RustCore_nativePing<'caller>(
    mut unowned_env: EnvUnowned<'caller>,
    _class: JClass<'caller>,
) -> JString<'caller> {
    unowned_env
        .with_env(|env| -> jni::errors::Result<JString<'caller>> {
            JString::from_str(env, ping_message())
        })
        .resolve::<LogErrorAndDefault>()
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_hafif_launcher_bridge_RustCore_nativeEchoAppsPostcard<'caller>(
    mut unowned_env: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    payload: JByteArray<'caller>,
) -> JByteArray<'caller> {
    unowned_env
        .with_env(|env| -> jni::errors::Result<JByteArray<'caller>> {
            let len = payload.len(env)?;
            if len > MAX_IPC_PAYLOAD_BYTES {
                return Ok(JByteArray::null());
            }
            let mut raw = vec![0 as jbyte; len];
            if len > 0 {
                payload.get_region(env, 0, &mut raw)?;
            }
            let input_bytes = jbytes_to_u8(&raw);
            let Ok(output_bytes) = echo_apps_postcard(&input_bytes) else {
                return Ok(JByteArray::null());
            };
            let out = JByteArray::new(env, output_bytes.len())?;
            if !output_bytes.is_empty() {
                let out_jbytes = u8_to_jbytes(&output_bytes);
                out.set_region(env, 0, &out_jbytes)?;
            }
            Ok(out)
        })
        .resolve::<LogErrorAndDefault>()
}

/// Aşama 1+ tek toplu komut giriş kapısı: `CoreCommand` alır, `ResponseEnvelope` döner.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_hafif_launcher_bridge_RustCore_nativeDispatch<'caller>(
    mut unowned_env: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    payload: JByteArray<'caller>,
) -> JByteArray<'caller> {
    unowned_env
        .with_env(|env| -> jni::errors::Result<JByteArray<'caller>> {
            let len = payload.len(env)?;
            let envelope = if len > MAX_IPC_PAYLOAD_BYTES {
                ResponseEnvelope::failure(
                    error::CoreError::PayloadTooLarge.code(),
                    "istek boyutu sınırı aşıldı".to_owned(),
                )
            } else {
                let mut raw = vec![0 as jbyte; len];
                if len > 0 {
                    payload.get_region(env, 0, &mut raw)?;
                }
                let cmd_bytes = jbytes_to_u8(&raw);
                let mut guard = session().lock().unwrap_or_else(|e| e.into_inner());
                guard.dispatch_envelope(&cmd_bytes)
            };

            let encoded = postcard::to_allocvec(&envelope).unwrap_or_default();
            let out = JByteArray::new(env, encoded.len())?;
            if !encoded.is_empty() {
                let out_jbytes = u8_to_jbytes(&encoded);
                out.set_region(env, 0, &out_jbytes)?;
            }
            Ok(out)
        })
        .resolve::<LogErrorAndDefault>()
}

#[cfg(test)]
#[allow(clippy::unwrap_used, clippy::expect_used)]
mod tests {
    use super::*;
    use model::{CoreCommand, SearchResponse};

    #[test]
    fn postcard_wire_vector_matches_kotlin() {
        let entry = AppEntry {
            package_name: "tr.ornek.app".to_owned(),
            activity_name: ".Main".to_owned(),
            label: "Ayar".to_owned(),
            user_serial: 300,
            is_archived: true,
        };
        let encoded = postcard::to_allocvec(&vec![entry]).unwrap();
        let expected: Vec<u8> = vec![
            0x01, 0x0C, b't', b'r', b'.', b'o', b'r', b'n', b'e', b'k', b'.', b'a', b'p', b'p',
            0x05, b'.', b'M', b'a', b'i', b'n', 0x04, b'A', b'y', b'a', b'r', 0xAC, 0x02, 0x01,
        ];
        assert_eq!(encoded, expected);
        assert_eq!(echo_apps_postcard(&expected).unwrap(), expected);
    }

    #[test]
    fn dispatch_end_to_end_sync_search_and_calc() {
        let mut s = CoreSession::default();
        let sync_bytes = postcard::to_allocvec(&CoreCommand::SyncCatalog {
            incoming: vec![AppEntry {
                package_name: "tr.ornek.iletisim".to_owned(),
                activity_name: ".Main".to_owned(),
                label: "İletişim".to_owned(),
                user_serial: 0,
                is_archived: false,
            }],
            now_ms: 1000,
        })
        .unwrap();
        let env1 = s.dispatch_envelope(&sync_bytes);
        assert!(env1.ok);

        let search_bytes = postcard::to_allocvec(&CoreCommand::Search {
            query: "iletisim".to_owned(),
            now_ms: 1000,
            limit: 10,
        })
        .unwrap();
        let env2 = s.dispatch_envelope(&search_bytes);
        assert!(env2.ok);
        let resp: SearchResponse = postcard::from_bytes(&env2.payload).unwrap();
        assert_eq!(resp.hits.len(), 1);
        assert_eq!(resp.hits[0].key.package_name, "tr.ornek.iletisim");
    }

    #[test]
    fn truncated_payload_returns_error() {
        assert!(echo_apps_postcard(&[0x01, 0x05, b'a']).is_err());
    }
}
