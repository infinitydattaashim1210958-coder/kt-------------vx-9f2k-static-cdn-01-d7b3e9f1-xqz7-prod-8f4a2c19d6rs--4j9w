use std::path::PathBuf;

use swadhyay_core::database::verification;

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

    let report = verification::verify_core_and_ramayana(&core, &ram).expect("verify dbs");
    let details = &report.details;
    let core_ok = report.core_tables_ok;
    let ram_ok = report.ramayana_tables_ok;
    assert!(core_ok, "core tables check failed: {details}");
    assert!(ram_ok, "ramayana tables check failed: {details}");
    assert_eq!(report.core_veda_count, verification::EXPECTED_VEDA_COUNT);
    assert_eq!(
        report.core_mantra_count,
        verification::EXPECTED_MANTRA_COUNT
    );
    assert_eq!(
        report.ramayana_kanda_count,
        verification::EXPECTED_KANDA_COUNT
    );
    assert_eq!(
        report.ramayana_shloka_count,
        verification::EXPECTED_SHLOKA_COUNT
    );
    assert!(report.ok);
}
