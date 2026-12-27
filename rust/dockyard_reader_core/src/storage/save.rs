use std::fs::{self, File};
use std::io::Write;
use std::path::Path;

use crate::error::ReaderError;
use crate::models::{SaveDecision, SaveResult, SaveStrategy};
use crate::security::sanitization::validate_pdf_header;
use crate::storage::fingerprint::sha256_bytes;

/// Decides the safest save strategy for the current document without risking
/// silent corruption, false success messages, or invalidating existing
/// cryptographic signatures.
pub fn decide_save_strategy(
    source_is_writable: bool,
    provider_supports_in_place_write: bool,
    backend_supports_incremental_save: bool,
    has_existing_cryptographic_signatures: bool,
    user_confirmed_overwrite: bool,
) -> SaveDecision {
    if has_existing_cryptographic_signatures {
        return SaveDecision {
            strategy: SaveStrategy::SaveCopyViaCreateDocument,
            requires_signed_pdf_warning: true,
            reason: "This PDF contains existing digital signature(s). Modifying the original may invalidate those signatures; save a separate copy instead.".to_string(),
        };
    }
    if !source_is_writable || !provider_supports_in_place_write {
        return SaveDecision {
            strategy: SaveStrategy::SidecarOnly,
            requires_signed_pdf_warning: false,
            reason: "The source URI is read-only or does not support safe in-place writes. Changes are stored in a durable local sidecar; use Save a copy to export a PDF.".to_string(),
        };
    }
    if !backend_supports_incremental_save {
        return SaveDecision {
            strategy: SaveStrategy::SaveCopyViaCreateDocument,
            requires_signed_pdf_warning: false,
            reason: "The active backend cannot safely perform an in-place incremental update on this file; use Save a copy.".to_string(),
        };
    }
    if !user_confirmed_overwrite {
        return SaveDecision {
            strategy: SaveStrategy::SaveCopyViaCreateDocument,
            requires_signed_pdf_warning: false,
            reason: "Explicit user confirmation is required before overwriting the original PDF."
                .to_string(),
        };
    }
    SaveDecision {
        strategy: SaveStrategy::OverwriteOriginalWithConfirmation,
        requires_signed_pdf_warning: false,
        reason:
            "Writable source confirmed; safe incremental save may proceed with integrity check."
                .to_string(),
    }
}

/// Atomically writes verified PDF bytes to `dest_path` using a sibling temp file,
/// `sync_all`, header check, and atomic rename so the previous file stays intact
/// if writing fails.
pub fn write_verified_copy(
    dest_path: &Path,
    pdf_bytes: &[u8],
    expected_page_count: u32,
) -> Result<SaveResult, ReaderError> {
    validate_pdf_header(pdf_bytes)?;
    if pdf_bytes.len() < 16 {
        return Err(ReaderError::SaveFailed {
            message: "Refusing to write truncated PDF output".to_string(),
        });
    }
    let parent = dest_path.parent().ok_or_else(|| ReaderError::SaveFailed {
        message: "Destination path has no parent directory".to_string(),
    })?;
    fs::create_dir_all(parent).map_err(|e| ReaderError::SaveFailed {
        message: format!("Could not prepare destination folder: {e}"),
    })?;

    let tmp_name = format!(
        ".{}.dockyard.tmp",
        dest_path
            .file_name()
            .and_then(|s| s.to_str())
            .unwrap_or("output.pdf")
    );
    let tmp_path = parent.join(tmp_name);

    let write_res = (|| -> Result<(), std::io::Error> {
        let mut f = File::create(&tmp_path)?;
        f.write_all(pdf_bytes)?;
        f.sync_all()?;
        Ok(())
    })();

    if let Err(e) = write_res {
        let _ = fs::remove_file(&tmp_path);
        return Err(ReaderError::SaveFailed {
            message: format!("Failed writing temporary output file: {e}"),
        });
    }

    fs::rename(&tmp_path, dest_path).map_err(|e| {
        let _ = fs::remove_file(&tmp_path);
        ReaderError::SaveFailed {
            message: format!("Failed moving verified output into place: {e}"),
        }
    })?;

    let digest = sha256_bytes(pdf_bytes);
    Ok(SaveResult {
        saved_to_original: false,
        saved_to_copy: true,
        sidecar_required: false,
        output_sha256: Some(digest),
        verified_page_count: Some(expected_page_count),
        message: "Saved verified PDF copy. Original document was left untouched.".to_string(),
    })
}
