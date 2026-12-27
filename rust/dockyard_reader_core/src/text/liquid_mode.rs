use crate::models::{LiquidBlock, LiquidBlockKind, LiquidDocument};
use crate::text::extract::{is_likely_image_only, normalize_extracted_text};

pub const LIQUID_MODE_DISCLAIMER: &str =
    "Liquid Mode reflows extracted text for comfortable mobile reading. Exact page layout, tables, multi-column positioning, and mathematical notation may differ from the original PDF.";

pub const LIQUID_MODE_SCANNED_NOTICE: &str =
    "Liquid Mode and searchable text are unavailable because this PDF appears to be scanned or image-only. Swadhyay Reader does not perform OCR.";

/// Converts extracted page texts into reflowable blocks preserving paragraph
/// and heading order. Honest about image-only PDFs — never claims OCR.
pub fn build_liquid_document(pages_text: &[String]) -> LiquidDocument {
    if is_likely_image_only(pages_text) {
        return LiquidDocument {
            available: false,
            blocks: Vec::new(),
            disclaimer: LIQUID_MODE_DISCLAIMER.to_string(),
            unavailable_reason: Some(LIQUID_MODE_SCANNED_NOTICE.to_string()),
        };
    }

    let mut blocks = Vec::new();
    for (page_idx, raw_page) in pages_text.iter().enumerate() {
        let normalized = normalize_extracted_text(raw_page);
        for chunk in normalized.split("\n\n") {
            let trimmed = chunk.trim();
            if trimmed.is_empty() {
                continue;
            }
            let single_line = !trimmed.contains('\n');
            let char_count = trimmed.chars().count();
            let kind = if trimmed.starts_with("- ")
                || trimmed.starts_with("• ")
                || trimmed.starts_with("* ")
            {
                LiquidBlockKind::ListItem
            } else if single_line
                && char_count <= 72
                && !trimmed.ends_with('.')
                && !trimmed.ends_with('।')
            {
                LiquidBlockKind::Heading
            } else {
                LiquidBlockKind::Paragraph
            };
            blocks.push(LiquidBlock {
                page_index: page_idx as u32,
                kind,
                text: trimmed.replace('\n', " "),
            });
        }
    }

    if blocks.is_empty() {
        return LiquidDocument {
            available: false,
            blocks,
            disclaimer: LIQUID_MODE_DISCLAIMER.to_string(),
            unavailable_reason: Some(LIQUID_MODE_SCANNED_NOTICE.to_string()),
        };
    }

    LiquidDocument {
        available: true,
        blocks,
        disclaimer: LIQUID_MODE_DISCLAIMER.to_string(),
        unavailable_reason: None,
    }
}
