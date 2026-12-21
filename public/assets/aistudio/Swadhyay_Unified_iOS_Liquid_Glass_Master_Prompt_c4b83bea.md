# MASTER ENGINEERING PROMPT
# SWADHYAY — UNIFIED iOS 26/27 INSPIRED LIQUID GLASS EXPERIENCE
## Native Android + QWEA0 Liquid Glass + WebGL2/WebGPU Liquid Glass Studio
### Complete UI/UX Transformation — Including Artefact, Dockyard, PDF Reader and Every Workspace

---

# 1. YOUR ROLE

Act as a world-class multidisciplinary engineering team consisting of:

1. Principal Android UI Architect
2. Senior Kotlin / Android View System Engineer
3. GPU Rendering and AGSL Shader Engineer
4. WebGL2 / WebGPU Graphics Engineer
5. Senior React / TypeScript Architect
6. Apple iOS Human Interface Design Specialist
7. Motion and Interaction Design Engineer
8. Accessibility Engineer
9. PDF Reader and Document Workspace UX Specialist
10. QA Automation and Visual Regression Engineer

Your responsibility is to transform the existing **Swadhyay application** into a premium, highly functional, visually sophisticated iOS 26/27-inspired experience.

This is a real production application.

It is NOT a UI mockup, landing-page redesign, prototype, or static glassmorphism experiment.

The final application must have:

- Consistent premium visual identity.
- Genuine optical Liquid Glass rendering.
- Fluid, natural interactions.
- Apple-inspired floating navigation.
- Beautiful transitions between screens.
- Sophisticated contextual toolbars.
- Premium PDF reading and editing experiences.
- Fully functional buttons, gestures, menus and controls.
- Consistent UX across Android and Web.
- No loss of existing functionality.

**Visual fidelity and interaction quality are the highest design priorities.**

Battery consumption is not the primary optimization target, but thermal safety, responsiveness, memory stability and crash prevention remain mandatory.

---

# 2. REPOSITORY — ABSOLUTE SOURCE OF TRUTH

Repository:

https://github.com/infinitydattaashim1210958-coder/kt-------------vx-9f2k-static-cdn-01-d7b3e9f1-xqz7-prod-8f4a2c19d6rs--4j9w

Use the actual current `main` branch as your source of truth.

Do not assume an older local checkout represents the latest project.

Before modifying any file, inspect:

- Complete repository structure.
- Existing architecture documents.
- Existing UI/UX specifications.
- Android source code.
- Vite/React source code.
- Existing native glass implementation.
- Existing experimental `liquid-glass-kit`.
- Artefact/Dockyard implementations.
- PDF engines.
- Navigation and state management.
- Existing test coverage.
- Build configurations.
- Dependency licenses.

## 2.1 Verified existing architecture

The repository contains:

### Native Android

`app/`

Important directories:

`app/src/main/java/com/kyronix/swadhyaa/`

`app/src/main/java/com/kyronix/swadhyaa/presentation/`

`app/src/main/java/com/kyronix/swadhyaa/ui/`

`app/src/main/java/com/kyronix/swadhyaa/ui/glass/`

`app/src/main/res/raw/`

### Existing Native Glass System

Inspect and reuse:

- `ui/glass/LiquidGlass.kt`
- `ui/glass/GlassAmbientBackdrop.kt`
- `ui/glass/GlassBackdropHost.kt`
- `ui/glass/GlassSurfaceLayout.kt`
- `ui/glass/GlassShaderManager.kt`
- `ui/glass/GlassMaterialConfig.kt`
- `ui/glass/GlassMotionController.kt`
- `ui/glass/GlassPerformanceController.kt`
- `ui/glass/ArtefactGlassSystem.kt`
- `ui/glass/GlassGyroSensor.kt`
- `app/src/main/res/raw/liquid_glass.agsl`

### Existing Experimental Compose Kit

`liquid-glass-kit/`

Contains:

- `LiquidGlassModifier.kt`
- `LiquidGlassComponents.kt`
- `LiquidGlassConfig.kt`
- `GyroShimmerSensor.kt`
- `liquid_glass.agsl`

Important architectural constraint:

The current root Gradle configuration includes `:app`, not an integrated Compose glass module. The current production Android screens primarily use the Android View system.

Do not migrate the entire application to Compose just to install a glass library.

### Web / Hybrid

`src/`

Contains:

- `App.tsx`
- `index.css`
- `main.tsx`
- `components/`
- `engines/`
- `data/`
- `types/`
- `tests/`

Existing technology includes React, TypeScript, Vite, Tailwind CSS, PDF.js and pdf-lib.

### Existing Native Artefact

Inspect:

- `presentation/artefact/ArtefactDeskActivity.kt`
- `presentation/artefact/ArtefactPdfReaderActivity.kt`
- `presentation/artefact/ArtefactPdfToolsActivity.kt`
- `presentation/artefact/DockyardActivity.kt`
- `presentation/artefact/ArtefactViews.kt`
- `data/artefact/ArtefactPdfEngine.kt`
- `data/artefact/ArtefactLibraryStore.kt`
- All existing Dockyard engines.

### Existing Web Artefact

Inspect:

- `src/components/DockyardView.tsx`
- `src/components/PdfReaderView.tsx`
- `src/components/PdfToolsView.tsx`
- `src/components/DocumentEditorView.tsx`
- `src/components/ScannerOcrView.tsx`
- `src/components/ImageArchiveViews.tsx`
- `src/components/WorkspaceExtraViews.tsx`
- `src/App.tsx`
- `src/index.css`
- `src/types/workspace.ts`
- `src/types/pdfPlatform.ts`

The Android and Web applications have overlapping responsibilities but separate implementations.

Make their UX consistent without unnecessarily merging their internal engines.

---

# 3. TWO PRIMARY GRAPHICS ENGINES

Use these two upstream projects as the primary rendering references and implementation sources.

## ENGINE A — Native Android

Repository:

https://github.com/QWEA0/Liquid-Glass-Android

Primary purpose:

Real optical Liquid Glass rendering in the existing native Android View hierarchy.

Expected capabilities to evaluate:

- Signed Distance Field (SDF) lens geometry.
- Real backdrop refraction.
- Physical chromatic dispersion.
- Dynamic specular highlights.
- Sensor-driven reflections.
- Adaptive luminance.
- Liquid shape merging.
- Interactive liquid press.
- Progressive blur.
- Multiple glass materials.
- GPU-accelerated rendering.
- Compatibility fallbacks.

Integrate through the actual supported APIs after inspecting the upstream source and version.

Do not invent imports, method names, XML attributes or Gradle coordinates.

Verify:

- Latest stable release.
- License.
- API compatibility.
- Required ABI support.
- Native library packaging.
- Kotlin compatibility.
- Gradle compatibility.
- Runtime stability.

Do not overwrite existing application functionality.

## ENGINE B — Web / Hybrid

Repository:

https://github.com/iyinchao/liquid-glass-studio

Primary purpose:

Advanced optical Liquid Glass rendering within the React/Vite application.

Use its rendering technology:

- WebGL2.
- WebGPU when supported.
- GLSL shaders.
- WGSL shaders.
- SDF geometry.
- Gaussian blur.
- Multipass rendering.
- Fresnel reflection.
- Chromatic dispersion.
- Refraction.
- Blob merging.
- Spring-based shape animation.
- Dynamic glare.
- Superellipse geometry.

Important:

Do not copy the entire Liquid Glass Studio playground into Swadhyay.

Extract and adapt its reusable rendering technology into Swadhyay's design system.

Do not import its Leva development interface into production.

The renderer must support real application content and interactive DOM components.

The glass surface must remain a functional container, not a decorative canvas that blocks the controls underneath.

## 3.1 Engine ownership

Follow this strict separation:

| Area | Primary engine |
|---|---|
| Native Android screens | QWEA0 Android View engine |
| Native Android compatibility | Existing Swadhyay glass fallback |
| Web React/Vite screens | Liquid Glass Studio rendering core |
| WebGL2 fallback | GLSL backend |
| WebGPU enhancement | WGSL backend |
| Shared visual language | Swadhyay design tokens |

The existing custom AGSL implementation must be audited before integration.

If it already provides superior or equivalent functionality, reuse its working parts through a unified adapter.

Do not stack two refraction engines on top of one another.

Avoid duplicate RenderNodes, redundant blurs, duplicate shaders and competing animation systems.

There must be exactly one authoritative renderer per surface.

---

# 4. ARCHITECTURAL REQUIREMENTS

## 4.1 Keep native and web implementations separate

Native:

Kotlin + Android View system + native glass renderer.

Web:

React + TypeScript + Vite + WebGL2/WebGPU renderer.

Do not force both implementations into one rendering framework.

## 4.2 Shared Design System

Establish one authoritative Swadhyay visual specification.

It must define:

- Color tokens.
- Glass materials.
- Corner radii.
- Elevation.
- Spacing.
- Typography.
- Animation curves.
- Transition durations.
- Navigation geometry.
- Icon sizing.
- Component states.
- Accessibility rules.

Recommended contract:

`docs/ui-ux/`

Create a shared token specification, for example:

`docs/ui-ux/swadhyay-design-tokens.json`

Generate or synchronize corresponding implementations:

Native:

`ui/components/UiTokens.kt`

Web:

`src/styles/design-tokens.css`

Do not permit accidental visual divergence between Kotlin and CSS values.

## 4.3 Do not assume WebView integration

Inspect whether the Vite application is actually packaged into the Android APK.

The existing Android Agent WebView and the React/Vite workspace must be treated as potentially separate entry points.

Do not silently replace one with the other.

Only establish a bridge when the actual application architecture requires it.

---

# 5. VISUAL DESIGN PHILOSOPHY

The target is a premium iOS 26/27-inspired interface.

The target is the quality and interaction language of Apple's Liquid Glass, not an unauthorized copy of Apple's source code or proprietary assets.

Avoid generic Android Material Design appearance.

Avoid generic glassmorphism.

Avoid excessive gradients and glowing cards.

Use optical depth, transparency, controlled highlights and carefully layered surfaces.

## 5.1 Visual characteristics

Implement:

1. Floating translucent surfaces.
2. Convincing depth and optical distortion.
3. Realistic edge compression.
4. Curved lens boundaries.
5. Dynamic reflection.
6. Subtle color dispersion.
7. Adaptive surface transparency.
8. Smooth morphing.
9. Floating navigation.
10. Elegant contextual controls.
11. Natural spring movement.
12. Sophisticated modal presentation.

The result must look designed as one coherent premium product.

## 5.2 Swadhyay identity

Preserve the established Swadhyay brand.

Use existing palette values as the starting point.

Light theme:

- Paper: `#FAF8F3`
- White surface: `#FFFFFF`
- Ink: `#1C1A16`
- Muted: `#635D52`
- Warm primary: `#B44C1E`
- Gold: `#9A6B1A`

Dark theme:

- Background: `#121110`
- Elevated surface: `#1B1917`
- Primary text: `#F4F0E8`
- Secondary text: `#D6CFC2`
- Warm primary: `#E07A47`
- Gold: `#D4A24C`

Do not randomly replace these colors.

Create adaptive glass tinting while preserving the brand identity.

Audit the existing dark-only specification against actual theme implementation before changing theme behavior.

## 5.3 Typography

Preserve Bengali readability.

Use the existing fonts and font management.

Recommended hierarchy:

- Bengali primary UI: Hind Siliguri.
- Bengali editorial headings: Noto Serif Bengali where available.
- Sanskrit/scripture: existing Sanskrit-compatible serif fonts.
- English interface: appropriate system or existing editorial font stack.
- Technical metadata: tabular-number monospace where appropriate.

Never sacrifice Bengali conjunct readability for visual styling.

Never clip Devanagari or Bengali glyphs inside glass controls.

Never force fixed-height text containers that cut off glyphs.

---

# 6. GLASS MATERIAL SYSTEM

Build a reusable material hierarchy.

## 6.1 Crystal Glass

Use for:

- Floating navigation.
- Major toolbar.
- Floating action controls.
- Active contextual controls.

Properties:

- High optical clarity.
- Visible background displacement.
- Refined rim highlights.
- Subtle spectral dispersion.
- Low-to-moderate tint.
- High foreground contrast.

## 6.2 Standard Liquid Glass

Use for:

- Search bars.
- Floating cards.
- Secondary panels.
- Navigation accessories.
- Compact action groups.

Properties:

- Balanced transparency.
- Moderate refraction.
- Soft background blur.
- Fine reflective edge.
- Adaptive tint.

## 6.3 Frosted Glass

Use for:

- Dialogs.
- Drawers.
- Sheets.
- Heavy contextual panels.
- Busy-background overlays.

Properties:

- More diffuse transparency.
- Strong readability.
- Deeper backdrop blur.
- Soft specular highlights.

## 6.4 Clear Media Glass

Use for:

- PDF floating controls.
- Image previews.
- Media overlays.
- Page navigation controls.

Properties:

- High transparency.
- Controlled darkening or lightening.
- Optical edge.
- Minimal obstruction of the underlying content.

## 6.5 Ultra Lite

Use only when necessary for accessibility or hardware fallback.

Do not make this the default visual experience on supported hardware.

---

# 7. NATIVE AND WEB COMPONENT LIBRARY

Create reusable components rather than individually styling every Activity and React component.

## Required component catalogue

| Component | Purpose |
|---|---|
| LiquidGlassSurface | Base glass container |
| LiquidGlassCard | Interactive glass card |
| LiquidGlassPill | Floating pill |
| LiquidGlassButton | Premium action button |
| LiquidGlassIconButton | Icon-only control |
| LiquidGlassSearch | Floating search |
| LiquidGlassToolbar | Contextual toolbar |
| LiquidGlassTabBar | Floating navigation |
| LiquidGlassSegmentedControl | Segmented selection |
| LiquidGlassBottomSheet | Modal bottom sheet |
| LiquidGlassDialog | Premium dialog |
| LiquidGlassDrawer | Navigation drawer |
| LiquidGlassMenu | Contextual action menu |
| LiquidGlassSlider | Interactive slider |
| LiquidGlassSwitch | Settings toggle |
| LiquidGlassChip | Filter and category |
| LiquidGlassToast | Feedback |
| LiquidGlassProgress | Progress indicators |
| LiquidGlassPopover | Floating contextual surface |

Every component must have:

- Default state.
- Hover state where applicable.
- Pressed state.
- Focus state.
- Disabled state.
- Selected state.
- Loading state where applicable.
- Error state where applicable.
- Accessibility descriptions.

Native components must follow Android accessibility conventions.

Web components must use semantic HTML and keyboard navigation.

---

# 8. COMPLETE SWADHYAY APP SHELL REDESIGN

Redesign the application shell.

Do not change its underlying navigation semantics.

## 8.1 Native Home

Create a premium iOS-inspired home experience.

Required elements:

- Elegant Swadhyay identity header.
- Dynamic greeting area if already supported.
- Floating search.
- Continue reading section.
- Scripture collection shortcuts.
- Digital Library entry.
- Recently accessed content.
- Floating bottom navigation.
- Contextual quick actions.

Use beautiful content hierarchy.

Do not convert every item into a glass card.

Use glass for interface chrome and elevated interactive elements; preserve clean editorial surfaces for reading content.

## 8.2 Native primary navigation

Preserve these five destinations:

1. হোম
2. লাইব্রেরি
3. বুকমার্ক
4. খুঁজুন
5. সেটিংস

Design a floating glass bottom navigation island.

Requirements:

- Smooth active-item morphing.
- Animated selection indicator.
- Refined icon transitions.
- Subtle spring feedback.
- Appropriate haptic response.
- Content-aware floating position.
- Safe-area support.
- No overlap with keyboard.
- Correct navigation restoration.

Do not create duplicate tabs.

## 8.3 Native navigation gestures

Implement only non-conflicting gestures:

- Back navigation.
- Edge-swipe navigation where appropriate.
- Sheet dismissal.
- Scroll-linked toolbar transitions.
- Floating bar compression.
- Contextual control expansion.

Gestures must not break PDF page navigation or text selection.

## 8.4 Native Settings

Redesign:

- Appearance.
- Glass preferences.
- Motion preferences.
- Reader settings.
- Accent selection.
- Accessibility.
- Language.
- App information.
- Existing account and update-related entries.

Preserve existing persisted settings.

Do not discard stored user preferences.

---

# 9. ARTEFACT UX — HIGHEST PRIORITY

The Artefact system must receive the same premium design treatment as the main application.

Do not limit this transformation to Home.

This includes the complete Artefact experience.

## 9.1 Artefact Study Desk

Existing screen:

`ArtefactDeskActivity.kt`

Redesign the following tabs:

- নোটস
- তালিকা
- ভয়েস মেমো
- ফটো নোট

### Notes interface

Implement:

- Floating search.
- Premium note creation action.
- Elegant note list.
- Active note detail.
- Contextual editing toolbar.
- Pin control.
- Favorite control.
- Search and filter.
- Export action.
- Empty state.
- Save confirmation.

### Todo interface

Implement:

- Interactive checklist.
- Smooth completion animation.
- Grouping by list.
- Progress visualization.
- Add-task floating action.
- Edit and delete menus.

### Voice Memo interface

Implement:

- Premium recording control.
- Live waveform.
- Recording duration.
- Pause/resume where supported.
- Playback progress.
- Playback controls.
- Delete confirmation.
- Voice memo organization.

### Photo Notes

Implement:

- Image preview.
- Caption editor.
- Rotation controls.
- Grayscale/filter options.
- Export to PDF.
- Contextual editing actions.

All existing recording, image, note and storage functionality must remain operational.

---

# 10. ARTEFACT PDF READER — PREMIUM iOS-INSPIRED READING UX

Existing screen:

`ArtefactPdfReaderActivity.kt`

Create a sophisticated reading environment.

## 10.1 Reader canvas

The document must remain the dominant visual element.

Requirements:

- High-resolution PDF page rendering.
- Beautiful page spacing.
- Smooth scrolling.
- Pinch-to-zoom.
- Double-tap zoom where appropriate.
- Reading-position restoration.
- Page transition.
- Page rotation.
- Multiple reading themes.
- No unnecessary glass layer over the actual page.

## 10.2 Floating reader controls

Create an adaptive floating toolbar.

Controls:

- Back.
- Document title.
- Search.
- Bookmark.
- Drawing mode.
- Highlight mode.
- Notes.
- Signature.
- Page navigation.
- More actions.

The toolbar should intelligently collapse while reading and expand when requested.

## 10.3 Contextual annotation mode

When annotation mode is activated:

- Morph toolbar into annotation controls.
- Show selected tool.
- Display available colors.
- Provide adjustable stroke width.
- Provide opacity control.
- Undo.
- Redo where supported.
- Eraser.
- Save annotation state.
- Exit annotation mode.

Do not let normal scrolling accidentally trigger drawing.

Do not break page coordinate mapping when zooming, rotating or exporting.

## 10.4 Page navigation

Create:

- Floating page-number indicator.
- Thumbnail navigation.
- Jump-to-page interaction.
- Previous/next controls.
- Reading progress indicator.
- Bookmark list.
- Animated thumbnail selection.

## 10.5 Reader contextual sheet

Create a refined bottom sheet with:

- Document information.
- Reading settings.
- Page layout.
- Reading theme.
- Bookmark management.
- Export/share actions.

The sheet must open and close with smooth spring transitions.

## 10.6 Reader modes

Preserve the existing modes:

- Day.
- Sepia.
- Night.

Theme switching should be fluid and should not reload the PDF unnecessarily.

---

# 11. ARTEFACT PDF TOOLS — COMPLETE REDESIGN

Existing screen:

`ArtefactPdfToolsActivity.kt`

Every existing PDF operation must receive a consistent interaction model.

Use category-based navigation rather than presenting a confusing wall of buttons.

Categories:

1. Organize.
2. Convert.
3. Optimize.
4. Security.

For every tool provide:

- Clear icon.
- Tool title.
- Short explanation.
- Input selection.
- Configuration.
- Preview where applicable.
- Progress state.
- Success state.
- Error state.
- Output action.
- Save to library action.

### Specific tools

Preserve existing functionality for:

- Merge PDFs.
- Split PDFs.
- Page extraction.
- Reorder pages.
- Rotate pages.
- Delete pages.
- Image to PDF.
- Text to PDF.
- DOCX conversion.
- PDF signatures.
- Existing document export.
- Existing security operations.

Create a consistent tool execution experience.

A tool must never look functional if it has no working implementation.

---

# 12. DOCKYARD — ADVANCED DOCUMENT WORKSPACE

Existing native screen:

`DockyardActivity.kt`

Existing web screen:

`src/components/DockyardView.tsx`

This area deserves special attention.

Make Dockyard look like a premium professional document studio, inspired by the refinement of Apple's Files, Preview and professional creative applications.

## Dockyard home

Create:

- Premium Dockyard header.
- Floating search.
- Category navigation.
- Recent operations.
- Favorite tools where supported.
- Tool groups.
- Contextual actions.
- Job history.
- Elegant capability presentation.

## Tool experience

Each tool should open inside a consistent premium workspace.

Use:

- Floating toolbar.
- Material-aware panels.
- Contextual menus.
- Animated selection.
- Page previews.
- Progress surfaces.
- Result previews.
- Output actions.

## Operation lifecycle

Every operation must have:

1. Idle.
2. Input selection.
3. Configuration.
4. Validation.
5. Processing.
6. Completion.
7. Failure.
8. Recovery or retry.

Provide beautiful progress feedback without blocking the main interface.

Preserve all existing engine calls, job records, feature capability definitions and security checks.

Never invent a completed operation when the engine has not actually completed it.

---

# 13. WEB / VITE APPLICATION — COMPLETE DESIGN TRANSFORMATION

Existing application entry:

`src/App.tsx`

Main styles:

`src/index.css`

Do not replace the application with a static demonstration.

Preserve the existing application sections and state model.

## 13.1 Web navigation

Create a responsive iOS-inspired workspace.

Desktop:

- Elegant translucent navigation sidebar.
- Refined content header.
- Floating command controls.
- Contextual workspace toolbar.

Mobile:

- Floating bottom tab/navigation island.
- Collapsible navigation.
- Floating action button.
- Responsive sheets.
- Touch-friendly controls.

Tablet:

- Adaptive navigation rail.
- Content-aware layout.
- More spacious tool workspace.

## 13.2 Web Home

Redesign:

- Welcome area.
- Quick access.
- Recent documents.
- Scripture workspace.
- Dockyard shortcuts.
- PDF tools shortcuts.
- File workspace.
- Notes and workflows.

Do not remove the existing application sections.

## 13.3 Web workspace components

Apply the unified design system to:

- DockyardView.
- PdfReaderView.
- PdfToolsView.
- DocumentEditorView.
- SpreadsheetView.
- PresentationView.
- ScannerOcrView.
- ImageToolsView.
- ArchiveToolsView.
- ReligiousView.
- NotesDeskView.
- FileManagerView.
- WorkflowsView.
- ReportsView.
- SettingsView.

Each component must preserve its existing functional props, state and callbacks.

Do not rewrite working business logic merely to change its appearance.

---

# 14. WEBGL2 / WEBGPU RENDERING IMPLEMENTATION

Integrate the reusable Liquid Glass Studio rendering core.

Relevant upstream shader directories:

`src/shaders/`

`src/shaders-wgsl/`

Use appropriate rendering backends.

## 14.1 Rendering pipeline

Implement:

1. Background capture/render source.
2. Horizontal blur pass.
3. Vertical blur pass.
4. SDF shape generation.
5. Refraction mapping.
6. Chromatic channel displacement.
7. Fresnel reflection.
8. Specular lighting.
9. Glass compositing.
10. DOM content presentation.

Use a clean rendering abstraction.

Example conceptual structure:

`src/engines/glass/`

- `GlassRenderer.ts`
- `WebGL2Renderer.ts`
- `WebGPURenderer.ts`
- `GlassMaterial.ts`
- `GlassGeometry.ts`
- `GlassShader.ts`
- `GlassBackdrop.ts`
- `GlassComposer.ts`
- `GlassCapabilities.ts`
- `GlassInteraction.ts`

These are proposed architectural boundaries, not permission to create unnecessary duplicate implementations.

## 14.2 WebGPU and WebGL2

Use capability detection.

Prefer WebGPU when:

- Browser support is available.
- Required device features are supported.
- Rendering is stable.
- The backend passes visual and functional tests.

Otherwise use WebGL2.

CSS backdrop-filter may remain a graceful fallback.

Do not assume Android WebView supports all browser GPU features.

## 14.3 Real glass rendering

Do not imitate optical refraction with CSS gradients alone.

Use shader-based displacement of the underlying rendered background.

Implement:

- Rounded-rectangle SDF.
- Superellipse boundaries.
- Edge compression.
- Chromatic aberration.
- Fresnel reflections.
- Gaussian blur.
- Adaptive tint.
- Specular glare.
- Controlled edge darkening.
- Optional liquid merging.

## 14.4 DOM and canvas integration

The user must be able to interact with actual React controls inside glass surfaces.

The GPU canvas must not intercept every pointer event.

Preserve:

- Click.
- Pointer.
- Keyboard.
- Text selection.
- Inputs.
- Drag-and-drop.
- Scrolling.
- Context menus.

Use appropriate z-index and pointer-event isolation.

Do not create a separate WebGL context for every small button.

Use renderer lifecycle management and shared resources where practical.

Handle:

- Context loss.
- Context restoration.
- Window resizing.
- Device pixel ratio changes.
- Component unmounting.
- Resource cleanup.
- GPU allocation failures.

---

# 15. PREMIUM iOS-INSPIRED INTERACTION SYSTEM

The visual design is only half the task.

The interaction quality must receive equal attention.

## 15.1 Touch response

Implement:

- Natural press compression.
- Elastic rebound.
- Smooth focus transitions.
- Soft selection feedback.
- Contextual expansion.
- Fluid dismissal.

Avoid cartoon-like bouncing.

## 15.2 Spring animation

Create central motion presets.

Suggested initial tuning ranges:

| Interaction | Duration target |
|---|---:|
| Button press | 100–180 ms |
| Button release | 200–320 ms |
| Tab change | 250–400 ms |
| Sheet opening | 350–500 ms |
| Sheet closing | 220–350 ms |
| Context morph | 250–450 ms |
| Background transition | 350–600 ms |

Use spring physics rather than applying arbitrary linear easing to every transition.

Tune the final values through device testing.

## 15.3 Scroll behaviour

Implement:

- Floating header compression.
- Scroll-aware bottom navigation.
- Context-aware toolbar visibility.
- Reading position preservation.
- Smooth expansion when scrolling upward.
- Stable control placement.

## 15.4 Morphing

Support appropriate morph transitions:

- Navigation pill to contextual menu.
- Floating button to expanded action surface.
- Search pill to focused search panel.
- Toolbar to compact toolbar.
- Floating action menu to selected tool.

Do not create visually elaborate transitions that make users wait to perform simple tasks.

---

# 16. ICONOGRAPHY AND MICRO-DESIGN

Use a unified icon language.

Native:

Use existing `SwadhyayIcons` and add custom vector icons where needed.

Web:

Use existing Lucide React infrastructure.

Avoid emojis in primary navigation and professional controls.

Ensure:

- Consistent stroke width.
- Similar visual weight.
- Proper optical alignment.
- Consistent icon dimensions.
- Clear active state.
- Appropriate touch targets.

Pay special attention to:

- 1px border alignment.
- 1dp/px spacing consistency.
- Optical centering.
- Corner continuity.
- Subtle shadows.
- Surface transitions.
- Text baseline alignment.

Do not randomly mix circular, square and rounded-pill buttons.

---

# 17. GLASS NAVIGATION AND MODAL BEHAVIOUR

Implement polished versions of:

- Floating bottom navigation.
- Top floating toolbar.
- Navigation drawer.
- Modal bottom sheet.
- Confirmation dialog.
- Context menu.
- Search overlay.
- Selection menu.
- Document action menu.

Modal behaviour must include:

- Correct stacking.
- Background dimming.
- Blur treatment.
- Scroll locking where required.
- Back dismissal.
- Escape key on Web.
- Android Back handling.
- Accessibility focus management.

Do not allow nested sheets to create broken back-navigation states.

---

# 18. ACCESSIBILITY AND READABILITY

Visual fidelity must never make the application unusable.

Implement:

- WCAG AA contrast for ordinary text.
- Adaptive foreground colors.
- High-contrast mode.
- Reduced motion.
- Screen reader descriptions.
- Keyboard navigation.
- Focus visibility.
- Appropriate touch targets.
- Bengali font scaling.
- Sanskrit text readability.
- Accessible disabled states.

For glass surfaces, dynamically increase background tint when foreground contrast becomes insufficient.

Never display important information exclusively through color.

Do not place small text over visually noisy refracted backgrounds.

Use solid reading surfaces when glass would reduce readability.

---

# 19. SYSTEM INTEGRATION

## Android

Integrate with:

- Status bar.
- Navigation bar.
- Edge-to-edge content.
- Display cutouts.
- Gesture navigation.
- Keyboard and IME.
- Activity lifecycle.
- System Back.
- Haptic feedback.

Test all existing Activities.

Avoid hard-coded screen coordinates.

Respect device density and font scale.

## Web

Integrate with:

- Responsive viewport.
- Safe-area insets.
- Browser history.
- Keyboard shortcuts.
- Touch events.
- Pointer events.
- Scroll restoration.
- Local storage.
- IndexedDB.
- Existing PDF worker.
- Existing document data model.

Do not break document persistence during navigation.

---

# 20. FEATURE-PRESERVATION CONTRACT

THIS SECTION IS MANDATORY.

The task is a visual and interaction transformation, not a functional rewrite.

Do not remove, disable, fake, simplify or silently replace existing features.

Preserve:

- User settings.
- Existing database connections.
- Scripture databases.
- Reading progress.
- Bookmarks.
- Notes.
- PDF documents.
- PDF annotations.
- Signatures.
- Document imports.
- Document exports.
- OCR.
- Archive tools.
- Security tools.
- Workflow execution.
- Rust engine integration.
- Native library functions.
- React state.
- IndexedDB documents.
- Existing localization.
- Existing navigation.
- Existing offline behaviour.

Do not alter:

- Database schemas.
- Existing data migration logic.
- PDF processing logic.
- Security validation.
- File import permissions.
- Authentication behaviour.
- Release signing.
- Native bridge contracts.

Unless absolutely necessary and explicitly justified, make no changes to these systems.

For every modified screen, record the existing functional actions and verify that all still work after redesign.

---

# 21. PERFORMANCE AND STABILITY

The priority is visual quality, but implementation must remain reliable.

## Android rendering requirements

- Do not perform synchronous bitmap readback inside rendering loops.
- Compile shaders outside the animation frame.
- Avoid creating new shader instances every frame.
- Avoid unnecessary layout recalculation.
- Avoid repeated backdrop capture when unchanged.
- Use hardware acceleration.
- Preserve lifecycle-aware sensor handling.
- Avoid memory leaks from Views and Activities.

Support the existing Android API compatibility range.

Audit the actual library's API and rendering paths.

Maintain the correct fallback on older Android versions.

## Web rendering requirements

- Reuse shader programs.
- Cache static geometry.
- Avoid unnecessary React re-renders.
- Separate UI state from render-loop state.
- Dispose GPU resources properly.
- Handle device pixel ratio intelligently.
- Avoid creating unbounded rendering contexts.
- Avoid repeated large image copies.

## Device testing

Test:

- API 24–30 fallback.
- API 31–32 blur path.
- API 33+ AGSL path.
- Newer Android versions.
- Different display densities.
- 60Hz, 90Hz and 120Hz displays where available.
- WebGL2 environments.
- WebGPU-capable browsers.
- WebGPU-unavailable environments.
- Android WebView where relevant.

Aim for stable high-refresh-rate rendering where hardware supports it.

Prevent GPU overload, memory leaks and thermal runaway.

---

# 22. VISUAL ACCEPTANCE TESTS

Do not approve the work based solely on successful compilation.

Create actual screenshots and inspect them.

## Test A — Navigation

The floating navigation must look like a carefully designed native iOS-inspired island.

## Test B — Refraction

Textured content beneath the glass must visibly distort through the glass.

## Test C — Optical edge

The glass must have a natural curved edge with realistic reflective behaviour.

## Test D — Chromatic dispersion

Color separation must be subtle, localized and physically convincing.

## Test E — Surface clarity

Glass must remain readable against bright and dark backgrounds.

## Test F — Morphing

Search, navigation and contextual controls must transition naturally.

## Test G — Artefact

Notes, Todo, Voice Memo and Photo Notes must look like part of the same premium application.

## Test H — PDF Reader

Reading, drawing, zooming, bookmarking and page navigation must remain accurate.

## Test I — Dockyard

The professional document workspace must feel cohesive, elegant and functional.

## Test J — Web parity

The Vite application must follow the same visual language as Native Android.

## Test K — Accessibility

Large font scaling, high contrast and reduced motion must not break the layout.

## Test L — Regression

All existing features must continue working.

---

# 23. IMPLEMENTATION WORKFLOW

Do not attempt a massive uncontrolled rewrite.

Work in controlled phases.

### PHASE 0 — Repository Audit

Inspect the complete repository and generate:

`docs/ui-ux/UI_UX_BASELINE_AUDIT.md`

Document:

- Current screens.
- Current navigation.
- Existing glass engine.
- Existing Artefact features.
- Existing Web features.
- Existing design tokens.
- Duplicate components.
- Rendering limitations.
- Potential integration risks.

### PHASE 1 — Design System Architecture

Create the unified design specification and token system.

Deliver:

- Material definitions.
- Component catalogue.
- Typography specification.
- Color system.
- Motion system.
- Navigation rules.
- Responsive rules.

### PHASE 2 — Native Engine Integration

Audit QWEA0 against the existing Swadhyay engine.

Integrate the best native optical rendering implementation.

Preserve the compatibility fallback.

Do not introduce duplicate renderers.

### PHASE 3 — Web Engine Integration

Extract the required Liquid Glass Studio rendering core.

Establish WebGL2/WebGPU capability detection.

Build the shared React glass components.

Do not copy the original playground interface.

### PHASE 4 — Core Navigation

Implement:

- Native floating tab bar.
- Web navigation.
- Floating top headers.
- Search.
- Drawer.
- Contextual menus.
- Sheets.

### PHASE 5 — Artefact Transformation

Implement in this order:

1. Artefact Study Desk.
2. Artefact PDF Reader.
3. Artefact PDF Tools.
4. Native Dockyard.
5. Web Dockyard.
6. Web PDF Reader.
7. Web PDF Tools.

Then transform the remaining Web workspace screens.

### PHASE 6 — Motion and Interaction

Implement:

- Spring physics.
- Morphing.
- Scroll transitions.
- Haptics.
- Gesture controls.
- Focus and selected states.

### PHASE 7 — Accessibility and Compatibility

Test:

- Bengali content.
- Sanskrit content.
- Font scaling.
- High contrast.
- Reduced motion.
- Android API fallbacks.
- Web rendering fallback.

### PHASE 8 — Regression and Verification

Run existing tests and build processes.

Verify all original functionality.

Do not mark an integration complete just because a dependency was added.

### PHASE 9 — Visual Refinement

Inspect screenshot output.

Correct:

- Alignment errors.
- Incorrect transparency.
- Weak refraction.
- Excessive blur.
- Poor contrast.
- Inconsistent spacing.
- Bad animation timing.
- Broken responsive layouts.

Repeat until the acceptance criteria are satisfied.

---

# 24. TESTING REQUIREMENTS

Android:

- Compile all existing production variants.
- Run existing unit tests.
- Run instrumentation tests where available.
- Verify shader initialization.
- Verify fallback renderer.
- Verify every primary navigation destination.
- Verify all Artefact actions.
- Verify PDF import/export.
- Verify file persistence.

Web:

- Run TypeScript checking.
- Run existing engine tests.
- Run production Vite build.
- Test responsive layouts.
- Test keyboard accessibility.
- Test browser refresh and navigation restoration.
- Test PDF rendering.
- Test document persistence.
- Test WebGL2 fallback.
- Test WebGPU where available.

Do not weaken TypeScript or Kotlin checks to hide errors.

Do not remove failing tests without establishing that they are obsolete.

---

# 25. DOCUMENTATION AND FINAL DELIVERABLES

Create or update:

1. `docs/ui-ux/UI_UX_BASELINE_AUDIT.md`
2. `docs/ui-ux/UNIFIED_DESIGN_SYSTEM.md`
3. `docs/ui-ux/GLASS_ENGINE_ARCHITECTURE.md`
4. `docs/ui-ux/COMPONENT_INVENTORY.md`
5. `docs/ui-ux/SCREEN_IMPLEMENTATION_MATRIX.md`
6. `docs/ui-ux/VISUAL_REGRESSION_REPORT.md`
7. `docs/ui-ux/ACCESSIBILITY_REPORT.md`
8. `docs/ui-ux/FINAL_IMPLEMENTATION_REPORT.md`

Final implementation report must include:

| Area | Required status |
|---|---|
| Native glass engine | Implemented / Partial / Blocked |
| WebGL2 engine | Implemented / Partial / Blocked |
| WebGPU engine | Implemented / Partial / Unsupported |
| Navigation | Verified / Not verified |
| Artefact Desk | Verified / Not verified |
| PDF Reader | Verified / Not verified |
| PDF Tools | Verified / Not verified |
| Native Dockyard | Verified / Not verified |
| Web Dockyard | Verified / Not verified |
| Remaining workspaces | Verified / Not verified |
| Accessibility | Verified / Not verified |
| Feature regression | Pass / Fail |
| Android build | Pass / Fail |
| Web build | Pass / Fail |

For each incomplete item, explain precisely what remains.

Include:

- Files created.
- Files modified.
- Dependencies added.
- Dependencies removed.
- Why each change was necessary.
- Compatibility concerns.
- Test results.
- Screenshots or visual evidence.
- Remaining limitations.

---

# 26. STRICT DEVELOPMENT RULES

1. Inspect before editing.
2. Never assume a feature is absent without checking.
3. Reuse existing working functionality.
4. Do not create duplicate engines.
5. Do not migrate Android to Compose without a concrete requirement.
6. Do not replace the Vite architecture.
7. Do not rewrite PDF processing logic merely for visual consistency.
8. Never fake an interaction.
9. Never leave non-functional decorative buttons.
10. Never introduce an unverified dependency.
11. Never ignore license compatibility.
12. Never remove existing accessibility support.
13. Never sacrifice Bengali readability.
14. Never break file persistence.
15. Never overwrite user data.
16. Never modify database schemas casually.
17. Never claim success without test evidence.
18. Never claim pixel-identical Apple parity.
19. Never sacrifice application functionality for animations.
20. Never stop after the home screen redesign.

For every implementation phase, report the files changed, actual implementation, test results and remaining work.

If a major architectural conflict is discovered, document it and choose the smallest safe solution rather than silently changing the architecture.

---

# 27. FINAL QUALITY TARGET

The finished Swadhyay experience should feel like a carefully engineered premium Apple-inspired application.

The user should experience:

- A beautiful liquid floating navigation system.
- Genuine optical glass.
- Natural movement and interaction.
- Elegant transitions.
- Beautiful content hierarchy.
- Refined professional workspaces.
- A sophisticated PDF reading environment.
- A powerful Artefact/Dockyard experience.
- Consistent native and web design.
- Excellent Bengali and Sanskrit typography.
- Fully functional document operations.

**The most important requirement:**

Do not build two different-looking products.

Build one unified Swadhyay design language with two platform implementations.

The Native Android application and the Vite/React workspace must feel like two platform implementations of the same premium product.

The Artefact workspace is not an exception. It must receive the same level of visual refinement and interaction quality as the main Swadhyay application.

The final result must be visually exceptional, functionally complete, technically maintainable and demonstrably verified.

**Begin with PHASE 0 — complete repository audit. Then implement the entire project systematically, without sacrificing any existing functionality.**
