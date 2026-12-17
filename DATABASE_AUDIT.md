# Swadhyay — Database & Content Pack Audit (Phase 0 Baseline)

> **Audit Date**: Phase 0 pre-migration audit
> **Local Repository Assets Status**: `app/src/main/assets/databases/` does **NOT** exist in the imported workspace (`has_local_assets = false`), and `app/schemas/` does **NOT** exist (`has_room_schemas = false`).
> **External Release `v1` Verification Status**: **VERIFIED** read-only against GitHub Releases API and downloaded into `/tmp` for SHA-256, schema, index, FTS5, and exact row-count inspection via Python 3 `sqlite3` (3.40.1), then deleted from `/tmp`.

---

## 1. Authoritative Content Repository & Packaging Reality

- **Content CDN / DB Repository**:
  `infinitydattaashim1210958-coder/-------------vx-9f2k-static-cdn-01-d7b3e9f1-xqz7-prod-8f4a2c19d6rs--4j9w`
- **Core Release Tag**: `v1` (`Database v1`)
- **How Core DBs Reach the APK**:
  - `.github/workflows/android.yml` and `.github/workflows/release.yml` download `core.db.gz` and `ramayana_core.db.gz` from Release `v1`, `gunzip` them into `app/src/main/assets/databases/`, and verify `core.db` & `ramayana_core.db` exist before running `:app:testDevDebugUnitTest` and `:app:assembleDevDebug`.
  - `CoreDatabase.kt` and `RamayanaCoreDatabase.kt` load them via Room `.createFromAsset("databases/core.db")` and `.createFromAsset("databases/ramayana_core.db")`.
  - **Dead Code Identified**: `DatabaseAssetManager.kt` implements an older runtime download flow (`files/databases/*.db`) that is **unused** by `CoreDatabase`/`RamayanaCoreDatabase`/`SwadhyayApp`. It uses raw file-size thresholds (`> 1_000_000` / `> 500_000` bytes) with **no SHA-256 verification**.

---

## 2. Release `v1` Verified File & Integrity Details

Verified via `https://api.github.com/repos/infinitydattaashim1210958-coder/-------------vx-9f2k-static-cdn-01-d7b3e9f1-xqz7-prod-8f4a2c19d6rs--4j9w/releases/tags/v1`:

| Asset | Compressed Size | Uncompressed Size | GitHub API Digest & Verified Local SHA-256 | SQLite `user_version` |
|---|---:|---:|---|---:|
| `core.db.gz` → `core.db` | 8,234,751 bytes (7.85 MiB) | 33,538,048 bytes (31.98 MiB) | `sha256:7cb0cd98026c5a0ce430bf091c20f173dfcc3e68916bdb8c8a96ad2d8c44f1e8` (Match: `True`) | `0` |
| `ramayana_core.db.gz` → `ramayana_core.db` | 2,665,621 bytes (2.54 MiB) | 8,048,640 bytes (7.68 MiB) | `sha256:adac41649cec1b099a1e3fa19b299bd8a1d2aeb876c97cf18e9bafdb132d0308` (Match: `True`) | `0` |

---

## 3. Verified Schemas, Indexes & Exact Row Counts

### 3.1 `core.db` (`CoreDatabase`, Room `version = 1`, `exportSchema = false`)

| Table / Virtual Table | Exact Row Count | Schema (`sqlite_master`) |
|---|---:|---|
| `vedas` | **4** | `(id INTEGER PRIMARY KEY, code TEXT UNIQUE NOT NULL, name TEXT NOT NULL, level1_label TEXT, level2_label TEXT, level3_label TEXT, mantra_no_label TEXT)` |
| `mantras` | **20,380** | `(id INTEGER PRIMARY KEY, veda_id INTEGER NOT NULL, mantra_ref_id TEXT NOT NULL, level1 INTEGER, level2 INTEGER, level3 INTEGER, mantra_no INTEGER, sanskrit_text TEXT, sanskrit_swara TEXT, devata TEXT, rishi TEXT, chhanda TEXT, swara TEXT, UNIQUE(veda_id, mantra_ref_id))` |
| `scholars` | **115** | `(id INTEGER PRIMARY KEY, veda_id INTEGER NOT NULL, name TEXT NOT NULL, language TEXT, display_order INTEGER DEFAULT 100, pack_file TEXT, pack_size_bytes INTEGER, entry_count INTEGER, UNIQUE(veda_id, name, language))` |
| `scholar_fields` | **381** | `(id INTEGER PRIMARY KEY, scholar_id INTEGER NOT NULL, field_key TEXT NOT NULL, display_order INTEGER, UNIQUE(scholar_id, field_key))` |
| `bhashya_presence` | **195,046** | `(mantra_id INTEGER NOT NULL, scholar_id INTEGER NOT NULL, PRIMARY KEY (mantra_id, scholar_id))` |
| `search_index` (FTS5) | **20,380** | `CREATE VIRTUAL TABLE search_index USING fts5(veda_code, mantra_ref_id, content, tokenize='unicode61')` (+ internal `_config`, `_content`, `_data`, `_docsize`, `_idx` tables) |

**Indexes on `core.db`**:
- `idx_mantras_nav ON mantras(veda_id, level1, level2, level3, mantra_no)`
- `idx_mantras_ref ON mantras(veda_id, mantra_ref_id)`
- `idx_presence_mantra ON bhashya_presence(mantra_id)`
- Autoindexes for `UNIQUE` / `PRIMARY KEY` constraints.

**Cross-check with `DatabaseVerifier.kt` & `DatabaseVerificationTest.kt`**:
- Expected `vedas = 4`, `mantras = 20380` — **EXACT MATCH**.

---

### 3.2 `ramayana_core.db` (`RamayanaCoreDatabase`, Room `version = 1`, `exportSchema = false`)

| Table / Virtual Table | Exact Row Count | Schema (`sqlite_master`) |
|---|---:|---|
| `kandas` | **6** | `(id INTEGER PRIMARY KEY, name TEXT NOT NULL, english_name TEXT, sarga_count INTEGER)` (Note: 6 kandas — Uttarakanda is not in this dataset) |
| `sargas` | **534** | `(id INTEGER PRIMARY KEY, kanda_id INTEGER NOT NULL, chapter INTEGER NOT NULL, name TEXT)` |
| `shlokas` | **17,802** | `(id INTEGER PRIMARY KEY, kanda_id INTEGER NOT NULL, sarga_id INTEGER NOT NULL, sanskrit TEXT NOT NULL)` |
| `shlokas_fts` (FTS5) | **17,802** | `CREATE VIRTUAL TABLE shlokas_fts USING fts5(sanskrit, content="shlokas", content_rowid="id")` (+ internal `_config`, `_data`, `_docsize`, `_idx` tables) |

**Indexes on `ramayana_core.db`**:
- `idx_sargas_kanda ON sargas(kanda_id)`
- `idx_shlokas_kanda ON shlokas(kanda_id)`
- `idx_shlokas_sarga ON shlokas(sarga_id)`

**Cross-check with `DatabaseVerifier.kt` & `DatabaseVerificationTest.kt`**:
- Expected `kandas = 6`, `shlokas = 17802` — **EXACT MATCH**.

---

### 3.3 `swadhyay_master` (`MasterDatabase.kt`, Room `version = 3`, `exportSchema = true`)

Created dynamically on-device with WAL mode (`PRAGMA synchronous=NORMAL; PRAGMA foreign_keys=ON;`):

| Table | Schema Role | Migration History |
|---|---|---|
| `installed_packages` | Tracks installed packs (`package_id PK`, `category`, `source_id`, `title`, `version`, `installed_at`, `source_id_text`) | v1 |
| `veda_bhashya_contents` | Downloaded Veda commentaries (`scholar_id`, `mantra_id`, `field_key` PK, `value`) | v1 |
| `ramayana_kanda_bhashya_contents` | Downloaded Ramayana commentaries (`scholar_id`, `shloka_id`, `field_key` PK, `value`) | v1 |
| `mahabharata_adhyayas` | Legacy master-DB Mahabharata adhyaya cache | v1 (currently unused by `MahabharataRepository` which queries per-parba packs) |
| `mahabharata_upakhyanas` | Legacy master-DB Mahabharata upakhyana cache | v1 (currently unused) |
| `library_book_chapters` | DB-book chapters (`book_id`, `chapter_id` PK, formatting flags) | Added in `MIGRATION_1_2` |
| `library_book_paragraphs` | DB-book paragraphs (`id` PK, `book_id`, `chapter_id`, `content`, styling) | Added in `MIGRATION_1_2` |
| `library_book_refs` | Footnotes per paragraph (`para_seq`, `ref_seq`, `ref_number`, `ref_note`) | Added in `MIGRATION_1_2` |
| `library_book_paragraphs_fts` (FTS5) | `fts5(content, book_id UNINDEXED, chapter_id UNINDEXED, para_id UNINDEXED)` | Added in `MIGRATION_1_2` / `onCreate` |
| `library_book_selections` | User highlights & bookmarks (`book_id`, `chapter_id`, `para_seq`, `sel_start`, `sel_end`, `selected_text`, `kind`, `created_at`) | Added in `MIGRATION_2_3` |

**Finding**: `MasterDatabase.kt` sets `exportSchema = true` and `app/build.gradle.kts` passes `ksp { arg("room.schemaLocation", "$projectDir/schemas") }`, yet `/app/schemas/` is missing from the repository.

---

### 3.4 On-Demand Content Packs (Fetched via `PackDownloadManager` / `LibraryRepository`)

| Corpus | Source Path in CDN Repo | Local Storage Path | Confirmed Pack Table Schema (from Kotlin Repos) |
|---|---|---|---|
| **Veda Bhashya** | `main/<pack_file>` (from `core.db` `scholars.pack_file`) | `filesDir/packs/<pack>` | `bhashya_contents` / `veda_bhashya_contents` imported or queried directly via `BhashyaRepository` |
| **Ramayana Bhashya** | `main/ramayana_bhashya/...` | `filesDir/packs/<pack>` | `RamayanaBhashyaRepository` |
| **Gita Core Text** | `main/gita_bhasya/slok_deva_translit_db.gz` | `filesDir/packs/slok_deva_translit_db` | `shlok(id, chapter, verse, verse_id, speaker, slok, transliteration)` |
| **Gita Commentaries** | `main/gita_bhasya/*.gz` (20 entries in `GitaManifest`) | `filesDir/packs/<pack>` | `commentary(id, chapter, verse, verse_id, author, et, ht, ec, hc, sc)` |
| **Mahabharata** | `main/mahabharata_kaliprasanna/mahabharata_parba_{1..18}.db.gz` | `filesDir/packs/mahabharata_parba_{1..18}.db` | `adhyayas(id, ...)`, `upakhyanas(id, adhyaya_id, bishoy, content)`, optional `upakhyanas_fts` |
| **Digital Library** | `main/library_books/manifest.json` + `.html` or `.db` / `.db.gz` or `rabindra.db.gz` | `filesDir/library/` or `filesDir/packs/` or imported into `MasterDatabase` | `LibraryDbBookRepository` imports chapters/paragraphs/refs into `MasterDatabase` + `library_book_paragraphs_fts` |

---

## 4. Database Risks & Migration Recommendations

1. **Zero SHA-256 verification on runtime pack downloads**: `PackDownloadManager.kt` downloads `.gz` packs directly over HTTPS without verifying a SHA-256 checksum or SQLite `PRAGMA quick_check`. A partial/corrupt gzip stream leaves a broken `.db` file in `filesDir/packs/` or throws mid-extraction. **Rust Phase 1/3 fix**: atomic `.part` download + optional manifest SHA-256 verification + `PRAGMA quick_check` before rename.
2. **Commentary tables lack FTS5**: `veda_bhashya_contents` and `ramayana_kanda_bhashya_contents` have composite indexes `(scholar_id, mantra_id)` / `(scholar_id, shloka_id)` only. `GroundedRetriever` intentionally avoids full-table `LIKE` scans on commentary. Future Rust phase can optionally maintain an incremental FTS5 index when commentary packs are installed.
3. **Room + Rust Write Isolation**: Because `core.db` and `ramayana_core.db` are read-only, moving them to Rust `rusqlite` carries zero lock contention risk. `MasterDatabase` (`swadhyay_master`) is read/write; do not write to it from both Room and Rust simultaneously.
4. **FTS5 consistency across Android OEMs**: Bundling SQLite inside `rusqlite` (`features = ["bundled"]`) guarantees identical FTS5 `unicode61` tokenization across API 24–34+ devices regardless of vendor Android SQLite builds.
