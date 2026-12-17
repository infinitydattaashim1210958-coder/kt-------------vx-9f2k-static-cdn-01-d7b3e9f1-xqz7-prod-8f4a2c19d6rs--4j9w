use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct DatabaseReport {
    pub core_mantra_count: i32,
    pub core_veda_count: i32,
    pub ramayana_shloka_count: i32,
    pub ramayana_kanda_count: i32,
    pub core_tables_ok: bool,
    pub ramayana_tables_ok: bool,
    pub ok: bool,
    pub details: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct VedaSummaryRecord {
    pub id: i32,
    pub code: String,
    pub name: String,
    pub level1_label: Option<String>,
    pub level2_label: Option<String>,
    pub level3_label: Option<String>,
    pub mantra_no_label: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct MantraRecord {
    pub id: i32,
    pub veda_id: i32,
    pub mantra_ref_id: String,
    pub level1: Option<i32>,
    pub level2: Option<i32>,
    pub level3: Option<i32>,
    pub mantra_no: Option<i32>,
    pub sanskrit_text: String,
    pub sanskrit_swara: Option<String>,
    pub devata: Option<String>,
    pub rishi: Option<String>,
    pub chhanda: Option<String>,
    pub swara: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct KandaRecord {
    pub id: i32,
    pub name: String,
    pub english_name: Option<String>,
    pub sarga_count: Option<i32>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ShlokaRecord {
    pub id: i32,
    pub kanda_id: i32,
    pub sarga_id: i32,
    pub sarga_chapter: i32,
    pub kanda_name: String,
    pub sanskrit: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct SearchHitRecord {
    pub kind: String,
    pub corpus_id: i32,
    pub item_id: i32,
    pub label: String,
    pub snippet: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct EvidencePassage {
    pub id: String,
    pub source: String,
    pub label: String,
    pub text: String,
    pub score: i32,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct RetrievalResult {
    pub passages: Vec<EvidencePassage>,
    pub warnings: Vec<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct GitaRef {
    pub chapter: i32,
    pub verse: i32,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ClaimInput {
    pub text: String,
    pub cites: Vec<String>,
    pub quote: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct DroppedClaim {
    pub text: String,
    pub reason: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ClaimVerificationResult {
    pub verified: Vec<ClaimInput>,
    pub dropped: Vec<DroppedClaim>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct FootnoteRefInput {
    pub ref_number: Option<String>,
    pub ref_note: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct MarkerSpanRecord {
    pub start: i32,
    pub end: i32,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct FootnoteRecord {
    pub num: String,
    pub note: String,
    pub placed: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct FootnoteInsertResult {
    pub text: String,
    pub markers: Vec<MarkerSpanRecord>,
    pub footnotes: Vec<FootnoteRecord>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ResolvedIdentity {
    pub kind: String,
    pub corpus_id: i32,
    pub item_id: i32,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct LegacyBookmarkRecord {
    pub id: Option<String>,
    pub hash: String,
    pub title: Option<String>,
    pub note: Option<String>,
    pub scroll_percent: Option<i32>,
    pub created_at: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct LegacyPositionRecord {
    pub scripture_key: String,
    pub hash: String,
    pub title: Option<String>,
    pub scroll_percent: Option<i32>,
    pub updated_at: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct BackupValidationRecord {
    pub valid: bool,
    pub reason: String,
}
