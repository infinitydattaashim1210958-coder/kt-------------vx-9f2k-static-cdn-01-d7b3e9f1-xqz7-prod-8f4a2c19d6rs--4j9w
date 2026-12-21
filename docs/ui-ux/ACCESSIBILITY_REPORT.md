# Accessibility Report

## Implemented Safeguards
- **Reduced Motion**:
  - Web: `prefers-reduced-motion: reduce` freezes shader ambient drift (`elapsedSec = 0`) and disables spring/press transitions in CSS.
  - Android: `GlassPerformanceController` degrades to `ULTRA_LITE` and pauses `GlassAmbientBackdrop` drift when reduced motion or Power Saver is active.
- **Touch Targets**:
  - Web mobile floating island tabs: `min-h-[44px] min-w-[52px]`.
  - Web buttons: `min-h-[44px]` mobile / `min-h-[38px]` desktop.
  - Android `UiTokens.TOUCH_MIN = 48` dp.
- **Semantics & Keyboard Navigation**:
  - `LiquidGlassSwitch` uses `role="switch"` + `aria-checked`.
  - `LiquidGlassSegmentedControl` uses `role="tablist"` / `role="tab"` + `aria-selected`.
  - `LiquidGlassDialog` uses `role="dialog"` + `aria-modal="true"`.
  - `LiquidGlassToast` uses `role="status"` + `aria-live="polite"`.
  - `GlassCanvasLayer` sets `aria-hidden="true"` and `pointer-events-none`.
  - Visible `:focus-visible` outlines preserved across glass controls.
- **Contrast & Script Legibility**:
  - Light mode (`#1C1A16` ink on `#FAF8F3`/`#FFFFFF` glass tint) and Dark mode (`#F4F0E8` ink on `#1B1917`/obsidian glass tint) preserve Bengali & Devanagari readability.
  - Android `GlassLuminanceHelper` provides Rec.709 adaptive ink computation for Day/Sepia/Night surfaces.
- **Remaining QA**: Verify TalkBack / VoiceOver focus order and live luminance contrast across bright photographs on a physical Android device.
