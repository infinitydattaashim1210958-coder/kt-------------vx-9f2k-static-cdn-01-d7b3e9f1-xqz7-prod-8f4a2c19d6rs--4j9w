use dockyard_reader_core::models::ReaderLimits;
use dockyard_reader_core::models::SaveStrategy;
use dockyard_reader_core::security::sanitization::validate_pdf_header;
use dockyard_reader_core::storage::save::{decide_save_strategy, write_verified_copy};
use dockyard_reader_core::DockyardReaderEngine;

#[test]
fn rejects_non_pdf_header() {
    assert!(validate_pdf_header(b"PK\x03\x04not a pdf").is_err());
    assert!(validate_pdf_header(b"%PDF-1.7\n").is_ok());
    let mut offset_header = vec![b' '; 64];
    offset_header.extend_from_slice(b"%PDF-1.4\n");
    assert!(validate_pdf_header(&offset_header).is_ok());
}

#[test]
fn signed_pdf_forces_save_copy_warning() {
    let decision = decide_save_strategy(true, true, true, true, true);
    assert_eq!(decision.strategy, SaveStrategy::SaveCopyViaCreateDocument);
    assert!(decision.requires_signed_pdf_warning);
}

#[test]
fn readonly_provider_uses_sidecar_only() {
    let decision = decide_save_strategy(false, false, true, false, true);
    assert_eq!(decision.strategy, SaveStrategy::SidecarOnly);
    assert!(!decision.requires_signed_pdf_warning);
}

#[test]
fn overwrite_requires_explicit_user_confirmation() {
    let unconfirmed = decide_save_strategy(true, true, true, false, false);
    assert_eq!(
        unconfirmed.strategy,
        SaveStrategy::SaveCopyViaCreateDocument
    );
    let confirmed = decide_save_strategy(true, true, true, false, true);
    assert_eq!(
        confirmed.strategy,
        SaveStrategy::OverwriteOriginalWithConfirmation
    );
}

#[test]
fn unlinked_pdfium_backend_fails_honestly_without_fallback() {
    let engine = DockyardReaderEngine::new(Some(ReaderLimits::default()));
    let info = engine.backend_info();
    assert!(!info.backend_is_pure_rust);
    assert!(!info.native_backend_ready);
    assert!(engine.close_document(999).is_err());
}

#[test]
fn write_verified_copy_writes_atomically_and_hashes() {
    let dir = std::env::temp_dir().join("dockyard_reader_save_test");
    let dest = dir.join("verified_copy.pdf");
    let bytes = b"%PDF-1.7\n1 0 obj <<>> endobj\n%%EOF\n";
    let res = write_verified_copy(&dest, bytes, 1).expect("verified copy write");
    assert!(res.saved_to_copy);
    assert!(!res.saved_to_original);
    assert_eq!(res.verified_page_count, Some(1));
    assert!(res.output_sha256.is_some());
    let _ = std::fs::remove_dir_all(&dir);
}
