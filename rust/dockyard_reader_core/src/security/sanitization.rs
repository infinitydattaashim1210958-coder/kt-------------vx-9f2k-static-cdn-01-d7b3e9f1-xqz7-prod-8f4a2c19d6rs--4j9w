use crate::error::ReaderError;

/// Maximum bytes scanned near the start of a stream when verifying the PDF header.
/// Per ISO 32000-1 §7.5.2, `%PDF-` must appear within the first 1024 bytes.
pub const PDF_HEADER_SCAN_WINDOW: usize = 1024;

/// Verifies that the supplied prefix actually contains a `%PDF-` header rather
/// than trusting a `.pdf` filename extension alone.
pub fn validate_pdf_header(prefix: &[u8]) -> Result<(), ReaderError> {
    let window = &prefix[..prefix.len().min(PDF_HEADER_SCAN_WINDOW)];
    if window.windows(5).any(|w| w == b"%PDF-") {
        Ok(())
    } else {
        Err(ReaderError::InvalidPdfFormat)
    }
}

/// Validates that an external link URI is syntactically safe and uses an
/// allow-listed scheme. Never executes JavaScript or file launch URIs.
pub fn sanitize_external_uri(raw: &str) -> Option<String> {
    let trimmed = raw.trim();
    if trimmed.is_empty() || trimmed.len() > 2048 {
        return None;
    }
    if trimmed.chars().any(|c| c.is_control()) {
        return None;
    }
    let lower = trimmed.to_ascii_lowercase();
    if lower.starts_with("https://")
        || lower.starts_with("http://")
        || lower.starts_with("mailto:")
    {
        Some(trimmed.to_string())
    } else {
        None
    }
}

/// Validates normalized coordinates strictly inside `[0.0, 1.0]`.
pub fn validate_unit_rect(left: f32, top: f32, right: f32, bottom: f32) -> Result<(), ReaderError> {
    if ![left, top, right, bottom].iter().all(|v| v.is_finite()) {
        return Err(ReaderError::InvalidInput {
            message: "Rectangle coordinates must be finite".to_string(),
        });
    }
    if left < 0.0 || top < 0.0 || right > 1.0 || bottom > 1.0 || right <= left || bottom <= top {
        return Err(ReaderError::InvalidInput {
            message: "Normalized rectangle must satisfy 0 <= left < right <= 1 and 0 <= top < bottom <= 1".to_string(),
        });
    }
    Ok(())
}

/// Validates an sRGB hex color string (`#RRGGBB`).
pub fn validate_color_hex(hex: &str) -> Result<String, ReaderError> {
    let trimmed = hex.trim();
    let bytes = trimmed.as_bytes();
    if bytes.len() == 7
        && bytes[0] == b'#'
        && bytes[1..].iter().all(|b| b.is_ascii_hexdigit())
    {
        Ok(trimmed.to_ascii_uppercase())
    } else {
        Err(ReaderError::InvalidInput {
            message: "Annotation color must be a valid #RRGGBB hex string".to_string(),
        })
    }
}
