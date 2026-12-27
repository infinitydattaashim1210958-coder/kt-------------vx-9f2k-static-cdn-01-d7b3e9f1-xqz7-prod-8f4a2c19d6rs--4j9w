use crate::error::ReaderError;
use crate::models::{AnnotationKind, AnnotationRecord, ReaderLimits};
use crate::security::sanitization::{validate_color_hex, validate_unit_rect};

/// Accessible default palette for reader-only highlights and sticky notes.
pub const DEFAULT_HIGHLIGHT_HEX: &str = "#F4D35E";
pub const ACCESSIBLE_ANNOTATION_COLORS: [&str; 4] = [
    "#F4D35E", // Warm Yellow
    "#7CC6FE", // Calm Sky
    "#8ED081", // Soft Sage
    "#F7A399", // Muted Coral
];

pub fn validate_new_annotation(
    record: AnnotationRecord,
    page_count: u32,
    limits: &ReaderLimits,
) -> Result<AnnotationRecord, ReaderError> {
    if record.page_index >= page_count {
        return Err(ReaderError::PageOutOfRange {
            page_index: record.page_index,
            page_count,
        });
    }
    if !matches!(
        record.kind,
        AnnotationKind::Highlight | AnnotationKind::Comment
    ) {
        return Err(ReaderError::AnnotationError {
            message: "Only Highlight and Comment annotations can be created in the free reader"
                .to_string(),
        });
    }
    validate_unit_rect(
        record.rect_left,
        record.rect_top,
        record.rect_right,
        record.rect_bottom,
    )?;
    let color_hex = validate_color_hex(&record.color_hex)?;
    if record.text.chars().count() > limits.max_annotation_text_chars as usize {
        return Err(ReaderError::LimitExceeded {
            message: format!(
                "Annotation text exceeds {} characters",
                limits.max_annotation_text_chars
            ),
        });
    }
    if record.kind == AnnotationKind::Comment && record.text.trim().is_empty() {
        return Err(ReaderError::AnnotationError {
            message: "Comment text cannot be empty".to_string(),
        });
    }
    Ok(AnnotationRecord {
        color_hex,
        text: record.text.trim().to_string(),
        is_user_owned: true,
        ..record
    })
}
