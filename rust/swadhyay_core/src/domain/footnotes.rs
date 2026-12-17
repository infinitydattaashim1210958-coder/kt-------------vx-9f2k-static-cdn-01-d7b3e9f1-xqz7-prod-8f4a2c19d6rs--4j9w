use fancy_regex::Regex;

use crate::models::{FootnoteInsertResult, FootnoteRecord, FootnoteRefInput, MarkerSpanRecord};

pub fn to_superscript_digits(num_str: &str) -> String {
    num_str
        .chars()
        .map(|c| match c {
            '0' => '⁰',
            '1' => '¹',
            '2' => '²',
            '3' => '³',
            '4' => '⁴',
            '5' => '⁵',
            '6' => '⁶',
            '7' => '⁷',
            '8' => '⁸',
            '9' => '⁹',
            other => other,
        })
        .collect()
}

/// Inserts footnote marker spans preserving exact UTF-16 code unit indices for Android SpannableString.
pub fn insert_footnotes(content: &str, refs: &[FootnoteRefInput]) -> FootnoteInsertResult {
    let mut text = content.to_string();
    let mut markers = Vec::new();
    let mut footnotes = Vec::with_capacity(refs.len());

    for r in refs {
        let mut placed = false;
        if let Some(ref_number) = r.ref_number.as_deref().filter(|s| !s.is_empty()) {
            let superscript_form = to_superscript_digits(ref_number);
            let mut match_range: Option<(usize, usize)> = text
                .find(&superscript_form)
                .map(|idx| (idx, idx + superscript_form.len()));

            if match_range.is_none() {
                let escaped = regex::escape(ref_number);
                let pattern = format!("(?<![০-৯]){escaped}(?![০-৯])");
                if let Ok(re) = Regex::new(&pattern) {
                    if let Ok(Some(m)) = re.find(&text) {
                        match_range = Some((m.start(), m.end()));
                    }
                }
            }

            if let Some((start_byte, end_byte)) = match_range {
                let utf16_start = text[..start_byte].encode_utf16().count() as i32;
                let utf16_end = utf16_start + ref_number.encode_utf16().count() as i32;
                text.replace_range(start_byte..end_byte, ref_number);
                markers.push(MarkerSpanRecord {
                    start: utf16_start,
                    end: utf16_end,
                });
                placed = true;
            }
        }

        footnotes.push(FootnoteRecord {
            num: r.ref_number.clone().unwrap_or_else(|| "?".to_string()),
            note: r.ref_note.clone().unwrap_or_default(),
            placed,
        });
    }

    FootnoteInsertResult {
        text,
        markers,
        footnotes,
    }
}
