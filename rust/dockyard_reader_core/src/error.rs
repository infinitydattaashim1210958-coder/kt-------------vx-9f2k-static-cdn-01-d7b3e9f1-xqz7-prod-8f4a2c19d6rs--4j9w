use thiserror::Error;

/// Typed, user-safe errors exported across UniFFI.
/// Messages never include document text, passwords, form values, signatures, or private URIs.
#[derive(Debug, Error, Clone, PartialEq, Eq, uniffi::Error)]
pub enum ReaderError {
    #[error("PDF rendering backend is unavailable: {message}")]
    BackendUnavailable { message: String },

    #[error("Document handle is invalid or already closed")]
    InvalidHandle,

    #[error("Document could not be opened: {message}")]
    OpenFailed { message: String },

    #[error("Document requires a password")]
    PasswordRequired,

    #[error("Provided password was rejected")]
    InvalidPassword,

    #[error("File is not a valid PDF document")]
    InvalidPdfFormat,

    #[error("Document is damaged or truncated: {message}")]
    MalformedDocument { message: String },

    #[error("Document limit exceeded: {message}")]
    LimitExceeded { message: String },

    #[error("Page index out of range: {page_index} (page count: {page_count})")]
    PageOutOfRange { page_index: u32, page_count: u32 },

    #[error("Requested operation is not supported for this document: {message}")]
    Unsupported { message: String },

    #[error("Annotation error: {message}")]
    AnnotationError { message: String },

    #[error("Form error: {message}")]
    FormError { message: String },

    #[error("Signature error: {message}")]
    SignatureError { message: String },

    #[error("Save failed while keeping original intact: {message}")]
    SaveFailed { message: String },

    #[error("Operation was cancelled")]
    Cancelled,

    #[error("I/O error: {message}")]
    IoError { message: String },

    #[error("Invalid input: {message}")]
    InvalidInput { message: String },
}
