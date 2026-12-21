# Visual Regression Report

## Verified in This Container
- **TypeScript compilation (`tsc --noEmit`)**: Verified via `lint_applet`.
- **Vite production build (`vite build`)**: Verified via `compile_applet`.
- **Web rendering**: Warm Light (`#FAF8F3`) and Obsidian Dark (`#121110`) CSS custom properties verified aligned with `swadhyay-design-tokens.json`; `.dark` and `[data-theme="dark"]` selectors both activate dark glass tokens.
- **No-blur reading invariant**: Reading cards, scripture excerpts, and PDF canvases do not carry `backdrop-filter`.

## Not Verified in This Container (Requires Device / Browser QA)
- **Automated pixel-diff screenshots**: Headless Chromium screenshot diffing was not run in this container.
- **Android API 33+ AGSL visual rendering**: No Android emulator, Gradle toolchain, or physical Redmi Note 14 4G device exists in this container.
- **WebGPU hardware frame timing**: WebGPU path compiles cleanly against minimal interfaces; real-device GPU performance should be checked in Chrome/Safari with hardware acceleration.
