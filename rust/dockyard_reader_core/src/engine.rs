use std::collections::{HashMap, HashSet};
use std::path::Path;
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{Arc, Mutex};

use crate::backend::PdfBackend;
use crate::document::annotations::validate_new_annotation;
use crate::document::forms::validate_form_update;
use crate::document::open::preflight_pdf_path;
use crate::document::outline::{filter_valid_outline, sanitize_page_links};
use crate::document::page::ensure_page_in_range;
use crate::document::signature::validate_signature_placement;
use crate::error::ReaderError;
use crate::models::{
    AnnotationRecord, BackendInfo, CapabilityStatus, DocumentInfo, FormFieldRecord, LiquidDocument,
    OutlineNode, PageInfo, PageLink, ReaderCapability, ReaderLimits, RenderedBitmap, SaveDecision,
    SaveResult, SearchHit, SearchOptions, SignaturePlacement,
};
use crate::render::cache::{BoundedRenderCache, RenderCacheKey};
use crate::render::page::compute_fit_dimensions;
use crate::render::thumbnail::compute_thumbnail_dimensions;
use crate::storage::save::decide_save_strategy;
use crate::text::extract::normalize_extracted_text;
use crate::text::liquid_mode::build_liquid_document;
use crate::text::search::search_pages;

struct OpenDocumentEntry {
    backend_doc_id: u64,
    info: DocumentInfo,
}

/// Thread-safe Dockyard Reader Engine coordinator.
///
/// Serializes per-document native access via `Mutex` so non-thread-safe
/// backends such as PDFium can never be accessed concurrently.
pub struct ReaderEngineState {
    backend: Arc<dyn PdfBackend>,
    limits: ReaderLimits,
    next_handle: AtomicU64,
    documents: Mutex<HashMap<u64, OpenDocumentEntry>>,
    cache: Mutex<BoundedRenderCache>,
    cancelled_handles: Mutex<HashSet<u64>>,
}

impl ReaderEngineState {
    pub fn new(backend: Arc<dyn PdfBackend>, limits: ReaderLimits) -> Self {
        let cache_bytes = (limits.max_cache_bytes as usize).max(1024);
        Self {
            backend,
            limits,
            next_handle: AtomicU64::new(1),
            documents: Mutex::new(HashMap::new()),
            cache: Mutex::new(BoundedRenderCache::new(cache_bytes)),
            cancelled_handles: Mutex::new(HashSet::new()),
        }
    }

    pub fn backend_info(&self) -> BackendInfo {
        self.backend.info()
    }

    pub fn capabilities(&self) -> Vec<ReaderCapability> {
        let ready = self.backend.info().native_backend_ready;
        let render_status = if ready {
            CapabilityStatus::Implemented
        } else {
            CapabilityStatus::Blocked
        };
        vec![
            ReaderCapability {
                id: "reader.open_view".to_string(),
                name: "Open, validate & render PDF pages".to_string(),
                status: render_status,
                notes: "Preflight validation & lifecycle ready in Rust; pixel rendering awaits pinned PDFium native libs.".to_string(),
            },
            ReaderCapability {
                id: "reader.navigation".to_string(),
                name: "Page geometry, outline, links & thumbnails".to_string(),
                status: render_status,
                notes: "Bounds checks, link URI sanitization & LRU thumbnail cache implemented in Rust.".to_string(),
            },
            ReaderCapability {
                id: "reader.search_select".to_string(),
                name: "UTF-8 text search & selection".to_string(),
                status: CapabilityStatus::Partial,
                notes: "Rust UTF-8 search & slicing implemented; text extraction requires PDFium backend.".to_string(),
            },
            ReaderCapability {
                id: "reader.liquid_mode".to_string(),
                name: "Liquid Mode reflow (text PDFs only)".to_string(),
                status: CapabilityStatus::Partial,
                notes: "Reflow & image-only scan detection implemented in Rust; no OCR claimed.".to_string(),
            },
            ReaderCapability {
                id: "reader.annotations".to_string(),
                name: "Highlights & sticky-note comments".to_string(),
                status: CapabilityStatus::Partial,
                notes: "Validation & accessible palette in Rust; embedded PDF write requires PDFium.".to_string(),
            },
            ReaderCapability {
                id: "reader.forms".to_string(),
                name: "AcroForm field inspection & filling".to_string(),
                status: CapabilityStatus::Partial,
                notes: "Field validation in Rust; PDF form parsing/saving requires PDFium.".to_string(),
            },
            ReaderCapability {
                id: "reader.signature_appearance".to_string(),
                name: "Finger-drawn electronic signature appearance".to_string(),
                status: CapabilityStatus::Partial,
                notes: "Non-cryptographic disclaimer & bounds validation enforced; PDF embedding awaits PDFium.".to_string(),
            },
            ReaderCapability {
                id: "reader.safe_save".to_string(),
                name: "Safe save-copy & signed-PDF warning policy".to_string(),
                status: CapabilityStatus::Implemented,
                notes: "Atomic temp-file write + SHA-256 verification & signed-PDF copy-default policy implemented in Rust.".to_string(),
            },
        ]
    }

    pub fn open_document_from_path(
        &self,
        path: &Path,
        password: Option<&str>,
    ) -> Result<DocumentInfo, ReaderError> {
        let _size = preflight_pdf_path(path, &self.limits)?;
        let (backend_doc_id, mut info) = self.backend.open_path(path, password, &self.limits)?;
        if info.page_count > self.limits.max_page_count {
            self.backend.close(backend_doc_id);
            return Err(ReaderError::LimitExceeded {
                message: format!(
                    "Page count ({}) exceeds limit ({})",
                    info.page_count, self.limits.max_page_count
                ),
            });
        }
        let handle = self.next_handle.fetch_add(1, Ordering::Relaxed);
        info.handle = handle;
        let mut docs = self.documents.lock().map_err(|_| ReaderError::IoError {
            message: "Document registry lock poisoned".to_string(),
        })?;
        docs.insert(
            handle,
            OpenDocumentEntry {
                backend_doc_id,
                info: info.clone(),
            },
        );
        Ok(info)
    }

    pub fn cancel_pending(&self, handle: u64) {
        if let Ok(mut cancelled) = self.cancelled_handles.lock() {
            cancelled.insert(handle);
        }
    }

    pub fn close_document(&self, handle: u64) -> Result<(), ReaderError> {
        let removed = {
            let mut docs = self.documents.lock().map_err(|_| ReaderError::IoError {
                message: "Document registry lock poisoned".to_string(),
            })?;
            docs.remove(&handle)
        };
        if let Ok(mut cache) = self.cache.lock() {
            cache.invalidate_document(handle);
        }
        if let Ok(mut cancelled) = self.cancelled_handles.lock() {
            cancelled.remove(&handle);
        }
        if let Some(entry) = removed {
            self.backend.close(entry.backend_doc_id);
            Ok(())
        } else {
            Err(ReaderError::InvalidHandle)
        }
    }

    fn lookup(&self, handle: u64) -> Result<(u64, DocumentInfo), ReaderError> {
        let docs = self.documents.lock().map_err(|_| ReaderError::IoError {
            message: "Document registry lock poisoned".to_string(),
        })?;
        let entry = docs.get(&handle).ok_or(ReaderError::InvalidHandle)?;
        Ok((entry.backend_doc_id, entry.info.clone()))
    }

    fn check_cancelled(&self, handle: u64) -> Result<(), ReaderError> {
        if let Ok(mut cancelled) = self.cancelled_handles.lock() {
            if cancelled.remove(&handle) {
                return Err(ReaderError::Cancelled);
            }
        }
        Ok(())
    }

    pub fn get_document_info(&self, handle: u64) -> Result<DocumentInfo, ReaderError> {
        Ok(self.lookup(handle)?.1)
    }

    pub fn get_page_info(&self, handle: u64, page_index: u32) -> Result<PageInfo, ReaderError> {
        let (backend_id, info) = self.lookup(handle)?;
        ensure_page_in_range(page_index, info.page_count)?;
        self.backend.page_info(backend_id, page_index)
    }

    pub fn render_page(
        &self,
        handle: u64,
        page_index: u32,
        target_width_px: u32,
        target_height_px: u32,
        rotation_degrees: i32,
    ) -> Result<RenderedBitmap, ReaderError> {
        self.check_cancelled(handle)?;
        let (backend_id, info) = self.lookup(handle)?;
        ensure_page_in_range(page_index, info.page_count)?;
        let page_info = self.backend.page_info(backend_id, page_index)?;
        let (w, h, rot) = compute_fit_dimensions(
            page_info.width_pts,
            page_info.height_pts,
            target_width_px,
            target_height_px,
            rotation_degrees,
            &self.limits,
        )?;
        let key = RenderCacheKey {
            doc_handle: handle,
            page_index,
            width_px: w,
            height_px: h,
            rotation_degrees: rot,
            is_thumbnail: false,
        };
        if let Ok(mut cache) = self.cache.lock() {
            if let Some(hit) = cache.get(&key) {
                return Ok(hit);
            }
        }
        self.check_cancelled(handle)?;
        let rendered = self
            .backend
            .render_page(backend_id, page_index, w, h, rot)?;
        if let Ok(mut cache) = self.cache.lock() {
            cache.insert(key, rendered.clone());
        }
        Ok(rendered)
    }

    pub fn render_thumbnail(
        &self,
        handle: u64,
        page_index: u32,
        max_edge_px: u32,
        rotation_degrees: i32,
    ) -> Result<RenderedBitmap, ReaderError> {
        let (backend_id, info) = self.lookup(handle)?;
        ensure_page_in_range(page_index, info.page_count)?;
        let page_info = self.backend.page_info(backend_id, page_index)?;
        let (w, h, rot) = compute_thumbnail_dimensions(
            page_info.width_pts,
            page_info.height_pts,
            max_edge_px,
            rotation_degrees,
            &self.limits,
        )?;
        let key = RenderCacheKey {
            doc_handle: handle,
            page_index,
            width_px: w,
            height_px: h,
            rotation_degrees: rot,
            is_thumbnail: true,
        };
        if let Ok(mut cache) = self.cache.lock() {
            if let Some(hit) = cache.get(&key) {
                return Ok(hit);
            }
        }
        let rendered = self
            .backend
            .render_page(backend_id, page_index, w, h, rot)?;
        if let Ok(mut cache) = self.cache.lock() {
            cache.insert(key, rendered.clone());
        }
        Ok(rendered)
    }

    pub fn get_outline(&self, handle: u64) -> Result<Vec<OutlineNode>, ReaderError> {
        let (backend_id, info) = self.lookup(handle)?;
        let raw = self.backend.get_outline(backend_id)?;
        Ok(filter_valid_outline(raw, info.page_count))
    }

    pub fn get_links(&self, handle: u64, page_index: u32) -> Result<Vec<PageLink>, ReaderError> {
        let (backend_id, info) = self.lookup(handle)?;
        ensure_page_in_range(page_index, info.page_count)?;
        let raw = self.backend.get_links(backend_id, page_index)?;
        Ok(sanitize_page_links(raw, info.page_count))
    }

    pub fn extract_page_text(&self, handle: u64, page_index: u32) -> Result<String, ReaderError> {
        let (backend_id, info) = self.lookup(handle)?;
        ensure_page_in_range(page_index, info.page_count)?;
        let raw = self.backend.extract_page_text(backend_id, page_index)?;
        Ok(normalize_extracted_text(&raw))
    }

    pub fn search_document(
        &self,
        handle: u64,
        query: &str,
        options: &SearchOptions,
    ) -> Result<Vec<SearchHit>, ReaderError> {
        let (backend_id, info) = self.lookup(handle)?;
        let mut pages = Vec::with_capacity(info.page_count as usize);
        for p in 0..info.page_count {
            self.check_cancelled(handle)?;
            pages.push(normalize_extracted_text(
                &self.backend.extract_page_text(backend_id, p)?,
            ));
        }
        Ok(search_pages(&pages, query, options))
    }

    pub fn build_liquid_mode(&self, handle: u64) -> Result<LiquidDocument, ReaderError> {
        let (backend_id, info) = self.lookup(handle)?;
        let mut pages = Vec::with_capacity(info.page_count as usize);
        for p in 0..info.page_count {
            self.check_cancelled(handle)?;
            pages.push(self.backend.extract_page_text(backend_id, p)?);
        }
        Ok(build_liquid_document(&pages))
    }

    pub fn get_existing_annotations(
        &self,
        handle: u64,
        page_index: u32,
    ) -> Result<Vec<AnnotationRecord>, ReaderError> {
        let (backend_id, info) = self.lookup(handle)?;
        ensure_page_in_range(page_index, info.page_count)?;
        self.backend.get_annotations(backend_id, page_index)
    }

    pub fn add_annotation(
        &self,
        handle: u64,
        record: AnnotationRecord,
    ) -> Result<AnnotationRecord, ReaderError> {
        let (backend_id, info) = self.lookup(handle)?;
        let clean = validate_new_annotation(record, info.page_count, &self.limits)?;
        let saved = self.backend.add_annotation(backend_id, &clean)?;
        if let Ok(mut cache) = self.cache.lock() {
            cache.invalidate_document(handle);
        }
        Ok(saved)
    }

    pub fn update_annotation(
        &self,
        handle: u64,
        record: AnnotationRecord,
    ) -> Result<AnnotationRecord, ReaderError> {
        let (backend_id, info) = self.lookup(handle)?;
        let clean = validate_new_annotation(record, info.page_count, &self.limits)?;
        let saved = self.backend.update_annotation(backend_id, &clean)?;
        if let Ok(mut cache) = self.cache.lock() {
            cache.invalidate_document(handle);
        }
        Ok(saved)
    }

    pub fn delete_annotation(&self, handle: u64, annotation_id: &str) -> Result<(), ReaderError> {
        let (backend_id, _info) = self.lookup(handle)?;
        self.backend.delete_annotation(backend_id, annotation_id)?;
        if let Ok(mut cache) = self.cache.lock() {
            cache.invalidate_document(handle);
        }
        Ok(())
    }

    pub fn get_form_fields(&self, handle: u64) -> Result<Vec<FormFieldRecord>, ReaderError> {
        let (backend_id, _info) = self.lookup(handle)?;
        self.backend.get_form_fields(backend_id)
    }

    pub fn set_form_field_value(
        &self,
        handle: u64,
        field_name: &str,
        value: &str,
        checked: bool,
    ) -> Result<FormFieldRecord, ReaderError> {
        let (backend_id, _info) = self.lookup(handle)?;
        let fields = self.backend.get_form_fields(backend_id)?;
        let target = fields
            .iter()
            .find(|f| f.field_name == field_name)
            .ok_or_else(|| ReaderError::FormError {
                message: "Form field not found".to_string(),
            })?;
        let validated = validate_form_update(target, value, checked)?;
        self.backend.set_form_field_value(
            backend_id,
            &validated.field_name,
            &validated.value,
            validated.checked,
        )
    }

    pub fn place_signature_appearance(
        &self,
        handle: u64,
        placement: SignaturePlacement,
        png_bytes: &[u8],
    ) -> Result<(), ReaderError> {
        let (backend_id, info) = self.lookup(handle)?;
        let validated = validate_signature_placement(placement, info.page_count)?;
        if png_bytes.len() < 8 || &png_bytes[0..8] != b"\x89PNG\r\n\x1a\n" {
            return Err(ReaderError::SignatureError {
                message: "Signature appearance must be a valid PNG image".to_string(),
            });
        }
        self.backend
            .place_signature_appearance(backend_id, &validated, png_bytes)?;
        if let Ok(mut cache) = self.cache.lock() {
            cache.invalidate_document(handle);
        }
        Ok(())
    }

    pub fn decide_save_strategy(
        &self,
        handle: u64,
        source_is_writable: bool,
        provider_supports_in_place_write: bool,
        user_confirmed_overwrite: bool,
    ) -> Result<SaveDecision, ReaderError> {
        let (_backend_id, info) = self.lookup(handle)?;
        Ok(decide_save_strategy(
            source_is_writable,
            provider_supports_in_place_write,
            false,
            info.has_signatures,
            user_confirmed_overwrite,
        ))
    }

    pub fn save_document_copy(
        &self,
        handle: u64,
        dest_path: &Path,
    ) -> Result<SaveResult, ReaderError> {
        let (backend_id, _info) = self.lookup(handle)?;
        self.backend.save_copy(backend_id, dest_path)
    }

    pub fn clear_cache(&self) {
        if let Ok(mut cache) = self.cache.lock() {
            cache.clear();
        }
    }
}
