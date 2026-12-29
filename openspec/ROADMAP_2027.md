# Mutlu Launcher — 2027 Yol Haritası ve Oturumlar Arası Devir Belgesi

> Bu dosya, 4 fazın ayrı sohbetlerde kesintisiz yürütülmesi için repo içi tek gerçek kaynak (single source of truth) olarak tutulur. Her faz tamamlandığında ilgili satır güncellenir ve sıradaki faz için yeni sohbet mesajı üretilir.

## Faz Durum Tablosu

| Faz | OpenSpec Change | Durum | Not |
|---|---|---|---|
| **Faz 1** | `modern-ux-perf-offline` | `done` | Arşivlendi (`openspec/changes/archive/2026-12-28-modern-ux-perf-offline/`, 7 spec `openspec/specs/` altına senkronize edildi). Tüm doğrulama kapıları yeşil. |
| **Faz 2** | `core-v4-modes-widgets-i18n` | `done` | Arşivlendi (`openspec/changes/archive/2026-12-28-core-v4-modes-widgets-i18n/`, 6 yeni spec `openspec/specs/` altına senkronize edildi, 13/13 strict validate). Tüm doğrulama kapıları yeşil. |
| **Faz 3** | `extended-flavor-connected-mcp` | `done` | Arşivlendi (`openspec/changes/archive/2026-12-29-extended-flavor-connected-mcp/`, 5 yeni spec `openspec/specs/` altına senkronize edildi, 18/18 strict validate). Tüm doğrulama kapıları yeşil. `offline` / `extended` flavor ayrımı, GitHub günlük güncelleme denetleyici (`hypf1xy/Mutlu`), Open-Meteo hava durumu, modern Medya Oynatıcı, yerel `127.0.0.1` Streamable HTTP MCP. |
| **Faz 4** | `extended-system-overlays-2027` | `done (arşiv onayı bekliyor)` | Sistem geneli Sohbet Baloncuğu, Dynamic Island, Assistive Touch (`SYSTEM_ALERT_WINDOW` + explicit `RECEIVE_BOOT_COMPLETED` boot restore, `specialUse` foreground service) ve final 2027 doğrulama kapıları tamamlandı; 21/21 görev, tüm Rust/Android/lint/R8/release-report/16 KB/izin allowlist kapıları yeşil. Delta spec senkronizasyonu ve arşivleme kullanıcı onayı bekliyor. |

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
- **2026-12-28 (Faz 3 Uygulama & Doğrulama):** `extended-flavor-connected-mcp` tamamlandı (`core/` ve `SCHEMA_VERSION = 4`, `PROTOCOL.md`, `BACKUP_FORMAT.md` dokunulmadan korundu). `offline` varsayılan (`com.mutlu.launcher`) ve `extended` opt-in (`com.mutlu.launcher.extended`) flavor ayrımı `ExtendedFeatureProvider` seam ile kuruldu; tek yeni bağımlılık `extendedImplementation` kapsamında `androidx.work:work-runtime-ktx:2.12.0`. Rust kapıları (`fmt`, `clippy`, `55 passed / 2 ignored`, `cargo deny` OK), Kotlin testleri (`offlineDebug 54/54`, `extendedDebug 66/66`), Lint (`offlineDebug 0 errors / 13 warnings`, `extendedDebug 0 errors / 24 warnings`, `0 MissingTranslation`), Preview APK (`offline` `4,694,447 B`, `extended` `5,081,294 B`, `liblauncher_core.so` `1,019,888 B`), R8 Config Analyzer ve `release-report.sh` (her iki flavor için 16 KB `LOAD` + `zipalign -P 16` + ayrı allowlist OK; `offline` modu `extended` APK'sını reddetti) geçti. `PERMISSIONS.md`, `openspec/config.yaml`, `.github/workflows/ci.yml`, `scripts/release-report.sh` ve `BASELINE.md` güncellendi. Arşivleme ve commit/push için kullanıcı onayı bekleniyor.
- **2026-12-29 (Faz 3 Arşiv & Teslim):** Kullanıcı onayıyla 5 yeni spec (`edition-flavor-isolation`, `github-update-checker`, `weather-forecast-card`, `extended-media-player`, `local-mcp-server`) `openspec/specs/` altına senkronize edilip `openspec validate --specs --strict` (18/18) doğrulandı; `extended-flavor-connected-mcp` değişikliği `openspec/changes/archive/2026-12-29-extended-flavor-connected-mcp/` konumuna arşivlendi.
- **2026-12-29 (Faz 4 Uygulama & Doğrulama):** `extended-system-overlays-2027` tamamlandı (`core/`, `PROTOCOL.md`, `BACKUP_FORMAT.md` dokunulmadan korundu; yeni bağımlılık yok). `extended` yalnızca `SYSTEM_ALERT_WINDOW` + explicit `RECEIVE_BOOT_COMPLETED`, non-exported `SystemOverlayService` (`specialUse`) ve `OverlayBootReceiver` ekledi; overlay kabukları `ExtendedFeatureProvider` seam + `LauncherActionDispatcher` üzerinden çalışır, `offline` izin/sınıf içermez. Varsayılan kapalı onay diyaloğu, izin akışı, kalıcı Durdur bildirimi, izin iptali temizliği, boot restore, sürüklenebilir Assistive Touch, sayı-only bildirim baloncuğu ve Dynamic Island medya şeridi eklendi. Doğrulama: Rust (`fmt`/`clippy`/`55 passed, 2 ignored`/`cargo deny` OK), Android CI her iki flavor (`offlineDebug 59/59`, `extendedDebug 82/82`, lint `0 errors / 13 warnings` ve `0 errors / 25 warnings`, `0 MissingTranslation`, R8 analyzer her iki flavor), Preview APK (`offline` `4,694,447 B`, `extended` `5,143,722 B`, `liblauncher_core.so` `1,019,888 B`), `release-report.sh --flavor offline|extended` (16 KB `LOAD` + `zipalign -P 16` + ayrı izin allowlist OK) ve `openspec validate extended-system-overlays-2027 --strict` geçti. `PERMISSIONS.md`, `BASELINE.md`, `RELEASE_CHECKLIST.md` güncellendi. Delta spec senkronizasyonu ve arşivleme kullanıcı onayı bekliyor.
