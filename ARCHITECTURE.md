# Swadhyay (স্বাধ্যায়) — Unified Architecture Specification

## 1. Dual-Surface Architecture

Swadhyay maintains two coordinated layers inside one repository without sacrificing either:

```text
Swadhyay/
├── app/                              # Native Android Kotlin + Room + Artefact offline suite
│   ├── src/main/assets/agent/        # শাস্ত্র-সহায়ক Puter.js + core.js deterministic verifier
│   └── src/main/java/com/kyronix/swadhyaa/
│       ├── data/local/               # Protected CoreDatabase, RamayanaCoreDatabase, MasterDatabase
│       ├── data/agent/               # GroundedRetriever, AgentBridge
│       ├── data/artefact/            # ArtefactLibraryStore, ArtefactPdfEngine, ArtefactOpenBooksClient
│       └── presentation/             # Activities (Shell, Reader, Ramayana, Gita, Mahabharata, Artefact)
├── rust/swadhyay_core/               # UniFFI 0.28.3 bundled SQLite/FTS5, retrieval, verification
└── src/                              # Live Web Workspace (React 19 + Vite 8 + TypeScript 7 + Tailwind v4)
    ├── types/workspace.ts            # Shared typed domain models (Docs, Notes, Workflows, Sheets, Slides)
    ├── engines/
    │   ├── pdfEngine.ts              # pdf-lib (MIT) + pdfjs-dist (Apache-2.0) real offline processing
    │   ├── officeEngine.ts           # Formula parser/evaluator, RFC-4180 CSV, DOCX import, MD/HTML/PDF export
    │   ├── imageEngine.ts            # Canvas crop, resize, rotate, flip, B&W scan filter, format convert
    │   ├── archiveEngine.ts          # jszip (MIT) + ZIP-Slip & decompression bomb defenses
    │   ├── ocrEngine.ts              # tesseract.js (Apache-2.0) client-side WASM OCR
    │   ├── workflowEngine.ts         # Typed step runner with validation, cancellation & history
    │   ├── scriptureVerifier.ts      # Direct TS port of app/src/main/assets/agent/core.js verifier logic
    │   └── storageEngine.ts          # IndexedDB binary blob persistence + localStorage structured state
    ├── data/religiousCatalog.ts      # Verified Release v1 metadata + curated real study samples
    ├── components/                   # Focused modular workspace views (Sidebar, Reader, Tools, Office, etc.)
    └── tests/                        # Node.js built-in test runner unit tests for core pure engines
```

## 2. Shared PDF Processing Contract (`PdfProcessingEngine` Design)

Both surfaces follow typed request/result operations:
- **Inspect & Render**: `getPageCount`, `renderPage`, `extractText`, `getOutline`, `detectPdfSecuritySignals`
- **Organize**: `parsePageRanges`, `mergePdfs`, `mixAlternatePdfs`, `splitPdf`, `splitEveryN`, `splitIndividual`, `organizePdf` (reorder, duplicate, reverse, rotate, delete, insert blank), `cropPdfPages`, `nUpPdf`
- **Create & Convert**: `imagesToPdf`, `textToPdf`, `exportPdfToImagesZip`, `exportPdfToText`
- **Optimize & Format**: `compressPdf` (honest size-delta guard), `addWatermark`, `addPageNumbers`, `addHeaderFooter`
- **Metadata & Safety**: `readMetadata`, `updateMetadata`, `stripMetadata`, `sanitizePdf`
- **Annotations (Visual Burn-In)**: `burnAnnotationsToPdf` (persists highlights, ink, shapes, sticky-note callouts, and drawn signature PNGs into a real saved PDF copy)

## 3. Data Isolation & Persistence Strategy

- **Binary files** (uploaded PDFs, generated PDFs, images): stored in **IndexedDB** (`swadhyay_artefact_blobs`) on web, and `filesDir/artefact_library/docs/` on Android — never stuffed as base64 into `localStorage` or Room BLOB columns.
- **Structured metadata** (document index, reading progress, bookmarks, annotation vectors, notes, todos, workflows, execution history, spreadsheets, presentations, preferences): stored in `localStorage` on web (with graceful quota handling) and `artefact_library.db` / `DataStore` on Android.
- **Production religious databases** (`core.db`, `ramayana_core.db`): strictly **read-only** in Android/Rust; never modified, deleted, or overwritten by workspace features.

## 4. Offline-First & Privacy Boundaries

| Capability | Network Needed? | External Upload? |
|---|---|---|
| PDF Reader, Search, Thumbnails, Bookmarks | No (local bundled `pdf.worker.min.mjs`) | Never |
| PDF Merge/Split/Rotate/N-Up/Watermark/Metadata/Sanitize | No | Never |
| Annotations & Visual Signature Export | No | Never |
| Document Editor, Spreadsheet Formula Engine, Presentation | No | Never |
| Image Tools & Archive (ZIP) Tools | No | Never |
| Workflows (all local nodes) | No | Never |
| OCR (`tesseract.js`) | First download of `.traineddata` per language, then cached offline | Never (images stay local) |
| World Books (Project Gutenberg / Gutendex) | Yes (read-only public API) | Only search query string |
| Android `শাস্ত্র-সহায়ক` Puter.js AI | Yes (user's own Puter account) | Only retrieved passages after user consent |
