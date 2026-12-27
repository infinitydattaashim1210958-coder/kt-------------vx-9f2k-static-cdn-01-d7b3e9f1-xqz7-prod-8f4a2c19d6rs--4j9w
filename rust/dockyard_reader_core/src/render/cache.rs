use std::collections::{HashMap, VecDeque};

use crate::models::RenderedBitmap;

#[derive(Debug, Clone, PartialEq, Eq, Hash)]
pub struct RenderCacheKey {
    pub doc_handle: u64,
    pub page_index: u32,
    pub width_px: u32,
    pub height_px: u32,
    pub rotation_degrees: i32,
    pub is_thumbnail: bool,
}

/// Bounded byte-budget LRU cache for rendered pages and thumbnails.
/// Avoids keeping every PDF page in memory simultaneously.
pub struct BoundedRenderCache {
    max_bytes: usize,
    current_bytes: usize,
    entries: HashMap<RenderCacheKey, RenderedBitmap>,
    order: VecDeque<RenderCacheKey>,
}

impl BoundedRenderCache {
    pub fn new(max_bytes: usize) -> Self {
        Self {
            max_bytes: max_bytes.max(1024),
            current_bytes: 0,
            entries: HashMap::new(),
            order: VecDeque::new(),
        }
    }

    pub fn current_bytes(&self) -> usize {
        self.current_bytes
    }

    pub fn entry_count(&self) -> usize {
        self.entries.len()
    }

    pub fn get(&mut self, key: &RenderCacheKey) -> Option<RenderedBitmap> {
        let bmp = self.entries.get(key)?.clone();
        self.touch(key);
        Some(RenderedBitmap {
            from_cache: true,
            ..bmp
        })
    }

    pub fn insert(&mut self, key: RenderCacheKey, bitmap: RenderedBitmap) {
        let bytes = bitmap.rgba_bytes.len();
        if bytes > self.max_bytes {
            return;
        }
        if let Some(prev) = self.entries.remove(&key) {
            self.current_bytes = self.current_bytes.saturating_sub(prev.rgba_bytes.len());
            self.order.retain(|k| k != &key);
        }
        while self.current_bytes.saturating_add(bytes) > self.max_bytes {
            let Some(oldest) = self.order.pop_front() else {
                break;
            };
            if let Some(removed) = self.entries.remove(&oldest) {
                self.current_bytes = self.current_bytes.saturating_sub(removed.rgba_bytes.len());
            }
        }
        self.current_bytes = self.current_bytes.saturating_add(bytes);
        self.order.push_back(key.clone());
        self.entries.insert(key, bitmap);
    }

    pub fn invalidate_document(&mut self, doc_handle: u64) {
        let to_remove: Vec<RenderCacheKey> = self
            .entries
            .keys()
            .filter(|k| k.doc_handle == doc_handle)
            .cloned()
            .collect();
        for key in to_remove {
            if let Some(removed) = self.entries.remove(&key) {
                self.current_bytes = self.current_bytes.saturating_sub(removed.rgba_bytes.len());
            }
        }
        self.order.retain(|k| k.doc_handle != doc_handle);
    }

    pub fn clear(&mut self) {
        self.entries.clear();
        self.order.clear();
        self.current_bytes = 0;
    }

    fn touch(&mut self, key: &RenderCacheKey) {
        if let Some(pos) = self.order.iter().position(|k| k == key) {
            if let Some(k) = self.order.remove(pos) {
                self.order.push_back(k);
            }
        }
    }
}
