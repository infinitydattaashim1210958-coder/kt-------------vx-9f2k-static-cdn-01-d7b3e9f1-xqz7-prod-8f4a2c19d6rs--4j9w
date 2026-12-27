use crate::error::ReaderError;
use crate::models::ReadingProgress;

/// Validates and clamps reading progress using 0-based internal page indices.
pub fn normalize_progress(
    doc_id: &str,
    page_index: u32,
    page_count: u32,
    scroll_y_ratio: f32,
    zoom_scale: f32,
    updated_at_ms: i64,
) -> Result<ReadingProgress, ReaderError> {
    if doc_id.trim().is_empty() {
        return Err(ReaderError::InvalidInput {
            message: "Document id must not be empty".to_string(),
        });
    }
    let clamped_page = if page_count == 0 {
        0
    } else {
        page_index.min(page_count - 1)
    };
    let scroll = if scroll_y_ratio.is_finite() {
        scroll_y_ratio.clamp(0.0, 1.0)
    } else {
        0.0
    };
    let zoom = if zoom_scale.is_finite() {
        zoom_scale.clamp(0.5, 5.0)
    } else {
        1.0
    };
    Ok(ReadingProgress {
        doc_id: doc_id.trim().to_string(),
        page_index: clamped_page,
        page_count,
        scroll_y_ratio: scroll,
        zoom_scale: zoom,
        updated_at_ms,
    })
}

/// Converts a 1-based UI page input string into a validated 0-based page index.
pub fn parse_one_based_page_input(input: &str, page_count: u32) -> Result<u32, ReaderError> {
    if page_count == 0 {
        return Err(ReaderError::PageOutOfRange {
            page_index: 0,
            page_count: 0,
        });
    }
    let parsed: u32 = input
        .trim()
        .parse()
        .map_err(|_| ReaderError::InvalidInput {
            message: "Enter a valid page number".to_string(),
        })?;
    if parsed == 0 || parsed > page_count {
        return Err(ReaderError::PageOutOfRange {
            page_index: parsed.saturating_sub(1),
            page_count,
        });
    }
    Ok(parsed - 1)
}
