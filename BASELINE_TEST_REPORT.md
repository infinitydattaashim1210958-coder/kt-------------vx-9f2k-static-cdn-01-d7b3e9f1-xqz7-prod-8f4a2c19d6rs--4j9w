# Swadhyay — Build & Test Report

> **Truthfulness Notice**: Zero commands or metrics have been fabricated. All commands shown as `NOT RUN (BLOCKED)` could not execute in this sandbox because JDK 17, Gradle cache, Android SDK, Android NDK, `rustc`/`cargo`, and `.git` are absent. Syntax checks that *were* executable (`python3` `sqlite3` on Release `v1`, `node --check` on JS assets, static source checks) are reported with exact outcomes.

---

## 1. Environment Capabilities Check

| Tool / Artifact | Status in Container | Impact |
|---|---|---|
| `node` (`v22.24.0`), `python3`, `sqlite3` (`3.40.1`), `curl` | **PRESENT** | Verified Release `v1` DBs (`core.db`, `ramayana_core.db`) via Python `sqlite3`, validated JS syntax via `node --check`, and ran static repository integrity checks |
| `.git` repository | **ABSENT** | `BLOCKED`: Could not create or switch to branch `rust-hybrid-migration` locally |
| `java` / `javac` (JDK 17), Android SDK, Android NDK | **ABSENT** | `BLOCKED`: Could not run `./gradlew :app:testDevDebugUnitTest` or `:app:assembleDevDebug` |
| `rustc` / `cargo` / `cargo-ndk` | **ABSENT** | `BLOCKED`: Could not run `cargo fmt`, `cargo clippy`, `cargo test`, `uniffi-bindgen`, or `cargo ndk` locally |
| `app/src/main/assets/databases/` (`core.db`, `ramayana_core.db`) | **ABSENT IN WORKSPACE** | Fetched dynamically by CI from DB repo Release `v1` (`verify_production_databases_when_assets_present` skips gracefully when absent) |

---

## 2. Pre-Existing Repository Repairs Applied

During full-repo inspection, **10 files** in the imported workspace were found truncated at exactly `4102` bytes ending with `... `:
- **8 Kotlin files** (repaired so the Android source tree contains zero syntax truncation errors):
  1. `BackupSerializer.kt` (also wired to Rust `validateBackupJson`)
  2. `BackupSerializerTest.kt`
  3. `AuthSessionStore.kt`
  4. `GoogleAuthManager.kt`
  5. `DriveAuthManager.kt`
  6. `DriveAppDataClient.kt`
  7. `PersonalBackupRepository.kt`
  8. `UiComponents.kt`
- **2 Doc files**: `UI_UX_AUDIT.docs`, `UI_UX_SPEC.md` (left untouched).
- **Important**: The 6 auth/backup/UI files repaired beyond byte 4102 (`AuthSessionStore.kt`, `GoogleAuthManager.kt`, `DriveAuthManager.kt`, `DriveAppDataClient.kt`, `PersonalBackupRepository.kt`, `UiComponents.kt`) were reconstructed from their remaining imports, callers, `BackupModels.kt`, `UserPrefs.kt`, `SettingsRepository.kt`, and `MasterDao.kt`; they should be diff-reviewed against upstream source when merged into Git.

In addition, **3 pre-existing `app/build.gradle.kts` blockers** were fixed:
1. Added missing Credential Manager / Google Identity / GIS Auth / Drive dependencies (`androidx.credentials:credentials:1.3.0`, `credentials-play-services-auth:1.3.0`, `googleid:1.1.1`, `play-services-auth:21.2.0`, `google-api-services-drive:v3-rev20240914-2.0.0`) + `META-INF/*` packaging exclusions.
2. Added `BuildConfig.GOOGLE_WEB_CLIENT_ID` (reads `local.properties` or env var, defaults to `""`).
3. Added `signingConfigs["prod"]` guarded on `PROD_KEYSTORE_PATH` so `release.yml` works without breaking dev builds.

---

## 3. Executed Checks (Sandbox)

| Check | Command | Result | Notes |
|---|---|---|---|
| Release `v1` DB verification | Python 3 `sqlite3` against downloaded Release `v1` | **PASS** | `core.db`: `vedas=4`, `mantras=20380`, `scholars=115`, `scholar_fields=381`, `bhashya_presence=195046`, `search_index=20380`; `ramayana_core.db`: `kandas=6`, `sargas=534`, `shlokas=17802`, `shlokas_fts=17802`; SHA-256 digests matched |
| WebView JS syntax check | `node --check app/src/main/assets/agent/core.js && node --check app/src/main/assets/agent/app.js` | **PASS** | Both files parsed cleanly (`JS SYNTAX OK`) |
| Static truncation & bridge check | Python scan of `.kt`, `.kts`, `.rs`, `.toml`, `.yml`, `.js` | **PASS** | Zero remaining `...` EOF truncations; zero unresolved `NativeEngineProvider` calls |

---

## 4. CI / Unexecuted Build & Test Inventory (`NOT RUN (BLOCKED)`)

The following suites are implemented and wired in `rust/build_android.sh`, `.github/workflows/android.yml`, and `.github/workflows/release.yml`, but remain **`NOT RUN (BLOCKED)`** locally:

| Suite / Step | Command | Local Status | Automated in CI |
|---|---|---|---|
| Rust formatting | `cargo fmt --manifest-path rust/Cargo.toml --all --check` | `NOT RUN (BLOCKED)` | Yes (`android.yml` & `release.yml`) |
| Rust linter | `cargo clippy --manifest-path rust/Cargo.toml --all-targets -- -D warnings` | `NOT RUN (BLOCKED)` | Yes (`android.yml` & `release.yml`) |
| Rust tests (`database_tests`, `search_tests`, `retrieval_tests`, `domain_tests`) | `cargo test --manifest-path rust/Cargo.toml --all-targets` | `NOT RUN (BLOCKED)` | Yes (runs *after* Release `v1` DB download so `database_tests` tests real DBs) |
| UniFFI Kotlin bindgen | `cargo run --bin uniffi-bindgen -- generate --library rust/target/release/libswadhyay_core.so --language kotlin --out-dir app/build/generated/uniffi/main/kotlin` | `NOT RUN (BLOCKED)` | Yes (`build_android.sh`) |
| Android `.so` cross-compile | `cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -P 24 -o app/src/main/jniLibs build --release` | `NOT RUN (BLOCKED)` | Yes (`android.yml`; ARM-only in `release.yml`) |
| JVM unit tests (7 classes incl. `NativeEngineFallbackTest`, `DatabaseVerificationTest`) | `./gradlew :app:testDevDebugUnitTest --stacktrace` | `NOT RUN (BLOCKED)` | Yes (`android.yml`) |
| Dev Debug APK build + `.so` ABI check | `./gradlew :app:assembleDevDebug` + `unzip -l` | `NOT RUN (BLOCKED)` | Yes (`android.yml`) |
| Prod Release APK build + `.so` ABI check | `./gradlew :app:assembleProdRelease` + `unzip -l` | `NOT RUN (BLOCKED)` | Yes (`release.yml`, manual dispatch with keystore secrets) |
| Android instrumented tests | `./gradlew :app:connectedDevDebugAndroidTest` | `NOT RUN (BLOCKED)` | No emulator/test sources yet |
