use dockyard_reader_core::document::annotations::validate_new_annotation;
use dockyard_reader_core::document::forms::validate_form_update;
use dockyard_reader_core::document::signature::validate_signature_placement;
use dockyard_reader_core::models::{
    AnnotationKind, AnnotationRecord, FormFieldKind, FormFieldRecord, ReaderLimits,
    SignaturePlacement,
};
use dockyard_reader_core::session::bookmarks::validate_bookmark;
use dockyard_reader_core::session::progress::{normalize_progress, parse_one_based_page_input};

#[test]
fn annotation_validation_rejects_empty_comment_and_bad_color() {
    let limits = ReaderLimits::default();
    let base = AnnotationRecord {
        id: "a1".into(),
        page_index: 0,
        kind: AnnotationKind::Comment,
        rect_left: 0.1,
        rect_top: 0.1,
        rect_right: 0.3,
        rect_bottom: 0.2,
        color_hex: "#F4D35E".into(),
        text: "   ".into(),
        author: "User".into(),
        created_at_ms: 0,
        updated_at_ms: 0,
        is_user_owned: true,
    };
    assert!(validate_new_annotation(base.clone(), 5, &limits).is_err());

    let bad_color = AnnotationRecord {
        text: "Valid note".into(),
        color_hex: "yellow".into(),
        ..base.clone()
    };
    assert!(validate_new_annotation(bad_color, 5, &limits).is_err());

    let ok = AnnotationRecord {
        text: "Important verse".into(),
        ..base
    };
    assert!(validate_new_annotation(ok, 5, &limits).is_ok());
}

#[test]
fn form_validation_handles_dropdown_checkbox_and_readonly() {
    let combo = FormFieldRecord {
        field_name: "lang".into(),
        label: "Language".into(),
        page_index: 0,
        kind: FormFieldKind::ComboBox,
        value: "en".into(),
        checked: false,
        options: vec!["en".into(), "bn".into()],
        required: false,
        read_only: false,
    };
    assert!(validate_form_update(&combo, "bn", false).is_ok());
    assert!(validate_form_update(&combo, "fr", false).is_err());

    let ro = FormFieldRecord {
        read_only: true,
        ..combo
    };
    assert!(validate_form_update(&ro, "en", false).is_err());
}

#[test]
fn signature_placement_forces_non_cryptographic_flag() {
    let placed = validate_signature_placement(
        SignaturePlacement {
            page_index: 0,
            x_ratio: 0.2,
            y_ratio: 0.7,
            width_ratio: 0.3,
            height_ratio: 0.1,
            signature_id: "sig_1".into(),
            is_cryptographic_pades: true,
        },
        3,
    )
    .expect("valid placement");
    assert!(!placed.is_cryptographic_pades);
}

#[test]
fn progress_and_bookmark_validation() {
    assert_eq!(parse_one_based_page_input("1", 10).unwrap(), 0);
    assert_eq!(parse_one_based_page_input("10", 10).unwrap(), 9);
    assert!(parse_one_based_page_input("0", 10).is_err());
    assert!(parse_one_based_page_input("11", 10).is_err());

    let prog = normalize_progress("doc1", 99, 10, 2.0, 9.0, 123).unwrap();
    assert_eq!(prog.page_index, 9);
    assert_eq!(prog.scroll_y_ratio, 1.0);
    assert_eq!(prog.zoom_scale, 5.0);

    let bm = validate_bookmark("b1", "doc1", 2, 10, "", 123).unwrap();
    assert_eq!(bm.label, "Page 3");
}
