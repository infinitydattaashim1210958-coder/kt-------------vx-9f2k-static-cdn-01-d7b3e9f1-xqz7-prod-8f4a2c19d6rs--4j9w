# Dockyard Reader Engine — Architecture

Swadhyay's PDF subsystem has been refactored from a broad PDF editing toolkit into a **focused free PDF reader** (`Dockyard Reader Engine`), architected Rust-first with Kotlin serving as a thin Android UI, SAF, and lifecycle layer.

## Architectural Principles

1. **Zero Kotlin/Java PDF Fallback**: `DockyardReaderBridge.kt` calls `uniffi.dockyard_reader_core` directly. Missing `libdockyard_reader_core.so` or unlinked `libpdfium.so` surfaces explicitly as an honest unavailable state — PDFBox-Android and legacy Kotlin PDF engines are removed.
2. **Strict Reader Scope**: Focused on opening, viewing, zooming, rotating (view-only), searching, outline/bookmarks, Liquid Mode (text PDFs only, no OCR), highlights, sticky-note comments, AcroForm filling, non-cryptographic finger-drawn signature appearance placement, and safe copy/sidecar saving.
3. **Unrelated Swadhyay Features Preserved**: Scriptures (`core.db`, `ramayana_core.db` read-only), `swadhyay_core`, `AgentActivity`, `ReaderActivity`, `RamayanaActivity`, `MahabharataActivity`, `GitaActivity`, non-PDF `ArtefactDeskActivity`, non-PDF `ArtefactDocReaderActivity`, and Open Books discovery remain intact.
4. **Honest Native Backend Status**: `rust/dockyard_reader_core` defines the `PdfBackend` trait and `PdfiumBackend` stub returning `ReaderError::BackendUnavailable`. PDFium itself is a **native C++ library (BSD-3-Clause), NOT pure Rust**. No unverified `pdfium-render` crate version or prebuilt `libpdfium.so` binary is bundled yet.

## Layer Breakdown

### 1. Rust Domain Core (`rust/dockyard_reader_core`)
- `error.rs`, `models.rs` — UniFFI (`0.28.3`) error/record/enum surface.
- `security/` — file/page/pixel/rotation caps, `%PDF-` 1024-byte header check, URI scheme allowlist, unit rect and `#RRGGBB` sanitization.
- `storage/` — SHA-256 fingerprinting, `decide_save_strategy` (copy-default warning for signed PDFs, sidecar for read-only providers), atomic sibling temp + `sync_all` + rename writer.
- `render/` — bounded byte-budget LRU bitmap cache, fit/rotation math, max 512px thumbnail edge calculation.
- `text/` — UTF-8 normalization, image-only scan heuristic, multi-script search (Latin, Bengali, Devanagari), UTF-8 slicing, Liquid Mode reflow.
- `session/` — reading progress clamping, 1-based UI to 0-based index parsing, bookmark validation.
- `document/` — preflight open, bounds checks, outline/link sanitization, Highlight/Comment annotation validation, AcroForm validation, non-cryptographic signature disclaimer & placement validation.
- `backend/pdfium.rs` — explicit `PdfiumBackend` returning `BackendUnavailable` until pinned `pdfium-render` + audited `libpdfium.so` are supplied.
- `engine.rs`, `lib.rs` — mutex-serialized handle registry, cancellation tokens, cache invalidation, UniFFI exports.

### 2. Android Thin Layer (`app/src/main/java/com/kyronix/swadhyaa`)
- `data/nativebridge/DockyardReaderBridge.kt` — UniFFI wrapper; zero fallback.
- `data/artefact/ArtefactLibraryStore.kt` — non-destructive SQLite `DB_VERSION = 1 -> 2` migration adding SAF source metadata columns and `annotation_sidecars` table.
- `data/artefact/ArtefactEnvironment.kt` — regenerable thumbnail cache, staging cache dir, reader prefs.
- `presentation/library/LibraryActivity.kt` — SAF `ACTION_OPEN_DOCUMENT` picker with persistable grants (`Recent`, `Starred`, `On device`, `Cloud / Providers`, `Open Books`), explicit offline copy, remove-from-library vs delete-offline-copy.
- `presentation/artefact/ArtefactQuickPreviewActivity.kt` — validates `ACTION_VIEW` / `ACTION_SEND` PDF header and registers SAF URI without silent duplication.
- `presentation/artefact/ArtefactPdfReaderActivity.kt` — focused free-reader UI with contextual bottom dock (`Highlight`, `Comment`, `Fill & Sign`, `Pages`), password prompt, and signed-PDF/XFA banners.

### 3. Removed Components
- `ArtefactPdfToolsActivity`, `DockyardActivity`, `ArtefactPdfEngine`, `DockyardOfficeCadPdfAEngine`, `DockyardPdfTextEditorEngine`, `DockyardOcrEngine`, `DockyardCryptoAndQrEngine`, `DockyardVectorEngine`, `app/src/main/cpp/dwg_bridge.c`, `app/src/main/cpp/CMakeLists.txt`.
- Gradle deps removed: `pdfbox-android`, ML Kit (`text-recognition`, `text-recognition-devanagari`), BouncyCastle (`bcprov-jdk15to18`, `bcpkix-jdk15to18`), ZXing (`core`), `tesseract4android`.
- CI steps removed: `tessdata_best` / `sRGB.icc` downloads and GNU LibreDWG source fetch.
