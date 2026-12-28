use std::collections::{HashMap, HashSet};

use crate::error::CoreError;
use crate::model::{
    AppCatalogEntry, AppEntry, AppKey, CatalogDiff, DockItem, HomeItemKind, LauncherState,
};

pub fn display_label(entry: &AppCatalogEntry) -> &str {
    entry
        .custom_label
        .as_deref()
        .filter(|s| !s.trim().is_empty())
        .unwrap_or(&entry.label)
}

/// Artımlı uygulama/profil eşitlemesi: gizleme ve özel etiketleri korur, kaldırılanları temizler.
pub fn sync_catalog(state: &mut LauncherState, incoming: &[AppEntry], now_ms: u64) -> CatalogDiff {
    let mut existing: HashMap<AppKey, AppCatalogEntry> = state
        .apps
        .drain(..)
        .map(|entry| (entry.key.clone(), entry))
        .collect();

    let mut seen: HashSet<AppKey> = HashSet::with_capacity(incoming.len());
    let mut next_apps = Vec::with_capacity(incoming.len());
    let mut added: u32 = 0;
    let mut updated: u32 = 0;

    for raw in incoming {
        let key = AppKey::from_entry(raw);
        if !seen.insert(key.clone()) {
            continue;
        }
        if let Some(mut old) = existing.remove(&key) {
            if old.label != raw.label || old.is_archived != raw.is_archived {
                old.label = raw.label.clone();
                old.is_archived = raw.is_archived;
                old.last_update_time_ms = now_ms;
                updated = updated.saturating_add(1);
            }
            next_apps.push(old);
        } else {
            next_apps.push(AppCatalogEntry {
                key,
                label: raw.label.clone(),
                custom_label: None,
                is_archived: raw.is_archived,
                is_hidden: false,
                last_update_time_ms: now_ms,
            });
            added = added.saturating_add(1);
        }
    }

    let removed = u32::try_from(existing.len()).unwrap_or(u32::MAX);
    state.apps = next_apps;
    if removed > 0 {
        prune_missing_refs(state, &seen);
    }
    if added > 0 && state.settings.workspace_mode == crate::model::WorkspaceMode::HomeOnly {
        crate::layout::reconcile_home_only_apps(state);
    }

    CatalogDiff {
        added,
        updated,
        removed,
    }
}

fn prune_missing_refs(state: &mut LauncherState, valid_keys: &HashSet<AppKey>) {
    state.home_items.retain_mut(|item| {
        let dissolve_to = match &mut item.kind {
            HomeItemKind::App(k) => return valid_keys.contains(k),
            HomeItemKind::Widget { .. }
            | HomeItemKind::Shortcut(_)
            | HomeItemKind::WidgetStack(_)
            | HomeItemKind::BuiltinWidget(_) => return true,
            HomeItemKind::Folder(folder) => {
                folder.apps.retain(|k| valid_keys.contains(k));
                if folder.apps.is_empty() {
                    return false;
                } else if folder.apps.len() == 1 {
                    folder.apps.pop()
                } else {
                    None
                }
            }
        };
        if let Some(sole) = dissolve_to {
            item.kind = HomeItemKind::App(sole);
        }
        true
    });

    for slot in &mut state.dock_items {
        let next = match slot {
            Some(DockItem::App(k)) => {
                if valid_keys.contains(k) {
                    continue;
                }
                None
            }
            Some(DockItem::Folder(folder)) => {
                folder.apps.retain(|k| valid_keys.contains(k));
                if folder.apps.is_empty() {
                    None
                } else if folder.apps.len() == 1 {
                    folder.apps.pop().map(DockItem::App)
                } else {
                    continue;
                }
            }
            None => continue,
        };
        *slot = next;
    }

    state.usage.retain(|u| valid_keys.contains(&u.key));
    state
        .swipe_up_actions
        .retain(|b| valid_keys.contains(&b.source) && valid_keys.contains(&b.target));
}

pub fn set_hidden(state: &mut LauncherState, key: &AppKey, hidden: bool) -> Result<(), CoreError> {
    let entry = state
        .apps
        .iter_mut()
        .find(|a| &a.key == key)
        .ok_or_else(|| CoreError::NotFound(key.package_name.clone()))?;
    entry.is_hidden = hidden;
    Ok(())
}

pub fn set_custom_label(
    state: &mut LauncherState,
    key: &AppKey,
    custom_label: Option<String>,
) -> Result<(), CoreError> {
    let entry = state
        .apps
        .iter_mut()
        .find(|a| &a.key == key)
        .ok_or_else(|| CoreError::NotFound(key.package_name.clone()))?;
    entry.custom_label = custom_label.and_then(|s| {
        let trimmed = s.trim();
        if trimmed.is_empty() {
            None
        } else {
            Some(trimmed.to_owned())
        }
    });
    Ok(())
}

#[cfg(test)]
#[allow(clippy::unwrap_used, clippy::expect_used)]
mod tests {
    use super::*;
    use crate::model::{FolderItem, GridPos, HomeItem, SwipeUpBinding};

    fn entry(pkg: &str, label: &str) -> AppEntry {
        AppEntry {
            package_name: pkg.to_owned(),
            activity_name: ".Main".to_owned(),
            label: label.to_owned(),
            user_serial: 0,
            is_archived: false,
        }
    }

    #[test]
    fn preserves_hidden_and_custom_label_on_update() {
        let mut state = LauncherState::default();
        let d1 = sync_catalog(&mut state, &[entry("a.b", "Eski")], 10);
        assert_eq!(d1.added, 1);

        let key = AppKey::from_entry(&entry("a.b", "Eski"));
        set_hidden(&mut state, &key, true).unwrap();
        set_custom_label(&mut state, &key, Some("Özel Ad".to_owned())).unwrap();

        let d2 = sync_catalog(&mut state, &[entry("a.b", "Yeni")], 20);
        assert_eq!((d2.added, d2.updated, d2.removed), (0, 1, 0));
        assert!(state.apps[0].is_hidden);
        assert_eq!(display_label(&state.apps[0]), "Özel Ad");
    }

    #[test]
    fn removes_uninstalled_references_from_home_and_dock() {
        let mut state = LauncherState::default();
        let e1 = entry("com.one", "Bir");
        let e2 = entry("com.two", "İki");
        sync_catalog(&mut state, &[e1.clone(), e2.clone()], 1);

        let id = state.alloc_id();
        state.home_items.push(HomeItem {
            id,
            pos: GridPos {
                page: 0,
                col: 0,
                row: 0,
                span_x: 1,
                span_y: 1,
            },
            kind: HomeItemKind::App(AppKey::from_entry(&e1)),
        });
        state.dock_items[0] = Some(DockItem::App(AppKey::from_entry(&e1)));

        let diff = sync_catalog(&mut state, &[e2], 2);
        assert_eq!(diff.removed, 1);
        assert!(state.home_items.is_empty());
        assert!(state.dock_items[0].is_none());
    }

    #[test]
    fn uninstalling_folder_app_auto_dissolves_and_prunes_swipe_up() {
        let mut state = LauncherState::default();
        let e1 = entry("com.one", "Bir");
        let e2 = entry("com.two", "İki");
        let k1 = AppKey::from_entry(&e1);
        let k2 = AppKey::from_entry(&e2);
        sync_catalog(&mut state, &[e1, e2.clone()], 1);

        let id = state.alloc_id();
        let fid = state.alloc_id();
        state.home_items.push(HomeItem {
            id,
            pos: GridPos {
                page: 0,
                col: 0,
                row: 0,
                span_x: 1,
                span_y: 1,
            },
            kind: HomeItemKind::Folder(FolderItem {
                id: fid,
                title: "Test".to_owned(),
                apps: vec![k1.clone(), k2.clone()],
                cover_mode: true,
                ..Default::default()
            }),
        });
        state.dock_items[0] = Some(DockItem::Folder(FolderItem {
            id: fid + 1,
            title: "Dock".to_owned(),
            apps: vec![k1.clone(), k2.clone()],
            cover_mode: false,
            ..Default::default()
        }));
        state.swipe_up_actions.push(SwipeUpBinding {
            source: k2.clone(),
            target: k1,
        });

        let diff = sync_catalog(&mut state, &[e2], 2);
        assert_eq!(diff.removed, 1);
        assert_eq!(state.home_items[0].kind, HomeItemKind::App(k2.clone()));
        assert_eq!(state.dock_items[0], Some(DockItem::App(k2)));
        assert!(state.swipe_up_actions.is_empty());
    }
}
