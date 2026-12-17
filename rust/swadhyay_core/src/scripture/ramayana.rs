use rusqlite::{params, Connection, OptionalExtension};

use crate::error::EngineError;
use crate::models::{KandaRecord, ShlokaRecord};

fn map_shloka(row: &rusqlite::Row<'_>) -> rusqlite::Result<ShlokaRecord> {
    Ok(ShlokaRecord {
        id: row.get("id")?,
        kanda_id: row.get("kanda_id")?,
        sarga_id: row.get("sarga_id")?,
        sarga_chapter: row.get("sarga_chapter")?,
        kanda_name: row.get("kanda_name")?,
        sanskrit: row.get("sanskrit")?,
    })
}

pub fn get_kandas(conn: &Connection) -> Result<Vec<KandaRecord>, EngineError> {
    let mut stmt = conn.prepare(
        "SELECT id, name, english_name, sarga_count FROM kandas ORDER BY id",
    )?;
    let rows = stmt
        .query_map([], |row| {
            Ok(KandaRecord {
                id: row.get(0)?,
                name: row.get(1)?,
                english_name: row.get(2)?,
                sarga_count: row.get(3)?,
            })
        })?
        .collect::<Result<Vec<_>, _>>()?;
    Ok(rows)
}

pub fn get_shloka_by_id(conn: &Connection, id: i32) -> Result<Option<ShlokaRecord>, EngineError> {
    let mut stmt = conn.prepare(
        "SELECT s.id, s.kanda_id, s.sarga_id, sg.chapter AS sarga_chapter, \
         k.name AS kanda_name, s.sanskrit \
         FROM shlokas s \
         JOIN kandas k ON k.id = s.kanda_id \
         JOIN sargas sg ON sg.id = s.sarga_id \
         WHERE s.id = ?1 LIMIT 1",
    )?;
    Ok(stmt.query_row([id], map_shloka).optional()?)
}

pub fn get_next_shloka(
    conn: &Connection,
    kanda_id: i32,
    current_id: i32,
) -> Result<Option<ShlokaRecord>, EngineError> {
    let mut stmt = conn.prepare(
        "SELECT s.id, s.kanda_id, s.sarga_id, sg.chapter AS sarga_chapter, \
         k.name AS kanda_name, s.sanskrit \
         FROM shlokas s \
         JOIN kandas k ON k.id = s.kanda_id \
         JOIN sargas sg ON sg.id = s.sarga_id \
         WHERE s.kanda_id = ?1 AND s.id > ?2 ORDER BY s.id LIMIT 1",
    )?;
    let res = stmt.query_row(params![kanda_id, current_id], map_shloka);
    Ok(res.optional()?)
}

pub fn get_prev_shloka(
    conn: &Connection,
    kanda_id: i32,
    current_id: i32,
) -> Result<Option<ShlokaRecord>, EngineError> {
    let mut stmt = conn.prepare(
        "SELECT s.id, s.kanda_id, s.sarga_id, sg.chapter AS sarga_chapter, \
         k.name AS kanda_name, s.sanskrit \
         FROM shlokas s \
         JOIN kandas k ON k.id = s.kanda_id \
         JOIN sargas sg ON sg.id = s.sarga_id \
         WHERE s.kanda_id = ?1 AND s.id < ?2 ORDER BY s.id DESC LIMIT 1",
    )?;
    let res = stmt.query_row(params![kanda_id, current_id], map_shloka);
    Ok(res.optional()?)
}

pub fn get_sarga_options(conn: &Connection, kanda_id: i32) -> Result<Vec<i32>, EngineError> {
    let mut stmt = conn.prepare(
        "SELECT chapter FROM sargas WHERE kanda_id = ?1 ORDER BY chapter, id",
    )?;
    let rows = stmt
        .query_map([kanda_id], |r| r.get(0))?
        .collect::<Result<Vec<_>, _>>()?;
    Ok(rows)
}

pub fn get_shloka_id_options(conn: &Connection, sarga_id: i32) -> Result<Vec<i32>, EngineError> {
    let mut stmt = conn.prepare("SELECT id FROM shlokas WHERE sarga_id = ?1 ORDER BY id")?;
    let rows = stmt
        .query_map([sarga_id], |r| r.get(0))?
        .collect::<Result<Vec<_>, _>>()?;
    Ok(rows)
}
