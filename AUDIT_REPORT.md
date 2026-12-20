# Swadhyay (স্বাধ্যায়) — Repository & Reference Audit Report (Phase 0)

> **Audit Scope & Honesty Notice**: This audit reflects direct inspection of the actual imported repository files and the AI Studio runtime environment (`Node.js 22.24.0`, `npm`, `Vite 8`, `React 19`, `TypeScript 7`). JDK 17/21, Gradle cache, Android SDK/NDK, and Rust/Cargo are **absent** in this container; therefore Android Gradle/Rust compilation cannot execute locally and is automated via `.github/workflows/android.yml` and `.github/workflows/release.yml`.

---

## 1. Repository Reality & Runtime Stack

This repository is a **dual-surface hybrid project**:

1. **Native Android (Kotlin + Room + Rust UniFFI)** — `app/`, `rust/`, `liquid-glass-kit/`, `.github/workflows/`
   - `compileSdk = 34`, `minSdk = 24`, `targetSdk = 34`, AGP `8.5.2`, Kotlin `2.0.0`, KSP `2.0.0-1.0.21`, Java 17 target.
   - Product flavors: `dev` (`.dev` suffix) and `prod` (release signing via `PROD_KEYSTORE_PATH`).
   - UI architecture: Imperative Android Views (`LinearLayout`, `ScrollView`, custom `Canvas` views, `LiquidGlass` backdrop/card helpers, `WebViewAssetLoader` for the AI agent). Not Jetpack Compose.
   - Local DBs: Room (`CoreDatabase`, `RamayanaCoreDatabase`, `MasterDatabase` v3) + dedicated `SQLiteOpenHelper` (`ArtefactLibraryStore`, `artefact_library.db`).
   - Rust core: `rust/swadhyay_core` with `uniffi 0.28.3` proc-macros and `rusqlite 0.32.1` (`bundled` SQLite + FTS5 `unicode61`).
   - **Pre-existing gap**: `app/src/main/assets/databases/` is NOT committed in git; CI downloads `core.db.gz` and `ramayana_core.db.gz` from Release `v1`. `agent-tests/` referenced in `README.md` does not exist.
2. **Interactive Web Workspace (React 19 + Vite 8 + TypeScript 7 + Tailwind v4)** — `src/`, `index.html`, `package.json`, `vite.config.ts`
   - Runs directly in AI Studio on port `3000` (`0.0.0.0`).
   - Previously contained a 4-tab `src/App.tsx` (Digital Library, World Books, Study Desk, Rust Archive) with **no real PDF processing libraries** (no `pdf-lib`, no `pdfjs-dist`, no `jszip`, no OCR, no office editors, no workflows).
   - **Upgrade path**: Expand the live web workspace with real, permissively licensed client-side engines (`pdf-lib`, `pdfjs-dist`, `jszip`, `mammoth`, `tesseract.js`) while leaving all Android Kotlin, Rust, and production database specifications completely intact.

---

## 2. Database Integrity Gate (Protected — Never Modified)

Verified previously in `DATABASE_AUDIT.md` against Release `v1`:

| Database | Table | Expected Count | Verified Release `v1` | Web Workspace Handling |
|---|---|---:|---:|---|
| `core.db` | `vedas` | 4 | 4 (exact match) | Preserved untouched; metadata & integrity gate surfaced in Religious Studies |
| `core.db` | `mantras` | 20,380 | 20,380 (exact match) | Preserved untouched |
| `ramayana_core.db` | `kandas` | 6 | 6 (exact match) | Preserved untouched |
| `ramayana_core.db` | `shlokas` | 17,802 | 17,802 (exact match) | Preserved untouched |

Supporting tables confirmed in `DATABASE_AUDIT.md`:
- `core.db`: `scholars` (115), `scholar_fields` (381), `bhashya_presence` (195,046), `search_index` FTS5 (20,380).
- `ramayana_core.db`: `sargas` (534), `shlokas_fts` FTS5 (17,802).
- `swadhyay_master` (Room v3): `installed_packages`, `veda_bhashya_contents`, `ramayana_kanda_bhashya_contents`, `mahabharata_*`, `library_book_*`, `library_book_selections`.
- `artefact_library.db` (`ArtefactLibraryStore.kt`): `shelves`, `documents`, `page_bookmarks`, `page_annotations`, `page_notes`, `signatures`, `desk_notes`, `todo_items`, `voice_memos`, `photo_notes`.

---

## 3. Existing Feature Inventory (Before Expansion)

| Feature | Existing Implementation | Files | Status | Required Action |
|---|---|---|---|---|
| Veda & Ramayana Databases | Room `.createFromAsset` + Rust `scripture/` | `CoreDatabase.kt`, `RamayanaCoreDatabase.kt`, `rust/swadhyay_core/src/scripture/` | Must remain unchanged | Preserve; surface gate in web UI |
| Gita & Mahabharata Packs | On-demand `.gz` download packs | `Gita*Repository.kt`, `Mahabharata*Repository.kt` | Must remain unchanged | Preserve |
| Digital Library & Footnotes | Room `MasterDatabase` + Rust `footnotes.rs` | `Library*Activity.kt`, `FootnoteMarkerInserter.kt` | Must remain unchanged | Preserve |
| Scripture AI Agent (`শাস্ত্র-সহায়ক`) | WebView + Puter.js + `GroundedRetriever` + `AgentBridge` + `core.js` | `assets/agent/{index.html,core.js,app.js}`, `GroundedRetriever.kt`, `AgentBridge.kt` | Working (design) / Blocked local WebView | Preserve; port pure `core.js` verifier logic into web Religious Lab |
| Mantra Audio Player | Foreground Service + MediaSession | `MantraPlayerService.kt`, `ListeningModeActivity.kt` | Must remain unchanged | Preserve in Kotlin |
| Android Artefact Suite | `PdfRenderer` + `PdfDocument` (merge/split/rotate/img2pdf/txt2pdf/sig/desk) | `data/artefact/Artefact*.kt`, `presentation/artefact/*.kt` | Working (Kotlin source; CI build pending) | Preserve Kotlin; expand full parity in live web workspace |
| Web PDF Reader & Rendering | Native `<iframe>` only, no search/thumbnails/zoom | `src/App.tsx` | Partially working | Replace with `pdfjs-dist` full canvas reader + text search + thumbnails + bookmarks |
| Web PDF Toolkit | Missing | None | Missing | Build real `pdf-lib` + `pdfjs-dist` toolkit |
| Web Document / Sheet / Slides | Missing | None | Missing | Build real Document Editor, Formula Spreadsheet, Slide Deck |
| Web OCR & Scanner | Missing | None | Missing | Build real camera/upload scan enhancer + `tesseract.js` OCR |
| Web Image & Archive Tools | Missing | None | Missing | Build Canvas image studio + `jszip` with ZIP-Slip guards |
| Web Workflow Automation | Missing | None | Missing | Build real typed step runner + templates + history |

---

## 4. Reference Projects Feature Extraction & Compatibility Audit

> Zero GPL/AGPL source code is copied into Swadhyay. Reference repositories were evaluated conceptually for capability categories, engine trade-offs, and license obligations.

| Reference | Architecture & Engine | License Class | Reusable Code? | Swadhyay Approach (Independent, Permissive) |
|---|---|---|---|---|
| **Stirling-PDF** | Java server + Spring Boot + PDFBox + LibreOffice + Tesseract + ClamAV | Open-core (parts MIT; enterprise terms vary) | No (server JVM stack incompatible with browser/Android client) | Independent client-side workflows, sanitize scanner, organize/watermark/metadata/convert via `pdf-lib` / `pdfjs-dist` (web) and Android PDF engine (Kotlin) |
| **BentoPDF** | TypeScript / Vite client-side, privacy-first, `pdf-lib` / WASM | Apache-2.0 | Pattern inspiration (zero-upload client processing) | 100% browser-local processing with `pdf-lib` (MIT) + `pdfjs-dist` (Apache-2.0) + `jszip` (MIT) + no server uploads |
| **PdfCraft (Rust)** | Native Rust desktop PDF renderer/editor | Check per-crate license (not embedded) | No desktop app embedding | Android already uses `rust/swadhyay_core` via UniFFI for SQLite/FTS5/evidence; future Rust PDF crates require ABI + license review |
| **PDFCraft (Browser)** | Next.js / TS / client-side WASM toolset (80+ tools) | **AGPL-3.0** | **NO** (copyleft incompatible with non-AGPL distribution) | Re-implement equivalent categories independently using MIT/Apache-2.0 engines; transparently mark unsupported capabilities |
| **PDFsam Basic** | JavaFX desktop + Sejda/PDFBox engine | **AGPL-3.0** (v3+) | **NO** (JavaFX & AGPL incompatible) | Independent Merge / Alternate Mix / Split by Range / Split Every N / Rotate / Extract via `pdf-lib` (web) and `ArtefactPdfEngine` (Android) |
| **Okular** | Qt/C++ desktop viewer + Poppler/backends | **GPLv2+** | **NO** (GPL copyleft & Qt/C++ desktop) | UX inspiration only: thumbnails, TOC outline, search-as-you-type, continuous/single/two-page layouts, night/sepia modes, annotations |
| **LibreOffice** | C++ desktop suite (Writer/Calc/Impress), LibreOfficeKit | **MPL-2.0 / LGPLv3 / GPL** | **NO** (hundreds of MB native binary; not embeddable in lightweight web/mobile) | Honest scoped productivity suite: rich HTML/MD/TXT/DOCX-import writer, real formula-engine spreadsheet with CSV, editable slide deck with PDF export. Explicitly NOT claiming full LibreOffice binary fidelity |

---

## 5. Key Honest Blockers & Platform Limitations

1. **Android Build/Emulator**: `javac`, Gradle, Android SDK/NDK, and `rustc`/`cargo` are unavailable in this container; Android changes remain validated via GitHub Actions CI.
2. **True PDF RC4/AES Encryption & Decryption**: `pdf-lib` 1.17.1 does not implement PDF encryption/decryption natively; requires a dedicated engine (`qpdf` WASM or server/Android native library). Marked `PLATFORM_LIMITATION` — never faked.
3. **Cryptographic PKCS#7 Digital Signatures**: Visual drawn/image signature stamps can be embedded into PDF pages, but they are **not** cryptographically verified X.509/PKCS#7 signatures. UI explicitly distinguishes the two.
4. **True Content-Stream Redaction**: Removing underlying PDF text operators/glyph streams reliably requires PDFium/MuPDF/PDFBox content-stream rewriting; drawing a black box is **not** redaction and is therefore NOT advertised as redaction.
5. **Full OOXML Round-Trip Fidelity (DOCX/XLSX/PPTX/ODT)**: `mammoth` imports `.docx` to HTML/text and `jszip` handles safe XML extraction/archive creation, while exporting uses HTML/MD/CSV/TXT/PDF. Complex Office macros, PivotTables, and exact pagination fidelity require LibreOfficeKit or dedicated commercial SDKs.
6. **OCR Language Traineddata**: `tesseract.js` runs completely client-side in WebAssembly, but downloads language traineddata (`.traineddata.gz`) on first use per language (cached in IndexedDB for offline reuse afterward).
7. **ClamAV Malware Scanning**: Unavailable in pure browser runtime without a backend; mitigated client-side via strict file-type/magic-byte inspection, PDF suspicious-action token scanning (`/JS`, `/JavaScript`, `/OpenAction`, `/Launch`, `/EmbeddedFile`), ZIP-Slip & decompression bomb protection, and zero script execution.
