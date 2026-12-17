# Swadhyay — Kotlin + Rust Hybrid Architecture

> **Implementation Status**: The Rust workspace (`rust/swadhyay_core`), UniFFI 0.28.3 proc-macro interface, Kotlin `NativeEngineProvider` fallback bridge, WebView `AgentBridge` claim-verifier bridge, Gradle configuration, and CI/CD workflows are implemented in source. Local compilation (`cargo test`, `cargo ndk`, `./gradlew`) is **BLOCKED** in this container due to absent Rust/NDK/JDK/Android SDK toolchains and `.git`.

---

## 1. Architectural Principle

Swadhyay uses a **controlled hybrid architecture**:
- **Kotlin** owns Android framework APIs, imperative Views, custom Canvas drawing, MediaSession audio service, DataStore preferences, Credential Manager / Google Drive OAuth, WorkManager updates, and WebView/Puter.js lifecycle.
- **Rust (`swadhyay_core`)** owns bundled SQLite (`rusqlite` + FTS5 `unicode61`), database verification, scripture queries, cross-corpus FTS5/LIKE search, `GroundedRetriever` multi-DB evidence retrieval, deterministic claim verification (`verify_claims`), backup JSON/SHA-256 validation, legacy Capacitor migration parsing/hash resolution, and Bengali footnote marker placement.
- **Controlled Fallback**: While Rust integration awaits full CI/device verification, `NativeEngineProvider` returns `null` cleanly if `libswadhyay_core.so` is absent (for instance in pure-JVM tests), letting Kotlin/JS run their original paths—**except** database corruption/verification failures, which are never masked.

---

## 2. Module Structure

```text
Swadhyay/
├── app/
│   ├── build.gradle.kts                     # JNA AAR/JAR, generated UniFFI sourceSet, Auth/Drive deps, prod signing
│   └── src/main/
│       ├── jniLibs/                         # Target dir for cargo-ndk .so outputs (gitignored / CI-built)
│       ├── assets/agent/{index.html,core.js,app.js}
│       └── java/com/kyronix/swadhyaa/
│           ├── data/nativebridge/NativeEngineProvider.kt
│           ├── data/local/DatabaseVerifier.kt
│           ├── data/remote/PackDownloadManager.kt
│           ├── data/repository/{VedaRepository,SearchRepository,MahabharataManifest}.kt
│           ├── data/agent/{GroundedRetriever,AgentBridge}.kt
│           ├── data/backup/BackupSerializer.kt
│           ├── data/migration/LegacyMigrationEngine.kt
│           └── presentation/library/FootnoteMarkerInserter.kt
└── rust/
    ├── Cargo.toml                           # Workspace + size-optimized release profile (opt-level="z", lto=true)
    ├── rust-toolchain.toml                  # stable + 4 Android targets + rustfmt + clippy
    ├── build_android.sh                     # CI & local build script (fmt, clippy, test, uniffi-bindgen, cargo-ndk)
    ├── .cargo/config.toml                   # -Wl,-z,max-page-size=16384 for arm64-v8a & x86_64
    └── swadhyay_core/
        ├── Cargo.toml                       # cdylib, staticlib, rlib; uniffi 0.28.3, rusqlite 0.32.1 (bundled)
        ├── src/
        │   ├── bin/uniffi_bindgen.rs        # uniffi::uniffi_bindgen_main()
        │   ├── lib.rs                       # uniffi::setup_scaffolding!() + SwadhyayCore + free exports
        │   ├── error.rs                     # EngineError (#[derive(uniffi::Error)])
        │   ├── models.rs                    # UniFFI Record definitions
        │   ├── database/
        │   │   ├── mod.rs
        │   │   ├── connection.rs            # SQLITE_OPEN_READ_ONLY | SQLITE_OPEN_NO_MUTEX + query_only=ON
        │   │   └── verification.rs          # core.db / ramayana_core.db verifier, SHA-256, quick_check
        │   ├── scripture/
        │   │   ├── mod.rs
        │   │   ├── vedas.rs                 # Veda summaries, mantra fetch, level1/2/3/no filters
        │   │   └── ramayana.rs              # Kandas, sarga/shloka next/prev/by_id
        │   ├── search/mod.rs                # escape_fts_query, escape_like, search_vedas/ramayana/scriptures
        │   ├── evidence/
        │   │   ├── mod.rs
        │   │   ├── grounding.rs             # Multi-DB GroundedRetriever + coverage JSON
        │   │   └── verifier.rs              # digits_to_ascii, norm_for_match, parse_gita_refs, verify_claims
        │   └── domain/
        │       ├── mod.rs
        │       ├── backup.rs                # validate_backup_json, sign_backup_json
        │       ├── migration.rs             # legacy bookmark/position parsers & DB hash resolvers
        │       └── footnotes.rs             # superscript digits & UTF-16 MarkerSpan calculation
        └── tests/
            ├── database_tests.rs
            ├── search_tests.rs
            ├── retrieval_tests.rs
            └── domain_tests.rs
```

---

## 3. Kotlin / Rust / JS Responsibility Boundaries

| Responsibility | Owner | Rationale |
|---|---|---|
| Activity/ViewModel UI, Swipe, Dark Manuscript Theme, Canvas (`OmSymbolView`, `CosmicBackgroundView`, `MantraArtGenerator`) | Kotlin | Tight Android View/Window/Bitmap coupling |
| `MantraPlayerService`, MediaSession, Notifications, `WorkManager`, `UpdateChecker` | Kotlin | Android OS Service/Intent/Lifecycle ownership |
| Google Credential Manager, Drive OAuth, Drive REST transport, DataStore (`UserPrefs`, `SettingsRepository`) | Kotlin | Android Play Services & DataStore async storage |
| `WebViewAssetLoader`, `AgentActivity`, `Puter.js` LLM auth/chat, DOM rendering | Kotlin + JS | Puter.js requires live browser HTTPS origin & DOM |
| SQLite FTS5 (`unicode61`) bundled engine, `core.db` & `ramayana_core.db` verification, read queries, search | Rust (`rusqlite` bundled) | Identical FTS5 behavior across Android API 24–34+ OEMs; safe read-only C-FFI performance |
| `GroundedRetriever` multi-DB passage selection & deterministic `verify_claims` | Rust | Eliminates SQLite/UTF-8 string duplication across Kotlin & JS; UTF-8 safe windowing |
| Backup SHA-256 validation, legacy JSON/hash migration, footnote UTF-16 span insertion | Rust | Deterministic, zero-Android-dependency pure functions shared cleanly via UniFFI |

---

## 4. UniFFI Interface (`uniffi 0.28.3` Proc-Macro)

- Scaffolding uses `uniffi::setup_scaffolding!()` without a `.udl` file (preventing `.udl` ↔ Rust struct drift).
- **Stateful Handle (`SwadhyayCore`)** takes `(core_db_path, ramayana_db_path, master_db_path, packs_dir)` and exposes:
  - `verify_databases()`, `verify_sha256_file(...)`, `verify_sqlite_quick_check(...)`
  - `get_veda_summaries()`, `get_first_mantra(...)`, `get_mantra_by_id(...)`, `get_next_mantra(...)`, `get_prev_mantra(...)`, `get_level1_list(...)`, `get_level2_list(...)`, `get_level3_list(...)`, `get_mantra_no_list(...)`, `get_mantra_at(...)`
  - `get_kandas()`, `get_shloka_by_id(...)`, `get_next_shloka(...)`, `get_prev_shloka(...)`
  - `search_scriptures(query, limit)`
  - `grounded_search_json(request_json)`, `grounded_coverage_json()`
  - `resolve_legacy_hash(raw_hash)`
- **Stateless Pure Functions**:
  - `engine_version()`, `escape_fts_query(query)`, `escape_like_query(query)`
  - `verify_claims_typed(...)`, `verify_claims_json(...)`
  - `validate_backup_json(json)`, `sign_backup_json(json)`
  - `insert_footnotes(content, refs)`, `to_superscript_digits(num_str)`
  - `parba_no_from_legacy_id(legacy_id)`, `parse_legacy_bookmarks(json)`, `parse_legacy_reading_positions(json)`, `pick_latest_reading_position(json)`
- Generated bindings are output to `app/build/generated/uniffi/main/kotlin` and compiled with `net.java.dev.jna:jna:5.14.0@aar`.

---

## 5. Threading & Database Connection Lifecycle

- **Synchronous Rust + Kotlin Coroutines**: All UniFFI exports are synchronous (`Send + Sync` safe) and invoked on Kotlin `Dispatchers.IO` or `AgentBridge` WebView worker threads, avoiding Tokio runtime memory overhead on Android.
- **Database Paths & Non-Duplication**: `NativeEngineProvider.resolveDbPath` inspects Room's unpacked files (`context.getDatabasePath("core")`, `context.getDatabasePath("ramayana_core")`) first before falling back to atomic `.part` extraction into `noBackupFilesDir/native_dbs/`.
- **Connection Flags**: Rust opens databases per operation in read-only mode using `OpenFlags::SQLITE_OPEN_READ_ONLY | SQLITE_OPEN_NO_MUTEX` + `PRAGMA query_only = ON;` + `PRAGMA busy_timeout = 3000;`.
- **Single-Writer Isolation**: Room (`MasterDatabase`) remains sole writer for `swadhyay_master`; Rust only reads `swadhyay_master` when scanning library books for `GroundedRetriever`.

---

## 6. Error Handling

- Rust defines `EngineError` (`#[derive(Debug, thiserror::Error, uniffi::Error)]`) with structured variants:
  `Database { msg }`, `MissingFile { path }`, `Io { msg }`, `Json { msg }`, `Validation { msg }`, `Integrity { expected, actual }`, `Regex { msg }`.
- UniFFI maps `Result<T, EngineError>` to `EngineException` in Kotlin.
- `NativeEngineProvider` logs `.so` load failures and returns `null` for optional fallback paths, while `DatabaseVerifier` never treats an explicit `report.ok == false` verification failure as a fallback pass.

---

## 7. Native Library Packaging & 16 KB Page Alignment

- **ABIs**:
  - Dev CI (`.github/workflows/android.yml`): `arm64-v8a`, `armeabi-v7a`, `x86_64` (platform API `24`).
  - Prod Release (`.github/workflows/release.yml`): `arm64-v8a`, `armeabi-v7a` (`x86` `i686` excluded from APKs unless requested).
- **Release Profile (`/rust/Cargo.toml`)**: `opt-level = "z"`, `lto = true`, `codegen-units = 1`, `panic = "abort"`, `strip = "symbols"`.
- **16 KB Page Alignment (`/rust/.cargo/config.toml`)**: Passes `-C link-arg=-Wl,-z,max-page-size=16384` for `aarch64-linux-android` and `x86_64-linux-android` for Android 15+ compatibility.
