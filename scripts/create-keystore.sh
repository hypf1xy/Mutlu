#!/usr/bin/env bash
set -euo pipefail

DEST="${1:-$HOME/hafif-launcher-release.jks}"
ALIAS="${2:-hafif-launcher}"

if [[ -f "${DEST}" ]]; then
  echo "HATA: ${DEST} zaten var; üzerine yazılmadı." >&2
  exit 1
fi

keytool -genkeypair \
  -v \
  -keystore "${DEST}" \
  -alias "${ALIAS}" \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000

echo ""
echo "Anahtar oluşturuldu: ${DEST} (alias: ${ALIAS})"
echo "YEDEKLE ve asla git deposuna ekleme!"
echo "İmzalı release derlemek için:"
echo "  RELEASE_KEYSTORE_PATH=${DEST} RELEASE_KEY_ALIAS=${ALIAS} RELEASE_KEYSTORE_PASSWORD=... RELEASE_KEY_PASSWORD=... ./gradlew assembleRelease bundleRelease -PrustReleaseAbis=arm64-v8a"
