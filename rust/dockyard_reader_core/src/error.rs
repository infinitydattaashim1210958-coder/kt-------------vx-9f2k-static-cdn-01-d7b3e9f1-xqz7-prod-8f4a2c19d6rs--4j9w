use thiserror::Error;

/// Typed, user-safe errors exported across UniFFI.
/// Messages never include document text, passwords, form values, signatures, or private URIs.
#[derive(Debug, Error, Clone, PartialEq, Eq, uniffi::Error)]
pub enum ReaderError {
    #[error("PDF rendering backend is unavailable: {detail}")]
    BackendUnavailable { detail: String },

    #[error("Document handle is invalid or already closed")]
    InvalidHandle,

    #[error("Document could not be opened: {detail}")]
    OpenFailed { detail: String },

    #[error("Document requires a password")]
    PasswordRequired,

    #[error("Provided password was rejected")]
    InvalidPassword,

    #[error("File is not a valid PDF document")]
    InvalidPdfFormat,

    #[error("Document is damaged or truncated: {detail}")]
    MalformedDocument { detail: String },

    #[error("Document limit exceeded: {detail}")]
    LimitExceeded { detail: String },

    #[error("Page index out of range: {page_index} (page count: {page_count})")]
    PageOutOfRange { page_index: u32, page_count: u32 },

    #[error("Requested operation is not supported for this document: {detail}")]
    Unsupported { detail: String },

    #[error("Annotation error: {detail}")]
    AnnotationError { detail: String },

    #[error("Form error: {detail}")]
    FormError { detail: String },

    #[error("Signature error: {detail}")]
    SignatureError { detail: String },

    #[error("Save failed while keeping original intact: {detail}")]
    SaveFailed { detail: String },

    #[error("Operation was cancelled")]
    Cancelled,

    #[error("I/O error: {detail}")]
    IoError { detail: String },

    #[error("Invalid input: {detail}")]
    InvalidInput { detail: String },
}
