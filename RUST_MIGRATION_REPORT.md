# Swadhyay — Rust Hybrid Migration Final Report

> **Honesty & Verification Summary**: All Rust workspace crates, UniFFI 0.28.3 bindings interface, Kotlin fallback adapters, JS bridge wiring, Gradle NDK/dependency updates, GitHub Actions CI workflows, and Phase 0–7 docs have been written cleanly. **Local compilation, NDK cross-compilation, and test execution remain `BLOCKED` in this container** because `.git`, `rustc`/`cargo`/`cargo-ndk`, JDK 17, Android SDK, and Android NDK are not present here.

---

## 1. Completed Work (Source & Configuration)

1. **Rust Core Workspace (`/rust/`)**:
   - Workspace `/rust/Cargo.toml`, `/rust/rust-toolchain.toml`, `/rust/.cargo/config.toml` (16 KB ELF page alignment `-Wl,-z,max-page-size=16384` for `arm64-v8a` & `x86_64`), and `/rust/build_android.sh`.
   - Crate `swadhyay_core` (`cdylib`, `staticlib`, `rlib`) using `uniffi = "0.28.3"` (proc-macro scaffolding + `uniffi-bindgen` binary) and `rusqlite = "0.32.1"` (`bundled` SQLite with guaranteed FTS5 `unicode61`).
   - **Modules implemented**:
     - `database/`: read-only connection pool helper (`SQLITE_OPEN_READ_ONLY | SQLITE_OPEN_NO_MUTEX`, `PRAGMA query_only = ON`) and `verification.rs` (`core.db` & `ramayana_core.db` schema/count checks, SHA-256 verification, SQLite `PRAGMA quick_check`).
     - `scripture/`: `vedas.rs` and `ramayana.rs` query layers.
     - `search/`: `escape_fts_query`, `escape_like`, `search_vedas`, `search_ramayana`, `search_scriptures` (with automatic FTS5 -> LIKE fallback).
     - `evidence/`: `grounding.rs` (multi-DB `GroundedRetriever` + `coverage_json` + UTF-8 safe `window_text`) and `verifier.rs` (deterministic `core.js` parity: `digits_to_ascii`, `norm_for_match`, `number_tokens`, `parse_gita_refs`, `fallback_terms`, `verify_claims`).
     - `domain/`: `backup.rs` (schema/SHA-256 validation supporting both unescaped and Android `org.json` `\/`-escaped strings), `migration.rs` (legacy bookmark/reading-position JSON parsers & `#/...` / `K.S.N` hash resolution), and `footnotes.rs` (UTF-16 `MarkerSpan` calculation with `fancy-regex` Bengali-digit negative lookaround).
   - **Rust tests written**: `database_tests.rs`, `search_tests.rs`, `retrieval_tests.rs`, `domain_tests.rs`.
2. **Kotlin & JS Bridge Integration (`app/src/`)**:
   - `NativeEngineProvider.kt`: thread-safe `.so` loader reusing Room DB files before falling back to `noBackupFilesDir/native_dbs/` extraction, returning `null` safely when `.so` is absent.
   - Wired Rust delegation + safe Kotlin fallbacks into: `DatabaseVerifier.kt` (never masks `report.ok == false`), `VedaRepository.kt`, `SearchRepository.kt`, `GroundedRetriever.kt`, `AgentBridge.kt` + `assets/agent/app.js` (`verifyClaims`), `FootnoteMarkerInserter.kt`, `MahabharataManifest.kt`, `LegacyMigrationEngine.kt`, `BackupSerializer.kt`, `PackDownloadManager.kt` (`verifySqliteQuickCheck`), `ReaderActivity.kt`, and `ShellActivity.kt`.
   - Added `NativeEngineFallbackTest.kt` to verify fallback safety when `.so` is unloaded.
3. **Pre-Existing Repo Repairs**:
   - Repaired 8 Kotlin source/test files that arrived truncated at 4102 bytes ending with `... ` (`BackupSerializer.kt`, `BackupSerializerTest.kt`, `AuthSessionStore.kt`, `GoogleAuthManager.kt`, `DriveAuthManager.kt`, `DriveAppDataClient.kt`, `PersonalBackupRepository.kt`, `UiComponents.kt`).
   - Added missing Gradle dependencies (`jna`, `credentials`, `googleid`, `play-services-auth`, `google-api-services-drive`), `BuildConfig.GOOGLE_WEB_CLIENT_ID`, `signingConfigs["prod"]`, UniFFI `sourceSets`, and `META-INF/*` packaging excludes in `/app/build.gradle.kts`.
4. **CI/CD Workflows**:
   - Updated `/.github/workflows/android.yml` and `/.github/workflows/release.yml` to run `cargo fmt --check`, `cargo clippy`, `cargo test` (against downloaded Release `v1` DBs), `uniffi-bindgen`, `cargo-ndk`, Gradle unit tests, APK assembly, and `unzip -l` `.so` ABI verification.

---

## 2. Partially Completed Work (Code Written, Verification Pending CI)

- All Rust <-> Kotlin hybrid modules listed above are implemented in source (`PARTIAL` in `MIGRATION_PARITY_MATRIX.md`) because they have **not yet been compiled or executed** through `cargo test`, `uniffi-bindgen`, `cargo ndk`, `./gradlew :app:testDevDebugUnitTest`, or Android device tests.
- `VedaRepository` delegates mantra navigation/level lookups to Rust while keeping `getVedaSummaries()` and `getTotalMantraCount()` on Room; `RamayanaRepository` remains on Room pending future `shloka_no` positional query optimization.

---

## 3. Blocked Work

- **Git Branch `rust-hybrid-migration`**: `BLOCKED` locally — `/app/applet` has no `.git` directory.
- **Rust Build, `cargo test`, `cargo clippy`, `uniffi-bindgen`, `cargo-ndk`**: `BLOCKED` locally — no `rustc`/`cargo`/Android NDK in container.
- **Gradle Compile, Unit Tests, APK Build, `.so` Packaging Verification**: `BLOCKED` locally — no JDK 17, Gradle cache, or Android SDK in container.
- **Runtime Performance Benchmarks, Memory Profiling, & APK Size Diff**: `BLOCKED` locally — documented in `/PERFORMANCE_BENCHMARK.md`.
- **Prod Release Signed Build**: `BLOCKED` until repository owner configures `PROD_KEYSTORE_BASE64`, `PROD_KEYSTORE_PASSWORD`, `PROD_KEY_ALIAS`, and `PROD_KEY_PASSWORD` secrets in GitHub Actions.

---

## 4. Features Intentionally Not Migrated (`NOT MIGRATED`)

Kept in Kotlin / WebView JS per the hybrid responsibility boundary:
- Android UI / Dark Manuscript Theme (`AppColors`, `UiTokens`, `CosmicBackgroundView`, `GlowBox`, `FontEnforcer`, `FontManager`, all Activities & ViewModels).
- Audio foreground service & artwork (`MantraPlayerService`, `MantraAudioResolver`, `ListeningModeActivity`, `MantraArtGenerator`).
- `UserPrefs`, `SettingsRepository` (`DataStore<Preferences>`), `UpdateChecker`, `AppUpdateWorker`.
- `GoogleAuthManager`, `DriveAuthManager`, `AuthSessionStore`, `DriveAppDataClient`, `PersonalBackupRepository` runtime transport/OAuth.
- `MasterDatabase` write operations (`library_book_*` ingestion and `library_book_selections` highlights/bookmarks — retained single-writer in Room).
- WebView `index.html` + `Puter.js` chat/auth orchestration.
- Superseded/unused baseline files (`MainActivity.kt`, `DatabaseAssetManager.kt`, `PackDownloader.kt`).

---

## 5. Test & Build Results Summary

| Check | Status | Notes |
|---|---|---|
| Release `v1` DB verification (`core.db`, `ramayana_core.db`) | **PASS** (Python `sqlite3` in Phase 0) | `vedas=4`, `mantras=20380`, `kandas=6`, `shlokas=17802`, SHA-256 verified |
| WebView JS syntax (`node --check`) | **PASS** | `core.js` and `app.js` valid ES syntax |
| Static truncation & FFI method alignment scan | **PASS** | Zero `...` truncations; zero missing `NativeEngineProvider` calls |
| `cargo fmt` / `cargo clippy` / `cargo test` | **BLOCKED (NOT RUN)** | Scheduled in `.github/workflows/android.yml` |
| `./gradlew :app:testDevDebugUnitTest` | **BLOCKED (NOT RUN)** | Scheduled in `.github/workflows/android.yml` |
| `./gradlew :app:assembleDevDebug` & `assembleProdRelease` | **BLOCKED (NOT RUN)** | Scheduled in `android.yml` & `release.yml` |

---

## 6. Supported ABIs, Performance & APK Size

- **Configured ABIs**:
  - `devDebug`: `arm64-v8a`, `armeabi-v7a`, `x86_64` (platform API `24`).
  - `prodRelease`: `arm64-v8a`, `armeabi-v7a`.
  - `x86` (`i686`) is supported in `/rust/rust-toolchain.toml` if explicitly requested, omitted from default APK ABIs to constrain APK size.
- **Performance & APK Size Comparisons**: `BLOCKED / NOT MEASURED` (see `/PERFORMANCE_BENCHMARK.md`).

---

## 7. Known Risks

1. **First CI Compilation**: UniFFI Kotlin bindings (`app/build/generated/uniffi/main/kotlin`) have not been generated locally yet; verify exact generated Kotlin method names/nullability (especially camelCase conversions of `swadhyay_core` methods) on the first CI run of `.github/workflows/android.yml`.
2. **Pre-Existing Truncated Auth/Backup/UI Files**: The 6 truncated `.kt` files (`AuthSessionStore.kt`, `GoogleAuthManager.kt`, `DriveAuthManager.kt`, `DriveAppDataClient.kt`, `PersonalBackupRepository.kt`, `UiComponents.kt`) were restored from context; diff them carefully against the original upstream Git commit.
3. **Pre-Existing Baseline UI Gaps (Preserved, Not Introduced by Migration)**:
   - `ShellActivity` Search/Bookmark click handlers only navigate for `kind == "veda"`, and `openLibraryBook` does not branch on `type == "rabindra"`.
   - `ShellActivity` Settings UI is not yet wired to `GoogleAuthManager`/`PersonalBackupRepository`.
4. **Backup Hash Compatibility**: `BackupSerializer.toJson` on Android uses AOSP `org.json` which may escape `/` as `\/`. `rust/swadhyay_core/src/domain/backup.rs` explicitly validates against both unescaped and `\/`-escaped canonical JSON digests.

---

## 8. Rollback Instructions

Every migrated Kotlin path retains its original Kotlin implementation behind `NativeEngineProvider`:
1. **Runtime Immediate Rollback (Zero Feature Loss)**:
   - Have `NativeEngineProvider.isLibraryLoaded()` return `false` (or remove `System.loadLibrary("swadhyay_core")`). All features immediately revert to 100% Kotlin/Room/JS execution without data loss.
2. **Build-Level Rollback**:
   - Revert `NativeEngineProvider` calls in the 8 Kotlin adapter files + `app/assets/agent/app.js`, remove the `rust/` build step from `.github/workflows/*.yml`, and remove `net.java.dev.jna:jna` + UniFFI `sourceSets` from `/app/build.gradle.kts`.
   - Keep the repaired `4102`-byte Kotlin files and missing Google Auth/Drive Gradle dependencies in `app/build.gradle.kts`, as those fixed pre-existing baseline build issues.
