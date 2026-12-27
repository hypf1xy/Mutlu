#!/usr/bin/env bash
set -euo pipefail

RUST_PROFILE="${RUST_PROFILE:-debug}"
ABIS="${ABIS:-arm64-v8a}"
OUT_DIR="${OUT_DIR:-app/build/generated/rustJniLibs/${RUST_PROFILE}}"
ANDROID_MIN_SDK="${ANDROID_MIN_SDK:-29}"
ANDROID_NDK_VERSION="${ANDROID_NDK_VERSION:-30.0.16248370}"
export MUTLU_VERSION_CODE="${MUTLU_VERSION_CODE:-8}"
LIB_NAME="liblauncher_core.so"
MAX_RELEASE_SO_BYTES=$((850 * 1024))
mkdir -p "${OUT_DIR}"
OUT_DIR="$(cd "${OUT_DIR}" && pwd)"

if [[ -n "${RUSTFLAGS:-}" || -n "${CARGO_ENCODED_RUSTFLAGS:-}" ]]; then
  echo "HATA: RUSTFLAGS/CARGO_ENCODED_RUSTFLAGS ayarlı olmamalı (.cargo/config.toml 16KB bayraklarını ezer)." >&2
  exit 1
fi

if ! command -v cargo-ndk >/dev/null 2>&1; then
  echo "HATA: cargo-ndk bulunamadı." >&2
  exit 1
fi

if [[ -z "${ANDROID_NDK_HOME:-}" ]]; then
  SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
  if [[ -n "${SDK_ROOT}" && -d "${SDK_ROOT}/ndk/${ANDROID_NDK_VERSION}" ]]; then
    export ANDROID_NDK_HOME="${SDK_ROOT}/ndk/${ANDROID_NDK_VERSION}"
  else
    echo "HATA: ANDROID_NDK_HOME ayarlı değil ve ${ANDROID_NDK_VERSION} NDK bulunamadı." >&2
    exit 1
  fi
fi

PREBUILT_DIR="$(find "${ANDROID_NDK_HOME}/toolchains/llvm/prebuilt" -mindepth 1 -maxdepth 1 -type d | head -n 1)"
LLVM_OBJDUMP="${PREBUILT_DIR}/bin/llvm-objdump"
LLVM_READELF="${PREBUILT_DIR}/bin/llvm-readelf"

IFS=',' read -r -a ABI_ARRAY <<< "${ABIS}"
CARGO_ARGS=(ndk --platform "${ANDROID_MIN_SDK}" -o "${OUT_DIR}")
for abi in "${ABI_ARRAY[@]}"; do
  abi="$(echo "${abi}" | tr -d '[:space:]')"
  [[ -n "${abi}" ]] && CARGO_ARGS+=(-t "${abi}")
done

CARGO_ARGS+=(build)
if [[ "${RUST_PROFILE}" == "release" ]]; then
  CARGO_ARGS+=(--release)
fi

echo "==> cargo ${CARGO_ARGS[*]} (NDK=${ANDROID_NDK_HOME})"
(
  cd core
  cargo "${CARGO_ARGS[@]}"
)

for abi in "${ABI_ARRAY[@]}"; do
  abi="$(echo "${abi}" | tr -d '[:space:]')"
  [[ -z "${abi}" ]] && continue
  SO_PATH="${OUT_DIR}/${abi}/${LIB_NAME}"

  if [[ ! -f "${SO_PATH}" ]]; then
    echo "HATA: Çıktı bulunamadı: ${SO_PATH}" >&2
    exit 1
  fi

  SIZE_BYTES="$(wc -c < "${SO_PATH}" | tr -d '[:space:]')"
  echo "==> ${abi}/${LIB_NAME}: ${SIZE_BYTES} bayt"

  if [[ "${RUST_PROFILE}" == "release" && "${SIZE_BYTES}" -gt "${MAX_RELEASE_SO_BYTES}" ]]; then
    echo "UYARI: Release .so hedefi (850 KB) aşıldı: ${SIZE_BYTES} bayt" >&2
  fi

  if [[ "${abi}" == "arm64-v8a" || "${abi}" == "x86_64" ]]; then
    if [[ -x "${LLVM_OBJDUMP}" ]]; then
      BAD_ALIGN="$("${LLVM_OBJDUMP}" -p "${SO_PATH}" | awk '
        /^[[:space:]]*LOAD[[:space:]]/ {
          if (match($0, /align 2\*\*[0-9]+/)) {
            exp_val = substr($0, RSTART + 9, RLENGTH - 9) + 0
            if (exp_val < 14) print $0
          } else {
            print $0
          }
        }
      ')"
    elif [[ -x "${LLVM_READELF}" ]]; then
      BAD_ALIGN="$("${LLVM_READELF}" -lW "${SO_PATH}" | python3 -c '
import sys
for line in sys.stdin:
    parts = line.split()
    if parts and parts[0] == "LOAD":
        try:
            val = int(parts[-1], 16)
            if val < 16384:
                print(line.rstrip())
        except ValueError:
            print(line.rstrip())
')"
    else
      echo "HATA: llvm-objdump veya llvm-readelf bulunamadı (${PREBUILT_DIR}/bin)." >&2
      exit 1
    fi

    if [[ -n "${BAD_ALIGN}" ]]; then
      echo "HATA: 16 KB ELF hizalama başarısız (${SO_PATH}):" >&2
      echo "${BAD_ALIGN}" >&2
      exit 1
    fi
    echo "    [OK] 16 KB LOAD hizalaması doğrulandı (${abi})"
  fi
done
