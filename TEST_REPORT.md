# Swadhyay (স্বাধ্যায়) — Test & Verification Report

> **Truthfulness Notice**: Only checks actually executed in this sandbox are marked `PASS`. Android Gradle, Rust Cargo, and emulator instrumented suites remain `NOT RUN (BLOCKED)` because JDK, Android SDK/NDK, and Rust toolchains are absent here.

## 1. Automated Verification Commands (Web Runtime)

| Check | Command | Expected Scope | Status |
|---|---|---|---|
| TypeScript strict check | `npm run lint` (`tsc --noEmit`) | All `src/**/*.ts(x)` files (excludes Node test file `src/tests`) | `PASS` (exit 0, 0 errors) |
| Production bundle | `npm run build` (`vite build`) | Bundles `pdfjs-dist` worker, `pdf-lib`, `jszip`, `mammoth`, `tesseract.js` | `PASS` (compiled cleanly) |
| Engine unit tests | `node --test src/tests/engines.test.ts` (Node v22.24.0) | 7 suites: ZIP-Slip/path guards, magic bytes & HTML sanitizer, `createZip`/`inspectZip`/`extractSafeZipEntry` round-trip, `pdf-lib` merge/split/rotate/watermark/metadata update & strip, spreadsheet formula engine (`SUM`, `AVERAGE`, `IF`, `SUMIF`, `COUNTIF`, `VLOOKUP`, `ROUND`, `ABS`, `#DIV/0!`, `#CYCLE!`), RFC-4180 CSV round-trip, `scriptureVerifier` (`core.js` port) | `PASS` (`7/7 pass`, `0 fail`, `752ms`) |

## 2. Unexecuted Native Android & Rust Suites (`BLOCKED` in Sandbox)

| Suite | Command to Run Locally / in CI | Status |
|---|---|---|
| Rust format | `cargo fmt --manifest-path rust/Cargo.toml --all --check` | `NOT RUN (BLOCKED)` — automated in `.github/workflows/android.yml` |
| Rust clippy | `cargo clippy --manifest-path rust/Cargo.toml --all-targets -- -D warnings` | `NOT RUN (BLOCKED)` — automated in CI |
| Rust unit/DB tests | `cargo test --manifest-path rust/Cargo.toml --all-targets` | `NOT RUN (BLOCKED)` — automated in CI after Release `v1` DB fetch |
| Android unit tests | `./gradlew :app:testDevDebugUnitTest --stacktrace` | `NOT RUN (BLOCKED)` — automated in CI |
| Android Debug APK | `./gradlew :app:assembleDevDebug` | `NOT RUN (BLOCKED)` — automated in CI |
| Android Release APK | `./gradlew :app:assembleProdRelease` | `NOT RUN (BLOCKED)` — manual workflow `release.yml` |
| Android DB Gate | `DatabaseVerificationTest.kt` (`vedas=4`, `mantras=20380`, `kandas=6`, `shlokas=17802`) | Previously verified via Python `sqlite3` on Release `v1` (`DATABASE_AUDIT.md`) |
