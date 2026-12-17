use std::collections::{HashMap, HashSet};

use regex::Regex;
use unicode_normalization::UnicodeNormalization;

use crate::models::{ClaimInput, ClaimVerificationResult, DroppedClaim, EvidencePassage, GitaRef};

fn shift_digit(c: char, base: char) -> char {
    let offset = (c as u32).saturating_sub(base as u32);
    char::from_u32(('0' as u32) + offset).unwrap_or(c)
}

pub fn digits_to_ascii(s: &str) -> String {
    s.chars()
        .map(|c| match c {
            '০'..='৯' => shift_digit(c, '০'),
            '०'..='९' => shift_digit(c, '०'),
            other => other,
        })
        .collect()
}

pub fn norm_for_match(s: &str) -> String {
    let nfc: String = s.nfc().collect();
    let mut out = String::with_capacity(nfc.len());
    for c in nfc.chars() {
        if c.is_whitespace() || matches!(c, '\u{200b}'..='\u{200d}' | '\u{2060}' | '\u{feff}') {
            continue;
        }
        if matches!(
            c,
            '।' | '॥'
                | '|'
                | '"'
                | '\''
                | '“'
                | '”'
                | '‘'
                | '’'
                | '«'
                | '»'
                | '‹'
                | '›'
                | '('
                | ')'
                | '{'
                | '}'
                | '['
                | ']'
                | '<'
                | '>'
                | '.'
                | ','
                | ';'
                | ':'
                | '!'
                | '?'
                | '-'
                | '–'
                | '—'
                | '…'
                | '·'
                | '•'
                | '*'
                | '_'
                | '~'
                | '`'
        ) {
            continue;
        }
        for lc in c.to_lowercase() {
            out.push(lc);
        }
    }
    out
}

pub fn number_tokens(s: &str) -> Vec<String> {
    let ascii = digits_to_ascii(s);
    let pat = r"\d+(?:[.:]\d+)*";
    let re = Regex::new(pat).expect("valid number regex");
    re.find_iter(&ascii).map(|m| m.as_str().to_string()).collect()
}

pub fn parse_gita_refs(question: &str) -> Vec<GitaRef> {
    let q = digits_to_ascii(question);
    let pat1 = r"(?i)(?:গীতা|গীতার|gita|geeta)\s*(\d{1,2})\s*[.:\-]\s*(\d{1,3})";
    let re1 = Regex::new(pat1).expect("valid gita ref regex 1");
    let pat2 = r"(?i)(?:গীতা|গীতার|gita|geeta)[^\d]{0,12}(\d{1,2})\s*(?:অধ্যায়|chapter)[^\d]{0,12}(\d{1,3})\s*(?:শ্লোক|verse)";
    let re2 = Regex::new(pat2).expect("valid gita ref regex 2");

    let mut seen = HashSet::new();
    let mut out = Vec::new();
    for cap in re1.captures_iter(&q).chain(re2.captures_iter(&q)) {
        if let (Ok(ch), Ok(v)) = (cap[1].parse::<i32>(), cap[2].parse::<i32>()) {
            if (1..=18).contains(&ch) && seen.insert((ch, v)) {
                out.push(GitaRef {
                    chapter: ch,
                    verse: v,
                });
            }
        }
    }
    out
}

pub fn fallback_terms(question: &str) -> Vec<String> {
    let stop_pat = r"(?i)^(কি|কী|কে|কেন|কোথায়|কখন|কোন|কোনো|এই|এটি|এর|ও|এবং|বা|হয়|হল|হলো|আছে|করে|করা|জন্য|থেকে|সম্পর্কে|বলো|বলুন|বল|what|is|the|of|in|a|an|and|to|about|tell|me|does|say)$";
    let stop = Regex::new(stop_pat).expect("valid stopword regex");
    let split_pat = r#"[\s,;:!?।()"'“”]+"#;
    let splitter = Regex::new(split_pat).expect("valid splitter regex");

    let mut seen = HashSet::new();
    let mut out = Vec::new();
    for w in splitter.split(question) {
        let w = w.trim();
        if w.encode_utf16().count() < 2 || stop.is_match(w) {
            continue;
        }
        if seen.insert(w.to_lowercase()) {
            out.push(w.to_string());
        }
        if out.len() >= 8 {
            break;
        }
    }
    out
}

/// Deterministic claim, citation, verbatim-quote, and number verification matching assets/agent/core.js `verifyClaims`.
pub fn verify_claims(
    claims: &[ClaimInput],
    passages: &[EvidencePassage],
    question: &str,
) -> ClaimVerificationResult {
    let by_id: HashMap<&str, &EvidencePassage> =
        passages.iter().map(|p| (p.id.as_str(), p)).collect();
    let q_nums = number_tokens(question);

    let mut verified = Vec::new();
    let mut dropped = Vec::new();

    for c in claims {
        let text = c.text.trim();
        if text.is_empty() {
            dropped.push(DroppedClaim {
                text: String::new(),
                reason: "empty".to_string(),
            });
            continue;
        }

        let mut seen_cite = HashSet::new();
        let cites: Vec<String> = c
            .cites
            .iter()
            .filter(|id| by_id.contains_key(id.as_str()))
            .filter(|id| seen_cite.insert((*id).clone()))
            .cloned()
            .collect();

        if cites.is_empty() {
            dropped.push(DroppedClaim {
                text: text.to_string(),
                reason: "no_valid_citation".to_string(),
            });
            continue;
        }

        let evidence = cites
            .iter()
            .filter_map(|id| by_id.get(id.as_str()))
            .map(|p| format!("{} {}", p.text, p.label))
            .collect::<Vec<_>>()
            .join(" ");
        let ev_norm = norm_for_match(&evidence);

        let quote = c.quote.trim();
        if !quote.is_empty() {
            let qn = norm_for_match(quote);
            if qn.encode_utf16().count() < 2 || !ev_norm.contains(&qn) {
                dropped.push(DroppedClaim {
                    text: text.to_string(),
                    reason: "quote_not_in_passage".to_string(),
                });
                continue;
            }
        }

        let ev_nums = number_tokens(&evidence);
        let bad: Vec<String> = number_tokens(text)
            .into_iter()
            .filter(|n| !ev_nums.contains(n) && !q_nums.contains(n))
            .collect();
        if !bad.is_empty() {
            dropped.push(DroppedClaim {
                text: text.to_string(),
                reason: format!("number_not_in_evidence:{}", bad.join(",")),
            });
            continue;
        }

        verified.push(ClaimInput {
            text: text.to_string(),
            cites,
            quote: quote.to_string(),
        });
    }

    ClaimVerificationResult { verified, dropped }
}
