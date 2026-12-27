#!/usr/bin/env bash
set -euo pipefail

APK="${1:-}"
if [[ -z "${APK}" ]]; then
  for cand in     "app/build/outputs/apk/release/app-release.apk"     "app/build/outputs/apk/release/app-release-unsigned.apk"     "app/build/outputs/apk/preview/app-preview.apk"; do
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

echo "=== RELEASE RAPORU ==="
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
    BAD="$(echo "${OUT_PH}" | awk '$1=="LOAD" { a=strtonum($NF); if (a < 16384) print $0 }')"
    if [[ -n "${BAD}" ]]; then
      echo "HATA: 16 KB LOAD hizalamasi basarisiz: ${SO}" >&2
      echo "${BAD}" >&2
      exit 1
    fi
    BAD_RELRO="$(echo "${OUT_PH}" | awk '$1=="GNU_RELRO" { v=strtonum($3); m=strtonum($6); if ((v+m) % 16384 != 0) print "Bilgi — GNU_RELRO sonu 4KB sinirinda (LOAD 16KB OK):", v+m }')"
    if [[ -n "${BAD_RELRO}" ]]; then
      echo "UYARI: ${SO} -> ${BAD_RELRO}" >&2
    fi
  done < <(find "${TMP_SO}" -type f -name "*.so" | sort)
  echo "[OK] Toplam ${SO_COUNT} native .so 16 KB LOAD hizalamasi gecti."
else
  echo "HATA: llvm-readelf bulunamadi (${READELF})" >&2
  exit 1
fi

AAPT2="${SDK}/build-tools/37.0.0/aapt2"
if [[ -x "${AAPT2}" ]]; then
  echo ""
  echo "--- Manifest Izin Allowlist Kontrolu ---"
  PERMS="$("${AAPT2}" dump permissions "${APK}")"
  echo "${PERMS}"
  BAD_PERMS="$(echo "${PERMS}" | grep "^uses-permission:" | grep -vE "android[.]permission[.](EXPAND_STATUS_BAR|ACCESS_HIDDEN_PROFILES|SET_WALLPAPER)|DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION" || true)"
  if [[ -n "${BAD_PERMS}" ]]; then
    echo "HATA: Allowlist disi izin tespit edildi:" >&2
    echo "${BAD_PERMS}" >&2
    exit 1
  fi
  echo "[OK] Tum izinler kilitli allowlist icinde."
else
  echo "HATA: aapt2 bulunamadi (${AAPT2})" >&2
  exit 1
fi

echo ""
echo "--- R8 Config Analyzer ve Mapping Dosyalari ---"
for r in   "app/build/reports/r8/r8-config-analyzer-release.html"   "app/build/outputs/mapping/release/configanalyzer.html"   "app/build/outputs/mapping/preview/mapping.txt"   "app/build/outputs/mapping/release/mapping.txt"; do
  [[ -f "${r}" ]] && echo "[VAR] ${r}"
done
