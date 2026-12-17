pub mod database;
pub mod domain;
pub mod error;
pub mod evidence;
pub mod models;
pub mod scripture;
pub mod search;

use std::path::PathBuf;

use database::connection::open_readonly;
use database::verification;
use error::EngineError;
use evidence::{grounding, verifier};
use models::{BackupValidationRecord, ClaimInput, ClaimVerificationResult, DatabaseReport};
use models::{EvidencePassage, FootnoteInsertResult, FootnoteRefInput, KandaRecord};
use models::{LegacyBookmarkRecord, LegacyPositionRecord, MantraRecord, ResolvedIdentity};
use models::{SearchHitRecord, ShlokaRecord, VedaSummaryRecord};

uniffi::setup_scaffolding!();

#[derive(uniffi::Object)]
pub struct SwadhyayCore {
    core_db_path: PathBuf,
    ramayana_db_path: PathBuf,
    master_db_path: Option<PathBuf>,
    packs_dir: PathBuf,
}

#[uniffi::export]
impl SwadhyayCore {
    #[uniffi::constructor]
    pub fn new(
        core_db_path: String,
        ramayana_db_path: String,
        master_db_path: Option<String>,
        packs_dir: String,
    ) -> Self {
        Self {
            core_db_path: PathBuf::from(core_db_path),
            ramayana_db_path: PathBuf::from(ramayana_db_path),
            master_db_path: master_db_path.map(PathBuf::from),
            packs_dir: PathBuf::from(packs_dir),
        }
    }

    pub fn verify_databases(&self) -> Result<DatabaseReport, EngineError> {
        verification::verify_core_and_ramayana(&self.core_db_path, &self.ramayana_db_path)
    }

    pub fn verify_sha256_file(
        &self,
        file_path: String,
        expected_hex: String,
    ) -> Result<bool, EngineError> {
        verification::verify_sha256_file(&PathBuf::from(file_path), &expected_hex)
    }

    pub fn verify_sqlite_quick_check(&self, file_path: String) -> Result<bool, EngineError> {
        verification::verify_sqlite_quick_check(&PathBuf::from(file_path))
    }

    pub fn get_veda_summaries(&self) -> Result<Vec<VedaSummaryRecord>, EngineError> {
        let conn = open_readonly(&self.core_db_path)?;
        scripture::vedas::get_veda_summaries(&conn)
    }

    pub fn get_first_mantra(&self, veda_id: i32) -> Result<Option<MantraRecord>, EngineError> {
        let conn = open_readonly(&self.core_db_path)?;
        scripture::vedas::get_first_mantra(&conn, veda_id)
    }

    pub fn get_mantra_by_id(&self, id: i32) -> Result<Option<MantraRecord>, EngineError> {
        let conn = open_readonly(&self.core_db_path)?;
        scripture::vedas::get_mantra_by_id(&conn, id)
    }

    pub fn get_next_mantra(
        &self,
        veda_id: i32,
        current_id: i32,
    ) -> Result<Option<MantraRecord>, EngineError> {
        let conn = open_readonly(&self.core_db_path)?;
        scripture::vedas::get_next_mantra(&conn, veda_id, current_id)
    }

    pub fn get_prev_mantra(
        &self,
        veda_id: i32,
        current_id: i32,
    ) -> Result<Option<MantraRecord>, EngineError> {
        let conn = open_readonly(&self.core_db_path)?;
        scripture::vedas::get_prev_mantra(&conn, veda_id, current_id)
    }

    pub fn get_level1_list(&self, veda_id: i32) -> Result<Vec<i32>, EngineError> {
        let conn = open_readonly(&self.core_db_path)?;
        scripture::vedas::get_level1_list(&conn, veda_id)
    }

    pub fn get_level2_list(&self, veda_id: i32, level1: i32) -> Result<Vec<i32>, EngineError> {
        let conn = open_readonly(&self.core_db_path)?;
        scripture::vedas::get_level2_list(&conn, veda_id, level1)
    }

    pub fn get_level3_list(
        &self,
        veda_id: i32,
        level1: i32,
        level2: i32,
    ) -> Result<Vec<i32>, EngineError> {
        let conn = open_readonly(&self.core_db_path)?;
        scripture::vedas::get_level3_list(&conn, veda_id, level1, level2)
    }

    pub fn get_mantra_no_list(
        &self,
        veda_id: i32,
        level1: Option<i32>,
        level2: Option<i32>,
        level3: Option<i32>,
    ) -> Result<Vec<i32>, EngineError> {
        let conn = open_readonly(&self.core_db_path)?;
        scripture::vedas::get_mantra_no_list(&conn, veda_id, level1, level2, level3)
    }

    pub fn get_mantra_at(
        &self,
        veda_id: i32,
        level1: Option<i32>,
        level2: Option<i32>,
        level3: Option<i32>,
        mantra_no: i32,
    ) -> Result<Option<MantraRecord>, EngineError> {
        let conn = open_readonly(&self.core_db_path)?;
        scripture::vedas::get_mantra_at(&conn, veda_id, level1, level2, level3, mantra_no)
    }

    pub fn get_kandas(&self) -> Result<Vec<KandaRecord>, EngineError> {
        let conn = open_readonly(&self.ramayana_db_path)?;
        scripture::ramayana::get_kandas(&conn)
    }

    pub fn get_shloka_by_id(&self, id: i32) -> Result<Option<ShlokaRecord>, EngineError> {
        let conn = open_readonly(&self.ramayana_db_path)?;
        scripture::ramayana::get_shloka_by_id(&conn, id)
    }

    pub fn get_next_shloka(
        &self,
        kanda_id: i32,
        current_id: i32,
    ) -> Result<Option<ShlokaRecord>, EngineError> {
        let conn = open_readonly(&self.ramayana_db_path)?;
        scripture::ramayana::get_next_shloka(&conn, kanda_id, current_id)
    }

    pub fn get_prev_shloka(
        &self,
        kanda_id: i32,
        current_id: i32,
    ) -> Result<Option<ShlokaRecord>, EngineError> {
        let conn = open_readonly(&self.ramayana_db_path)?;
        scripture::ramayana::get_prev_shloka(&conn, kanda_id, current_id)
    }

    pub fn search_scriptures(
        &self,
        query: String,
        limit: i32,
    ) -> Result<Vec<SearchHitRecord>, EngineError> {
        let core_conn = open_readonly(&self.core_db_path)?;
        let ram_conn = open_readonly(&self.ramayana_db_path)?;
        search::search_scriptures(&core_conn, &ram_conn, &query, limit)
    }

    pub fn grounded_search_json(&self, request_json: String) -> Result<String, EngineError> {
        grounding::search_json(
            &self.core_db_path,
            &self.ramayana_db_path,
            self.master_db_path.as_deref(),
            &self.packs_dir,
            &request_json,
        )
    }

    pub fn grounded_coverage_json(&self) -> Result<String, EngineError> {
        grounding::coverage_json(self.master_db_path.as_deref(), &self.packs_dir)
    }

    pub fn resolve_legacy_hash(&self, raw_hash: String) -> ResolvedIdentity {
        domain::migration::resolve_legacy_hash(
            &self.core_db_path,
            &self.ramayana_db_path,
            &self.packs_dir,
            &raw_hash,
        )
    }
}

#[uniffi::export]
pub fn engine_version() -> String {
    env!("CARGO_PKG_VERSION").to_string()
}

#[uniffi::export]
pub fn escape_fts_query(query: String) -> String {
    search::escape_fts_query(&query)
}

#[uniffi::export]
pub fn escape_like_query(query: String) -> String {
    search::escape_like(&query)
}

#[uniffi::export]
pub fn verify_claims_typed(
    claims: Vec<ClaimInput>,
    passages: Vec<EvidencePassage>,
    question: String,
) -> ClaimVerificationResult {
    verifier::verify_claims(&claims, &passages, &question)
}

#[uniffi::export]
pub fn verify_claims_json(
    claims_json: String,
    passages_json: String,
    question: String,
) -> Result<String, EngineError> {
    let claims: Vec<ClaimInput> = serde_json::from_str(&claims_json)?;
    let passages: Vec<EvidencePassage> = serde_json::from_str(&passages_json)?;
    let res = verifier::verify_claims(&claims, &passages, &question);
    Ok(serde_json::to_string(&res)?)
}

#[uniffi::export]
pub fn validate_backup_json(json: String) -> BackupValidationRecord {
    domain::backup::validate_backup_json(&json)
}

#[uniffi::export]
pub fn sign_backup_json(json: String) -> Result<String, EngineError> {
    domain::backup::sign_backup_json(&json)
}

#[uniffi::export]
pub fn insert_footnotes(content: String, refs: Vec<FootnoteRefInput>) -> FootnoteInsertResult {
    domain::footnotes::insert_footnotes(&content, &refs)
}

#[uniffi::export]
pub fn to_superscript_digits(num_str: String) -> String {
    domain::footnotes::to_superscript_digits(&num_str)
}

#[uniffi::export]
pub fn parba_no_from_legacy_id(legacy_id: i32) -> Option<i32> {
    domain::migration::parba_no_from_legacy_id(legacy_id)
}

#[uniffi::export]
pub fn parse_legacy_bookmarks(json: String) -> Result<Vec<LegacyBookmarkRecord>, EngineError> {
    domain::migration::parse_legacy_bookmarks(&json)
}

#[uniffi::export]
pub fn parse_legacy_reading_positions(
    json: String,
) -> Result<Vec<LegacyPositionRecord>, EngineError> {
    domain::migration::parse_legacy_reading_positions(&json)
}

#[uniffi::export]
pub fn pick_latest_reading_position(
    json: String,
) -> Result<Option<LegacyPositionRecord>, EngineError> {
    domain::migration::pick_latest_reading_position(&json)
}
