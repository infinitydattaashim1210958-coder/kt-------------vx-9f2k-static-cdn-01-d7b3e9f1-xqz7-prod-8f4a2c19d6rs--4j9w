# Glass Engine Architecture (Native Android & Web)

## Native Android (`app/src/main/java/com/kyronix/swadhyaa/ui/glass/` + `res/raw/liquid_glass.agsl`)
- **Opt-in gating**: `ArtefactGlassSettings.liquidGlassEnabled` defaults to **`false`** so low-end devices run zero-overhead classic drawables unless the user explicitly enables Liquid Glass in Settings.
- **Tiers (`GlassPerformanceController.kt`)**:
  - `OFF_CLASSIC` — plain `FrameLayout` + cached `LiquidGlass` drawables.
  - `API_33_AGSL` — per-surface `RenderNode` drawing padded backdrop slice through chained `RenderEffect.createBlurEffect` + `liquid_glass.agsl` `RuntimeShader`.
  - `API_31_BLUR` — hardware `RenderEffect.createBlurEffect` + adaptive tint + specular rim.
  - `API_24_LAYERED` / `ULTRA_LITE` — lightweight translucent layered drawables (triggered automatically on Power Saver or reduced motion).
- **AGSL v2 Shader Upgrades**:
  - `circleMap(x) = 1 - sqrt(1 - x^2)` curved-edge lens refraction compression.
  - Continuous superellipse SDF corner blending (`superellipseExponent`).
  - Combined Rec.709 color controls (`saturation`, `contrast`, `vibrancy`) inside the refraction pass (eliminates a separate full-screen `ColorFilter` pass).
  - Edge-only RGB chromatic dispersion keeping center content sharp.
  - `GlassLuminanceHelper` (Rec.709 luminance ink helper equivalent to Compose `rememberGlassInk`).
  - `GlassRole.CLEAR_MEDIA` tuned for PDF reader floating bars.

## Web (`src/engines/glass/` + `src/components/glass/`)
- **Single-context shared overlay**: `GlassCanvasLayer.tsx` mounts **one** non-blocking (`pointer-events: none`) `<canvas>` across the viewport when `glassOptIn && glassPreset !== "lite"`.
- **Dual GPU backend**:
  - **WebGL2 (GLSL ES 3.00)**: Primary active shader backend supporting up to 6 live `[data-lg-surface="true"]` glass chrome rects, superellipse SDF, `circleMap` lensing, edge-only chromatic dispersion, Rec.709 vibrancy, Fresnel rims, and pointer-driven specular glare.
  - **WebGPU (WGSL)**: Detected via `navigator.gpu.requestAdapter()`; automatic WGSL ambient light pipeline fallback when WebGL2 is unavailable.
  - **CSS Backdrop Fallback**: Automatic graceful fallback using unified CSS tokens (`backdrop-filter: blur(...) saturate(...) contrast(...)`).
- **Browser Security Constraint**: Browsers prohibit direct synchronous pixel readback of arbitrary DOM content into WebGL/WebGPU textures without expensive `html2canvas` passes. Swadhyay intentionally pairs CSS `backdrop-filter` (for real live DOM blur underneath) with the lightweight GPU optical ambient/refraction/Fresnel overlay so scrolling and PDF rendering remain smooth at high frame rates.
