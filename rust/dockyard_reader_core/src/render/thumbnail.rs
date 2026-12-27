use crate::error::ReaderError;
use crate::models::ReaderLimits;
use crate::render::page::compute_fit_dimensions;

pub const MAX_THUMBNAIL_EDGE_PX: u32 = 512;

pub fn compute_thumbnail_dimensions(
    page_width_pts: f32,
    page_height_pts: f32,
    max_edge_px: u32,
    rotation_degrees: i32,
    limits: &ReaderLimits,
) -> Result<(u32, u32, i32), ReaderError> {
    let edge = max_edge_px.clamp(32, MAX_THUMBNAIL_EDGE_PX);
    compute_fit_dimensions(
        page_width_pts,
        page_height_pts,
        edge,
        edge,
        rotation_degrees,
        limits,
    )
}
