# Liquid Glass Component Inventory

## Web Components (`src/components/glass/`)
- `GlassCanvasLayer` — single shared viewport WebGL2/WebGPU optical canvas (`pointer-events-none`).
- `LiquidGlassSurface` — base translucent optical container (`clearMedia` and `optical` flags).
- `LiquidGlassCard` — padded single-elevation glass card.
- `LiquidGlassToolbar` — floating media/reader toolbar container.
- `LiquidGlassButton` — pill action button (`glass`, `primary`, `subtle`) with spring press curve.
- `LiquidGlassIconButton` — accessible circular icon button (38px min desktop).
- `LiquidGlassSearch` — pill search capsule with clear button.
- `LiquidGlassSegmentedControl` — ARIA `tablist` pill switcher.
- `LiquidGlassTabBar` — floating iOS-inspired mobile bottom navigation island (`44px+` touch targets).
- `LiquidGlassSwitch` — accessible `role="switch"` toggle used in Settings.
- `LiquidGlassDialog` — centered modal overlay with glass surface.
- `LiquidGlassBottomSheet` — mobile bottom sheet with grab indicator.
- `LiquidGlassToast` — floating polite live-region status toast.

## Native Android Components (`app/.../ui/glass/`)
- `GlassBackdropHost` — isolates backdrop `RenderNode` from overlay chrome.
- `GlassSurfaceLayout` — reusable optical View container with `GlassRole` (`CHROME_BAR`, `PRIMARY_CARD`, `CONTROL`, `OVERLAY_SHEET`, `CLEAR_MEDIA`) + `GlassLuminanceHelper`.
- `GlassMaterialConfig` — resolves synced `GlassMaterialSpec` per preset, role, and theme.
- `GlassShaderManager` — caches AGSL source & binds 18 uniforms 1:1 with `liquid_glass.agsl`.
- `GlassPerformanceController` — resolves API tier, Power Saver, and reduced-motion state.
- `GlassGyroSensor` — lifecycle-aware ~30Hz shared light-vector tracker.
- `GlassMotionController` — zero-dependency damped spring interpolators.
- `LiquidGlass` — factory helpers preserving backward-compatible signatures + `createOpticalHost`, `opticalContainer`, `wrapWithFloatingHeader`.
