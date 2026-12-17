use rusqlite::{params, Connection, OptionalExtension};

use crate::error::EngineError;
use crate::models::{MantraRecord, VedaSummaryRecord};

fn map_mantra(row: &rusqlite::Row<'_>) -> rusqlite::Result<MantraRecord> {
    let sanskrit_text: Option<String> = row.get("sanskrit_text")?;
    Ok(MantraRecord {
        id: row.get("id")?,
        veda_id: row.get("veda_id")?,
        mantra_ref_id: row.get("mantra_ref_id")?,
        level1: row.get("level1")?,
        level2: row.get("level2")?,
        level3: row.get("level3")?,
        mantra_no: row.get("mantra_no")?,
        sanskrit_text: sanskrit_text.unwrap_or_default(),
        sanskrit_swara: row.get("sanskrit_swara")?,
        devata: row.get("devata")?,
        rishi: row.get("rishi")?,
        chhanda: row.get("chhanda")?,
        swara: row.get("swara")?,
    })
}

pub fn get_veda_summaries(conn: &Connection) -> Result<Vec<VedaSummaryRecord>, EngineError> {
    let mut stmt = conn.prepare(
        "SELECT id, code, name, level1_label, level2_label, level3_label, mantra_no_label \
         FROM vedas ORDER BY id",
    )?;
    let rows = stmt
        .query_map([], |row| {
            Ok(VedaSummaryRecord {
                id: row.get(0)?,
                code: row.get(1)?,
                name: row.get(2)?,
                level1_label: row.get(3)?,
                level2_label: row.get(4)?,
                level3_label: row.get(5)?,
                mantra_no_label: row.get(6)?,
            })
        })?
        .collect::<Result<Vec<_>, _>>()?;
    Ok(rows)
}

pub fn get_first_mantra(
    conn: &Connection,
    veda_id: i32,
) -> Result<Option<MantraRecord>, EngineError> {
    let mut stmt = conn.prepare(
        "SELECT id, veda_id, mantra_ref_id, level1, level2, level3, mantra_no, \
         sanskrit_text, sanskrit_swara, devata, rishi, chhanda, swara \
         FROM mantras WHERE veda_id = ?1 ORDER BY level1, level2, level3, mantra_no, id LIMIT 1",
    )?;
    Ok(stmt.query_row([veda_id], map_mantra).optional()?)
}

pub fn get_mantra_by_id(conn: &Connection, id: i32) -> Result<Option<MantraRecord>, EngineError> {
    let mut stmt = conn.prepare(
        "SELECT id, veda_id, mantra_ref_id, level1, level2, level3, mantra_no, \
         sanskrit_text, sanskrit_swara, devata, rishi, chhanda, swara \
         FROM mantras WHERE id = ?1 LIMIT 1",
    )?;
    Ok(stmt.query_row([id], map_mantra).optional()?)
}

pub fn get_next_mantra(
    conn: &Connection,
    veda_id: i32,
    current_id: i32,
) -> Result<Option<MantraRecord>, EngineError> {
    let mut stmt = conn.prepare(
        "SELECT id, veda_id, mantra_ref_id, level1, level2, level3, mantra_no, \
         sanskrit_text, sanskrit_swara, devata, rishi, chhanda, swara \
         FROM mantras WHERE veda_id = ?1 AND id > ?2 ORDER BY id LIMIT 1",
    )?;
    let res = stmt.query_row(params![veda_id, current_id], map_mantra);
    Ok(res.optional()?)
}

pub fn get_prev_mantra(
    conn: &Connection,
    veda_id: i32,
    current_id: i32,
) -> Result<Option<MantraRecord>, EngineError> {
    let mut stmt = conn.prepare(
        "SELECT id, veda_id, mantra_ref_id, level1, level2, level3, mantra_no, \
         sanskrit_text, sanskrit_swara, devata, rishi, chhanda, swara \
         FROM mantras WHERE veda_id = ?1 AND id < ?2 ORDER BY id DESC LIMIT 1",
    )?;
    let res = stmt.query_row(params![veda_id, current_id], map_mantra);
    Ok(res.optional()?)
}

pub fn get_level1_list(conn: &Connection, veda_id: i32) -> Result<Vec<i32>, EngineError> {
    let mut stmt = conn.prepare(
        "SELECT DISTINCT level1 FROM mantras \
         WHERE veda_id = ?1 AND level1 IS NOT NULL ORDER BY level1",
    )?;
    let rows = stmt
        .query_map([veda_id], |r| r.get(0))?
        .collect::<Result<Vec<_>, _>>()?;
    Ok(rows)
}

pub fn get_level2_list(
    conn: &Connection,
    veda_id: i32,
    level1: i32,
) -> Result<Vec<i32>, EngineError> {
    let mut stmt = conn.prepare(
        "SELECT DISTINCT level2 FROM mantras \
         WHERE veda_id = ?1 AND level1 = ?2 AND level2 IS NOT NULL ORDER BY level2",
    )?;
    let rows = stmt
        .query_map(params![veda_id, level1], |r| r.get(0))?
        .collect::<Result<Vec<_>, _>>()?;
    Ok(rows)
}

pub fn get_level3_list(
    conn: &Connection,
    veda_id: i32,
    level1: i32,
    level2: i32,
) -> Result<Vec<i32>, EngineError> {
    let mut stmt = conn.prepare(
        "SELECT DISTINCT level3 FROM mantras \
         WHERE veda_id = ?1 AND level1 = ?2 AND level2 = ?3 \
         AND level3 IS NOT NULL ORDER BY level3",
    )?;
    let rows = stmt
        .query_map(params![veda_id, level1, level2], |r| r.get(0))?
        .collect::<Result<Vec<_>, _>>()?;
    Ok(rows)
}

pub fn get_mantra_no_list(
    conn: &Connection,
    veda_id: i32,
    level1: Option<i32>,
    level2: Option<i32>,
    level3: Option<i32>,
) -> Result<Vec<i32>, EngineError> {
    let mut stmt = conn.prepare(
        "SELECT DISTINCT mantra_no FROM mantras \
         WHERE veda_id = ?1 \
           AND (?2 IS NULL OR level1 = ?2) \
           AND (?3 IS NULL OR level2 = ?3) \
           AND (?4 IS NULL OR level3 = ?4) \
           AND mantra_no IS NOT NULL \
         ORDER BY mantra_no",
    )?;
    let rows = stmt
        .query_map(params![veda_id, level1, level2, level3], |r| r.get(0))?
        .collect::<Result<Vec<_>, _>>()?;
    Ok(rows)
}

pub fn get_mantra_at(
    conn: &Connection,
    veda_id: i32,
    level1: Option<i32>,
    level2: Option<i32>,
    level3: Option<i32>,
    mantra_no: i32,
) -> Result<Option<MantraRecord>, EngineError> {
    let mut stmt = conn.prepare(
        "SELECT id, veda_id, mantra_ref_id, level1, level2, level3, mantra_no, \
         sanskrit_text, sanskrit_swara, devata, rishi, chhanda, swara \
         FROM mantras \
         WHERE veda_id = ?1 \
           AND (?2 IS NULL OR level1 = ?2) \
           AND (?3 IS NULL OR level2 = ?3) \
           AND (?4 IS NULL OR level3 = ?4) \
           AND mantra_no = ?5 \
         LIMIT 1",
    )?;
    let p = params![veda_id, level1, level2, level3, mantra_no];
    Ok(stmt.query_row(p, map_mantra).optional()?)
}
