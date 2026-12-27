# Dockyard Reader — Source & Dependency License Matrix

| Component | Version / Status | License | Type | Status | Notes |
|---|---|---|---|---|---|
| `uniffi` | `0.28.3` | MPL-2.0 | Rust crate | Active | Matches `swadhyay_core` workspace baseline. |
| `serde` / `serde_json` | `1.0` | MIT OR Apache-2.0 | Rust crates | Active | Serialization & sidecar models. |
| `sha2` / `hex` | `0.10` / `0.4` | MIT OR Apache-2.0 | Rust crates | Active | SHA-256 content fingerprinting. |
| `thiserror` | `2.0` | MIT OR Apache-2.0 | Rust crate | Active | Error definitions. |
| `net.java.dev.jna:jna` | `5.14.0` | LGPL-2.1 OR Apache-2.0 (elected Apache-2.0) | Android/JVM | Active | UniFFI Kotlin FFI runtime. |
| `pdfium-render` + `libpdfium.so` | **Pending pin** | MIT/Apache-2.0 (wrapper) + **BSD-3-Clause (native C++ PDFium)** | Rust + Native C++ | **Blocked / Not bundled** | NOT pure Rust. Requires pinned version, 16 KB ELF LOAD alignment, and SHA-256 checksums per ABI. |
| `com.tom-roush:pdfbox-android` | `2.0.27.0` | Apache-2.0 | Android | **Removed** | Eliminated Kotlin PDF fallback and authoring suite. |
| `com.google.mlkit:text-recognition*` | `16.0.1` | Google Play Services Terms | Android | **Removed** | OCR outside free reader scope. |
| `cz.adaptech.tesseract4android` | `4.9.0` | Apache-2.0 | Android | **Removed** | OCR + tessdata downloads removed. |
| `org.bouncycastle:bcprov/bcpkix-jdk15to18` | `1.72` | MIT-style | Android | **Removed** | Cryptographic PDF signing authoring removed. |
| `com.google.zxing:core` | `3.5.4` | Apache-2.0 | Android | **Removed** | QR/barcode PDF tools removed. |
| GNU LibreDWG (`libdwg_bridge.so`) | `0.13.3` | GPL-3.0-or-later | Native C | **Removed** | CAD/DWG bridge & CMake build deleted. |
