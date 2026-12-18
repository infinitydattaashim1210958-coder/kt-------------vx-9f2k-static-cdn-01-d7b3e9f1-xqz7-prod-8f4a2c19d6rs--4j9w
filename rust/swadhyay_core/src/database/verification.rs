use std::fs::File;
use std::io::Read;
use std::path::Path;

use rusqlite::Connection;
use sha2::{Digest, Sha256};

use crate::database::connection::{has_table, open_readonly};
use crate::error::EngineError;
use crate::models::DatabaseReport;

pub const EXPECTED_VEDA_COUNT: i32 = 4;
pub const EXPECTED_MANTRA_COUNT: i32 = 20_380;
pub const EXPECTED_KANDA_COUNT: i32 = 6;
pub const EXPECTED_SHLOKA_COUNT: i32 = 17_802;

fn count_rows(conn: &Connection, table: &str) -> Result<i32, EngineError> {
    let sql = format!("SELECT COUNT(*) FROM {table}");
    Ok(conn.query_row(&sql, [], |r| r.get(0))?)
}

pub fn verify_core_and_ramayana(
    core_path: &Path,
    ramayana_path: &Path,
) -> Result<DatabaseReport, EngineError> {
    let core_conn = open_readonly(core_path)?;
    let ram_conn = open_readonly(ramayana_path)?;

    let core_tables_ok = has_table(&core_conn, "vedas")?
        && has_table(&core_conn, "mantras")?
        && has_table(&core_conn, "scholars")?
        && has_table(&core_conn, "scholar_fields")?
        && has_table(&core_conn, "bhashya_presence")?
        && has_table(&core_conn, "search_index")?;

    let ramayana_tables_ok = has_table(&ram_conn, "kandas")?
        && has_table(&ram_conn, "sargas")?
        && has_table(&ram_conn, "shlokas")?
        && has_table(&ram_conn, "shlokas_fts")?;

    let core_veda_count = count_rows(&core_conn, "vedas")?;
    let core_mantra_count = count_rows(&core_conn, "mantras")?;
    let ramayana_kanda_count = count_rows(&ram_conn, "kandas")?;
    let ramayana_shloka_count = count_rows(&ram_conn, "shlokas")?;

    let counts_ok = core_veda_count == EXPECTED_VEDA_COUNT
        && core_mantra_count == EXPECTED_MANTRA_COUNT
        && ramayana_kanda_count == EXPECTED_KANDA_COUNT
        && ramayana_shloka_count == EXPECTED_SHLOKA_COUNT;

    let ok = core_tables_ok && ramayana_tables_ok && counts_ok;
    let details = if ok {
        format!(
            "verified: vedas={core_veda_count}, mantras={core_mantra_count}, \
             kandas={ramayana_kanda_count}, shlokas={ramayana_shloka_count}"
        )
    } else {
        format!(
            "mismatch: core_tables_ok={core_tables_ok}, ramayana_tables_ok={ramayana_tables_ok}, \
             vedas={core_veda_count}, mantras={core_mantra_count}, \
             kandas={ramayana_kanda_count}, shlokas={ramayana_shloka_count}"
        )
    };

    Ok(DatabaseReport {
        core_mantra_count,
        core_veda_count,
        ramayana_shloka_count,
        ramayana_kanda_count,
        core_tables_ok,
        ramayana_tables_ok,
        ok,
        details,
    })
}

pub fn sha256_file_hex(path: &Path) -> Result<String, EngineError> {
    if !path.exists() {
        return Err(EngineError::MissingFile {
            path: path.display().to_string(),
        });
    }
    let mut file = File::open(path)?;
    let mut hasher = Sha256::new();
    let mut buf = [0u8; 65_536];
    loop {
        let n = file.read(&mut buf)?;
        if n == 0 {
            break;
        }
        hasher.update(&buf[..n]);
    }
    Ok(hex::encode(hasher.finalize()))
}

pub fn verify_sha256_file(path: &Path, expected_hex: &str) -> Result<bool, EngineError> {
    let trimmed = expected_hex.trim();
    let normalized_expected = trimmed
        .strip_prefix("sha256:")
        .unwrap_or(trimmed)
        .to_ascii_lowercase();
    if normalized_expected.len() != 64 {
        let len = normalized_expected.len();
        return Err(EngineError::Validation {
            msg: format!("Invalid SHA-256 hex digest length: {len}"),
        });
    }
    let actual = sha256_file_hex(path)?;
    Ok(actual == normalized_expected)
}

/// Runs SQLite `PRAGMA quick_check` on a pack or DB file to catch truncated/corrupt files.
pub fn verify_sqlite_quick_check(path: &Path) -> Result<bool, EngineError> {
    let conn: Connection = open_readonly(path)?;
    let res: String = conn.query_row("PRAGMA quick_check", [], |r| r.get(0))?;
    Ok(res.eq_ignore_ascii_case("ok"))
}
