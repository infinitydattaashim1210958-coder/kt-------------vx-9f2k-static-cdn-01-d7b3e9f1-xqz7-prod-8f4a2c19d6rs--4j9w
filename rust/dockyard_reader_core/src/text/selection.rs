/// Extracts a safe UTF-8 substring by character indices for copy/selection.
pub fn slice_selected_text(page_text: &str, start_char: u32, end_char: u32) -> String {
    let start = start_char as usize;
    let end = end_char as usize;
    if end <= start {
        return String::new();
    }
    page_text
        .chars()
        .skip(start)
        .take(end - start)
        .collect()
}
