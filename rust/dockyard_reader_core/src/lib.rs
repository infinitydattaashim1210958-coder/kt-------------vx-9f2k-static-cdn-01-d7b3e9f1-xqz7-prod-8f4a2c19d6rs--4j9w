pub mod backend;
pub mod document;
pub mod engine;
pub mod error;
pub mod models;
pub mod render;
pub mod security;
pub mod session;
pub mod storage;
pub mod text;

use std::path::PathBuf;
use std::sync::Arc;

use backend::pdfium::PdfiumBackend;
use engine::ReaderEngineState;
use error::ReaderError;
use models::{
    AnnotationRecord, BackendInfo, BookmarkRecord, DocumentInfo, FormFieldRecord, LiquidDocument,
    OutlineNode, PageInfo, PageLink, ReaderCapability, ReaderLimits, ReadingProgress,
    RenderedBitmap, SaveDecision, SaveResult, SearchHit, SearchOptions, SignaturePlacement,
};

uniffi::setup_scaffolding!();

#[derive(uniffi::Object)]
pub struct DockyardReaderEngine {
    state: ReaderEngineState,
}

#[uniffi::export]
impl DockyardReaderEngine {
    #[uniffi::constructor]
    pub fn new(limits: Option<ReaderLimits>) -> Self {
        let backend = Arc::new(PdfiumBackend::new());
        Self {
            state: ReaderEngineState::new(backend, limits.unwrap_or_default()),
        }
    }

    pub fn backend_info(&self) -> BackendInfo {
        self.state.backend_info()
    }

    pub fn capabilities(&self) -> Vec<ReaderCapability> {
        self.state.capabilities()
    }

    pub fn open_document_from_path(
        &self,
        path: String,
        password: Option<String>,
    ) -> Result<DocumentInfo, ReaderError> {
        self.state
            .open_document_from_path(&PathBuf::from(path), password.as_deref())
    }

    pub fn cancel_pending(&self, handle: u64) {
        self.state.cancel_pending(handle);
    }

    pub fn close_document(&self, handle: u64) -> Result<(), ReaderError> {
        self.state.close_document(handle)
    }

    pub fn get_document_info(&self, handle: u64) -> Result<DocumentInfo, ReaderError> {
        self.state.get_document_info(handle)
    }

    pub fn get_page_info(&self, handle: u64, page_index: u32) -> Result<PageInfo, ReaderError> {
        self.state.get_page_info(handle, page_index)
    }

    pub fn render_page(
        &self,
        handle: u64,
        page_index: u32,
        target_width_px: u32,
        target_height_px: u32,
        rotation_degrees: i32,
    ) -> Result<RenderedBitmap, ReaderError> {
        self.state.render_page(
            handle,
            page_index,
            target_width_px,
            target_height_px,
            rotation_degrees,
        )
    }

    pub fn render_thumbnail(
        &self,
        handle: u64,
        page_index: u32,
        max_edge_px: u32,
        rotation_degrees: i32,
    ) -> Result<RenderedBitmap, ReaderError> {
        self.state
            .render_thumbnail(handle, page_index, max_edge_px, rotation_degrees)
    }

    pub fn get_outline(&self, handle: u64) -> Result<Vec<OutlineNode>, ReaderError> {
        self.state.get_outline(handle)
    }

    pub fn get_links(&self, handle: u64, page_index: u32) -> Result<Vec<PageLink>, ReaderError> {
        self.state.get_links(handle, page_index)
    }

    pub fn extract_page_text(&self, handle: u64, page_index: u32) -> Result<String, ReaderError> {
        self.state.extract_page_text(handle, page_index)
    }

    pub fn search_document(
        &self,
        handle: u64,
        query: String,
        options: SearchOptions,
    ) -> Result<Vec<SearchHit>, ReaderError> {
        self.state.search_document(handle, &query, &options)
    }

    pub fn build_liquid_mode(&self, handle: u64) -> Result<LiquidDocument, ReaderError> {
        self.state.build_liquid_mode(handle)
    }

    pub fn get_existing_annotations(
        &self,
        handle: u64,
        page_index: u32,
    ) -> Result<Vec<AnnotationRecord>, ReaderError> {
        self.state.get_existing_annotations(handle, page_index)
    }

    pub fn add_annotation(
        &self,
        handle: u64,
        record: AnnotationRecord,
    ) -> Result<AnnotationRecord, ReaderError> {
        self.state.add_annotation(handle, record)
    }

    pub fn update_annotation(
        &self,
        handle: u64,
        record: AnnotationRecord,
    ) -> Result<AnnotationRecord, ReaderError> {
        self.state.update_annotation(handle, record)
    }

    pub fn delete_annotation(&self, handle: u64, annotation_id: String) -> Result<(), ReaderError> {
        self.state.delete_annotation(handle, &annotation_id)
    }

    pub fn get_form_fields(&self, handle: u64) -> Result<Vec<FormFieldRecord>, ReaderError> {
        self.state.get_form_fields(handle)
    }

    pub fn set_form_field_value(
        &self,
        handle: u64,
        field_name: String,
        value: String,
        checked: bool,
    ) -> Result<FormFieldRecord, ReaderError> {
        self.state
            .set_form_field_value(handle, &field_name, &value, checked)
    }

    pub fn place_signature_appearance(
        &self,
        handle: u64,
        placement: SignaturePlacement,
        png_bytes: Vec<u8>,
    ) -> Result<(), ReaderError> {
        self.state
            .place_signature_appearance(handle, placement, &png_bytes)
    }

    pub fn decide_save_strategy(
        &self,
        handle: u64,
        source_is_writable: bool,
        provider_supports_in_place_write: bool,
        user_confirmed_overwrite: bool,
    ) -> Result<SaveDecision, ReaderError> {
        self.state.decide_save_strategy(
            handle,
            source_is_writable,
            provider_supports_in_place_write,
            user_confirmed_overwrite,
        )
    }

    pub fn save_document_copy(
        &self,
        handle: u64,
        dest_path: String,
    ) -> Result<SaveResult, ReaderError> {
        self.state
            .save_document_copy(handle, &PathBuf::from(dest_path))
    }

    pub fn clear_cache(&self) {
        self.state.clear_cache();
    }
}

#[uniffi::export]
pub fn reader_engine_version() -> String {
    env!("CARGO_PKG_VERSION").to_string()
}

#[uniffi::export]
pub fn default_reader_limits() -> ReaderLimits {
    ReaderLimits::default()
}

#[uniffi::export]
pub fn validate_pdf_prefix(prefix: Vec<u8>) -> Result<(), ReaderError> {
    security::sanitization::validate_pdf_header(&prefix)
}

#[uniffi::export]
pub fn parse_page_jump_input(input: String, page_count: u32) -> Result<u32, ReaderError> {
    session::progress::parse_one_based_page_input(&input, page_count)
}

#[uniffi::export]
pub fn normalize_reading_progress(
    doc_id: String,
    page_index: u32,
    page_count: u32,
    scroll_y_ratio: f32,
    zoom_scale: f32,
    updated_at_ms: i64,
) -> Result<ReadingProgress, ReaderError> {
    session::progress::normalize_progress(
        &doc_id,
        page_index,
        page_count,
        scroll_y_ratio,
        zoom_scale,
        updated_at_ms,
    )
}

#[uniffi::export]
pub fn validate_bookmark_record(
    id: String,
    doc_id: String,
    page_index: u32,
    page_count: u32,
    label: String,
    created_at_ms: i64,
) -> Result<BookmarkRecord, ReaderError> {
    session::bookmarks::validate_bookmark(
        &id,
        &doc_id,
        page_index,
        page_count,
        &label,
        created_at_ms,
    )
}

#[uniffi::export]
pub fn decide_save_strategy_standalone(
    source_is_writable: bool,
    provider_supports_in_place_write: bool,
    backend_supports_incremental_save: bool,
    has_existing_cryptographic_signatures: bool,
    user_confirmed_overwrite: bool,
) -> SaveDecision {
    storage::save::decide_save_strategy(
        source_is_writable,
        provider_supports_in_place_write,
        backend_supports_incremental_save,
        has_existing_cryptographic_signatures,
        user_confirmed_overwrite,
    )
}

#[uniffi::export]
pub fn liquid_mode_from_pages(pages_text: Vec<String>) -> LiquidDocument {
    text::liquid_mode::build_liquid_document(&pages_text)
}

#[uniffi::export]
pub fn search_extracted_pages(
    pages_text: Vec<String>,
    query: String,
    options: SearchOptions,
) -> Vec<SearchHit> {
    text::search::search_pages(&pages_text, &query, &options)
}

#[uniffi::export]
pub fn accessible_annotation_colors() -> Vec<String> {
    document::annotations::ACCESSIBLE_ANNOTATION_COLORS
        .iter()
        .map(|s| s.to_string())
        .collect()
}

#[uniffi::export]
pub fn electronic_signature_disclaimer() -> String {
    document::signature::ELECTRONIC_SIGNATURE_DISCLAIMER.to_string()
}
