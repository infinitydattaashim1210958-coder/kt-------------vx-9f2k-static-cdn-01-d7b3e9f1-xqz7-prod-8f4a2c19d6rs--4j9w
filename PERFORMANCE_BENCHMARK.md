# Swadhyay — Performance & Size Benchmark Report

> **Strict Measurement Notice**: **Zero benchmark numbers have been fabricated or guessed.** Because JDK 17, Gradle, Android SDK, Android NDK, `rustc`/`cargo`, and an Android device/emulator are absent in this workspace container, **all latency, memory, and APK/ABI size measurements are `BLOCKED / NOT MEASURED`**. This document records the reproducible benchmark plan, dataset, query suite, and required collection commands to run in CI or on a physical test device.

---

## 1. Target Benchmark Environment

| Parameter | Planned Test Configuration | Current Status |
|---|---|---|
| **Host OS / CI Runner** | Ubuntu (`ubuntu-latest`) for build/APK size; physical ARM64 Android phone (`minSdk 24+`) for runtime timings | `BLOCKED` (no NDK/JDK/device in sandbox) |
| **Rust Profile** | `release` (`opt-level = "z"`, `lto = true`, `codegen-units = 1`, `panic = "abort"`, `strip = "symbols"`) | Configured in `/rust/Cargo.toml` |
| **SQLite Engine** | Kotlin/Android Framework SQLite (Baseline) vs. Rust `rusqlite 0.32.1` (`bundled` SQLite + FTS5 `unicode61`) | Dual-path ready via `NativeEngineProvider` |
| **Build Variants** | `devDebug` (`arm64-v8a`, `armeabi-v7a`, `x86_64`) and `prodRelease` (`arm64-v8a`, `armeabi-v7a`) | Configured in `/app/build.gradle.kts` & CI |

---

## 2. Authoritative Dataset

| Database | Source | Verified Size (Uncompressed) | Verified Record Counts |
|---|---|---|---|
| `core.db` | Release `v1` (`core.db.gz`, 8,234,751 bytes) | 33,538,048 bytes | `vedas=4`, `mantras=20,380`, `scholars=115`, `scholar_fields=381`, `bhashya_presence=195,046`, `search_index=20,380` |
| `ramayana_core.db` | Release `v1` (`ramayana_core.db.gz`, 2,665,621 bytes) | 8,048,640 bytes | `kandas=6`, `sargas=534`, `shlokas=17,802`, `shlokas_fts=17,802` |
| Total Core Corpus | — | 41,586,688 bytes | **38,182** primary mantra/shloka records |

---

## 3. Reproducible Benchmark Query Suite

When executed on device/emulator (Kotlin baseline with `NativeEngineProvider` disabled vs. Rust enabled on identical warm/cold states):

1. **Cold DB Initialization & Verification (`DatabaseVerifier.verify`)**:
   - Open `core.db` + `ramayana_core.db`, check required tables, count `vedas`, `mantras`, `kandas`, `shlokas`.
2. **Exact-Match FTS5 Search**:
   - Devanagari query: `"धर्म"` (`limit = 40`)
   - Bengali / ASCII ref query: `"1.1.1"` (`limit = 40`)
3. **Partial-Text / LIKE Fallback Search**:
   - Special-char query forcing LIKE/escaped path: `"अग्नि* (100%)"` (`limit = 40`)
4. **Filtered / Hierarchical Veda Navigation**:
   - `getLevel1List(1)` -> `getLevel2List(1, 1)` -> `getMantraAt(1, 1, 1, null, 1)` + 50 sequential `getNext` hops.
5. **Grounded Evidence Retrieval (`GroundedRetriever.search`)**:
   - `"गङ्गा राम अयोध्या"`, `"गीता 2/47 कर्म"` (`limit = 10`, with downloaded Gita/Mahabharata/Library packs if present).
6. **Deterministic Claim Verification (`verify_claims`)**:
   - 5 claims against 8 passages (`1,200`-char windows) with mixed Devanagari/Bengali numerals and `quote` spans.

---

## 4. Measurement Methodology

- **Cold vs. Warm**: Clear app process between cold runs (5 iterations, report median & p95); run 20 warmup + 100 timed iterations in-process for warm query & FTS5 comparisons.
- **Bridge Overhead**: Measure Rust internal `Instant::now()` vs. Kotlin wall-clock `System.nanoTime()` around `SwadhyayCore` UniFFI calls (specifically for `groundedSearchJson` and `searchScriptures`).
- **Memory**: Record `Debug.getNativeHeapAllocatedSize()` / Android Studio Memory Profiler RSS before & after opening `SwadhyayCore` + running 100 searches.
- **APK & Native `.so` Sizes**: Inspect output APKs in CI/local build using:
  - `ls -lh app/src/main/jniLibs/*/libswadhyay_core.so`
  - `unzip -l app/build/outputs/apk/prod/release/app-prod-release.apk | grep libswadhyay_core.so`

---

## 5. Results Summary

### 5.1 Query & Retrieval Latency
| Operation | Kotlin Baseline (ms) | Rust + UniFFI (ms) | Delta | Status |
|---|---:|---:|---|---|
| Cold DB Init + Verification (`DatabaseVerifier.verify`) | `NOT MEASURED` | `NOT MEASURED` | — | `BLOCKED` (requires device + SDK/NDK build) |
| Veda 50-hop `getNext` Navigation | `NOT MEASURED` | `NOT MEASURED` | — | `BLOCKED` |
| FTS5 Search (`"धर्म"`, limit 40) | `NOT MEASURED` | `NOT MEASURED` | — | `BLOCKED` |
| Escaped LIKE Fallback Search (`"अग्नि* (100%)"`) | `NOT MEASURED` | `NOT MEASURED` | — | `BLOCKED` |
| `GroundedRetriever` Multi-DB Search (JSON) | `NOT MEASURED` | `NOT MEASURED` | — | `BLOCKED` |
| Claim Verifier (`verify_claims`, 5 claims / 8 passages) | `NOT MEASURED` (JS `core.js`) | `NOT MEASURED` | — | `BLOCKED` |

### 5.2 APK Size & Per-ABI `.so` Breakdown
| Metric | Pre-Migration Baseline | Post-Migration Hybrid | Delta | Status |
|---|---:|---:|---|---|
| `app-dev-debug.apk` total size | `NOT MEASURED` | `NOT MEASURED` | — | `BLOCKED` (awaiting first CI run) |
| `app-prod-release.apk` total size | `NOT MEASURED` | `NOT MEASURED` | — | `BLOCKED` (requires release keystore + CI) |
| `arm64-v8a/libswadhyay_core.so` | N/A | `NOT MEASURED` | — | `BLOCKED` (awaiting `cargo-ndk`) |
| `armeabi-v7a/libswadhyay_core.so` | N/A | `NOT MEASURED` | — | `BLOCKED` (awaiting `cargo-ndk`) |
| `x86_64/libswadhyay_core.so` (`devDebug` only) | N/A | `NOT MEASURED` | — | `BLOCKED` (awaiting `cargo-ndk`) |
| Peak Native Heap RSS during search | `NOT MEASURED` | `NOT MEASURED` | — | `BLOCKED` (requires Android profiler) |
