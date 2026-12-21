# Swadhyay — Complete Liquid Glass Optical Quality Refinement Report (v3)

## 1. Executive Summary & Root Cause Analysis

Visual inspection of earlier builds and device feedback identified why Liquid Glass felt **invisible in Light Mode** and **like a flat frosted grey panel in Dark Mode**:

| # | Root Cause | Impact Observed | v3 Correction |
|---|---|---|---|
| 1 | **White-on-white Light Mode tint** | Pure `#FFFDF8` wash at `0.52–0.74` alpha + additive white rim over `#FAF8F3` / `#FFFFFF` paper dissolved the glass contour completely. | Lowered Light Mode tint to `0.15–0.24` (mineral-ivory `[246, 246, 244]`), added **mineral-slate outer hairline** (`rgba(42, 48, 60, 0.24)`), inner white top specular lip, and inner bottom bevel depth. |
| 2 | **Opaque grey Dark Mode slab** | Charcoal `[28, 28, 33]` at `0.54–0.68` alpha + heavy `16–24dp` blur smeared backdrop pixels into flat grey rectangles. | Dropped Dark Mode tint to `0.14–0.22` (cool obsidian `[22, 25, 32]`) with `3.5–8.5dp` blur, cool-silver Fresnel grazing rim, and internal shadow thickness. |
| 3 | **Blur-before-refraction smearing** | Android `RenderEffect.createChainEffect(shaderEffect, blurEffect)` ran heavy blur (`14–24dp`) *before* `circleMap` lensing, erasing high-frequency edges before refraction could bend them. | Cut Standard/Crystal blur drastically (`3.0–8.5dp`) and raised meniscus refraction (`14.5–20.0dp`), adding subtle interior `centerMagnify` lens curvature. |
| 4 | **Opaque Android drawer header** | `ShellActivity.kt` painted `AppColors.sunkenSurface` solidly across the top of the optical drawer panel, killing the rounded translucent `OVERLAY_SHEET` corner. | Skipped opaque fill when `opticalMode == true`, replacing it with a subtle translucent mineral band so the glass sheet transmits live backdrop content edge-to-edge. |
| 5 | **Web opaque sidebar/drawer & hidden WebGL2 layer** | `App.tsx` sidebar & mobile drawer used solid `bg-[var(--bg-surface-solid)]`; `GlassCanvasLayer` sat behind opaque surfaces with no live DOM refraction. | Upgraded sidebar/drawer to translucent `.lg-menu-sheet`, added `.lg-ambient-field` behind chrome when opt-in is active, built `GlassLensFilterDefs.tsx` for real Chromium `<feDisplacementMap>` meniscus refraction, and added pointer-tracking specular glare. |
| 6 | **Missing rounded elevation outline on Android & weak ambient light** | `GlassSurfaceLayout` lacked a rounded `ViewOutlineProvider` (rectangular hardware shadows) and Light Mode `GlassAmbientBackdrop` orb alpha (`18–28/255`) gave glass almost nothing tonal to refract. | Added rounded `ViewOutlineProvider`, passive touch-following light bias (`touchLightBiasX`/`Y`), `isDark` inside `computeSignature()` (prevents stale shader cache on theme switch), and enriched Light/Dark ambient orbs. |

> **Symbol mapping note:** References from earlier Compose design notes map to the actual View-based Android classes in this repository as follows:
> - `android/backdrop/` → `app/src/main/java/com/kyronix/swadhyaa/ui/glass/GlassBackdropHost.kt`
> - `GlassStyle` → `GlassMaterialConfig.kt` / `GlassMaterialSpec` / `GlassRole`
> - `GlassSettings` → `ArtefactGlassSettings` (`ui/glass/ArtefactGlassSystem.kt`)
> - `rememberGlassInk()` / `LocalGlassInk` → `GlassSurfaceLayout.GlassLuminanceHelper` (`relativeLuminance`, `recommendedInkColor`)

---

## 2. Component-by-Component Audit Table

| Component | Platform | Current Implementation | Actual Optical Capabilities | Visual Deficiencies (Pre-v3) | v3 Correction Applied |
|---|---|---|---|---|---|
| Navigation Drawer | Android | `ShellActivity.kt` (`GlassRole.OVERLAY_SHEET`) | AGSL `liquid_glass.agsl` v3 + `GlassBackdropHost` | Drawer header had opaque `AppColors.sunkenSurface` fill | Transparent/translucent header band when `opticalMode == true`; rounded `ViewOutlineProvider` |
| Floating Navigation Island | Android | `ShellActivity.kt` (`GlassRole.CHROME_BAR`) | AGSL v3, scroll-linked compact morph | Square hardware shadow; over-blurred tint slab | Rounded `ViewOutlineProvider`, low-alpha tint, high-contrast Light/Dark rims, touch-following glare |
| Main Header & Capsules | Android | `ShellActivity.kt` (`GlassRole.CHROME_BAR` / `CONTROL`) | AGSL v3 + spring press scale | Nearly invisible in Light Mode | Mineral-slate outer hairline + inner white lip + `edgeContrast` TIR |
| Library Cards & Dockyard | Android | `GlassRole.PRIMARY_CARD` / `SOFT_GLASS` | Distinct role parameters (lower refraction, soft depth) | Indistinguishable from ordinary opaque cards | Differentiated `PRIMARY_CARD` & new `SOFT_GLASS` role + fallback styling |
| PDF Reader Toolbars | Android | `ArtefactPdfReaderActivity.kt` (`GlassRole.CLEAR_MEDIA`) | Live unblurred PDF viewport inside `GlassBackdropHost` | Static backdrop after scroll; missing capsule elevation | Added `vScroll` scroll listener calling `host.markBackdropDirty()` and rounded elevation on `topGlass`/`bottomGlass` |
| Scripture Reader Controls | Android | Crisp unblurred reader body; glass reserved for chrome | Zero blur on Devanagari/Bengali glyphs | N/A (protected by policy) | Preserved 100% crisp text surface; only floating chrome uses optics |
| Desktop Sidebar & Mobile Drawer | Web | `App.tsx` (`renderSidebarContent`) | `.lg-menu-sheet` + Chromium `.lg-lens-sheet` | Solid opaque `bg-[var(--bg-surface-solid)]` | Translucent optical glass sheet when `glassOptIn && preset !== "lite"`; classic solid when OFF |
| Sticky Header & Mobile Island | Web | `App.tsx` & `LiquidGlassTabBar` | `.lg-surface`/`.lg-floating-island` + `.lg-lens-chrome` + pointer glare | Flat white wash in Light; opaque grey in Dark | v3 dual-mode tokens + `.lg-specular-layer` + `.lg-prism-ring` + live SVG meniscus lens in Chromium |
| PDF Reader Toolbars | Web | `PdfReaderView.tsx` | `.lg-clear-media` + `.lg-lens-clear` | Blur-only translucent bar, zero lensing | Added `.lg-lens-clear` meniscus filter (PDF canvas stays 100% unblurred) |
| Settings & Verification Lab | Web | `WorkspaceExtraViews.tsx` + `GlassLabView.tsx` | Scoped Classic vs Light Glass vs Dark Glass matrix | No side-by-side optical testbed | Added interactive **10-scenario Optical Glass Verification Lab** launched from Settings |
| Web Optical Fallback | Web | `GlassLensFilterDefs.tsx` + `src/index.css` | UA-guarded Chromium `<feDisplacementMap>` | Risk of non-Chromium dropping `backdrop-filter` if `url(#...)` applied unconditionally | Gated strictly via `data-lg-svg-lens="on"`; Safari/Firefox retain full `blur() saturate() contrast() brightness()` + optical rims |

---

## 3. Exact Files Modified / Added

### Native Android
- `app/src/main/res/raw/liquid_glass.agsl` (v3 shader, 23 non-shader uniforms)
- `app/src/main/java/com/kyronix/swadhyaa/ui/glass/GlassMaterialConfig.kt` (6 distinct roles, independent Light/Dark calibration)
- `app/src/main/java/com/kyronix/swadhyaa/ui/glass/GlassShaderManager.kt` (23/23 uniform binding + `isDark`)
- `app/src/main/java/com/kyronix/swadhyaa/ui/glass/GlassSurfaceLayout.kt` (rounded `ViewOutlineProvider`, touch-following light bias, `SOFT_GLASS`, dual-mode fallback rims, `isDark` cache signature)
- `app/src/main/java/com/kyronix/swadhyaa/ui/glass/GlassAmbientBackdrop.kt` (enriched Light/Dark ambient orb contrast)
- `app/src/main/java/com/kyronix/swadhyaa/presentation/shell/ShellActivity.kt` (translucent optical drawer header)
- `app/src/main/java/com/kyronix/swadhyaa/presentation/artefact/ArtefactPdfReaderActivity.kt` (live scroll backdrop invalidation + rounded elevation)

### Web & Shared Design Tokens
- `docs/ui-ux/swadhyay-design-tokens.json` (bumped to `3.0.0`, 6 roles, Light/Dark independent calibration)
- `src/styles/design-tokens.css` (v3 dual-mode optical tokens)
- `src/index.css` (`.lg-menu-sheet`, `.lg-soft-glass`, `.lg-specular-layer`, `.lg-prism-ring`, `.lg-ambient-field`, Chromium-gated `.lg-lens-*`)
- `src/engines/glass/GlassMaterial.ts` (v3 6-role TypeScript model matching Android 1:1)
- `src/components/glass/GlassLensFilterDefs.tsx` (**NEW**: procedural SDF `circleMap` displacement map generator + Chromium SVG filters)
- `src/components/glass/LiquidGlass.tsx` (6 variants, pointer-following glare CSS vars with zero React re-renders, prism ring)
- `src/components/glass/GlassLabView.tsx` (**NEW**: 10-scenario side-by-side Classic / Light Glass / Dark Glass verification matrix)
- `src/App.tsx` (mounts `GlassLensFilterDefs` + `.lg-ambient-field`, translucent optical sidebar/drawer, header lens class)
- `src/components/PdfReaderView.tsx` (added `.lg-lens-clear` to floating toolbars)
- `src/components/WorkspaceExtraViews.tsx` (launched Optical Glass Verification Lab button from Settings)

---

## 4. Optical Parameters — Before vs After (Standard Preset)

| Parameter | Before (Light) | After v3 (Light) | Before (Dark) | After v3 (Dark) |
|---|---|---|---|---|
| Blur Radius | `14 dp/px` | **`7.5 dp/px`** | `16 dp/px` | **`8.5 dp/px`** |
| Tint Alpha | `0.62` | **`0.24`** | `0.54` | **`0.22`** |
| Tint RGB | `[255, 253, 248]` (pure white) | **`[246, 246, 244]` (mineral ivory)** | `[28, 28, 33]` (flat charcoal) | **`[22, 25, 32]` (cool obsidian)** |
| Meniscus Refraction | `7.5 dp/px` | **`14.5 dp/px`** | `8.5 dp/px` | **`15.5 dp/px`** |
| Chromatic Aberration (edge-only) | `0.85 dp/px` | **`1.25 dp/px`** | `1.00 dp/px` | **`1.45 dp/px`** |
| Center Lens Magnify | `0.000` | **`0.024`** | `0.000` | **`0.026`** |
| Fresnel Strength | implicit | **`0.88`** | implicit | **`0.92`** |
| Edge Contrast (TIR Hairline) | `0.00` | **`0.56`** | `0.00` | **`0.32`** |
| Inner Depth Shadow | `0.00` | **`0.78`** | `0.00` | **`0.72`** |
| Saturation Boost | `1.18` | **`1.24`** | `1.18` | **`1.26`** |

Crystal preset pushes clarity further (`3.0–3.5dp` blur, `0.14–0.15` tint, `18.5–20.0dp` refraction); Frosted preset stays soft (`15.0–16.5dp` blur, `0.38–0.42` tint); Ultra Lite stays `0dp` blur with zero GPU shader cost.

---

## 5. Compatibility, Opt-In Safety & Performance

- **Master Toggle Remains OFF by Default**: `swadhyay_glass_fx_v1` (Web) and `ArtefactGlassSettings.liquidGlassEnabled` (Android) both default to `false` so low-end / older devices keep the crisp classic UI.
- **No Reading Surface Blur**: Reading cards, PDF page canvases, and Sanskrit/Bengali/English scripture paragraphs never receive `backdrop-filter`.
- **Zero-Allocation Specular Tracking**: Web pointer glare updates `--lg-mx` / `--lg-my` inline CSS vars directly on the DOM node inside `onPointerMove` (zero React state updates). Android touch glare updates bias inside passive `dispatchTouchEvent`.
- **Browser Compatibility**: Chromium (Chrome, Edge, Android WebView) renders **true live curved-edge DOM refraction** via `<feDisplacementMap>`. Safari and Firefox receive calibrated `blur() saturate() contrast() brightness()` + prism ring + inner bevel depth without dropping blur.
- **Theme Transition Safety**: Android `computeSignature()` includes `isDark`, forcing immediate uniform/shader refresh on Light↔Dark toggles with no stale tint cache.

---

## 6. Verification Results & Honest Limitations

- **Verified inside this container**:
  - Web TypeScript compilation (`compile_applet`) and lint (`lint_applet`).
  - Static JSON validation of `docs/ui-ux/swadhyay-design-tokens.json`.
  - AGSL v3 `liquid_glass.agsl` ↔ `GlassShaderManager.kt` 23/23 uniform parity and `smoothstep` edge ordering check.
  - Kotlin-aware delimiter/brace/paren balance scan across modified `.kt` files.
- **Not executable inside this container (honest limitation)**:
  - Gradle / Android SDK (`./gradlew assembleDevDebug`, `kotlinc`) are not installed in this environment.
  - Headless Chromium / Playwright screenshot capture is not installed in this environment, so live visual screenshots of the Optical Glass Verification Lab and API 33+ hardware devices must be inspected directly in a browser and on a physical Android 13+ device.
  - For the earlier Android APK install error (`App not installed as package appears to be invalid`), the Gradle/CI signing and `jniLibs.useLegacyPackaging` fixes remain intact; trigger a fresh GitHub Actions build and uninstall any prior copy signed with a different keystore before installing.
