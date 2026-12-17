use thiserror::Error;

#[derive(Debug, Error, uniffi::Error)]
pub enum EngineError {
    #[error("Database error: {msg}")]
    Database { msg: String },

    #[error("Missing file or database: {path}")]
    MissingFile { path: String },

    #[error("Validation error: {msg}")]
    Validation { msg: String },

    #[error("Integrity mismatch: {msg}")]
    Integrity { msg: String },

    #[error("Serialization error: {msg}")]
    Serialization { msg: String },
}

impl From<rusqlite::Error> for EngineError {
    fn from(err: rusqlite::Error) -> Self {
        Self::Database {
            msg: err.to_string(),
        }
    }
}

impl From<serde_json::Error> for EngineError {
    fn from(err: serde_json::Error) -> Self {
        Self::Serialization {
            msg: err.to_string(),
        }
    }
}

impl From<std::io::Error> for EngineError {
    fn from(err: std::io::Error) -> Self {
        Self::MissingFile {
            path: err.to_string(),
        }
    }
}
