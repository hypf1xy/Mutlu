//! Dondurulmus v1 (Faz 0-6) kalici wire DTO modulu.
//! Canli `model.rs` tiplerine hicbir bagimliligi yoktur; alan sirasi asla degistirilmez.

use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub struct AppKeyV1 {
    pub package_name: String,
    pub activity_name: String,
    pub user_serial: u64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct AppCatalogEntryV1 {
    pub key: AppKeyV1,
    pub label: String,
    pub custom_label: Option<String>,
    pub is_archived: bool,
    pub is_hidden: bool,
    pub last_update_time_ms: u64,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub struct GridConfigV1 {
    pub columns: u8,
    pub rows: u8,
    pub dock_slots: u8,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub struct GridPosV1 {
    pub page: u16,
    pub col: u8,
    pub row: u8,
    pub span_x: u8,
    pub span_y: u8,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct FolderItemV1 {
    pub id: u64,
    pub title: String,
    pub apps: Vec<AppKeyV1>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub enum HomeItemKindV1 {
    App(AppKeyV1),
    Folder(FolderItemV1),
    Widget {
        widget_id: i32,
        provider_component: String,
    },
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct HomeItemV1 {
    pub id: u64,
    pub pos: GridPosV1,
    pub kind: HomeItemKindV1,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub enum DockItemV1 {
    App(AppKeyV1),
    Folder(FolderItemV1),
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum ThemeModeV1 {
    System,
    Light,
    Dark,
    Amoled,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum IconShapeV1 {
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
pub struct LauncherSettingsV1 {
    pub theme_mode: ThemeModeV1,
    pub use_dynamic_color: bool,
    pub icon_shape: IconShapeV1,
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

impl Default for LauncherSettingsV1 {
    fn default() -> Self {
        Self {
            theme_mode: ThemeModeV1::System,
            use_dynamic_color: true,
            icon_shape: IconShapeV1::System,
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
pub struct UsageStatV1 {
    pub key: AppKeyV1,
    pub score: f64,
    pub last_launch_ms: u64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct LauncherStateV1 {
    pub schema_version: u32,
    pub grid: GridConfigV1,
    pub settings: LauncherSettingsV1,
    pub apps: Vec<AppCatalogEntryV1>,
    pub home_items: Vec<HomeItemV1>,
    pub dock_items: Vec<Option<DockItemV1>>,
    pub usage: Vec<UsageStatV1>,
    pub next_id: u64,
}
