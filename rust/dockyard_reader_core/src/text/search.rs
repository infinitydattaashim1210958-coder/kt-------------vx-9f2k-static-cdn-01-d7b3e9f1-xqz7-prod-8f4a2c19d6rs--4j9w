use crate::models::{SearchHit, SearchOptions};

/// Searches UTF-8 extracted page texts with case-sensitivity, whole-word, and
/// hit-count bounds. Works cleanly across Latin, Bengali, and Devanagari text.
pub fn search_pages(pages_text: &[String], query: &str, options: &SearchOptions) -> Vec<SearchHit> {
    let trimmed = query.trim();
    if trimmed.is_empty() {
        return Vec::new();
    }
    let max_hits = options.max_hits.clamp(1, 500) as usize;
    let needle = if options.case_sensitive {
        trimmed.to_string()
    } else {
        trimmed.to_lowercase()
    };
    let needle_chars: Vec<char> = needle.chars().collect();
    if needle_chars.is_empty() {
        return Vec::new();
    }

    let mut hits = Vec::new();
    for (page_idx, page_text) in pages_text.iter().enumerate() {
        let haystack = if options.case_sensitive {
            page_text.clone()
        } else {
            page_text.to_lowercase()
        };
        let orig_chars: Vec<char> = page_text.chars().collect();
        let hay_chars: Vec<char> = haystack.chars().collect();
        if hay_chars.len() < needle_chars.len() {
            continue;
        }
        let mut i = 0;
        while i + needle_chars.len() <= hay_chars.len() {
            if hay_chars[i..i + needle_chars.len()] == needle_chars[..] {
                let word_ok = if options.whole_word {
                    let left_ok = i == 0 || !hay_chars[i - 1].is_alphanumeric();
                    let right_idx = i + needle_chars.len();
                    let right_ok =
                        right_idx == hay_chars.len() || !hay_chars[right_idx].is_alphanumeric();
                    left_ok && right_ok
                } else {
                    true
                };
                if word_ok {
                    let ctx_start = i.saturating_sub(28);
                    let ctx_end = (i + needle_chars.len() + 36).min(orig_chars.len());
                    let snippet: String = orig_chars[ctx_start..ctx_end]
                        .iter()
                        .collect::<String>()
                        .replace('\n', " ");
                    hits.push(SearchHit {
                        page_index: page_idx as u32,
                        char_offset: i as u32,
                        match_length: needle_chars.len() as u32,
                        snippet: snippet.trim().to_string(),
                        // Exact glyph quads are supplied by the active PDFium backend when linked.
                        rect_left: 0.0,
                        rect_top: 0.0,
                        rect_right: 0.0,
                        rect_bottom: 0.0,
                    });
                    if hits.len() >= max_hits {
                        return hits;
                    }
                    i += needle_chars.len();
                    continue;
                }
            }
            i += 1;
        }
    }
    hits
}
