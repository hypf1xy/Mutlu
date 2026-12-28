# Mutlu Launcher — 2027 Yol Haritası ve Oturumlar Arası Devir Belgesi

> Bu dosya, 4 fazın ayrı sohbetlerde kesintisiz yürütülmesi için repo içi tek gerçek kaynak (single source of truth) olarak tutulur. Her faz tamamlandığında ilgili satır güncellenir ve sıradaki faz için yeni sohbet mesajı üretilir.

## Faz Durum Tablosu

| Faz | OpenSpec Change | Durum | Not |
|---|---|---|---|
| **Faz 1** | `modern-ux-perf-offline` | `done` | Arşivlendi (`openspec/changes/archive/2026-12-28-modern-ux-perf-offline/`, 7 spec `openspec/specs/` altına senkronize edildi). Tüm doğrulama kapıları yeşil. |
| **Faz 2** | `core-v4-modes-widgets-i18n` | `done` | Arşivlendi (`openspec/changes/archive/2026-12-28-core-v4-modes-widgets-i18n/`, 6 yeni spec `openspec/specs/` altına senkronize edildi, 13/13 strict validate). Tüm doğrulama kapıları yeşil. |
| **Faz 3** | `extended-flavor-connected-mcp` | `planned` | `offline` / `extended` flavor ayrımı, GitHub günlük güncelleme denetleyici, Hava Durumu, modern Medya Oynatıcı, yerel `127.0.0.1` Streamable HTTP MCP. |
| **Faz 4** | `extended-system-overlays-2027` | `planned` | Sistem geneli Sohbet Baloncuğu, Dynamic Island, Assistive Touch (`SYSTEM_ALERT_WINDOW` + opt-in listener) ve final 2027 optimizasyon/release kapıları. |

---

## Kilitlenen Mimari Kararlar (Tüm Fazlarda Geçerli)

1. **İki ürün flavor'ı (Faz 3'te ayrılır):**
   - `offline` (varsayılan): Mevcut katı `PERMISSIONS.md` allowlist'i değişmez (`INTERNET`, `SYSTEM_ALERT_WINDOW`, `QUERY_ALL_PACKAGES`, `READ_MEDIA_IMAGES`, `REQUEST_INSTALL_PACKAGES`, `CAMERA` **yasak**).
   - `extended` (opt-in): `src/extended/AndroidManifest.xml` ile opsiyonel `INTERNET`, `SYSTEM_ALERT_WINDOW` ve medya/bildirim içerik erişimi açılır. Tüm bağlantılı/overlay özellikleri varsayılan **kapalı** gelir. `REQUEST_INSTALL_PACKAGES`, `QUERY_ALL_PACKAGES`, `READ_MEDIA_IMAGES`, `CAMERA` her iki flavor'da da yasak kalır.
2. **İki katmanlı overlays:**
   - **Katman 1 (Launcher içi, ek izinsiz — Faz 1):** Dynamic Island, Assistive Touch ve minimal bildirim balonu kabuğu `offline` sürümde de çalışır.
   - **Katman 2 (Sistem geneli, `extended` — Faz 4):** Açık izin onayıyla tüm uygulamaların üzerinde çalışır.
3. **MCP desteği (Faz 3, `extended`, opt-in):**
   - Yalnızca **yerel `127.0.0.1` Streamable HTTP MCP** sunucusu, varsayılan kapalı, rastgele üretilen/yenilenebilir Bearer token + açık onay. Tüm yazma işlemleri `CoreTxCoordinator` üzerinden geçer.
4. **Dil ve teslimat stratejisi:**
   - `app/src/main/res/values/strings.xml` → **İngilizce** (Faz 2'de taşınacak), `app/src/main/res/values-tr/strings.xml` → **Türkçe** + per-app locale seçici.
   - 4 faz, her biri ayrı OpenSpec change ve ayrı sohbette uygulanır.

---

## Sözleşme Kuralları

- **Faz 1:** `PERMISSIONS.md`, `PROTOCOL.md`, `BACKUP_FORMAT.md`, `BASELINE.md` **değişmez**. Rust `core/` şema sürümü değişmez (`SCHEMA_VERSION = 3`). Tüm yeni Faz 1 ayarları `UiPreferences.kt` içindedir.
- **Faz 2:** `schema_v4.rs` eklenir; `v1 -> v2 -> v3 -> v4` geçişi ve golden-byte fixture'ları korunur. `CoreCommand` `0..35` dondurulmuş kalır; yenileri `36+` eklenir. `.lcfg` v2 `CRC-32` ve `8 MiB` sınırı korunur.
- **Faz 3 & 4:** `PERMISSIONS.md` ve `openspec/config.yaml` içine `extended` flavor bölümü eklenir. Yeni her Gradle/Cargo bağımlılığı öncesi kullanıcı onayı alınır.

---

## 2027 Varsayılan Ayar Hedefleri (Yeni Kurulumlar — Faz 2'de Rust/Core'da Kesinleşir)

| Ayar | 2027 Varsayılanı |
|---|---|
| Mod | **Uygulama Çekmecesi** (seçilebilir: Sadece Ana Ekran) |
| Ölçek / Yoğunluk | **Kompakt (%88 ikon, sıkı boşluklar)** |
| İkonlar | **Adaptive normalizasyon açık + Material You uyumu açık** |
| Klasör görünümü | **Minimal (yalnızca uygulamalar)** |
| Dock | **Yüzer yarı şeffaf minimal (kullanıcı: kapalı/tam şeffaf/pill)** |
| Aşağı kaydırma | **Sol yarı = Bildirim Çubuğu, Sağ yarı = Kontrol Paneli** |
| Animasyon | **Fluid (120 Hz spring, azaltılabilir)** |
| Güncelleme (`extended`) | Günlük otomatik kontrol açık (kapatılabilir) |
| MCP & Sistem Overlay (`extended`) | Varsayılan **kapalı** (opt-in) |

---

## Faz 3 Öncesi Netleştirilecek Açık Sorular (Faz 1 ve Faz 2'yi Bloklamaz)

1. GitHub güncelleme denetleyicisi hangi `owner/repo` Releases adresini kontrol edecek?
2. Hava Durumu sağlayıcısı olarak API key istemeyen **Open-Meteo** kullanılsın mı?
3. `extended` paket adı: `com.mutlu.launcher.extended` (yan yana kurulabilir) mi, yoksa `com.mutlu.launcher` (tek kurulum) mi?
4. Faz 3 HTTP/WorkManager/MCP bağımlılıkları için onay.

---

## Her Faz Bitişi Devir Protokolü

Her fazın sohbeti bitmeden önce ajan şu 3 adımı tamamlamalıdır:
1. İlgili OpenSpec doğrulaması + Rust/Android build-test-lint-R8 + `scripts/release-report.sh` kapılarını çalıştır ve gerçek sonuçları raporla.
2. Bu dosyadaki (`openspec/ROADMAP_2027.md`) **Faz Durum Tablosu**nu (`done` / sonraki faz) ve varsa öğrenilen teknik notları güncelle. (Arşivleme kullanıcı onayı sonrası yapılır.)
3. Kullanıcıya **yeni sohbette doğrudan yapıştırabileceği** sıradaki faz başlangıç mesajını ver.

### Oturum Günlüğü
- **2026-12-28 (Planlama):** 4 fazlı yol haritası onaylandı. Faz 1 (`modern-ux-perf-offline`) OpenSpec paketi (`proposal.md`, 7 spec, `design.md`, `tasks.md`) oluşturuldu ve doğrulandı. Kaynak kodda henüz değişiklik yapılmadı.
- **2026-12-28 (Faz 1 Uygulama & Doğrulama):** `values-en/strings.xml` içine 49 eksik çeviri eklendi (`MissingTranslation` lint hataları kapatıldı). `MainActivity.kt` / `AppDrawerSheet.kt` canlı sürükle-bırak akışında Back tuşunun `liveDrawerDragApp` sıfırlaması ve sürükleme sırasında arama sorgusunun korunması (`isLiveDragging`) düzeltildi. Gradle (`assemblePreview`, `testDebugUnitTest`, `lintDebug`, `analyzeReleaseR8Config`), `release-report.sh` (4,2M / 4398527 bayt, SHA-256 `e2b9c8fa550994d3d1b47e2853961b18882ab3a9ffeec4c63f7187dfc87b0b46`, 16 KB `LOAD` + `zipalign -P 16` + izin allowlist OK) ve `openspec validate modern-ux-perf-offline --strict` geçti. `core/` ve sözleşme dosyaları (`AndroidManifest.xml`, `PERMISSIONS.md`, `PROTOCOL.md`, `BACKUP_FORMAT.md`, `BASELINE.md`) dokunulmadan korundu.
- **2026-12-28 (Faz 1 Arşiv & Teslim):** Kullanıcı onayıyla 7 delta spec `openspec/specs/` altına senkronize edilip `openspec validate --specs --strict` (7/7) doğrulandı; `modern-ux-perf-offline` değişikliği `openspec/changes/archive/2026-12-28-modern-ux-perf-offline/` konumuna arşivlendi ve Faz 1 değişiklikleri commit/push edilerek Faz 2'ye hazırlandı.
- **2026-12-28 (Faz 2 Uygulama & Doğrulama):** `core-v4-modes-widgets-i18n` tamamlandı. Rust `core/` (`55 passed, 2 ignored`), Kotlin (`54/54` — `CoreTxCoordinatorTest` v4 fake state ve çift `save` anahtarı + `pref_icon_scale` düzeltildi), `lintDebug` (`0 errors, 13 warnings`, `0 MissingTranslation`), `assembleDebug`, `assemblePreview` (`4,694,447 B`, `liblauncher_core.so` `1,019,888 B`, 16 KB `LOAD` + `zipalign -P 16` + izin allowlist OK), `analyzeReleaseR8Config` ve `openspec validate core-v4-modes-widgets-i18n --strict` geçti. `PROTOCOL.md`, `BACKUP_FORMAT.md` ve `BASELINE.md` güncellendi; `PERMISSIONS.md` dokunulmadan korundu.
- **2026-12-28 (Faz 2 Arşiv & Teslim):** Kullanıcı onayıyla 6 yeni spec `openspec/specs/` altına senkronize edilip `openspec validate --specs --strict` (13/13) doğrulandı; `core-v4-modes-widgets-i18n` değişikliği `openspec/changes/archive/2026-12-28-core-v4-modes-widgets-i18n/` konumuna arşivlendi.
