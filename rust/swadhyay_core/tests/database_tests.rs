use std::path::PathBuf;

use swadhyay_core::database::verification::verify_core_and_ramayana;
use swadhyay_core::database::verification::{EXPECTED_KANDA_COUNT, EXPECTED_MANTRA_COUNT};
use swadhyay_core::database::verification::{EXPECTED_SHLOKA_COUNT, EXPECTED_VEDA_COUNT};

fn locate_asset(name: &str) -> Option<PathBuf> {
    let candidates = [
        PathBuf::from(format!("app/src/main/assets/databases/{name}")),
        PathBuf::from(format!("../app/src/main/assets/databases/{name}")),
        PathBuf::from(format!("../../app/src/main/assets/databases/{name}")),
    ];
    candidates.into_iter().find(|p| p.exists())
}

#[test]
fn verify_production_databases_when_assets_present() {
    let core = locate_asset("core.db");
    let ram = locate_asset("ramayana_core.db");
    let (Some(core), Some(ram)) = (core, ram) else {
        let msg = "SKIPPED in unit-only env: core.db / ramayana_core.db assets not downloaded yet";
        eprintln!("{msg}");
        return;
    };

    let report = verify_core_and_ramayana(&core, &ram).expect("verify production dbs");
    let details = &report.details;
    let core_ok = report.core_tables_ok;
    let ram_ok = report.ramayana_tables_ok;
    assert!(core_ok, "core tables check failed: {details}");
    assert!(ram_ok, "ramayana tables check failed: {details}");
    assert_eq!(report.core_veda_count, EXPECTED_VEDA_COUNT);
    assert_eq!(report.core_mantra_count, EXPECTED_MANTRA_COUNT);
    assert_eq!(report.ramayana_kanda_count, EXPECTED_KANDA_COUNT);
    assert_eq!(report.ramayana_shloka_count, EXPECTED_SHLOKA_COUNT);
    assert!(report.ok);
}
