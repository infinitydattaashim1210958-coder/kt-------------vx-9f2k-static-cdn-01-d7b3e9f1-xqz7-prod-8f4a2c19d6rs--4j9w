use dockyard_reader_core::models::{ReaderLimits, RenderedBitmap};
use dockyard_reader_core::render::cache::{BoundedRenderCache, RenderCacheKey};
use dockyard_reader_core::render::page::compute_fit_dimensions;

#[test]
fn bounded_lru_evicts_oldest_entries() {
    let mut cache = BoundedRenderCache::new(2048);
    for page in 0..4u32 {
        let key = RenderCacheKey {
            doc_handle: 1,
            page_index: page,
            width_px: 16,
            height_px: 16,
            rotation_degrees: 0,
            is_thumbnail: true,
        };
        let bmp = RenderedBitmap {
            page_index: page,
            width_px: 16,
            height_px: 16,
            stride_bytes: 64,
            rgba_bytes: vec![255u8; 1024],
            from_cache: false,
        };
        cache.insert(key, bmp);
    }
    assert!(cache.current_bytes() <= 2048);
    assert_eq!(cache.entry_count(), 2);
}

#[test]
fn fit_dimensions_respects_rotation_and_limits() {
    let limits = ReaderLimits::default();
    let (w, h, rot) = compute_fit_dimensions(600.0, 800.0, 1000, 1000, 90, &limits).unwrap();
    assert_eq!(rot, 90);
    assert!(w > h);
    assert!(compute_fit_dimensions(600.0, 800.0, 10000, 10000, 0, &limits).is_err());
}
