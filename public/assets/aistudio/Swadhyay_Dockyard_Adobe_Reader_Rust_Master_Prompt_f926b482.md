# SWADHYAY — DOCKYARD NATIVE PDF READER
## Master Implementation Prompt for Google AI Studio (Free Tier)

> **Purpose:** Transform the existing Swadhyay Android app from a broad PDF-toolkit into a focused, high-quality PDF reader with the free reading, annotation, form-filling, signing, file-management and sharing experience users expect from Adobe Acrobat Reader. Remove the PDF editing/tool suite. Make Dockyard's PDF application engine Rust-first and keep Kotlin as a thin Android/UI/platform layer.
>
> **Repository:** https://github.com/infinitydattaashim1210958-coder/kt-------------vx-9f2k-static-cdn-01-d7b3e9f1-xqz7-prod-8f4a2c19d6rs--4j9w
>
> **Primary application:** Native Android app (`app/`, Kotlin, Gradle, UniFFI, Rust NDK builds).
>
> **Engine name:** `Dockyard Reader Engine` (internal implementation name). Do not call it Adobe Acrobat, do not use Adobe logos, proprietary assets, fonts, icons, source code, or claim affiliation with Adobe.

---

# 0. YOUR ROLE AND EXECUTION CONTRACT

You are the senior Android, Rust, PDF-engine, storage, performance, security and QA engineer responsible for modifying the **existing repository**, not creating a replacement demo project.

Your task is implementation, not merely advice. Inspect the real repository, understand its current code and dependencies, then modify the project in small, testable phases. Deliver working source code, tests, CI changes and a final evidence-based report.

## Non-negotiable execution rules

1. **Work against the supplied repository and its current `main` branch/worktree.** Recheck the latest files before editing. Do not treat this prompt's path inventory as an exhaustive or permanently current tree.
2. **Do not invent source files, classes, APIs, dependency versions, test results or completed work.** Inspect the exact implementation before changing it.
3. **Do not stop after producing an audit or architecture proposal.** After the initial audit, implement the migration. If a required tool, repository permission or build environment is genuinely unavailable, state that exact blocker and still complete the safe work that is possible.
4. **Do not claim “100% working”, “Adobe parity” or “build passed” without corresponding executed tests and evidence.** A feature is complete only when its actual UI, Rust implementation, persistence, error handling and tests work together.
5. **Never create decorative or simulated controls.** Every visible reader action must work. Remove controls whose implementation is intentionally out of scope.
6. **No Kotlin/Java PDF-processing fallback.** PDF parsing, rendering orchestration, text extraction/search, outline handling, annotations, form processing, save operations, document state and PDF-specific caching must be owned by the Rust Dockyard engine. Kotlin may call Android framework APIs and render/display the pixel buffers returned by Rust.
7. **Do not rewrite the whole application.** Preserve unrelated Swadhyay features, architecture, visual system, databases, signing configuration, package identity, application ID, build variants, existing release workflows and existing user data.
8. **Make small, reversible changes.** Before deleting any file or dependency, search all source sets, manifests, navigation, tests, Gradle files, CI scripts and web entry points for references. Delete only after every required replacement is working.
9. **Protect the existing religious databases.** `core.db` and `ramayana_core.db` remain intact and read-only. Do not modify, rename, re-seed, delete or overwrite their production data. Do not break `swadhyay_core` scripture/search/RAG/verification behavior.
10. **Keep a machine-readable progress record** at `docs/migrations/DOCKYARD_READER_MIGRATION_STATE.md` (create it if necessary). Record completed phases, changed paths, commands actually run, test results, known limitations and the exact next task. Update it at the end of every phase so work can resume after a context limit.
11. **Do not put secrets in source, logs, reports or tests.** Do not alter production keystore/signing secrets or workflow secrets.
12. **The Android app is the primary release target.** If the repository's separate React/Vite web workspace is still shipped, remove its PDF-tool suite and prevent it from becoming a competing PDF engine. Preserve unrelated web workspace functionality. Do not expand the task into a new web product or make Android delivery depend on optional web/WASM work.
13. **Use the free Google AI Studio environment efficiently.** Prefer direct repository/workspace edits and small focused file changes. Avoid dumping entire huge files into chat. If the free environment cannot access or write the GitHub repository, say so plainly; do not pretend that a prompt alone grants repository access. Produce exact patches or complete replacement files only for the files actually available.
14. **No background-work promises.** Complete the work that is possible in the current session and provide a clear hand-off state for any part that genuinely cannot be completed.

## Completion definition

The migration is complete only when:

- PDF-tooling entry points are removed from the app and no paid/editor/organizer/conversion tool remains exposed.
- All supported free-reader features listed below work end-to-end.
- The Dockyard PDF application engine is implemented in Rust and is the sole source of PDF-processing behavior.
- Kotlin only handles Android lifecycle, permissions, SAF/content URIs, UI, gestures, system share/print intents and presentation of Rust results.
- Existing documents, bookmarks, stars, reading positions and user data survive migration.
- Rust tests, Android tests, release builds and CI checks pass for the actual supported ABIs, or every unverified part is explicitly marked BLOCKED.
- Documentation, capability registry and dependency/licence inventory describe the final implementation truthfully.

---

# 1. REPOSITORY BASELINE — INSPECT BEFORE EDITING

The linked public repository's `main` branch has a hybrid structure. The following paths were present in the inspected repository snapshot; verify their current contents and references before using them.

## Android application

- `app/build.gradle.kts`
- `app/src/main/AndroidManifest.xml`
- `app/src/main/java/com/kyronix/swadhyaa/`
- `app/src/main/java/com/kyronix/swadhyaa/data/artefact/ArtefactLibraryStore.kt`
- `app/src/main/java/com/kyronix/swadhyaa/data/artefact/ArtefactPdfEngine.kt`
- `app/src/main/java/com/kyronix/swadhyaa/data/artefact/DockyardOcrEngine.kt`
- `app/src/main/java/com/kyronix/swadhyaa/data/artefact/DockyardOfficeCadPdfAEngine.kt`
- `app/src/main/java/com/kyronix/swadhyaa/data/artefact/DockyardPdfTextEditorEngine.kt`
- `app/src/main/java/com/kyronix/swadhyaa/data/nativebridge/NativeEngineProvider.kt`
- `app/src/main/java/com/kyronix/swadhyaa/presentation/artefact/ArtefactPdfReaderActivity.kt`
- `app/src/main/java/com/kyronix/swadhyaa/presentation/artefact/ArtefactPdfToolsActivity.kt`
- `app/src/main/java/com/kyronix/swadhyaa/presentation/artefact/DockyardActivity.kt` (verify current path and usage)
- `app/src/main/java/com/kyronix/swadhyaa/presentation/reader/ReaderActivity.kt`
- `app/src/main/assets/agent/` (unrelated scripture assistant; preserve)

The existing `ArtefactPdfReaderActivity.kt` has a reader-like screen, but its current UI exposes actions such as **Edit PDF, Crop, Export, Add to Space, Create Study Guide, Read Aloud and More Tools**. Do not merely hide those buttons while leaving their engines, routes and dependencies active. Replace the screen with the narrower free-reader experience defined in this prompt.

`ArtefactLibraryStore.kt` already uses a dedicated `artefact_library.db` and app-private storage under `filesDir/artefact_library/`. Its current schema includes document metadata, reading position, favorites, page bookmarks, page annotations, page notes and signature records. Reuse and migrate this store safely instead of creating a second unrelated document library.

## Existing Rust layer

- `rust/Cargo.toml`
- `rust/swadhyay_core/Cargo.toml`
- `rust/swadhyay_core/src/lib.rs`
- `rust/swadhyay_core/src/database/`
- `rust/swadhyay_core/src/scripture/`
- `rust/swadhyay_core/src/search/`
- `rust/swadhyay_core/src/evidence/`
- `rust/swadhyay_core/src/domain/`
- `rust/build_android.sh`
- `rust/rust-toolchain.toml`
- `rust/.cargo/config.toml`

The existing `swadhyay_core` is already a Rust/UniFFI library used for SQLite, FTS5, scripture retrieval, validation and related deterministic logic. It is **not yet a PDF reader engine**. Preserve its public UniFFI API and behavior. Add the Dockyard PDF engine as a well-separated module or separate crate after considering binary size, dependency isolation, UniFFI generation and CI build cost. Do not mix PDF document state with the read-only scripture databases.

## Existing web workspace and PDF platform

The repository also contains a React/Vite workspace and a large PDF toolkit, including paths such as:

- `src/components/PdfReaderView.tsx`
- `src/components/PdfToolsView.tsx`
- `src/components/ReaderOverlay.tsx`
- `src/engines/pdfEngine.ts`
- `src/engines/pdfPlatformCore.ts`
- `src/engines/pdfPlatformBrowser.ts`
- `src/types/pdfPlatform.ts`
- `docs/pdf-platform/capability-registry.json`
- `docs/pdf-platform/architecture.md`
- `docs/pdf-platform/licensing/source-license-matrix.md`

Audit whether the web workspace ships in the Android product or is independently deployed. Remove/decommission its PDF-tool UI and PDF-processing modules if they are part of this product scope. If the web workspace remains an active shipped reader, it must not retain a second PDF editing/tool platform. Do not break unrelated office, scripture, image, archive or other non-PDF modules.

## Existing dependencies to audit

`app/build.gradle.kts` previously included PDFBox-Android, ML Kit text recognition, Tesseract4Android, BouncyCastle, ZXing and a native LibreDWG bridge alongside other Android dependencies. Do not remove a dependency solely because its name looks PDF-related. Search every usage first. Remove PDF-only dependencies after all replacement code is verified; keep a dependency if another live non-PDF feature uses it. Update `DEPENDENCY_LICENSE_REPORT.md` and the relevant licence inventory after the final dependency set is known.

---

# 2. PRODUCT SCOPE — FREE READER, NOT A PDF STUDIO

Build a focused reader, not a general PDF editor. The intended experience is comparable to the **free Adobe Acrobat Reader mobile tier**, based on current official Adobe descriptions. Do not implement Acrobat Premium, Acrobat Pro, Reader Plus, AI Assistant or Acrobat Studio functionality.

## 2.1 Features that MUST be included

### A. Open and read PDFs

- Open PDF files from Android device storage through the Android system document picker.
- Open PDFs received from email attachments and other apps through Android `content://` URIs and `ACTION_VIEW`/`ACTION_SEND` integration.
- Open PDFs supplied by installed document providers, including Google Drive, Microsoft OneDrive and Dropbox when those providers are installed and expose documents through Android's document picker.
- Open local app-managed/offline PDFs without an internet connection.
- Support normal PDF documents with text, embedded fonts, images, vector graphics, multiple pages, links, outlines, annotations and supported interactive forms.
- Correct page size, rotation, clipping, text shaping, glyph positioning and page rendering.
- Correct password prompt for encrypted/password-protected files if supported by the chosen renderer. Do not silently treat a password-protected or unsupported PDF as an empty document.
- Clear recoverable error messages for damaged, encrypted, unsupported or unavailable files.

### B. Reader navigation and viewing

- Continuous vertical scrolling (default) and single-page navigation.
- Horizontal page mode only if it is implemented cleanly and tested; do not let it compromise the default vertical reading experience.
- Pinch-to-zoom, double-tap zoom, pan while zoomed and smooth return to fit-width.
- Fit Width, Fit Page and actual/normal zoom controls.
- Current page / total page count, quick page jump and a draggable page progress control.
- Lazy page thumbnails and a thumbnail grid/list with tap-to-jump.
- Document outline/table of contents, PDF internal links and named destinations when present.
- Text selection, copy selected text and in-document text search with next/previous result navigation and visible result highlighting.
- Reading progress: save the last page and, where practical, the scroll position/zoom so a document reopens where the user stopped.
- Per-document bookmarks with user-defined labels; add, rename, navigate and remove bookmarks.
- Recent documents and starred/favorite documents.
- Page rotation for viewing only (session/view preference); do not add PDF page-rotation editing or page reorganization.
- Reader preferences such as scroll mode, page spacing, fit mode, brightness/theme and keep-screen-awake. Keep the original PDF appearance available. Night/reading theme must not silently alter and save the original PDF.

### C. Liquid Mode / reflow reading

- Provide a clearly labelled **Liquid Mode** or **Reflow** option for text-centric PDFs.
- Extract text and structure through the Rust engine and reflow it into a mobile-friendly column with readable typography and adjustable text size/spacing.
- Preserve sensible paragraph and heading order where the source PDF exposes it.
- Make it clear that reflow may not preserve the exact page layout, tables, columns, mathematical notation or complex visual positioning.
- Keep a one-tap return to Original PDF view.
- If the document is scanned/image-only, do not pretend OCR has occurred. Show a clear message that Liquid Mode/searchable text is unavailable for that file.
- Do not add OCR as a workaround; OCR is outside this free-reader scope.

### D. Free annotation and comments

Implement only a restrained reader annotation set:

- Text highlight.
- Sticky-note/comment annotations attached to a page location or selected text.
- A comments/annotations list for the current document; tapping an entry navigates to its location.
- Edit and delete the user's own comments/highlights.
- Annotation color selection with accessible defaults, not an oversized editing palette.
- Show existing supported PDF annotations already embedded in the document.
- Annotation changes must persist after closing and reopening the document.
- Save annotations into the PDF itself when the chosen URI grants write access and the format/backend can safely do so. Otherwise keep a durable private annotation sidecar and clearly offer **Save a copy** through Android's document-creation dialog. Never show a false “Saved to original PDF” success message if the source was not changed.
- Never overwrite the original without an explicit user-visible save/overwrite confirmation.

Do not add the broader PDF editor canvas, arbitrary shape tools, redaction, page objects, stamps, watermarks, drawing studio or batch annotation tools.

### E. Free Fill & Sign

- Detect and render supported AcroForm fields.
- Support ordinary text fields, checkboxes, radio buttons, combo/drop-down fields and multiline fields where the PDF backend exposes them.
- Provide a clear field focus state, keyboard behavior, validation feedback and form completion navigation.
- Save field values into a PDF copy or original only with appropriate write access and explicit confirmation.
- Provide a simple finger-drawn signature capture pad and place the captured signature as a visible electronic signature appearance in the chosen document location.
- Allow reuse of a user's saved signature after an explicit save action; store it in app-private storage and allow deletion.
- Clearly distinguish a finger-drawn electronic signature from a certificate-backed cryptographic digital signature. Do not claim that a hand-drawn signature proves identity or provides PAdES/certificate validation.
- For PDFs with unsupported XFA, unsupported scripts or complex form behavior, report the limitation honestly and preserve the source document.
- Respect existing cryptographic signatures. Do not silently rewrite a signed PDF in a way that invalidates its signature. If modifying it may invalidate an existing signature, warn and default to saving a separate copy.

### F. Manage files like a reader

- A single Library/Home experience with **Recent**, **Starred**, **On this device**, and **Cloud/Other providers** sources where available.
- Search the indexed library by filename and available metadata.
- Star/unstar documents.
- Display filename, file type, file size when available, last-opened date and reading progress.
- Remove an item from the library without deleting the source file.
- Provide an explicit separate action if the user asks to delete an app-managed offline copy; confirm before deleting.
- Maintain access to provider-backed documents using persisted Android URI grants. If a provider revokes or invalidates access, show a reconnect/reselect action instead of a broken blank entry.
- Preserve offline/local documents and recent items without requiring account login.

### G. Share and system integration

- Share a PDF using Android's native share sheet and a valid `content://` URI with temporary read permission.
- Share the original file when the user selects Original; share the saved annotated/filled copy when the user selects Annotated copy.
- Accept inbound PDF intents safely and validate MIME type/content rather than trusting filename extension alone.
- Use Android Print Framework only if the existing implementation can provide a dependable system print action without adding PDF conversion/creation features. Print is optional, not a blocker.

## 2.2 Features that MUST be removed or must NOT be implemented

Remove these from the app's navigation, UI, menus, actions, registry, engines and dependencies when no other live feature requires them:

- Edit PDF text or images; in-place paragraph editing; object editing.
- Create PDF from images, scans, text, Markdown, web pages, office documents or other formats.
- Convert PDF to Word, Excel, PowerPoint, HTML, CSV, JSON, image or other formats.
- Convert other files to PDF.
- Merge/combine PDFs.
- Split PDFs by range, size, bookmarks or page count.
- Reorder, insert, extract, duplicate, delete, crop, resize, standardize or organize pages.
- N-up, booklet, imposition, odd/even split or alternate-PDF mix.
- Compression, optimization or file-size reduction.
- Watermarks, Bates numbering, page numbers, headers, footers and background tint.
- PDF metadata editor, metadata stripping, sanitization or repair tool hub.
- OCR / searchable scan conversion / OCR language-pack download.
- Redaction or permanent content removal.
- Password-protect, encrypt or decrypt PDF tools.
- Certificate-based signing workflow, signature-field authoring or PAdES signing creation.
- PDF batch processing, job queue, automation workflows and tool history.
- PDF-to-image export, image-to-PDF scan workflows and scan studio.
- CAD-to-PDF / PDF-A conversion / office-CAD conversion tools.
- PDF QR/barcode generation or extraction tools when they are exposed only as part of the PDF toolkit.
- PDF comparison, structural repair, accessibility remediation and advanced preflight tools.
- PDF AI Assistant, document chat, AI summaries, PDF Spaces, podcast summaries or paid collaboration features.
- Premium-only read-aloud voices or any paid feature represented as free.

**Important distinction:** Viewing an existing PDF signature, filling an existing form, adding a user comment/highlight and adding a finger-drawn signature appearance are reader actions and remain in scope. Creating/editing arbitrary PDF content or pages is not.

Do not remove unrelated Swadhyay features such as scripture reading, scripture search/RAG, the Puter.js assistant, the existing Ramayana/Gita/Mahabharata experiences, non-PDF reading, unrelated notes or unrelated app update/build functions unless a concrete dependency proves they are inseparable. Preserve all unrelated web workspace modules too.

---

# 3. RUST-FIRST DOCKYARD ENGINE ARCHITECTURE

## 3.1 Ownership boundaries

### Rust owns all PDF-domain behavior

Create a clear Rust crate/module named `dockyard_reader_core` (preferred as a separate crate in the existing `rust` workspace unless inspection proves that extending `swadhyay_core` is safer and materially smaller).

Rust must own:

- PDF document open/close lifecycle and document handles.
- PDF parsing and page/document structure access through the selected native backend.
- Page count, page geometry, rotation, outline, destinations, links and metadata reading required by the reader.
- Page rendering requests, render scheduling inputs, tile/thumbnail generation and cache identity.
- Text extraction, text geometry, text selection mapping and search indexing/search result coordinates.
- Liquid Mode text extraction/reflow model and its limitations.
- Existing PDF annotation enumeration and supported annotation creation/update/delete.
- AcroForm field discovery, current values, user-entered values and saving.
- User signature appearance placement and saving.
- Reading-session domain state, page/bookmark models and validation.
- PDF save strategy, incremental-save decision, integrity checks and structured errors.
- PDF-specific cache management and memory/resource lifecycle.
- No network upload of PDFs or extracted document text.

### Kotlin owns Android platform integration and UI only

Kotlin may own:

- Activities/ViewModels, navigation, Android window/lifecycle and accessibility integration.
- Android Storage Access Framework intents, `ContentResolver`, `ParcelFileDescriptor`, persisted URI grants and provider availability checks.
- Android keyboard/focus, touch gestures, accessibility labels, haptics and system UI.
- Receiving/rendering Rust output buffers as Android `Bitmap`/Canvas content.
- Passing user gesture coordinates and form input to Rust.
- Android native share sheet, create-document/save-copy prompt, inbound intents and optional print action.
- App database/DataStore plumbing for non-PDF UI preferences and the Android-side transport to Rust.

Kotlin must **not** parse PDF objects, extract text, perform search over PDF content, write PDF annotations/forms, compress, merge or otherwise process PDF bytes. Do not keep a Kotlin PDFBox fallback for a failed Rust load. A missing native library is an installation/build error to surface and fix, not a reason to silently run a second PDF engine.

## 3.2 Rendering backend selection — be technically honest

The preferred production baseline is:

- Rust application/core logic in `dockyard_reader_core`.
- A pinned and audited Rust binding such as `pdfium-render` for access to PDFium.
- A compatible, packaged PDFium native library built or obtained for the supported Android ABIs, with checksums, source revision and licence notices recorded.
- A documented backend boundary so the PDFium implementation can be replaced later without changing the UI or domain contract.

**Critical transparency:** `pdfium-render` is a Rust wrapper around PDFium, and PDFium itself is a native C++ PDF library. Do not describe PDFium as a renderer written in Rust. The Dockyard engine's domain/application logic must be Rust; PDFium may be the embedded low-level rendering/compatibility backend. Android apps must not rely on a system `libpdfium.so` being available; package a compatible library with the app and verify it at runtime.

Before pinning dependency versions, inspect current upstream release notes, supported Rust version, Android ABI support, licence, security advisories, build instructions and actual APIs. Do not copy dependency versions from this prompt without verification.

Evaluate a pure-Rust renderer such as `kasane-pdf` as a research candidate only. The candidate's current feature matrix must be inspected and tested against real fixtures. Its documented unsupported cases have included encrypted documents and several complex font, transparency and annotation cases. Do not make an immature or incomplete renderer the sole production backend merely to claim “100% pure Rust”. If pure-Rust-only rendering is a strict future requirement, produce a compatibility benchmark and a migration proposal separately; do not compromise current reader reliability.

Do not introduce MuPDF, Poppler, Ghostscript, PDFBox-Android, pdf-lib, pdf.js or another full PDF engine as a hidden fallback. Any exceptional alternative must be separately justified, licence-audited and approved in the architecture report; the default design is one production renderer backend.

## 3.3 Suggested module boundaries

Use an idiomatic, testable structure. Adapt names to repository conventions after inspection.

```text
rust/
  Cargo.toml
  dockyard_reader_core/
    Cargo.toml
    src/
      lib.rs                 # UniFFI scaffolding and stable public API
      error.rs               # Typed, user-safe error model
      models.rs              # UniFFI records/enums
      engine.rs              # Reader engine lifecycle and document handles
      backend/
        mod.rs
        pdfium.rs            # Isolated PDFium binding adapter
      document/
        mod.rs
        open.rs              # Open, password, validation, close
        page.rs              # Page geometry/count/rotation
        outline.rs           # Outline, named destinations and links
        annotations.rs       # Comment/highlight read/write
        forms.rs             # AcroForm inspection/fill
        signature.rs         # Finger signature appearance and existing signature inspection
      render/
        mod.rs
        page.rs              # Page and tile rendering
        thumbnail.rs         # Lazy thumbnail rendering
        cache.rs             # Bounded LRU cache and eviction
      text/
        mod.rs
        extract.rs
        search.rs
        selection.rs
        liquid_mode.rs
      session/
        mod.rs
        progress.rs
        bookmarks.rs
      storage/
        mod.rs
        save.rs              # Safe save/copy/incremental-save coordination
        fingerprint.rs
      security/
        mod.rs
        limits.rs
        sanitization.rs      # Defensive input validation only; no user-facing sanitize tool
    tests/
      fixtures/
      document_tests.rs
      render_tests.rs
      search_tests.rs
      annotation_tests.rs
      forms_tests.rs
      session_tests.rs
      safety_tests.rs
```

Use a separate crate if it prevents PDFium and image-related dependencies from increasing the size or risk of the scripture core. Keep both crates in the existing workspace and share the current UniFFI conventions/build tooling without duplicating or breaking `swadhyay_core`.

## 3.4 UniFFI contract

Design a small stable API. Exact Rust types must be validated against the installed UniFFI version and generated Kotlin bindings; do not guess code generation syntax.

Expected operations include:

- `engine_version()` / `backend_info()` / `capabilities()`.
- `open_document_from_fd(...)` or a safe seekable-source abstraction; `open_document_from_path(...)` may be used only for app-private/cache files.
- `close_document(handle)` and deterministic resource release.
- `get_document_info(handle)` and `get_page_info(handle, page_index)`.
- `render_page(handle, page_index, target_width, target_height, scale, rotation)`.
- `render_page_tile(...)` and `render_thumbnail(...)`.
- `get_outline(handle)`, `get_links(handle, page_index)`.
- `extract_page_text(handle, page_index)` and `search_document(handle, query, options)`.
- `get_existing_annotations(handle, page_index)`.
- `add_highlight(...)`, `add_comment(...)`, `update_annotation(...)`, `delete_annotation(...)`.
- `get_form_fields(handle)`, `set_form_field_value(...)`, `save_form_values(...)`.
- `place_signature_appearance(...)` and `save_document_copy(...)`.
- `get_reading_metadata(...)` only if it belongs in the PDF engine API; otherwise leave structured persistence in the existing application store.
- Structured error results with stable error codes and safe messages.

Use opaque document handles or an equivalent safe lifecycle abstraction rather than copying the whole PDF into Kotlin memory on every operation. Define threading rules explicitly. PDFium objects must not be concurrently accessed in an unsafe way. Use a serialized per-document command queue or safe mutex policy; parallelize independent page rendering only if the backend and document lifetime are proven thread-safe.

For large pages, avoid returning several full-resolution bitmaps simultaneously. Render visible pages and nearby prefetch pages only. Bound memory by a measurable LRU policy; cancel stale render requests during rapid scrolling.

---

# 4. ANDROID FILE STORAGE — ADOBE-LIKE, LOCAL-FIRST, NO SURPRISE COPIES

Build a reader library that behaves like a professional PDF reader while respecting Android storage security.

## 4.1 Use the Storage Access Framework

Use Android's document picker (`ACTION_OPEN_DOCUMENT` / `ActivityResultContracts.OpenDocument`) for user-selected PDFs. Support `content://` URIs and document providers. On successful selection, take persistable read permission and write permission only when the grant actually contains it. Store the URI and provider metadata in the library.

Use `ContentResolver` and `ParcelFileDescriptor` for reading. Do not assume every document is a normal filesystem `File`; cloud providers may stream or expose proxy descriptors. Verify seekability. If a provider cannot support the renderer's required random access, stream it into a temporary app-private staging file with progress, cancellation, size bounds and safe cleanup. Do not duplicate every imported PDF automatically.

## 4.2 Storage locations

Implement these explicit storage concepts:

1. **External/provider document:** The original file remains in the user's chosen location. Store its URI and persisted grant. Do not claim it was copied into Swadhyay.
2. **App-managed offline copy:** Copy only after the user explicitly chooses “Make available offline” or “Save a copy”. Store under the app's private files directory. Explain that uninstalling the app removes this private copy unless separately exported/backed up.
3. **Temporary render/cache data:** Store thumbnails, text/search cache and temporary page tiles under an app-private cache directory. These are regenerable and must be size-bounded.
4. **Reader metadata:** Use the existing `artefact_library.db` (or a safe migration of it) for document references, stars, bookmarks, reading position, comments/annotation sidecars and preferences. Keep large PDF blobs out of SQLite.
5. **Signature images:** Store only user-approved saved signature appearances under app-private storage. Provide deletion.

## 4.3 No broad storage permissions

- Do not request `MANAGE_EXTERNAL_STORAGE` / All Files Access.
- Do not request legacy broad storage permissions to build a fake “scan every folder” library.
- Use user-directed SAF access. If an optional media index is retained, it must not be required for PDF access.
- Keep Android 10+ scoped-storage behavior and modern Android URI grant rules intact.

## 4.4 Storage schema and migration

Inspect the existing `ArtefactLibraryStore` schema, DB version and all callers first. Design a non-destructive migration that preserves:

- Existing app-private PDF files and their exact content.
- Document IDs, titles, shelves/categories where still relevant, favorites, file sizes and timestamps.
- Last opened page/reading progress.
- Existing page bookmarks.
- Existing user notes and supported annotation records.
- User-saved signature assets if still used by Fill & Sign.

Add URI/provider/source fields as needed, for example `source_type`, `source_uri`, `provider_authority`, `persisted_grant_flags`, `offline_copy_path`, `content_fingerprint`, `last_verified_at`, and a migration-safe schema version. Names are illustrative; align to actual data models.

Do not replace `file_path` with a URI without a migration path. Existing `file_path` rows must continue to resolve until migration has been verified. Never delete a legacy PDF or metadata row as part of an unverified migration. Make migrations transactional and idempotent; test upgrade from the current released schema using a copied fixture database.

## 4.5 Save behavior and user trust

- If a source URI is writable, save only after confirmation and verify output integrity.
- If it is read-only, revoked, provider-streamed or not safely writable, keep annotations in a private sidecar and offer `Save a copy` through `ACTION_CREATE_DOCUMENT`.
- When saving a copy, write to a temporary file, fsync/close, verify the output can be reopened and has the expected page count, then copy to the destination URI.
- On failure, keep the original intact and preserve pending annotation changes for retry.
- Make original-versus-copy semantics obvious in UI.
- Do not silently upload local PDFs to a server or third-party service.

---

# 5. READER UX — PROFESSIONAL, FAST AND COHERENT

The app should feel like a polished mobile PDF reader, not a toolkit dashboard.

## 5.1 Visual design

- Use the existing Swadhyay design tokens and established transparent Liquid Glass surfaces only where they improve hierarchy and legibility.
- Keep the reading canvas calm, white/light by default, with a dark reading option and accessible contrast.
- Avoid permanently floating controls that cover document text.
- Use small, consistent iconography, generous touch targets and clear labels.
- Use the Acrobat mobile reader's general interaction patterns as a behavioral reference only. Do not copy proprietary assets, logos, typography or exact branded visual trade dress.
- Make the PDF page itself the visual priority. Hide chrome while reading when appropriate; allow tap to reveal controls.
- Respect system font scaling, screen reader semantics, TalkBack focus order and landscape orientation.

## 5.2 Library screen

Create one reader-focused Library screen with:

- Top app bar: Swadhyay identity, search and a clear `Open PDF` action.
- Recent documents, with last-read context and page progress.
- Starred documents.
- On this device / provider files.
- Empty states that explain how to open a PDF.
- A compact document card or row with thumbnail, filename, source label, last opened and star state.
- No PDF Tools, PDF Studio, editor hub, conversion categories or job queue.

Opening a PDF from the system should either open the reader immediately or provide a user-controlled “Add to Library” action. Do not scan the whole device without consent.

## 5.3 Reader screen

### Top bar

- Back.
- Document filename (ellipsize safely; full name in details).
- Star/favorite toggle.
- Search.
- More menu limited to reader controls: bookmarks, outline, comments, view settings, document information, share, save a copy and close.

### Document canvas

- Smooth vertical page stream, centered pages, subtle page separation and stable zoom.
- Render current/visible pages at suitable resolution; prefetch adjacent pages.
- Support pinch zoom and panning without accidental page turns.
- Keep scroll position stable when toolbar visibility changes.
- Do not block UI while parsing, loading, rendering or saving.

### Contextual bottom toolbar

Only show supported free-reader actions, for example:

- Comment / Sticky note.
- Highlight.
- Fill & Sign (only if a form/signature action is relevant).
- Page/thumbnail navigation.

Do not show Edit PDF, Crop pages, Organize, Export, Compress, Convert, Merge, Split, Protect or More Tools.

### Panels and sheets

- Search results panel.
- Outline/table-of-contents panel.
- Bookmarks panel.
- Comments/annotations panel.
- Form-field navigation and validation panel when useful.
- Liquid Mode/reflow settings.

Panels must be dismissible, not cover essential form fields and preserve reader position.

## 5.4 Reader interaction quality

Test and implement:

- One-finger vertical scroll.
- Pinch-to-zoom and pan.
- Double-tap zoom.
- Tap selection handles and highlight boundaries.
- Annotation placement at the correct PDF coordinate after zoom, pan, page rotation and device rotation.
- Search result jump to the correct page and text coordinates.
- Page jump input validation (1-based UI versus 0-based internal indices).
- Keyboard opening/closing in form fields without resetting scroll.
- App background/foreground and process recreation.
- Document provider disappearing or losing permission.

---

# 6. PERFORMANCE, MEMORY AND SECURITY

## 6.1 Performance

- Never load every PDF page into a bitmap at once.
- Use lazy, viewport-based rendering and thumbnail generation.
- Use bounded tile/page caches with an eviction policy.
- Cancel queued renders for pages no longer visible.
- Reuse and recycle Android bitmap resources safely.
- Keep PDF rendering/search/save work off the UI thread.
- Avoid loading the entire PDF into a Kotlin `ByteArray` for each call.
- Handle large files and long documents without an ANR or memory spike.
- Benchmark cold open, first-page display, page scroll, search and save on a mid-range Android phone, not only an emulator/high-end device.
- Log timing and memory metrics without logging document contents, passwords, form values, signatures or personal information.

## 6.2 Defensive PDF handling

- Treat every imported PDF as untrusted input.
- Enforce configurable limits for file size, object count, recursion depth, page dimensions, decompression expansion, image dimensions, render pixel count and cache size.
- Handle malformed cross-reference structures and damaged files with bounded recovery only if the backend explicitly supports it; report when recovery was used.
- Never execute embedded PDF JavaScript, automatic launch actions, arbitrary attachments or external links without explicit user action and confirmation.
- Do not auto-open embedded files or navigate to external URLs while parsing.
- Validate content type and PDF signature/header; do not trust `.pdf` extension alone.
- Do not expose provider paths, tokens or private URI data in logs.
- Ensure password input is not persisted or logged; clear it from memory as far as practical after opening.
- Check output integrity after annotation/form save.
- Keep the original intact when save, parsing or write validation fails.
- Do not misrepresent signature trust. Show supported signature information and an honest status such as valid/invalid/unknown/not verified.

## 6.3 Thread and lifecycle safety

- Define a single owner for each open native document handle.
- Close native handles, page handles, bitmaps and file descriptors deterministically when documents close or Activities are destroyed.
- Protect against concurrent save while rendering or annotation mutation.
- Use cancellation on Activity destruction and document switching.
- Do not block the main thread on UniFFI calls that can take measurable time.
- Verify native resource release with repeated open/close and rotation tests.

---

# 7. REMOVE THE OLD PDF TOOL SUITE COMPLETELY

Do not perform blind bulk deletion. First create a dependency/reference inventory, then migrate and remove.

## 7.1 Android cleanup targets

Audit and retire obsolete PDF-only classes and routes, including (subject to usage verification):

- `ArtefactPdfToolsActivity.kt` and all merge/split/organize/image-to-PDF/write-to-PDF/scan-to-PDF routes.
- `DockyardOfficeCadPdfAEngine.kt` and CAD/PDF-A actions.
- `DockyardPdfTextEditorEngine.kt` and arbitrary in-place text-edit features.
- PDF-only portions of `ArtefactPdfEngine.kt` once the new Rust implementation covers reader needs.
- `DockyardOcrEngine.kt` and OCR-only routes, language data and dependencies, if no non-PDF feature uses them.
- PDF-only crypto/QR/barcode operations in `DockyardCryptoAndQrEngine.kt`, if no live non-PDF feature uses them.
- PDF tools menus, category lists, shortcut cards, job queue/history and related notifications.
- Obsolete Activities from `AndroidManifest.xml`, deep links, intent filters and navigation.

Retain or refactor the current reader Activity only if it can be made a clean UI shell over the Rust API. Prefer a clear `DockyardReaderActivity`/screen and reader-specific ViewModel, but do not rename everything just for aesthetics.

Search for every reference before deleting a class. Remove unused imports and Gradle dependencies only after `./gradlew` confirms no remaining consumers. Keep libraries needed by unrelated scripture, document-reading or application features.

## 7.2 Web workspace cleanup

If the web workspace is active:

- Remove all PDF tool panels, editing tool registry entries and tool-running actions.
- Remove unused PDF conversion/organizing/processing engines and packages after checking non-PDF callers.
- Retain only a reader surface if the web product truly requires it and its implementation can be supported. Otherwise disable/decommission the web PDF route deliberately and document the Android native reader as the supported product path.
- Do not leave a visible PDF-tool route reachable through hidden navigation, direct URLs or stale sidebar entries.
- Do not duplicate the full PDF engine in TypeScript after building the Rust Android engine.

## 7.3 Capability registry and documentation cleanup

Replace the current 360+ / large-tool capability registry with a small, truthful **Reader Capability Registry**. It may contain only the implemented reader capabilities, for example:

- Open/view/render PDF.
- Page navigation/thumbnails.
- Search/select/copy text.
- Outline/bookmarks/recent/starred.
- Liquid Mode (text PDFs only).
- Highlight and comment/sticky note.
- AcroForm field filling.
- Finger-drawn signature appearance.
- Share/open from provider.

Mark every capability as `implemented`, `partial`, `unsupported` or `blocked` based on tests. A menu entry or Rust function stub is not evidence of an implemented feature.

Update README, architecture documents, design docs, dependency and licence report, CI notes, migration report and all stale claims about the old PDF studio. Do not leave documentation promising removed PDF tools.

---

# 8. BUILD AND DEPENDENCY INTEGRATION

Inspect existing GitHub Actions workflows before changing them. Preserve current Android build, database verification, production signing and release flow.

## 8.1 Rust build requirements

- Add the Rust PDF crate to the existing workspace.
- Use the repository's established Rust toolchain and NDK cross-compilation conventions.
- Generate UniFFI Kotlin bindings deterministically in CI.
- Package the native engine for the ABIs that the app actually supports. Confirm current ABI choices from Gradle and workflows instead of assuming them.
- If PDFium is bundled, package a matching `libpdfium.so` for every supported ABI and package the Rust Dockyard library. Do not download an arbitrary binary at application runtime.
- Pin the upstream source commit/release, build flags and checksums for PDFium artifacts.
- Confirm Android 16 KB ELF page alignment requirements for all native `.so` files, including the PDFium library, not only the Rust library.
- Verify APK/AAB packaging contains all required `.so` files for each target ABI.
- Keep release profile optimization and binary-size measurements. Avoid turning on unused PDF backend features.

## 8.2 Gradle requirements

- Remove PDFBox-Android only after no remaining live PDF call site depends on it.
- Remove OCR, office-CAD and other PDF-only dependencies after reference audit.
- Keep JNA/UniFFI or the existing binding mechanism if the new engine requires it.
- Do not add a second PDF runtime for fallback.
- Do not alter application ID, keystore, signing credentials or package namespace.
- Preserve current Kotlin/Android/Gradle versions unless a verified compatibility requirement forces a small change.

## 8.3 CI requirements

Add/adjust steps for:

- `cargo fmt --all -- --check`.
- `cargo clippy --workspace --all-targets --all-features -- -D warnings` (adapt only for verified target-specific exceptions).
- `cargo test --workspace`.
- Android Rust NDK build and UniFFI binding generation.
- Kotlin unit tests and Android build tasks.
- Database verification gate for existing read-only production databases.
- Native library packaging inspection and 16 KB alignment verification.
- Dependency/licence inventory validation.

Run the exact workflow scripts the repository uses. Report unavailable SDK/NDK/toolchain limitations exactly; do not mark them as passed.

---

# 9. TEST PLAN — REQUIRED ACCEPTANCE GATES

Build a compact but meaningful PDF fixture corpus. Use synthetic fixtures or redistributable public fixtures with clear licences. Do not commit copyrighted user documents or private test data.

## 9.1 Document/render tests

At minimum test:

1. Simple one-page text PDF.
2. Multi-page book-like PDF with mixed page sizes and rotations.
3. Vector graphics and embedded raster images.
4. Embedded standard and non-standard fonts; Unicode text and shaping.
5. Bengali and Devanagari sample text where font resources permit; verify extraction and glyph rendering independently.
6. Two-column and table-heavy text documents.
7. PDF with outline/bookmarks and internal links.
8. PDF with existing annotations.
9. PDF with AcroForm text, checkbox, radio and dropdown fields.
10. Password-protected PDF.
11. Digitally signed PDF and a modified copy, with signature-status behavior documented.
12. Large and long-page-count PDF.
13. Scanned/image-only PDF, confirming original view works and Liquid Mode/search does not falsely claim OCR.
14. Malformed or truncated PDF, confirming bounded errors without crash/ANR.

Compare expected page count, page geometry, rendered output, extracted text/search positions and form values with known fixtures. Record known renderer limitations.

## 9.2 Annotation and form tests

- Add highlight, close document, reopen and verify it persists.
- Add sticky note/comment, navigate from comments list and verify anchor coordinates.
- Update/delete a user annotation and confirm other annotations are preserved.
- Fill every supported form-field type and verify values after reopen.
- Capture and place a finger-drawn signature appearance; verify placement after zoom/page rotation.
- Save when source is writable, save-copy when read-only and simulate provider failure.
- Verify original file hash remains unchanged when save-copy is chosen or save fails.
- Verify modifying a signed PDF triggers the warning/copy strategy and never silently reports the old signature as valid.

## 9.3 Storage tests

- Open from local device provider.
- Open from a cloud `DocumentsProvider` if an available test provider is configured.
- Persist/recover URI permission after app restart and device reboot simulation where test infrastructure supports it.
- Handle revoked permission, deleted source, offline provider and rename/move.
- Save copy through `ACTION_CREATE_DOCUMENT` integration.
- Share via native Android share sheet with read permission.
- Migrate a copy of the old `artefact_library.db` and compare document IDs, stars, progress, bookmarks and annotations before/after.
- Confirm existing app-private document files are not deleted or duplicated.

## 9.4 UI/instrumentation tests

- Reader opens from Library.
- Reader opens from inbound PDF intent.
- Page navigation, search, bookmark, favorite and comments work.
- Toolbar does not cover document text or fields.
- Gesture coordinate mapping stays accurate after zoom and rotation.
- App background/foreground resumes at the correct page.
- No PDF tools or premium/editor routes can be reached through normal navigation or stale deep links.
- TalkBack labels and font scaling are usable.

## 9.5 Regression tests

- Existing scripture databases remain byte-identical or pass the project's established integrity/hash checks.
- Existing scripture reading/search/RAG/verification tests pass.
- Existing Android app launch and release build pass.
- Existing app update and signing workflows remain unchanged and functional.
- Unrelated non-PDF features remain accessible.

---

# 10. PHASED IMPLEMENTATION ORDER

Execute phases in this order. A phase is not complete until its acceptance checks have been run and the migration state document is updated.

## Phase 0 — Repository audit and safety baseline

1. Read README, architecture, Rust architecture, Gradle, manifest, all PDF reader/tool classes, the storage schema, navigation and current CI workflows.
2. Generate a complete reference map for all PDF entry points, engine call sites, dependencies, deep links and web workspace references.
3. Record current `main` commit SHA and working-tree state if available.
4. Record baseline build/test results without modifying source.
5. Create the migration state document.
6. Create a backup/export of the test database schema/data for migration tests; never modify production assets.

**Gate:** Exact current architecture, files, feature routes and build constraints are documented.

## Phase 1 — Define the reduced product surface

1. Implement a reader-only navigation design and capability registry.
2. Remove tool-hub entry points from navigation only after the new reader routes exist.
3. Ensure Library → Reader is the one PDF route.
4. Retain old engine files temporarily but make them unreachable; do not delete until replacements and migration tests pass.

**Gate:** User can reach the current reader and cannot reach the old PDF tool studio from normal navigation.

## Phase 2 — Build the Rust Dockyard engine foundation

1. Add the dedicated Rust crate/module and typed error/model definitions.
2. Select and pin the renderer backend after licence, Android ABI and current API verification.
3. Build the native renderer library and Rust library for the actual supported Android ABIs.
4. Add document open/close, document info, page count, page geometry and page rendering.
5. Add bounded thumbnail/tile cache and cancellation/lifecycle handling.
6. Generate UniFFI Kotlin bindings and connect a thin Kotlin provider.
7. Add Rust unit tests and a render fixture test.

**Gate:** Android can open a test PDF through Rust, render a page, navigate to another page and close without leaking native handles. No Kotlin PDFBox fallback is used.

## Phase 3 — Native reader and text/navigation features

1. Replace the old reader's processing calls with Rust API calls.
2. Implement continuous scrolling, fit width/page, zoom/pan, thumbnails, page jump and progress restoration.
3. Implement outline, internal links, text selection/copy, text extraction and search.
4. Implement Liquid Mode for text PDFs with explicit scan/complex-layout limitations.
5. Persist reading progress and bookmarks using the existing store.

**Gate:** Reader navigation, text search, bookmarks and progress work end-to-end after app restart.

## Phase 4 — Free annotations, forms and signing

1. Implement highlight/comment/sticky-note annotation models and Rust persistence.
2. Implement comments panel and coordinate mapping.
3. Implement AcroForm field discovery, input and save.
4. Implement the finger-signature capture UI and Rust signature-appearance placement.
5. Implement safe original-save/save-copy logic and signed-document warnings.

**Gate:** Annotation and form tests pass; modifications persist; original files are protected on failures or read-only providers.

## Phase 5 — Storage/library integration

1. Migrate `ArtefactLibraryStore` without data loss.
2. Add SAF document URI support and persisted grants.
3. Add recent, starred, on-device/provider lists and explicit offline copies.
4. Add share integration and inbound PDF handling.
5. Test app restarts, revoked grants, unavailable providers and save-copy flow.

**Gate:** Library works with internal PDFs and SAF-selected PDFs without broad storage permissions or unnecessary duplicate copies.

## Phase 6 — Remove obsolete PDF engines and tooling

1. Remove old PDF tools from Android routes and menus.
2. Remove legacy Kotlin/Java PDF engines after call-site audit.
3. Remove obsolete PDF-only dependencies and native binaries after use audit.
4. Remove PDF tool routes/engines from active web workspace or explicitly decommission that surface.
5. Replace the oversized capability registry with the reduced reader registry.
6. Update documentation and dependency/licence reports.

**Gate:** No obsolete PDF processing tool is reachable; no unused PDF engine remains in the build; non-PDF functions still work.

## Phase 7 — Full verification, performance and release hardening

1. Run all Rust tests and clippy.
2. Run Kotlin unit/instrumentation tests available in the environment.
3. Run `./gradlew testDebugUnitTest assembleDebug` or the repository's equivalent tasks.
4. Run release/native workflow steps and inspect ABI packaging and ELF page alignment.
5. Run data/database regression gates.
6. Benchmark on a mid-range Android device and tune cache/rendering.
7. Review licences, dependency versions and security advisories.
8. Update final migration state and reports.

**Gate:** All supported gates pass, with any blocked device tests explicitly listed. No unsupported feature is described as complete.

---

# 11. REQUIRED FINAL DELIVERABLES

At completion, produce and maintain:

1. `dockyard_reader_core` Rust source and tests.
2. Native Android reader integration and generated UniFFI bindings.
3. Reader-only Library and reader UX.
4. SAF-based file access, metadata persistence, safe save-copy and sharing.
5. A non-destructive old-library DB migration.
6. Removal of obsolete PDF tools, routes, engines and unused dependencies.
7. Updated capability registry and architecture/licence documentation.
8. CI verification for Rust, Android and native libraries.
9. `docs/migrations/DOCKYARD_READER_MIGRATION_STATE.md`.
10. A final implementation report containing:
    - Commit SHA / branch actually modified.
    - Exact files added, changed and deleted.
    - Rust engine module list and renderer/backend choice.
    - All reader features implemented and their test evidence.
    - Removed tools and dependencies.
    - Database migration outcome and data-preservation evidence.
    - Exact commands executed and pass/fail output.
    - ABI/native library packaging evidence.
    - Remaining limitations and blocked checks.

Do not provide a vague “done” statement. The report must distinguish `PASS`, `FAIL`, `PARTIAL` and `NOT RUN`.

---

# 12. CONTINUATION PROTOCOL FOR FREE AI STUDIO SESSIONS

The free AI Studio session may have a context or execution limit. Work in small phases and preserve progress so the task can continue without repeating or destroying earlier work.

At the start of every continuation:

1. Read `docs/migrations/DOCKYARD_READER_MIGRATION_STATE.md`.
2. Recheck repository status and the current branch/commit.
3. Inspect the actual files relevant to the next unfinished phase.
4. Verify the last phase's code and tests instead of trusting its written status.
5. Continue at the first incomplete gate.

At the end of every response/session:

- Update the state file with files changed, exact tests executed, test outputs, blockers and the single next task.
- Do not repeat completed phases unless new code changes invalidate their tests.
- Do not create multiple competing reader engines or duplicate storage schemas.
- Do not stop at a conceptual explanation when code changes are possible.
- If the available context is insufficient for safe deletion, leave the file in place and mark the dependency audit incomplete.

## Start now

Begin with **Phase 0**. Inspect the current repository and report the exact baseline. Then proceed directly into Phase 1 and the subsequent implementation phases as the environment allows. Do not ask the user to restate requirements already defined in this prompt. Do not remove any production data. Keep the Android reader usable at every migration checkpoint.

---

# 13. AUTHORITATIVE REFERENCE LINKS

Use current official documentation and upstream source, not old blog posts or unverified assumptions. Recheck release dates, supported APIs, licensing and security advisories before pinning dependencies.

## Adobe Acrobat Reader — free-tier behavior

- [Adobe: Acrobat mobile subscriptions and free access](https://helpx.adobe.com/acrobat/mobile/subscription-refunds/about-subscriptions.html) — free mobile reading, comments/annotations, filling/signing and sharing; paid mobile tools are separately identified.
- [Adobe Acrobat Reader on Google Play](https://play.google.com/store/apps/details?id=com.adobe.reader) — current Android free-feature listing, including Liquid Mode, highlights/comments/sticky notes, Fill & Sign and storage/provider access.
- [Adobe: Acrobat mobile FAQs](https://helpx.adobe.com/acrobat/mobile/get-started/faqs.html) — mobile PDF viewing, search, comments, forms, signing and sharing.
- [Adobe: Save local files to cloud in Acrobat mobile](https://helpx.adobe.com/acrobat/mobile/view-manage-files/save-to-cloud.html) — reference for the distinction between local and cloud files. Do not imitate proprietary Adobe Document Cloud services.

## Android storage and file access

- [Android Intent.ACTION_OPEN_DOCUMENT](https://developer.android.com/reference/android/content/Intent#ACTION_OPEN_DOCUMENT) — system document providers, `content://` URIs and persistable permissions.
- [Android Storage Access Framework](https://developer.android.com/guide/topics/providers/document-provider) — use current official Android developer documentation for URI access, grants and document providers.

## Rust/PDF engine research

- [pdfium-render documentation](https://docs.rs/pdfium-render/latest/pdfium_render/) — inspect current version, backend binding behavior and feature/API documentation. It is a Rust wrapper around the native PDFium library, not a pure-Rust renderer.
- [pdfium-render upstream repository](https://github.com/ajrcarey/pdfium-render)
- [PDFium upstream](https://pdfium.googlesource.com/pdfium/) — source, build instructions and notices.
- [kasane-pdf documentation](https://docs.rs/kasane-pdf/latest/kasane_pdf/) — pure-Rust renderer candidate; inspect current feature matrix and unsupported cases before any production decision.

## Licensing rules

- Maintain notices for every shipped crate, native `.so`, font and asset.
- Do not copy code or binaries from GPL/AGPL projects unless the project's distribution and licence obligations have been deliberately reviewed and accepted.
- Prefer compatible permissive dependencies, but never use a permissive licence label as a substitute for checking transitive dependencies and bundled native libraries.
- Do not redistribute Adobe assets, source, fonts, UI images or trademarks.

---

# FINAL PRODUCT PRINCIPLE

**Swadhyay should become a focused PDF reading application, not a smaller PDF editing studio.** The experience should be dependable: open a PDF from the phone or a connected provider, read it smoothly, search and navigate, use Liquid Mode where text extraction permits, highlight and comment, fill and sign forms, save safely, star/reopen files and share them. The user should never encounter an unfinished tool, a fake success message, a broken cloud URI, or a hidden Kotlin PDF fallback. Rust is the authoritative Dockyard PDF engine; Android provides the platform and the reading experience.
