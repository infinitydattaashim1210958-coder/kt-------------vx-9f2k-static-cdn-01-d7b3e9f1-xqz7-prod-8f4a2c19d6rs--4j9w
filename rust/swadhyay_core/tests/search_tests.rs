use rusqlite::Connection;
use swadhyay_core::search::{escape_fts_query, escape_like};

fn fresh_fts_conn() -> Connection {
    let conn = Connection::open_in_memory().expect("open memory db");
    let sql = "CREATE VIRTUAL TABLE t USING fts5(body);";
    conn.execute_batch(sql).expect("create fts5 table");
    conn
}

#[test]
fn escape_fts_query_never_throws_on_previously_crashing_inputs() {
    let crashing_inputs = [
        "\"unbalanced",
        "fire AND",
        "title:soma",
        "a OR b",
        "(unclosed",
        "-exclude",
        "NEAR(a b)",
        "*",
        "\"\"",
        "\"",
    ];

    let conn = fresh_fts_conn();
    let insert_sql = "INSERT INTO t(body) VALUES (?1)";
    let match_sql = "SELECT body FROM t WHERE t MATCH ?1";
    let doc1 = "rigveda mantra one two three";
    let doc2 = "another verse about fire and soma";
    conn.execute(insert_sql, [doc1]).unwrap();
    conn.execute(insert_sql, [doc2]).unwrap();

    for raw in crashing_inputs {
        let escaped = escape_fts_query(raw);
        if escaped.is_empty() {
            continue;
        }
        let mut stmt = conn.prepare(match_sql).unwrap();
        let _rows: Vec<String> = stmt
            .query_map([escaped], |r| r.get(0))
            .unwrap()
            .collect::<Result<Vec<_>, _>>()
            .unwrap();
    }
}

#[test]
fn escape_fts_query_matches_english_bengali_and_devanagari() {
    let cases = [
        ("mantra", "rigveda mantra one two three"),
        ("rigveda mantra", "rigveda mantra one two three"),
        ("ঋগ্বেদ", "ঋগ্বেদ মন্ত্র পরীক্ষা"),
        ("अग्नि", "अग्निमीळे पुरोहितं"),
    ];

    let conn = fresh_fts_conn();
    let insert_sql = "INSERT INTO t(body) VALUES (?1)";
    let match_sql = "SELECT body FROM t WHERE t MATCH ?1";
    for (_, doc) in cases {
        conn.execute(insert_sql, [doc]).unwrap();
    }

    for (q, expected) in cases {
        let escaped = escape_fts_query(q);
        assert!(!escaped.is_empty());
        let mut stmt = conn.prepare(match_sql).unwrap();
        let found: Vec<String> = stmt
            .query_map([escaped], |r| r.get(0))
            .unwrap()
            .collect::<Result<Vec<_>, _>>()
            .unwrap();
        assert!(found.iter().any(|r| r == expected));
    }
}

#[test]
fn escape_like_matches_literal_percent_with_escape_clause() {
    let conn = Connection::open_in_memory().unwrap();
    let setup_sql =
        "CREATE TABLE t(body TEXT); INSERT INTO t VALUES ('discount is 50% off today');";
    conn.execute_batch(setup_sql).unwrap();
    let pattern = format!("%{}%", escape_like("50%"));
    let count_sql = "SELECT COUNT(*) FROM t WHERE body LIKE ?1 ESCAPE '\\'";
    let res = conn.query_row(count_sql, [pattern], |r| r.get(0));
    let count: i32 = res.unwrap();
    assert_eq!(count, 1);
}
