use dockyard_reader_core::models::{LiquidBlockKind, SearchOptions};
use dockyard_reader_core::text::liquid_mode::build_liquid_document;
use dockyard_reader_core::text::search::search_pages;
use dockyard_reader_core::text::selection::slice_selected_text;

#[test]
fn search_handles_latin_bengali_and_devanagari() {
    let pages = vec![
        "Swadhyay Digital Reader.\n\nকর্মণ্যেবাধিকারস্তে মা ফলেষু কদাচন।".to_string(),
        "सत्यमेव जयते नानृतम्। Swadhyay test.".to_string(),
    ];
    let opts = SearchOptions {
        case_sensitive: false,
        whole_word: true,
        max_hits: 20,
    };
    let latin = search_pages(&pages, "swadhyay", &opts);
    assert_eq!(latin.len(), 2);
    assert_eq!(latin[0].page_index, 0);
    assert_eq!(latin[1].page_index, 1);

    let bn = search_pages(&pages, "কর্মণ্যেবাধিকারস্তে", &opts);
    assert_eq!(bn.len(), 1);

    let dev = search_pages(&pages, "सत्यमेव", &opts);
    assert_eq!(dev.len(), 1);
}

#[test]
fn liquid_mode_reports_image_only_scanned_pdf_honestly() {
    let scanned = vec!["   \n  ".to_string(), "".to_string()];
    let doc = build_liquid_document(&scanned);
    assert!(!doc.available);
    assert!(doc.blocks.is_empty());
    assert!(doc
        .unavailable_reason
        .unwrap_or_default()
        .contains("does not perform OCR"));
}

#[test]
fn liquid_mode_preserves_headings_and_paragraphs() {
    let pages = vec![
        "Chapter One\n\nThis is a normal paragraph explaining the reading experience.\n\n- First item".to_string(),
    ];
    let doc = build_liquid_document(&pages);
    assert!(doc.available);
    assert_eq!(doc.blocks.len(), 3);
    assert_eq!(doc.blocks[0].kind, LiquidBlockKind::Heading);
    assert_eq!(doc.blocks[1].kind, LiquidBlockKind::Paragraph);
    assert_eq!(doc.blocks[2].kind, LiquidBlockKind::ListItem);
}

#[test]
fn selection_slicing_is_utf8_safe() {
    let text = "স্বাধ্যায় PDF";
    assert_eq!(slice_selected_text(text, 0, 10), "স্বাধ্যায়");
}
