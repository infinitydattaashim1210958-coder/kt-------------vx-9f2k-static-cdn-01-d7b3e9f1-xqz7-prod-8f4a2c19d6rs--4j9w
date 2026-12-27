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
  elif command -v python3 >/dev/null 2>&1; then
    python3 - "${so_path}" <<'PY'
import struct, sys
path = sys.argv[1]
with open(path, "rb") as f:
    data = f.read(64)
if data[:4] != b"\x7fELF":
    sys.exit(0)
cls = data[4]
endian = "<" if data[5] == 1 else ">"
if cls == 2:
    e_phoff = struct.unpack_from(endian + "Q", data, 32)[0]
    e_phentsize, e_phnum = struct.unpack_from(endian + "HH", data, 54)
    fmt_align = (endian + "Q", 48)
else:
    e_phoff = struct.unpack_from(endian + "I", data, 28)[0]
    e_phentsize, e_phnum = struct.unpack_from(endian + "HH", data, 42)
    fmt_align = (endian + "I", 28)
with open(path, "rb") as f:
    f.seek(e_phoff)
    for _ in range(e_phnum):
        ph = f.read(e_phentsize)
        p_type = struct.unpack_from(endian + "I", ph, 0)[0]
        if p_type == 1:  # PT_LOAD
            p_align = struct.unpack_from(fmt_align[0], ph, fmt_align[1])[0]
            if p_align < 16384:
                print(f"WARN: {path} has PT_LOAD p_align=0x{p_align:x} (< 0x4000)", file=sys.stderr)
                sys.exit(1)
print(f"OK 16KB ELF LOAD alignment: {path}")
PY
  else
    echo "SKIP: Neither readelf nor python3 available to verify 16 KB alignment of ${so_path}"
  fi
}

echo "=== 1. Cargo fmt, clippy, and workspace unit tests ==="
cargo fmt --manifest-path "${RUST_MANIFEST}" --all --check
cargo clippy --manifest-path "${RUST_MANIFEST}" --workspace --all-targets -- -D warnings
cargo test --manifest-path "${RUST_MANIFEST}" --workspace --all-targets

echo "=== 2. Build unstripped host debug cdylibs & generate UniFFI Kotlin bindings ==="
# Release profile enables LTO + strip="symbols", which can remove UNIFFI_META_*
# symbols read by uniffi-bindgen --library. Always generate bindings from the
# unstripped host debug cdylib while keeping --release for Android .so outputs.
cargo build --manifest-path "${RUST_MANIFEST}" --package swadhyay_core --lib
cargo build --manifest-path "${RUST_MANIFEST}" --package dockyard_reader_core --lib

SWADHYAY_HOST_LIB="$(find_host_lib swadhyay_core || true)"
DOCKYARD_HOST_LIB="$(find_host_lib dockyard_reader_core || true)"

if [[ -z "${SWADHYAY_HOST_LIB}" ]]; then
  echo "ERROR: Could not locate host libswadhyay_core shared library in rust/target/debug" >&2
  exit 1
fi
if [[ -z "${DOCKYARD_HOST_LIB}" ]]; then
  echo "ERROR: Could not locate host libdockyard_reader_core shared library in rust/target/debug" >&2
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
  cargo run --package dockyard_reader_core --features bindgen --bin dockyard-uniffi-bindgen -- generate \
    --library "${DOCKYARD_HOST_LIB}" \
    --language kotlin \
    --out-dir "${OUT_UNIFFI}"
)

for expected_pkg in "swadhyay_core" "dockyard_reader_core"; do
  if ! find "${OUT_UNIFFI}" -name "${expected_pkg}.kt" | grep -q .; then
    echo "ERROR: uniffi-bindgen did not generate ${expected_pkg}.kt in ${OUT_UNIFFI}" >&2
    find "${OUT_UNIFFI}" -maxdepth 5 >&2 || true
    exit 1
  fi
done

echo "=== 3. Cross-compile Android JNI .so targets via cargo-ndk (${ABIS}) ==="
mkdir -p "${OUT_JNILIBS}"
NDK_ARGS=()
for abi in ${ABIS}; do
  NDK_ARGS+=("-t" "${abi}")
done

(
  cd "${ROOT_DIR}/rust"
  cargo ndk "${NDK_ARGS[@]}" --platform 24 -o "${OUT_JNILIBS}" \
    build --package swadhyay_core --package dockyard_reader_core --lib --release
)

for abi in ${ABIS}; do
  for lib in "libswadhyay_core.so" "libdockyard_reader_core.so"; do
    SO_PATH="${OUT_JNILIBS}/${abi}/${lib}"
    if [[ ! -f "${SO_PATH}" ]]; then
      echo "ERROR: Missing expected native library: ${SO_PATH}" >&2
      exit 1
    fi
    check_16k_alignment "${SO_PATH}" || true
  done
  PDFIUM_PATH="${OUT_JNILIBS}/${abi}/libpdfium.so"
  if [[ -f "${PDFIUM_PATH}" ]]; then
    check_16k_alignment "${PDFIUM_PATH}" || true
  else
    echo "INFO: ${PDFIUM_PATH} not bundled yet; PDF rendering stays BackendUnavailable until libpdfium.so is supplied."
  fi
done

echo "=== Generated native artifacts ==="
find "${OUT_JNILIBS}" -name "*.so" -exec ls -lh {} +
find "${OUT_UNIFFI}" -name "*.kt" -exec ls -lh {} +
