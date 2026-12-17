use swadhyay_core::evidence::grounding::window_text;
use swadhyay_core::evidence::verifier::{fallback_terms, parse_gita_refs, verify_claims};
use swadhyay_core::models::{ClaimInput, EvidencePassage};

#[test]
fn gita_ref_parser_handles_bengali_and_english() {
    let refs = parse_gita_refs("গীতা ২.৪৭ এবং Gita 18:66 সম্পর্কে বলুন");
    assert_eq!(refs.len(), 2);
    assert_eq!((refs[0].chapter, refs[0].verse), (2, 47));
    assert_eq!((refs[1].chapter, refs[1].verse), (18, 66));
}

#[test]
fn verify_claims_rejects_hallucinated_citations_quotes_and_numbers() {
    let passages = vec![EvidencePassage {
        id: "V1".to_string(),
        source: "veda".to_string(),
        label: "বেদ: ঋগ্বেদ 1.1.1".to_string(),
        text: "अग्निमीळे पुरोहितं यज्ञस्य देवमृत्विजम्।".to_string(),
        score: 1,
    }];

    let res = verify_claims(
        &[
            ClaimInput {
                text: "ঋগ্বেদ 1.1.1 মন্ত্রে অগ্নির স্তুতি আছে।".to_string(),
                cites: vec!["V1".to_string()],
                quote: "अग्निमीळे पुरोहितं".to_string(),
            },
            ClaimInput {
                text: "এখানে 999টি শ্লোক আছে।".to_string(),
                cites: vec!["V1".to_string()],
                quote: String::new(),
            },
            ClaimInput {
                text: "অবাস্তব উদ্ধৃতি।".to_string(),
                cites: vec!["V1".to_string()],
                quote: "নকল পংক্তি".to_string(),
            },
            ClaimInput {
                text: "অস্তিত্বহীন রেফারেন্স।".to_string(),
                cites: vec!["V999".to_string()],
                quote: String::new(),
            },
        ],
        &passages,
        "ঋগ্বেদ প্রথম মন্ত্র",
    );

    assert_eq!(res.verified.len(), 1);
    assert_eq!(res.dropped.len(), 3);
    assert!(res.dropped[0].reason.starts_with("number_not_in_evidence"));
    assert_eq!(res.dropped[1].reason, "quote_not_in_passage");
    assert_eq!(res.dropped[2].reason, "no_valid_citation");
}

#[test]
fn fallback_terms_and_window_are_unicode_safe() {
    let terms = fallback_terms("অগ্নি সম্পর্কে বলুন, ইন্দ্র এবং সোম কি?");
    assert!(terms.contains(&"অগ্নি".to_string()));
    assert!(!terms.contains(&"কি".to_string()));

    let long_bn = "অ".repeat(1500);
    let win = window_text(&long_bn, &["অ".to_string()], 1200);
    assert!(win.chars().count() <= 1202);
}
