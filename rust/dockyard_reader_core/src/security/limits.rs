use crate::error::ReaderError;
use crate::models::ReaderLimits;

pub fn validate_file_size(size_bytes: u64, limits: &ReaderLimits) -> Result<(), ReaderError> {
    if size_bytes == 0 {
        return Err(ReaderError::MalformedDocument {
            message: "File is empty (0 bytes)".to_string(),
        });
    }
    if size_bytes > limits.max_file_bytes {
        return Err(ReaderError::LimitExceeded {
            message: format!(
                "File size ({size_bytes} bytes) exceeds configured limit ({} bytes)",
                limits.max_file_bytes
            ),
        });
    }
    Ok(())
}

pub fn validate_page_count(page_count: u32, limits: &ReaderLimits) -> Result<(), ReaderError> {
    if page_count > limits.max_page_count {
        return Err(ReaderError::LimitExceeded {
            message: format!(
                "Page count ({page_count}) exceeds configured limit ({})",
                limits.max_page_count
            ),
        });
    }
    Ok(())
}

pub fn validate_page_dimensions(
    width_pts: f32,
    height_pts: f32,
    limits: &ReaderLimits,
) -> Result<(), ReaderError> {
    if !width_pts.is_finite() || !height_pts.is_finite() || width_pts <= 0.0 || height_pts <= 0.0 {
        return Err(ReaderError::MalformedDocument {
            message: "Invalid non-positive or non-finite page dimensions".to_string(),
        });
    }
    if width_pts > limits.max_page_dimension_pts || height_pts > limits.max_page_dimension_pts {
        return Err(ReaderError::LimitExceeded {
            message: format!(
                "Page dimensions ({width_pts}x{height_pts} pt) exceed limit ({} pt)",
                limits.max_page_dimension_pts
            ),
        });
    }
    Ok(())
}

pub fn validate_render_target(
    width_px: u32,
    height_px: u32,
    limits: &ReaderLimits,
) -> Result<(), ReaderError> {
    if width_px == 0 || height_px == 0 {
        return Err(ReaderError::InvalidInput {
            message: "Render width and height must be positive".to_string(),
        });
    }
    let pixels = (width_px as u64).saturating_mul(height_px as u64);
    if pixels > limits.max_render_pixels {
        return Err(ReaderError::LimitExceeded {
            message: format!(
                "Requested render ({width_px}x{height_px} = {pixels} px) exceeds limit ({} px)",
                limits.max_render_pixels
            ),
        });
    }
    Ok(())
}

pub fn validate_rotation(rotation_degrees: i32) -> Result<i32, ReaderError> {
    let normalized = rotation_degrees.rem_euclid(360);
    match normalized {
        0 | 90 | 180 | 270 => Ok(normalized),
        _ => Err(ReaderError::InvalidInput {
            message: format!("Rotation must be a multiple of 90 degrees, got {rotation_degrees}"),
        }),
    }
}
