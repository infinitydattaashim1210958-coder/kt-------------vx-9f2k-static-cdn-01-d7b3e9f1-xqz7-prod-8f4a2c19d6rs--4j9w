pub mod pdfium;

use std::path::Path;

use crate::error::ReaderError;
use crate::models::{
    AnnotationRecord, BackendInfo, DocumentInfo, FormFieldRecord, OutlineNode, PageInfo, PageLink,
    ReaderLimits, RenderedBitmap, SaveResult, SignaturePlacement,
};

/// Isolated rendering backend trait so the PDFium adapter can be replaced in
/// the future without altering the UniFFI contract or reader domain logic.
pub trait PdfBackend: Send + Sync {
    fn info(&self) -> BackendInfo;

    fn open_path(
        &self,
        path: &Path,
        password: Option<&str>,
        limits: &ReaderLimits,
    ) -> Result<(u64, DocumentInfo), ReaderError>;

    fn close(&self, backend_doc_id: u64);

    fn page_info(&self, backend_doc_id: u64, page_index: u32) -> Result<PageInfo, ReaderError>;

    fn render_page(
        &self,
        backend_doc_id: u64,
        page_index: u32,
        target_width_px: u32,
        target_height_px: u32,
        rotation_degrees: i32,
    ) -> Result<RenderedBitmap, ReaderError>;

    fn get_outline(&self, backend_doc_id: u64) -> Result<Vec<OutlineNode>, ReaderError>;

    fn get_links(&self, backend_doc_id: u64, page_index: u32)
        -> Result<Vec<PageLink>, ReaderError>;

    fn extract_page_text(
        &self,
        backend_doc_id: u64,
        page_index: u32,
    ) -> Result<String, ReaderError>;

    fn get_annotations(
        &self,
        backend_doc_id: u64,
        page_index: u32,
    ) -> Result<Vec<AnnotationRecord>, ReaderError>;

    fn add_annotation(
        &self,
        backend_doc_id: u64,
        record: &AnnotationRecord,
    ) -> Result<AnnotationRecord, ReaderError>;

    fn update_annotation(
        &self,
        backend_doc_id: u64,
        record: &AnnotationRecord,
    ) -> Result<AnnotationRecord, ReaderError>;

    fn delete_annotation(
        &self,
        backend_doc_id: u64,
        annotation_id: &str,
    ) -> Result<(), ReaderError>;

    fn get_form_fields(&self, backend_doc_id: u64) -> Result<Vec<FormFieldRecord>, ReaderError>;

    fn set_form_field_value(
        &self,
        backend_doc_id: u64,
        field_name: &str,
        value: &str,
        checked: bool,
    ) -> Result<FormFieldRecord, ReaderError>;

    fn place_signature_appearance(
        &self,
        backend_doc_id: u64,
        placement: &SignaturePlacement,
        png_bytes: &[u8],
    ) -> Result<(), ReaderError>;

    fn save_copy(&self, backend_doc_id: u64, dest_path: &Path) -> Result<SaveResult, ReaderError>;
}
