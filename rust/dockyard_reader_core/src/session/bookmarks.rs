use crate::error::ReaderError;
use crate::models::BookmarkRecord;

pub const MAX_BOOKMARK_LABEL_CHARS: usize = 120;

pub fn validate_bookmark(
    id: &str,
    doc_id: &str,
    page_index: u32,
    page_count: u32,
    label: &str,
    created_at_ms: i64,
) -> Result<BookmarkRecord, ReaderError> {
    if doc_id.trim().is_empty() {
        return Err(ReaderError::InvalidInput {
            message: "Document id is required".to_string(),
        });
    }
    if page_count > 0 && page_index >= page_count {
        return Err(ReaderError::PageOutOfRange {
            page_index,
            page_count,
        });
    }
    let clean_label = label.trim();
    let final_label = if clean_label.is_empty() {
        format!("Page {}", page_index + 1)
    } else if clean_label.chars().count() > MAX_BOOKMARK_LABEL_CHARS {
        clean_label.chars().take(MAX_BOOKMARK_LABEL_CHARS).collect()
    } else {
        clean_label.to_string()
    };

    Ok(BookmarkRecord {
        id: id.trim().to_string(),
        doc_id: doc_id.trim().to_string(),
        page_index,
        label: final_label,
        created_at_ms,
    })
}
