use std::collections::{HashMap, HashSet};
use std::path::Path;

use rusqlite::{params, Connection};
use serde::{Deserialize, Serialize};

use crate::database::connection::{has_table, open_readonly};
use crate::error::EngineError;
use crate::models::{EvidencePassage, GitaRef, RetrievalResult};
use crate::search::{escape_fts_query, escape_like};

const GITA_PACK: &str = "slok_deva_translit_db";
const MAX_TERMS: usize = 12;
const TOTAL_LIMIT: usize = 22;

struct ParbaMeta {
    parba_no: i32,
    name: &'static str,
    pack_db: &'static str,
}

const MAHABHARATA_PARBAS: &[ParbaMeta] = &[
    ParbaMeta {
        parba_no: 1,
        name: "আদিপর্ব",
        pack_db: "mahabharata_parba_1.db",
    },
    ParbaMeta {
        parba_no: 2,
        name: "সভাপর্ব",
        pack_db: "mahabharata_parba_2.db",
    },
    ParbaMeta {
        parba_no: 3,
        name: "বনপর্ব",
        pack_db: "mahabharata_parba_3.db",
    },
    ParbaMeta {
        parba_no: 4,
        name: "বিরাটপর্ব",
        pack_db: "mahabharata_parba_4.db",
    },
    ParbaMeta {
        parba_no: 5,
        name: "উদ্যোগপর্ব",
        pack_db: "mahabharata_parba_5.db",
    },
    ParbaMeta {
        parba_no: 6,
        name: "ভীষ্মপর্ব",
        pack_db: "mahabharata_parba_6.db",
    },
    ParbaMeta {
        parba_no: 7,
        name: "দ্রোণপর্ব",
        pack_db: "mahabharata_parba_7.db",
    },
    ParbaMeta {
        parba_no: 8,
        name: "কর্ণপর্ব",
        pack_db: "mahabharata_parba_8.db",
    },
    ParbaMeta {
        parba_no: 9,
        name: "শল্যপর্ব",
        pack_db: "mahabharata_parba_9.db",
    },
    ParbaMeta {
        parba_no: 10,
        name: "সৌপ্তিকপর্ব",
        pack_db: "mahabharata_parba_10.db",
    },
    ParbaMeta {
        parba_no: 11,
        name: "স্ত্রীপর্ব",
        pack_db: "mahabharata_parba_11.db",
    },
    ParbaMeta {
        parba_no: 12,
        name: "শান্তিপর্ব",
        pack_db: "mahabharata_parba_12.db",
    },
    ParbaMeta {
        parba_no: 13,
        name: "অনুশাসনপর্ব",
        pack_db: "mahabharata_parba_13.db",
    },
    ParbaMeta {
        parba_no: 14,
        name: "আশ্বমেধিকপর্ব",
        pack_db: "mahabharata_parba_14.db",
    },
    ParbaMeta {
        parba_no: 15,
        name: "আশ্রমবাসিকপর্ব",
        pack_db: "mahabharata_parba_15.db",
    },
    ParbaMeta {
        parba_no: 16,
        name: "মৌসলপর্ব",
        pack_db: "mahabharata_parba_16.db",
    },
    ParbaMeta {
        parba_no: 17,
        name: "মহাপ্রস্থানিকপর্ব",
        pack_db: "mahabharata_parba_17.db",
    },
    ParbaMeta {
        parba_no: 18,
        name: "স্বর্গারোহনপর্ব",
        pack_db: "mahabharata_parba_18.db",
    },
];

#[derive(Deserialize)]
struct SearchJsonRequest {
    #[serde(default)]
    terms: Vec<String>,
    #[serde(default)]
    gita_refs: Vec<GitaRef>,
}

#[derive(Serialize)]
struct CoverageJson {
    veda_bhashya: bool,
    ramayana_bhashya: bool,
    mahabharata: Vec<String>,
    gita: bool,
    library: Vec<String>,
}

pub fn search_json(
    core_path: &Path,
    ram_path: &Path,
    master_path: Option<&Path>,
    packs_dir: &Path,
    request_json: &str,
) -> Result<String, EngineError> {
    let req: SearchJsonRequest = serde_json::from_str(request_json)?;
    let result = retrieve(
        core_path,
        ram_path,
        master_path,
        packs_dir,
        &req.terms,
        &req.gita_refs,
    )?;
    Ok(serde_json::to_string(&result)?)
}

pub fn coverage_json(master_path: Option<&Path>, packs_dir: &Path) -> Result<String, EngineError> {
    let master_conn = master_path
        .filter(|p| p.exists())
        .and_then(|p| open_readonly(p).ok());

    let veda_bhashya = master_conn
        .as_ref()
        .map(|c| table_has_rows(c, "veda_bhashya_contents"))
        .unwrap_or(false);
    let ramayana_bhashya = master_conn
        .as_ref()
        .map(|c| table_has_rows(c, "ramayana_kanda_bhashya_contents"))
        .unwrap_or(false);
    let mahabharata = MAHABHARATA_PARBAS
        .iter()
        .filter(|p| packs_dir.join(p.pack_db).exists())
        .map(|p| p.name.to_string())
        .collect();
    let gita = packs_dir.join(GITA_PACK).exists();
    let library = master_conn
        .as_ref()
        .map(|c| library_title_map(c).into_values().collect())
        .unwrap_or_default();

    let out = CoverageJson {
        veda_bhashya,
        ramayana_bhashya,
        mahabharata,
        gita,
        library,
    };
    Ok(serde_json::to_string(&out)?)
}

pub fn retrieve(
    core_path: &Path,
    ram_path: &Path,
    master_path: Option<&Path>,
    packs_dir: &Path,
    raw_terms: &[String],
    gita_refs: &[GitaRef],
) -> Result<RetrievalResult, EngineError> {
    let terms = clean_terms(raw_terms);
    let mut warnings: Vec<String> = Vec::new();
    let mut found: Vec<EvidencePassage> = Vec::new();
    let mut seen_ids: HashSet<String> = HashSet::new();

    let mut add_unique = |items: Vec<EvidencePassage>| {
        for p in items {
            if seen_ids.insert(p.id.clone()) {
                found.push(p);
            }
        }
    };

    for r in gita_refs.iter().take(3) {
        match gita_exact(packs_dir, r.chapter, r.verse, &mut warnings) {
            Ok(list) => add_unique(list),
            Err(e) => {
                let msg = format!("ভগবদ্গীতা অনুসন্ধান ব্যর্থ: {e}");
                push_warning(&mut warnings, &msg);
            }
        }
    }

    let core_conn = open_readonly(core_path).ok();
    let ram_conn = open_readonly(ram_path).ok();
    let master_conn = master_path
        .filter(|p| p.exists())
        .and_then(|p| open_readonly(p).ok());

    let mut veda_hits: Vec<EvidencePassage> = Vec::new();
    let mut ram_hits: Vec<EvidencePassage> = Vec::new();

    for t in &terms {
        if let Some(ref c) = core_conn {
            match search_vedas_passages(c, t, 6) {
                Ok(list) => veda_hits.extend(list),
                Err(e) => {
                    let msg = format!("বেদ-মন্ত্র অনুসন্ধান ব্যর্থ: {e}");
                    push_warning(&mut warnings, &msg);
                }
            }
        } else {
            let msg = "বেদ-মন্ত্র অনুসন্ধান ব্যর্থ: core.db অনুপস্থিত";
            push_warning(&mut warnings, msg);
        }

        if let Some(ref c) = ram_conn {
            match search_ramayana_passages(c, t, 6) {
                Ok(list) => ram_hits.extend(list),
                Err(e) => {
                    let msg = format!("রামায়ণ অনুসন্ধান ব্যর্থ: {e}");
                    push_warning(&mut warnings, &msg);
                }
            }
        } else {
            let msg = "রামায়ণ অনুসন্ধান ব্যর্থ: ramayana_core.db অনুপস্থিত";
            push_warning(&mut warnings, msg);
        }

        match search_mahabharata_passages(packs_dir, t, &terms, &mut warnings) {
            Ok(list) => add_unique(list),
            Err(e) => {
                let msg = format!("মহাভারত অনুসন্ধান ব্যর্থ: {e}");
                push_warning(&mut warnings, &msg);
            }
        }

        match search_gita_passages(packs_dir, t, 5, &mut warnings) {
            Ok(list) => add_unique(list),
            Err(e) => {
                let msg = format!("ভগবদ্গীতা অনুসন্ধান ব্যর্থ: {e}");
                push_warning(&mut warnings, &msg);
            }
        }

        if let Some(ref mc) = master_conn {
            match search_library_passages(mc, t, 5, &terms) {
                Ok(list) => add_unique(list),
                Err(e) => {
                    let msg = format!("লাইব্রেরি অনুসন্ধান ব্যর্থ: {e}");
                    push_warning(&mut warnings, &msg);
                }
            }
        }
    }

    let top_veda: Vec<EvidencePassage> = rank_passages(dedup_passages(veda_hits), &terms)
        .into_iter()
        .take(8)
        .collect();
    let top_ram: Vec<EvidencePassage> = rank_passages(dedup_passages(ram_hits), &terms)
        .into_iter()
        .take(8)
        .collect();

    add_unique(top_veda.clone());
    add_unique(top_ram.clone());

    if let (Some(mc), Some(cc)) = (&master_conn, &core_conn) {
        let veda_slice = &top_veda[..top_veda.len().min(4)];
        match attach_veda_bhashya(mc, cc, veda_slice, &terms) {
            Ok(list) => add_unique(list),
            Err(e) => {
                let msg = format!("বেদ-ভাষ্য অনুসন্ধান ব্যর্থ: {e}");
                push_warning(&mut warnings, &msg);
            }
        }
    }
    if let Some(mc) = &master_conn {
        let ram_slice = &top_ram[..top_ram.len().min(3)];
        match attach_ramayana_bhashya(mc, ram_slice, &terms) {
            Ok(list) => add_unique(list),
            Err(e) => {
                let msg = format!("রামায়ণ-ভাষ্য অনুসন্ধান ব্যর্থ: {e}");
                push_warning(&mut warnings, &msg);
            }
        }
    }

    let ranked: Vec<EvidencePassage> = rank_passages(found, &terms)
        .into_iter()
        .take(TOTAL_LIMIT)
        .collect();

    Ok(RetrievalResult {
        passages: ranked,
        warnings,
    })
}

fn search_vedas_passages(
    conn: &Connection,
    term: &str,
    limit: i32,
) -> Result<Vec<EvidencePassage>, EngineError> {
    let base = "SELECT m.id, v.name, m.level1, m.level2, m.level3, m.mantra_no, m.mantra_ref_id, \
                m.sanskrit_text, m.devata, m.rishi, m.chhanda \
                FROM mantras m JOIN vedas v ON v.id = m.veda_id";
    let has_fts = has_table(conn, "search_index")?;
    let fts_query = format!(
        "{base} JOIN search_index ON search_index.rowid = m.id \
         WHERE search_index MATCH ?1 LIMIT ?2"
    );
    let fts_sql = has_fts.then_some(fts_query.as_str());
    let like_sql = format!("{base} WHERE m.sanskrit_text LIKE ?1 ESCAPE '\\' LIMIT ?2");

    fts_then_like(conn, term, limit, fts_sql, &like_sql, |row| {
        let id: i32 = row.get(0)?;
        let veda_name: String = row.get(1)?;
        let l1: Option<i32> = row.get(2)?;
        let l2: Option<i32> = row.get(3)?;
        let l3: Option<i32> = row.get(4)?;
        let mno: Option<i32> = row.get(5)?;
        let sanskrit: String = row.get::<_, Option<String>>(7)?.unwrap_or_default();
        let devata: Option<String> = row.get(8)?;
        let rishi: Option<String> = row.get(9)?;
        let chhanda: Option<String> = row.get(10)?;

        let ref_str = [l1, l2, l3, mno]
            .into_iter()
            .flatten()
            .map(|n| n.to_string())
            .collect::<Vec<_>>()
            .join(".");
        let mut metas = Vec::new();
        if let Some(d) = devata.filter(|s| !s.trim().is_empty()) {
            metas.push(format!("দেবতা: {d}"));
        }
        if let Some(r) = rishi.filter(|s| !s.trim().is_empty()) {
            metas.push(format!("ঋষি: {r}"));
        }
        if let Some(c) = chhanda.filter(|s| !s.trim().is_empty()) {
            metas.push(format!("ছন্দ: {c}"));
        }
        let meta_line = metas.join(" · ");
        let full_text = if meta_line.is_empty() {
            sanskrit
        } else {
            format!("{sanskrit}\n{meta_line}")
        };

        let raw_label = format!("বেদ: {veda_name} {ref_str}");
        Ok(EvidencePassage {
            id: format!("V{id}"),
            source: "veda".to_string(),
            label: raw_label.trim().to_string(),
            text: window_text(&full_text, &[term.to_string()], 1200),
            score: 0,
        })
    })
}

fn search_ramayana_passages(
    conn: &Connection,
    term: &str,
    limit: i32,
) -> Result<Vec<EvidencePassage>, EngineError> {
    let base = "SELECT s.id, k.name, sg.chapter, s.sanskrit \
                FROM shlokas s \
                JOIN kandas k ON k.id = s.kanda_id \
                JOIN sargas sg ON sg.id = s.sarga_id";
    let has_fts = has_table(conn, "shlokas_fts")?;
    let fts_query = format!(
        "{base} JOIN shlokas_fts ON shlokas_fts.rowid = s.id \
         WHERE shlokas_fts MATCH ?1 LIMIT ?2"
    );
    let fts_sql = has_fts.then_some(fts_query.as_str());
    let like_sql = format!("{base} WHERE s.sanskrit LIKE ?1 ESCAPE '\\' LIMIT ?2");

    fts_then_like(conn, term, limit, fts_sql, &like_sql, |row| {
        let id: i32 = row.get(0)?;
        let kanda: String = row.get(1)?;
        let chapter: i32 = row.get(2)?;
        let sanskrit: String = row.get::<_, Option<String>>(3)?.unwrap_or_default();
        Ok(EvidencePassage {
            id: format!("R{id}"),
            source: "ramayana".to_string(),
            label: format!("রামায়ণ: {kanda} · সর্গ {chapter}"),
            text: window_text(&sanskrit, &[term.to_string()], 1200),
            score: 0,
        })
    })
}

fn search_mahabharata_passages(
    packs_dir: &Path,
    term: &str,
    all_terms: &[String],
    warnings: &mut Vec<String>,
) -> Result<Vec<EvidencePassage>, EngineError> {
    let mut out = Vec::new();
    for parba in MAHABHARATA_PARBAS {
        let path = packs_dir.join(parba.pack_db);
        if !path.exists() {
            continue;
        }
        let conn = match open_readonly(&path) {
            Ok(c) => c,
            Err(e) => {
                push_warning(warnings, &format!("{} খোলা যায়নি: {e}", parba.pack_db));
                continue;
            }
        };
        let has_fts = has_table(&conn, "upakhyanas_fts").unwrap_or(false);
        let mut rows: Vec<EvidencePassage> = Vec::new();

        if has_fts {
            let fts = escape_fts_query(term);
            if !fts.is_empty() {
                if let Ok(mut stmt) = conn.prepare(
                    "SELECT f.upakhyan_id, f.adhyay_id, f.bishoy, a.title, f.content \
                     FROM upakhyanas_fts f JOIN adhyayas a ON a.id = f.adhyay_id \
                     WHERE upakhyanas_fts MATCH ?1 LIMIT 3",
                ) {
                    if let Ok(mapped) = stmt.query_map([fts], |row| {
                        map_mahabharata_row(row, parba.parba_no, parba.name, all_terms)
                    }) {
                        rows = mapped.filter_map(Result::ok).collect();
                    }
                }
            }
        }
        if rows.is_empty() {
            let like_pat = format!("%{}%", escape_like(term));
            let mut stmt = conn.prepare(
                "SELECT u.id, u.adhyay_id, u.bishoy, a.title, u.content \
                 FROM upakhyanas u JOIN adhyayas a ON a.id = u.adhyay_id \
                 WHERE u.content LIKE ?1 ESCAPE '\\' OR u.bishoy LIKE ?2 ESCAPE '\\' LIMIT 3",
            )?;
            rows = stmt
                .query_map(params![like_pat, like_pat], |row| {
                    map_mahabharata_row(row, parba.parba_no, parba.name, all_terms)
                })?
                .collect::<Result<Vec<_>, _>>()?;
        }
        out.extend(rows);
    }
    Ok(out)
}

fn map_mahabharata_row(
    row: &rusqlite::Row<'_>,
    parba_no: i32,
    parba_name: &str,
    all_terms: &[String],
) -> rusqlite::Result<EvidencePassage> {
    let up_id: i32 = row.get(0)?;
    let bishoy: Option<String> = row.get(2)?;
    let adhyay_title: Option<String> = row.get(3)?;
    let content: String = row.get::<_, Option<String>>(4)?.unwrap_or_default();
    let bishoy_suffix = bishoy
        .filter(|s| !s.trim().is_empty())
        .map(|s| format!(" · {s}"))
        .unwrap_or_default();
    Ok(EvidencePassage {
        id: format!("M{parba_no}:{up_id}"),
        source: "mahabharata".to_string(),
        label: format!(
            "মহাভারত (কালীপ্রসন্ন সিংহ): {parba_name} · {}{bishoy_suffix}",
            adhyay_title.unwrap_or_default()
        ),
        text: window_text(&content, all_terms, 1200),
        score: 0,
    })
}

fn search_gita_passages(
    packs_dir: &Path,
    term: &str,
    limit: i32,
    warnings: &mut Vec<String>,
) -> Result<Vec<EvidencePassage>, EngineError> {
    let path = packs_dir.join(GITA_PACK);
    if !path.exists() {
        return Ok(Vec::new());
    }
    let conn = match open_readonly(&path) {
        Ok(c) => c,
        Err(e) => {
            push_warning(warnings, &format!("{GITA_PACK} খোলা যায়নি: {e}"));
            return Ok(Vec::new());
        }
    };
    let like_pat = format!("%{}%", escape_like(term));
    let mut stmt = conn.prepare(
        "SELECT chapter, verse, slok, transliteration, speaker FROM shlok \
         WHERE slok LIKE ?1 ESCAPE '\\' OR transliteration LIKE ?2 ESCAPE '\\' LIMIT ?3",
    )?;
    let rows = stmt
        .query_map(params![like_pat, like_pat, limit], map_gita_row)?
        .collect::<Result<Vec<_>, _>>()?;
    Ok(rows)
}

fn gita_exact(
    packs_dir: &Path,
    chapter: i32,
    verse: i32,
    warnings: &mut Vec<String>,
) -> Result<Vec<EvidencePassage>, EngineError> {
    let path = packs_dir.join(GITA_PACK);
    if !path.exists() {
        push_warning(warnings, "গীতার শ্লোক-প্যাক ডাউনলোড করা নেই");
        return Ok(Vec::new());
    }
    let conn = match open_readonly(&path) {
        Ok(c) => c,
        Err(e) => {
            push_warning(warnings, &format!("{GITA_PACK} খোলা যায়নি: {e}"));
            return Ok(Vec::new());
        }
    };
    let mut stmt = conn.prepare(
        "SELECT chapter, verse, slok, transliteration, speaker \
         FROM shlok WHERE chapter = ?1 AND verse = ?2 LIMIT 1",
    )?;
    let rows = stmt
        .query_map(params![chapter, verse], map_gita_row)?
        .collect::<Result<Vec<_>, _>>()?;
    Ok(rows)
}

fn map_gita_row(row: &rusqlite::Row<'_>) -> rusqlite::Result<EvidencePassage> {
    let ch: i32 = row.get(0)?;
    let v: i32 = row.get(1)?;
    let slok: String = row.get::<_, Option<String>>(2)?.unwrap_or_default();
    let translit: Option<String> = row.get(3)?;
    let speaker: Option<String> = row.get(4)?;
    let speaker_prefix = speaker
        .filter(|s| !s.trim().is_empty())
        .map(|s| format!("বক্তা: {s}\n"))
        .unwrap_or_default();
    let translit_suffix = translit
        .filter(|s| !s.trim().is_empty())
        .map(|s| format!("\n{s}"))
        .unwrap_or_default();
    Ok(EvidencePassage {
        id: format!("G{ch}.{v}"),
        source: "gita".to_string(),
        label: format!("ভগবদ্গীতা {ch}.{v}"),
        text: format!("{speaker_prefix}{slok}{translit_suffix}"),
        score: 0,
    })
}

fn search_library_passages(
    master_conn: &Connection,
    term: &str,
    limit: i32,
    all_terms: &[String],
) -> Result<Vec<EvidencePassage>, EngineError> {
    let titles = library_title_map(master_conn);
    if titles.is_empty() {
        return Ok(Vec::new());
    }
    let has_fts = has_table(master_conn, "library_book_paragraphs_fts")?;
    let fts_sql = has_fts.then_some(
        "SELECT para_id, book_id, chapter_id, content \
         FROM library_book_paragraphs_fts \
         WHERE library_book_paragraphs_fts MATCH ?1 LIMIT ?2",
    );
    let like_sql = "SELECT id, book_id, chapter_id, content \
                    FROM library_book_paragraphs \
                    WHERE content LIKE ?1 ESCAPE '\\' LIMIT ?2";

    fts_then_like(master_conn, term, limit, fts_sql, like_sql, |row| {
        let para_id: i32 = row.get(0)?;
        let book_id: String = row.get(1)?;
        let content: String = row.get::<_, Option<String>>(3)?.unwrap_or_default();
        let label = titles.get(&book_id).cloned().unwrap_or(book_id);
        Ok(EvidencePassage {
            id: format!("L{para_id}"),
            source: "library".to_string(),
            label,
            text: window_text(&content, all_terms, 1200),
            score: 0,
        })
    })
}

fn attach_veda_bhashya(
    master_conn: &Connection,
    core_conn: &Connection,
    top: &[EvidencePassage],
    terms: &[String],
) -> Result<Vec<EvidencePassage>, EngineError> {
    if top.is_empty() || !table_has_rows(master_conn, "veda_bhashya_contents") {
        return Ok(Vec::new());
    }
    let mut name_stmt = core_conn.prepare("SELECT id, name FROM scholars")?;
    let scholar_names: HashMap<i32, String> = name_stmt
        .query_map([], |r| {
            let id: i32 = r.get(0)?;
            let name: String = r.get::<_, Option<String>>(1)?.unwrap_or_default();
            Ok((id, name))
        })?
        .filter_map(Result::ok)
        .collect();

    let mut stmt = master_conn.prepare(
        "SELECT scholar_id, field_key, value \
         FROM veda_bhashya_contents WHERE mantra_id = ?1 LIMIT 8",
    )?;
    let mut out = Vec::new();
    for m in top {
        let sid_part = m.id.strip_prefix('V');
        let Some(mantra_id) = sid_part.and_then(|s| s.parse::<i32>().ok()) else {
            continue;
        };
        let rows = stmt.query_map([mantra_id], |row| {
            Ok((
                row.get::<_, i32>(0)?,
                row.get::<_, Option<String>>(1)?.unwrap_or_default(),
                row.get::<_, Option<String>>(2)?.unwrap_or_default(),
            ))
        })?;
        for r in rows {
            let (sid, key, val) = r?;
            if val.trim().is_empty() {
                continue;
            }
            let name = scholar_names
                .get(&sid)
                .filter(|s| !s.is_empty())
                .cloned()
                .unwrap_or_else(|| format!("পণ্ডিত #{sid}"));
            out.push(EvidencePassage {
                id: format!("B{sid}:{mantra_id}:{key}"),
                source: "veda_bhashya".to_string(),
                label: format!("ভাষ্য — {name} ({key}) · {}", m.label),
                text: window_text(&val, terms, 1000),
                score: 0,
            });
        }
    }
    Ok(out)
}

fn attach_ramayana_bhashya(
    master_conn: &Connection,
    top: &[EvidencePassage],
    terms: &[String],
) -> Result<Vec<EvidencePassage>, EngineError> {
    if top.is_empty() || !table_has_rows(master_conn, "ramayana_kanda_bhashya_contents") {
        return Ok(Vec::new());
    }
    let mut stmt = master_conn.prepare(
        "SELECT scholar_id, field_key, value \
         FROM ramayana_kanda_bhashya_contents WHERE shloka_id = ?1 LIMIT 6",
    )?;
    let mut out = Vec::new();
    for s in top {
        let sid_part = s.id.strip_prefix('R');
        let Some(shloka_id) = sid_part.and_then(|v| v.parse::<i32>().ok()) else {
            continue;
        };
        let rows = stmt.query_map([shloka_id], |row| {
            Ok((
                row.get::<_, i32>(0)?,
                row.get::<_, Option<String>>(1)?.unwrap_or_default(),
                row.get::<_, Option<String>>(2)?.unwrap_or_default(),
            ))
        })?;
        for r in rows {
            let (sid, key, val) = r?;
            if val.trim().is_empty() {
                continue;
            }
            out.push(EvidencePassage {
                id: format!("RB{sid}:{shloka_id}:{key}"),
                source: "ramayana_bhashya".to_string(),
                label: format!("রামায়ণ-ভাষ্য (পণ্ডিত #{sid}) · {}", s.label),
                text: window_text(&val, terms, 1000),
                score: 0,
            });
        }
    }
    Ok(out)
}

fn fts_then_like<F>(
    conn: &Connection,
    term: &str,
    limit: i32,
    fts_sql: Option<&str>,
    like_sql: &str,
    mut map: F,
) -> Result<Vec<EvidencePassage>, EngineError>
where
    F: FnMut(&rusqlite::Row<'_>) -> rusqlite::Result<EvidencePassage>,
{
    if let Some(sql) = fts_sql {
        let fts = escape_fts_query(term);
        if !fts.is_empty() {
            if let Ok(mut stmt) = conn.prepare(sql) {
                if let Ok(mapped) = stmt.query_map(params![fts, limit], |r| map(r)) {
                    let rows: Vec<EvidencePassage> = mapped.filter_map(Result::ok).collect();
                    if !rows.is_empty() {
                        return Ok(rows);
                    }
                }
            }
        }
    }
    let like_pat = format!("%{}%", escape_like(term));
    let mut stmt = conn.prepare(like_sql)?;
    let rows = stmt
        .query_map(params![like_pat, limit], |r| map(r))?
        .collect::<Result<Vec<_>, _>>()?;
    Ok(rows)
}

fn clean_terms(arr: &[String]) -> Vec<String> {
    let mut seen = HashSet::new();
    let mut out = Vec::new();
    for raw in arr {
        let t = raw.trim();
        let len = t.encode_utf16().count();
        if (2..=60).contains(&len) && seen.insert(t.to_lowercase()) {
            out.push(t.to_string());
        }
        if out.len() >= MAX_TERMS {
            break;
        }
    }
    out
}

fn dedup_passages(list: Vec<EvidencePassage>) -> Vec<EvidencePassage> {
    let mut seen = HashSet::new();
    let mut out = Vec::new();
    for p in list {
        if seen.insert(p.id.clone()) {
            out.push(p);
        }
    }
    out
}

fn rank_passages(list: Vec<EvidencePassage>, terms: &[String]) -> Vec<EvidencePassage> {
    let low_terms: Vec<String> = terms.iter().map(|t| t.to_lowercase()).collect();
    let mut scored: Vec<EvidencePassage> = list
        .into_iter()
        .map(|mut p| {
            let hay = format!("{} {}", p.text, p.label).to_lowercase();
            let mut score = 0i32;
            for t in &low_terms {
                if hay.contains(t.as_str()) {
                    score += 1;
                }
            }
            p.score = score;
            p
        })
        .collect();
    scored.sort_by(|a, b| {
        b.score
            .cmp(&a.score)
            .then_with(|| a.source.cmp(&b.source))
            .then_with(|| a.id.cmp(&b.id))
    });
    scored
}

/// Safe UTF-8 char-boundary windowing matching GroundedRetriever.kt's 1200-char / 250-char lookback window.
pub fn window_text(text: &str, terms: &[String], max_chars: usize) -> String {
    let chars: Vec<char> = text.chars().collect();
    if chars.len() <= max_chars {
        return text.to_string();
    }
    let lower_text = text.to_lowercase();
    let mut match_char_idx: Option<usize> = None;
    for t in terms {
        let lt = t.to_lowercase();
        if let Some(byte_idx) = lower_text.find(&lt) {
            match_char_idx = Some(lower_text[..byte_idx].chars().count());
            break;
        }
    }
    let offset = match_char_idx.unwrap_or(0);
    let start = offset.saturating_sub(250);
    let end = (start + max_chars).min(chars.len());
    let mut out = String::new();
    if start > 0 {
        out.push('…');
    }
    for &c in &chars[start..end] {
        out.push(c);
    }
    if end < chars.len() {
        out.push('…');
    }
    out
}

fn table_has_rows(conn: &Connection, table: &str) -> bool {
    let sql = format!("SELECT 1 FROM {table} LIMIT 1");
    conn.query_row(&sql, [], |_| Ok(())).is_ok()
}

fn library_title_map(master_conn: &Connection) -> HashMap<String, String> {
    let mut ids = Vec::new();
    let chap_sql = "SELECT DISTINCT book_id FROM library_book_chapters";
    if let Ok(mut stmt) = master_conn.prepare(chap_sql) {
        if let Ok(rows) = stmt.query_map([], |r| r.get::<_, String>(0)) {
            ids.extend(rows.filter_map(Result::ok));
        }
    }
    let mut titles: HashMap<String, String> = HashMap::new();
    if let Ok(mut stmt) = master_conn.prepare(
        "SELECT source_id_text, title FROM installed_packages WHERE source_id_text IS NOT NULL",
    ) {
        if let Ok(rows) = stmt.query_map([], |r| {
            Ok((
                r.get::<_, Option<String>>(0)?.unwrap_or_default(),
                r.get::<_, Option<String>>(1)?.unwrap_or_default(),
            ))
        }) {
            for r in rows.flatten() {
                titles.insert(r.0, r.1);
            }
        }
    }
    ids.into_iter()
        .map(|id| {
            let label = titles
                .get(&id)
                .filter(|t| !t.trim().is_empty())
                .cloned()
                .unwrap_or_else(|| id.clone());
            (id, label)
        })
        .collect()
}

fn push_warning(warnings: &mut Vec<String>, msg: &str) {
    if !warnings.iter().any(|w| w == msg) {
        warnings.push(msg.to_string());
    }
}
