/// Normalizes extracted PDF text by converting CRLF/CR to LF and collapsing
/// trailing whitespace without destroying paragraph breaks or Indic scripts.
pub fn normalize_extracted_text(raw: &str) -> String {
    raw.replace("\r\n", "\n")
        .replace('\r', "\n")
        .lines()
        .map(|line| line.trim_end())
        .collect::<Vec<_>>()
        .join("\n")
}

/// Conservative heuristic for detecting image-only / scanned PDFs where text
/// extraction yields virtually no characters. Never triggers fake OCR.
pub fn is_likely_image_only(pages_text: &[String]) -> bool {
    if pages_text.is_empty() {
        return true;
    }
    let non_ws_chars: usize = pages_text
        .iter()
        .flat_map(|p| p.chars())
        .filter(|c| !c.is_whitespace())
        .count();
    non_ws_chars < 12
}
