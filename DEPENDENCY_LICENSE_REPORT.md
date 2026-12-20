# Swadhyay (স্বাধ্যায়) — Dependency & License Compliance Report

## 1. Web Workspace Dependencies (Active in AI Studio)

| Dependency | Version | Purpose | License | Offline? | Copyleft Risk | Decision |
|---|---|---|---|---|---|---|
| `react` / `react-dom` | `19.3.1` | UI runtime | MIT | Yes | None | **KEEP** |
| `lucide-react` | `1.94.0` | Functional UI icons | ISC | Yes | None | **KEEP** |
| `tailwindcss` / `@tailwindcss/vite` | `4.3.5` | Styling & `@custom-variant dark` | MIT | Yes | None | **KEEP** |
| `pdf-lib` | `1.17.1` | PDF create, merge, split, rotate, crop, N-Up, watermark, metadata, sanitize, burn-in annotations | **MIT** | Yes | None | **ADOPTED** |
| `pdfjs-dist` | `6.5.438` | PDF canvas rendering, thumbnails, outline, text extraction, search | **Apache-2.0** | Yes (bundled worker) | None | **ADOPTED** |
| `jszip` | `3.10.2` | Safe ZIP creation, inspection, extraction, split-to-ZIP | **MIT** (dual MIT/GPL-3.0; elected MIT) | Yes | None (MIT) | **ADOPTED** |
| `mammoth` | `1.13.1` | DOCX → HTML / text extraction | **BSD-2-Clause** | Yes | None | **ADOPTED** |
| `tesseract.js` | `7.0.0` | Client-side WASM OCR (`eng`, `ben`, `san`, `hin`, `ara`) | **Apache-2.0** | Cached after 1st language fetch | None | **ADOPTED** |

## 2. Native Android & Rust Dependencies (Preserved)

| Dependency | Purpose | License | Compatibility | Decision |
|---|---|---|---|---|
| `androidx.room:*` `2.6.1` | Core/Ramayana/Master DBs | Apache-2.0 | Android API 24+ | **KEEP** |
| `android.graphics.pdf.PdfRenderer` / `PdfDocument` | Native offline rendering & export | Android SDK | API 24+ | **KEEP** (`ArtefactPdfEngine.kt`) |
| `com.squareup.okhttp3:okhttp:4.12.0` | Pack downloads, Gutendex, update check | Apache-2.0 | API 24+ | **KEEP** |
| `uniffi` `0.28.3` + `rusqlite` `0.32.1` | Bundled SQLite/FTS5, evidence & claim verification | MPL-2.0 / MIT | Android NDK + JVM JNA | **KEEP** |
| `net.java.dev.jna:jna:5.14.0` | UniFFI Kotlin FFI runtime | LGPL-2.1 / Apache-2.0 (dual; elected Apache-2.0) | Android API 24+ | **KEEP** |

## 3. Rejected / Excluded References & Reasons

| Candidate | License | Technical Reason Excluded |
|---|---|---|
| **PDFCraft Browser Toolkit** (`PDFCraftTool/pdfcraft`) | **AGPL-3.0** | Strong network copyleft incompatible with non-AGPL distribution. Zero source copied. |
| **PDFsam Basic** (`torakiki/pdfsam` v3+) | **AGPL-3.0** | JavaFX desktop UI + AGPL-3.0 copyleft. Zero source copied. |
| **Okular** (`KDE/okular`) | **GPLv2+** | Qt/C++ desktop + GPL copyleft. UX inspiration only. |
| **LibreOffice** (`LibreOffice/core`) | **MPL-2.0 / LGPLv3 / GPL** | Multi-hundred-MB native C++ suite; impractical to bundle directly in lightweight Android/browser apps. |
| **`xlsx` (SheetJS legacy npm)** | Apache-2.0 | Outdated npm release has known prototype-pollution CVEs; replaced with custom zero-CVE RFC-4180 CSV + safe formula parser/evaluator. |
| **`puppeteer` / `canvas` / `better-sqlite3`** | Various | Native C++ addons / headless browsers unsupported in Node.js slim / browser runtime. |

## 4. Attribution Notice

All third-party libraries installed via npm retain their original `LICENSE` files inside `node_modules/`.
