//! Dondurulmus v2 (Faz 7-8.5) kalici wire DTO modulu.
//! Canli `model.rs` tiplerine hicbir bagimliligi yoktur; alan sirasi asla degistirilmez.

use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub struct AppKeyV2 {
    pub package_name: String,
    pub activity_name: String,
    pub user_serial: u64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct AppCatalogEntryV2 {
    pub key: AppKeyV2,
    pub label: String,
    pub custom_label: Option<String>,
    pub is_archived: bool,
    pub is_hidden: bool,
    pub last_update_time_ms: u64,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub struct GridConfigV2 {
    pub columns: u8,
    pub rows: u8,
    pub dock_slots: u8,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub struct GridPosV2 {
    pub page: u16,
    pub col: u8,
    pub row: u8,
    pub span_x: u8,
    pub span_y: u8,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct FolderItemV2 {
    pub id: u64,
    pub title: String,
    pub apps: Vec<AppKeyV2>,
    pub cover_mode: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct SwipeUpBindingV2 {
    pub source: AppKeyV2,
    pub target: AppKeyV2,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub enum HomeItemKindV2 {
    App(AppKeyV2),
    Folder(FolderItemV2),
    Widget {
        widget_id: i32,
        provider_component: String,
    },
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct HomeItemV2 {
    pub id: u64,
    pub pos: GridPosV2,
    pub kind: HomeItemKindV2,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub enum DockItemV2 {
    App(AppKeyV2),
    Folder(FolderItemV2),
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum ThemeModeV2 {
    System,
    Light,
    Dark,
    Amoled,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum IconShapeV2 {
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
pub struct LauncherSettingsV2 {
    pub theme_mode: ThemeModeV2,
    pub use_dynamic_color: bool,
    pub icon_shape: IconShapeV2,
    pub icon_scale_percent: u8,
    pub show_home_labels: bool,
    pub show_drawer_labels: bool,
    pub themed_icons: bool,
    pub blur_enabled: bool,
    pub search_bar_bottom: bool,
    pub icon_pack_package: Option<String>,
    pub notification_dots: bool,
    pub double_tap_lock: bool,
}

impl Default for LauncherSettingsV2 {
    fn default() -> Self {
        Self {
            theme_mode: ThemeModeV2::System,
            use_dynamic_color: true,
            icon_shape: IconShapeV2::System,
            icon_scale_percent: 100,
            show_home_labels: true,
            show_drawer_labels: true,
            themed_icons: false,
            blur_enabled: true,
            search_bar_bottom: false,
            icon_pack_package: None,
            notification_dots: false,
            double_tap_lock: false,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct UsageStatV2 {
    pub key: AppKeyV2,
    pub score: f64,
    pub last_launch_ms: u64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct LauncherStateV2 {
    pub schema_version: u32,
    pub grid: GridConfigV2,
    pub settings: LauncherSettingsV2,
    pub apps: Vec<AppCatalogEntryV2>,
    pub home_items: Vec<HomeItemV2>,
    pub dock_items: Vec<Option<DockItemV2>>,
    pub usage: Vec<UsageStatV2>,
    pub next_id: u64,
    pub default_page: u16,
    pub page_count: u16,
    pub dock_rows: u8,
    pub swipe_up_actions: Vec<SwipeUpBindingV2>,
}
