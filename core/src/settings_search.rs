use std::collections::{HashMap, HashSet};

use nucleo_matcher::pattern::{CaseMatching, Normalization, Pattern};
use nucleo_matcher::{Config, Matcher, Utf32Str};

use crate::model::{SettingsMatchKind, SettingsRouteId, SettingsSearchHit, SettingsSearchResponse};
use crate::search::fold_turkish;

const MAX_QUERY_CHARS: usize = 128;
const MAX_RELATED: usize = 3;

struct SettingRecord {
    id: &'static str,
    route: SettingsRouteId,
    title: &'static str,
    description: &'static str,
    section: &'static str,
    keywords: &'static [&'static str],
    tags: &'static [&'static str],
}

const SETTINGS_CATALOG: &[SettingRecord] = &[
    // --- Ana Ekran ---
    SettingRecord {
        id: "home.columns",
        route: SettingsRouteId::HomeScreen,
        title: "Sütun sayısı",
        description: "Ana ekran ızgarasındaki yatay sütun sayısı (3–6).",
        section: "Ana Ekran",
        keywords: &[
            "sıra",
            "düzen",
            "grid",
            "ızgara",
            "sütun",
            "kolon",
            "genişlik",
            "dar",
            "geniş",
            "simge sayısı",
            "boşluk",
            "column",
            "columns",
            "layout",
        ],
        tags: &["grid", "layout"],
    },
    SettingRecord {
        id: "home.rows",
        route: SettingsRouteId::HomeScreen,
        title: "Satır sayısı",
        description: "Ana ekran ızgarasındaki dikey satır sayısı (4–7).",
        section: "Ana Ekran",
        keywords: &[
            "sıra",
            "düzen",
            "grid",
            "ızgara",
            "satır",
            "yükseklik",
            "dikey",
            "boşluk",
            "row",
            "rows",
            "layout",
        ],
        tags: &["grid", "layout"],
    },
    SettingRecord {
        id: "home.dock_slots",
        route: SettingsRouteId::HomeScreen,
        title: "Dock yuvası",
        description: "Alt dock çubuğundaki simge yuvası sayısı (3–5).",
        section: "Ana Ekran",
        keywords: &[
            "dock",
            "alt çubuk",
            "alt sıra",
            "yuva",
            "slot",
            "sıra",
            "düzen",
            "grid",
            "ızgara",
            "sütun",
            "sabitle",
            "favori",
        ],
        tags: &["dock", "grid", "layout"],
    },
    SettingRecord {
        id: "home.dock_rows",
        route: SettingsRouteId::HomeScreen,
        title: "Dock satır sayısı",
        description: "Alt dock çubuğunu 1 veya 2 satır olarak ayarlayın.",
        section: "Ana Ekran",
        keywords: &[
            "dock",
            "alt çubuk",
            "çift satır",
            "iki satır",
            "2 satır",
            "satır",
            "sıra",
            "düzen",
            "grid",
            "ızgara",
            "rows",
        ],
        tags: &["dock", "grid", "layout"],
    },
    SettingRecord {
        id: "home.pages",
        route: SettingsRouteId::HomeScreen,
        title: "Ana ekran sayfaları",
        description: "Boş sayfa ekleyin, silin veya varsayılan açılış sayfasını seçin.",
        section: "Ana Ekran",
        keywords: &[
            "sayfa",
            "sayfalar",
            "boş sayfa",
            "ekle",
            "sil",
            "varsayılan sayfa",
            "çoklu sayfa",
            "düzen",
            "sıra",
            "page",
            "pages",
            "default page",
            "home page",
        ],
        tags: &["pages", "layout"],
    },
    SettingRecord {
        id: "home.folders",
        route: SettingsRouteId::HomeScreen,
        title: "Klasörler ve Kapak modu",
        description: "Simgeyi diğerinin üstüne bırakarak klasör oluşturun; uzun basıp yeniden adlandırın veya Kapak modunu açın.",
        section: "Ana Ekran",
        keywords: &[
            "klasör",
            "grup",
            "kapak",
            "cover",
            "klasör kapağı",
            "klasör görünümü",
            "klasör ayarları",
            "birleştir",
            "çöz",
            "yeniden adlandır",
            "folder",
            "folders",
            "group",
        ],
        tags: &["folders", "layout"],
    },
    SettingRecord {
        id: "home.page_transition",
        route: SettingsRouteId::HomeScreen,
        title: "Sayfa geçiş efekti",
        description: "Sayfalar arası kaydırmada standart, derinlik veya küçülme efekti.",
        section: "Ana Ekran",
        keywords: &[
            "geçiş",
            "efekt",
            "animasyon",
            "hareket",
            "kaydır",
            "derinlik",
            "küçülme",
            "standart",
            "transition",
            "animation",
            "depth",
            "scale",
            "motion",
        ],
        tags: &["pages", "motion"],
    },
    SettingRecord {
        id: "home.dock_style",
        route: SettingsRouteId::HomeScreen,
        title: "Dock arka planı",
        description: "Dock çubuğunu cam, koyu veya gizli stilinde gösterin.",
        section: "Ana Ekran",
        keywords: &[
            "dock",
            "cam",
            "buzlu",
            "şeffaf",
            "arka plan",
            "arkaplan",
            "bulanık",
            "koyu",
            "gizli",
            "glass",
            "transparent",
            "blur",
            "dark",
            "hidden",
            "background",
            "bar",
        ],
        tags: &["dock", "glass", "appearance"],
    },
    SettingRecord {
        id: "home.wallpaper_dim",
        route: SettingsRouteId::HomeScreen,
        title: "Duvar kâğıdı karartma",
        description: "Simge ve etiketlerin daha net okunması için duvar kâğıdını karartın (%0–%60).",
        section: "Ana Ekran",
        keywords: &[
            "duvar",
            "duvar kâğıdı",
            "duvar kagidi",
            "wallpaper",
            "resim",
            "fotoğraf",
            "karart",
            "karartma",
            "koyu",
            "karanlık",
            "gece",
            "dim",
            "darken",
            "arka plan",
            "arkaplan",
            "şeffaf",
            "cam",
            "okunabilirlik",
            "kontrast",
        ],
        tags: &["wallpaper", "glass", "darkness"],
    },
    SettingRecord {
        id: "home.labels",
        route: SettingsRouteId::HomeScreen,
        title: "Ana ekran etiketleri",
        description: "Ana ekran simgelerinin altındaki uygulama adlarını gösterin veya gizleyin.",
        section: "Ana Ekran",
        keywords: &[
            "yazı",
            "etiket",
            "isim",
            "ad",
            "uygulama adı",
            "yeniden adlandır",
            "gizle",
            "göster",
            "label",
            "labels",
            "text",
            "name",
            "rename",
            "boyut",
            "minimal",
        ],
        tags: &["labels", "text"],
    },
    SettingRecord {
        id: "home.at_a_glance",
        route: SettingsRouteId::HomeScreen,
        title: "Çevrimdışı özet satırı",
        description: "Ana ekran üstünde tarih, sonraki alarm, pil ve el feneri çubuğu.",
        section: "Ana Ekran",
        keywords: &[
            "özet",
            "tarih",
            "saat",
            "takvim",
            "alarm",
            "pil",
            "şarj",
            "fener",
            "ışık",
            "el feneri",
            "at a glance",
            "date",
            "battery",
            "torch",
            "flashlight",
            "widget",
        ],
        tags: &["glance", "torch"],
    },
    // --- Çekmece ve Görünüm ---
    SettingRecord {
        id: "drawer.labels",
        route: SettingsRouteId::Drawer,
        title: "Çekmece etiketleri",
        description: "Uygulama çekmecesinde simge adlarını gösterin veya gizleyin.",
        section: "Çekmece ve Görünüm",
        keywords: &[
            "yazı",
            "etiket",
            "isim",
            "ad",
            "çekmece",
            "gizle",
            "göster",
            "yeniden adlandır",
            "label",
            "labels",
            "name",
            "text",
            "drawer",
        ],
        tags: &["labels", "text", "drawer"],
    },
    SettingRecord {
        id: "drawer.suggested",
        route: SettingsRouteId::Drawer,
        title: "Sık kullanılanlar satırı",
        description: "Çekmecenin üstünde en sık açılan uygulamaları gösterin.",
        section: "Çekmece ve Görünüm",
        keywords: &[
            "sık",
            "öneri",
            "önerilen",
            "favori",
            "çekmece",
            "üst satır",
            "suggested",
            "frequent",
            "top",
            "drawer",
        ],
        tags: &["drawer", "layout"],
    },
    SettingRecord {
        id: "drawer.recent",
        route: SettingsRouteId::Drawer,
        title: "Son kurulanlar satırı",
        description: "Yeni yüklenen veya güncellenen uygulamaları üstte gösterin.",
        section: "Çekmece ve Görünüm",
        keywords: &[
            "son",
            "yeni",
            "kurulan",
            "yüklenen",
            "güncellenen",
            "çekmece",
            "recent",
            "installed",
            "updated",
            "new",
            "drawer",
        ],
        tags: &["drawer", "layout"],
    },
    SettingRecord {
        id: "drawer.columns",
        route: SettingsRouteId::Drawer,
        title: "Çekmece sütun sayısı",
        description: "Çekmece ızgarasını otomatik veya 3–6 sütun olarak ayarlayın.",
        section: "Çekmece ve Görünüm",
        keywords: &[
            "çekmece", "sütun", "sıra", "düzen", "boşluk", "grid", "ızgara", "otomatik", "kolon",
            "column", "columns", "drawer",
        ],
        tags: &["drawer", "grid", "layout"],
    },
    SettingRecord {
        id: "drawer.row_spacing",
        route: SettingsRouteId::Drawer,
        title: "Çekmece satır aralığı",
        description: "Uygulama satırları arasındaki dikey boşluğu ayarlayın (8–28 dp).",
        section: "Çekmece ve Görünüm",
        keywords: &[
            "satır",
            "aralık",
            "boşluk",
            "sıra",
            "düzen",
            "grid",
            "ızgara",
            "ferah",
            "sıkışık",
            "boyut",
            "spacing",
            "padding",
            "gap",
            "drawer",
        ],
        tags: &["drawer", "grid", "text"],
    },
    SettingRecord {
        id: "drawer.label_size",
        route: SettingsRouteId::Drawer,
        title: "Çekmece etiket boyutu",
        description: "Uygulama çekmecesindeki yazı boyutunu büyütün veya küçültün (10–15 sp).",
        section: "Çekmece ve Görünüm",
        keywords: &[
            "yazı",
            "boyut",
            "büyüt",
            "küçült",
            "font",
            "punto",
            "etiket",
            "isim",
            "label",
            "size",
            "text",
            "scale",
            "drawer",
            "okunabilirlik",
        ],
        tags: &["labels", "text", "drawer"],
    },
    SettingRecord {
        id: "drawer.notification_dots",
        route: SettingsRouteId::Drawer,
        title: "Bildirim noktaları",
        description: "Bildirimi olan uygulama simgelerinde sade nokta göstergesi (içerik okunmaz).",
        section: "Çekmece ve Görünüm",
        keywords: &[
            "bildirim",
            "nokta",
            "rozet",
            "sayı",
            "işaret",
            "uyarı",
            "erişim",
            "notification",
            "notifications",
            "dot",
            "dots",
            "badge",
            "unread",
        ],
        tags: &["notifications", "privacy"],
    },
    SettingRecord {
        id: "drawer.theme_mode",
        route: SettingsRouteId::Drawer,
        title: "Tema modu",
        description: "Sistem, açık, koyu veya tam siyah AMOLED temasını seçin.",
        section: "Çekmece ve Görünüm",
        keywords: &[
            "tema",
            "renk",
            "siyah",
            "karanlık",
            "koyu",
            "açık",
            "aydınlık",
            "gece",
            "amoled",
            "oled",
            "pil",
            "tasarruf",
            "theme",
            "dark",
            "light",
            "black",
            "night",
        ],
        tags: &["theme", "color", "darkness"],
    },
    SettingRecord {
        id: "drawer.dynamic_color",
        route: SettingsRouteId::Drawer,
        title: "Dinamik renk",
        description: "Android 12+ cihazlarda duvar kâğıdınızdan otomatik tema rengi üretir.",
        section: "Çekmece ve Görünüm",
        keywords: &[
            "dinamik",
            "renk",
            "palet",
            "tema",
            "duvar",
            "duvar kâğıdı",
            "resim",
            "material you",
            "monet",
            "otomatik",
            "dynamic",
            "color",
            "wallpaper",
        ],
        tags: &["theme", "color", "wallpaper"],
    },
    SettingRecord {
        id: "drawer.accent_palette",
        route: SettingsRouteId::Drawer,
        title: "Vurgu rengi paleti",
        description: "Dinamik renk kapalıyken kullanılacak manuel renk paleti.",
        section: "Çekmece ve Görünüm",
        keywords: &[
            "renk", "vurgu", "palet", "tema", "mavi", "yeşil", "zümrüt", "deniz", "kehribar",
            "gül", "menekşe", "grafit", "accent", "palette", "color", "theme",
        ],
        tags: &["theme", "color"],
    },
    SettingRecord {
        id: "drawer.blur",
        route: SettingsRouteId::Drawer,
        title: "Arka plan bulanıklığı (Blur)",
        description: "Çekmece ve arama açılırken arka planı bulanıklaştırır (Android 12+).",
        section: "Çekmece ve Görünüm",
        keywords: &[
            "cam",
            "buzlu",
            "şeffaf",
            "bulanık",
            "bulanıklık",
            "blur",
            "arka plan",
            "arkaplan",
            "efekt",
            "frosted",
            "glass",
            "transparent",
            "background",
            "performans",
            "hız",
        ],
        tags: &["glass", "theme", "motion"],
    },
    // --- Simgeler ve İkon Paketi ---
    SettingRecord {
        id: "icons.shape",
        route: SettingsRouteId::Icons,
        title: "Simge şekli",
        description: "Yuvarlak, squircle, altıgen, yonca, çiçek, kalkan ve diğer şekiller.",
        section: "Simgeler ve İkon Paketi",
        keywords: &[
            "simge", "ikon", "şekil", "yuvarlak", "kare", "squircle", "damla", "altıgen", "yonca",
            "çiçek", "kalkan", "hap", "shape", "icon", "circle", "rounded", "hexagon",
        ],
        tags: &["icons", "appearance"],
    },
    SettingRecord {
        id: "icons.size",
        route: SettingsRouteId::Icons,
        title: "Simge boyutu",
        description: "Simgelerin boyut ölçeğini ayarlayın (%75–%125).",
        section: "Simgeler ve İkon Paketi",
        keywords: &[
            "simge",
            "ikon",
            "boyut",
            "büyüt",
            "küçült",
            "ölçek",
            "yazı",
            "size",
            "scale",
            "bigger",
            "smaller",
            "icon",
        ],
        tags: &["icons", "text", "grid"],
    },
    SettingRecord {
        id: "icons.themed",
        route: SettingsRouteId::Icons,
        title: "Temalı / tek renk simgeler",
        description: "Desteklenen simgeleri tema rengine uyumlu tek renk stilde gösterir.",
        section: "Simgeler ve İkon Paketi",
        keywords: &[
            "temalı",
            "tek renk",
            "monokrom",
            "mono",
            "renk",
            "tema",
            "simge",
            "ikon",
            "themed",
            "monochrome",
            "color",
            "icon",
            "material",
        ],
        tags: &["icons", "color", "theme"],
    },
    SettingRecord {
        id: "icons.themed_over_pack",
        route: SettingsRouteId::Icons,
        title: "İkon paketinden bağımsız temalı ikon",
        description: "İkon paketi seçili olsa bile temalı/tek renk görünümü önceliklendirir.",
        section: "Simgeler ve İkon Paketi",
        keywords: &[
            "temalı",
            "bağımsız",
            "paket",
            "ikon paketi",
            "simge",
            "ikon",
            "override",
            "themed",
            "pack",
            "icon",
        ],
        tags: &["icons", "color", "theme"],
    },
    SettingRecord {
        id: "icons.themed_color",
        route: SettingsRouteId::Icons,
        title: "Temalı ikon rengi",
        description: "Temalı simgelerin arka plan ve glif rengini seçin (Otomatik / Mono / özel).",
        section: "Simgeler ve İkon Paketi",
        keywords: &[
            "temalı", "renk", "palet", "mono", "mavi", "yeşil", "kehribar", "gül", "menekşe",
            "simge", "ikon", "themed", "color", "palette", "tint",
        ],
        tags: &["icons", "color", "theme"],
    },
    SettingRecord {
        id: "icons.pack",
        route: SettingsRouteId::Icons,
        title: "İkon paketi",
        description: "Cihazınızda yüklü ikon paketini seçin veya sistem varsayılanına dönün.",
        section: "Simgeler ve İkon Paketi",
        keywords: &[
            "ikon",
            "simge",
            "paket",
            "ikon paketi",
            "tema",
            "değiştir",
            "yükle",
            "pack",
            "icon pack",
            "theme",
            "appfilter",
        ],
        tags: &["icons", "appearance"],
    },
    // --- Arama ---
    SettingRecord {
        id: "search.show_bar",
        route: SettingsRouteId::Search,
        title: "Ana ekranda alt arama çubuğu",
        description: "Ana ekranın altındaki arama çubuğunu gösterin veya gizleyin.",
        section: "Arama",
        keywords: &[
            "arama",
            "ara",
            "arama çubuğu",
            "alt arama",
            "gizle",
            "göster",
            "minimal",
            "search",
            "search bar",
            "hide",
            "bottom",
            "dock",
        ],
        tags: &["search", "dock", "layout"],
    },
    SettingRecord {
        id: "search.position",
        route: SettingsRouteId::Search,
        title: "Arama çubuğunu altta göster",
        description: "Arama ekranında giriş alanını tek el kullanımı için aşağı taşır.",
        section: "Arama",
        keywords: &[
            "arama", "konum", "alt", "üst", "tek el", "klavye", "çubuk", "search", "bottom", "top",
            "position",
        ],
        tags: &["search", "layout"],
    },
    // --- Hareketler ---
    SettingRecord {
        id: "gestures.double_tap",
        route: SettingsRouteId::Gestures,
        title: "Çift dokunuş hareketi",
        description: "Boş ana ekrana çift dokununca çalışacak eylem (Ekran Kilidi, Fener, Arama…).",
        section: "Hareketler",
        keywords: &[
            "çift",
            "çift tık",
            "çift dokunuş",
            "kilit",
            "ekran kilidi",
            "ekran kapat",
            "uyut",
            "fener",
            "ışık",
            "arama",
            "çekmece",
            "bildirim",
            "jest",
            "hareket",
            "double tap",
            "lock",
            "sleep",
            "screen off",
            "gesture",
        ],
        tags: &["gestures", "lock", "torch"],
    },
    SettingRecord {
        id: "gestures.swipe_down",
        route: SettingsRouteId::Gestures,
        title: "Aşağı kaydırma hareketi",
        description: "Ana ekranda aşağı kaydırınca bildirim paneli, arama, fener veya çekmece açılır.",
        section: "Hareketler",
        keywords: &[
            "aşağı",
            "kaydır",
            "aşağı kaydır",
            "bildirim",
            "bildirim paneli",
            "arama",
            "çekmece",
            "fener",
            "ışık",
            "kilit",
            "jest",
            "hareket",
            "swipe down",
            "notifications",
            "gesture",
        ],
        tags: &["gestures", "notifications", "search"],
    },
    SettingRecord {
        id: "gestures.swipe_up",
        route: SettingsRouteId::Gestures,
        title: "Yukarı kaydırma hareketi",
        description: "Ana ekranda yukarı kaydırınca çalışacak eylem (varsayılan: Çekmece).",
        section: "Hareketler",
        keywords: &[
            "yukarı",
            "kaydır",
            "yukarı kaydır",
            "çekmece",
            "arama",
            "fener",
            "ışık",
            "kilit",
            "bildirim",
            "jest",
            "hareket",
            "swipe up",
            "drawer",
            "gesture",
        ],
        tags: &["gestures", "drawer"],
    },
    SettingRecord {
        id: "gestures.accessibility",
        route: SettingsRouteId::Gestures,
        title: "Erişilebilirlik servisi (Ekran Kilidi)",
        description: "Çift dokunuşla ekran kilitleme için isteğe bağlı sistem servisi; içerik okumaz.",
        section: "Hareketler",
        keywords: &[
            "erişilebilirlik",
            "servis",
            "kilit",
            "ekran kilidi",
            "ekran kapat",
            "uyut",
            "çift tık",
            "izin",
            "gizlilik",
            "accessibility",
            "lock",
            "sleep",
            "screen off",
            "service",
        ],
        tags: &["gestures", "lock", "privacy"],
    },
    // --- Duvar Kâğıdı ---
    SettingRecord {
        id: "wallpaper.picker",
        route: SettingsRouteId::Wallpaper,
        title: "Fotoğraf seç ve uygula",
        description: "Depolama izni olmadan fotoğraf seçip kırparak ana veya kilit ekranına uygulayın.",
        section: "Duvar Kâğıdı",
        keywords: &[
            "duvar",
            "duvar kâğıdı",
            "duvar kagidi",
            "resim",
            "fotoğraf",
            "foto",
            "galeri",
            "arka plan",
            "arkaplan",
            "değiştir",
            "kırp",
            "parallax",
            "kaydırılabilir",
            "kilit ekranı",
            "ana ekran",
            "wallpaper",
            "photo",
            "image",
            "picture",
            "crop",
            "background",
        ],
        tags: &["wallpaper", "appearance"],
    },
    SettingRecord {
        id: "wallpaper.generator",
        route: SettingsRouteId::Wallpaper,
        title: "AMOLED ve gradyan duvar kâğıdı üret",
        description: "Çevrimdışı düz AMOLED siyah, düz renk veya pürüzsüz gradyan duvar kâğıdı.",
        section: "Duvar Kâğıdı",
        keywords: &[
            "amoled",
            "siyah",
            "düz",
            "renk",
            "gradyan",
            "geçiş",
            "oluştur",
            "üret",
            "duvar",
            "duvar kâğıdı",
            "arka plan",
            "arkaplan",
            "pil",
            "gece",
            "karanlık",
            "palet",
            "gradient",
            "solid",
            "black",
            "wallpaper",
            "minimal",
        ],
        tags: &["wallpaper", "color", "darkness", "theme"],
    },
    SettingRecord {
        id: "wallpaper.system",
        route: SettingsRouteId::Wallpaper,
        title: "Sistem ve canlı duvar kâğıdı",
        description: "Android sistem duvar kâğıdı veya canlı duvar kâğıdı seçicisini açın.",
        section: "Duvar Kâğıdı",
        keywords: &[
            "canlı",
            "hareketli",
            "sistem",
            "duvar",
            "duvar kâğıdı",
            "resim",
            "wallpaper",
            "live wallpaper",
            "animated",
            "system",
        ],
        tags: &["wallpaper"],
    },
    SettingRecord {
        id: "wallpaper.dim",
        route: SettingsRouteId::Wallpaper,
        title: "Duvar kâğıdı karartma",
        description: "Okunabilirliği artırmak için duvar kâğıdı üstüne koyu katman (%0–%60).",
        section: "Duvar Kâğıdı",
        keywords: &[
            "karart",
            "karartma",
            "duvar",
            "duvar kâğıdı",
            "dim",
            "darken",
            "koyu",
            "karanlık",
            "şeffaf",
            "arka plan",
            "resim",
            "okunabilirlik",
            "kontrast",
        ],
        tags: &["wallpaper", "darkness", "glass"],
    },
    // --- Yedekle ve Geri Yükle ---
    SettingRecord {
        id: "backup.export",
        route: SettingsRouteId::Backup,
        title: "Yedeği dışa aktar (.lcfg)",
        description: "Düzeninizi ve ayarlarınızı yerel CRC-32 korumalı .lcfg dosyasına kaydedin.",
        section: "Yedekle ve Geri Yükle",
        keywords: &[
            "yedek",
            "yedekle",
            "dışa aktar",
            "kaydet",
            "taşı",
            "export",
            "backup",
            "save",
            "lcfg",
            "dosya",
            "transfer",
        ],
        tags: &["backup"],
    },
    SettingRecord {
        id: "backup.import",
        route: SettingsRouteId::Backup,
        title: "Yedekten geri yükle (.lcfg)",
        description: "Önceki bir .lcfg yedek dosyasından tüm düzeninizi ve ayarlarınızı yükleyin.",
        section: "Yedekle ve Geri Yükle",
        keywords: &[
            "yedek",
            "geri yükle",
            "içe aktar",
            "yükle",
            "taşı",
            "sıfırla",
            "import",
            "restore",
            "load",
            "lcfg",
            "backup",
        ],
        tags: &["backup"],
    },
    // --- Hakkında ---
    SettingRecord {
        id: "about.default_home",
        route: SettingsRouteId::About,
        title: "Varsayılan ana ekran ayarı",
        description: "Mutlu’ı cihazınızın varsayılan başlatıcısı yapın veya değiştirin.",
        section: "Hakkında",
        keywords: &[
            "varsayılan",
            "başlatıcı",
            "ana ekran",
            "değiştir",
            "sıfırla",
            "home",
            "launcher",
            "default",
            "role",
        ],
        tags: &["default_home", "about"],
    },
    SettingRecord {
        id: "about.info",
        route: SettingsRouteId::About,
        title: "Sürüm ve gizlilik bilgisi",
        description: "Tamamen çevrimdışı, sıfır reklam, sıfır analitik, sıfır INTERNET izni.",
        section: "Hakkında",
        keywords: &[
            "hakkında",
            "sürüm",
            "versiyon",
            "gizlilik",
            "reklam",
            "internet",
            "çevrimdışı",
            "izin",
            "about",
            "version",
            "privacy",
            "offline",
            "rust",
        ],
        tags: &["privacy", "about"],
    },
    SettingRecord {
        id: "home.folder_defaults",
        route: SettingsRouteId::HomeScreen,
        title: "Varsayılan klasör görünümü",
        description: "Klasör önizlemesi (2×2, 3×3, Kapak), şekli, sütun sayısı ve cam şeffaflığını ayarlayın.",
        section: "Ana Ekran",
        keywords: &[
            "klasör",
            "klasör stüdyosu",
            "2x2",
            "3x3",
            "kapak",
            "önizleme",
            "şekil",
            "şeffaf",
            "opaklık",
            "cam",
            "sütun",
            "sıralama",
            "folder preview",
            "folder shape",
            "folder columns",
            "opacity",
            "transparent",
        ],
        tags: &["folders", "appearance", "glass"],
    },
    SettingRecord {
        id: "home.layout_lock",
        route: SettingsRouteId::HomeScreen,
        title: "Düzen kilidi",
        description: "Kazara taşıma, silme ve yeniden boyutlandırmayı tek anahtarla engelleyin.",
        section: "Ana Ekran",
        keywords: &[
            "kilit",
            "düzen kilidi",
            "sabitle",
            "taşıma",
            "engelle",
            "lock",
            "layout lock",
            "freeze",
        ],
        tags: &["layout", "lock"],
    },
    SettingRecord {
        id: "drawer.bottom_aligned",
        route: SettingsRouteId::Drawer,
        title: "Tek-el alt hizalı çekmece",
        description: "Arama çubuğu, etiketler ve uygulama listesini tek elle erişim için alta hizalar.",
        section: "Çekmece ve Görünüm",
        keywords: &[
            "tek el", "alt", "hizalı", "çekmece", "one hand", "bottom", "drawer",
        ],
        tags: &["drawer", "layout"],
    },
];

fn tag_label(tag: &str) -> &'static str {
    match tag {
        "grid" => "ızgara & düzen",
        "layout" => "yerleşim",
        "dock" => "dock çubuğu",
        "pages" => "sayfalar",
        "folders" => "klasörler",
        "motion" => "animasyon",
        "glass" => "cam & şeffaflık",
        "appearance" => "görünüm",
        "wallpaper" => "duvar kâğıdı",
        "darkness" => "karanlık & kontrast",
        "labels" => "etiketler",
        "text" => "yazı & boyut",
        "glance" => "özet satırı",
        "torch" => "el feneri",
        "drawer" => "çekmece",
        "notifications" => "bildirimler",
        "privacy" => "gizlilik",
        "theme" => "tema & renk",
        "color" => "renk & palet",
        "icons" => "simgeler",
        "search" => "arama",
        "gestures" => "hareketler",
        "lock" => "ekran kilidi",
        "backup" => "yedekleme",
        "default_home" => "varsayılan başlatıcı",
        "about" => "hakkında",
        _ => "ilgili ayar",
    }
}

fn compact_chars(input: &str) -> Vec<char> {
    input.chars().filter(|c| !c.is_whitespace()).collect()
}

fn typo_threshold(len: usize) -> usize {
    if len <= 5 { 1 } else { 2 }
}

#[optimize(size)]
pub(crate) fn damerau_levenshtein_bounded(
    a: &[char],
    b: &[char],
    max_dist: usize,
) -> Option<usize> {
    let n = a.len();
    let m = b.len();
    if n.abs_diff(m) > max_dist {
        return None;
    }
    if n == 0 {
        return (m <= max_dist).then_some(m);
    }
    if m == 0 {
        return (n <= max_dist).then_some(n);
    }

    let mut prev_prev = vec![0usize; m + 1];
    let mut prev: Vec<usize> = (0..=m).collect();
    let mut curr = vec![0usize; m + 1];

    for i in 1..=n {
        curr[0] = i;
        let mut row_min = curr[0];
        for j in 1..=m {
            let cost = usize::from(a[i - 1] != b[j - 1]);
            let mut best = (prev[j] + 1).min(curr[j - 1] + 1).min(prev[j - 1] + cost);
            if i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1] {
                best = best.min(prev_prev[j - 2] + 1);
            }
            curr[j] = best;
            if best < row_min {
                row_min = best;
            }
        }
        if row_min > max_dist {
            return None;
        }
        std::mem::swap(&mut prev_prev, &mut prev);
        std::mem::swap(&mut prev, &mut curr);
    }

    (prev[m] <= max_dist).then_some(prev[m])
}

fn build_hit(
    record: &SettingRecord,
    score: u32,
    match_kind: SettingsMatchKind,
    matched_reason: Option<String>,
) -> SettingsSearchHit {
    SettingsSearchHit {
        id: record.id.to_owned(),
        route: record.route,
        title: record.title.to_owned(),
        description: record.description.to_owned(),
        section: record.section.to_owned(),
        matched_reason,
        score,
        match_kind,
    }
}

#[optimize(size)]
fn score_record(
    record: &SettingRecord,
    folded_query: &str,
    compact_q: &[char],
    tokens: &[&str],
    pattern: &Pattern,
    matcher: &mut Matcher,
    utf32_buf: &mut Vec<char>,
) -> Option<(u32, SettingsMatchKind, Option<String>)> {
    let folded_title = fold_turkish(record.title);
    let folded_desc = fold_turkish(record.description);
    let folded_section = fold_turkish(record.section);

    if folded_title == folded_query {
        return Some((10_000, SettingsMatchKind::ExactTitle, None));
    }
    if folded_title.starts_with(folded_query) {
        let len_penalty = folded_title.len().min(200) as u32;
        return Some((
            8_800u32.saturating_sub(len_penalty),
            SettingsMatchKind::PrefixTitle,
            None,
        ));
    }
    if folded_title.contains(folded_query) {
        let len_penalty = folded_title.len().min(200) as u32;
        return Some((
            7_600u32.saturating_sub(len_penalty),
            SettingsMatchKind::PrefixTitle,
            None,
        ));
    }

    // Eşanlamlı / anahtar kelime: tam > önek > alt dizgi.
    let mut best_kw: Option<(u32, &'static str)> = None;
    for &kw in record.keywords {
        let fkw = fold_turkish(kw);
        let cand = if fkw == folded_query {
            Some(7_200u32)
        } else if fkw.starts_with(folded_query) {
            Some(6_400u32.saturating_sub(fkw.len().min(100) as u32))
        } else if folded_query.len() >= 3 && fkw.contains(folded_query) {
            Some(5_800u32.saturating_sub(fkw.len().min(100) as u32))
        } else {
            None
        };
        if let Some(s) = cand
            && best_kw.is_none_or(|(prev, _)| s > prev)
        {
            best_kw = Some((s, kw));
        }
    }
    if let Some((s, kw)) = best_kw {
        return Some((s, SettingsMatchKind::Keyword, Some(kw.to_owned())));
    }

    // Çok kelimeli sorgular: tüm kelimelerin veya çoğunun başlık/anahtar kelime/açıklama kapsamı.
    if tokens.len() > 1 {
        let mut matched_tokens = 0usize;
        let mut reasons: Vec<&'static str> = Vec::new();
        for &tok in tokens {
            if tok.is_empty() {
                continue;
            }
            let tok_chars: Vec<char> = tok.chars().collect();
            let mut matched = folded_title.contains(tok)
                || folded_desc.contains(tok)
                || folded_section.contains(tok);
            let mut kw_hit: Option<&'static str> = None;
            for &kw in record.keywords {
                let fkw = fold_turkish(kw);
                if fkw.contains(tok) {
                    matched = true;
                    kw_hit = Some(kw);
                    break;
                }
                if tok_chars.len() >= 4 {
                    let max_d = typo_threshold(tok_chars.len());
                    for word in fkw.split_whitespace() {
                        let w_chars: Vec<char> = word.chars().collect();
                        if damerau_levenshtein_bounded(&tok_chars, &w_chars, max_d).is_some() {
                            matched = true;
                            kw_hit = Some(kw);
                            break;
                        }
                    }
                    if kw_hit.is_some() {
                        break;
                    }
                }
            }
            if matched {
                matched_tokens += 1;
                if let Some(k) = kw_hit
                    && !reasons.contains(&k)
                    && reasons.len() < 2
                {
                    reasons.push(k);
                }
            }
        }
        if matched_tokens == tokens.len() {
            let reason = if reasons.is_empty() {
                Some(record.section.to_owned())
            } else {
                Some(reasons.join(", "))
            };
            return Some((6_600, SettingsMatchKind::Keyword, reason));
        }
        if matched_tokens > 0 && matched_tokens * 2 >= tokens.len() {
            let reason = if reasons.is_empty() {
                Some(record.section.to_owned())
            } else {
                Some(reasons.join(", "))
            };
            let bonus = (matched_tokens.min(6) * 250) as u32;
            return Some((
                3_500u32.saturating_add(bonus),
                SettingsMatchKind::Description,
                reason,
            ));
        }
    }

    // Yazım hatası toleransı (Damerau-Levenshtein: eksik/fazla/ters harf).
    if compact_q.len() >= 4 {
        let max_d = typo_threshold(compact_q.len());
        let mut best_typo: Option<(usize, String)> = None;

        let compact_title = compact_chars(&folded_title);
        if let Some(d) = damerau_levenshtein_bounded(compact_q, &compact_title, max_d) {
            best_typo = Some((d, "benzer başlık".to_owned()));
        }
        for word in folded_title.split_whitespace() {
            let wc: Vec<char> = word.chars().collect();
            if wc.len() >= 4
                && let Some(d) = damerau_levenshtein_bounded(compact_q, &wc, max_d)
                && best_typo.as_ref().is_none_or(|(pd, _)| d < *pd)
            {
                best_typo = Some((d, "benzer başlık".to_owned()));
            }
        }
        for &kw in record.keywords {
            let fkw = fold_turkish(kw);
            let compact_kw = compact_chars(&fkw);
            if compact_kw.len() >= 4
                && let Some(d) = damerau_levenshtein_bounded(compact_q, &compact_kw, max_d)
                && best_typo.as_ref().is_none_or(|(pd, _)| d < *pd)
            {
                best_typo = Some((d, kw.to_owned()));
            }
            for word in fkw.split_whitespace() {
                let wc: Vec<char> = word.chars().collect();
                if wc.len() >= 4
                    && let Some(d) = damerau_levenshtein_bounded(compact_q, &wc, max_d)
                    && best_typo.as_ref().is_none_or(|(pd, _)| d < *pd)
                {
                    best_typo = Some((d, kw.to_owned()));
                }
            }
        }
        if let Some((dist, reason)) = best_typo {
            let penalty = (dist as u32).saturating_mul(350);
            return Some((
                5_200u32.saturating_sub(penalty),
                SettingsMatchKind::Fuzzy,
                Some(reason),
            ));
        }
    }

    // Açıklama veya kategori içinde doğrudan alt dizgi eşleşmesi.
    if folded_desc.contains(folded_query) {
        return Some((
            4_000,
            SettingsMatchKind::Description,
            Some(record.section.to_owned()),
        ));
    }
    if folded_section.contains(folded_query) {
        return Some((
            3_600,
            SettingsMatchKind::Description,
            Some(record.section.to_owned()),
        ));
    }

    // Nucleo alt-dizi (subsequence) bulanık eşleşme fallback'i.
    if compact_q.len() >= 3 {
        utf32_buf.clear();
        if let Some(s) = pattern.score(Utf32Str::new(&folded_title, utf32_buf), matcher)
            && s >= 55
        {
            return Some((
                4_300u32.saturating_add(s),
                SettingsMatchKind::Fuzzy,
                Some("benzer başlık".to_owned()),
            ));
        }

        let mut best_kw_fuzzy: Option<(u32, &'static str)> = None;
        for &kw in record.keywords {
            let fkw = fold_turkish(kw);
            utf32_buf.clear();
            if let Some(s) = pattern.score(Utf32Str::new(&fkw, utf32_buf), matcher)
                && s >= 70
                && best_kw_fuzzy.is_none_or(|(prev, _)| s > prev)
            {
                best_kw_fuzzy = Some((s, kw));
            }
        }
        if let Some((s, kw)) = best_kw_fuzzy {
            return Some((
                3_800u32.saturating_add(s),
                SettingsMatchKind::Fuzzy,
                Some(kw.to_owned()),
            ));
        }
    }

    None
}

#[optimize(size)]
fn build_related(hits: &[SettingsSearchHit], compact_q: &[char]) -> Vec<SettingsSearchHit> {
    if !hits.is_empty() {
        let hit_ids: HashSet<&str> = hits.iter().map(|h| h.id.as_str()).collect();
        let mut tag_weights: HashMap<&'static str, u32> = HashMap::new();
        for (idx, hit) in hits.iter().take(3).enumerate() {
            if let Some(rec) = SETTINGS_CATALOG.iter().find(|r| r.id == hit.id) {
                let w = u32::try_from(3usize.saturating_sub(idx)).unwrap_or(1);
                for &tag in rec.tags {
                    *tag_weights.entry(tag).or_insert(0) += w;
                }
            }
        }

        let mut candidates: Vec<(u32, &'static str, &SettingRecord)> = Vec::new();
        for rec in SETTINGS_CATALOG {
            if hit_ids.contains(rec.id) {
                continue;
            }
            let mut total = 0u32;
            let mut best_tag: Option<(u32, &'static str)> = None;
            for &tag in rec.tags {
                if let Some(&w) = tag_weights.get(tag) {
                    total = total.saturating_add(w);
                    if best_tag.is_none_or(|(bw, _)| w > bw) {
                        best_tag = Some((w, tag));
                    }
                }
            }
            if total > 0
                && let Some((_, tag)) = best_tag
            {
                candidates.push((total, tag, rec));
            }
        }
        candidates.sort_by(|a, b| b.0.cmp(&a.0).then_with(|| a.2.title.cmp(b.2.title)));
        return candidates
            .into_iter()
            .take(MAX_RELATED)
            .map(|(score, tag, rec)| {
                build_hit(
                    rec,
                    score,
                    SettingsMatchKind::Related,
                    Some(tag_label(tag).to_owned()),
                )
            })
            .collect();
    }

    // Sonuç yoksa en yakın yazım önerisi (mesafe <= 3), o da yoksa temel öneriler.
    let mut near: Vec<(usize, &SettingRecord)> = Vec::new();
    if compact_q.len() >= 3 {
        for rec in SETTINGS_CATALOG {
            let mut best_d: Option<usize> = None;
            let ft = compact_chars(&fold_turkish(rec.title));
            if let Some(d) = damerau_levenshtein_bounded(compact_q, &ft, 3) {
                best_d = Some(d);
            }
            for &kw in rec.keywords {
                let fk = compact_chars(&fold_turkish(kw));
                if let Some(d) = damerau_levenshtein_bounded(compact_q, &fk, 3)
                    && best_d.is_none_or(|pd| d < pd)
                {
                    best_d = Some(d);
                }
            }
            if let Some(d) = best_d {
                near.push((d, rec));
            }
        }
        near.sort_by(|a, b| a.0.cmp(&b.0).then_with(|| a.1.title.cmp(b.1.title)));
        if !near.is_empty() {
            return near
                .into_iter()
                .take(MAX_RELATED)
                .map(|(d, rec)| {
                    build_hit(
                        rec,
                        u32::try_from(10usize.saturating_sub(d)).unwrap_or(1),
                        SettingsMatchKind::Related,
                        Some("yakın öneri".to_owned()),
                    )
                })
                .collect();
        }
    }

    const STARTER_IDS: [&str; 3] = [
        "wallpaper.picker",
        "drawer.theme_mode",
        "gestures.double_tap",
    ];
    STARTER_IDS
        .iter()
        .filter_map(|id| SETTINGS_CATALOG.iter().find(|r| r.id == *id))
        .map(|rec| build_hit(rec, 1, SettingsMatchKind::Related, Some("öneri".to_owned())))
        .collect()
}

#[optimize(size)]
pub fn search_settings(query: &str, limit: usize) -> SettingsSearchResponse {
    let trimmed: String = query.trim().chars().take(MAX_QUERY_CHARS).collect();
    if trimmed.is_empty() || limit == 0 {
        return SettingsSearchResponse {
            hits: Vec::new(),
            related: Vec::new(),
        };
    }

    let safe_limit = limit.clamp(1, 50);
    let folded_query = fold_turkish(&trimmed);
    let compact_q = compact_chars(&folded_query);
    let tokens: Vec<&str> = folded_query.split_whitespace().collect();

    let mut matcher = Matcher::new(Config::DEFAULT);
    let pattern = Pattern::parse(&folded_query, CaseMatching::Ignore, Normalization::Never);
    let mut utf32_buf = Vec::new();

    let mut hits = Vec::new();
    for rec in SETTINGS_CATALOG {
        if let Some((score, kind, reason)) = score_record(
            rec,
            &folded_query,
            &compact_q,
            &tokens,
            &pattern,
            &mut matcher,
            &mut utf32_buf,
        ) {
            hits.push(build_hit(rec, score, kind, reason));
        }
    }

    hits.sort_by(|a, b| b.score.cmp(&a.score).then_with(|| a.title.cmp(&b.title)));
    hits.truncate(safe_limit);

    let related = build_related(&hits, &compact_q);
    SettingsSearchResponse { hits, related }
}

#[cfg(test)]
#[allow(clippy::unwrap_used, clippy::expect_used)]
mod tests {
    use super::*;
    use crate::engine::CoreSession;
    use crate::model::CoreCommand;

    fn hit_ids(query: &str) -> Vec<String> {
        search_settings(query, 12)
            .hits
            .into_iter()
            .map(|h| h.id)
            .collect()
    }

    #[test]
    fn semantic_synonyms_find_expected_settings() {
        let lock_hits = hit_ids("ekran kapat");
        assert!(lock_hits.contains(&"gestures.double_tap".to_owned()));
        assert!(lock_hits.contains(&"gestures.accessibility".to_owned()));

        let glass_hits = hit_ids("buzlu");
        assert!(glass_hits.contains(&"drawer.blur".to_owned()));
        assert!(glass_hits.contains(&"home.dock_style".to_owned()));

        let color_hits = hit_ids("amoled");
        assert!(color_hits.contains(&"drawer.theme_mode".to_owned()));
        assert!(color_hits.contains(&"wallpaper.generator".to_owned()));

        let backup_hits = hit_ids("export");
        assert!(backup_hits.contains(&"backup.export".to_owned()));

        let folder_hits = hit_ids("kapak");
        assert!(folder_hits.contains(&"home.folders".to_owned()));

        let wp_hits = hit_ids("fotoğraf");
        assert!(wp_hits.contains(&"wallpaper.picker".to_owned()));
    }

    #[test]
    fn typo_tolerant_and_turkish_folded_queries_work() {
        assert!(hit_ids("amloled").contains(&"drawer.theme_mode".to_owned()));
        assert!(hit_ids("duvarkagdi").contains(&"wallpaper.picker".to_owned()));
        assert!(hit_ids("blür").contains(&"drawer.blur".to_owned()));
        assert!(hit_ids("kapka").contains(&"home.folders".to_owned()));
        assert!(hit_ids("cift tik").contains(&"gestures.double_tap".to_owned()));
    }

    #[test]
    fn related_items_are_capped_and_disjoint_from_hits() {
        let resp = search_settings("kilit", 5);
        assert!(!resp.hits.is_empty());
        assert!(resp.related.len() <= MAX_RELATED);
        let ids: HashSet<&str> = resp.hits.iter().map(|h| h.id.as_str()).collect();
        for rel in &resp.related {
            assert!(!ids.contains(rel.id.as_str()));
            assert_eq!(rel.match_kind, SettingsMatchKind::Related);
        }
    }

    #[test]
    fn empty_and_unmatched_queries_behave_safely() {
        let empty = search_settings("   ", 10);
        assert!(empty.hits.is_empty());
        assert!(empty.related.is_empty());

        let miss = search_settings("zzzzqqqqxxxx", 10);
        assert!(miss.hits.is_empty());
        assert_eq!(miss.related.len(), 3);
    }

    #[test]
    fn dispatch_search_settings_uses_command_tag_28() {
        let cmd = CoreCommand::SearchSettings {
            query: "wallpaper".to_owned(),
            limit: 8,
        };
        let encoded = postcard::to_allocvec(&cmd).unwrap();
        assert_eq!(encoded[0], 28);

        let mut session = CoreSession::default();
        let env = session.dispatch_envelope(&encoded);
        assert!(env.ok);
        let resp: SettingsSearchResponse = postcard::from_bytes(&env.payload).unwrap();
        assert!(
            resp.hits
                .iter()
                .any(|h| h.route == SettingsRouteId::Wallpaper)
        );
    }
}
