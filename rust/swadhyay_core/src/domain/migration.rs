use std::path::Path;

use regex::Regex;
use rusqlite::{params, Connection, OptionalExtension};
use serde_json::Value;

use crate::database::connection::open_readonly;
use crate::error::EngineError;
use crate::models::{LegacyBookmarkRecord, LegacyPositionRecord, ResolvedIdentity};

pub fn parba_no_from_legacy_id(legacy_id: i32) -> Option<i32> {
    if (301..=318).contains(&legacy_id) {
        Some(legacy_id - 300)
    } else {
        None
    }
}

pub fn parse_ramayana_ref(ref_str: &str) -> Option<(i32, i32, i32)> {
    let pattern = r"^K(\d+)\.S(\d+)\.(\d+)$";
    let re = Regex::new(pattern).expect("valid ramayana ref regex");
    let caps = re.captures(ref_str)?;
    let k = caps[1].parse::<i32>().ok()?;
    let s = caps[2].parse::<i32>().ok()?;
    let id = caps[3].parse::<i32>().ok()?;
    Some((k, s, id))
}

pub fn parse_legacy_bookmarks(json: &str) -> Result<Vec<LegacyBookmarkRecord>, EngineError> {
    let val: Value = serde_json::from_str(json)?;
    let arr = val.as_array().ok_or_else(|| EngineError::Validation {
        msg: "Legacy bookmarks JSON must be an array".to_string(),
    })?;

    let mut out = Vec::with_capacity(arr.len());
    for item in arr {
        let Some(o) = item.as_object() else {
            continue;
        };
        out.push(LegacyBookmarkRecord {
            id: o.get("id").and_then(Value::as_str).map(String::from),
            hash: o
                .get("hash")
                .and_then(Value::as_str)
                .unwrap_or_default()
                .to_string(),
            title: o.get("title").and_then(Value::as_str).map(String::from),
            note: o.get("note").and_then(Value::as_str).map(String::from),
            scroll_percent: o
                .get("scrollPercent")
                .and_then(Value::as_i64)
                .map(|n| n as i32),
            created_at: o.get("createdAt").and_then(Value::as_i64).unwrap_or(0),
        });
    }
    Ok(out)
}

pub fn parse_legacy_reading_positions(
    json: &str,
) -> Result<Vec<LegacyPositionRecord>, EngineError> {
    let val: Value = serde_json::from_str(json)?;
    let obj = val.as_object().ok_or_else(|| EngineError::Validation {
        msg: "Legacy reading positions JSON must be an object".to_string(),
    })?;

    let mut out = Vec::with_capacity(obj.len());
    for (k, v) in obj {
        let Some(o) = v.as_object() else {
            continue;
        };
        out.push(LegacyPositionRecord {
            scripture_key: k.clone(),
            hash: o
                .get("hash")
                .and_then(Value::as_str)
                .unwrap_or_default()
                .to_string(),
            title: o.get("title").and_then(Value::as_str).map(String::from),
            scroll_percent: o
                .get("scrollPercent")
                .and_then(Value::as_i64)
                .map(|n| n as i32),
            updated_at: o.get("updatedAt").and_then(Value::as_i64).unwrap_or(0),
        });
    }
    Ok(out)
}

pub fn pick_latest_reading_position(
    json: &str,
) -> Result<Option<LegacyPositionRecord>, EngineError> {
    let list = parse_legacy_reading_positions(json)?;
    Ok(list.into_iter().max_by_key(|p| p.updated_at))
}

pub fn resolve_legacy_hash(
    core_path: &Path,
    ram_path: &Path,
    packs_dir: &Path,
    raw_hash: &str,
) -> ResolvedIdentity {
    let h = raw_hash.trim_start_matches('#').trim_start_matches('/');
    let parts: Vec<&str> = h.split('/').collect();

    if parts.first().copied() == Some("mantra") && parts.len() >= 3 {
        let veda_code = parts[1];
        let mantra_ref = parts[2..].join("/");
        return resolve_veda_mantra(core_path, veda_code, &mantra_ref);
    }
    if parts.first().copied() == Some("ramayana")
        && parts.get(1).copied() == Some("shloka")
        && parts.len() >= 3
    {
        return resolve_ramayana_shloka(ram_path, parts[2]);
    }
    if parts.first().copied() == Some("mahabharata") && parts.get(1).copied() == Some("parba") {
        return resolve_mahabharata_adhyay(packs_dir, &parts);
    }
    if parts.first().copied() == Some("library") {
        return ResolvedIdentity {
            kind: "library".to_string(),
            corpus_id: -1,
            item_id: -1,
        };
    }

    ResolvedIdentity {
        kind: "unknown".to_string(),
        corpus_id: -1,
        item_id: -1,
    }
}

fn resolve_veda_mantra(core_path: &Path, veda_code: &str, mantra_ref: &str) -> ResolvedIdentity {
    let Ok(conn) = open_readonly(core_path) else {
        return ResolvedIdentity {
            kind: "veda".to_string(),
            corpus_id: -1,
            item_id: -1,
        };
    };
    let veda_id: Option<i32> = conn
        .query_row(
            "SELECT id FROM vedas WHERE code = ?1 LIMIT 1",
            [veda_code],
            |r| r.get(0),
        )
        .optional()
        .ok()
        .flatten();
    let Some(vid) = veda_id else {
        return ResolvedIdentity {
            kind: "veda".to_string(),
            corpus_id: -1,
            item_id: -1,
        };
    };
    let mantra_id: Option<i32> = conn
        .query_row(
            "SELECT id FROM mantras WHERE veda_id = ?1 AND mantra_ref_id = ?2 LIMIT 1",
            params![vid, mantra_ref],
            |r| r.get(0),
        )
        .optional()
        .ok()
        .flatten();

    ResolvedIdentity {
        kind: "veda".to_string(),
        corpus_id: vid,
        item_id: mantra_id.unwrap_or(-1),
    }
}

fn resolve_ramayana_shloka(ram_path: &Path, ref_str: &str) -> ResolvedIdentity {
    let Some((kanda_id, sarga_id, shloka_id)) = parse_ramayana_ref(ref_str) else {
        return ResolvedIdentity {
            kind: "ramayana".to_string(),
            corpus_id: -1,
            item_id: -1,
        };
    };
    let Ok(conn) = open_readonly(ram_path) else {
        return ResolvedIdentity {
            kind: "ramayana".to_string(),
            corpus_id: kanda_id,
            item_id: -1,
        };
    };
    let found_id: Option<i32> = conn
        .query_row(
            "SELECT id FROM shlokas WHERE kanda_id = ?1 AND sarga_id = ?2 AND id = ?3 LIMIT 1",
            params![kanda_id, sarga_id, shloka_id],
            |r| r.get(0),
        )
        .optional()
        .ok()
        .flatten();

    ResolvedIdentity {
        kind: "ramayana".to_string(),
        corpus_id: kanda_id,
        item_id: found_id.unwrap_or(-1),
    }
}

fn resolve_mahabharata_adhyay(packs_dir: &Path, parts: &[&str]) -> ResolvedIdentity {
    let Some(legacy_id) = parts.get(2).and_then(|s| s.parse::<i32>().ok()) else {
        return ResolvedIdentity {
            kind: "mahabharata".to_string(),
            corpus_id: -1,
            item_id: -1,
        };
    };
    let Some(parba_no) = parba_no_from_legacy_id(legacy_id) else {
        return ResolvedIdentity {
            kind: "mahabharata".to_string(),
            corpus_id: -1,
            item_id: -1,
        };
    };

    let Some(adhyay_id) = parts.get(4).and_then(|s| s.parse::<i32>().ok()) else {
        return ResolvedIdentity {
            kind: "mahabharata".to_string(),
            corpus_id: parba_no,
            item_id: -1,
        };
    };

    let pack_path = packs_dir.join(format!("mahabharata_parba_{parba_no}.db"));
    if !pack_path.exists() {
        return ResolvedIdentity {
            kind: "mahabharata".to_string(),
            corpus_id: parba_no,
            item_id: -1,
        };
    }

    let Ok(conn) = open_readonly(&pack_path) else {
        return ResolvedIdentity {
            kind: "mahabharata".to_string(),
            corpus_id: parba_no,
            item_id: -1,
        };
    };

    let exists: bool = Connection::query_row(
        &conn,
        "SELECT COUNT(*) FROM adhyayas WHERE id = ?1",
        [adhyay_id],
        |r| r.get::<_, i32>(0),
    )
    .map(|c| c > 0)
    .unwrap_or(false);

    ResolvedIdentity {
        kind: "mahabharata".to_string(),
        corpus_id: parba_no,
        item_id: if exists { adhyay_id } else { -1 },
    }
}
