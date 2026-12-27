use std::fs::File;
use std::io::Read;
use std::path::Path;

use crate::error::ReaderError;
use crate::models::ReaderLimits;
use crate::security::limits::validate_file_size;
use crate::security::sanitization::{validate_pdf_header, PDF_HEADER_SCAN_WINDOW};

/// Reads the first 1024 bytes and validates size bounds + `%PDF-` signature
/// before passing a file descriptor or path to the native renderer backend.
pub fn preflight_pdf_path(path: &Path, limits: &ReaderLimits) -> Result<u64, ReaderError> {
    let meta = std::fs::metadata(path).map_err(|e| ReaderError::OpenFailed {
        message: format!("Cannot access file metadata: {e}"),
    })?;
    let size = meta.len();
    validate_file_size(size, limits)?;

    let mut file = File::open(path).map_err(|e| ReaderError::OpenFailed {
        message: format!("Cannot open PDF file: {e}"),
    })?;
    let mut prefix = vec![0u8; PDF_HEADER_SCAN_WINDOW.min(size as usize)];
    file.read_exact(&mut prefix)
        .map_err(|e| ReaderError::IoError {
            message: format!("Cannot read PDF header: {e}"),
        })?;
    validate_pdf_header(&prefix)?;
    Ok(size)
}
