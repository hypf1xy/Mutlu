//! Dondurulmus v4 kalici wire DTO modulu.
//! Canli `model.rs` tiplerine hicbir bagimliligi yoktur; alan sirasi asla degistirilmez.

use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub struct AppKeyV4 {
    pub package_name: String,
    pub activity_name: String,
    pub user_serial: u64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct AppCatalogEntryV4 {
    pub key: AppKeyV4,
    pub label: String,
    pub custom_label: Option<String>,
    pub is_archived: bool,
    pub is_hidden: bool,
    pub last_update_time_ms: u64,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub struct GridConfigV4 {
    pub columns: u8,
    pub rows: u8,
    pub dock_slots: u8,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub struct GridPosV4 {
    pub page: u16,
    pub col: u8,
    pub row: u8,
    pub span_x: u8,
    pub span_y: u8,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum FolderPreviewStyleV4 {
    Grid2x2,
    Grid3x3,
    Cover,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum FolderShapeV4 {
    System,
    MatchIconShape,
    Circle,
    RoundedSquare,
    Transparent,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum FolderSortModeV4 {
    Custom,
    AlphaTr,
    MostUsed,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct FolderItemV4 {
    pub id: u64,
    pub title: String,
    pub apps: Vec<AppKeyV4>,
    pub cover_mode: bool,
    pub preview_style: FolderPreviewStyleV4,
    pub shape: FolderShapeV4,
    pub bg_color_argb: Option<u32>,
    pub bg_alpha_percent: u8,
    pub open_columns: u8,
    pub show_labels_in_open: Option<bool>,
    pub sort_mode: FolderSortModeV4,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ShortcutRefV4 {
    pub package_name: String,
    pub shortcut_id: String,
    pub user_serial: u64,
    pub label: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct WidgetSlotV4 {
    pub widget_id: i32,
    pub provider_component: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct WidgetStackItemV4 {
    pub id: u64,
    pub widgets: Vec<WidgetSlotV4>,
    pub active_index: u16,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct SwipeUpBindingV4 {
    pub source: AppKeyV4,
    pub target: AppKeyV4,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum WorkspaceModeV4 {
    Drawer,
    HomeOnly,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum AtAGlanceSlotV4 {
    Date,
    Battery,
    NextAlarm,
    Flashlight,
    DigitalClock,
    DayProgress,
    SearchShortcut,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum BuiltinWidgetKindV4 {
    Clock,
    Calendar,
    Battery,
    Countdown,
    QuickNote,
    FlashlightTile,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum BuiltinWidgetStyleV4 {
    Minimal,
    Tonal,
    Glass,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct BuiltinWidgetItemV4 {
    pub id: u64,
    pub kind: BuiltinWidgetKindV4,
    pub style: BuiltinWidgetStyleV4,
    pub label: String,
    pub note: String,
    pub target_epoch_ms: Option<i64>,
}

/// Ordinaller: App=0, Folder=1, Widget=2, Shortcut=3, WidgetStack=4, BuiltinWidget=5.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub enum HomeItemKindV4 {
    App(AppKeyV4),
    Folder(FolderItemV4),
    Widget {
        widget_id: i32,
        provider_component: String,
    },
    Shortcut(ShortcutRefV4),
    WidgetStack(WidgetStackItemV4),
    BuiltinWidget(BuiltinWidgetItemV4),
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct HomeItemV4 {
    pub id: u64,
    pub pos: GridPosV4,
    pub kind: HomeItemKindV4,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub enum DockItemV4 {
    App(AppKeyV4),
    Folder(FolderItemV4),
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum ThemeModeV4 {
    System,
    Light,
    Dark,
    Amoled,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum IconShapeV4 {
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

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum AccentPaletteV4 {
    Blue,
    Teal,
    Emerald,
    Amber,
    Rose,
    Violet,
    Slate,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum ThemedIconColorV4 {
    Auto,
    Blue,
    Emerald,
    Amber,
    Rose,
    Violet,
    Mono,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum UiDensityScaleV4 {
    Compact,
    Balanced,
    Default,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum DockStyleV4 {
    Glass,
    Dark,
    Transparent,
    Pill,
    Hidden,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum AnimationPresetV4 {
    Snappy,
    Fluid,
    Minimal,
    Reduced,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct LauncherSettingsV4 {
    pub theme_mode: ThemeModeV4,
    pub use_dynamic_color: bool,
    pub icon_shape: IconShapeV4,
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
    pub default_folder_preview: FolderPreviewStyleV4,
    pub default_folder_shape: FolderShapeV4,
    pub default_folder_columns: u8,
    pub workspace_mode: WorkspaceModeV4,
    pub accent_palette: AccentPaletteV4,
    pub themed_icon_color: ThemedIconColorV4,
    pub themed_over_pack: bool,
    pub ui_density_scale: UiDensityScaleV4,
    pub dock_style: DockStyleV4,
    pub dock_alpha_percent: u8,
    pub dock_bottom_offset_dp: u8,
    pub animation_preset: AnimationPresetV4,
    pub animation_speed_percent: u8,
    pub adaptive_normalize_icons: bool,
    pub hide_all_labels: bool,
    pub show_folder_chrome_in_open: bool,
    pub split_swipe_down_enabled: bool,
    pub at_a_glance_enabled: bool,
    pub at_a_glance_slots: Vec<AtAGlanceSlotV4>,
    pub app_locale: String,
    pub wallpaper_dim_percent: u8,
}

impl Default for LauncherSettingsV4 {
    fn default() -> Self {
        Self {
            theme_mode: ThemeModeV4::System,
            use_dynamic_color: true,
            icon_shape: IconShapeV4::System,
            icon_scale_percent: 88,
            show_home_labels: true,
            show_drawer_labels: true,
            themed_icons: true,
            blur_enabled: true,
            search_bar_bottom: false,
            icon_pack_package: None,
            notification_dots: false,
            double_tap_lock: false,
            layout_locked: false,
            default_folder_preview: FolderPreviewStyleV4::Grid2x2,
            default_folder_shape: FolderShapeV4::System,
            default_folder_columns: 4,
            workspace_mode: WorkspaceModeV4::Drawer,
            accent_palette: AccentPaletteV4::Blue,
            themed_icon_color: ThemedIconColorV4::Auto,
            themed_over_pack: false,
            ui_density_scale: UiDensityScaleV4::Compact,
            dock_style: DockStyleV4::Glass,
            dock_alpha_percent: 55,
            dock_bottom_offset_dp: 6,
            animation_preset: AnimationPresetV4::Fluid,
            animation_speed_percent: 100,
            adaptive_normalize_icons: true,
            hide_all_labels: false,
            show_folder_chrome_in_open: false,
            split_swipe_down_enabled: true,
            at_a_glance_enabled: true,
            at_a_glance_slots: vec![
                AtAGlanceSlotV4::Date,
                AtAGlanceSlotV4::Battery,
                AtAGlanceSlotV4::NextAlarm,
                AtAGlanceSlotV4::Flashlight,
            ],
            app_locale: String::new(),
            wallpaper_dim_percent: 0,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct UsageStatV4 {
    pub key: AppKeyV4,
    pub score: f64,
    pub last_launch_ms: u64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct LauncherStateV4 {
    pub schema_version: u32,
    pub grid: GridConfigV4,
    pub settings: LauncherSettingsV4,
    pub apps: Vec<AppCatalogEntryV4>,
    pub home_items: Vec<HomeItemV4>,
    pub dock_items: Vec<Option<DockItemV4>>,
    pub usage: Vec<UsageStatV4>,
    pub next_id: u64,
    pub default_page: u16,
    pub page_count: u16,
    pub dock_rows: u8,
    pub swipe_up_actions: Vec<SwipeUpBindingV4>,
}
