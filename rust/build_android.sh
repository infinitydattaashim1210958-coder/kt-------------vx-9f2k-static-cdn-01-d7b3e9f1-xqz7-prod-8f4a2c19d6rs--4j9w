#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUST_MANIFEST="${ROOT_DIR}/rust/Cargo.toml"
OUT_JNILIBS="${ROOT_DIR}/app/src/main/jniLibs"
OUT_UNIFFI="${ROOT_DIR}/app/build/generated/uniffi/main/kotlin"

# Comma- or space-separated Android ABIs; dev includes x86_64 for emulators, prod ships ARM only.
ABIS="${SWADHYAY_ANDROID_ABIS:-arm64-v8a armeabi-v7a x86_64}"

echo "=== 1. Cargo fmt, clippy, and unit tests ==="
cargo fmt --manifest-path "${RUST_MANIFEST}" --all --check
cargo clippy --manifest-path "${RUST_MANIFEST}" --all-targets -- -D warnings
cargo test --manifest-path "${RUST_MANIFEST}" --all-targets

echo "=== 2. Build unstripped host debug cdylib & generate UniFFI Kotlin bindings ==="
# Release profile enables LTO + strip="symbols", which can remove UNIFFI_META_*
# symbols read by uniffi-bindgen --library. Always generate bindings from the
# unstripped host debug cdylib while keeping --release for Android .so outputs.
cargo build --manifest-path "${RUST_MANIFEST}" --package swadhyay_core --lib

HOST_LIB=""
for candidate in \
  "${ROOT_DIR}/rust/target/debug/libswadhyay_core.so" \
  "${ROOT_DIR}/rust/target/debug/libswadhyay_core.dylib"; do
  if [[ -f "${candidate}" ]]; then
    HOST_LIB="${candidate}"
    break
  fi
done

if [[ -z "${HOST_LIB}" ]]; then
  echo "ERROR: Could not locate host libswadhyay_core shared library in rust/target/debug" >&2
  exit 1
fi

rm -rf "${OUT_UNIFFI}"
mkdir -p "${OUT_UNIFFI}"
(
  cd "${ROOT_DIR}/rust"
  cargo run --package swadhyay_core --features bindgen --bin uniffi-bindgen -- generate \
    --library "${HOST_LIB}" \
    --language kotlin \
    --out-dir "${OUT_UNIFFI}"
)

if ! find "${OUT_UNIFFI}" -name "*.kt" | grep -q .; then
  echo "ERROR: uniffi-bindgen exited 0 but generated no .kt files in ${OUT_UNIFFI}" >&2
  find "${OUT_UNIFFI}" -maxdepth 5 >&2 || true
  if command -v nm >/dev/null 2>&1; then
    echo "=== UNIFFI_META symbols in ${HOST_LIB} ===" >&2
    nm -D "${HOST_LIB}" 2>/dev/null | grep UNIFFI_META | head -n 20 >&2 || true
    nm "${HOST_LIB}" 2>/dev/null | grep UNIFFI_META | head -n 20 >&2 || true
  fi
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
  cargo ndk "${NDK_ARGS[@]}" --platform 24 -o "${OUT_JNILIBS}" \
    build --package swadhyay_core --lib --release
)

for abi in ${ABIS}; do
  SO_PATH="${OUT_JNILIBS}/${abi}/libswadhyay_core.so"
  if [[ ! -f "${SO_PATH}" ]]; then
    echo "ERROR: Missing expected native library: ${SO_PATH}" >&2
    exit 1
  fi
done

echo "=== Generated native artifacts ==="
find "${OUT_JNILIBS}" -name "libswadhyay_core.so" -exec ls -lh {} +
find "${OUT_UNIFFI}" -name "*.kt" -exec ls -lh {} +
