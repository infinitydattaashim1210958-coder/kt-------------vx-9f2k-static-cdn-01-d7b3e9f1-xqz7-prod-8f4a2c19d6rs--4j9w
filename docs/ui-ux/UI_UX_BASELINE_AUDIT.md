# Swadhyay UI/UX Baseline Audit

## Summary
- **Web (`src/`)**: React 19 + Vite 8 + Tailwind CSS 4 + TypeScript 7 SPA with 16 sections (`home`, `dockyard`, `religious`, `reader`, `pdf-tools`, `document`, `spreadsheet`, `presentation`, `scanner`, `image-tools`, `archive-tools`, `workflows`, `notes`, `files`, `reports`, `settings`).
- **Native Android (`app/`)**: Programmatic Android Views (`minSdk = 24`, `compileSdk = 34`, `targetSdk = 34`, Kotlin 2.0.0, AGP 8.5.2) — no Compose migration performed.

## Visual & Technical Findings Before Upgrade
1. **Fragmented glass tokens**: Web CSS (`src/index.css`) only adjusted `--glass-blur` while native Android (`GlassMaterialConfig.kt` + `UiTokens.kt`) lacked shared token JSON parity and a `CLEAR_MEDIA` role for PDF controls.
2. **Android AGSL optics**: Existing `liquid_glass.agsl` used a cubic smoothstep meniscus curve without `circleMap` compression, lacked Rec.709 color controls/vibrancy inside the lens shader, and lacked superellipse corner blending.
3. **Android PDF Reader chrome**: `ArtefactPdfReaderActivity.kt` still stacked `topBar` and `bottomScroll` inside a vertical `LinearLayout` rather than floating `CLEAR_MEDIA` optical capsules above crisp PDF pages when opt-in Liquid Glass is enabled.
4. **Web GPU optics**: Web used CSS `backdrop-filter` only, without a reusable WebGL2/WebGPU optical glass core, floating mobile navigation island, or opt-in GPU toggle in Settings.
5. **Preserved invariants**: Room databases, schemas, Rust/UniFFI bridge, PDF/OCR processing engines, IndexedDB persistence, and the opt-in default (`false`) for heavy Liquid Glass rendering were intentionally preserved untouched.
