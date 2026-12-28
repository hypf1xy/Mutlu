use crate::error::CoreError;
use crate::model::{
    AppKey, DockItem, FolderItem, GridConfig, GridPos, HomeItem, HomeItemKind, LauncherState,
    SwipeUpBinding,
};

const MAX_PAGES: u16 = 12;
const MAX_SWIPE_UP_BINDINGS: usize = 256;

fn normalize_pos(mut pos: GridPos, grid: GridConfig) -> GridPos {
    pos.span_x = pos.span_x.max(1).min(grid.columns.max(1));
    pos.span_y = pos.span_y.max(1).min(grid.rows.max(1));
    let max_col = grid.columns.saturating_sub(pos.span_x);
    let max_row = grid.rows.saturating_sub(pos.span_y);
    pos.col = pos.col.min(max_col);
    pos.row = pos.row.min(max_row);
    pos
}

pub fn rects_overlap(a: GridPos, b: GridPos) -> bool {
    if a.page != b.page {
        return false;
    }
    let ax2 = u16::from(a.col) + u16::from(a.span_x);
    let ay2 = u16::from(a.row) + u16::from(a.span_y);
    let bx2 = u16::from(b.col) + u16::from(b.span_x);
    let by2 = u16::from(b.row) + u16::from(b.span_y);
    u16::from(a.col) < bx2
        && ax2 > u16::from(b.col)
        && u16::from(a.row) < by2
        && ay2 > u16::from(b.row)
}

pub fn fits_in_grid(pos: GridPos, grid: GridConfig) -> bool {
    pos.span_x >= 1
        && pos.span_y >= 1
        && u16::from(pos.col) + u16::from(pos.span_x) <= u16::from(grid.columns)
        && u16::from(pos.row) + u16::from(pos.span_y) <= u16::from(grid.rows)
}

pub fn has_collision(items: &[HomeItem], candidate: GridPos, ignore_id: Option<u64>) -> bool {
    items.iter().any(|item| {
        if Some(item.id) == ignore_id {
            return false;
        }
        rects_overlap(item.pos, candidate)
    })
}

pub fn find_nearest_free_slot(
    items: &[HomeItem],
    grid: GridConfig,
    preferred: GridPos,
    ignore_id: Option<u64>,
) -> GridPos {
    let pref = normalize_pos(preferred, grid);
    if !has_collision(items, pref, ignore_id) {
        return pref;
    }

    let max_col = grid.columns.saturating_sub(pref.span_x);
    let max_row = grid.rows.saturating_sub(pref.span_y);

    let mut best: Option<(u32, GridPos)> = None;
    for r in 0..=max_row {
        for c in 0..=max_col {
            let cand = GridPos {
                page: pref.page,
                col: c,
                row: r,
                span_x: pref.span_x,
                span_y: pref.span_y,
            };
            if !has_collision(items, cand, ignore_id) {
                let dc = i32::from(c) - i32::from(pref.col);
                let dr = i32::from(r) - i32::from(pref.row);
                let dist = (dc * dc + dr * dr) as u32;
                if best.is_none_or(|(bd, _)| dist < bd) {
                    best = Some((dist, cand));
                }
            }
        }
    }
    if let Some((_, pos)) = best {
        return pos;
    }

    let max_existing_page = items.iter().map(|i| i.pos.page).max().unwrap_or(0);
    let scan_end = max_existing_page.saturating_add(1);
    for page in 0..=scan_end {
        if page == pref.page {
            continue;
        }
        for r in 0..=max_row {
            for c in 0..=max_col {
                let cand = GridPos {
                    page,
                    col: c,
                    row: r,
                    span_x: pref.span_x,
                    span_y: pref.span_y,
                };
                if !has_collision(items, cand, ignore_id) {
                    return cand;
                }
            }
        }
    }

    GridPos {
        page: scan_end.saturating_add(1),
        col: 0,
        row: 0,
        span_x: pref.span_x,
        span_y: pref.span_y,
    }
}

pub fn place_item(
    state: &mut LauncherState,
    kind: HomeItemKind,
    preferred: GridPos,
) -> Result<(u64, GridPos), CoreError> {
    if state.grid.columns == 0 || state.grid.rows == 0 {
        return Err(CoreError::LayoutInvalid(
            "ızgara boyutu 0 olamaz".to_owned(),
        ));
    }
    let pos = find_nearest_free_slot(&state.home_items, state.grid, preferred, None);
    let id = state.alloc_id();
    state.home_items.push(HomeItem { id, pos, kind });
    state.normalize_invariants();
    Ok((id, pos))
}

fn ensure_unlocked(state: &LauncherState) -> Result<(), CoreError> {
    if state.settings.layout_locked {
        return Err(CoreError::LayoutInvalid("duzen kilitli".to_owned()));
    }
    Ok(())
}

pub fn move_item(
    state: &mut LauncherState,
    item_id: u64,
    target: GridPos,
) -> Result<GridPos, CoreError> {
    ensure_unlocked(state)?;
    let idx = state
        .home_items
        .iter()
        .position(|i| i.id == item_id)
        .ok_or_else(|| CoreError::NotFound(format!("home item {item_id}")))?;

    let old_pos = state.home_items[idx].pos;
    let clamped = normalize_pos(target, state.grid);

    if clamped.span_x == 1
        && clamped.span_y == 1
        && old_pos.span_x == 1
        && old_pos.span_y == 1
        && let Some(other_idx) = state.home_items.iter().position(|i| {
            i.id != item_id
                && i.pos.span_x == 1
                && i.pos.span_y == 1
                && rects_overlap(i.pos, clamped)
        })
    {
        state.home_items[other_idx].pos = old_pos;
        state.home_items[idx].pos = clamped;
        state.normalize_invariants();
        return Ok(clamped);
    }

    let resolved = find_nearest_free_slot(&state.home_items, state.grid, clamped, Some(item_id));
    state.home_items[idx].pos = resolved;
    state.normalize_invariants();
    Ok(resolved)
}

pub fn remove_item(state: &mut LauncherState, item_id: u64) -> Result<(), CoreError> {
    ensure_unlocked(state)?;
    let idx = state
        .home_items
        .iter()
        .position(|i| i.id == item_id)
        .ok_or_else(|| CoreError::NotFound(format!("home item {item_id}")))?;
    state.home_items.remove(idx);
    state.normalize_invariants();
    Ok(())
}

/// İki uygulamayı tek klasörde birleştirir veya ikinci uygulamayı mevcut klasöre ekler.
pub fn create_folder_from_pair(
    state: &mut LauncherState,
    first_id: u64,
    second_id: u64,
    title: String,
) -> Result<u64, CoreError> {
    ensure_unlocked(state)?;
    if first_id == second_id {
        return Err(CoreError::LayoutInvalid(
            "aynı öğe kendisiyle birleştirilemez".to_owned(),
        ));
    }
    let first_idx = state
        .home_items
        .iter()
        .position(|i| i.id == first_id)
        .ok_or_else(|| CoreError::NotFound(format!("home item {first_id}")))?;
    let second_idx = state
        .home_items
        .iter()
        .position(|i| i.id == second_id)
        .ok_or_else(|| CoreError::NotFound(format!("home item {second_id}")))?;

    let second_key = match &state.home_items[second_idx].kind {
        HomeItemKind::App(k) => k.clone(),
        _ => {
            return Err(CoreError::LayoutInvalid(
                "ikinci öğe uygulama olmalı".to_owned(),
            ));
        }
    };

    let first_app_key = match &state.home_items[first_idx].kind {
        HomeItemKind::App(k) => Some(k.clone()),
        HomeItemKind::Folder(_) => None,
        HomeItemKind::Widget { .. }
        | HomeItemKind::Shortcut(_)
        | HomeItemKind::WidgetStack(_)
        | HomeItemKind::BuiltinWidget(_) => {
            return Err(CoreError::LayoutInvalid(
                "widget ile klasör oluşturulamaz".to_owned(),
            ));
        }
    };

    if let Some(first_key) = first_app_key {
        let folder_id = state.alloc_id();
        let folder = FolderItem {
            id: folder_id,
            title: if title.trim().is_empty() {
                "Klasör".to_owned()
            } else {
                title.trim().to_owned()
            },
            apps: vec![first_key, second_key],
            cover_mode: false,
            ..Default::default()
        };
        state.home_items[first_idx].kind = HomeItemKind::Folder(folder);
    } else if let HomeItemKind::Folder(folder) = &mut state.home_items[first_idx].kind
        && !folder.apps.contains(&second_key)
    {
        folder.apps.push(second_key);
    }

    let result_id = state.home_items[first_idx].id;
    state.home_items.remove(second_idx);
    state.normalize_invariants();
    Ok(result_id)
}

fn find_folder_mut(state: &mut LauncherState, folder_id: u64) -> Option<&mut FolderItem> {
    for item in &mut state.home_items {
        if let HomeItemKind::Folder(folder) = &mut item.kind
            && folder.id == folder_id
        {
            return Some(folder);
        }
    }
    for item in state.dock_items.iter_mut().flatten() {
        if let DockItem::Folder(folder) = item
            && folder.id == folder_id
        {
            return Some(folder);
        }
    }
    None
}

pub fn rename_folder(
    state: &mut LauncherState,
    folder_id: u64,
    title: String,
) -> Result<(), CoreError> {
    let clean = title.trim();
    if clean.is_empty() {
        return Err(CoreError::LayoutInvalid("klasör adı boş olamaz".to_owned()));
    }
    let folder = find_folder_mut(state, folder_id)
        .ok_or_else(|| CoreError::NotFound(format!("klasör {folder_id}")))?;
    folder.title = clean.to_owned();
    Ok(())
}

pub fn set_folder_cover_mode(
    state: &mut LauncherState,
    folder_id: u64,
    enabled: bool,
) -> Result<(), CoreError> {
    let folder = find_folder_mut(state, folder_id)
        .ok_or_else(|| CoreError::NotFound(format!("klasör {folder_id}")))?;
    folder.cover_mode = enabled;
    folder.preview_style = if enabled {
        crate::model::FolderPreviewStyle::Cover
    } else {
        crate::model::FolderPreviewStyle::Grid2x2
    };
    Ok(())
}

/// Klasörden uygulamayı çıkarır. Tek simge kalırsa otomatik tek uygulamaya çözer ve `true` döner.
pub fn remove_app_from_folder(
    state: &mut LauncherState,
    folder_id: u64,
    app_key: &AppKey,
) -> Result<bool, CoreError> {
    for idx in 0..state.home_items.len() {
        let action = match &mut state.home_items[idx].kind {
            HomeItemKind::Folder(folder) if folder.id == folder_id => {
                folder.apps.retain(|k| k != app_key);
                if folder.apps.is_empty() {
                    Some(None)
                } else if folder.apps.len() == 1 {
                    Some(folder.apps.pop())
                } else {
                    return Ok(false);
                }
            }
            _ => None,
        };
        if let Some(dissolved) = action {
            match dissolved {
                Some(sole) => state.home_items[idx].kind = HomeItemKind::App(sole),
                None => {
                    state.home_items.remove(idx);
                }
            }
            state.normalize_invariants();
            return Ok(true);
        }
    }

    for idx in 0..state.dock_items.len() {
        let action = match &mut state.dock_items[idx] {
            Some(DockItem::Folder(folder)) if folder.id == folder_id => {
                folder.apps.retain(|k| k != app_key);
                if folder.apps.is_empty() {
                    Some(None)
                } else if folder.apps.len() == 1 {
                    Some(folder.apps.pop())
                } else {
                    return Ok(false);
                }
            }
            _ => None,
        };
        if let Some(dissolved) = action {
            state.dock_items[idx] = dissolved.map(DockItem::App);
            return Ok(true);
        }
    }

    Err(CoreError::NotFound(format!("klasör {folder_id}")))
}

#[allow(clippy::too_many_arguments)]
pub fn update_folder_style(
    state: &mut LauncherState,
    folder_id: u64,
    preview_style: crate::model::FolderPreviewStyle,
    shape: crate::model::FolderShape,
    bg_color_argb: Option<u32>,
    bg_alpha_percent: u8,
    open_columns: u8,
    show_labels_in_open: Option<bool>,
    sort_mode: crate::model::FolderSortMode,
) -> Result<(), CoreError> {
    let folder = find_folder_mut(state, folder_id)
        .ok_or_else(|| CoreError::NotFound(format!("klasor {folder_id}")))?;
    folder.preview_style = preview_style;
    folder.cover_mode = preview_style == crate::model::FolderPreviewStyle::Cover;
    folder.shape = shape;
    folder.bg_color_argb = bg_color_argb;
    folder.bg_alpha_percent = bg_alpha_percent.min(100);
    folder.open_columns = if open_columns == 0 {
        0
    } else {
        open_columns.clamp(3, 5)
    };
    folder.show_labels_in_open = show_labels_in_open;
    folder.sort_mode = sort_mode;
    Ok(())
}

pub fn add_app_to_folder(
    state: &mut LauncherState,
    folder_id: u64,
    app_key: AppKey,
) -> Result<(), CoreError> {
    let folder = find_folder_mut(state, folder_id)
        .ok_or_else(|| CoreError::NotFound(format!("klasor {folder_id}")))?;
    if !folder.apps.contains(&app_key) {
        folder.apps.push(app_key);
    }
    Ok(())
}

/// Klasor icerigini sirali ve tekil olarak degistirir (0. oge Kapak yuzudur).
/// 1 oge kalirsa tek simgeye cozer, 0 oge kalirsa kaldirir (home ve dock); `true` doner.
pub fn set_folder_apps(
    state: &mut LauncherState,
    folder_id: u64,
    apps: Vec<AppKey>,
) -> Result<bool, CoreError> {
    let mut dedup: Vec<AppKey> = Vec::with_capacity(apps.len());
    for k in apps {
        if !dedup.contains(&k) {
            dedup.push(k);
        }
    }
    for idx in 0..state.home_items.len() {
        let matched = matches!(
            &state.home_items[idx].kind,
            HomeItemKind::Folder(f) if f.id == folder_id
        );
        if matched {
            if dedup.is_empty() {
                state.home_items.remove(idx);
                state.normalize_invariants();
                return Ok(true);
            } else if dedup.len() == 1 {
                if let Some(sole) = dedup.pop() {
                    state.home_items[idx].kind = HomeItemKind::App(sole);
                }
                state.normalize_invariants();
                return Ok(true);
            } else if let HomeItemKind::Folder(folder) = &mut state.home_items[idx].kind {
                folder.apps = dedup;
                return Ok(false);
            }
        }
    }
    for idx in 0..state.dock_items.len() {
        let matched = matches!(
            &state.dock_items[idx],
            Some(DockItem::Folder(f)) if f.id == folder_id
        );
        if matched {
            if dedup.is_empty() {
                state.dock_items[idx] = None;
                return Ok(true);
            } else if dedup.len() == 1 {
                state.dock_items[idx] = dedup.pop().map(DockItem::App);
                return Ok(true);
            } else if let Some(DockItem::Folder(folder)) = &mut state.dock_items[idx] {
                folder.apps = dedup;
                return Ok(false);
            }
        }
    }
    Err(CoreError::NotFound(format!("klasor {folder_id}")))
}

/// Tekli widget ogesini yigina donusturur veya mevcut yigina yeni widget ekler.
pub fn add_widget_to_stack(
    state: &mut LauncherState,
    home_item_id: u64,
    slot: crate::model::WidgetSlot,
) -> Result<(), CoreError> {
    ensure_unlocked(state)?;
    let idx = state
        .home_items
        .iter()
        .position(|i| i.id == home_item_id)
        .ok_or_else(|| CoreError::NotFound(format!("oge {home_item_id}")))?;
    match &mut state.home_items[idx].kind {
        HomeItemKind::WidgetStack(stack) => {
            if stack.widgets.len() >= 8 {
                return Err(CoreError::LayoutInvalid(
                    "yiginda en fazla 8 widget olabilir".to_owned(),
                ));
            }
            if !stack.widgets.iter().any(|w| w.widget_id == slot.widget_id) {
                stack.widgets.push(slot);
                stack.active_index =
                    u16::try_from(stack.widgets.len().saturating_sub(1)).unwrap_or(0);
            }
            Ok(())
        }
        HomeItemKind::Widget {
            widget_id,
            provider_component,
        } => {
            let existing = crate::model::WidgetSlot {
                widget_id: *widget_id,
                provider_component: provider_component.clone(),
            };
            let stack_id = state.alloc_id();
            let mut widgets = vec![existing];
            if slot.widget_id != widgets[0].widget_id {
                widgets.push(slot);
            }
            let active_index = u16::try_from(widgets.len().saturating_sub(1)).unwrap_or(0);
            state.home_items[idx].kind = HomeItemKind::WidgetStack(crate::model::WidgetStackItem {
                id: stack_id,
                widgets,
                active_index,
            });
            Ok(())
        }
        _ => Err(CoreError::LayoutInvalid(
            "yalnizca widget ogesi yigina donusturulebilir".to_owned(),
        )),
    }
}

/// Widget yiginini gunceller: 1 widget kalirsa tekli Widgeta doner, 0 kalirsa kaldirilir.
pub fn update_widget_stack(
    state: &mut LauncherState,
    home_item_id: u64,
    widgets: Vec<crate::model::WidgetSlot>,
    active_index: u16,
) -> Result<(), CoreError> {
    ensure_unlocked(state)?;
    let idx = state
        .home_items
        .iter()
        .position(|i| i.id == home_item_id)
        .ok_or_else(|| CoreError::NotFound(format!("oge {home_item_id}")))?;
    if widgets.len() > 8 {
        return Err(CoreError::LayoutInvalid(
            "yiginda en fazla 8 widget olabilir".to_owned(),
        ));
    }
    match &mut state.home_items[idx].kind {
        HomeItemKind::WidgetStack(stack) => {
            if widgets.is_empty() {
                state.home_items.remove(idx);
                state.normalize_invariants();
            } else if widgets.len() == 1 {
                if let Some(sole) = widgets.into_iter().next() {
                    state.home_items[idx].kind = HomeItemKind::Widget {
                        widget_id: sole.widget_id,
                        provider_component: sole.provider_component,
                    };
                }
            } else {
                let max_idx = widgets.len().saturating_sub(1);
                stack.active_index =
                    u16::try_from(usize::from(active_index).min(max_idx)).unwrap_or(0);
                stack.widgets = widgets;
            }
            Ok(())
        }
        HomeItemKind::Widget { .. } if widgets.is_empty() => {
            state.home_items.remove(idx);
            state.normalize_invariants();
            Ok(())
        }
        _ => Err(CoreError::LayoutInvalid(
            "oge bir widget yigini degil".to_owned(),
        )),
    }
}

pub fn set_default_page(state: &mut LauncherState, page: u16) -> Result<(), CoreError> {
    state.normalize_invariants();
    if page >= state.page_count {
        return Err(CoreError::LayoutInvalid(format!("geçersiz sayfa: {page}")));
    }
    state.default_page = page;
    Ok(())
}

pub fn add_empty_page(state: &mut LauncherState) -> Result<u16, CoreError> {
    state.normalize_invariants();
    if state.page_count >= MAX_PAGES {
        return Err(CoreError::LayoutInvalid(
            "en fazla sayfa sayısına ulaşıldı".to_owned(),
        ));
    }
    state.page_count = state.page_count.saturating_add(1);
    Ok(state.page_count)
}

pub fn delete_empty_page(state: &mut LauncherState, page: u16) -> Result<u16, CoreError> {
    state.normalize_invariants();
    if state.page_count <= 1 {
        return Err(CoreError::LayoutInvalid(
            "en az bir sayfa kalmalı".to_owned(),
        ));
    }
    if page >= state.page_count {
        return Err(CoreError::LayoutInvalid(format!("geçersiz sayfa: {page}")));
    }
    if state.home_items.iter().any(|i| i.pos.page == page) {
        return Err(CoreError::LayoutInvalid(
            "yalnızca boş sayfalar silinebilir".to_owned(),
        ));
    }
    for item in &mut state.home_items {
        if item.pos.page > page {
            item.pos.page = item.pos.page.saturating_sub(1);
        }
    }
    state.page_count = state.page_count.saturating_sub(1);
    if state.default_page > page {
        state.default_page = state.default_page.saturating_sub(1);
    } else if state.default_page >= state.page_count {
        state.default_page = state.page_count.saturating_sub(1);
    }
    Ok(state.page_count)
}

pub fn set_dock_rows(state: &mut LauncherState, rows: u8) -> Result<(), CoreError> {
    if !(1..=2).contains(&rows) {
        return Err(CoreError::LayoutInvalid(
            "dock satır sayısı 1 veya 2 olmalı".to_owned(),
        ));
    }
    state.dock_rows = rows;
    let desired = usize::from(state.grid.dock_slots) * usize::from(rows);
    state.dock_items.resize(desired, None);
    Ok(())
}

pub fn set_swipe_up_action(
    state: &mut LauncherState,
    source: AppKey,
    target: Option<AppKey>,
) -> Result<(), CoreError> {
    state.swipe_up_actions.retain(|b| b.source != source);
    if let Some(target_key) = target {
        if state.swipe_up_actions.len() >= MAX_SWIPE_UP_BINDINGS {
            return Err(CoreError::LayoutInvalid(
                "çok fazla kaydırma eylemi".to_owned(),
            ));
        }
        state.swipe_up_actions.push(SwipeUpBinding {
            source,
            target: target_key,
        });
    }
    Ok(())
}

/// Grid satır/sütun/dock değişikliğinde hiçbir öğe kaybolmadan çarpışmasız yeniden yerleştirir.
pub fn resize_grid(state: &mut LauncherState, new_grid: GridConfig) -> Result<(), CoreError> {
    if new_grid.columns < 2 || new_grid.rows < 2 || new_grid.columns > 10 || new_grid.rows > 12 {
        return Err(CoreError::LayoutInvalid(
            "desteklenmeyen ızgara boyutu".to_owned(),
        ));
    }
    if new_grid.dock_slots > 7 {
        return Err(CoreError::LayoutInvalid(
            "dock slot sayısı en fazla 7 olabilir".to_owned(),
        ));
    }

    let old_slots = usize::from(state.grid.dock_slots).max(1);
    let new_slots = usize::from(new_grid.dock_slots);
    let rows = usize::from(state.dock_rows.clamp(1, 2));
    let old_dock = std::mem::take(&mut state.dock_items);
    let mut new_dock = vec![None; new_slots * rows];
    for r in 0..rows {
        for c in 0..old_slots.min(new_slots) {
            if let Some(item) = old_dock.get(r * old_slots + c) {
                new_dock[r * new_slots + c] = item.clone();
            }
        }
    }

    state.grid = new_grid;
    state.dock_items = new_dock;

    let old_items = std::mem::take(&mut state.home_items);
    let mut placed: Vec<HomeItem> = Vec::with_capacity(old_items.len());
    for mut item in old_items {
        let target = normalize_pos(item.pos, new_grid);
        item.pos = if fits_in_grid(target, new_grid) && !has_collision(&placed, target, None) {
            target
        } else {
            find_nearest_free_slot(&placed, new_grid, target, None)
        };
        placed.push(item);
    }
    state.home_items = placed;
    state.normalize_invariants();
    Ok(())
}

pub fn set_dock_item(
    state: &mut LauncherState,
    slot: u8,
    item: Option<DockItem>,
) -> Result<(), CoreError> {
    let idx = usize::from(slot);
    if idx >= state.dock_items.len() {
        return Err(CoreError::LayoutInvalid(format!(
            "geçersiz dock yuvası: {slot}"
        )));
    }
    state.dock_items[idx] = item;
    Ok(())
}

fn collect_placed_app_keys(state: &LauncherState) -> std::collections::HashSet<AppKey> {
    let mut present = std::collections::HashSet::new();
    for item in &state.home_items {
        match &item.kind {
            HomeItemKind::App(k) => {
                present.insert(k.clone());
            }
            HomeItemKind::Folder(f) => {
                for k in &f.apps {
                    present.insert(k.clone());
                }
            }
            HomeItemKind::Widget { .. }
            | HomeItemKind::Shortcut(_)
            | HomeItemKind::WidgetStack(_)
            | HomeItemKind::BuiltinWidget(_) => {}
        }
    }
    for slot in state.dock_items.iter().flatten() {
        match slot {
            DockItem::App(k) => {
                present.insert(k.clone());
            }
            DockItem::Folder(f) => {
                for k in &f.apps {
                    present.insert(k.clone());
                }
            }
        }
    }
    present
}

fn first_free_1x1_from_default(
    items: &[HomeItem],
    grid: GridConfig,
    default_page: u16,
    max_pages: u16,
) -> Option<GridPos> {
    if grid.columns == 0 || grid.rows == 0 {
        return None;
    }
    let start_page = default_page.min(max_pages.saturating_sub(1));
    let pages = (start_page..max_pages).chain(0..start_page);
    for page in pages {
        for r in 0..grid.rows {
            for c in 0..grid.columns {
                let cand = GridPos {
                    page,
                    col: c,
                    row: r,
                    span_x: 1,
                    span_y: 1,
                };
                if !has_collision(items, cand, None) {
                    return Some(cand);
                }
            }
        }
    }
    None
}

/// Places visible catalog apps not yet on home, in folders, or in dock onto available cells
/// up to `MAX_PAGES`. Never mutates existing items; returns the number of apps placed.
pub fn reconcile_home_only_apps(state: &mut LauncherState) -> u16 {
    if state.grid.columns == 0 || state.grid.rows == 0 {
        return 0;
    }
    let present = collect_placed_app_keys(state);
    let mut missing: Vec<(String, AppKey)> = state
        .apps
        .iter()
        .filter(|a| !a.is_hidden && !present.contains(&a.key))
        .map(|a| {
            (
                crate::catalog::display_label(a).to_lowercase(),
                a.key.clone(),
            )
        })
        .collect();
    missing.sort_by(|a, b| {
        a.0.cmp(&b.0)
            .then_with(|| a.1.package_name.cmp(&b.1.package_name))
    });

    let mut placed: u16 = 0;
    for (_, key) in missing {
        let Some(pos) = first_free_1x1_from_default(
            &state.home_items,
            state.grid,
            state.default_page,
            MAX_PAGES,
        ) else {
            break;
        };
        let id = state.alloc_id();
        state.home_items.push(HomeItem {
            id,
            pos,
            kind: HomeItemKind::App(key),
        });
        placed = placed.saturating_add(1);
    }
    if placed > 0 {
        state.normalize_invariants();
    }
    placed
}

pub fn set_workspace_mode(
    state: &mut LauncherState,
    mode: crate::model::WorkspaceMode,
) -> Result<u16, CoreError> {
    let placed = if mode == crate::model::WorkspaceMode::HomeOnly {
        reconcile_home_only_apps(state)
    } else {
        0
    };
    state.settings.workspace_mode = mode;
    state.normalize_invariants();
    Ok(placed)
}

pub fn set_at_a_glance_config(
    state: &mut LauncherState,
    enabled: bool,
    slots: Vec<crate::model::AtAGlanceSlot>,
) {
    state.settings.at_a_glance_enabled = enabled;
    state.settings.at_a_glance_slots = crate::model::normalize_at_a_glance_slots(&slots);
}

fn validate_builtin_widget_fields(label: &str, note: &str) -> Result<(String, String), CoreError> {
    let clean_label = label.trim().to_owned();
    if clean_label.chars().count() > crate::model::MAX_BUILTIN_WIDGET_LABEL_CHARS {
        return Err(CoreError::LayoutInvalid(format!(
            "widget etiketi en fazla {} karakter olabilir",
            crate::model::MAX_BUILTIN_WIDGET_LABEL_CHARS
        )));
    }
    if note.chars().count() > crate::model::MAX_BUILTIN_WIDGET_NOTE_CHARS {
        return Err(CoreError::LayoutInvalid(format!(
            "widget notu en fazla {} karakter olabilir",
            crate::model::MAX_BUILTIN_WIDGET_NOTE_CHARS
        )));
    }
    Ok((clean_label, note.to_owned()))
}

pub fn place_builtin_widget(
    state: &mut LauncherState,
    mut widget: crate::model::BuiltinWidgetItem,
    preferred: GridPos,
) -> Result<(u64, GridPos), CoreError> {
    let (label, note) = validate_builtin_widget_fields(&widget.label, &widget.note)?;
    widget.label = label;
    widget.note = note;
    if widget.id == 0 {
        widget.id = state.alloc_id();
    }
    place_item(state, HomeItemKind::BuiltinWidget(widget), preferred)
}

pub fn update_builtin_widget(
    state: &mut LauncherState,
    home_item_id: u64,
    kind: crate::model::BuiltinWidgetKind,
    style: crate::model::BuiltinWidgetStyle,
    label: String,
    note: String,
    target_epoch_ms: Option<i64>,
) -> Result<(), CoreError> {
    let (clean_label, clean_note) = validate_builtin_widget_fields(&label, &note)?;
    let idx = state
        .home_items
        .iter()
        .position(|i| i.id == home_item_id)
        .ok_or_else(|| CoreError::NotFound(format!("home item {home_item_id}")))?;
    match &mut state.home_items[idx].kind {
        HomeItemKind::BuiltinWidget(bw) => {
            bw.kind = kind;
            bw.style = style;
            bw.label = clean_label;
            bw.note = clean_note;
            bw.target_epoch_ms = target_epoch_ms;
            Ok(())
        }
        _ => Err(CoreError::LayoutInvalid(
            "oge bir yerlesik widget degil".to_owned(),
        )),
    }
}

pub fn reorder_pages(state: &mut LauncherState, order: Vec<u16>) -> Result<(), CoreError> {
    state.normalize_invariants();
    let count = usize::from(state.page_count);
    if order.len() != count {
        return Err(CoreError::LayoutInvalid(
            "sayfa sirasi tum sayfalari icermeli".to_owned(),
        ));
    }
    let mut seen = vec![false; count];
    // order[new_index] = old_index; old_to_new[old_index] = new_index
    let mut old_to_new = vec![0u16; count];
    for (new_idx, &old_idx) in order.iter().enumerate() {
        let old_usize = usize::from(old_idx);
        if old_usize >= count || seen[old_usize] {
            return Err(CoreError::LayoutInvalid(
                "gecersiz sayfa permutasyonu".to_owned(),
            ));
        }
        seen[old_usize] = true;
        old_to_new[old_usize] = u16::try_from(new_idx).unwrap_or(0);
    }
    for item in &mut state.home_items {
        item.pos.page = old_to_new[usize::from(item.pos.page)];
    }
    state.default_page = old_to_new[usize::from(state.default_page)];
    Ok(())
}

/// Deletes a page atomically. If the page has items, `target_page` must be a distinct valid
/// page with enough free space for every relocated item; otherwise zero mutations occur.
pub fn delete_page_with_relocate(
    state: &mut LauncherState,
    page: u16,
    target_page: Option<u16>,
) -> Result<u16, CoreError> {
    state.normalize_invariants();
    if state.page_count <= 1 {
        return Err(CoreError::LayoutInvalid(
            "en az bir sayfa kalmalı".to_owned(),
        ));
    }
    if page >= state.page_count {
        return Err(CoreError::LayoutInvalid(format!("geçersiz sayfa: {page}")));
    }

    let has_items = state.home_items.iter().any(|i| i.pos.page == page);
    if !has_items {
        return delete_empty_page(state, page);
    }

    let dest = target_page.ok_or_else(|| {
        CoreError::LayoutInvalid("dolu sayfa silinirken hedef sayfa secilmeli".to_owned())
    })?;
    if dest >= state.page_count || dest == page {
        return Err(CoreError::LayoutInvalid(format!(
            "gecersiz hedef sayfa: {dest}"
        )));
    }

    // Atomic staging: try placing every item from `page` onto `dest` only.
    let mut staged: Vec<HomeItem> = state
        .home_items
        .iter()
        .filter(|i| i.pos.page != page)
        .cloned()
        .collect();
    let to_move: Vec<HomeItem> = state
        .home_items
        .iter()
        .filter(|i| i.pos.page == page)
        .cloned()
        .collect();

    for mut moving in to_move {
        let span_x = moving.pos.span_x.max(1).min(state.grid.columns.max(1));
        let span_y = moving.pos.span_y.max(1).min(state.grid.rows.max(1));
        if span_x > state.grid.columns || span_y > state.grid.rows {
            return Err(CoreError::LayoutInvalid(
                "hedef sayfada yeterli yer yok".to_owned(),
            ));
        }
        let max_col = state.grid.columns.saturating_sub(span_x);
        let max_row = state.grid.rows.saturating_sub(span_y);
        let mut placed_pos: Option<GridPos> = None;
        for r in 0..=max_row {
            for c in 0..=max_col {
                let cand = GridPos {
                    page: dest,
                    col: c,
                    row: r,
                    span_x,
                    span_y,
                };
                if !has_collision(&staged, cand, None) {
                    placed_pos = Some(cand);
                    break;
                }
            }
            if placed_pos.is_some() {
                break;
            }
        }
        let Some(pos) = placed_pos else {
            return Err(CoreError::LayoutInvalid(
                "hedef sayfada yeterli yer yok".to_owned(),
            ));
        };
        moving.pos = pos;
        staged.push(moving);
    }

    for item in &mut staged {
        if item.pos.page > page {
            item.pos.page = item.pos.page.saturating_sub(1);
        }
    }
    state.home_items = staged;
    state.page_count = state.page_count.saturating_sub(1);
    if state.default_page == page {
        state.default_page = if dest > page {
            dest.saturating_sub(1)
        } else {
            dest
        };
    } else if state.default_page > page {
        state.default_page = state.default_page.saturating_sub(1);
    }
    if state.default_page >= state.page_count {
        state.default_page = state.page_count.saturating_sub(1);
    }
    Ok(state.page_count)
}

pub fn set_app_locale(state: &mut LauncherState, locale_tag: String) -> Result<(), CoreError> {
    if !crate::model::is_valid_locale_tag(&locale_tag) {
        return Err(CoreError::LayoutInvalid(format!(
            "desteklenmeyen dil kodu: {locale_tag}"
        )));
    }
    state.settings.app_locale = locale_tag;
    Ok(())
}

#[cfg(test)]
#[allow(clippy::unwrap_used, clippy::expect_used)]
mod tests {
    use super::*;

    fn app_key(id: &str) -> AppKey {
        AppKey {
            package_name: id.to_owned(),
            activity_name: ".Main".to_owned(),
            user_serial: 0,
        }
    }

    fn cell(page: u16, col: u8, row: u8) -> GridPos {
        GridPos {
            page,
            col,
            row,
            span_x: 1,
            span_y: 1,
        }
    }

    #[test]
    fn collision_pushes_new_item_to_nearest_free_cell() {
        let mut s = LauncherState::default();
        let (_, p1) = place_item(&mut s, HomeItemKind::App(app_key("a")), cell(0, 0, 0)).unwrap();
        let (_, p2) = place_item(&mut s, HomeItemKind::App(app_key("b")), cell(0, 0, 0)).unwrap();
        assert_eq!(p1, cell(0, 0, 0));
        assert_ne!(p2, p1);
        assert!(!rects_overlap(p1, p2));
    }

    #[test]
    fn full_page_overflows_to_next_page() {
        let mut s = LauncherState {
            grid: GridConfig {
                columns: 2,
                rows: 2,
                dock_slots: 2,
            },
            dock_items: vec![None; 2],
            ..Default::default()
        };
        for i in 0..5 {
            place_item(
                &mut s,
                HomeItemKind::App(app_key(&format!("a{i}"))),
                cell(0, 0, 0),
            )
            .unwrap();
        }
        assert!(s.home_items.iter().any(|item| item.pos.page == 1));
        assert_eq!(s.page_count, 2);
    }

    #[test]
    fn shrinking_grid_keeps_every_item_without_overlap() {
        let mut s = LauncherState {
            grid: GridConfig {
                columns: 5,
                rows: 5,
                dock_slots: 4,
            },
            ..Default::default()
        };
        place_item(&mut s, HomeItemKind::App(app_key("a")), cell(0, 4, 4)).unwrap();
        place_item(&mut s, HomeItemKind::App(app_key("b")), cell(0, 0, 0)).unwrap();
        place_item(
            &mut s,
            HomeItemKind::Widget {
                widget_id: 7,
                provider_component: "w".to_owned(),
            },
            GridPos {
                page: 0,
                col: 1,
                row: 1,
                span_x: 4,
                span_y: 2,
            },
        )
        .unwrap();

        resize_grid(
            &mut s,
            GridConfig {
                columns: 3,
                rows: 3,
                dock_slots: 3,
            },
        )
        .unwrap();
        assert_eq!(s.home_items.len(), 3);
        for (i, a) in s.home_items.iter().enumerate() {
            assert!(fits_in_grid(a.pos, s.grid));
            for b in s.home_items.iter().skip(i + 1) {
                assert!(!rects_overlap(a.pos, b.pos));
            }
        }
    }

    #[test]
    fn folder_creation_merges_two_apps() {
        let mut s = LauncherState::default();
        let (id1, _) = place_item(&mut s, HomeItemKind::App(app_key("a")), cell(0, 0, 0)).unwrap();
        let (id2, _) = place_item(&mut s, HomeItemKind::App(app_key("b")), cell(0, 1, 0)).unwrap();
        let fid = create_folder_from_pair(&mut s, id1, id2, "Sosyal".to_owned()).unwrap();
        assert_eq!(fid, id1);
        assert_eq!(s.home_items.len(), 1);
        match &s.home_items[0].kind {
            HomeItemKind::Folder(f) => {
                assert_eq!(f.title, "Sosyal");
                assert_eq!(f.apps.len(), 2);
                assert!(!f.cover_mode);
            }
            _ => unreachable!(),
        }
    }

    #[test]
    fn folder_rename_cover_and_auto_dissolve() {
        let mut s = LauncherState::default();
        let ka = app_key("a");
        let kb = app_key("b");
        let kc = app_key("c");
        let (id1, _) = place_item(&mut s, HomeItemKind::App(ka.clone()), cell(0, 0, 0)).unwrap();
        let (id2, _) = place_item(&mut s, HomeItemKind::App(kb.clone()), cell(0, 1, 0)).unwrap();
        let (id3, _) = place_item(&mut s, HomeItemKind::App(kc.clone()), cell(0, 2, 0)).unwrap();
        let item_id = create_folder_from_pair(&mut s, id1, id2, "İlk".to_owned()).unwrap();
        create_folder_from_pair(&mut s, item_id, id3, "İlk".to_owned()).unwrap();

        let inner_fid = match &s.home_items[0].kind {
            HomeItemKind::Folder(f) => f.id,
            _ => unreachable!(),
        };
        rename_folder(&mut s, inner_fid, "Fotoğraf".to_owned()).unwrap();
        set_folder_cover_mode(&mut s, inner_fid, true).unwrap();
        match &s.home_items[0].kind {
            HomeItemKind::Folder(f) => {
                assert_eq!(f.title, "Fotoğraf");
                assert!(f.cover_mode);
            }
            _ => unreachable!(),
        }

        // 3 -> 2: klasör korunur
        assert!(!remove_app_from_folder(&mut s, inner_fid, &kb).unwrap());
        assert!(matches!(s.home_items[0].kind, HomeItemKind::Folder(_)));

        // 2 -> 1: klasör otomatik çözülür
        assert!(remove_app_from_folder(&mut s, inner_fid, &ka).unwrap());
        assert_eq!(s.home_items[0].kind, HomeItemKind::App(kc));
    }

    #[test]
    fn pages_add_delete_and_default_shift() {
        let mut s = LauncherState::default();
        assert_eq!(add_empty_page(&mut s).unwrap(), 2);
        assert_eq!(add_empty_page(&mut s).unwrap(), 3);
        place_item(&mut s, HomeItemKind::App(app_key("p2")), cell(2, 0, 0)).unwrap();
        set_default_page(&mut s, 2).unwrap();

        // Boş olmayan sayfa silinemez
        assert!(delete_empty_page(&mut s, 2).is_err());

        // Boş sayfa 1 silinince sayfa 2 -> 1'e kayar ve default_page de 1 olur
        assert_eq!(delete_empty_page(&mut s, 1).unwrap(), 2);
        assert_eq!(s.default_page, 1);
        assert_eq!(s.home_items[0].pos.page, 1);
    }

    #[test]
    fn dock_rows_resize_and_swipe_up_bindings() {
        let mut s = LauncherState::default();
        set_dock_rows(&mut s, 2).unwrap();
        assert_eq!(s.dock_items.len(), 8);
        set_dock_item(&mut s, 0, Some(DockItem::App(app_key("r0c0")))).unwrap();
        set_dock_item(&mut s, 4, Some(DockItem::App(app_key("r1c0")))).unwrap();

        resize_grid(
            &mut s,
            GridConfig {
                columns: 4,
                rows: 5,
                dock_slots: 5,
            },
        )
        .unwrap();
        assert_eq!(s.dock_items.len(), 10);
        assert_eq!(s.dock_items[0], Some(DockItem::App(app_key("r0c0"))));
        assert_eq!(s.dock_items[5], Some(DockItem::App(app_key("r1c0"))));

        let src = app_key("cam");
        let dst = app_key("gal");
        set_swipe_up_action(&mut s, src.clone(), Some(dst.clone())).unwrap();
        assert_eq!(s.swipe_up_actions.len(), 1);
        assert_eq!(s.swipe_up_actions[0].target, dst);
        set_swipe_up_action(&mut s, src, None).unwrap();
        assert!(s.swipe_up_actions.is_empty());
    }

    #[test]
    fn folder_style_clamps_and_syncs_cover_mode() {
        let mut s = LauncherState::default();
        let (id1, _) = place_item(&mut s, HomeItemKind::App(app_key("a")), cell(0, 0, 0)).unwrap();
        let (id2, _) = place_item(&mut s, HomeItemKind::App(app_key("b")), cell(0, 1, 0)).unwrap();
        create_folder_from_pair(&mut s, id1, id2, "Stil".to_owned()).unwrap();
        let fid = match &s.home_items[0].kind {
            HomeItemKind::Folder(f) => f.id,
            _ => unreachable!(),
        };
        update_folder_style(
            &mut s,
            fid,
            crate::model::FolderPreviewStyle::Cover,
            crate::model::FolderShape::Circle,
            Some(0xFF22_4466),
            250,
            9,
            Some(false),
            crate::model::FolderSortMode::AlphaTr,
        )
        .unwrap();
        match &s.home_items[0].kind {
            HomeItemKind::Folder(f) => {
                assert!(f.cover_mode);
                assert_eq!(f.preview_style, crate::model::FolderPreviewStyle::Cover);
                assert_eq!(f.shape, crate::model::FolderShape::Circle);
                assert_eq!(f.bg_color_argb, Some(0xFF22_4466));
                assert_eq!(f.bg_alpha_percent, 100);
                assert_eq!(f.open_columns, 5);
                assert_eq!(f.show_labels_in_open, Some(false));
                assert_eq!(f.sort_mode, crate::model::FolderSortMode::AlphaTr);
            }
            _ => unreachable!(),
        }
    }

    #[test]
    fn set_folder_apps_reorders_dedups_and_dissolves_home_and_dock() {
        let mut s = LauncherState::default();
        let ka = app_key("a");
        let kb = app_key("b");
        let kc = app_key("c");
        let (id1, _) = place_item(&mut s, HomeItemKind::App(ka.clone()), cell(0, 0, 0)).unwrap();
        let (id2, _) = place_item(&mut s, HomeItemKind::App(kb.clone()), cell(0, 1, 0)).unwrap();
        create_folder_from_pair(&mut s, id1, id2, "Ev".to_owned()).unwrap();
        let hfid = match &s.home_items[0].kind {
            HomeItemKind::Folder(f) => f.id,
            _ => unreachable!(),
        };
        add_app_to_folder(&mut s, hfid, kc.clone()).unwrap();
        add_app_to_folder(&mut s, hfid, kc.clone()).unwrap();
        assert!(!set_folder_apps(&mut s, hfid, vec![kc.clone(), ka.clone(), kc.clone()]).unwrap());
        match &s.home_items[0].kind {
            HomeItemKind::Folder(f) => assert_eq!(f.apps, vec![kc.clone(), ka.clone()]),
            _ => unreachable!(),
        }
        assert!(set_folder_apps(&mut s, hfid, vec![kc.clone()]).unwrap());
        assert_eq!(s.home_items[0].kind, HomeItemKind::App(kc.clone()));

        let dfid = s.alloc_id();
        s.dock_items[0] = Some(DockItem::Folder(FolderItem {
            id: dfid,
            title: "Dock".to_owned(),
            apps: vec![ka.clone(), kb],
            ..Default::default()
        }));
        assert!(set_folder_apps(&mut s, dfid, vec![ka.clone()]).unwrap());
        assert_eq!(s.dock_items[0], Some(DockItem::App(ka.clone())));

        let dfid2 = s.alloc_id();
        s.dock_items[1] = Some(DockItem::Folder(FolderItem {
            id: dfid2,
            title: "Bos".to_owned(),
            apps: vec![ka, kc],
            ..Default::default()
        }));
        assert!(set_folder_apps(&mut s, dfid2, Vec::new()).unwrap());
        assert_eq!(s.dock_items[1], None);
    }

    #[test]
    fn layout_lock_blocks_move_remove_folder_and_stack_mutations() {
        let mut s = LauncherState::default();
        let (id1, _) = place_item(&mut s, HomeItemKind::App(app_key("a")), cell(0, 0, 0)).unwrap();
        let (id2, _) = place_item(&mut s, HomeItemKind::App(app_key("b")), cell(0, 1, 0)).unwrap();
        let (wid, _) = place_item(
            &mut s,
            HomeItemKind::Widget {
                widget_id: 10,
                provider_component: "com.a/.W".to_owned(),
            },
            cell(0, 0, 1),
        )
        .unwrap();
        s.settings.layout_locked = true;
        assert!(move_item(&mut s, id1, cell(0, 2, 2)).is_err());
        assert!(remove_item(&mut s, id1).is_err());
        assert!(create_folder_from_pair(&mut s, id1, id2, "F".to_owned()).is_err());
        assert!(
            add_widget_to_stack(
                &mut s,
                wid,
                crate::model::WidgetSlot {
                    widget_id: 11,
                    provider_component: "com.b/.W".to_owned(),
                }
            )
            .is_err()
        );
    }

    #[test]
    fn widget_stack_promotes_reorders_and_demotes_cleanly() {
        let mut s = LauncherState::default();
        let (wid, _) = place_item(
            &mut s,
            HomeItemKind::Widget {
                widget_id: 10,
                provider_component: "com.a/.W".to_owned(),
            },
            cell(0, 0, 0),
        )
        .unwrap();
        let s2 = crate::model::WidgetSlot {
            widget_id: 20,
            provider_component: "com.b/.W".to_owned(),
        };
        add_widget_to_stack(&mut s, wid, s2.clone()).unwrap();
        match &s.home_items[0].kind {
            HomeItemKind::WidgetStack(st) => {
                assert_eq!(st.widgets.len(), 2);
                assert_eq!(st.active_index, 1);
            }
            _ => unreachable!(),
        }
        update_widget_stack(&mut s, wid, vec![s2.clone()], 5).unwrap();
        match &s.home_items[0].kind {
            HomeItemKind::Widget { widget_id, .. } => assert_eq!(*widget_id, 20),
            _ => unreachable!(),
        }
        add_widget_to_stack(
            &mut s,
            wid,
            crate::model::WidgetSlot {
                widget_id: 30,
                provider_component: "com.c/.W".to_owned(),
            },
        )
        .unwrap();
        update_widget_stack(&mut s, wid, Vec::new(), 0).unwrap();
        assert!(s.home_items.is_empty());
    }

    #[test]
    fn workspace_mode_home_only_reconciles_missing_and_restores_drawer_losslessly() {
        let mut s = LauncherState::default();
        let k1 = app_key("com.one");
        let k2 = app_key("com.two");
        let k3 = app_key("com.three");
        let k_hidden = app_key("com.hidden");
        s.apps = vec![
            crate::model::AppCatalogEntry {
                key: k1.clone(),
                label: "Alpha".to_owned(),
                custom_label: None,
                is_archived: false,
                is_hidden: false,
                last_update_time_ms: 1,
            },
            crate::model::AppCatalogEntry {
                key: k2.clone(),
                label: "Beta".to_owned(),
                custom_label: None,
                is_archived: false,
                is_hidden: false,
                last_update_time_ms: 1,
            },
            crate::model::AppCatalogEntry {
                key: k3.clone(),
                label: "Gamma".to_owned(),
                custom_label: None,
                is_archived: false,
                is_hidden: false,
                last_update_time_ms: 1,
            },
            crate::model::AppCatalogEntry {
                key: k_hidden,
                label: "Hidden".to_owned(),
                custom_label: None,
                is_archived: false,
                is_hidden: true,
                last_update_time_ms: 1,
            },
        ];
        s.dock_items[0] = Some(DockItem::App(k1));
        place_item(&mut s, HomeItemKind::App(k2), cell(0, 0, 0)).unwrap();

        let placed = set_workspace_mode(&mut s, crate::model::WorkspaceMode::HomeOnly).unwrap();
        assert_eq!(placed, 1);
        assert_eq!(
            s.settings.workspace_mode,
            crate::model::WorkspaceMode::HomeOnly
        );
        assert_eq!(s.home_items.len(), 2);

        // Syncing a new app in HomeOnly auto-places it without duplicates.
        let mut incoming: Vec<crate::model::AppEntry> = s
            .apps
            .iter()
            .map(|a| crate::model::AppEntry {
                package_name: a.key.package_name.clone(),
                activity_name: a.key.activity_name.clone(),
                label: a.label.clone(),
                user_serial: a.key.user_serial,
                is_archived: a.is_archived,
            })
            .collect();
        incoming.push(crate::model::AppEntry {
            package_name: "com.four".to_owned(),
            activity_name: ".Main".to_owned(),
            label: "Delta".to_owned(),
            user_serial: 0,
            is_archived: false,
        });
        crate::catalog::sync_catalog(&mut s, &incoming, 2);
        assert_eq!(s.home_items.len(), 3);

        // Switching back to Drawer keeps all placed items.
        let back = set_workspace_mode(&mut s, crate::model::WorkspaceMode::Drawer).unwrap();
        assert_eq!(back, 0);
        assert_eq!(s.home_items.len(), 3);
    }

    #[test]
    fn at_a_glance_dedups_and_caps_at_five() {
        let mut s = LauncherState::default();
        use crate::model::AtAGlanceSlot;
        set_at_a_glance_config(
            &mut s,
            true,
            vec![
                AtAGlanceSlot::Battery,
                AtAGlanceSlot::Date,
                AtAGlanceSlot::Battery,
                AtAGlanceSlot::DigitalClock,
                AtAGlanceSlot::DayProgress,
                AtAGlanceSlot::SearchShortcut,
                AtAGlanceSlot::Flashlight,
            ],
        );
        assert_eq!(
            s.settings.at_a_glance_slots,
            vec![
                AtAGlanceSlot::Battery,
                AtAGlanceSlot::Date,
                AtAGlanceSlot::DigitalClock,
                AtAGlanceSlot::DayProgress,
                AtAGlanceSlot::SearchShortcut,
            ]
        );
    }

    #[test]
    fn builtin_widget_place_update_and_bounds() {
        let mut s = LauncherState::default();
        let (id, _) = place_builtin_widget(
            &mut s,
            crate::model::BuiltinWidgetItem {
                id: 0,
                kind: crate::model::BuiltinWidgetKind::QuickNote,
                style: crate::model::BuiltinWidgetStyle::Glass,
                label: "Todo".to_owned(),
                note: "Buy milk".to_owned(),
                target_epoch_ms: None,
            },
            GridPos {
                page: 0,
                col: 0,
                row: 0,
                span_x: 2,
                span_y: 1,
            },
        )
        .unwrap();

        update_builtin_widget(
            &mut s,
            id,
            crate::model::BuiltinWidgetKind::Countdown,
            crate::model::BuiltinWidgetStyle::Minimal,
            "Trip".to_owned(),
            String::new(),
            Some(1_900_000_000_000),
        )
        .unwrap();
        assert!(matches!(
            &s.home_items[0].kind,
            HomeItemKind::BuiltinWidget(bw) if bw.kind == crate::model::BuiltinWidgetKind::Countdown && bw.label == "Trip"
        ));

        let too_long_label = "x".repeat(81);
        assert!(
            update_builtin_widget(
                &mut s,
                id,
                crate::model::BuiltinWidgetKind::QuickNote,
                crate::model::BuiltinWidgetStyle::Tonal,
                too_long_label,
                String::new(),
                None,
            )
            .is_err()
        );
        let too_long_note = "y".repeat(513);
        assert!(
            update_builtin_widget(
                &mut s,
                id,
                crate::model::BuiltinWidgetKind::QuickNote,
                crate::model::BuiltinWidgetStyle::Tonal,
                "Ok".to_owned(),
                too_long_note,
                None,
            )
            .is_err()
        );
    }

    #[test]
    fn reorder_and_relocate_delete_pages_are_atomic() {
        let mut s = LauncherState::default();
        add_empty_page(&mut s).unwrap();
        add_empty_page(&mut s).unwrap();
        let (id0, _) = place_item(&mut s, HomeItemKind::App(app_key("a")), cell(0, 0, 0)).unwrap();
        let (id2, _) = place_item(&mut s, HomeItemKind::App(app_key("b")), cell(2, 0, 0)).unwrap();
        set_default_page(&mut s, 2).unwrap();

        // Invalid permutations rejected
        assert!(reorder_pages(&mut s, vec![0, 0, 1]).is_err());
        assert!(reorder_pages(&mut s, vec![0, 1]).is_err());

        // Move page 2 to front, 0 to index 1, 1 to index 2
        reorder_pages(&mut s, vec![2, 0, 1]).unwrap();
        assert_eq!(s.default_page, 0);
        assert_eq!(
            s.home_items.iter().find(|i| i.id == id2).unwrap().pos.page,
            0
        );
        assert_eq!(
            s.home_items.iter().find(|i| i.id == id0).unwrap().pos.page,
            1
        );

        // Relocate non-empty page 1 onto page 0 and delete page 1
        assert_eq!(delete_page_with_relocate(&mut s, 1, Some(0)).unwrap(), 2);
        assert_eq!(
            s.home_items.iter().find(|i| i.id == id0).unwrap().pos.page,
            0
        );

        // Insufficient space rejects atomically without partial mutation
        let mut tight = LauncherState {
            grid: GridConfig {
                columns: 2,
                rows: 2,
                dock_slots: 2,
            },
            dock_items: vec![None; 2],
            page_count: 2,
            ..Default::default()
        };
        for r in 0..2 {
            for c in 0..2 {
                place_item(
                    &mut tight,
                    HomeItemKind::App(app_key(&format!("p0_{r}_{c}"))),
                    cell(0, c, r),
                )
                .unwrap();
            }
        }
        place_item(
            &mut tight,
            HomeItemKind::App(app_key("p1_0")),
            cell(1, 0, 0),
        )
        .unwrap();
        let snap = tight.clone();
        assert!(delete_page_with_relocate(&mut tight, 1, Some(0)).is_err());
        assert_eq!(tight, snap);
    }

    #[test]
    fn set_app_locale_validates_tags() {
        let mut s = LauncherState::default();
        set_app_locale(&mut s, "tr".to_owned()).unwrap();
        assert_eq!(s.settings.app_locale, "tr");
        set_app_locale(&mut s, "en".to_owned()).unwrap();
        assert_eq!(s.settings.app_locale, "en");
        set_app_locale(&mut s, String::new()).unwrap();
        assert_eq!(s.settings.app_locale, "");
        assert!(set_app_locale(&mut s, "de".to_owned()).is_err());
        assert_eq!(s.settings.app_locale, "");
    }
}
