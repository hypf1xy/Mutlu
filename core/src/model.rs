use serde::{Deserialize, Serialize};

use crate::error::CoreError;
use crate::schema_v1;
use crate::schema_v2;
use crate::schema_v3;

pub const SCHEMA_VERSION: u32 = 3;
pub const IPC_PROTOCOL_VERSION: u32 = 1;

/// Kopru sozlesmesi - Kotlin PostcardCodec ile alan sirasi birebir korunur.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct AppEntry {
    pub package_name: String,
    pub activity_name: String,
    pub label: String,
    pub user_serial: u64,
    pub is_archived: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub struct AppKey {
    pub package_name: String,
    pub activity_name: String,
    pub user_serial: u64,
}

impl AppKey {
    pub fn from_entry(entry: &AppEntry) -> Self {
        Self {
            package_name: entry.package_name.clone(),
            activity_name: entry.activity_name.clone(),
            user_serial: entry.user_serial,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct AppCatalogEntry {
    pub key: AppKey,
    pub label: String,
    pub custom_label: Option<String>,
    pub is_archived: bool,
    pub is_hidden: bool,
    pub last_update_time_ms: u64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct CatalogDiff {
    pub added: u32,
    pub updated: u32,
    pub removed: u32,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub struct GridConfig {
    pub columns: u8,
    pub rows: u8,
    pub dock_slots: u8,
}

impl Default for GridConfig {
    fn default() -> Self {
        Self {
            columns: 4,
            rows: 5,
            dock_slots: 4,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub struct GridPos {
    pub page: u16,
    pub col: u8,
    pub row: u8,
    pub span_x: u8,
    pub span_y: u8,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
pub enum FolderPreviewStyle {
    #[default]
    Grid2x2,
    Grid3x3,
    Cover,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
pub enum FolderShape {
    #[default]
    System,
    MatchIconShape,
    Circle,
    RoundedSquare,
    Transparent,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
pub enum FolderSortMode {
    #[default]
    Custom,
    AlphaTr,
    MostUsed,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct FolderItem {
    pub id: u64,
    pub title: String,
    pub apps: Vec<AppKey>,
    pub cover_mode: bool,
    pub preview_style: FolderPreviewStyle,
    pub shape: FolderShape,
    pub bg_color_argb: Option<u32>,
    pub bg_alpha_percent: u8,
    pub open_columns: u8,
    pub show_labels_in_open: Option<bool>,
    pub sort_mode: FolderSortMode,
}

impl Default for FolderItem {
    fn default() -> Self {
        Self {
            id: 0,
            title: String::new(),
            apps: Vec::new(),
            cover_mode: false,
            preview_style: FolderPreviewStyle::Grid2x2,
            shape: FolderShape::System,
            bg_color_argb: None,
            bg_alpha_percent: 85,
            open_columns: 0,
            show_labels_in_open: None,
            sort_mode: FolderSortMode::Custom,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ShortcutRef {
    pub package_name: String,
    pub shortcut_id: String,
    pub user_serial: u64,
    pub label: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct WidgetSlot {
    pub widget_id: i32,
    pub provider_component: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct WidgetStackItem {
    pub id: u64,
    pub widgets: Vec<WidgetSlot>,
    pub active_index: u16,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct SwipeUpBinding {
    pub source: AppKey,
    pub target: AppKey,
}

/// Ordinaller: App=0, Folder=1, Widget=2, Shortcut=3, WidgetStack=4.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub enum HomeItemKind {
    App(AppKey),
    Folder(FolderItem),
    Widget {
        widget_id: i32,
        provider_component: String,
    },
    Shortcut(ShortcutRef),
    WidgetStack(WidgetStackItem),
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct HomeItem {
    pub id: u64,
    pub pos: GridPos,
    pub kind: HomeItemKind,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub enum DockItem {
    App(AppKey),
    Folder(FolderItem),
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum ThemeMode {
    System,
    Light,
    Dark,
    Amoled,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum IconShape {
    System,
    Circle,
    Squircle,
    RoundedSquare,
    Teardrop,
    Hexagon,
    Cookie,
    Flower,
    Shield,
    PillSquare,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct LauncherSettings {
    pub theme_mode: ThemeMode,
    pub use_dynamic_color: bool,
    pub icon_shape: IconShape,
    pub icon_scale_percent: u8,
    pub show_home_labels: bool,
    pub show_drawer_labels: bool,
    pub themed_icons: bool,
    pub blur_enabled: bool,
    pub search_bar_bottom: bool,
    pub icon_pack_package: Option<String>,
    pub notification_dots: bool,
    pub double_tap_lock: bool,
    pub layout_locked: bool,
    pub default_folder_preview: FolderPreviewStyle,
    pub default_folder_shape: FolderShape,
    pub default_folder_columns: u8,
}

impl Default for LauncherSettings {
    fn default() -> Self {
        Self {
            theme_mode: ThemeMode::System,
            use_dynamic_color: true,
            icon_shape: IconShape::System,
            icon_scale_percent: 100,
            show_home_labels: true,
            show_drawer_labels: true,
            themed_icons: false,
            blur_enabled: true,
            search_bar_bottom: false,
            icon_pack_package: None,
            notification_dots: false,
            double_tap_lock: false,
            layout_locked: false,
            default_folder_preview: FolderPreviewStyle::Grid2x2,
            default_folder_shape: FolderShape::System,
            default_folder_columns: 4,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct UsageStat {
    pub key: AppKey,
    pub score: f64,
    pub last_launch_ms: u64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct LauncherState {
    pub schema_version: u32,
    pub grid: GridConfig,
    pub settings: LauncherSettings,
    pub apps: Vec<AppCatalogEntry>,
    pub home_items: Vec<HomeItem>,
    pub dock_items: Vec<Option<DockItem>>,
    pub usage: Vec<UsageStat>,
    pub next_id: u64,
    pub default_page: u16,
    pub page_count: u16,
    pub dock_rows: u8,
    pub swipe_up_actions: Vec<SwipeUpBinding>,
}

impl Default for LauncherState {
    fn default() -> Self {
        let grid = GridConfig::default();
        Self {
            schema_version: SCHEMA_VERSION,
            grid,
            settings: LauncherSettings::default(),
            apps: Vec::new(),
            home_items: Vec::new(),
            dock_items: vec![None; usize::from(grid.dock_slots)],
            usage: Vec::new(),
            next_id: 1,
            default_page: 0,
            page_count: 1,
            dock_rows: 1,
            swipe_up_actions: Vec::new(),
        }
    }
}

fn normalize_folder(f: &mut FolderItem) {
    f.bg_alpha_percent = f.bg_alpha_percent.min(100);
    if f.open_columns != 0 {
        f.open_columns = f.open_columns.clamp(3, 5);
    }
}

impl LauncherState {
    pub fn alloc_id(&mut self) -> u64 {
        let id = self.next_id;
        self.next_id = self.next_id.saturating_add(1);
        id
    }

    pub fn normalize_invariants(&mut self) {
        self.schema_version = SCHEMA_VERSION;
        if self.next_id == 0 {
            self.next_id = 1;
        }
        self.settings.default_folder_columns = self.settings.default_folder_columns.clamp(3, 5);
        self.dock_rows = self.dock_rows.clamp(1, 2);
        let desired_dock = usize::from(self.grid.dock_slots) * usize::from(self.dock_rows);
        if self.dock_items.len() != desired_dock {
            self.dock_items.resize(desired_dock, None);
        }
        for item in &mut self.home_items {
            match &mut item.kind {
                HomeItemKind::Folder(f) => normalize_folder(f),
                HomeItemKind::WidgetStack(stack) => {
                    if stack.widgets.is_empty()
                        || usize::from(stack.active_index) >= stack.widgets.len()
                    {
                        stack.active_index = 0;
                    }
                }
                HomeItemKind::App(_) | HomeItemKind::Widget { .. } | HomeItemKind::Shortcut(_) => {}
            }
        }
        for slot in self.dock_items.iter_mut().flatten() {
            if let DockItem::Folder(f) = slot {
                normalize_folder(f);
            }
        }
        let min_pages = self
            .home_items
            .iter()
            .map(|i| i.pos.page.saturating_add(1))
            .max()
            .unwrap_or(1)
            .max(1);
        if self.page_count < min_pages {
            self.page_count = min_pages;
        }
        if self.default_page >= self.page_count {
            self.default_page = self.page_count.saturating_sub(1);
        }
    }
}

#[optimize(size)]
pub(crate) fn migrate_v1_to_v2(old: schema_v1::LauncherStateV1) -> schema_v2::LauncherStateV2 {
    let map_key = |k: schema_v1::AppKeyV1| schema_v2::AppKeyV2 {
        package_name: k.package_name,
        activity_name: k.activity_name,
        user_serial: k.user_serial,
    };
    let map_folder = |f: schema_v1::FolderItemV1| schema_v2::FolderItemV2 {
        id: f.id,
        title: f.title,
        apps: f.apps.into_iter().map(map_key).collect(),
        cover_mode: false,
    };
    let home_items = old
        .home_items
        .into_iter()
        .map(|item| schema_v2::HomeItemV2 {
            id: item.id,
            pos: schema_v2::GridPosV2 {
                page: item.pos.page,
                col: item.pos.col,
                row: item.pos.row,
                span_x: item.pos.span_x,
                span_y: item.pos.span_y,
            },
            kind: match item.kind {
                schema_v1::HomeItemKindV1::App(k) => schema_v2::HomeItemKindV2::App(map_key(k)),
                schema_v1::HomeItemKindV1::Folder(f) => {
                    schema_v2::HomeItemKindV2::Folder(map_folder(f))
                }
                schema_v1::HomeItemKindV1::Widget {
                    widget_id,
                    provider_component,
                } => schema_v2::HomeItemKindV2::Widget {
                    widget_id,
                    provider_component,
                },
            },
        })
        .collect::<Vec<_>>();
    let dock_items = old
        .dock_items
        .into_iter()
        .map(|slot| {
            slot.map(|item| match item {
                schema_v1::DockItemV1::App(k) => schema_v2::DockItemV2::App(map_key(k)),
                schema_v1::DockItemV1::Folder(f) => schema_v2::DockItemV2::Folder(map_folder(f)),
            })
        })
        .collect::<Vec<_>>();
    let min_pages = home_items
        .iter()
        .map(|i| i.pos.page.saturating_add(1))
        .max()
        .unwrap_or(1)
        .max(1);
    schema_v2::LauncherStateV2 {
        schema_version: 2,
        grid: schema_v2::GridConfigV2 {
            columns: old.grid.columns,
            rows: old.grid.rows,
            dock_slots: old.grid.dock_slots,
        },
        settings: schema_v2::LauncherSettingsV2 {
            theme_mode: match old.settings.theme_mode {
                schema_v1::ThemeModeV1::System => schema_v2::ThemeModeV2::System,
                schema_v1::ThemeModeV1::Light => schema_v2::ThemeModeV2::Light,
                schema_v1::ThemeModeV1::Dark => schema_v2::ThemeModeV2::Dark,
                schema_v1::ThemeModeV1::Amoled => schema_v2::ThemeModeV2::Amoled,
            },
            use_dynamic_color: old.settings.use_dynamic_color,
            icon_shape: match old.settings.icon_shape {
                schema_v1::IconShapeV1::System => schema_v2::IconShapeV2::System,
                schema_v1::IconShapeV1::Circle => schema_v2::IconShapeV2::Circle,
                schema_v1::IconShapeV1::Squircle => schema_v2::IconShapeV2::Squircle,
                schema_v1::IconShapeV1::RoundedSquare => schema_v2::IconShapeV2::RoundedSquare,
                schema_v1::IconShapeV1::Teardrop => schema_v2::IconShapeV2::Teardrop,
                schema_v1::IconShapeV1::Hexagon => schema_v2::IconShapeV2::Hexagon,
                schema_v1::IconShapeV1::Cookie => schema_v2::IconShapeV2::Cookie,
                schema_v1::IconShapeV1::Flower => schema_v2::IconShapeV2::Flower,
                schema_v1::IconShapeV1::Shield => schema_v2::IconShapeV2::Shield,
                schema_v1::IconShapeV1::PillSquare => schema_v2::IconShapeV2::PillSquare,
            },
            icon_scale_percent: old.settings.icon_scale_percent,
            show_home_labels: old.settings.show_home_labels,
            show_drawer_labels: old.settings.show_drawer_labels,
            themed_icons: old.settings.themed_icons,
            blur_enabled: old.settings.blur_enabled,
            search_bar_bottom: old.settings.search_bar_bottom,
            icon_pack_package: old.settings.icon_pack_package,
            notification_dots: old.settings.notification_dots,
            double_tap_lock: old.settings.double_tap_lock,
        },
        apps: old
            .apps
            .into_iter()
            .map(|a| schema_v2::AppCatalogEntryV2 {
                key: map_key(a.key),
                label: a.label,
                custom_label: a.custom_label,
                is_archived: a.is_archived,
                is_hidden: a.is_hidden,
                last_update_time_ms: a.last_update_time_ms,
            })
            .collect(),
        home_items,
        dock_items,
        usage: old
            .usage
            .into_iter()
            .map(|u| schema_v2::UsageStatV2 {
                key: map_key(u.key),
                score: u.score,
                last_launch_ms: u.last_launch_ms,
            })
            .collect(),
        next_id: old.next_id,
        default_page: 0,
        page_count: min_pages,
        dock_rows: 1,
        swipe_up_actions: Vec::new(),
    }
}

#[optimize(size)]
pub(crate) fn migrate_v2_to_v3(old: schema_v2::LauncherStateV2) -> schema_v3::LauncherStateV3 {
    let map_key = |k: schema_v2::AppKeyV2| schema_v3::AppKeyV3 {
        package_name: k.package_name,
        activity_name: k.activity_name,
        user_serial: k.user_serial,
    };
    let map_folder = |f: schema_v2::FolderItemV2| schema_v3::FolderItemV3 {
        id: f.id,
        title: f.title,
        apps: f.apps.into_iter().map(map_key).collect(),
        cover_mode: f.cover_mode,
        preview_style: if f.cover_mode {
            schema_v3::FolderPreviewStyleV3::Cover
        } else {
            schema_v3::FolderPreviewStyleV3::Grid2x2
        },
        shape: schema_v3::FolderShapeV3::System,
        bg_color_argb: None,
        bg_alpha_percent: 85,
        open_columns: 0,
        show_labels_in_open: None,
        sort_mode: schema_v3::FolderSortModeV3::Custom,
    };
    schema_v3::LauncherStateV3 {
        schema_version: 3,
        grid: schema_v3::GridConfigV3 {
            columns: old.grid.columns,
            rows: old.grid.rows,
            dock_slots: old.grid.dock_slots,
        },
        settings: schema_v3::LauncherSettingsV3 {
            theme_mode: match old.settings.theme_mode {
                schema_v2::ThemeModeV2::System => schema_v3::ThemeModeV3::System,
                schema_v2::ThemeModeV2::Light => schema_v3::ThemeModeV3::Light,
                schema_v2::ThemeModeV2::Dark => schema_v3::ThemeModeV3::Dark,
                schema_v2::ThemeModeV2::Amoled => schema_v3::ThemeModeV3::Amoled,
            },
            use_dynamic_color: old.settings.use_dynamic_color,
            icon_shape: match old.settings.icon_shape {
                schema_v2::IconShapeV2::System => schema_v3::IconShapeV3::System,
                schema_v2::IconShapeV2::Circle => schema_v3::IconShapeV3::Circle,
                schema_v2::IconShapeV2::Squircle => schema_v3::IconShapeV3::Squircle,
                schema_v2::IconShapeV2::RoundedSquare => schema_v3::IconShapeV3::RoundedSquare,
                schema_v2::IconShapeV2::Teardrop => schema_v3::IconShapeV3::Teardrop,
                schema_v2::IconShapeV2::Hexagon => schema_v3::IconShapeV3::Hexagon,
                schema_v2::IconShapeV2::Cookie => schema_v3::IconShapeV3::Cookie,
                schema_v2::IconShapeV2::Flower => schema_v3::IconShapeV3::Flower,
                schema_v2::IconShapeV2::Shield => schema_v3::IconShapeV3::Shield,
                schema_v2::IconShapeV2::PillSquare => schema_v3::IconShapeV3::PillSquare,
            },
            icon_scale_percent: old.settings.icon_scale_percent,
            show_home_labels: old.settings.show_home_labels,
            show_drawer_labels: old.settings.show_drawer_labels,
            themed_icons: old.settings.themed_icons,
            blur_enabled: old.settings.blur_enabled,
            search_bar_bottom: old.settings.search_bar_bottom,
            icon_pack_package: old.settings.icon_pack_package,
            notification_dots: old.settings.notification_dots,
            double_tap_lock: old.settings.double_tap_lock,
            layout_locked: false,
            default_folder_preview: schema_v3::FolderPreviewStyleV3::Grid2x2,
            default_folder_shape: schema_v3::FolderShapeV3::System,
            default_folder_columns: 4,
        },
        apps: old
            .apps
            .into_iter()
            .map(|a| schema_v3::AppCatalogEntryV3 {
                key: map_key(a.key),
                label: a.label,
                custom_label: a.custom_label,
                is_archived: a.is_archived,
                is_hidden: a.is_hidden,
                last_update_time_ms: a.last_update_time_ms,
            })
            .collect(),
        home_items: old
            .home_items
            .into_iter()
            .map(|item| schema_v3::HomeItemV3 {
                id: item.id,
                pos: schema_v3::GridPosV3 {
                    page: item.pos.page,
                    col: item.pos.col,
                    row: item.pos.row,
                    span_x: item.pos.span_x,
                    span_y: item.pos.span_y,
                },
                kind: match item.kind {
                    schema_v2::HomeItemKindV2::App(k) => schema_v3::HomeItemKindV3::App(map_key(k)),
                    schema_v2::HomeItemKindV2::Folder(f) => {
                        schema_v3::HomeItemKindV3::Folder(map_folder(f))
                    }
                    schema_v2::HomeItemKindV2::Widget {
                        widget_id,
                        provider_component,
                    } => schema_v3::HomeItemKindV3::Widget {
                        widget_id,
                        provider_component,
                    },
                },
            })
            .collect(),
        dock_items: old
            .dock_items
            .into_iter()
            .map(|slot| {
                slot.map(|item| match item {
                    schema_v2::DockItemV2::App(k) => schema_v3::DockItemV3::App(map_key(k)),
                    schema_v2::DockItemV2::Folder(f) => {
                        schema_v3::DockItemV3::Folder(map_folder(f))
                    }
                })
            })
            .collect(),
        usage: old
            .usage
            .into_iter()
            .map(|u| schema_v3::UsageStatV3 {
                key: map_key(u.key),
                score: u.score,
                last_launch_ms: u.last_launch_ms,
            })
            .collect(),
        next_id: old.next_id,
        default_page: old.default_page,
        page_count: old.page_count,
        dock_rows: old.dock_rows,
        swipe_up_actions: old
            .swipe_up_actions
            .into_iter()
            .map(|b| schema_v3::SwipeUpBindingV3 {
                source: map_key(b.source),
                target: map_key(b.target),
            })
            .collect(),
    }
}

fn map_preview_v3(p: schema_v3::FolderPreviewStyleV3) -> FolderPreviewStyle {
    match p {
        schema_v3::FolderPreviewStyleV3::Grid2x2 => FolderPreviewStyle::Grid2x2,
        schema_v3::FolderPreviewStyleV3::Grid3x3 => FolderPreviewStyle::Grid3x3,
        schema_v3::FolderPreviewStyleV3::Cover => FolderPreviewStyle::Cover,
    }
}

fn map_shape_v3(s: schema_v3::FolderShapeV3) -> FolderShape {
    match s {
        schema_v3::FolderShapeV3::System => FolderShape::System,
        schema_v3::FolderShapeV3::MatchIconShape => FolderShape::MatchIconShape,
        schema_v3::FolderShapeV3::Circle => FolderShape::Circle,
        schema_v3::FolderShapeV3::RoundedSquare => FolderShape::RoundedSquare,
        schema_v3::FolderShapeV3::Transparent => FolderShape::Transparent,
    }
}

fn map_sort_v3(s: schema_v3::FolderSortModeV3) -> FolderSortMode {
    match s {
        schema_v3::FolderSortModeV3::Custom => FolderSortMode::Custom,
        schema_v3::FolderSortModeV3::AlphaTr => FolderSortMode::AlphaTr,
        schema_v3::FolderSortModeV3::MostUsed => FolderSortMode::MostUsed,
    }
}

#[optimize(size)]
fn v3_to_live(old: schema_v3::LauncherStateV3) -> LauncherState {
    let map_key = |k: schema_v3::AppKeyV3| AppKey {
        package_name: k.package_name,
        activity_name: k.activity_name,
        user_serial: k.user_serial,
    };
    let map_folder = |f: schema_v3::FolderItemV3| FolderItem {
        id: f.id,
        title: f.title,
        apps: f.apps.into_iter().map(map_key).collect(),
        cover_mode: f.cover_mode,
        preview_style: map_preview_v3(f.preview_style),
        shape: map_shape_v3(f.shape),
        bg_color_argb: f.bg_color_argb,
        bg_alpha_percent: f.bg_alpha_percent,
        open_columns: f.open_columns,
        show_labels_in_open: f.show_labels_in_open,
        sort_mode: map_sort_v3(f.sort_mode),
    };
    let mut state = LauncherState {
        schema_version: SCHEMA_VERSION,
        grid: GridConfig {
            columns: old.grid.columns,
            rows: old.grid.rows,
            dock_slots: old.grid.dock_slots,
        },
        settings: LauncherSettings {
            theme_mode: match old.settings.theme_mode {
                schema_v3::ThemeModeV3::System => ThemeMode::System,
                schema_v3::ThemeModeV3::Light => ThemeMode::Light,
                schema_v3::ThemeModeV3::Dark => ThemeMode::Dark,
                schema_v3::ThemeModeV3::Amoled => ThemeMode::Amoled,
            },
            use_dynamic_color: old.settings.use_dynamic_color,
            icon_shape: match old.settings.icon_shape {
                schema_v3::IconShapeV3::System => IconShape::System,
                schema_v3::IconShapeV3::Circle => IconShape::Circle,
                schema_v3::IconShapeV3::Squircle => IconShape::Squircle,
                schema_v3::IconShapeV3::RoundedSquare => IconShape::RoundedSquare,
                schema_v3::IconShapeV3::Teardrop => IconShape::Teardrop,
                schema_v3::IconShapeV3::Hexagon => IconShape::Hexagon,
                schema_v3::IconShapeV3::Cookie => IconShape::Cookie,
                schema_v3::IconShapeV3::Flower => IconShape::Flower,
                schema_v3::IconShapeV3::Shield => IconShape::Shield,
                schema_v3::IconShapeV3::PillSquare => IconShape::PillSquare,
            },
            icon_scale_percent: old.settings.icon_scale_percent,
            show_home_labels: old.settings.show_home_labels,
            show_drawer_labels: old.settings.show_drawer_labels,
            themed_icons: old.settings.themed_icons,
            blur_enabled: old.settings.blur_enabled,
            search_bar_bottom: old.settings.search_bar_bottom,
            icon_pack_package: old.settings.icon_pack_package,
            notification_dots: old.settings.notification_dots,
            double_tap_lock: old.settings.double_tap_lock,
            layout_locked: old.settings.layout_locked,
            default_folder_preview: map_preview_v3(old.settings.default_folder_preview),
            default_folder_shape: map_shape_v3(old.settings.default_folder_shape),
            default_folder_columns: old.settings.default_folder_columns,
        },
        apps: old
            .apps
            .into_iter()
            .map(|a| AppCatalogEntry {
                key: map_key(a.key),
                label: a.label,
                custom_label: a.custom_label,
                is_archived: a.is_archived,
                is_hidden: a.is_hidden,
                last_update_time_ms: a.last_update_time_ms,
            })
            .collect(),
        home_items: old
            .home_items
            .into_iter()
            .map(|item| HomeItem {
                id: item.id,
                pos: GridPos {
                    page: item.pos.page,
                    col: item.pos.col,
                    row: item.pos.row,
                    span_x: item.pos.span_x,
                    span_y: item.pos.span_y,
                },
                kind: match item.kind {
                    schema_v3::HomeItemKindV3::App(k) => HomeItemKind::App(map_key(k)),
                    schema_v3::HomeItemKindV3::Folder(f) => HomeItemKind::Folder(map_folder(f)),
                    schema_v3::HomeItemKindV3::Widget {
                        widget_id,
                        provider_component,
                    } => HomeItemKind::Widget {
                        widget_id,
                        provider_component,
                    },
                    schema_v3::HomeItemKindV3::Shortcut(sc) => {
                        HomeItemKind::Shortcut(ShortcutRef {
                            package_name: sc.package_name,
                            shortcut_id: sc.shortcut_id,
                            user_serial: sc.user_serial,
                            label: sc.label,
                        })
                    }
                    schema_v3::HomeItemKindV3::WidgetStack(st) => {
                        HomeItemKind::WidgetStack(WidgetStackItem {
                            id: st.id,
                            widgets: st
                                .widgets
                                .into_iter()
                                .map(|w| WidgetSlot {
                                    widget_id: w.widget_id,
                                    provider_component: w.provider_component,
                                })
                                .collect(),
                            active_index: st.active_index,
                        })
                    }
                },
            })
            .collect(),
        dock_items: old
            .dock_items
            .into_iter()
            .map(|slot| {
                slot.map(|item| match item {
                    schema_v3::DockItemV3::App(k) => DockItem::App(map_key(k)),
                    schema_v3::DockItemV3::Folder(f) => DockItem::Folder(map_folder(f)),
                })
            })
            .collect(),
        usage: old
            .usage
            .into_iter()
            .map(|u| UsageStat {
                key: map_key(u.key),
                score: u.score,
                last_launch_ms: u.last_launch_ms,
            })
            .collect(),
        next_id: old.next_id,
        default_page: old.default_page,
        page_count: old.page_count,
        dock_rows: old.dock_rows,
        swipe_up_actions: old
            .swipe_up_actions
            .into_iter()
            .map(|b| SwipeUpBinding {
                source: map_key(b.source),
                target: map_key(b.target),
            })
            .collect(),
    };
    state.normalize_invariants();
    state
}

#[optimize(size)]
pub(crate) fn decode_and_migrate_state(
    schema_ver: u32,
    payload: &[u8],
) -> Result<LauncherState, CoreError> {
    match schema_ver {
        0 | 1 => {
            let (old, rest): (schema_v1::LauncherStateV1, &[u8]) =
                postcard::take_from_bytes(payload)?;
            if !rest.is_empty() {
                return Err(CoreError::CorruptState(format!(
                    "v1 payload sonunda artik bayt var: {}",
                    rest.len()
                )));
            }
            let v2 = migrate_v1_to_v2(old);
            let v3 = migrate_v2_to_v3(v2);
            Ok(v3_to_live(v3))
        }
        2 => {
            let (v2, rest): (schema_v2::LauncherStateV2, &[u8]) =
                postcard::take_from_bytes(payload)?;
            if !rest.is_empty() {
                return Err(CoreError::CorruptState(format!(
                    "v2 payload sonunda artik bayt var: {}",
                    rest.len()
                )));
            }
            let v3 = migrate_v2_to_v3(v2);
            Ok(v3_to_live(v3))
        }
        3 => {
            let (v3, rest): (schema_v3::LauncherStateV3, &[u8]) =
                postcard::take_from_bytes(payload)?;
            if !rest.is_empty() {
                return Err(CoreError::CorruptState(format!(
                    "v3 payload sonunda artik bayt var: {}",
                    rest.len()
                )));
            }
            Ok(v3_to_live(v3))
        }
        other => Err(CoreError::NewerSchema(other)),
    }
}

/// Ordinaller sabittir: Clean=0, RecoveredFromBackup=1, CreatedDefault=2,
/// PreservedCorrupt=3, NewerSchema=4.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum RecoveryStatus {
    Clean,
    RecoveredFromBackup,
    CreatedDefault,
    PreservedCorrupt,
    NewerSchema,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum SearchMatchKind {
    ExactOrPrefix,
    Acronym,
    FuzzyLabel,
    Package,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct SearchHit {
    pub key: AppKey,
    pub score: u32,
    pub match_kind: SearchMatchKind,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct CalcResult {
    pub expression: String,
    pub value: f64,
    pub formatted: String,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct SearchResponse {
    pub hits: Vec<SearchHit>,
    pub calc: Option<CalcResult>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum SettingsRouteId {
    HomeScreen,
    Drawer,
    Icons,
    Search,
    Gestures,
    Wallpaper,
    Backup,
    About,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum SettingsMatchKind {
    ExactTitle,
    PrefixTitle,
    Keyword,
    Fuzzy,
    Description,
    Related,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct SettingsSearchHit {
    pub id: String,
    pub route: SettingsRouteId,
    pub title: String,
    pub description: String,
    pub section: String,
    pub matched_reason: Option<String>,
    pub score: u32,
    pub match_kind: SettingsMatchKind,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct SettingsSearchResponse {
    pub hits: Vec<SettingsSearchHit>,
    pub related: Vec<SettingsSearchHit>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct IconMapping {
    pub component: String,
    pub drawable: String,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct IconPackIndex {
    pub package_name: String,
    pub mappings: Vec<IconMapping>,
    pub icon_back: Vec<String>,
    pub icon_mask: Option<String>,
    pub icon_upon: Option<String>,
    pub scale: f32,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub enum CoreCommand {
    Ping,
    LoadState {
        path: String,
    },
    SaveState {
        path: String,
    },
    GetState,
    ReplaceSettings {
        settings: LauncherSettings,
    },
    SyncCatalog {
        incoming: Vec<AppEntry>,
        now_ms: u64,
    },
    SetAppHidden {
        key: AppKey,
        hidden: bool,
    },
    SetCustomLabel {
        key: AppKey,
        custom_label: Option<String>,
    },
    Search {
        query: String,
        now_ms: u64,
        limit: u16,
    },
    RecordLaunch {
        key: AppKey,
        now_ms: u64,
    },
    TopApps {
        now_ms: u64,
        limit: u16,
    },
    PlaceHomeItem {
        kind: HomeItemKind,
        preferred: GridPos,
    },
    MoveHomeItem {
        item_id: u64,
        target: GridPos,
    },
    RemoveHomeItem {
        item_id: u64,
    },
    CreateFolderFromPair {
        first_id: u64,
        second_id: u64,
        title: String,
    },
    ResizeGrid {
        new_grid: GridConfig,
    },
    SetDockItem {
        slot: u8,
        item: Option<DockItem>,
    },
    ParseIconPackXml {
        package_name: String,
        xml: String,
    },
    ExportBackup,
    ImportBackup {
        bytes: Vec<u8>,
    },
    RenameFolder {
        folder_id: u64,
        title: String,
    },
    SetFolderCoverMode {
        folder_id: u64,
        enabled: bool,
    },
    RemoveAppFromFolder {
        folder_id: u64,
        app_key: AppKey,
    },
    SetDefaultPage {
        page: u16,
    },
    AddEmptyPage,
    DeleteEmptyPage {
        page: u16,
    },
    SetDockRows {
        rows: u8,
    },
    SetSwipeUpAction {
        source: AppKey,
        target: Option<AppKey>,
    },
    SearchSettings {
        query: String,
        limit: u16,
    },
    UpdateFolderStyle {
        folder_id: u64,
        preview_style: FolderPreviewStyle,
        shape: FolderShape,
        bg_color_argb: Option<u32>,
        bg_alpha_percent: u8,
        open_columns: u8,
        show_labels_in_open: Option<bool>,
        sort_mode: FolderSortMode,
    },
    AddAppToFolder {
        folder_id: u64,
        app_key: AppKey,
    },
    SetFolderApps {
        folder_id: u64,
        apps: Vec<AppKey>,
    },
    AddWidgetToStack {
        home_item_id: u64,
        slot: WidgetSlot,
    },
    UpdateWidgetStack {
        home_item_id: u64,
        widgets: Vec<WidgetSlot>,
        active_index: u16,
    },
    ExportBackupFull {
        ui_prefs_blob: String,
    },
    ImportBackupFull {
        bytes: Vec<u8>,
    },
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ResponseEnvelope {
    pub ok: bool,
    pub error_code: u16,
    pub error_message: String,
    pub payload: Vec<u8>,
}

impl ResponseEnvelope {
    pub fn success(payload: Vec<u8>) -> Self {
        Self {
            ok: true,
            error_code: 0,
            error_message: String::new(),
            payload,
        }
    }

    pub fn failure(code: u16, message: String) -> Self {
        Self {
            ok: false,
            error_code: code,
            error_message: message,
            payload: Vec::new(),
        }
    }
}

#[cfg(test)]
#[allow(clippy::unwrap_used, clippy::expect_used)]
mod tests {
    use super::*;
    use std::fs;
    use std::path::PathBuf;

    fn fixtures_dir() -> PathBuf {
        PathBuf::from(env!("CARGO_MANIFEST_DIR")).join("tests/fixtures")
    }

    fn sample_v3_state() -> schema_v3::LauncherStateV3 {
        let ka = schema_v3::AppKeyV3 {
            package_name: "a".to_owned(),
            activity_name: ".M".to_owned(),
            user_serial: 0,
        };
        let kb = schema_v3::AppKeyV3 {
            package_name: "b".to_owned(),
            activity_name: ".M".to_owned(),
            user_serial: 0,
        };
        schema_v3::LauncherStateV3 {
            schema_version: 3,
            grid: schema_v3::GridConfigV3 {
                columns: 4,
                rows: 5,
                dock_slots: 4,
            },
            settings: schema_v3::LauncherSettingsV3 {
                icon_shape: schema_v3::IconShapeV3::Hexagon,
                layout_locked: true,
                default_folder_preview: schema_v3::FolderPreviewStyleV3::Grid3x3,
                default_folder_shape: schema_v3::FolderShapeV3::MatchIconShape,
                default_folder_columns: 5,
                ..Default::default()
            },
            apps: Vec::new(),
            home_items: vec![
                schema_v3::HomeItemV3 {
                    id: 10,
                    pos: schema_v3::GridPosV3 {
                        page: 1,
                        col: 2,
                        row: 3,
                        span_x: 1,
                        span_y: 1,
                    },
                    kind: schema_v3::HomeItemKindV3::Folder(schema_v3::FolderItemV3 {
                        id: 11,
                        title: "F".to_owned(),
                        apps: vec![ka.clone()],
                        cover_mode: true,
                        preview_style: schema_v3::FolderPreviewStyleV3::Cover,
                        shape: schema_v3::FolderShapeV3::RoundedSquare,
                        bg_color_argb: Some(0xFF11_2233),
                        bg_alpha_percent: 65,
                        open_columns: 4,
                        show_labels_in_open: Some(true),
                        sort_mode: schema_v3::FolderSortModeV3::AlphaTr,
                    }),
                },
                schema_v3::HomeItemV3 {
                    id: 12,
                    pos: schema_v3::GridPosV3 {
                        page: 0,
                        col: 0,
                        row: 0,
                        span_x: 1,
                        span_y: 1,
                    },
                    kind: schema_v3::HomeItemKindV3::Shortcut(schema_v3::ShortcutRefV3 {
                        package_name: "com.android.chrome".to_owned(),
                        shortcut_id: "sc_web_1".to_owned(),
                        user_serial: 0,
                        label: "Hafif".to_owned(),
                    }),
                },
                schema_v3::HomeItemV3 {
                    id: 13,
                    pos: schema_v3::GridPosV3 {
                        page: 0,
                        col: 0,
                        row: 1,
                        span_x: 4,
                        span_y: 2,
                    },
                    kind: schema_v3::HomeItemKindV3::WidgetStack(schema_v3::WidgetStackItemV3 {
                        id: 14,
                        widgets: vec![
                            schema_v3::WidgetSlotV3 {
                                widget_id: 21,
                                provider_component: "com.clock/.W".to_owned(),
                            },
                            schema_v3::WidgetSlotV3 {
                                widget_id: 22,
                                provider_component: "com.cal/.W".to_owned(),
                            },
                        ],
                        active_index: 1,
                    }),
                },
            ],
            dock_items: vec![None; 8],
            usage: Vec::new(),
            next_id: 15,
            default_page: 1,
            page_count: 3,
            dock_rows: 2,
            swipe_up_actions: vec![schema_v3::SwipeUpBindingV3 {
                source: ka,
                target: kb,
            }],
        }
    }

    #[test]
    fn icon_shape_v1_ordinals_preserved() {
        let v1_shapes = [
            IconShape::System,
            IconShape::Circle,
            IconShape::Squircle,
            IconShape::RoundedSquare,
            IconShape::Teardrop,
            IconShape::Hexagon,
            IconShape::Cookie,
            IconShape::Flower,
            IconShape::Shield,
            IconShape::PillSquare,
        ];
        for (idx, shape) in v1_shapes.iter().enumerate() {
            let bytes = postcard::to_allocvec(shape).unwrap();
            assert_eq!(bytes, vec![u8::try_from(idx).unwrap()]);
            let decoded: IconShape = postcard::from_bytes(&bytes).unwrap();
            assert_eq!(decoded, *shape);
        }
    }

    #[test]
    fn recovery_status_ordinals_preserved() {
        let items = [
            (0u8, RecoveryStatus::Clean),
            (1u8, RecoveryStatus::RecoveredFromBackup),
            (2u8, RecoveryStatus::CreatedDefault),
            (3u8, RecoveryStatus::PreservedCorrupt),
            (4u8, RecoveryStatus::NewerSchema),
        ];
        for (idx, st) in items {
            assert_eq!(postcard::to_allocvec(&st).unwrap(), vec![idx]);
        }
    }

    #[test]
    fn newer_schema_returns_typed_error() {
        let err = decode_and_migrate_state(99, &[]).unwrap_err();
        assert!(matches!(err, CoreError::NewerSchema(99)));
        assert_eq!(err.code(), 10);
    }

    #[test]
    fn all_golden_fixtures_v1_v2_v3_migrate_cleanly() {
        let dir = fixtures_dir();
        let v1_bytes = fs::read(dir.join("state_v1_sample.bin")).unwrap();
        let v2_bytes = fs::read(dir.join("state_v2_sample.bin")).unwrap();
        let v3_bytes = fs::read(dir.join("state_v3_sample.bin")).unwrap();

        let from_v1 = decode_and_migrate_state(1, &v1_bytes).unwrap();
        assert_eq!(from_v1.schema_version, 3);
        assert_eq!(from_v1.page_count, 3);
        assert_eq!(from_v1.apps[0].custom_label.as_deref(), Some("Ozel A"));
        assert!(!from_v1.settings.layout_locked);
        assert!(matches!(
            &from_v1.home_items[0].kind,
            HomeItemKind::Folder(f) if f.preview_style == FolderPreviewStyle::Grid2x2 && f.bg_alpha_percent == 85
        ));

        let from_v2 = decode_and_migrate_state(2, &v2_bytes).unwrap();
        assert_eq!(from_v2.schema_version, 3);
        assert!(matches!(
            &from_v2.home_items[0].kind,
            HomeItemKind::Folder(f) if f.cover_mode && f.preview_style == FolderPreviewStyle::Cover && f.bg_alpha_percent == 85
        ));

        let from_v3 = decode_and_migrate_state(3, &v3_bytes).unwrap();
        assert_eq!(from_v3.schema_version, 3);
        assert!(from_v3.settings.layout_locked);
        assert_eq!(from_v3.settings.default_folder_columns, 5);
        assert_eq!(from_v3.home_items.len(), 3);
        assert!(matches!(
            &from_v3.home_items[1].kind,
            HomeItemKind::Shortcut(sc) if sc.shortcut_id == "sc_web_1" && sc.label == "Hafif"
        ));
        assert!(matches!(
            &from_v3.home_items[2].kind,
            HomeItemKind::WidgetStack(st) if st.widgets.len() == 2 && st.active_index == 1
        ));

        for (ver, name, expected) in [
            (1, "hlcf_v1_frame.bin", &from_v1),
            (2, "hlcf_v2_frame.bin", &from_v2),
            (3, "hlcf_v3_frame.bin", &from_v3),
        ] {
            let raw = fs::read(dir.join(name)).unwrap();
            assert_eq!(
                crate::storage::decode_frame(&raw).unwrap(),
                *expected,
                "hlcf v{ver}"
            );
        }
        for (ver, name, expected) in [
            (1, "lcfg_v1_backup.bin", &from_v1),
            (2, "lcfg_v2_backup.bin", &from_v2),
            (3, "lcfg_v3_backup.bin", &from_v3),
        ] {
            let raw = fs::read(dir.join(name)).unwrap();
            assert_eq!(
                crate::backup::import_backup(&raw).unwrap(),
                *expected,
                "lcfg v{ver}"
            );
        }

        assert!(decode_and_migrate_state(3, &v3_bytes[..v3_bytes.len() - 1]).is_err());
        let mut trailing = v3_bytes.clone();
        trailing.push(0x7F);
        assert!(decode_and_migrate_state(3, &trailing).is_err());
    }

    #[test]
    #[ignore]
    fn write_golden_v3_fixtures() {
        let dir = fixtures_dir();
        fs::create_dir_all(&dir).unwrap();
        let v3_payload = postcard::to_allocvec(&sample_v3_state()).unwrap();
        fs::write(dir.join("state_v3_sample.bin"), &v3_payload).unwrap();
        let hlcf_v3 = crate::storage::encode_frame_with_version(3, &v3_payload).unwrap();
        fs::write(dir.join("hlcf_v3_frame.bin"), &hlcf_v3).unwrap();
        let lcfg_v3 = crate::backup::encode_backup_with_version(3, &v3_payload).unwrap();
        fs::write(dir.join("lcfg_v3_backup.bin"), &lcfg_v3).unwrap();
    }
}
