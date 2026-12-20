# Swadhyay (স্বাধ্যায়) — Feature Implementation Matrix

> **Honesty Rule**: `VERIFIED` is used **only** when UI, real processing engine, output validation, error handling, and automated tests/checks all pass in this environment. Capabilities requiring Android SDK/NDK, `qpdf`, LibreOfficeKit, or cryptographic X.509 CAs are transparently labeled `PLATFORM_LIMITATION` or `BLOCKED`.

| ID | Category | Feature | Reference | Engine (Web / Android) | UI | Processing | Persistence | Tests | Status |
|---|---|---|---|---|---|---|---|---|---|
| F01 | Religious | Vedas (`4`) & Mantras (`20,380`) DB gate | Existing | Room / Rust (Android) + Gate View (Web) | Yes | Preserved | Release `v1` | DB Audit verified | `BLOCKED` (Android CI) / `IMPLEMENTED` (Web Gate) |
| F02 | Religious | Ramayana Kandas (`6`) & Shlokas (`17,802`) | Existing | Room / Rust (Android) + Gate View (Web) | Yes | Preserved | Release `v1` | DB Audit verified | `BLOCKED` (Android CI) / `IMPLEMENTED` (Web Gate) |
| F03 | Religious | Gita & Mahabharata packs + `GroundedRetriever` | Existing | Kotlin/Rust (Android) | Yes | Preserved | Packs | CI wired | `BLOCKED` (Android CI) |
| F04 | Religious | `শাস্ত্র-সহায়ক` deterministic claim verifier | Existing (`core.js`) | TS port (`scriptureVerifier.ts`) | Yes | Real | In-session | Unit tested | `VERIFIED` |
| F05 | PDF Reader | Open real PDFs (local file picker / drag-drop) | Okular / PdfCraft | `pdfjs-dist` v6 (local worker) | Yes | Real | IndexedDB | Build/manual | `IMPLEMENTED` |
| F06 | PDF Reader | Continuous, single-page, two-page, zoom, rotate, themes | Okular | `pdfjs-dist` Canvas | Yes | Real | Reading progress | Build | `IMPLEMENTED` |
| F07 | PDF Reader | Lazy page thumbnails & TOC outline | Okular / PdfCraft | `pdfjs-dist` | Yes | Real | State | Build | `IMPLEMENTED` |
| F08 | PDF Reader | Full-document text search + scanned-PDF warning | Okular | `pdfjs-dist` `getTextContent` | Yes | Real | N/A | Build | `IMPLEMENTED` |
| F09 | PDF Reader | Bookmarks & auto-saved reading progress | Okular | `storageEngine.ts` | Yes | Real | `localStorage` | Build | `IMPLEMENTED` |
| F10 | PDF Annotate | Highlight, pen, shapes (rect/circle/arrow/line), sticky notes, sig stamp | Okular / BentoPDF | Canvas vector + `pdf-lib` burn-in | Yes | Real (burn-in copy) | Vector store + saved PDF | Build | `IMPLEMENTED` |
| F11 | PDF Edit | True editing of original embedded PDF text objects | PdfCraft | Requires PDFium/MuPDF/PDFBox stream edit | Honest notice | N/A | N/A | N/A | `PLATFORM_LIMITATION` |
| F12 | PDF Tools | Page range parser (`1-5`, `2,4,6`, `5-`, `-3`) | PDFsam | `pdfEngine.parsePageRanges` | Yes | Real | N/A | Unit tested | `VERIFIED` |
| F13 | PDF Tools | Merge PDFs & Alternate Mix PDFs | PDFsam / Stirling | `pdf-lib` | Yes | Real | IndexedDB + download | Build + Unit | `VERIFIED` |
| F14 | PDF Tools | Split by range, split every N, split individual (ZIP) | PDFsam / BentoPDF | `pdf-lib` + `jszip` | Yes | Real | IndexedDB + download | Unit tested | `VERIFIED` |
| F15 | PDF Tools | Organize: reorder, rotate, delete, duplicate, reverse, blank | PDFsam / BentoPDF | `pdf-lib` | Yes | Real | IndexedDB + download | Unit tested | `VERIFIED` |
| F16 | PDF Tools | Crop pages & N-Up (2-up / 4-up) grid combine | Stirling / PDFCraft | `pdf-lib` | Yes | Real | IndexedDB + download | Build | `IMPLEMENTED` |
| F17 | PDF Convert | Images (JPG/PNG/WebP) → PDF (color/grayscale) | BentoPDF / Stirling | `pdf-lib` + Canvas | Yes | Real | IndexedDB + download | Build | `IMPLEMENTED` |
| F18 | PDF Convert | Text / Markdown → PDF | Artefact / Stirling | `pdf-lib` | Yes | Real | IndexedDB + download | Build | `IMPLEMENTED` |
| F19 | PDF Convert | PDF → PNG/JPEG Images (ZIP) & PDF → Text/MD | BentoPDF / Stirling | `pdfjs-dist` + `jszip` | Yes | Real | Download | Build | `IMPLEMENTED` |
| F20 | PDF Convert | DOCX → HTML / Text / PDF | Stirling / LibreOffice | `mammoth` (BSD-2) + `jszip` XML | Yes | Real (import) | IndexedDB | Build | `IMPLEMENTED` |
| F21 | PDF Optimize | Compression (image downsample/recompress + size guard) | Stirling / BentoPDF | `pdfjs-dist` + Canvas + `pdf-lib` | Yes | Real (never lies if larger) | Download | Build | `IMPLEMENTED` |
| F22 | PDF Format | Text watermark, page numbers, header/footer | BentoPDF / PDFCraft | `pdf-lib` | Yes | Real | IndexedDB + download | Build | `IMPLEMENTED` |
| F23 | PDF Metadata | View, edit (title/author/subject/keywords), strip | Stirling / BentoPDF | `pdf-lib` | Yes | Real | IndexedDB + download | Unit tested | `VERIFIED` |
| F24 | PDF Security | Sanitize JS/actions/metadata + suspicious token scan | Stirling / BentoPDF | `pdf-lib` + binary token scan | Yes | Real | Download | Unit tested | `VERIFIED` |
| F25 | PDF Security | RC4/AES PDF encryption & password removal | Stirling / BentoPDF | Needs `qpdf`/MuPDF WASM | Notice only | N/A | N/A | N/A | `PLATFORM_LIMITATION` |
| F26 | PDF Security | Cryptographic X.509 / PKCS#7 digital signature | Okular / Stirling | Needs PKCS#7/CMS crypto engine | Distinguished from visual stamp | Visual stamp only | N/A | N/A | `PLATFORM_LIMITATION` |
| F27 | PDF Security | True content-stream redaction (glyph removal) | Stirling / PdfCraft | Needs PDFium/MuPDF/qpdf | Honest notice | N/A | N/A | N/A | `PLATFORM_LIMITATION` |
| F28 | Scanner/OCR | Camera/upload scan enhancer (crop/rotate/B&W/contrast) | Artefact / Stirling | `getUserMedia` + Canvas | Yes | Real | Scan queue + PDF | Build | `IMPLEMENTED` |
| F29 | Scanner/OCR | OCR (EN, BN, SA, HI, AR) + text/PDF export | Stirling / BentoPDF | `tesseract.js` v7 WASM | Yes | Real (first fetch cached) | Text/Note/PDF | Build | `IMPLEMENTED` |
| F30 | Document | Rich text writer (formatting, tables, RTL, BN/SA, DOCX in, MD/HTML/PDF out) | LibreOffice Writer | ContentEditable + `mammoth` + `pdf-lib` | Yes | Real | `localStorage` + IndexedDB | Build | `IMPLEMENTED` |
| F31 | Spreadsheet | Workbook, sheets, formula bar, live Formula Engine, CSV I/O | LibreOffice Calc | Custom `officeEngine.ts` | Yes | Real | `localStorage` + CSV | Unit tested | `VERIFIED` |
| F32 | Presentation | Multi-slide deck, notes, themes, fullscreen slideshow, HTML/PDF export | LibreOffice Impress | React + `pdf-lib` | Yes | Real | `localStorage` + export | Build | `IMPLEMENTED` |
| F33 | File Manager | Browse, shelves, recent, favorites, search, sort, multi-select, batch ZIP | Artefact | IndexedDB + `jszip` | Yes | Real | IndexedDB | Build | `IMPLEMENTED` |
| F34 | Notes | Categories, tags, pin, search, checklists, link to docs, export | Artefact | React + `storageEngine` | Yes | Real | `localStorage` | Build | `IMPLEMENTED` |
| F35 | Image Tools | Crop, resize, rotate, flip, grayscale/B&W, convert JPG/PNG/WebP, → PDF | BentoPDF | HTML5 Canvas | Yes | Real | Download + Library | Build | `IMPLEMENTED` |
| F36 | Archive | ZIP create, browse, extract selected, integrity + ZIP-Slip/bomb guard | PDFCraft / Safety | `jszip` + `archiveEngine.ts` | Yes | Real | Download | Unit tested | `VERIFIED` |
| F37 | Workflows | Step-based visual builder, validation, templates A/B/C, cancel, history | Stirling / PDFCraft | `workflowEngine.ts` | Yes | Real | `localStorage` | Unit tested | `VERIFIED` |
| F38 | World Books | Project Gutenberg search & offline shelf save | Artefact | Gutendex JSON API | Yes | Real (online) | IndexedDB | Build | `IMPLEMENTED` |
| F39 | Settings | Light/Dark theme, glass preset, EN/বাংলা UI labels, storage manager | Swadhyay | Tailwind v4 `@custom-variant dark` | Yes | Real | `localStorage` | Build | `IMPLEMENTED` |
