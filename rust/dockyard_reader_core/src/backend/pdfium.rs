use std::path::Path;

use crate::backend::PdfBackend;
use crate::error::ReaderError;
use crate::models::{
    AnnotationRecord, BackendInfo, DocumentInfo, FormFieldRecord, OutlineNode, PageInfo, PageLink,
    ReaderLimits, RenderedBitmap, SaveResult, SignaturePlacement,
};

/// Isolated PDFium backend adapter boundary.
///
/// Architectural transparency:
/// - `dockyard_reader_core` domain logic (lifecycle, LRU cache, limits,
///   search, Liquid Mode reflow, annotation/form/signature validation, save
///   strategy) is written in Rust.
/// - PDFium itself is a native C++ PDF rendering library (BSD-3-Clause), NOT
///   a pure-Rust renderer.
/// - Until a verified `pdfium-render` crate version is pinned and audited
///   `libpdfium.so` binaries (16 KB ELF page-aligned, SHA-256 verified) are
///   bundled for `arm64-v8a`, `armeabi-v7a`, and `x86_64`, this adapter
///   fails explicitly with `ReaderError::BackendUnavailable` instead of
///   faking renders or falling back to Kotlin PDFBox.
pub struct PdfiumBackend;

impl PdfiumBackend {
    pub fn new() -> Self {
        Self
    }

    fn unavailable() -> ReaderError {
        ReaderError::BackendUnavailable {
            message: "PDFium native rendering backend (libpdfium.so + pinned pdfium-render crate) is not yet linked in this build. No Kotlin/PDFBox fallback is used.".to_string(),
        }
    }
}

impl Default for PdfiumBackend {
    fn default() -> Self {
        Self::new()
    }
}

impl PdfBackend for PdfiumBackend {
    fn info(&self) -> BackendInfo {
        BackendInfo {
            engine_name: "Dockyard Reader Engine".to_string(),
            engine_version: env!("CARGO_PKG_VERSION").to_string(),
            backend_id: if cfg!(feature = "pdfium") {
                "pdfium-native-cpp".to_string()
            } else {
                "pdfium-unlinked".to_string()
            },
            backend_is_pure_rust: false,
            native_backend_ready: false,
            notes: "Rust owns reader domain logic, cache, search, Liquid Mode reflow, annotations/form validation, and safe save coordination. Native PDFium (C++, BSD-3-Clause) must be pinned and packaged per ABI to enable pixel rendering.".to_string(),
        }
    }

    fn open_path(
        &self,
        _path: &Path,
        _password: Option<&str>,
        _limits: &ReaderLimits,
    ) -> Result<(u64, DocumentInfo), ReaderError> {
        Err(Self::unavailable())
    }

    fn close(&self, _backend_doc_id: u64) {}

    fn page_info(&self, _backend_doc_id: u64, _page_index: u32) -> Result<PageInfo, ReaderError> {
        Err(Self::unavailable())
    }

    fn render_page(
        &self,
        _backend_doc_id: u64,
        _page_index: u32,
        _target_width_px: u32,
        _target_height_px: u32,
        _rotation_degrees: i32,
    ) -> Result<RenderedBitmap, ReaderError> {
        Err(Self::unavailable())
    }

    fn get_outline(&self, _backend_doc_id: u64) -> Result<Vec<OutlineNode>, ReaderError> {
        Err(Self::unavailable())
    }

    fn get_links(
        &self,
        _backend_doc_id: u64,
        _page_index: u32,
    ) -> Result<Vec<PageLink>, ReaderError> {
        Err(Self::unavailable())
    }

    fn extract_page_text(
        &self,
        _backend_doc_id: u64,
        _page_index: u32,
    ) -> Result<String, ReaderError> {
        Err(Self::unavailable())
    }

    fn get_annotations(
        &self,
        _backend_doc_id: u64,
        _page_index: u32,
    ) -> Result<Vec<AnnotationRecord>, ReaderError> {
        Err(Self::unavailable())
    }

    fn add_annotation(
        &self,
        _backend_doc_id: u64,
        _record: &AnnotationRecord,
    ) -> Result<AnnotationRecord, ReaderError> {
        Err(Self::unavailable())
    }

    fn update_annotation(
        &self,
        _backend_doc_id: u64,
        _record: &AnnotationRecord,
    ) -> Result<AnnotationRecord, ReaderError> {
        Err(Self::unavailable())
    }

    fn delete_annotation(
        &self,
        _backend_doc_id: u64,
        _annotation_id: &str,
    ) -> Result<(), ReaderError> {
        Err(Self::unavailable())
    }

    fn get_form_fields(&self, _backend_doc_id: u64) -> Result<Vec<FormFieldRecord>, ReaderError> {
        Err(Self::unavailable())
    }

    fn set_form_field_value(
        &self,
        _backend_doc_id: u64,
        _field_name: &str,
        _value: &str,
        _checked: bool,
    ) -> Result<FormFieldRecord, ReaderError> {
        Err(Self::unavailable())
    }

    fn place_signature_appearance(
        &self,
        _backend_doc_id: u64,
        _placement: &SignaturePlacement,
        _png_bytes: &[u8],
    ) -> Result<(), ReaderError> {
        Err(Self::unavailable())
    }

    fn save_copy(
        &self,
        _backend_doc_id: u64,
        _dest_path: &Path,
    ) -> Result<SaveResult, ReaderError> {
        Err(Self::unavailable())
    }
}
