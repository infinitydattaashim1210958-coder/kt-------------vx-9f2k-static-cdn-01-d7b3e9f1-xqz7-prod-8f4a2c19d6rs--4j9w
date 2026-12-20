# MASTER ENGINEERING PROMPT — SWADHYAY UNIFIED PDF PLATFORM

## Mission: Integrate and unify the capabilities of seven open-source PDF projects into Swadhyay

You are acting as a **Principal Software Architect, Senior PDF Systems Engineer, Full-Stack Engineer, Document Processing Specialist, Security Engineer, UI/UX Architect, QA Automation Engineer, and Open-Source License Compliance Auditor**.

Your assignment is to evolve the existing **Swadhyay project** into a comprehensive, production-quality PDF reading, editing, conversion, organization, annotation, security, OCR, and automation platform.

The goal is to bring together the useful capabilities documented and implemented across the following seven upstream codebases:

1. Stirling PDF — https://github.com/Stirling-Tools/Stirling-PDF
2. BentoPDF — https://github.com/alam00000/bentopdf
3. PdfCraft — Rust desktop project — https://github.com/storytold/pdfcraft
4. PDFCraft — Browser toolkit — https://github.com/PDFCraftTool/pdfcraft
5. Okular — https://github.com/KDE/okular
6. LibreOffice Core / Draw — https://github.com/LibreOffice/core
7. PDFsam Basic — https://github.com/torakiki/pdfsam

The purpose is **not to combine seven applications into one enormous, tightly coupled codebase**. The purpose is to study their implementations, identify reusable components and reliable processing methods, and build a unified architecture that exposes their useful PDF capabilities through Swadhyay's own interface.

The result must behave like one coherent application, not seven unrelated applications placed behind seven different interfaces.

---

# PART 1 — NON-NEGOTIABLE ENGINEERING RULES

Follow these rules throughout the assignment.

## 1.1 Preserve the existing Swadhyay project

Before changing anything:

- Inspect the entire existing repository.
- Identify the actual programming languages, frameworks, runtime versions, build system, application entry points, routing, storage architecture, and current UI system.
- Read all relevant project instructions, including `AGENTS.md`, `README.md`, architecture documentation, package manifests, and existing developer notes.
- Examine the existing PDF reader, PDF processing modules, file library, database models, authentication, APIs, background jobs, and test suites.
- Determine whether Swadhyay is a web application, desktop application, Android application, mobile application, or hybrid platform.
- Determine its current deployment and supported operating systems.
- Identify existing features that already solve part of the requested requirements.

**Do not assume that Swadhyay uses any particular framework or programming language. Discover it from the actual repository.**

Preserve existing working features. Do not replace the application with a new framework merely because an upstream project uses one.

Do not rewrite the entire project unnecessarily.

Do not remove existing functionality, change database schemas, alter authentication, or replace storage systems unless a concrete technical requirement makes that necessary.

Use the current project architecture wherever practical.

## 1.2 No fake functionality

Every implemented tool must perform its advertised operation.

The following are unacceptable:

- Buttons that do nothing.
- UI controls that only simulate success.
- Placeholder downloads.
- Fake progress bars.
- Tool cards that open unfinished screens while claiming to be complete.
- Hardcoded success messages.
- Mock outputs presented as genuine PDF processing results.
- Empty API endpoints.
- Features that work only for one demonstration PDF.
- Silent data loss.
- Features that silently upload a document without informing the user.

A feature may be labelled:

- Planned
- Researching
- Not implemented
- Experimental
- Requires optional dependency
- Unavailable on this platform
- Implemented
- Tested
- Verified

Never mark a feature as completed unless its actual operation has been tested successfully.

## 1.3 No destructive modifications without protection

Do not:

- Delete existing project files without a demonstrated reason.
- Overwrite important configuration files unnecessarily.
- Replace the existing package manager.
- Change application identity, database identity, or authentication configuration.
- Remove existing working PDF functionality.
- Run dangerous cleanup scripts.
- Commit, push, publish, or release anything unless explicitly requested.

Use small, reversible changes.

Create backups or use version-control checkpoints before structural changes.

## 1.4 Privacy-first processing

Default document processing must remain local to the device or to the user's own configured server whenever the platform allows it.

Do not silently transmit PDF files to:

- Public conversion websites.
- External OCR APIs.
- Third-party cloud storage.
- External AI services.
- Unverified WASM hosting services.
- Analytics or telemetry providers.

When a feature requires a network connection or external service:

1. Identify the exact service.
2. Explain why it is needed.
3. State what document data is transmitted.
4. Make the dependency configurable.
5. Obtain explicit user consent.
6. Provide an offline or local alternative where technically feasible.

Never send passwords, encryption keys, signing certificates, private documents, or extracted confidential content to application logs or analytics.

## 1.5 Do not force an arbitrary tool count

The previous research inventory contained 360 numbered capability entries. Those entries must be treated as a **research checklist**, not as proof that there are exactly 360 independent PDF operations.

Several capabilities overlap. For example:

- Rotate a page and rotate a group of selected pages.
- Convert a PDF to JPEG and convert a PDF to PNG.
- Add a watermark and add a text watermark.
- Split by page number and split every N pages.

These may be separate UI options but can share one underlying engine operation.

You must:

- Audit all entries.
- Identify duplicates.
- Consolidate capabilities that can share the same processing implementation.
- Preserve genuinely different options.
- Record the original source of each capability.
- Avoid inflating the number of tools by counting every setting as an independent engine.

The objective is complete functionality, not an artificial number.

---

# PART 2 — UPSTREAM SOURCE AUDIT

Before implementing anything, inspect all seven source repositories.

## 2.1 Source repository research

For each repository:

1. Identify its current default branch.
2. Identify the latest stable release, where one exists.
3. Record the exact commit SHA used for research.
4. Inspect the README and developer documentation.
5. Inspect the complete project directory structure.
6. Inspect the actual source files behind important features.
7. Identify its PDF processing engines.
8. Identify dependencies, binaries, WASM packages, external services, and runtime requirements.
9. Inspect its automated tests.
10. Identify platform-specific limitations.
11. Inspect license files and third-party notices.
12. Determine whether its feature is suitable for direct reuse, independent integration, or clean-room reimplementation.

Do not rely solely on marketing pages, screenshots, README feature lists, or GitHub descriptions.

A capability described in documentation is not automatically proven to work in the latest source version.

Where possible, verify the actual implementation and test coverage.

## 2.2 Source-specific investigation

### A. Stirling PDF

Repository: https://github.com/Stirling-Tools/Stirling-PDF

Study:

- PDF processing backend.
- React-based frontend architecture.
- PDFBox integration.
- qpdf integration.
- OCR functionality.
- Conversion pipeline.
- Merge and split implementation.
- Security and redaction implementation.
- PDF editor.
- Digital signatures.
- Metadata management.
- Form handling.
- Workflow automation.
- REST API.
- Batch processing.
- Document sanitization.
- PDF/A functionality.
- PDF/UA validation.
- Page numbering and Bates numbering.
- Booklet and N-up processing.
- Attachments and portfolio functionality.
- Repair and optimization.
- Existing configuration and dependency management.

Inspect the current license of every source directory before reusing code. The repository has an MIT baseline, but particular directories may have their own licensing terms.

Do not assume that all files in the repository are licensed identically.

### B. BentoPDF

Repository: https://github.com/alam00000/bentopdf

Study:

- Client-side PDF processing.
- PDF.js rendering.
- pdf-lib-based operations.
- WASM integrations.
- Tool registration architecture.
- Tool configuration architecture.
- Conversion tools.
- Editing tools.
- Annotation support.
- Form handling.
- Page organization.
- Metadata operations.
- Compression and optimization.
- Security tools.
- Workflow-related architecture.
- Local file processing.
- Self-hosting and deployment configuration.

Investigate its external processing dependencies individually.

Do not assume that a commercial license for BentoPDF automatically grants rights to every external engine, WASM binary, font, or third-party dependency.

Its core AGPL-3.0 and commercial licensing arrangements must be reviewed before code reuse.

### C. PdfCraft — Rust desktop application

Repository: https://github.com/storytold/pdfcraft

Study:

- Rust workspace.
- Crate architecture.
- PDF rendering.
- High-performance document viewing.
- Search and text selection.
- Complex text scripts.
- RTL text rendering.
- CJK text handling.
- Emoji and font handling.
- Page thumbnails.
- Nested bookmarks.
- Page labels.
- Document organization.
- Merge and split.
- Page insertion and deletion.
- Move and reorder.
- Forms.
- Layers and optional content groups.
- Threaded comments.
- Attachments.
- PDF encryption.
- Password handling.
- OCR.
- CLI operations.
- JSON automation scripts.
- MCP integration.
- Accessibility tree and automation support.
- Save verification and recovery.
- Undo and redo architecture.

Investigate the source's MIT/Apache-2.0 dual-license terms, NOTICE file, bundled assets, fonts, icons, and trademark restrictions separately.

Do not use protected project branding or logos as Swadhyay branding.

### D. PDFCraft — Browser toolkit

Repository: https://github.com/PDFCraftTool/pdfcraft

Study:

- Next.js architecture.
- PDF.js integration.
- pdf-lib integration.
- Browser-based document processing.
- WASM processing modules.
- Tool registry.
- Tool page architecture.
- Workflow editor.
- Multi-tool workflows.
- OCR.
- PDF editing.
- Conversion.
- Annotation.
- Metadata.
- Security.
- Optimization.
- Attachment management.
- PDF/A-related functionality.
- Static and self-hosted deployment.
- Mobile browser compatibility.

Investigate its AGPL-3.0 licensing and all third-party dependencies.

Its acknowledgements and relationship with BentoPDF must be examined carefully. Do not assume two similar implementations are independently reusable.

### E. Okular

Repository: https://github.com/KDE/okular

Study:

- Document viewer architecture.
- PDF rendering backend.
- Page navigation.
- Continuous and single-page viewing.
- Two-page viewing.
- Thumbnail navigation.
- Table of contents.
- Text selection.
- Search.
- Magnifier.
- Annotation framework.
- Highlighting.
- Underlining.
- Squiggly underline.
- Strikeout.
- Popup comments.
- Inline comments.
- Freehand drawing.
- Shapes.
- Stamps.
- Document archives.
- Signature viewing.
- Signature verification.
- Digital signing.
- Presentation mode.
- Multi-display behaviour.
- Keyboard shortcuts.
- Accessibility and reading experience.

Use Okular primarily as a reference for reader quality, navigation, annotation design, and document interaction.

Do not copy its entire KDE/KParts architecture into Swadhyay without a strong technical justification.

Its GPL-2.0-or-later licensing requires explicit compatibility review.

### F. LibreOffice Draw / LibreOffice Core

Repository: https://github.com/LibreOffice/core

Study:

- PDF import.
- PDF rendering.
- Editable page objects.
- Text editing.
- Shape editing.
- Image editing.
- Vector object handling.
- Page layout.
- Document export.
- Office document conversion.
- PDF export settings.
- PDF form export.
- Image compression.
- Link preservation.
- Security-related export configuration.
- Headless conversion possibilities.
- UNO API.
- Integration possibilities with external document-processing services.

LibreOffice is a very large software suite. Do not attempt to copy the entire LibreOffice source tree into Swadhyay merely to obtain PDF editing.

Investigate whether an external, isolated LibreOffice installation or a supported conversion interface would be more suitable.

Check all relevant licensing notices and third-party dependencies before reusing any code.

### G. PDFsam Basic

Repository: https://github.com/torakiki/pdfsam

Study:

- Merge engine.
- Page ranges.
- Split by page numbers.
- Split by page size.
- Split by bookmarks.
- Split every N pages.
- Odd/even splitting.
- Alternate page mixing.
- Reverse order.
- Custom mix configuration.
- Rotate.
- Extract pages.
- Insert pages.
- Multiple insertions.
- Merge bookmark options.
- AcroForm handling.
- Table of contents handling.
- JavaFX application architecture.
- Operation validation.
- Processing feedback and error handling.

PDFsam Basic is particularly useful for page organization and multi-document assembly.

Its AGPL-3.0 licensing must be respected.

---

# PART 3 — LICENSE AND INTELLECTUAL PROPERTY GATE

This is a mandatory phase. Do not postpone it until after implementation.

## 3.1 Create a licensing matrix

Create:

`docs/pdf-platform/licensing/source-license-matrix.md`

For each source repository, document:

| Project | Main license to investigate | Required checks |
|---|---|---|
| Stirling PDF | MIT baseline with directory-specific exceptions | Inspect every applicable LICENSE file |
| BentoPDF | AGPL-3.0 / commercial terms | Inspect core code and external components |
| PdfCraft Rust | MIT OR Apache-2.0 | Inspect NOTICE, trademarks, fonts and assets |
| PDFCraft Browser | AGPL-3.0 | Inspect third-party packages and attribution |
| Okular | GPL-2.0-or-later | Review copyleft obligations |
| LibreOffice | MPL-2.0 and other applicable licenses | Review file headers and third-party notices |
| PDFsam Basic | AGPL-3.0 | Review dependencies and distribution obligations |

This matrix is a starting point, not a substitute for inspecting the exact source files used.

## 3.2 Determine Swadhyay's license status

Inspect whether Swadhyay is:

- Open source.
- Private source.
- Commercial.
- Proprietary.
- A personal application.
- A network-accessible service.
- A distributed mobile or desktop product.
- A SaaS deployment.
- A self-hosted application.

Do not guess.

Record the detected status in the licensing report.

If the project's future licensing or distribution model cannot be determined, treat it as unresolved.

## 3.3 Strict copyleft rule

Do not directly copy or integrate AGPL or GPL code into Swadhyay until license compatibility and distribution obligations have been reviewed.

This includes code, modified code, and potentially combined or derivative works.

A separate executable or a microservice is not automatically a legal workaround. The actual integration, communication, modification, and distribution model matters.

If a source component is incompatible with Swadhyay's current licensing model:

1. Do not copy its code.
2. Do not copy its proprietary assets.
3. Do not remove or alter its licensing notices.
4. Record the blocked capability.
5. Identify a compatible alternative.
6. Consider a clean-room implementation based only on independently expressed functional requirements.
7. Consider a separately distributed upstream application or engine only after the architecture and licensing implications have been reviewed.
8. Clearly identify anything that requires a commercial license or legal review.

Do not give legal assurances. Flag unresolved matters for a qualified open-source licensing review.

## 3.4 Provenance and attribution

Create:

- `docs/pdf-platform/licensing/THIRD_PARTY_NOTICES.md`
- `docs/pdf-platform/licensing/source-provenance.csv`
- `docs/pdf-platform/licensing/SBOM.md`

Record:

- Component name.
- Version.
- Commit SHA.
- Original repository.
- Original author or copyright holder.
- License.
- Source directory.
- Modified status.
- Included assets.
- Required attribution.
- Dependency license.
- Integration method.
- Known obligations.

Never copy code while omitting copyright or license notices.

---

# PART 4 — BUILD A CANONICAL PDF CAPABILITY REGISTRY

Create a unified tool registry before building the entire user interface.

Suggested files:

- `docs/pdf-platform/capability-inventory.md`
- `docs/pdf-platform/capability-inventory.csv`
- `docs/pdf-platform/capability-registry.json`
- `docs/pdf-platform/source-feature-mapping.csv`

Use stable identifiers such as:

- `PDF-CONV-001`
- `PDF-ORG-001`
- `PDF-EDIT-001`
- `PDF-ANNO-001`
- `PDF-FORM-001`
- `PDF-SEC-001`
- `PDF-SIGN-001`
- `PDF-OCR-001`
- `PDF-OPT-001`
- `PDF-VIEW-001`
- `PDF-META-001`
- `PDF-AUTO-001`

Every capability must have the following information:

```text
id
name
category
description
input_formats
output_formats
input_schema
output_schema
processing_engine
engine_adapter
source_repository
source_commit
source_license
implementation_method
platform_support
offline_support
dependency_requirements
requires_network
requires_user_consent
security_level
performance_class
known_limitations
test_cases
implementation_status
```

Use a registry-backed system instead of hardcoding every tool separately in the interface.

## 4.1 Capability status rules

Each entry must have one of these statuses:

- `not_audited`
- `researching`
- `blocked_by_license`
- `planned`
- `in_development`
- `implemented`
- `tested`
- `verified`
- `experimental`
- `platform_unavailable`

A feature is `verified` only when:

1. The operation works.
2. The generated document has been validated.
3. Relevant metadata and page structures are preserved where required.
4. Error handling is tested.
5. Relevant security behaviour is tested.
6. The feature passes the defined acceptance criteria.

---

# PART 5 — UNIFIED FEATURE REQUIREMENTS

The following categories are the functional coverage target.

These are functional requirements and possible UI operations. They must not automatically become separate processing engines when several can share one implementation.

## CATEGORY 1 — FILE IMPORT, EXPORT AND CONVERSION

Implement a consistent conversion architecture.

### 1.1 Create PDF from external documents

Investigate support for:

- JPG to PDF.
- JPEG to PDF.
- PNG to PDF.
- WebP to PDF.
- BMP to PDF.
- TIFF to PDF.
- HEIC/HEIF to PDF.
- SVG to PDF.
- Image collections to PDF.
- TXT to PDF.
- Markdown to PDF.
- HTML to PDF.
- URL-to-PDF, only when explicitly enabled.
- DOC to PDF.
- DOCX to PDF.
- ODT to PDF.
- RTF to PDF.
- XLS to PDF.
- XLSX to PDF.
- ODS to PDF.
- CSV to PDF.
- PPT to PDF.
- PPTX to PDF.
- ODP to PDF.
- XPS to PDF.
- EPUB to PDF.
- MOBI to PDF.
- FB2 to PDF.
- CBZ to PDF.
- VSD to PDF.
- PSD to PDF.
- EML to PDF.
- MSG to PDF.
- XML to PDF.
- Other formats only where a reliable, license-compatible converter exists.

### 1.2 Convert PDF into other formats

Investigate:

- PDF to JPG/JPEG.
- PDF to PNG.
- PDF to WebP.
- PDF to BMP.
- PDF to TIFF.
- PDF to SVG.
- PDF to grayscale images.
- PDF to TXT.
- PDF to Markdown.
- PDF to HTML.
- PDF to JSON.
- PDF to DOCX.
- PDF to XLSX.
- PDF to CSV.
- PDF to PPTX.
- PDF to RTF.
- PDF to EPUB.
- PDF to MOBI.
- PDF to CBZ.
- PDF to XPS.
- PDF to PDF/A.
- PDF to extracted images.
- PDF to extracted tables.

### 1.3 Conversion settings

Include appropriate controls for:

- Page ranges.
- Page resolution.
- DPI.
- Image quality.
- JPEG quality.
- Compression level.
- Colour mode.
- Grayscale.
- Black and white.
- Transparent background where supported.
- Output paper size.
- Orientation.
- Margins.
- Font handling.
- Image scaling.
- Preserve hyperlinks where supported.
- Preserve bookmarks where supported.
- Preserve document metadata where supported.

### Acceptance requirements

- Never claim that a lossy conversion is lossless.
- Show warnings when formatting may change.
- Preserve page ordering.
- Preserve hyperlinks and bookmarks when technically supported.
- Identify unavailable conversion engines.
- Handle unsupported file formats gracefully.
- Validate the generated output.

---

## CATEGORY 2 — PAGE ORGANIZATION AND DOCUMENT ASSEMBLY

Implement a unified page management system.

Capabilities:

1. Merge multiple PDFs.
2. Merge selected page ranges.
3. Split into individual pages.
4. Split by custom page intervals.
5. Split by page count.
6. Split every N pages.
7. Split by file size.
8. Split by bookmarks.
9. Split by odd pages.
10. Split by even pages.
11. Extract selected pages.
12. Delete selected pages.
13. Duplicate pages.
14. Insert blank pages.
15. Insert pages from another PDF.
16. Insert the same page multiple times.
17. Move pages.
18. Reorder pages.
19. Reverse page order.
20. Rotate pages 90 degrees.
21. Rotate pages 180 degrees.
22. Rotate pages 270 degrees.
23. Rotate by custom angle where supported.
24. Rotate selected pages only.
25. Auto-detect page orientation.
26. Crop pages.
27. Apply crop to selected pages.
28. Adjust page dimensions.
29. Resize pages.
30. Standardize page sizes.
31. Mix alternating pages from multiple PDFs.
32. Mix odd and even scanned documents.
33. Reverse the input order during mixing.
34. Combine several pages into one page.
35. N-up layout.
36. Two-up layout.
37. Four-up layout.
38. Custom grid layout.
39. Booklet creation.
40. Poster or tiled-page generation.
41. Collate documents for duplex printing.
42. Alternate merge.
43. Organize pages through drag-and-drop thumbnails.
44. Add page labels.
45. Add page numbers.
46. Add Bates numbers.
47. Generate a table of contents.
48. Preserve or update bookmarks after structural operations.

### Page editor requirements

- Thumbnail grid.
- Current page selection.
- Multi-select.
- Drag-and-drop.
- Keyboard navigation.
- Selection count.
- Page-range selection.
- Before/after preview.
- Undo and redo.
- Save-as-output.
- Reopen generated document.

### Critical preservation rule

Where possible, preserve:

- Page contents.
- Hyperlinks.
- Named destinations.
- Bookmarks.
- Document outline.
- Page labels.
- AcroForms.
- Attachments.
- Optional content groups.
- Annotations.
- Metadata.

If an operation cannot preserve a specific structure, warn the user before processing.

---

## CATEGORY 3 — PDF CONTENT EDITING

Build a genuine PDF editing layer.

### Text operations

- Add text.
- Insert text boxes.
- Edit existing text where supported.
- Replace text.
- Remove text where technically possible.
- Change font size.
- Change font family.
- Change font colour.
- Change text alignment.
- Change text style.
- Change line spacing.
- Adjust character spacing.
- Change text position.
- Rotate text.
- Add headers.
- Add footers.
- Add page-specific text.

### Image operations

- Add images.
- Insert images.
- Replace images where supported.
- Remove images.
- Resize images.
- Move images.
- Rotate images.
- Crop images.
- Adjust image opacity.
- Preserve image aspect ratio.
- Export embedded images.

### Graphic and layout operations

- Add rectangles.
- Add circles.
- Add lines.
- Add arrows.
- Add polygons.
- Add freehand drawings.
- Add borders.
- Change background colours.
- Add page backgrounds.
- Add overlays.
- Replace selected pages.
- Add watermarks.
- Add image watermarks.
- Add text watermarks.
- Change watermark opacity.
- Change watermark position.
- Change watermark rotation.
- Add stamps.
- Add custom stamps.

### Essential distinction

Do not represent an overlay as genuine editing of the underlying PDF text.

For each editing action, identify whether it:

- Modifies original content objects.
- Adds a new content layer.
- Adds an annotation.
- Rasterizes the page.
- Creates a replacement page.

Show the correct behaviour in the interface.

Warn users when editing will rasterize a page or destroy searchable text, vector graphics, selectable text, or accessibility information.

---

## CATEGORY 4 — ANNOTATIONS AND DOCUMENT REVIEW

Develop a full annotation and review system.

Support, where compatible with the chosen PDF engine:

- Highlight text.
- Underline text.
- Squiggly underline.
- Strikeout text.
- Text selection.
- Inline note.
- Popup note.
- Sticky note.
- Typewriter annotation.
- Freehand drawing.
- Straight line.
- Arrow.
- Rectangle.
- Ellipse.
- Polygon.
- Cloud annotation.
- Stamp annotation.
- Text callout.
- Area highlighting.
- Comment.
- Reply to comment.
- Threaded discussions.
- Author name.
- Annotation timestamp.
- Annotation colour.
- Opacity.
- Line width.
- Font size.
- Annotation visibility.
- Lock annotation.
- Delete annotation.
- Edit annotation.
- Export annotations.
- Import annotations where supported.
- Flatten annotations.
- Remove all annotations.
- Undo and redo.

### Annotation persistence

Annotations must persist after:

- Closing a document.
- Reopening a document.
- Saving.
- Downloading.
- Reimporting the document.

Do not keep annotations only in temporary browser state unless the feature explicitly indicates that they are unsaved.

---

## CATEGORY 5 — PDF FORMS

Implement both reading and editing capabilities for forms.

Required capabilities:

- Detect form fields.
- List form fields.
- Create form fields.
- Edit form fields.
- Fill text fields.
- Create checkboxes.
- Fill checkboxes.
- Create radio buttons.
- Fill radio buttons.
- Create dropdown fields.
- Create list boxes.
- Set default values.
- Set field names.
- Set field labels.
- Set required status.
- Set read-only status.
- Set field appearance.
- Set validation rules where supported.
- Reset forms.
- Flatten forms.
- Unlock forms where authorized.
- Remove form fields.
- Extract form data.
- Export form data where supported.
- Import form data where supported.
- Detect and report XFA forms.
- Handle AcroForms.
- Preserve forms during merge where supported.
- Detect field-name conflicts during merge.

Do not advertise XFA creation or editing unless the selected engine genuinely supports it.

Before flattening, show the user that the resulting form fields may no longer be interactive.

---

## CATEGORY 6 — SECURITY, ENCRYPTION, REDACTION AND SANITIZATION

Treat this category as high-risk.

### Encryption and password protection

- Add an opening password.
- Remove an opening password with authorization.
- Change a password.
- Encrypt a PDF.
- Decrypt a PDF with a valid password.
- Support appropriate PDF encryption algorithms.
- Support AES-256 when the selected engine supports it.
- Configure user permissions.
- Configure owner permissions.
- Protect printing.
- Protect copying.
- Protect editing.
- Protect annotation.
- Protect form operations.
- View encryption information.

Do not promise that PDF permission flags prevent every third-party application from extracting data.

### Sanitization

- Remove metadata.
- Remove hidden information where supported.
- Remove document JavaScript.
- Remove embedded files.
- Remove attachments.
- Remove unused objects where safe.
- Remove duplicate resources where safe.
- Remove annotations.
- Remove selected images.
- Remove sensitive metadata.
- Sanitize the document.
- Flatten layers where appropriate.
- Flatten forms.
- Flatten annotations.

### Redaction

Implement genuine redaction, not merely black rectangles placed over text.

The redaction engine must identify and remove the underlying sensitive content.

Test removal of:

- Visible text.
- Hidden text.
- Text extraction content.
- Searchable OCR layers.
- Relevant content-stream objects.
- Embedded image data where applicable.
- Relevant metadata.
- Sensitive attachments.

After redaction, verify that the original information cannot be recovered through ordinary PDF extraction.

Provide a preview of the redaction region.

Require confirmation before irreversible redaction.

### Security validation

- Inspect encryption status.
- Inspect document permissions.
- Inspect digital signatures.
- Identify embedded JavaScript.
- Identify external links.
- Identify attachments.
- Report unsupported or suspicious structures.
- Generate a sanitized copy without altering the original.

---

## CATEGORY 7 — DIGITAL SIGNATURES

Clearly separate visual signatures from cryptographic digital signatures.

### Visual signatures

- Draw a signature.
- Type a signature.
- Upload a signature image.
- Place a signature on a page.
- Resize a signature.
- Move a signature.
- Rotate a signature.
- Select signature pages.
- Save reusable signature artwork, with user consent.

### Cryptographic signatures

Investigate:

- Certificate-based signing.
- PKCS#12 certificates.
- PKCS#7 or CMS signatures.
- PAdES-related support.
- Timestamping.
- Multiple signatures.
- Signature field creation.
- Signature verification.
- Certificate chain inspection.
- Expiration checks.
- Revocation checks where configured.
- Modification detection.
- Signature validity reporting.

### Mandatory safety rules

- Never call a drawn signature a cryptographic digital signature.
- Never label a signature verified without genuine cryptographic validation.
- Explain certificate trust limitations.
- Distinguish invalid signatures, untrusted certificates, expired certificates, and unavailable revocation information.
- Never upload private keys or certificates without explicit consent.
- Never expose private key passwords in logs.
- Preserve the original document.

Any signing operation that invalidates previous signatures must clearly warn the user.

---

## CATEGORY 8 — OCR AND SCANNED DOCUMENT PROCESSING

Build a robust OCR pipeline.

Capabilities:

- OCR a scanned PDF.
- OCR selected pages.
- OCR all pages.
- Create a searchable PDF.
- Produce a selectable text layer.
- Extract OCR text.
- Export OCR output to TXT.
- Export OCR output to Markdown.
- Extract OCR text into structured data where supported.
- Detect scanned pages.
- Detect page orientation.
- Auto-rotate.
- Deskew pages.
- Denoise images.
- Binarize images.
- Improve contrast.
- Adjust brightness.
- Detect text regions.
- Re-run OCR on selected regions.
- Correct OCR text.
- Show OCR confidence where supported.
- Preserve the original scanned image.
- Search recognized text.
- Highlight OCR text regions.

### Language requirements

Investigate OCR support for:

- English.
- Bengali.
- Other languages selected by the user.

Do not claim Bengali OCR support unless the relevant language data and engine are installed and tested.

Make OCR language data configurable.

Provide installation and storage information for language packs.

### OCR testing

Use sample documents that include:

- Clean printed text.
- Low-resolution scans.
- Skewed pages.
- Noisy documents.
- Multicolumn layouts.
- Tables.
- Different fonts.
- Bengali text.
- Mixed Bengali and English text.
- Rotated pages.
- Images containing text.

Report OCR limitations honestly.

---

## CATEGORY 9 — PDF OPTIMIZATION, COMPRESSION AND REPAIR

Capabilities:

- Compress PDF.
- Lossless compression where supported.
- Image recompression.
- JPEG quality adjustment.
- Image downsampling.
- Font subsetting where supported.
- Remove unused objects.
- Remove duplicate resources where safe.
- Optimize object streams.
- Optimize cross-reference structures.
- Linearize PDF for web viewing.
- Reduce embedded image resolution.
- Convert selected images to grayscale.
- Convert to black and white.
- Fix page dimensions.
- Standardize page sizes.
- Repair damaged PDFs.
- Rebuild cross-reference information.
- Recover readable pages from damaged documents where possible.
- Detect corruption.
- Validate PDF structure.
- Convert to PDF/A.
- Validate PDF/A.
- Prepare for archival.
- Convert fonts to outlines where supported.
- Rasterize PDF pages.
- Adjust document colour.
- Invert document colours.
- Apply scanner effects.
- Remove blank pages.
- Detect blank pages.
- Correct page rotation.
- Improve scan quality.

### Optimization rules

Show:

- Original file size.
- Output file size.
- Size reduction.
- Compression settings.
- Image quality settings.
- Whether text remains searchable.
- Whether vector content is preserved.
- Whether annotations or forms may be flattened.

Never claim that a repaired file is fully recovered if some data is missing.

---

## CATEGORY 10 — DOCUMENT STRUCTURE, METADATA AND ATTACHMENTS

Implement:

- View PDF metadata.
- Edit PDF metadata.
- Document title.
- Author.
- Subject.
- Keywords.
- Creator.
- Producer.
- Creation date.
- Modification date.
- PDF version.
- Page count.
- Page dimensions.
- Page orientation.
- Font inventory.
- Embedded font information.
- Document outline.
- Table of contents.
- Bookmarks.
- Nested bookmarks.
- Edit bookmarks.
- Delete bookmarks.
- Add bookmarks.
- Import or export outlines where supported.
- Page labels.
- Named destinations.
- Internal links.
- External links.
- Embedded attachments.
- Add attachments.
- Remove attachments.
- Extract attachments.
- View attachment metadata.
- Edit attachment descriptions where supported.
- Portfolio inspection.
- Optional content groups.
- Layer visibility.
- Layer management where supported.
- Document properties.
- Security properties.
- Form field inspection.
- Annotation inspection.

Maintain document structure whenever possible.

---

## CATEGORY 11 — VIEWER, READER AND ACCESSIBILITY

Create a high-quality reading experience inspired by Okular and PdfCraft.

### Reader modes

- Single-page mode.
- Continuous scrolling.
- Facing-page mode.
- Two-page spread.
- Fit page.
- Fit width.
- Custom zoom.
- Fullscreen.
- Presentation mode.
- Distraction-free mode.
- Dark mode.
- Light mode.
- Custom reading background.
- Page rotation.
- Thumbnail sidebar.
- Bookmark sidebar.
- Table-of-contents sidebar.
- Annotation sidebar.
- Attachment sidebar.

### Navigation

- Next page.
- Previous page.
- First page.
- Last page.
- Go to page number.
- Page history.
- Previous reading position.
- Recent documents.
- Recently opened locations.
- Document bookmarks.
- Search results navigation.
- Internal link navigation.
- Page labels navigation.

### Search and selection

- Search text.
- Case-sensitive search.
- Whole-word search.
- Highlight search matches.
- Next match.
- Previous match.
- Select text.
- Copy text.
- Copy selected region where supported.
- Text extraction.
- Multi-page text selection where supported.
- Search OCR text.
- Display search result count.

### Reader quality

- Fast initial rendering.
- Progressive rendering.
- Smooth scrolling.
- Page virtualization.
- Thumbnail caching.
- Large PDF handling.
- Memory-aware rendering.
- Background loading.
- Cancel ongoing rendering.
- Recovery after rendering errors.
- Correct handling of Unicode.
- Correct handling of Bengali text.
- Correct handling of RTL scripts.
- Correct handling of CJK text.
- Correct font fallback.
- Correct transparency rendering.
- Correct rotation.
- Correct crop boxes.

### Accessibility

Investigate:

- PDF tagged structure.
- Reading order.
- Document language.
- Accessible navigation.
- Keyboard operation.
- Screen-reader compatibility.
- Text contrast.
- Accessible annotations.
- PDF/UA validation.
- Accessibility issue reports.

A validator must not be advertised as an automatic accessibility repair engine unless it genuinely repairs the relevant issues.

---

## CATEGORY 12 — AUTOMATION, BATCH PROCESSING, WORKFLOWS, API AND AI

### Batch processing

- Process multiple PDFs.
- Apply one operation to multiple PDFs.
- Apply a predefined workflow to multiple files.
- Queue processing jobs.
- Pause jobs where supported.
- Cancel jobs.
- Retry failed jobs.
- Display per-file results.
- Export processed files.
- Download results together.
- Generate ZIP archives.
- Maintain job history.
- Record processing errors.

### Workflow editor

Create a visual or structured workflow system.

Support chains such as:

```text
Input PDF
    ↓
OCR
    ↓
Remove blank pages
    ↓
Normalize page size
    ↓
Add page numbers
    ↓
Compress
    ↓
Apply watermark
    ↓
Save output
```

Other example workflows:

```text
Merge → Reorder → Add Bookmarks → Compress → Save
```

```text
Scan → Deskew → Denoise → OCR → Searchable PDF
```

```text
Split → Rename → Extract Metadata → ZIP
```

```text
Protect → Sanitize → Validate → Export
```

Workflow requirements:

- Add nodes.
- Remove nodes.
- Connect nodes.
- Reorder operations.
- Configure operations.
- Validate inputs.
- Validate output types.
- Save workflows.
- Edit workflows.
- Duplicate workflows.
- Run workflows.
- Cancel workflows.
- Display execution progress.
- Display operation errors.
- Retry failed steps.
- Store workflow templates.
- Support batch execution.

Do not run irreversible steps without an explicit, clearly configured policy.

### Automation interfaces

Investigate:

- Internal API.
- REST API.
- CLI.
- JSON-based workflows.
- Scheduled processing, if the platform supports it.
- MCP integration, only where appropriate.
- Integration with other applications.
- Accessibility-based application automation, only if the platform genuinely supports it.

### Optional AI functionality

Any AI-based features must be optional.

Investigate possibilities such as:

- Document summarization.
- Document classification.
- Table extraction.
- Structured data extraction.
- OCR correction suggestions.
- Natural-language document search.
- Document question answering.

AI features must not silently send full documents to external services.

Prefer local processing or clearly consented external processing.

Keep AI functionality separate from essential PDF processing. A missing AI model must not break the reader, editing tools, conversion, or page organization.

---

# PART 6 — UNIFIED TECHNICAL ARCHITECTURE

Do not implement hundreds of unrelated tool components.

Create a unified PDF platform architecture.

The following is a logical architecture, not a demand to replace Swadhyay's existing stack.

## 6.1 Recommended logical layers

```text
SWADHYAY APPLICATION
        |
        v
PDF USER INTERFACE
        |
        v
PDF CAPABILITY REGISTRY
        |
        v
PDF OPERATION ORCHESTRATOR
        |
        +----------------------+
        |                      |
        v                      v
PDF VIEWER ENGINE       PDF JOB SYSTEM
                               |
                               v
                       ENGINE ADAPTER LAYER
                               |
               +---------------+----------------+
               |               |                |
               v               v                v
          LOCAL ENGINE     OPTIONAL ENGINE    EXTERNAL PROCESS
               |               |                |
               v               v                v
         PDF OPERATIONS   OCR / CONVERSION   ISOLATED SERVICE
               |
               v
         DOCUMENT VALIDATOR
               |
               v
         OUTPUT / PREVIEW
               |
               v
        USER DOWNLOAD / SAVE
```

## 6.2 PDF engine abstraction

Create a common interface around the actual engines selected after the audit.

An abstract interface may look like:

```typescript
interface PdfEngine {
  id: string;

  capabilities(): Promise<CapabilityDefinition[]>;

  inspect(input: PdfInput): Promise<PdfInspectionResult>;

  execute(
    operation: PdfOperation,
    input: PdfInput,
    options: PdfOperationOptions,
    context: PdfExecutionContext
  ): Promise<PdfOperationResult>;

  validate(
    output: PdfOutput
  ): Promise<PdfValidationResult>;

  cancel(
    jobId: string
  ): Promise<void>;
}
```

Adapt this example to the actual programming language and architecture of Swadhyay. Do not create TypeScript interfaces in a non-TypeScript project merely to imitate this example.

The architecture must make it possible to use more than one engine without coupling the UI to a particular engine.

## 6.3 Engine selection

Do not force one engine to perform every task.

Choose engines according to:

- Feature support.
- License compatibility.
- Processing reliability.
- Output quality.
- Platform compatibility.
- Memory consumption.
- Speed.
- Offline capability.
- Security.
- Maintenance status.
- Test coverage.

For example, page organization, OCR, rendering, document editing, format conversion, and digital signatures may need different engines.

Avoid duplicate engines where they provide no meaningful benefit.

## 6.4 Engine fallback

Where multiple compatible engines can perform the same task:

1. Select the preferred engine.
2. Validate input compatibility.
3. Execute the operation.
4. Validate the result.
5. Attempt a fallback only when safe.
6. Explain which engine generated the result.

Do not silently switch engines if the fallback changes document fidelity or security characteristics.

## 6.5 Document job model

Each PDF operation should have a job record containing:

```text
job_id
operation_id
input_file_ids
output_file_ids
engine_id
status
progress
started_at
finished_at
cancel_requested
error_code
error_message
warnings
processing_options
validation_result
```

Support:

- Queuing.
- Progress.
- Cancellation.
- Failure.
- Retry where safe.
- Output validation.
- Output cleanup.
- Job history.
- Resource limits.

Do not persist document contents or passwords inside ordinary job logs.

## 6.6 Operation transaction model

For editing and irreversible processing:

- Never overwrite the original automatically.
- Prefer generating a new output file.
- Maintain a clear original/output relationship.
- Provide preview before committing where possible.
- Support undo/redo for interactive editing.
- Use atomic writes where supported.
- Detect incomplete saves.
- Verify output before marking success.
- Preserve recovery information where technically feasible.

---

# PART 7 — UNIFIED USER INTERFACE

The user should experience Swadhyay as one cohesive PDF application.

Do not reproduce the UI of every upstream project.

Use Swadhyay's existing design system where possible.

## 7.1 Main application structure

Design an interface with the following logical areas:

### A. PDF Home

- Open PDF.
- Import files.
- Drag and drop files.
- Recent documents.
- Recent operations.
- Saved workflows.
- Favourite tools.
- Common actions.
- Processing jobs.
- Help and settings.

### B. PDF Reader

- Document viewport.
- Page navigation.
- Thumbnails.
- Bookmarks.
- Search.
- Annotations.
- Reading modes.
- Metadata.
- Attachments.
- Page information.

### C. PDF Tools

Organize the tool catalogue by the twelve functional categories defined in this prompt.

### D. Workflow Centre

- Saved workflows.
- Workflow templates.
- New workflow.
- Batch jobs.
- Job history.
- Failed jobs.

### E. Settings

- Default output location.
- Default conversion quality.
- Default compression.
- Default OCR languages.
- Engine configuration.
- Offline mode.
- Network permissions.
- Privacy settings.
- Temporary file management.
- Cache management.
- Accessibility settings.

## 7.2 Tool discovery

Provide:

- Search tools.
- Filter by category.
- Recently used.
- Favourites.
- Recommended actions.
- Context-sensitive actions.
- Clear descriptions.
- Required input information.
- Output information.
- Dependency requirements.
- Support status.

Each tool card must show whether it is fully implemented, experimental, unavailable, or dependent on an external engine.

## 7.3 Context-aware PDF toolbar

When a document is open, provide relevant actions such as:

- Edit.
- Annotate.
- Organize pages.
- Convert.
- OCR.
- Compress.
- Protect.
- Sign.
- Inspect metadata.
- Extract content.

Only show actions that are actually available for that document and platform.

## 7.4 Responsive interface

Support all screen sizes relevant to Swadhyay.

On smaller displays:

- Avoid overcrowded toolbars.
- Use compact navigation.
- Make page thumbnails accessible.
- Provide touch-friendly controls.
- Avoid hover-only interactions.
- Support pinch-to-zoom where the platform allows it.
- Ensure tool dialogs fit the screen.

Do not reduce document functionality merely to make the mobile UI look simpler.

## 7.5 Interaction standards

Every action must provide appropriate:

- Input validation.
- Progress information.
- Error feedback.
- Success information.
- Output preview.
- Download/save behaviour.
- Confirmation for irreversible operations.

---

# PART 8 — PERFORMANCE AND LARGE DOCUMENTS

PDF processing must be designed for realistic document sizes.

Investigate:

- Documents with hundreds or thousands of pages.
- Very high-resolution scanned documents.
- PDFs containing many embedded images.
- PDFs with embedded fonts.
- PDFs with complex transparency.
- Large attachments.
- Large vector drawings.
- Encrypted documents.
- Damaged documents.

Implement where appropriate:

- Lazy page rendering.
- Virtualized thumbnails.
- Background processing.
- Worker threads.
- WASM isolation.
- Streaming reads and writes.
- Memory limits.
- File-size limits.
- Page-count limits.
- Cancellation.
- Progress reporting.
- Cache eviction.
- Temporary file cleanup.
- Safe concurrent job limits.

Never load every page at full resolution into memory simply to show a document.

Do not freeze the main UI thread during OCR, conversion, or compression.

Use performance benchmarks with realistic sample documents.

---

# PART 9 — SECURITY REQUIREMENTS

Treat every incoming PDF and imported file as untrusted input.

Implement or investigate:

1. File-type validation.
2. MIME validation.
3. File signature validation.
4. Filename sanitization.
5. Path traversal prevention.
6. Temporary-directory isolation.
7. Safe extraction of attachments.
8. Archive/decompression limits.
9. Memory limits.
10. CPU/time limits.
11. Protection against malformed PDF structures.
12. Restricted external network access.
13. PDF JavaScript handling.
14. External-link handling.
15. Password protection for confidential files.
16. Secure temporary-file cleanup.
17. Safe dependency management.
18. Dependency vulnerability scanning.
19. Engine isolation.
20. Error-message sanitization.

If a third-party engine processes untrusted files, investigate whether it can run in a restricted process, worker, container, or sandbox.

Do not execute embedded PDF JavaScript automatically.

Do not follow external links automatically.

Do not allow a malicious PDF to create arbitrary files or access the application's private directories.

---

# PART 10 — TESTING AND QUALITY ASSURANCE

A tool is not finished merely because it works with one simple PDF.

Build a comprehensive test corpus.

## 10.1 Test document types

Prepare or create legally usable test PDFs covering:

- Single-page PDF.
- Multi-page PDF.
- Large PDF.
- Image-only PDF.
- Text-based PDF.
- Mixed text and images.
- Password-protected PDF.
- Encrypted PDF.
- Damaged PDF.
- PDF with bookmarks.
- PDF with annotations.
- PDF with forms.
- PDF with attachments.
- PDF with digital signatures.
- PDF with embedded fonts.
- PDF with transparency.
- PDF with hyperlinks.
- PDF with tables.
- PDF with large images.
- PDF containing Bengali text.
- PDF containing English and Bengali text.
- PDF with RTL text.
- PDF with rotated pages.
- PDF with mixed page sizes.
- PDF with optional content groups.
- PDF with complex layouts.

Use only test materials that the project is allowed to store and distribute.

## 10.2 Operation-level tests

Every implemented capability must have:

- Valid-input test.
- Invalid-input test.
- Boundary test.
- Failure test.
- Output validation test.
- Relevant metadata preservation test.
- Relevant security test.
- Large-input test where appropriate.
- Platform compatibility test.

## 10.3 Round-trip tests

Where possible:

```text
Input PDF
   ↓
Perform operation
   ↓
Generate output
   ↓
Open output
   ↓
Extract text
   ↓
Inspect metadata
   ↓
Verify page count
   ↓
Validate PDF structure
```

For conversion features, perform format-specific validation.

For annotation features, verify that annotations remain after reopening.

For page operations, verify page count, page order, and preserved structure.

For encryption features, verify that the output actually requires the configured password.

For redaction, verify that the removed information cannot be extracted from the resulting PDF.

For digital signatures, perform real cryptographic validation.

## 10.4 Visual regression

Create representative golden PDFs and compare rendered output.

Test:

- Page alignment.
- Clipping.
- Font rendering.
- Transparency.
- Image placement.
- Colour preservation.
- Rotation.
- Page dimensions.
- Text positioning.
- RTL rendering.
- Unicode rendering.

Tolerate minor antialiasing variations where appropriate, but do not ignore real rendering errors.

## 10.5 Acceptance criteria

An individual feature is complete only when:

1. The UI is connected to a real backend operation.
2. The operation accepts valid inputs.
3. The operation validates configuration.
4. The operation produces an actual output.
5. The output opens in a PDF reader.
6. The output passes relevant structural validation.
7. Error conditions are handled.
8. User data is protected.
9. Automated tests pass.
10. Documentation reflects actual behaviour.

---

# PART 11 — DOCUMENTATION AND DEVELOPER EXPERIENCE

Create or maintain:

```text
docs/pdf-platform/
    architecture.md
    implementation-roadmap.md
    capability-inventory.md
    capability-inventory.csv
    capability-registry.json
    source-feature-mapping.csv
    engine-selection.md
    performance.md
    security.md
    testing.md
    known-limitations.md

    licensing/
        source-license-matrix.md
        THIRD_PARTY_NOTICES.md
        source-provenance.csv
        SBOM.md

    user-guide/
        getting-started.md
        reader.md
        editing.md
        page-organization.md
        annotations.md
        forms.md
        security.md
        signatures.md
        OCR.md
        conversion.md
        workflows.md
```

The documentation must explain:

- What each feature does.
- What engine performs it.
- Whether it works offline.
- Whether an optional dependency is necessary.
- Which formats are supported.
- Which options may reduce document fidelity.
- Which structures are preserved.
- Known limitations.
- Relevant source attribution.

Do not document a planned feature as if it already exists.

---

# PART 12 — IMPLEMENTATION ROADMAP

Implement the platform in carefully controlled milestones.

Do not attempt to implement every capability in one enormous change.

Each milestone must leave Swadhyay in a buildable and testable condition.

## MILESTONE 0 — PROJECT AUDIT AND BASELINE

Tasks:

- Inspect the existing repository.
- Identify the application architecture.
- Establish the build and test baseline.
- Check existing PDF features.
- Record the current state.
- Identify project constraints.
- Audit all seven repositories.
- Inspect licences.
- Create source inventory.
- Create deduplicated capability inventory.
- Identify blocked features.
- Create architecture proposal.

Deliverables:

- Audit report.
- License report.
- Source mapping.
- Capability registry.
- Implementation roadmap.

Do not begin risky code reuse before the license review.

## MILESTONE 1 — PDF CORE AND FILE LIFECYCLE

Implement:

- Unified file input.
- File validation.
- File handling.
- PDF inspection.
- Basic processing interface.
- Engine adapter architecture.
- Job model.
- Progress.
- Cancellation.
- Output management.
- Validation.
- Error reporting.

Verify that existing Swadhyay PDF features continue working.

## MILESTONE 2 — VIEWER AND NAVIGATION

Implement:

- Reliable PDF rendering.
- Page navigation.
- Zoom.
- Scroll modes.
- Thumbnails.
- Bookmarks.
- Search.
- Text selection.
- Copy text.
- Fullscreen.
- Reading position.
- Dark/light modes.
- Large-document performance.

Pay particular attention to Unicode and Bengali text.

## MILESTONE 3 — PAGE ORGANIZATION

Implement:

- Merge.
- Split.
- Extract.
- Delete.
- Insert.
- Reorder.
- Duplicate.
- Rotate.
- Reverse.
- Alternate mixing.
- Page-size adjustment.
- Crop.
- N-up.
- Booklet.
- Page labels.
- Page numbering.
- Bates numbering.

Add PDFsam-inspired page-range controls and a visual page organizer.

## MILESTONE 4 — ANNOTATION AND REVIEW

Implement:

- Highlight.
- Underline.
- Strikeout.
- Notes.
- Freehand.
- Shapes.
- Stamps.
- Comments.
- Annotation editing.
- Annotation persistence.
- Undo and redo.

Add save/reopen tests.

## MILESTONE 5 — CONTENT EDITING AND FORMS

Implement:

- Add text.
- Add images.
- Add shapes.
- Headers.
- Footers.
- Watermarks.
- Backgrounds.
- Overlay.
- Form inspection.
- Form filling.
- Form creation where supported.
- Form flattening.
- Form validation.

Clearly distinguish content modification from overlay-based editing.

## MILESTONE 6 — CONVERSION

Implement conversion engines and UI for the highest-value supported formats.

Prioritize:

- Images to PDF.
- Office formats to PDF.
- PDF to images.
- PDF to text.
- PDF to Markdown.
- PDF to DOCX.
- PDF to CSV/XLSX extraction.
- PDF to HTML.
- PDF/A conversion.

Add format-specific validation.

## MILESTONE 7 — OCR

Implement:

- OCR pipeline.
- Language selection.
- Searchable PDF creation.
- Deskew.
- Denoise.
- Orientation correction.
- OCR text extraction.
- OCR result preview.
- Bengali and English language testing.

## MILESTONE 8 — SECURITY AND SIGNATURES

Implement:

- Password protection.
- Encryption inspection.
- Permission settings.
- Authorized decryption.
- Sanitization.
- Metadata removal.
- Genuine redaction.
- Signature placement.
- Certificate signing.
- Signature verification.

This milestone requires dedicated security tests.

## MILESTONE 9 — OPTIMIZATION AND REPAIR

Implement:

- Compression.
- Image optimization.
- Linearization.
- Structural validation.
- Repair capabilities.
- Page normalization.
- Blank-page detection.
- PDF/A support.
- Optimization comparison.

## MILESTONE 10 — DOCUMENT STRUCTURE AND ADVANCED READING

Implement:

- Metadata editing.
- Bookmarks.
- Table of contents.
- Attachments.
- Optional content groups.
- Font inspection.
- Layer inspection.
- Accessibility analysis.
- PDF/UA checks where supported.
- Presentation mode.

## MILESTONE 11 — WORKFLOWS AND BATCH PROCESSING

Implement:

- Tool pipeline.
- Workflow editor.
- Saved templates.
- Batch jobs.
- Job queue.
- Retry and cancellation.
- ZIP output.
- Automation interface.
- API documentation.

## MILESTONE 12 — FINAL QA AND RELEASE PREPARATION

Complete:

- Full regression suite.
- Security audit.
- Dependency audit.
- License audit.
- Performance benchmarks.
- Mobile/responsive verification.
- Accessibility review.
- Documentation.
- Third-party notices.
- Release checklist.

Do not label the application production-ready until the critical checks have passed.

---

# PART 13 — DEFINITION OF DONE

The Swadhyay PDF platform will be considered complete only when the following conditions are met.

## Functional completeness

- Every advertised tool maps to a real operation.
- Every operation has a defined input and output.
- Duplicate capabilities are consolidated appropriately.
- Platform-specific limitations are clearly identified.
- Features marked completed have tests.
- No placeholder functionality is falsely advertised.

## Architectural completeness

- The PDF interface is not tightly coupled to one processing engine.
- Tool registration is centralized.
- The processing pipeline is consistent.
- Errors are handled uniformly.
- Jobs can be monitored.
- Outputs are validated.
- Engine dependencies are documented.

## User experience

- The PDF reader and tools feel like one application.
- The interface is responsive.
- Navigation is intuitive.
- Tool discovery is effective.
- Long-running jobs do not freeze the UI.
- Destructive operations have appropriate warnings.
- The user understands the output and its limitations.

## Privacy and security

- Documents are not uploaded without informed consent.
- Temporary files are managed safely.
- Passwords and keys are not logged.
- Redaction is genuine.
- Cryptographic signatures are correctly distinguished from visual signatures.
- Untrusted files are processed with appropriate resource restrictions.

## Legal compliance

- Every reused code component has an identified source and license.
- Third-party assets are accounted for.
- Required notices are preserved.
- Copyleft obligations have been reviewed.
- Blocked source components have not been silently copied.
- Dependency licenses are documented.

## Quality

- Existing Swadhyay features still work.
- Automated tests pass.
- Critical errors are fixed.
- PDF output is validated.
- Performance is measured.
- Known limitations are documented.

---

# PART 14 — HOW YOU MUST WORK

Follow this development protocol strictly.

### Step 1: Inspect before editing

First inspect the existing project.

Do not immediately start generating files or replacing the application's architecture.

### Step 2: Produce the technical assessment

Create a factual assessment of:

- Existing stack.
- Existing PDF architecture.
- Reusable current modules.
- Missing features.
- Upstream source compatibility.
- License restrictions.
- Engineering risks.
- Recommended architecture.

### Step 3: Build the canonical inventory

Map all previously identified capability entries to the actual upstream documentation and implementation.

Deduplicate the list.

For each capability, record the upstream source, evidence, license, engine requirements, implementation status, and whether it is suitable for Swadhyay.

Do not invent source support.

### Step 4: Implement the foundation

Build the core architecture and verify the existing application remains functional.

### Step 5: Implement in milestones

Implement complete features in small, reviewable changes.

Each change must include:

- Source changes.
- Tests.
- Error handling.
- UI integration.
- Documentation.
- License attribution where necessary.

### Step 6: Verify actual operation

Run the relevant build, type checks, unit tests, integration tests, and application tests.

When a test fails:

1. Identify the cause.
2. Fix the underlying problem.
3. Rerun the relevant test.
4. Check for regressions.

Do not suppress errors simply to get a green build.

### Step 7: Report accurately

Maintain an implementation report showing:

| Metric | Required reporting |
|---|---|
| Capability entries audited | Actual count |
| Duplicate entries consolidated | Actual count |
| Unique operations identified | Evidence-based count |
| Capabilities implemented | Actual count |
| Capabilities tested | Actual count |
| Capabilities verified | Actual count |
| License-blocked capabilities | Actual count |
| Platform-limited capabilities | Actual count |
| Known defects | Actual count |
| Remaining work | Actual count |

Do not claim that all 360 entries have been integrated merely because 360 registry rows exist.

---

# PART 15 — FINAL INSTRUCTIONS

Your objective is to make Swadhyay a genuinely capable, reliable, privacy-conscious, maintainable PDF platform.

Prioritize:

1. Correct document processing.
2. Data integrity.
3. Security.
4. License compliance.
5. Performance.
6. Consistent user experience.
7. Maintainability.
8. Broad capability coverage.

Do not sacrifice document integrity to increase the feature count.

Do not sacrifice security to simplify the architecture.

Do not copy entire applications when a smaller, well-defined integration is sufficient.

Do not introduce unnecessary dependencies.

Do not create multiple PDF processing systems that conflict with each other.

Do not silently change the existing Swadhyay product.

Do not fabricate completed features.

**The final outcome must be a single unified Swadhyay PDF platform, powered by carefully selected and legally compatible open-source technology, with reliable implementations of the audited PDF capabilities.**

Begin with **Milestone 0: Existing Project Audit and Upstream Source Audit**. Read the actual repository, establish the baseline, create the source and licensing reports, and then proceed through the implementation milestones without breaking existing functionality.

The work is not complete when the UI looks finished. It is complete when the operations work, the resulting PDFs are valid, the application remains reliable, and all relevant tests pass.
