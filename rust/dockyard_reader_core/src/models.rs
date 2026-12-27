use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum CapabilityStatus {
    Implemented,
    Partial,
    Unsupported,
    Blocked,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ReaderCapability {
    pub id: String,
    pub name: String,
    pub status: CapabilityStatus,
    pub notes: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct BackendInfo {
    pub engine_name: String,
    pub engine_version: String,
    pub backend_id: String,
    pub backend_is_pure_rust: bool,
    pub native_backend_ready: bool,
    pub notes: String,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, uniffi::Record)]
pub struct ReaderLimits {
    pub max_file_bytes: u64,
    pub max_page_count: u32,
    pub max_page_dimension_pts: f32,
    pub max_render_pixels: u64,
    pub max_cache_bytes: u64,
    pub max_search_hits: u32,
    pub max_annotation_text_chars: u32,
    pub allow_javascript: bool,
    pub allow_auto_launch_actions: bool,
}

impl Default for ReaderLimits {
    fn default() -> Self {
        Self {
            max_file_bytes: 256 * 1024 * 1024, // 256 MiB
            max_page_count: 10_000,
            max_page_dimension_pts: 14_400.0, // ISO 32000-1 max user unit scale bound
            max_render_pixels: 16_000_000,    // ~4K RGBA cap per single render call
            max_cache_bytes: 32 * 1024 * 1024, // 32 MiB bounded LRU bitmap cache
            max_search_hits: 500,
            max_annotation_text_chars: 4_000,
            allow_javascript: false,
            allow_auto_launch_actions: false,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum SignatureStatus {
    None,
    PresentNotVerified,
    Valid,
    Invalid,
    Unknown,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, uniffi::Record)]
pub struct DocumentInfo {
    pub handle: u64,
    pub title: String,
    pub author: String,
    pub page_count: u32,
    pub is_encrypted: bool,
    pub has_acro_form: bool,
    pub has_xfa: bool,
    pub has_signatures: bool,
    pub signature_status: SignatureStatus,
    pub content_fingerprint_sha256: String,
    pub recovery_used: bool,
    pub is_image_only_likely: bool,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, uniffi::Record)]
pub struct PageInfo {
    pub page_index: u32,
    pub width_pts: f32,
    pub height_pts: f32,
    pub rotation_degrees: i32,
    pub has_text_layer: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct RenderedBitmap {
    pub page_index: u32,
    pub width_px: u32,
    pub height_px: u32,
    pub stride_bytes: u32,
    /// Tightly packed RGBA8888 pixel buffer owned by Rust and copied to an Android Bitmap.
    pub rgba_bytes: Vec<u8>,
    pub from_cache: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct OutlineNode {
    pub title: String,
    pub page_index: Option<u32>,
    pub depth: u32,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, uniffi::Record)]
pub struct PageLink {
    pub page_index: u32,
    pub rect_left: f32,
    pub rect_top: f32,
    pub rect_right: f32,
    pub rect_bottom: f32,
    pub target_page_index: Option<u32>,
    pub external_uri: Option<String>,
    /// External links require explicit user confirmation before opening.
    pub requires_user_confirmation: bool,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, uniffi::Record)]
pub struct SearchOptions {
    pub case_sensitive: bool,
    pub whole_word: bool,
    pub max_hits: u32,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, uniffi::Record)]
pub struct SearchHit {
    pub page_index: u32,
    pub char_offset: u32,
    pub match_length: u32,
    pub snippet: String,
    pub rect_left: f32,
    pub rect_top: f32,
    pub rect_right: f32,
    pub rect_bottom: f32,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum LiquidBlockKind {
    Heading,
    Paragraph,
    ListItem,
    Notice,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct LiquidBlock {
    pub page_index: u32,
    pub kind: LiquidBlockKind,
    pub text: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct LiquidDocument {
    pub available: bool,
    pub blocks: Vec<LiquidBlock>,
    pub disclaimer: String,
    pub unavailable_reason: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum AnnotationKind {
    Highlight,
    Comment,
    EmbeddedOther,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, uniffi::Record)]
pub struct AnnotationRecord {
    pub id: String,
    pub page_index: u32,
    pub kind: AnnotationKind,
    pub rect_left: f32,
    pub rect_top: f32,
    pub rect_right: f32,
    pub rect_bottom: f32,
    /// Accessible sRGB hex string, e.g. "#F4D35E".
    pub color_hex: String,
    pub text: String,
    pub author: String,
    pub created_at_ms: i64,
    pub updated_at_ms: i64,
    pub is_user_owned: bool,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum FormFieldKind {
    Text,
    MultilineText,
    Checkbox,
    Radio,
    ComboBox,
    ListBox,
    Unsupported,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, uniffi::Record)]
pub struct FormFieldRecord {
    pub field_name: String,
    pub label: String,
    pub page_index: u32,
    pub kind: FormFieldKind,
    pub value: String,
    pub checked: bool,
    pub options: Vec<String>,
    pub required: bool,
    pub read_only: bool,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, uniffi::Record)]
pub struct SignaturePlacement {
    pub page_index: u32,
    /// Normalized page coordinates (0.0..1.0) so placement survives zoom & rotation.
    pub x_ratio: f32,
    pub y_ratio: f32,
    pub width_ratio: f32,
    pub height_ratio: f32,
    pub signature_id: String,
    /// Always explicitly false for finger-drawn electronic appearances.
    pub is_cryptographic_pades: bool,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum SaveStrategy {
    OverwriteOriginalWithConfirmation,
    SaveCopyViaCreateDocument,
    SidecarOnly,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct SaveDecision {
    pub strategy: SaveStrategy,
    pub requires_signed_pdf_warning: bool,
    pub reason: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct SaveResult {
    pub saved_to_original: bool,
    pub saved_to_copy: bool,
    pub sidecar_required: bool,
    pub output_sha256: Option<String>,
    pub verified_page_count: Option<u32>,
    pub message: String,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, uniffi::Record)]
pub struct ReadingProgress {
    pub doc_id: String,
    pub page_index: u32,
    pub page_count: u32,
    pub scroll_y_ratio: f32,
    pub zoom_scale: f32,
    pub updated_at_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct BookmarkRecord {
    pub id: String,
    pub doc_id: String,
    pub page_index: u32,
    pub label: String,
    pub created_at_ms: i64,
}
