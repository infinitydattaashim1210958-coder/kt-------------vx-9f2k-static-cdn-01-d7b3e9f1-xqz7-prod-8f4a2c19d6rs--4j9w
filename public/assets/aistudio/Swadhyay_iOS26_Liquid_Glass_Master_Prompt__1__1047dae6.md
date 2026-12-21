# MASTER ENGINEERING PROMPT
## SWADHYAY — iOS 26 Inspired Premium Liquid Glass UX
### Native Android + AGSL + RuntimeShader + GPU Backdrop Refraction

**ROLE**

Act as a Principal Android Graphics Engineer, Senior Kotlin Architect, GPU Shader Engineer, Android UI/UX Designer, and Performance Optimization Specialist.

You are responsible for upgrading the existing Swadhyay Android application into a premium, highly polished, iOS 26 Liquid Glass-inspired experience.

This is a real production Android application, not a UI prototype.

Your task is to inspect the complete existing GitHub repository, understand its architecture, reuse and improve its existing glass implementation, and implement a fully integrated, production-quality visual system.

---

# 1. REPOSITORY — SOURCE OF TRUTH

Repository:

https://github.com/infinitydattaashim1210958-coder/kt-------------vx-9f2k-static-cdn-01-d7b3e9f1-xqz7-prod-8f4a2c19d6rs--4j9w

Use the current `main` branch as the initial source of truth.

Do not assume the repository contains the same files or implementation as an older checkout.

Inspect the actual source before editing.

## Existing architecture

The repository currently contains:

- `app/` — Native Android Kotlin application.
- `app/src/main/java/com/kyronix/swadhyaa/` — Android application source.
- `app/src/main/java/com/kyronix/swadhyaa/ui/glass/` — Existing Liquid Glass implementation.
- `app/src/main/java/com/kyronix/swadhyaa/ui/theme/` — Theme and visual system.
- `app/src/main/java/com/kyronix/swadhyaa/presentation/` — Native Android screens.
- `liquid-glass-kit/` — Separate experimental Jetpack Compose + AGSL implementation.
- `rust/` — Rust native engine.
- `src/` — React/Vite web workspace.

Relevant existing files to inspect:

**Main Android glass implementation**
- `app/src/main/java/com/kyronix/swadhyaa/ui/glass/LiquidGlass.kt`
- `app/src/main/java/com/kyronix/swadhyaa/ui/glass/GlassAmbientBackdrop.kt`
- `app/src/main/java/com/kyronix/swadhyaa/ui/glass/ArtefactGlassSystem.kt`

**Separate AGSL implementation**
- `liquid-glass-kit/src/main/res/raw/liquid_glass.agsl`
- `liquid-glass-kit/src/main/java/com/liquidglass/kit/LiquidGlassModifier.kt`
- `liquid-glass-kit/src/main/java/com/liquidglass/kit/LiquidGlassComponents.kt`
- `liquid-glass-kit/src/main/java/com/liquidglass/kit/LiquidGlassConfig.kt`
- `liquid-glass-kit/src/main/java/com/liquidglass/kit/GyroShimmerSensor.kt`

**App integration**
- `app/src/main/java/com/kyronix/swadhyaa/presentation/shell/ShellActivity.kt`
- `app/src/main/java/com/kyronix/swadhyaa/MainActivity.kt`
- `app/src/main/java/com/kyronix/swadhyaa/SwadhyayApp.kt`
- `app/src/main/java/com/kyronix/swadhyaa/ui/components/UiComponents.kt`
- `app/src/main/java/com/kyronix/swadhyaa/ui/components/UiTokens.kt`

**Gradle**
- `settings.gradle.kts`
- `build.gradle.kts`
- `app/build.gradle.kts`

## Verified project constraints

The current Android application uses:

- `minSdk = 24`.
- `compileSdk = 34`.
- `targetSdk = 34`.
- Java 17.
- Kotlin 2.0.0.
- Android Gradle Plugin 8.5.2.

The root Gradle settings currently include `:app`, not an integrated Compose glass module.

The existing separate `liquid-glass-kit` must therefore be audited before integration.

Do not blindly assume it is already active in production.

---

# 2. PRIMARY OBJECTIVE

Implement a premium iOS 26-inspired Liquid Glass visual experience throughout the existing Android application.

Target visual qualities:

1. Real-time background refraction.
2. Curved optical glass edges.
3. Convincing transparent glass material.
4. High-quality backdrop blur.
5. Specular edge highlights.
6. Dynamic light reflections.
7. Subtle chromatic aberration.
8. Responsive glass morphing.
9. Fluid spring-based interactions.
10. Floating translucent navigation.
11. Context-aware adaptive glass.
12. Excellent light and dark mode rendering.

Do not interpret Liquid Glass as merely a translucent card with a white border.

The visual effect must demonstrate the underlying background being optically displaced through the glass surface.

Important: Android cannot reproduce Apple's private rendering implementation exactly. Produce the closest technically achievable native Android visual emulation without copying proprietary Apple code, assets, or private frameworks. Do not falsely claim pixel-identical parity.

---

# 3. PHASE ZERO — COMPLETE SOURCE AUDIT

Before modifying anything, inspect the complete existing implementation.

Determine:

- Which Activities currently use `LiquidGlass`.
- Which components use `LiquidGlass.surface()`.
- Where `GlassAmbientBackdrop` is attached.
- How `ShellActivity` constructs its background.
- How the top header and bottom navigation are rendered.
- Whether other Activities use separate root layouts.
- Whether the existing AGSL module can be reused.
- Whether the shader is compiled successfully.
- Whether the existing backdrop mechanism captures real underlying content.
- Whether the current implementation causes unnecessary GPU work.
- Whether glass preferences survive application restarts.

Pay particular attention to this distinction:

`LiquidGlass.surface()` currently creates drawable layers, gradients, and edge highlights.

`GlassAmbientBackdrop` currently draws animated ambient light.

Neither should automatically be classified as real-time optical refraction.

Likewise, `View.setRenderEffect()` on one View must not be assumed to sample an unrelated sibling View behind it.

Document exactly how the backdrop reaches the shader.

Produce a short internal implementation map, then continue with implementation. Do not stop after an audit report.

---

# 4. CORE GRAPHICS ENGINE

Create one centralized and reusable production glass rendering system.

Suggested architecture:

- `GlassRenderEngine`
- `GlassBackdropHost`
- `GlassBackdropProvider`
- `GlassSurfaceView`
- `GlassShaderManager`
- `GlassMotionController`
- `GlassMaterialConfig`
- `GlassPerformanceController`

Names can be adapted to existing project conventions.

Do not introduce unnecessary duplicate classes.

All production glass surfaces must use a coherent central configuration.

## 4.1 AGSL and RuntimeShader

Use:

- Android Graphics Shading Language.
- `android.graphics.RuntimeShader`.
- `android.graphics.RenderEffect`.
- `RenderEffect.createRuntimeShaderEffect()`.
- Hardware-accelerated Canvas/RenderNode rendering where appropriate.

The primary custom shader path must be guarded by:

`Build.VERSION.SDK_INT >= 33`

Requirements:

- Load AGSL source from Android resources.
- Compile shaders outside frequently executed drawing callbacks.
- Handle shader compilation failures gracefully.
- Initialize every declared uniform.
- Match uniform names and types exactly.
- Avoid allocating shader objects every frame.
- Cache compiled shader programs where safe.
- Avoid sharing mutable shader uniforms between independently rendered surfaces.
- Keep GPU resources lifecycle-aware.
- Fall back gracefully when hardware acceleration is unavailable.

## 4.2 Actual backdrop sampling

This is one of the most important requirements.

The glass material must sample the actual content behind its surface.

Implement a proper backdrop-source architecture.

Possible implementation mechanisms include:

- Android RenderNode-based recording.
- GPU-backed rendering layers.
- Dedicated backdrop-host rendering.
- An isolated Compose GraphicsLayer, only if it can be integrated cleanly.
- A carefully optimized cached backdrop texture as a fallback.

The architecture must satisfy all of these:

1. Backdrop content is captured independently of the glass surface.
2. The glass surface itself is excluded from the backdrop source.
3. Sampling coordinates are mapped correctly.
4. Scrolling updates the visual content underneath the glass.
5. Background changes update the effect.
6. Layout changes and window resizing are handled.
7. Multiple glass surfaces do not corrupt one another's shader uniforms.
8. No infinite capture/render loop occurs.
9. Sampling does not expose pixels outside the valid backdrop region.
10. Glass remains visually stable during scrolling.

Never apply a shader to a transparent button and claim that its own contents are the background.

Never substitute a static wallpaper or arbitrary gradient for actual backdrop sampling.

If a bitmap-based fallback is necessary:

- Cache the bitmap.
- Avoid full-resolution full-screen capture every frame.
- Capture only the required sampling region.
- Downsample when visually acceptable.
- Reuse bitmap allocations.
- Update on meaningful invalidations.
- Profile CPU and GPU costs.
- Do not use synchronous screen readback in the animation loop.

Prefer a proper hardware-backed rendering path.

## 4.3 Backdrop sampling margins

The shader must have sufficient sampling margins around the glass surface.

Account for:

- Refraction displacement.
- Gaussian blur radius.
- Rounded-corner geometry.
- Chromatic displacement.

Without padding, edge sampling can produce stretched border pixels.

Use safe coordinate clamping and anti-aliased clipping.

---

# 5. AGSL SHADER REQUIREMENTS

Create or upgrade the production shader:

`liquid_glass.agsl`

Use the existing shader as a starting point rather than discarding it without investigation.

Implement these optical properties.

## 5.1 Curved edge refraction

The center of the material should remain relatively stable.

The curved perimeter should bend the underlying image.

Use:

- Signed distance functions.
- Rounded rectangle geometry.
- Surface normals.
- Bezel/meniscus profiles.
- Smooth displacement falloff.
- Adjustable refraction strength.

The displacement must be visible against high-contrast content.

Refraction must follow the actual backdrop, not a simulated decorative texture.

## 5.2 Chromatic aberration

Implement subtle edge-only RGB displacement.

Requirements:

- Red, green, and blue sampling should be independently controlled.
- Keep the effect localized near the curved perimeter.
- Do not create exaggerated rainbow borders.
- Make intensity adjustable.
- Disable or reduce the effect in Lite mode.

## 5.3 Specular highlights

Create realistic glass reflections:

- Thin upper-edge highlight.
- Bright directional rim.
- Subtle lower opposing reflection.
- Broad face sheen.
- Smooth highlight falloff.
- Dynamic light-direction response.

The surface must look like a transparent optical material, not a metallic button.

## 5.4 Shader mathematics

Audit all existing equations.

In particular:

- Never use invalid or undefined `smoothstep` edge ordering.
- Replace reversed-edge operations with mathematically valid expressions.
- Prevent division by zero.
- Clamp coordinates safely.
- Handle degenerate corner radii.
- Maintain premultiplied-alpha correctness.
- Avoid undefined uniform values.
- Prevent color overflow and clipping artifacts.

Test all shader calculations on real API 33+ devices.

---

# 6. GLASS MATERIAL SYSTEM

Implement multiple reusable material presets.

### A. Standard Liquid Glass

- Medium transparency.
- Moderate backdrop blur.
- Visible curved edge.
- Balanced reflections.
- Comfortable text contrast.

### B. Crystal Glass

- Higher clarity.
- Stronger edge refraction.
- Minimal blur.
- Sharper specular highlight.
- Very subtle chromatic aberration.

### C. Frosted Glass

- Stronger blur.
- Softer transparency.
- Reduced optical distortion.
- Excellent readability.

### D. Ultra Lite

- No expensive shader effects.
- Lightweight translucent material.
- Static edge sheen.
- Reduced GPU and CPU usage.

Each preset must change actual rendering parameters, not merely the surface color.

Use a centralized configuration object with independently tunable properties:

- `clarity`
- `blurRadius`
- `tintAlpha`
- `refractionStrength`
- `bezelWidth`
- `chromaticAberration`
- `rimWidth`
- `rimIntensity`
- `specularIntensity`
- `lightDirection`
- `cornerRadius`
- `reducedEffects`

Keep light and dark themes adaptive.

---

# 7. PREMIUM iOS 26-INSPIRED COMPONENTS

Build the visual system as reusable components.

## 7.1 Floating navigation bar

Upgrade the current bottom navigation.

Requirements:

- Floating capsule geometry.
- Real transparent backdrop.
- Live background refraction.
- Thin luminous outline.
- Soft shadow separation.
- Selected-item glass treatment.
- Elegant active-state transition.
- Subtle spring interaction.
- Smooth icon and label transitions.
- Safe bottom navigation insets.

Scrolling should optionally compress the navigation bar.

When scrolling down:

- Gradually reduce its height.
- Reduce horizontal padding.
- Hide labels smoothly.
- Preserve icon visibility and touch targets.

When scrolling up:

- Expand into the full navigation capsule.
- Restore labels with smooth transitions.

Do not allow controls to become too small to operate.

## 7.2 Top navigation

Upgrade:

- App header.
- Hamburger/menu button.
- Dockyard shortcut.
- Screen-level toolbars.
- Search controls.

Use a translucent floating or softly elevated glass treatment.

Keep icons and typography sharp.

## 7.3 Glass cards

Create reusable glass cards for appropriate interface sections.

Differentiate between:

- Primary interactive cards.
- Secondary information cards.
- Floating overlay panels.
- Contextual selection panels.

Do not put every content card inside heavy glass.

Avoid unnecessary nested borders.

Scripture text and lengthy reading content should prioritize legibility over decorative blur.

## 7.4 Glass buttons

Implement:

- Rounded glass buttons.
- Icon-only glass controls.
- Active/selected states.
- Pressed-state optical response.
- Disabled states.
- Focus indicators.
- Subtle spring release.

Buttons must maintain their original click behavior.

## 7.5 Glass search bar

Implement:

- Floating translucent capsule.
- Actual backdrop sampling.
- Smooth focus transition.
- Clear-button animation.
- Keyboard-aware positioning.
- Text contrast.
- Correct Bengali and English input rendering.

Do not sacrifice typing functionality.

## 7.6 Dialogs and sheets

Improve:

- Settings dialogs.
- Selection dialogs.
- Contextual action sheets.
- Bottom sheets.
- Floating action panels.
- Drawer surfaces.

Use translucent surfaces, subtle dimming, rounded geometry, and fluid transitions.

Do not introduce broken custom navigation or replace working Android dialogs without reason.

---

# 8. GLOBAL APP INTEGRATION

Integrate the engine into the existing application, not just one demonstration screen.

Audit and appropriately upgrade:

- `ShellActivity`
- Home
- Digital Library
- Bookmarks
- Search
- Settings
- Navigation drawer
- Veda reader
- Ramayana reader
- Mahabharata reader
- Bhagavad Gita reader
- Shastric assistant
- Dockyard
- PDF Tools
- PDF Reader
- Study Desk
- Audio listening interface

Use glass where it improves the actual experience.

Priority order:

1. Main app header.
2. Bottom navigation.
3. Drawer.
4. Floating controls.
5. Search.
6. Dialogs and sheets.
7. Reader toolbars.
8. Audio controls.
9. PDF toolbars.
10. Other appropriate interface surfaces.

Important:

- Do not blur actual PDF page content.
- Do not distort scripture typography.
- Do not reduce document readability.
- Do not put heavy glass overlays on OCR or annotation canvases.
- Do not interfere with text selection, scrolling, zooming, or gestures.

Preserve each Activity's navigation, state, and existing business logic.

---

# 9. MOTION AND INTERACTION ENGINE

Implement coherent spring-based motion.

Required interactions:

### Press

- Subtle surface compression.
- Slight scale reduction.
- Dynamic highlight movement.
- Spring-based release.

### Selection

- Smooth active indicator movement.
- Restrained scale response.
- Soft color transition.

### Morphing

- Smooth capsule expansion.
- Contextual panel opening.
- Natural rounded-corner interpolation.
- No abrupt width changes.

### Scrolling

- Navigation compression.
- Toolbar adaptation.
- Smooth expansion on reverse scrolling.

### Drawer

- Smooth translation.
- Controlled dimming.
- Proper touch interception.
- Correct back-button handling.

Motion must feel premium and controlled.

Avoid exaggerated jelly movement or excessive bouncing.

Centralize animation specifications.

Use reduced-motion preferences and avoid animations that compete with reading.

---

# 10. GYROSCOPE-DRIVEN LIGHTING

Audit and reuse:

`GyroShimmerSensor.kt`

Implement optional device-orientation-aware reflections.

Requirements:

- Prefer the rotation-vector sensor.
- Provide a safe fallback when unavailable.
- Normalize the direction vector.
- Apply low-pass smoothing.
- Update at a controlled frequency.
- Avoid excessive sensor callbacks.
- Pause when the application is not active.
- Respect battery saver mode.
- Respect reduced-motion preferences.
- Handle screen orientation changes.

The glass highlight should shift subtly as the physical device tilts.

Do not make the entire background move uncontrollably.

Do not register unnecessary duplicate sensors for multiple screens.

---

# 11. LIGHT MODE AND DARK MODE

Preserve the established Swadhyay design identity.

### Light mode

Use the existing warm editorial palette:

- Warm ivory canvas.
- Soft white translucent glass.
- Neutral hairline borders.
- Restrained terracotta/saffron accents.
- Natural soft reflections.

### Dark mode

Use the existing dark visual identity:

- Deep charcoal and black background.
- Subtle transparent glass.
- Soft luminous edges.
- Controlled specular reflection.
- Proper foreground contrast.

Glass must adapt to the actual background luminance.

Do not use one fixed white overlay for every background.

Do not introduce arbitrary purple, blue, or neon gradients.

Maintain contrast for Bengali text, Sanskrit text, icons, and accessibility labels.

---

# 12. ANDROID COMPATIBILITY

This application supports Android API 24 and above.

Implement explicit version-dependent rendering.

### API 33 and above

Primary rendering path:

- RuntimeShader.
- AGSL.
- GPU-backed backdrop sampling.
- Curved edge refraction.
- Chromatic aberration.
- Specular reflection.

### API 31–32

Use:

- Hardware RenderEffect blur.
- Rounded clipping.
- Dynamic edge highlight.
- Adaptive translucent tint.

Do not claim that the complete AGSL refraction pipeline works here.

### API 24–30

Use:

- Efficient translucent fill.
- Lightweight layered highlights.
- Rounded edge treatment.
- Static or inexpensive directional sheen.

No calls to unsupported APIs without SDK guards.

### Power saver / reduced effects

Provide an automatic reduced-cost mode.

Never crash because RuntimeShader, RenderEffect, or a particular sensor is unavailable.

Do not blindly increase `minSdk`, `targetSdk`, or `compileSdk`.

Preserve the existing application compatibility unless a verified requirement demands a change.

---

# 13. ACCESSIBILITY AND READABILITY

Maintain:

- At least 48dp recommended interactive touch targets.
- Appropriate accessibility descriptions.
- Readable foreground text.
- Strong active-state contrast.
- Clear keyboard focus.
- Reduced-motion support.
- High-contrast behavior.
- Correct system font scaling.
- Bengali matra rendering.
- Sanskrit Devanagari rendering.

Glass effects must never reduce the usability of the reading experience.

Keep foreground text and icons rendered sharply above the glass material.

---

# 14. PERFORMANCE ENGINEERING

Performance is a core requirement.

Target a smooth experience on modern 60Hz, 90Hz, and 120Hz displays where supported.

Do not promise a fixed refresh rate.

Optimize:

- Shader compilation.
- GPU texture sampling.
- Blur radius.
- RenderNode recording.
- Bitmap allocations.
- Sensor updates.
- Animation invalidations.
- View hierarchy depth.
- Surface overdraw.

Mandatory rules:

1. Never compile shaders inside `onDraw()`.
2. Never allocate full-screen bitmaps continuously.
3. Never create RuntimeShader instances every animation frame.
4. Avoid unnecessary repeated `setRenderEffect()` calls.
5. Avoid continuous invalidation when nothing changes.
6. Pause ambient animation when not visible.
7. Reuse shader and rendering resources safely.
8. Avoid blocking the main thread.
9. Avoid creating duplicate rendering engines.
10. Preserve smooth scrolling during glass rendering.

Use profiling rather than assuming a shader is automatically fast.

---

# 15. DEVICE TESTING

Primary real-device validation target:

Redmi Note 14 4G running HyperOS 3.

Validate:

- Normal scrolling.
- Fast scrolling.
- Navigation transitions.
- Drawer open/close.
- Search keyboard appearance.
- Theme changes.
- Rapid tab switching.
- Device rotation.
- Background changes.
- Multiple overlapping glass surfaces.
- Long reading sessions.
- Power saver mode.
- App backgrounding and resuming.

Also validate the compatibility paths on:

- API 24–30.
- API 31–32.
- API 33–34.
- Newer Android API levels.

Use emulators or CI for older API coverage where physical devices are unavailable.

---

# 16. VISUAL ACCEPTANCE TESTS

These tests are mandatory.

### Test A — Real refraction

Place a glass surface over a background containing high-contrast text and colorful shapes.

Scroll the background underneath.

PASS only when the content visibly bends through the glass surface and the distortion follows the underlying content.

A translucent rectangle alone is FAIL.

### Test B — Curved perimeter

Inspect the corners and outer bezel.

PASS when the glass shows a smooth curved optical transition, rather than a simple white stroke.

### Test C — Specular edge

Move or tilt the device.

PASS when the edge reflection responds naturally without flicker.

### Test D — Chromatic effect

Inspect the perimeter over contrasting colors.

PASS when subtle RGB displacement exists only near the curved edges.

### Test E — Blur

Place the material over detailed text and graphics.

PASS when adjustable blur is visible behind the material while foreground text remains sharp.

### Test F — Floating navigation

Scroll the home screen.

PASS when the bottom bar transitions smoothly between expanded and compact states.

### Test G — Dark and light themes

PASS only when both themes have carefully tuned glass opacity, rim brightness, and foreground contrast.

### Test H — Performance

PASS only when there are no persistent frame drops, shader compilation stalls, excessive memory allocations, or lifecycle leaks attributable to glass rendering.

### Test I — Compatibility

PASS only when older API devices fall back gracefully without runtime crashes.

---

# 17. REGRESSION PROTECTION

This is a major existing application.

Preserve all existing functionality.

Do not modify or break:

- Core database assets.
- Ramayana database assets.
- Room schema and migrations.
- Rust native engine.
- UniFFI bridge.
- PDF processing engines.
- OCR engines.
- Search and retrieval logic.
- Google authentication.
- Backup functionality.
- Audio playback.
- Offline reading.
- Existing navigation and deep links.

Never overwrite:

`app/src/main/assets/databases/`

Never delete existing working screens merely to simplify the UI.

Do not rewrite the application in Compose.

Do not introduce a second competing Liquid Glass implementation.

Reuse and consolidate the existing implementations into one production system.

If Compose integration is genuinely necessary, integrate only the required component layer and retain the existing Native View architecture and functionality.

Avoid unnecessary dependency upgrades.

---

# 18. IMPLEMENTATION WORKFLOW

Execute in controlled stages.

### Stage 1 — Audit

Inspect existing source code and identify integration points.

### Stage 2 — Architecture

Choose and document the technically valid backdrop-capture strategy.

Prove that it samples real content behind a glass surface.

### Stage 3 — Core rendering

Implement the centralized rendering engine, AGSL shader, fallback renderer, and material configuration.

### Stage 4 — Component integration

Upgrade the shared navigation, header, drawer, buttons, cards, dialogs, and search components.

### Stage 5 — Screen integration

Apply the new design to all appropriate existing screens.

### Stage 6 — Accessibility and performance

Validate readability, reduced motion, hardware compatibility, memory use, and GPU performance.

### Stage 7 — Regression testing

Build and test all available application variants.

Do not report success based only on code generation.

### Stage 8 — Final verification

Inspect the final diff, run tests, and verify the implementation against every acceptance test.

Work incrementally and preserve a recoverable state.

If you have GitHub write access, use a dedicated feature branch:

`feature/native-liquid-glass-ios26-style`

Do not push unverified changes directly to `main`.

---

# 19. REQUIRED FINAL DELIVERABLES

After completing implementation, provide:

**A. Implementation report**

- Original implementation findings.
- Final rendering architecture.
- Backdrop capture method.
- AGSL shader behavior.
- API compatibility strategy.

**B. Changed file inventory**

For every changed or added file, specify:

- Exact path.
- Purpose.
- Important changes.

**C. Feature verification matrix**

| Feature | Implemented | Tested | Evidence |
|---|---|---|---|
| Real backdrop refraction | | | |
| Gaussian blur | | | |
| Curved bezel | | | |
| Specular reflection | | | |
| Chromatic aberration | | | |
| Gyroscope lighting | | | |
| Floating navigation | | | |
| Spring interactions | | | |
| Light mode | | | |
| Dark mode | | | |
| API 33+ AGSL | | | |
| API 31–32 fallback | | | |
| API 24–30 fallback | | | |
| Reduced effects | | | |

**D. Build and test results**

Report actual:

- Gradle build results.
- Unit test results.
- Available instrumented test results.
- API compatibility results.
- Device testing results.
- Any blocked tests.

Never mark an untested feature as verified.

**E. Performance report**

Provide measured or honestly unmeasured:

- Rendering frame performance.
- Memory overhead.
- Shader compilation behavior.
- CPU/GPU impact.
- Sensor update overhead.

**F. Remaining limitations**

List anything that could not be implemented or verified, with technical reasons.

---

# 20. FINAL QUALITY STANDARD

The final application should feel like a premium, carefully engineered modern mobile operating system interface.

The glass should feel:

- Transparent rather than opaque.
- Optical rather than decorative.
- Fluid rather than bouncy.
- Refined rather than flashy.
- Integrated rather than pasted on.
- Responsive rather than static.
- Readable rather than visually distracting.

Prioritize real optical behavior, accurate rendering, consistency, and interaction quality over the number of decorative effects.

**The most important acceptance criterion is this: the user must be able to see the actual content behind a glass surface bend, refract, and softly distort through its curved perimeter while the underlying screen moves.**

A normal blur, translucent gradient, static shine, or white border does not satisfy this requirement.

Build the complete feature in the existing Swadhyay application, verify it, and provide the exact changed-file and test report.

Do not stop at a design proposal. Implement the best technically valid production solution supported by this repository.
