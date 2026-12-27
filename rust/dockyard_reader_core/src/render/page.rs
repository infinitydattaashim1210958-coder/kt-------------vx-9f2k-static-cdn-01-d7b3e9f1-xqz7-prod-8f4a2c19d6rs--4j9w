use crate::error::ReaderError;
use crate::models::ReaderLimits;
use crate::security::limits::{validate_render_target, validate_rotation};

/// Computes bounded pixel dimensions preserving the PDF page aspect ratio.
pub fn compute_fit_dimensions(
    page_width_pts: f32,
    page_height_pts: f32,
    target_width_px: u32,
    target_height_px: u32,
    rotation_degrees: i32,
    limits: &ReaderLimits,
) -> Result<(u32, u32, i32), ReaderError> {
    let rot = validate_rotation(rotation_degrees)?;
    let (pw, ph) = if rot == 90 || rot == 270 {
        (page_height_pts, page_width_pts)
    } else {
        (page_width_pts, page_height_pts)
    };
    if pw <= 0.0 || ph <= 0.0 || !pw.is_finite() || !ph.is_finite() {
        return Err(ReaderError::MalformedDocument {
            message: "Cannot compute render target for invalid page dimensions".to_string(),
        });
    }
    let scale_w = target_width_px.max(1) as f32 / pw;
    let scale_h = target_height_px.max(1) as f32 / ph;
    let scale = scale_w.min(scale_h);
    let w = (pw * scale).round().max(1.0) as u32;
    let h = (ph * scale).round().max(1.0) as u32;
    validate_render_target(w, h, limits)?;
    Ok((w, h, rot))
}
