# Dockyard Reader Engine Migration State

```yaml
migration: dockyard_reader_core
scope: free_pdf_reader_only
updated_at: 2026-12-27
git_repo_present: false
commit_sha: NOT_AVAILABLE
zero_kotlin_pdf_fallback: true
backend_is_pure_rust: false
native_backend_ready: false
pdfium_bundled: false
```

## 1. Environment Blockers (Verified)
- **No `.git` directory**: cannot commit, push, or report a live Git commit SHA.
- **No Rust toolchain**: `rustc`, `cargo`, `cargo-ndk` not installed in container.
- **No Java / Android toolchain**: `java`, `javac`, `gradle`, `ANDROID_HOME`, `ANDROID_SDK_ROOT`, `NDK_HOME` unavailable/unset.
- **No `libpdfium.so` binaries**: PDFium (`BSD-3-Clause`, native C++) not downloaded/bundled; `pdfium-render` not yet pinned.
- **Available tools**: `node v22.24.0`, `npm`.

## 2. Database Migration & Preserved Data
- `core.db` and `ramayana_core.db`: **UNTOUCHED** (read-only scripture databases preserved).
- `swadhyay_core`: **UNTOUCHED** (preserved in workspace and build scripts).
- `artefact_library.db` (`ArtefactLibraryStore.kt`): **Non-destructive v1 → v2 transactional migration** using `ensureColumn` adding 9 SAF/progress columns to `documents` and creating `annotation_sidecars` table without dropping legacy rows or files.

## 3. Files Added
- **Rust (`rust/dockyard_reader_core/`)**:
  - `Cargo.toml`, `src/bin/uniffi_bindgen.rs`, `src/error.rs`, `src/models.rs`, `src/engine.rs`, `src/lib.rs`
  - `src/security/{mod,limits,sanitization}.rs`
  - `src/storage/{mod,fingerprint,save}.rs`
  - `src/render/{mod,cache,page,thumbnail}.rs`
  - `src/text/{mod,extract,search,selection,liquid_mode}.rs`
  - `src/session/{mod,progress,bookmarks}.rs`
  - `src/document/{mod,open,page,outline,annotations,forms,signature}.rs`
  - `src/backend/{mod,pdfium}.rs`
  - `tests/{safety_tests,search_tests,render_tests,annotation_forms_session_tests}.rs`
- **Android**:
  - `app/src/main/java/com/kyronix/swadhyaa/data/nativebridge/DockyardReaderBridge.kt`
- **Docs**:
  - `docs/migrations/DOCKYARD_READER_MIGRATION_STATE.md`

## 4. Files Modified
- `rust/Cargo.toml` — added `dockyard_reader_core` workspace member.
- `rust/build_android.sh` — workspace fmt/clippy/test, dual UniFFI Kotlin binding generation (`swadhyay_core` + `dockyard_reader_core`), dual `.so` cross-compile, optional `libpdfium.so` + 16 KB ELF LOAD alignment check.
- `.github/workflows/android.yml` — updated Rust cache key, removed `tessdata_best`/`sRGB.icc` and GNU LibreDWG fetch steps, verified `libdockyard_reader_core.so` across `arm64-v8a`, `armeabi-v7a`, `x86_64` + 16 KB alignment printout.
- `.github/workflows/release.yml` — updated Rust cache key and verified `libdockyard_reader_core.so` for `arm64-v8a` & `armeabi-v7a`.
- `app/build.gradle.kts` — removed `externalNativeBuild { cmake ... }`, `pdfbox-android`, ML Kit, BouncyCastle, ZXing, `tesseract4android`; retained `jna:5.14.0`, Room, OkHttp, Drive/Credentials, WorkManager, WebKit, Material, Media, signing configs, `applicationId`, `namespace`.
- `app/src/main/AndroidManifest.xml` — removed `ArtefactPdfToolsActivity` and `DockyardActivity`; added `ACTION_SEND` `application/pdf` filter on `ArtefactQuickPreviewActivity`.
- `app/src/main/java/com/kyronix/swadhyaa/SwadhyayApp.kt` — removed `PDFBoxResourceLoader.init` and `DockyardOcrEngine.ensureTessDataCopied`.
- `app/src/main/java/com/kyronix/swadhyaa/data/artefact/ArtefactModels.kt` — added `ArtefactSourceType` and optional SAF/progress fields.
- `app/src/main/java/com/kyronix/swadhyaa/data/artefact/ArtefactEnvironment.kt` — removed PDFBox render fallback, kept regenerable cover cache + reader prefs.
- `app/src/main/java/com/kyronix/swadhyaa/data/artefact/ArtefactLibraryStore.kt` — v1→v2 migration, SAF URI grant registry, offline copy, sidecar table, removed `ArtefactPdfEngine` calls.
- `app/src/main/java/com/kyronix/swadhyaa/presentation/artefact/ArtefactPdfReaderActivity.kt` — focused free-reader UI over `DockyardReaderBridge`.
- `app/src/main/java/com/kyronix/swadhyaa/presentation/artefact/ArtefactQuickPreviewActivity.kt` — header check + SAF URI registration without silent copy.
- `app/src/main/java/com/kyronix/swadhyaa/presentation/artefact/ArtefactDocReaderActivity.kt` — removed PDF export; plain text read directly.
- `app/src/main/java/com/kyronix/swadhyaa/presentation/artefact/ArtefactDeskActivity.kt` — removed PDF exports; kept non-PDF notes/todos/voice/photo.
- `app/src/main/java/com/kyronix/swadhyaa/presentation/library/LibraryActivity.kt` — focused SAF Reader Library (`Recent`, `Starred`, `On device`, `Cloud / Providers`, `Open Books`).
- `app/src/main/java/com/kyronix/swadhyaa/presentation/shell/ShellActivity.kt` — removed `DockyardActivity` & `ArtefactPdfToolsActivity` navigation.
- `src/App.tsx` — removed `Create PDF`, `Edit PDF`, `Combine`, fake `Compress`, `PDF Spaces`, `Tools`, and `Create` tab; focused on `Library`, `World Books`, `Study Desk`, and honest engine status note.
- `src/tests/engines.test.ts` — removed tests importing deleted `pdfPlatformCore` and `dockyardCatalog`.
- `docs/pdf-platform/capability-registry.json`, `docs/pdf-platform/architecture.md`, `docs/pdf-platform/licensing/source-license-matrix.md`, `DEPENDENCY_LICENSE_REPORT.md`.

## 5. Files Deleted
- **Android**:
  - `app/src/main/java/com/kyronix/swadhyaa/presentation/artefact/ArtefactPdfToolsActivity.kt`
  - `app/src/main/java/com/kyronix/swadhyaa/presentation/artefact/DockyardActivity.kt`
  - `app/src/main/java/com/kyronix/swadhyaa/data/artefact/DockyardOfficeCadPdfAEngine.kt`
  - `app/src/main/java/com/kyronix/swadhyaa/data/artefact/DockyardPdfTextEditorEngine.kt`
  - `app/src/main/java/com/kyronix/swadhyaa/data/artefact/DockyardOcrEngine.kt`
  - `app/src/main/java/com/kyronix/swadhyaa/data/artefact/DockyardCryptoAndQrEngine.kt`
  - `app/src/main/java/com/kyronix/swadhyaa/data/artefact/DockyardVectorEngine.kt`
  - `app/src/main/java/com/kyronix/swadhyaa/data/artefact/ArtefactPdfEngine.kt`
  - `app/src/main/cpp/dwg_bridge.c`
  - `app/src/main/cpp/CMakeLists.txt`
- **Web (unused competing PDF-tool-suite files)**:
  - `src/components/PdfToolsView.tsx`
  - `src/components/PdfReaderView.tsx`
  - `src/components/DockyardView.tsx`
  - `src/components/ScannerOcrView.tsx`
  - `src/components/WorkflowsView.tsx`
  - `src/engines/pdfPlatformCore.ts`
  - `src/engines/pdfPlatformBrowser.ts`
  - `src/engines/ocrEngine.ts`
  - `src/engines/workflowEngine.ts`
  - `src/data/dockyardCatalog.ts`
  - `src/types/pdfPlatform.ts`

## 6. Verification Matrix
| Check | Status | Notes |
|---|---|---|
| Android dead-reference audit (Node scan) | `PASS` | Zero remaining callers to deleted PDF tool/CAD/OCR engines or `dwg_bridge`. |
| Web dead-reference audit (Node scan) | `PASS` | Zero remaining imports of the 11 deleted web PDF-tool-suite files. |
| Web build & lint (`compile_applet` + `lint_applet`) | `PASS` | Vite build succeeded and `tsc --noEmit` exited 0 with zero errors. |
| `cargo fmt` / `cargo clippy` / `cargo test` | `BLOCKED` | No `rustc`/`cargo` in container. |
| UniFFI Kotlin binding codegen | `BLOCKED` | No Rust toolchain in container. |
| `libpdfium.so` linking & PDF rasterization | `BLOCKED` | `pdfium-render` not pinned; `libpdfium.so` not bundled. |
| Gradle unit tests & APK build (`:app:testDevDebugUnitTest`, `:app:assembleDevDebug`) | `BLOCKED` | No JDK/Gradle/Android SDK/NDK in container. |
| 16 KB ELF LOAD alignment check | `NOT RUN` | Requires built Android `.so` artifacts in CI. |

## 7. Known Limitations
- `src/engines/pdfEngine.ts` and `src/components/ReaderOverlay.tsx` / `src/components/Modals.tsx` retain some shared helpers/types because unrelated office/image/archive views still import `pdfEngine.ts` (preserved per scope rule).
- `DockyardReaderBridge` surfaces `BackendUnavailable` honestly at runtime until `libdockyard_reader_core.so` is compiled and `libpdfium.so` is linked.

## 8. Exact Next Task (in CI / Android+Rust environment)
1. Verify and pin a specific `pdfium-render` crate version in `rust/dockyard_reader_core/Cargo.toml` under feature `pdfium`.
2. Obtain/build audited `libpdfium.so` (`BSD-3-Clause`, native C++) for `arm64-v8a`, `armeabi-v7a`, and `x86_64` with **16 KB ELF LOAD segment alignment** and commit verified SHA-256 checksums.
3. Implement the `PdfiumBackend` trait methods behind `#[cfg(feature = "pdfium")]` in `rust/dockyard_reader_core/src/backend/pdfium.rs`.
4. Run `./rust/build_android.sh` and `./gradlew :app:testDevDebugUnitTest :app:assembleDevDebug`, then verify UniFFI Kotlin casing (`DocumentInfo`, `FormFieldKind`, `AnnotationKind`, `SaveStrategy`), unused imports, and 16 KB alignment in CI.
