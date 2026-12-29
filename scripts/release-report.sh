#!/usr/bin/env bash
set -euo pipefail

FLAVOR=""
APK=""

while [[ $# -gt 0 ]]; do
  case "$1" in
    --flavor)
      FLAVOR="${2:-}"
      shift 2
      ;;
    --flavor=*)
      FLAVOR="${1#--flavor=}"
      shift
      ;;
    -h|--help)
      echo "Kullanim: $0 [--flavor offline|extended] [apk-yolu]"
      exit 0
      ;;
    *)
      if [[ -z "${APK}" ]]; then
        APK="$1"
        shift
      else
        echo "HATA: Beklenmeyen arguman: $1" >&2
        exit 1
      fi
      ;;
  esac
done

if [[ -z "${APK}" ]]; then
  for cand in \
    "app/build/outputs/apk/offline/release/app-offline-release.apk" \
    "app/build/outputs/apk/offline/release/app-offline-release-unsigned.apk" \
    "app/build/outputs/apk/offline/preview/app-offline-preview.apk" \
    "app/build/outputs/apk/release/app-release.apk" \
    "app/build/outputs/apk/release/app-release-unsigned.apk" \
    "app/build/outputs/apk/preview/app-preview.apk"; do
    if [[ -f "${cand}" ]]; then
      if [[ -z "${APK}" || "${cand}" -nt "${APK}" ]]; then
        APK="${cand}"
      fi
    fi
  done
fi
if [[ -z "${APK}" || ! -f "${APK}" ]]; then
  echo "HATA: Release/Preview APK bulunamadi." >&2
  exit 1
fi

if [[ -z "${FLAVOR}" ]]; then
  if [[ "${APK}" == *"extended"* ]]; then
    FLAVOR="extended"
  else
    FLAVOR="offline"
  fi
fi

if [[ "${FLAVOR}" != "offline" && "${FLAVOR}" != "extended" ]]; then
  echo "HATA: Gecersiz flavor '${FLAVOR}' (offline veya extended olmali)." >&2
  exit 1
fi

echo "=== RELEASE RAPORU (${FLAVOR}) ==="
echo "APK: ${APK}"
ls -lh "${APK}"
APK_BYTES="$(wc -c < "${APK}" | tr -d '[:space:]')"
echo "APK (bayt): ${APK_BYTES}"

echo ""
echo "--- En buyuk APK bilesenleri ---"
unzip -l "${APK}" | awk 'NR>3 && NF>=4 {print $1, $4}' | sort -rn | head -n 12

echo ""
echo "--- Native .so dosyalari ve 16 KB ELF (LOAD + GNU_RELRO) ---"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
ZIPALIGN="${SDK}/build-tools/37.0.0/zipalign"
NDK_DIR="${ANDROID_NDK_HOME:-${SDK}/ndk/30.0.16248370}"
READELF="${NDK_DIR}/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-readelf"

if [[ -x "${ZIPALIGN}" ]]; then
  "${ZIPALIGN}" -c -P 16 4 "${APK}"
  echo "[OK] zipalign -P 16 basarili"
else
  echo "UYARI: zipalign bulunamadi (${ZIPALIGN})" >&2
fi

if [[ -x "${READELF}" ]]; then
  TMP_SO="$(mktemp -d)"
  trap 'rm -rf "${TMP_SO}"' EXIT
  unzip -o -q "${APK}" "lib/*" -d "${TMP_SO}"
  SO_COUNT=0
  while IFS= read -r SO; do
    SO_COUNT=$((SO_COUNT + 1))
    SZ="$(wc -c < "${SO}" | tr -d '[:space:]')"
    echo "SO: ${SO#${TMP_SO}/} (${SZ} bayt)"
    OUT_PH="$("${READELF}" -Wl "${SO}")"
    echo "${OUT_PH}" | grep -E "LOAD|RELRO"
    if ! printf "%s\n" "${OUT_PH}" | python3 -c '
import sys

so_path = sys.argv[1]
load_count = 0
bad_loads = []
relro_warnings = []

for raw_line in sys.stdin:
    parts = raw_line.split()
    if not parts:
        continue
    if parts[0] == "LOAD":
        load_count += 1
        align = int(parts[-1], 16)
        if align < 16384:
            bad_loads.append(raw_line.rstrip())
    elif parts[0] == "GNU_RELRO" and len(parts) >= 6:
        vaddr = int(parts[2], 16)
        memsz = int(parts[5], 16)
        end_addr = vaddr + memsz
        if end_addr % 16384 != 0:
            relro_warnings.append(f"Bilgi — GNU_RELRO sonu 4KB sinirinda (LOAD 16KB OK): {end_addr}")

if load_count == 0 or bad_loads:
    print(f"HATA: 16 KB LOAD hizalamasi basarisiz: {so_path}", file=sys.stderr)
    for line in bad_loads:
        print(line, file=sys.stderr)
    sys.exit(1)

for w in relro_warnings:
    print(f"UYARI: {so_path} -> {w}", file=sys.stderr)
' "${SO}"; then
      exit 1
    fi
  done < <(find "${TMP_SO}" -type f -name "*.so" | sort)
  if [[ "${SO_COUNT}" -eq 0 ]]; then
    echo "HATA: APK icinde hic native .so bulunamadi." >&2
    exit 1
  fi
  echo "[OK] Toplam ${SO_COUNT} native .so 16 KB LOAD hizalamasi gecti."
else
  echo "HATA: llvm-readelf bulunamadi (${READELF})" >&2
  exit 1
fi

AAPT2="${SDK}/build-tools/37.0.0/aapt2"
if [[ -x "${AAPT2}" ]]; then
  echo ""
  echo "--- Manifest Izin Allowlist Kontrolu (${FLAVOR}) ---"
  PERMS="$("${AAPT2}" dump permissions "${APK}")"
  echo "${PERMS}"

  FORBIDDEN_ALL="android[.]permission[.](QUERY_ALL_PACKAGES|READ_MEDIA_IMAGES|REQUEST_INSTALL_PACKAGES|CAMERA|ACCESS_FINE_LOCATION|ACCESS_COARSE_LOCATION)"
  BAD_FORBIDDEN="$(echo "${PERMS}" | grep "^uses-permission:" | grep -E "${FORBIDDEN_ALL}" || true)"
  if [[ -n "${BAD_FORBIDDEN}" ]]; then
    echo "HATA: Her iki flavor icin yasak izin tespit edildi:" >&2
    echo "${BAD_FORBIDDEN}" >&2
    exit 1
  fi

  if [[ "${FLAVOR}" == "offline" ]]; then
    # SYSTEM_ALERT_WINDOW and RECEIVE_BOOT_COMPLETED are never allowed in offline.
    BAD_OFFLINE_OVERLAY="$(echo "${PERMS}" | grep "^uses-permission:" | grep -E "android[.]permission[.](SYSTEM_ALERT_WINDOW|RECEIVE_BOOT_COMPLETED)" || true)"
    if [[ -n "${BAD_OFFLINE_OVERLAY}" ]]; then
      echo "HATA: 'offline' flavor sistem overlay/boot izni iceremez:" >&2
      echo "${BAD_OFFLINE_OVERLAY}" >&2
      exit 1
    fi
    ALLOW_RE="android[.]permission[.](EXPAND_STATUS_BAR|ACCESS_HIDDEN_PROFILES|SET_WALLPAPER|REQUEST_DELETE_PACKAGES)|DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
  else
    ALLOW_RE="android[.]permission[.](EXPAND_STATUS_BAR|ACCESS_HIDDEN_PROFILES|SET_WALLPAPER|REQUEST_DELETE_PACKAGES|INTERNET|ACCESS_NETWORK_STATE|WAKE_LOCK|RECEIVE_BOOT_COMPLETED|FOREGROUND_SERVICE|FOREGROUND_SERVICE_SPECIAL_USE|SYSTEM_ALERT_WINDOW)|DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
  fi

  BAD_PERMS="$(echo "${PERMS}" | grep "^uses-permission:" | grep -vE "${ALLOW_RE}" || true)"
  if [[ -n "${BAD_PERMS}" ]]; then
    echo "HATA: '${FLAVOR}' allowlist disi izin tespit edildi:" >&2
    echo "${BAD_PERMS}" >&2
    exit 1
  fi
  echo "[OK] Tum izinler '${FLAVOR}' allowlist icinde."
else
  echo "HATA: aapt2 bulunamadi (${AAPT2})" >&2
  exit 1
fi

echo ""
echo "--- R8 Config Analyzer ve Mapping Dosyalari ---"
for r in \
  "app/build/reports/r8/r8-config-analyzer-${FLAVOR}Release.html" \
  "app/build/reports/r8/r8-config-analyzer-${FLAVOR}-release.html" \
  "app/build/reports/r8/r8-config-analyzer-release.html" \
  "app/build/outputs/mapping/${FLAVOR}Release/configanalyzer.html" \
  "app/build/outputs/mapping/${FLAVOR}Preview/mapping.txt" \
  "app/build/outputs/mapping/${FLAVOR}Release/mapping.txt"; do
  if [[ -f "${r}" ]]; then
    echo "[VAR] ${r}"
  fi
done
