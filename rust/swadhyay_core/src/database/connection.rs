use std::path::Path;

use rusqlite::{Connection, OpenFlags};

use crate::error::EngineError;

/// Opens an existing SQLite database strictly read-only.
/// Never creates missing database files or mutates read-only corpus DBs.
pub fn open_readonly(path: &Path) -> Result<Connection, EngineError> {
    if !path.exists() {
        return Err(EngineError::MissingFile {
            path: path.display().to_string(),
        });
    }
    let flags = OpenFlags::SQLITE_OPEN_READ_ONLY | OpenFlags::SQLITE_OPEN_NO_MUTEX;
    let conn = Connection::open_with_flags(path, flags)?;
    // Apply read-only enforcement at SQLite connection level as defense in depth.
    conn.execute_batch("PRAGMA query_only = ON;")?;
    Ok(conn)
}

/// Checks whether a table or virtual table exists in `sqlite_master`.
pub fn has_table(conn: &Connection, name: &str) -> Result<bool, EngineError> {
    let exists: i32 = conn.query_row(
        "SELECT COUNT(*) FROM sqlite_master WHERE type IN ('table', 'view') AND name = ?1",
        [name],
        |row| row.get(0),
    )?;
    Ok(exists > 0)
}
