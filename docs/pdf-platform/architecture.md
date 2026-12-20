# Swadhyay Unified PDF Platform — Dockyard Architecture

All PDF capabilities are unified inside the **Dockyard** view, accessed from the upper-left **Hamburger Toggle Menu → Dockyard** in `src/App.tsx`.

## Layers
1. **UI Layer (`src/components/DockyardView.tsx`)** — Single Swadhyay Editorial interface exposing all 12 Master Prompt categories, live search, favourites, recently used, interactive tool runner panels, Job Queue & History, and Upstream License Matrix.
2. **Canonical Capability Registry (`src/data/dockyardCatalog.ts`)** — Typed array (`src/types/pdfPlatform.ts`) defining stable IDs (`PDF-CONV-*`, `PDF-ORG-*`, `PDF-EDIT-*`, `PDF-ANNO-*`, `PDF-FORM-*`, `PDF-SEC-*`, `PDF-SIGN-*`, `PDF-OCR-*`, `PDF-OPT-*`, `PDF-META-*`, `PDF-VIEW-*`, `PDF-AUTO-*`), honest status tags, engine adapters, and upstream attribution.
3. **Engine Layer**:
   - `src/engines/pdfPlatformCore.ts` — Pure, Node-testable `pdf-lib` operations (booklet imposition, Bates numbering, resize/standardize, insert pages, odd/even split, image watermark, text overlay box, background tint, remove annotations, AcroForm create/inspect/fill/flatten, embedded attachments add/extract, security/signature/accessibility inspection, structural repair/validate, CSV↔PDF, PDF→JSON/HTML/CSV).
   - `src/engines/pdfPlatformBrowser.ts` — Browser Canvas & `pdfjs-dist` operations (full outline/structure inspection, split by bookmarks, true raster-wipe redaction with automatic zero-text verification, blank page detection & removal, color inversion, grayscale image export, batch ZIP processor with `AbortSignal`).
   - `src/engines/pdfEngine.ts` — Existing reader/merge/split/organize/crop/N-Up/watermark/numbers/metadata/sanitize/compress/compare engine.
   - `src/engines/workflowEngine.ts` — Multi-step pipeline runner.
   - `src/engines/ocrEngine.ts` — Tesseract.js WASM OCR (English, Bengali, Sanskrit, Hindi, Arabic).
   - `src/engines/archiveEngine.ts` — Hardened JSZip wrapper with ZIP-Slip & ratio checks.

## Privacy & Integrity Rules
- Default processing is 100% local in the browser — originals are never overwritten.
- No passwords, keys, or document text are written into `PdfJobRecord` logs.
- Optional server/binary capabilities (LibreOffice headless, qpdf AES-256, PKCS#12/PAdES signing, REST/MCP) are explicitly marked rather than simulated.
