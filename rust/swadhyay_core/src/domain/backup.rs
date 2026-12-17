use serde_json::Value;
use sha2::{Digest, Sha256};

use crate::error::EngineError;
use crate::models::BackupValidationRecord;

pub const MIN_SUPPORTED_SCHEMA_VERSION: i64 = 1;
pub const CURRENT_SCHEMA_VERSION: i64 = 1;

pub fn sha256_hex(input: &str) -> String {
    let mut hasher = Sha256::new();
    hasher.update(input.as_bytes());
    hex::encode(hasher.finalize())
}

/// Validates schemaVersion, accountSubjectId, and optional SHA-256 content digest
/// matching Kotlin BackupSerializer.fromJson().
pub fn validate_backup_json(json: &str) -> BackupValidationRecord {
    let parsed: Value = match serde_json::from_str(json) {
        Ok(v) => v,
        Err(e) => {
            return BackupValidationRecord {
                valid: false,
                reason: format!("Invalid backup JSON: {e}"),
            }
        }
    };

    let Some(obj) = parsed.as_object() else {
        return BackupValidationRecord {
            valid: false,
            reason: "Backup root must be a JSON object".to_string(),
        };
    };

    let Some(version) = obj.get("schemaVersion").and_then(Value::as_i64) else {
        return BackupValidationRecord {
            valid: false,
            reason: "Missing schemaVersion".to_string(),
        };
    };

    if !(MIN_SUPPORTED_SCHEMA_VERSION..=CURRENT_SCHEMA_VERSION).contains(&version) {
        return BackupValidationRecord {
            valid: false,
            reason: format!(
                "Unsupported schema version {version} (supported {MIN_SUPPORTED_SCHEMA_VERSION}..{CURRENT_SCHEMA_VERSION})"
            ),
        };
    }

    if let Some(stored_hash) = obj.get("contentSha256").and_then(Value::as_str) {
        if !stored_hash.trim().is_empty() {
            let mut copy = serde_json::Map::with_capacity(obj.len());
            for (k, v) in obj {
                if k != "contentSha256" {
                    copy.insert(k.clone(), v.clone());
                }
            }
            let canonical = match serde_json::to_string(&Value::Object(copy)) {
                Ok(s) => s,
                Err(e) => {
                    return BackupValidationRecord {
                        valid: false,
                        reason: format!("Failed to re-serialize backup: {e}"),
                    }
                }
            };
            let expected = sha256_hex(&canonical);
            let expected_slash_escaped = sha256_hex(&canonical.replace('/', "\\/"));
            if !expected.eq_ignore_ascii_case(stored_hash)
                && !expected_slash_escaped.eq_ignore_ascii_case(stored_hash)
            {
                return BackupValidationRecord {
                    valid: false,
                    reason: "Integrity check failed (contentSha256 mismatch)".to_string(),
                };
            }
        }
    }

    let account_id = obj
        .get("accountSubjectId")
        .and_then(Value::as_str)
        .unwrap_or("");
    if account_id.trim().is_empty() {
        return BackupValidationRecord {
            valid: false,
            reason: "Missing accountSubjectId".to_string(),
        };
    }

    if obj.get("createdAt").and_then(Value::as_i64).is_none() {
        return BackupValidationRecord {
            valid: false,
            reason: "Missing createdAt".to_string(),
        };
    }

    BackupValidationRecord {
        valid: true,
        reason: String::new(),
    }
}

/// Inserts/updates `contentSha256` on a backup JSON object matching BackupSerializer.toJson().
pub fn sign_backup_json(json: &str) -> Result<String, EngineError> {
    let mut val: Value = serde_json::from_str(json)?;
    let obj = val.as_object_mut().ok_or_else(|| EngineError::Validation {
        msg: "Backup root must be a JSON object".to_string(),
    })?;
    obj.remove("contentSha256");
    let canonical = serde_json::to_string(&*obj)?;
    let digest = sha256_hex(&canonical);
    obj.insert("contentSha256".to_string(), Value::String(digest));
    Ok(serde_json::to_string(&val)?)
}
