use swadhyay_core::domain::backup::{sign_backup_json, validate_backup_json};
use swadhyay_core::domain::footnotes::{insert_footnotes, to_superscript_digits};
use swadhyay_core::domain::migration::{
    parba_no_from_legacy_id, parse_legacy_bookmarks, parse_ramayana_ref,
    pick_latest_reading_position,
};
use swadhyay_core::models::FootnoteRefInput;

#[test]
fn backup_sign_and_tamper_detection() {
    let raw = r#"{"schemaVersion":1,"createdAt":1700000000000,"accountSubjectId":"sub-123","bookmarks":[{"label":"Bookmark A"}],"librarySelections":[]}"#;
    let signed = sign_backup_json(raw).expect("sign backup");
    let valid = validate_backup_json(&signed);
    assert!(valid.valid, "expected valid, got: {}", valid.reason);

    let tampered = signed.replace("Bookmark A", "Bookmark HACKED");
    let invalid = validate_backup_json(&tampered);
    assert!(!invalid.valid);
    assert!(invalid.reason.contains("Integrity"));
}

#[test]
fn backup_rejects_unsupported_schema_and_empty_account() {
    let bad_ver = validate_backup_json(
        r#"{"schemaVersion":99,"createdAt":1,"accountSubjectId":"x","bookmarks":[],"librarySelections":[]}"#,
    );
    assert!(!bad_ver.valid);
    assert!(bad_ver.reason.contains("Unsupported schema"));

    let bad_acc = validate_backup_json(
        r#"{"schemaVersion":1,"createdAt":1,"accountSubjectId":"","bookmarks":[],"librarySelections":[]}"#,
    );
    assert!(!bad_acc.valid);
}

#[test]
fn footnote_marker_inserter_preserves_utf16_spans_and_bengali_digit_guard() {
    assert_eq!(to_superscript_digits("123"), "¹²³");

    let res = insert_footnotes(
        "এই কথা1 সত্য।",
        &[FootnoteRefInput {
            ref_number: Some("1".to_string()),
            ref_note: Some("টীকা এক".to_string()),
        }],
    );
    assert_eq!(res.markers.len(), 1);
    assert!(res.footnotes[0].placed);
    let span = &res.markers[0];
    let utf16_units: Vec<u16> = res.text.encode_utf16().collect();
    let slice = &utf16_units[span.start as usize..span.end as usize];
    let sliced = String::from_utf16(slice).unwrap();
    assert_eq!(sliced, "1");

    let blocked = insert_footnotes(
        "মূল্য ২3৪ টাকা",
        &[FootnoteRefInput {
            ref_number: Some("3".to_string()),
            ref_note: Some("note".to_string()),
        }],
    );
    assert!(!blocked.footnotes[0].placed);
    assert!(blocked.markers.is_empty());
}

#[test]
fn legacy_migration_parsers_and_id_maps() {
    for legacy_id in 301..=318 {
        assert_eq!(parba_no_from_legacy_id(legacy_id), Some(legacy_id - 300));
    }
    assert_eq!(parba_no_from_legacy_id(300), None);
    assert_eq!(parba_no_from_legacy_id(1), None);

    assert_eq!(parse_ramayana_ref("K6.S128.15234"), Some((6, 128, 15234)));
    assert_eq!(parse_ramayana_ref("1.2.3"), None);

    let bms_json = r##"[{"id":"bm_1","hash":"#/mantra/rigveda/1.1.1","title":"Rig 1.1.1","note":"note","scrollPercent":42,"createdAt":1700000000000}]"##;
    let bms = parse_legacy_bookmarks(bms_json).unwrap();
    assert_eq!(bms.len(), 1);
    assert_eq!(bms[0].scroll_percent, Some(42));

    let pos_json = r##"{"veda":{"hash":"#/mantra/rigveda/1","updatedAt":100},"ramayana":{"hash":"#/ramayana/shloka/K1.S1.1","updatedAt":999}}"##;
    let latest_opt = pick_latest_reading_position(pos_json).unwrap();
    let latest = latest_opt.unwrap();
    assert_eq!(latest.scripture_key, "ramayana");
}
