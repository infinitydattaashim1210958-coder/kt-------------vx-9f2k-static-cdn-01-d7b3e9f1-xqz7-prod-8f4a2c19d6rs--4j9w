use rusqlite::{params, Connection};

use crate::database::connection::has_table;
use crate::error::EngineError;
use crate::models::SearchHitRecord;

/// Builds a crash-safe FTS5 MATCH expression with per-token prefix matching,
/// matching Kotlin SearchRepository.escapeFtsQuery byte-for-byte.
pub fn escape_fts_query(query: &str) -> String {
    query
        .split_whitespace()
        .filter(|t| !t.is_empty())
        .map(|token| format!("\"{}\"*", token.replace('"', "\"\"")))
        .collect::<Vec<_>>()
        .join(" ")
}

/// Escapes `\` , `%`, and `_` for a SQLite LIKE query using `ESCAPE '\'`.
pub fn escape_like(query: &str) -> String {
    query
        .replace('\\', "\\\\")
        .replace('%', "\\%")
        .replace('_', "\\_")
}

pub fn search_vedas(
    conn: &Connection,
    query: &str,
    limit: i32,
) -> Result<Vec<SearchHitRecord>, EngineError> {
    let q = query.trim();
    if q.encode_utf16().count() < 2 || limit <= 0 {
        return Ok(Vec::new());
    }

    if has_table(conn, "search_index")? {
        let fts = escape_fts_query(q);
        if fts.is_empty() {
            return Ok(Vec::new());
        }
        let sql = "SELECT m.id, m.veda_id, m.level1, m.level2, m.mantra_no, \
                   substr(m.sanskrit_text, 1, 80) \
                   FROM mantras m \
                   JOIN search_index si ON si.rowid = m.id \
                   WHERE search_index MATCH ?1 \
                   LIMIT ?2";
        if let Ok(mut stmt) = conn.prepare(sql) {
            if let Ok(mapped) = stmt.query_map(params![fts, limit], |row| {
                let id: i32 = row.get(0)?;
                let veda_id: i32 = row.get(1)?;
                let l1: Option<i32> = row.get(2)?;
                let l2: Option<i32> = row.get(3)?;
                let no: Option<i32> = row.get(4)?;
                let snip: String = row.get::<_, Option<String>>(5)?.unwrap_or_default();
                let l1_s = l1.map(|v| v.to_string()).unwrap_or_else(|| "-".to_string());
                let l2_s = l2.map(|v| v.to_string()).unwrap_or_else(|| "-".to_string());
                let no_s = no.map(|v| v.to_string()).unwrap_or_else(|| "-".to_string());
                Ok(SearchHitRecord {
                    kind: "veda".to_string(),
                    corpus_id: veda_id,
                    item_id: id,
                    label: format!("Veda {veda_id} · {l1_s}/{l2_s}/{no_s}"),
                    snippet: snip,
                })
            }) {
                let hits: Vec<SearchHitRecord> = mapped.collect::<Result<Vec<_>, _>>()?;
                return Ok(hits);
            }
        }
    }

    let like_pat = format!("%{}%", escape_like(q));
    let mut stmt = conn.prepare(
        "SELECT id, veda_id, level1, level2, mantra_no, substr(sanskrit_text, 1, 80) \
         FROM mantras WHERE sanskrit_text LIKE ?1 ESCAPE '\\' LIMIT ?2",
    )?;
    let hits = stmt
        .query_map(params![like_pat, limit], |row| {
            let id: i32 = row.get(0)?;
            let veda_id: i32 = row.get(1)?;
            let l1: Option<i32> = row.get(2)?;
            let l2: Option<i32> = row.get(3)?;
            let no: Option<i32> = row.get(4)?;
            let snip: String = row.get::<_, Option<String>>(5)?.unwrap_or_default();
            let l1_s = l1.map(|v| v.to_string()).unwrap_or_else(|| "-".to_string());
            let l2_s = l2.map(|v| v.to_string()).unwrap_or_else(|| "-".to_string());
            let no_s = no.map(|v| v.to_string()).unwrap_or_else(|| "-".to_string());
            Ok(SearchHitRecord {
                kind: "veda".to_string(),
                corpus_id: veda_id,
                item_id: id,
                label: format!("Veda {veda_id} · {l1_s}/{l2_s}/{no_s}"),
                snippet: snip,
            })
        })?
        .collect::<Result<Vec<_>, _>>()?;
    Ok(hits)
}

pub fn search_ramayana(
    conn: &Connection,
    query: &str,
    limit: i32,
) -> Result<Vec<SearchHitRecord>, EngineError> {
    let q = query.trim();
    if q.encode_utf16().count() < 2 || limit <= 0 {
        return Ok(Vec::new());
    }

    if has_table(conn, "shlokas_fts")? {
        let fts = escape_fts_query(q);
        if fts.is_empty() {
            return Ok(Vec::new());
        }
        let sql = "SELECT s.id, s.kanda_id, s.sarga_id, substr(s.sanskrit, 1, 80) \
                   FROM shlokas s \
                   JOIN shlokas_fts fts ON fts.rowid = s.id \
                   WHERE shlokas_fts MATCH ?1 \
                   LIMIT ?2";
        if let Ok(mut stmt) = conn.prepare(sql) {
            if let Ok(mapped) = stmt.query_map(params![fts, limit], |row| {
                let id: i32 = row.get(0)?;
                let kanda_id: i32 = row.get(1)?;
                let sarga_id: i32 = row.get(2)?;
                let snip: String = row.get::<_, Option<String>>(3)?.unwrap_or_default();
                Ok(SearchHitRecord {
                    kind: "ramayana".to_string(),
                    corpus_id: kanda_id,
                    item_id: id,
                    label: format!("Kanda {kanda_id} · Sarga {sarga_id}"),
                    snippet: snip,
                })
            }) {
                let hits: Vec<SearchHitRecord> = mapped.collect::<Result<Vec<_>, _>>()?;
                return Ok(hits);
            }
        }
    }

    let like_pat = format!("%{}%", escape_like(q));
    let mut stmt = conn.prepare(
        "SELECT id, kanda_id, sarga_id, substr(sanskrit, 1, 80) \
         FROM shlokas WHERE sanskrit LIKE ?1 ESCAPE '\\' LIMIT ?2",
    )?;
    let hits = stmt
        .query_map(params![like_pat, limit], |row| {
            let id: i32 = row.get(0)?;
            let kanda_id: i32 = row.get(1)?;
            let sarga_id: i32 = row.get(2)?;
            let snip: String = row.get::<_, Option<String>>(3)?.unwrap_or_default();
            Ok(SearchHitRecord {
                kind: "ramayana".to_string(),
                corpus_id: kanda_id,
                item_id: id,
                label: format!("Kanda {kanda_id} · Sarga {sarga_id}"),
                snippet: snip,
            })
        })?
        .collect::<Result<Vec<_>, _>>()?;
    Ok(hits)
}

pub fn search_scriptures(
    core_conn: &Connection,
    ram_conn: &Connection,
    query: &str,
    limit: i32,
) -> Result<Vec<SearchHitRecord>, EngineError> {
    let q = query.trim();
    if q.encode_utf16().count() < 2 || limit <= 0 {
        return Ok(Vec::new());
    }
    let mut hits = search_vedas(core_conn, q, limit)?;
    let remaining = limit - (hits.len() as i32);
    if remaining > 0 {
        hits.extend(search_ramayana(ram_conn, q, remaining)?);
    }
    Ok(hits)
}
