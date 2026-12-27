use crate::error::ReaderError;

pub fn ensure_page_in_range(page_index: u32, page_count: u32) -> Result<(), ReaderError> {
    if page_index >= page_count {
        return Err(ReaderError::PageOutOfRange {
            page_index,
            page_count,
        });
    }
    Ok(())
}
