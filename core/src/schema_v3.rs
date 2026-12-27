//! Dondurulmus v3 kalici wire DTO modulu.
//! Canli `model.rs` tiplerine hicbir bagimliligi yoktur; alan sirasi asla degistirilmez.

use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub struct AppKeyV3 {
    pub package_name: String,
    pub activity_name: String,
    pub user_serial: u64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct AppCatalogEntryV3 {
    pub key: AppKeyV3,
    pub label: String,
    pub custom_label: Option<String>,
    pub is_archived: bool,
    pub is_hidden: bool,
    pub last_update_time_ms: u64,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub struct GridConfigV3 {
    pub columns: u8,
    pub rows: u8,
    pub dock_slots: u8,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub struct GridPosV3 {
    pub page: u16,
    pub col: u8,
    pub row: u8,
    pub span_x: u8,
    pub span_y: u8,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum FolderPreviewStyleV3 {
    Grid2x2,
    Grid3x3,
    Cover,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum FolderShapeV3 {
    System,
    MatchIconShape,
    Circle,
    RoundedSquare,
    Transparent,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum FolderSortModeV3 {
    Custom,
    AlphaTr,
    MostUsed,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct FolderItemV3 {
    pub id: u64,
    pub title: String,
    pub apps: Vec<AppKeyV3>,
    pub cover_mode: bool,
    pub preview_style: FolderPreviewStyleV3,
    pub shape: FolderShapeV3,
    pub bg_color_argb: Option<u32>,
    pub bg_alpha_percent: u8,
    pub open_columns: u8,
    pub show_labels_in_open: Option<bool>,
    pub sort_mode: FolderSortModeV3,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ShortcutRefV3 {
    pub package_name: String,
    pub shortcut_id: String,
    pub user_serial: u64,
    pub label: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct WidgetSlotV3 {
    pub widget_id: i32,
    pub provider_component: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct WidgetStackItemV3 {
    pub id: u64,
    pub widgets: Vec<WidgetSlotV3>,
    pub active_index: u16,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct SwipeUpBindingV3 {
    pub source: AppKeyV3,
    pub target: AppKeyV3,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub enum HomeItemKindV3 {
    App(AppKeyV3),
    Folder(FolderItemV3),
    Widget {
        widget_id: i32,
        provider_component: String,
    },
    Shortcut(ShortcutRefV3),
    WidgetStack(WidgetStackItemV3),
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct HomeItemV3 {
    pub id: u64,
    pub pos: GridPosV3,
    pub kind: HomeItemKindV3,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub enum DockItemV3 {
    App(AppKeyV3),
    Folder(FolderItemV3),
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum ThemeModeV3 {
    System,
    Light,
    Dark,
    Amoled,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum IconShapeV3 {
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
pub struct LauncherSettingsV3 {
    pub theme_mode: ThemeModeV3,
    pub use_dynamic_color: bool,
    pub icon_shape: IconShapeV3,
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
    pub default_folder_preview: FolderPreviewStyleV3,
    pub default_folder_shape: FolderShapeV3,
    pub default_folder_columns: u8,
}

impl Default for LauncherSettingsV3 {
    fn default() -> Self {
        Self {
            theme_mode: ThemeModeV3::System,
            use_dynamic_color: true,
            icon_shape: IconShapeV3::System,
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
            default_folder_preview: FolderPreviewStyleV3::Grid2x2,
            default_folder_shape: FolderShapeV3::System,
            default_folder_columns: 4,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct UsageStatV3 {
    pub key: AppKeyV3,
    pub score: f64,
    pub last_launch_ms: u64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct LauncherStateV3 {
    pub schema_version: u32,
    pub grid: GridConfigV3,
    pub settings: LauncherSettingsV3,
    pub apps: Vec<AppCatalogEntryV3>,
    pub home_items: Vec<HomeItemV3>,
    pub dock_items: Vec<Option<DockItemV3>>,
    pub usage: Vec<UsageStatV3>,
    pub next_id: u64,
    pub default_page: u16,
    pub page_count: u16,
    pub dock_rows: u8,
    pub swipe_up_actions: Vec<SwipeUpBindingV3>,
}
