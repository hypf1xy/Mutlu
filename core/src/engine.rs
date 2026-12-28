use std::path::Path;

use crate::error::CoreError;
use crate::model::{CoreCommand, LauncherState, ResponseEnvelope};
use crate::{backup, catalog, icon_parser, layout, ranking, search, settings_search, storage};

pub const CORE_VERSION_BANNER: &str = "launcher_core v0.2.0 (rust 1.101 / jni 0.22 / postcard 1.2)";

#[derive(Default)]
pub struct CoreSession {
    state: LauncherState,
    newer_schema_version: Option<u32>,
    search_index: Option<search::SearchIndex>,
}

impl CoreSession {
    pub fn dispatch_envelope(&mut self, command_bytes: &[u8]) -> ResponseEnvelope {
        let (cmd, rest): (CoreCommand, &[u8]) = match postcard::take_from_bytes(command_bytes) {
            Ok(pair) => pair,
            Err(e) => {
                return ResponseEnvelope::failure(
                    CoreError::Decode(e).code(),
                    "komut cozulemedi".to_owned(),
                );
            }
        };
        if !rest.is_empty() {
            return ResponseEnvelope::failure(
                CoreError::CorruptState("komut sonunda artik bayt var".to_owned()).code(),
                "komut sonunda artik bayt var".to_owned(),
            );
        }

        match self.execute(cmd) {
            Ok(payload) => ResponseEnvelope::success(payload),
            Err(err) => ResponseEnvelope::failure(err.code(), err.to_string()),
        }
    }

    fn execute(&mut self, cmd: CoreCommand) -> Result<Vec<u8>, CoreError> {
        match cmd {
            CoreCommand::Ping => Ok(postcard::to_allocvec(CORE_VERSION_BANNER)?),
            CoreCommand::LoadState { path } => {
                let (loaded, status, newer_ver) =
                    storage::load_with_recovery_detail(Path::new(&path));
                self.state = loaded;
                self.newer_schema_version = newer_ver;
                self.search_index = None;
                Ok(postcard::to_allocvec(&status)?)
            }
            CoreCommand::SaveState { path } => {
                if let Some(ver) = self.newer_schema_version {
                    return Err(CoreError::NewerSchema(ver));
                }
                storage::save_atomic(Path::new(&path), &self.state)?;
                Ok(Vec::new())
            }
            CoreCommand::GetState => Ok(postcard::to_allocvec(&self.state)?),
            CoreCommand::ReplaceSettings { settings } => {
                self.state.settings = settings;
                self.state.normalize_invariants();
                Ok(Vec::new())
            }
            CoreCommand::SyncCatalog { incoming, now_ms } => {
                let diff = catalog::sync_catalog(&mut self.state, &incoming, now_ms);
                self.search_index = None;
                Ok(postcard::to_allocvec(&diff)?)
            }
            CoreCommand::SetAppHidden { key, hidden } => {
                catalog::set_hidden(&mut self.state, &key, hidden)?;
                self.search_index = None;
                Ok(Vec::new())
            }
            CoreCommand::SetCustomLabel { key, custom_label } => {
                catalog::set_custom_label(&mut self.state, &key, custom_label)?;
                self.search_index = None;
                Ok(Vec::new())
            }
            CoreCommand::Search {
                query,
                now_ms,
                limit,
            } => {
                let idx = self
                    .search_index
                    .get_or_insert_with(|| search::SearchIndex::build(&self.state));
                let response = search::search_apps_indexed(
                    &self.state,
                    idx,
                    &query,
                    now_ms,
                    usize::from(limit),
                );
                Ok(postcard::to_allocvec(&response)?)
            }
            CoreCommand::RecordLaunch { key, now_ms } => {
                ranking::record_launch(&mut self.state.usage, &key, now_ms);
                Ok(Vec::new())
            }
            CoreCommand::TopApps { now_ms, limit } => {
                let top = ranking::top_apps(&self.state, now_ms, usize::from(limit));
                Ok(postcard::to_allocvec(&top)?)
            }
            CoreCommand::PlaceHomeItem { kind, preferred } => {
                let placed = layout::place_item(&mut self.state, kind, preferred)?;
                Ok(postcard::to_allocvec(&placed)?)
            }
            CoreCommand::MoveHomeItem { item_id, target } => {
                let pos = layout::move_item(&mut self.state, item_id, target)?;
                Ok(postcard::to_allocvec(&pos)?)
            }
            CoreCommand::RemoveHomeItem { item_id } => {
                layout::remove_item(&mut self.state, item_id)?;
                Ok(Vec::new())
            }
            CoreCommand::CreateFolderFromPair {
                first_id,
                second_id,
                title,
            } => {
                let folder_id =
                    layout::create_folder_from_pair(&mut self.state, first_id, second_id, title)?;
                Ok(postcard::to_allocvec(&folder_id)?)
            }
            CoreCommand::ResizeGrid { new_grid } => {
                layout::resize_grid(&mut self.state, new_grid)?;
                Ok(Vec::new())
            }
            CoreCommand::SetDockItem { slot, item } => {
                layout::set_dock_item(&mut self.state, slot, item)?;
                Ok(Vec::new())
            }
            CoreCommand::ParseIconPackXml { package_name, xml } => {
                let index = icon_parser::parse_appfilter_xml(&package_name, &xml)?;
                Ok(postcard::to_allocvec(&index)?)
            }
            CoreCommand::ExportBackup => {
                let bytes = backup::export_backup(&self.state)?;
                Ok(postcard::to_allocvec(&bytes)?)
            }
            CoreCommand::ImportBackup { bytes } => {
                let restored = backup::import_backup(&bytes)?;
                self.state = restored;
                self.search_index = None;
                Ok(Vec::new())
            }
            CoreCommand::RenameFolder { folder_id, title } => {
                layout::rename_folder(&mut self.state, folder_id, title)?;
                Ok(Vec::new())
            }
            CoreCommand::SetFolderCoverMode { folder_id, enabled } => {
                layout::set_folder_cover_mode(&mut self.state, folder_id, enabled)?;
                Ok(Vec::new())
            }
            CoreCommand::RemoveAppFromFolder { folder_id, app_key } => {
                let dissolved =
                    layout::remove_app_from_folder(&mut self.state, folder_id, &app_key)?;
                Ok(postcard::to_allocvec(&dissolved)?)
            }
            CoreCommand::SetDefaultPage { page } => {
                layout::set_default_page(&mut self.state, page)?;
                Ok(Vec::new())
            }
            CoreCommand::AddEmptyPage => {
                let count = layout::add_empty_page(&mut self.state)?;
                Ok(postcard::to_allocvec(&count)?)
            }
            CoreCommand::DeleteEmptyPage { page } => {
                let count = layout::delete_empty_page(&mut self.state, page)?;
                Ok(postcard::to_allocvec(&count)?)
            }
            CoreCommand::SetDockRows { rows } => {
                layout::set_dock_rows(&mut self.state, rows)?;
                Ok(Vec::new())
            }
            CoreCommand::SetSwipeUpAction { source, target } => {
                layout::set_swipe_up_action(&mut self.state, source, target)?;
                Ok(Vec::new())
            }
            CoreCommand::SearchSettings { query, limit } => {
                let response = settings_search::search_settings(&query, usize::from(limit));
                Ok(postcard::to_allocvec(&response)?)
            }
            CoreCommand::UpdateFolderStyle {
                folder_id,
                preview_style,
                shape,
                bg_color_argb,
                bg_alpha_percent,
                open_columns,
                show_labels_in_open,
                sort_mode,
            } => {
                layout::update_folder_style(
                    &mut self.state,
                    folder_id,
                    preview_style,
                    shape,
                    bg_color_argb,
                    bg_alpha_percent,
                    open_columns,
                    show_labels_in_open,
                    sort_mode,
                )?;
                Ok(Vec::new())
            }
            CoreCommand::AddAppToFolder { folder_id, app_key } => {
                layout::add_app_to_folder(&mut self.state, folder_id, app_key)?;
                Ok(Vec::new())
            }
            CoreCommand::SetFolderApps { folder_id, apps } => {
                let dissolved = layout::set_folder_apps(&mut self.state, folder_id, apps)?;
                Ok(postcard::to_allocvec(&dissolved)?)
            }
            CoreCommand::AddWidgetToStack { home_item_id, slot } => {
                layout::add_widget_to_stack(&mut self.state, home_item_id, slot)?;
                Ok(Vec::new())
            }
            CoreCommand::UpdateWidgetStack {
                home_item_id,
                widgets,
                active_index,
            } => {
                layout::update_widget_stack(&mut self.state, home_item_id, widgets, active_index)?;
                Ok(Vec::new())
            }
            CoreCommand::ExportBackupFull { ui_prefs_blob } => {
                let bytes = backup::export_backup_full(&self.state, &ui_prefs_blob)?;
                Ok(postcard::to_allocvec(&bytes)?)
            }
            CoreCommand::ImportBackupFull { bytes } => {
                let (restored, prefs_opt) = backup::import_backup_full(&bytes)?;
                self.state = restored;
                self.search_index = None;
                Ok(postcard::to_allocvec(&prefs_opt)?)
            }
            CoreCommand::SetWorkspaceMode { mode } => {
                let placed = layout::set_workspace_mode(&mut self.state, mode)?;
                Ok(postcard::to_allocvec(&placed)?)
            }
            CoreCommand::SetAtAGlanceConfig { enabled, slots } => {
                layout::set_at_a_glance_config(&mut self.state, enabled, slots);
                Ok(Vec::new())
            }
            CoreCommand::PlaceBuiltinWidget { widget, preferred } => {
                let placed = layout::place_builtin_widget(&mut self.state, widget, preferred)?;
                Ok(postcard::to_allocvec(&placed)?)
            }
            CoreCommand::UpdateBuiltinWidget {
                home_item_id,
                kind,
                style,
                label,
                note,
                target_epoch_ms,
            } => {
                layout::update_builtin_widget(
                    &mut self.state,
                    home_item_id,
                    kind,
                    style,
                    label,
                    note,
                    target_epoch_ms,
                )?;
                Ok(Vec::new())
            }
            CoreCommand::ReorderPages { order } => {
                layout::reorder_pages(&mut self.state, order)?;
                Ok(Vec::new())
            }
            CoreCommand::DeletePageWithRelocate { page, target_page } => {
                let count = layout::delete_page_with_relocate(&mut self.state, page, target_page)?;
                Ok(postcard::to_allocvec(&count)?)
            }
            CoreCommand::SetAppLocale { locale_tag } => {
                layout::set_app_locale(&mut self.state, locale_tag)?;
                Ok(Vec::new())
            }
        }
    }
}

#[cfg(test)]
#[allow(clippy::unwrap_used, clippy::expect_used)]
mod tests {
    use super::*;
    use crate::model::{AppKey, GridPos, HomeItemKind, RecoveryStatus};
    use std::collections::HashSet;
    use std::fs;
    use std::sync::{Arc, Mutex};
    use std::thread;

    #[test]
    fn newer_schema_blocks_save_state_overwrite() {
        let dir = std::env::temp_dir().join(format!("hafif_newer_guard_{}", std::process::id()));
        let _ = fs::remove_dir_all(&dir);
        fs::create_dir_all(&dir).unwrap();
        let path = dir.join("state.hlcf");
        let future = storage::encode_frame_with_version(77, b"future").unwrap();
        fs::write(&path, &future).unwrap();

        let mut session = CoreSession::default();
        let load_cmd = postcard::to_allocvec(&CoreCommand::LoadState {
            path: path.to_string_lossy().into_owned(),
        })
        .unwrap();
        let env = session.dispatch_envelope(&load_cmd);
        assert!(env.ok);
        let st: RecoveryStatus = postcard::from_bytes(&env.payload).unwrap();
        assert_eq!(st, RecoveryStatus::NewerSchema);

        let save_cmd = postcard::to_allocvec(&CoreCommand::SaveState {
            path: path.to_string_lossy().into_owned(),
        })
        .unwrap();
        let save_env = session.dispatch_envelope(&save_cmd);
        assert!(!save_env.ok);
        assert_eq!(save_env.error_code, CoreError::NewerSchema(77).code());
        assert_eq!(fs::read(&path).unwrap(), future);

        let _ = fs::remove_dir_all(&dir);
    }

    #[test]
    fn concurrent_320_mutations_preserve_all_items_and_invariants() {
        let dir = std::env::temp_dir().join(format!("hafif_stress_{}", std::process::id()));
        let _ = fs::remove_dir_all(&dir);
        fs::create_dir_all(&dir).unwrap();
        let path = dir.join("stress.hlcf");

        let session = Arc::new(Mutex::new(CoreSession::default()));
        let mut handles = Vec::new();
        for t in 0u32..16 {
            let s = Arc::clone(&session);
            let p = path.clone();
            handles.push(thread::spawn(move || {
                for i in 0u32..20 {
                    let key = AppKey {
                        package_name: format!("com.stress.t{t}.i{i}"),
                        activity_name: ".Main".to_owned(),
                        user_serial: 0,
                    };
                    let place = postcard::to_allocvec(&CoreCommand::PlaceHomeItem {
                        kind: HomeItemKind::App(key.clone()),
                        preferred: GridPos {
                            page: 0,
                            col: 0,
                            row: 0,
                            span_x: 1,
                            span_y: 1,
                        },
                    })
                    .unwrap();
                    let launch = postcard::to_allocvec(&CoreCommand::RecordLaunch {
                        key,
                        now_ms: u64::from(t * 100 + i),
                    })
                    .unwrap();
                    let save = postcard::to_allocvec(&CoreCommand::SaveState {
                        path: p.to_string_lossy().into_owned(),
                    })
                    .unwrap();

                    let mut guard = s.lock().unwrap_or_else(|e| e.into_inner());
                    assert!(guard.dispatch_envelope(&place).ok);
                    assert!(guard.dispatch_envelope(&launch).ok);
                    assert!(guard.dispatch_envelope(&save).ok);
                }
            }));
        }
        for h in handles {
            h.join().unwrap();
        }

        let (loaded, status) = storage::load_with_recovery(&path);
        assert_eq!(status, RecoveryStatus::Clean);
        assert_eq!(loaded.home_items.len(), 320);
        assert_eq!(loaded.usage.len(), 320);
        assert_eq!(loaded.next_id, 321);
        let ids: HashSet<u64> = loaded.home_items.iter().map(|it| it.id).collect();
        assert_eq!(ids.len(), 320);
        let _ = fs::remove_dir_all(&dir);
    }
}
