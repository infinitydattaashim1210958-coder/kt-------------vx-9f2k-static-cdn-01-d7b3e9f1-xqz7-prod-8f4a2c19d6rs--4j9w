#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUST_MANIFEST="${ROOT_DIR}/rust/Cargo.toml"
OUT_JNILIBS="${ROOT_DIR}/app/src/main/jniLibs"
OUT_UNIFFI="${ROOT_DIR}/app/build/generated/uniffi/main/kotlin"

# Comma- or space-separated Android ABIs; dev includes x86_64 for emulators, prod ships ARM only.
ABIS="${SWADHYAY_ANDROID_ABIS:-arm64-v8a armeabi-v7a x86_64}"

find_host_lib() {
  local crate_name="$1"
  for candidate in \
    "${ROOT_DIR}/rust/target/debug/lib${crate_name}.so" \
    "${ROOT_DIR}/rust/target/debug/lib${crate_name}.dylib"; do
    if [[ -f "${candidate}" ]]; then
      echo "${candidate}"
      return 0
    fi
  done
  return 1
}

check_16k_alignment() {
  local so_path="$1"
  if command -v readelf >/dev/null 2>&1; then
    local aligns
    aligns="$(readelf -lW "${so_path}" 2>/dev/null | awk '$1 == "LOAD" { print $NF }' || true)"
    if [[ -z "${aligns}" ]]; then
      echo "WARN: Could not read LOAD segments for ${so_path}" >&2
      return 0
    fi
    while read -r align; do
      [[ -z "${align}" ]] && continue
      local val=$((align))
      if (( val < 16384 )); then
        echo "WARN: ${so_path} has LOAD alignment ${align} (< 0x4000 / 16 KB)" >&2
        return 1
      fi
    done <<< "${aligns}"
    echo "OK 16KB ELF LOAD alignment: ${so_path}"
  fi
}

echo "=== 1. Cargo fmt, clippy, and swadhyay_core unit tests ==="
cargo fmt --manifest-path "${RUST_MANIFEST}" --all --check
cargo clippy --manifest-path "${RUST_MANIFEST}" --workspace --all-targets -- -D warnings
cargo test --manifest-path "${RUST_MANIFEST}" --workspace --all-targets

echo "=== 2. Build unstripped host debug cdylib & generate UniFFI Kotlin bindings ==="
cargo build --manifest-path "${RUST_MANIFEST}" --package swadhyay_core --lib

SWADHYAY_HOST_LIB="$(find_host_lib swadhyay_core || true)"
if [[ -z "${SWADHYAY_HOST_LIB}" ]]; then
  echo "ERROR: Could not locate host libswadhyay_core shared library in rust/target/debug" >&2
  exit 1
fi

rm -rf "${OUT_UNIFFI}"
mkdir -p "${OUT_UNIFFI}"
(
  cd "${ROOT_DIR}/rust"
  cargo run --package swadhyay_core --features bindgen --bin uniffi-bindgen -- generate \
    --library "${SWADHYAY_HOST_LIB}" \
    --language kotlin \
    --out-dir "${OUT_UNIFFI}"
)

if ! find "${OUT_UNIFFI}" -name "swadhyay_core.kt" | grep -q .; then
  echo "ERROR: uniffi-bindgen did not generate swadhyay_core.kt in ${OUT_UNIFFI}" >&2
  find "${OUT_UNIFFI}" -maxdepth 5 >&2 || true
  exit 1
fi

echo "=== 3. Cross-compile Android JNI .so targets via cargo-ndk (${ABIS}) ==="
mkdir -p "${OUT_JNILIBS}"
NDK_ARGS=()
for abi in ${ABIS}; do
  NDK_ARGS+=("-t" "${abi}")
done

(
  cd "${ROOT_DIR}/rust"
  cargo ndk "${NDK_ARGS[@]}" --platform 29 -o "${OUT_JNILIBS}" \
    build --package swadhyay_core --lib --release
)

for abi in ${ABIS}; do
  SO_PATH="${OUT_JNILIBS}/${abi}/libswadhyay_core.so"
  if [[ ! -f "${SO_PATH}" ]]; then
    echo "ERROR: Missing expected native library: ${SO_PATH}" >&2
    exit 1
  fi
  check_16k_alignment "${SO_PATH}" || true
done

echo "=== Generated swadhyay_core native artifacts ==="
find "${OUT_JNILIBS}" -name "libswadhyay_core.so" -exec ls -lh {} +
find "${OUT_UNIFFI}" -name "*.kt" -exec ls -lh {} +
