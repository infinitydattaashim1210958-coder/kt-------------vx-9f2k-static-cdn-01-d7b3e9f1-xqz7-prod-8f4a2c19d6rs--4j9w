# Swadhyay (স্বাধ্যায়) — Release Verification & Known Limitations

## 1. Delivered Scope

- **Phase 0 (Audit & Governance)**: Complete repository audit, reference comparison (7 repos, licenses verified), database gate documentation, security report, and feature matrix (`AUDIT_REPORT.md`, `ARCHITECTURE.md`, `FEATURE_IMPLEMENTATION_MATRIX.md`, `DEPENDENCY_LICENSE_REPORT.md`, `SECURITY_REPORT.md`, `TEST_REPORT.md`).
- **Live Web Workspace (100% Client-Side, Permissive Licenses)**:
  - Unified **Swadhyay · Artefact** workspace with responsive sidebar navigation, Light/Dark theme (`@custom-variant dark`), glass presets, and English / বাংলা UI switcher.
  - **Religious Studies**: Preserved Release `v1` database gate status + interactive deterministic `শাস্ত্র-সহায়ক` claim verifier & Gita reference parser ported directly from `app/src/main/assets/agent/core.js`.
  - **PDF Reader**: Real `pdfjs-dist` v6 rendering (bundled local worker), single/continuous/two-page layouts, zoom, rotate, day/sepia/night themes, thumbnails, outline/TOC, text search with scanned-PDF detection, bookmarks, auto-saved reading progress, and persistent vector annotations + real burned-in PDF export via `pdf-lib`.
  - **PDF Toolkit**: Real `pdf-lib` + `pdfjs-dist` + `jszip` processing for Merge, Alternate Mix, Split (range / every N / individual ZIP), Organize (reorder/rotate/delete/duplicate/reverse/blank), Crop, N-Up (2-up/4-up), Images → PDF, Text/MD → PDF, DOCX → Text/PDF, PDF → Images ZIP, PDF → Text/MD, Compression (with honest size-delta guard), Watermark, Page Numbers, Header/Footer, Metadata Editor/Stripper, Sanitize & Suspicious Action Scanner, and PDF Info/Compare.
  - **Document Studio, Spreadsheet (real zero-`eval` Formula Engine + CSV I/O), Presentation Deck (fullscreen slideshow + HTML/PDF export), Camera/Upload Scanner & `tesseract.js` OCR, Canvas Image Tools, Safe Archive (ZIP with ZIP-Slip & bomb defenses), Notes & Checklists, File Manager (IndexedDB blobs + batch ZIP + World Books via Gutendex), and Real Step-Based Workflow Automation (Templates A/B/C + custom builder + cancellation + history).**
- **Preserved Native Android & Rust Tree**: All Kotlin files, Room entities/DAOs, `ArtefactPdfEngine.kt`, `GroundedRetriever.kt`, `AgentBridge.kt`, `assets/agent/*`, `rust/swadhyay_core/*`, and `.github/workflows/*` remain intact.

## 2. Explicit Limitations (Never Hidden or Faked)

1. True PDF encryption/decryption (RC4/AES) requires `qpdf`/MuPDF WASM or native libraries.
2. Visual drawn/image signature stamps are **not** cryptographically verified PKCS#7/X.509 digital signatures.
3. True content-stream redaction (removing underlying glyph operators) is not supported by `pdf-lib`.
4. Full original PDF text-object editing (reflowing native font streams) requires PDFium/MuPDF/PDFBox stream editing.
5. Full LibreOffice Calc/Writer/Impress native OOXML pagination/macro round-tripping is outside lightweight browser scope.
6. `tesseract.js` OCR requires a one-time internet fetch per language pack (subsequently cached offline in IndexedDB).
7. Native Android APK builds cannot run inside this Node.js-only container; run `.github/workflows/android.yml` on GitHub Actions to produce the verified APK and run `DatabaseVerificationTest.kt`.
