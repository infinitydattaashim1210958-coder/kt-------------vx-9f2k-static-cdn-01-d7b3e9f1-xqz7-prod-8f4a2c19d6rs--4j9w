use crate::error::ReaderError;
use crate::models::{SignaturePlacement, SignatureStatus};

pub const ELECTRONIC_SIGNATURE_DISCLAIMER: &str =
    "A finger-drawn signature is a visual electronic signature appearance only. It does NOT provide cryptographic certificate identity validation or PAdES digital signing.";

pub fn validate_signature_placement(
    placement: SignaturePlacement,
    page_count: u32,
) -> Result<SignaturePlacement, ReaderError> {
    if placement.page_index >= page_count {
        return Err(ReaderError::PageOutOfRange {
            page_index: placement.page_index,
            page_count,
        });
    }
    if placement.signature_id.trim().is_empty() {
        return Err(ReaderError::SignatureError {
            message: "Signature id must not be empty".to_string(),
        });
    }
    if ![
        placement.x_ratio,
        placement.y_ratio,
        placement.width_ratio,
        placement.height_ratio,
    ]
    .iter()
    .all(|v| v.is_finite())
    {
        return Err(ReaderError::SignatureError {
            message: "Signature coordinates must be finite".to_string(),
        });
    }
    if placement.width_ratio <= 0.02
        || placement.height_ratio <= 0.01
        || placement.x_ratio < 0.0
        || placement.y_ratio < 0.0
        || placement.x_ratio + placement.width_ratio > 1.001
        || placement.y_ratio + placement.height_ratio > 1.001
    {
        return Err(ReaderError::SignatureError {
            message: "Signature placement must fit within page bounds".to_string(),
        });
    }
    // Never misrepresent a hand-drawn appearance as a cryptographic PAdES signature.
    Ok(SignaturePlacement {
        is_cryptographic_pades: false,
        ..placement
    })
}

pub fn signature_status_message(status: SignatureStatus) -> &'static str {
    match status {
        SignatureStatus::None => "No cryptographic signature detected.",
        SignatureStatus::PresentNotVerified => {
            "Cryptographic signature field detected, but certificate chain verification is not performed in the free reader. Modifying this file may invalidate the signature; save a separate copy."
        }
        SignatureStatus::Valid => "Signature validated.",
        SignatureStatus::Invalid => "Signature validation failed; document may have been modified.",
        SignatureStatus::Unknown => "Signature status could not be determined.",
    }
}
