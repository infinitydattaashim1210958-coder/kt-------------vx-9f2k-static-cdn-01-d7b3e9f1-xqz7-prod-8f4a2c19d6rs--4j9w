# Swadhyay (স্বাধ্যায়) — Dependency & License Compliance Report

## 1. Web Workspace Dependencies (Active in AI Studio)

| Dependency | Version | Purpose | License | Offline? | Copyleft Risk | Decision |
|---|---|---|---|---|---|---|
| `react` / `react-dom` | `19.3.1` | UI runtime | MIT | Yes | None | **KEEP** |
| `lucide-react` | `1.94.0` | Functional UI icons | ISC | Yes | None | **KEEP** |
| `tailwindcss` / `@tailwindcss/vite` | `4.3.5` | Styling | MIT | Yes | None | **KEEP** |
| `pdf-lib` | `1.17.1` | Retained for unrelated office/image/archive views & baseline test | **MIT** | Yes | None | **KEEP** |
| `pdfjs-dist` | `6.5.438` | Retained in package (unused PDF platform views removed) | **Apache-2.0** | Yes | None | **KEEP** |
| `jszip` | `3.10.2` | Safe ZIP archive engine | **MIT** (dual MIT/GPL-3.0; elected MIT) | Yes | None | **KEEP** |
| `mammoth` | `1.13.1` | DOCX → HTML / text extraction (non-PDF module) | **BSD-2-Clause** | Yes | None | **KEEP** |
| `tesseract.js` | `7.0.0` | Retained in package (unused `ScannerOcrView`/`ocrEngine` removed) | **Apache-2.0** | Cached | None | **REVIEW / PRUNE LATER** |

## 2. Native Android & Rust Dependencies

| Dependency | Purpose | License | Status | Decision |
|---|---|---|---|---|
| `androidx.room:*` `2.6.1` | Core/Ramayana/Master DBs (read-only scripture stores) | Apache-2.0 | Active | **KEEP** |
| `com.squareup.okhttp3:okhttp:4.12.0` | Pack downloads, Gutendex, update check | Apache-2.0 | Active | **KEEP** |
| `uniffi` `0.28.3` + `rusqlite` `0.32.1` | `swadhyay_core` scripture/FTS5 engine | MPL-2.0 / MIT | Active | **KEEP** |
| `dockyard_reader_core` (`uniffi 0.28.3`, `serde`, `sha2`, `hex`, `thiserror`) | Rust-first PDF reader domain core (zero Kotlin/PDFBox fallback) | Apache-2.0 / MIT / MPL-2.0 | Source added; compile **BLOCKED** | **ACTIVE** |
| `pdfium-render` + `libpdfium.so` | Native C++ PDF rasterizer/text/form backend (NOT pure Rust) | MIT/Apache-2.0 + **BSD-3-Clause** | **Pending pin & ABI binaries** | **NEXT TASK** |
| `net.java.dev.jna:jna:5.14.0` | UniFFI Kotlin FFI runtime | Apache-2.0 (dual LGPL-2.1/Apache-2.0) | Active | **KEEP** |

## 3. Removed Android PDF Authoring / OCR / CAD Dependencies

| Dependency | License | Reason Removed |
|---|---|---|
| `com.tom-roush:pdfbox-android:2.0.27.0` | Apache-2.0 | Removed legacy Kotlin PDF fallback and authoring/manipulation suite. |
| `com.google.mlkit:text-recognition*` `16.0.1` | Proprietary Play Services | OCR excluded from focused free reader. |
| `cz.adaptech.tesseract4android:tesseract4android:4.9.0` | Apache-2.0 | OCR and `tessdata_best` CI downloads removed. |
| `org.bouncycastle:bcprov-jdk15to18` / `bcpkix-jdk15to18` `1.72` | MIT-style | Cryptographic signing authoring removed. |
| `com.google.zxing:core:3.5.4` | Apache-2.0 | QR/barcode PDF tools removed. |
| GNU LibreDWG `0.13.3` (`libdwg_bridge.so`, CMake) | **GPL-3.0-or-later** | CAD/DWG bridge, source fetch, and CMake config deleted (also eliminates GPL-3.0 link risk). |

## 4. Attribution Notice

All third-party libraries retained via npm or Cargo preserve their upstream `LICENSE` files.
