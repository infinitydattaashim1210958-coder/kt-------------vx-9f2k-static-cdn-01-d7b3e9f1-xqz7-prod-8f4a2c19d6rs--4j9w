# Liquid Glass UI Kit (Jetpack Compose + AGSL + Rust UniFFI)

Standalone, modular Compose + AGSL kit saved outside `:app` so Swadhyay's current View-based Gradle/CI build stays completely unaffected.

## 1. Rust Core → 120Hz Compose + AGSL Architecture
- **Rust core (`swadhyay_core` via UniFFI):** Owns heavy I/O, SQLite/FTS5 queries, PDF indexing, and state snapshots on background worker threads (`Dispatchers.IO`). Never returns bitmaps per frame.
- **ViewModel bridge:** Maps immutable UniFFI structs into a single `StateFlow<UiState>` containing only lightweight metadata + precomputed surface luminance hints (`backdropLuma: Float`).
- **120Hz UI / RenderThread:** Compose reads `glassClarity`, `lightDir`, and `compression.fraction` **inside `drawWithContent {}` / `graphicsLayer {}`** (deferred draw-phase reads), completely bypassing Recomposition. The `.agsl` `RuntimeShader` is compiled once and executes directly on the GPU.

## 2. Files Included
- `src/main/res/raw/liquid_glass.agsl` — Real-time curved-glass edge refraction, bezel chromatic aberration, gyroscope specular rim highlights, adaptive tint overlay.
- `src/main/java/com/liquidglass/kit/LiquidGlassConfig.kt` — `LiquidGlassController` (`glassClarity: 0f..1f`), named `SpringSpec` physics (`LiquidGlassMotion`), and WCAG AA `AdaptiveLuminance` solver.
- `src/main/java/com/liquidglass/kit/GyroShimmerSensor.kt` — Lifecycle-aware, 30Hz-throttled `TYPE_ROTATION_VECTOR` light direction sensor.
- `src/main/java/com/liquidglass/kit/LiquidGlassModifier.kt` — `LiquidGlassBackdropState`, `Modifier.liquidGlassBackdrop`, and `Modifier.liquidGlass(...)` with API 33+, API 31–32, and API 24–30 fallbacks.
- `src/main/java/com/liquidglass/kit/LiquidGlassComponents.kt` — `LiquidGlassCard`, `LiquidFloatingNavBar`, `LiquidMorphButton`, `LiquidGlassSearchBar`, and `ScrollEdgeCompressionState` (`NestedScrollConnection`).

## 3. Enabling Inside a Compose Module
Requires `buildFeatures { compose = true }`, Compose UI 1.7+ (`rememberGraphicsLayer`), Material 3, and `lifecycle-runtime-compose`.
