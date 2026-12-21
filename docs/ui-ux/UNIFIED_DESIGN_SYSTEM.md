# Swadhyay Unified Design System

Authoritative token source: [`swadhyay-design-tokens.json`](./swadhyay-design-tokens.json)

Synced targets:
- **Web**: `src/styles/design-tokens.css` (imported by `src/index.css`)
- **Android**: `app/src/main/java/com/kyronix/swadhyaa/ui/components/UiTokens.kt` and `GlassMaterialConfig.kt`

## Brand Palette
- **Light (Warm Editorial Paper)**: Page `#FAF8F3`, Surface `#FFFFFF`, Ink `#1C1A16`, Muted `#635D52`, Terracotta `#B44C1E`, Gold `#9A6B1A`.
- **Dark (Obsidian Night Study)**: Page `#121110`, Surface `#1B1917`, Ink `#F4F0E8`, Body `#D6CFC2`, Terracotta `#E07A47`, Gold `#D4A24C`.

## Glass Material Presets
| Preset | Clarity (L/D) | Blur (L/D) | Refraction (L/D) | Vibrancy | Use Case |
| --- | --- | --- | --- | --- | --- |
| `default` (Standard) | 0.58 / 0.56 | 14px / 16px | 7.5px / 8.5px | 0.24 | Balanced floating headers & docks |
| `crystal` | 0.84 / 0.82 | 7px / 8px | 11.5px / 12.5px | 0.34 | High-clarity optical glass |
| `frosted` | 0.30 / 0.28 | 22px / 24px | 4.0px / 4.5px | 0.16 | Maximum legibility over dense text |
| `clearMedia` | 0.74 / 0.72 | 10px / 12px | 9.0px / 9.5px | 0.26 | PDF reader & media overlay chrome |
| `lite` (Ultra Lite) | 0.35 / 0.35 | 0px / 0px | 0px / 0px | 0.00 | Battery-saver / low-end fallback |

## Layout & Restraint Rules
- Glass is reserved for **navigation chrome, floating headers, docks, toolbars, drawers, and dialogs**.
- Reading panes, PDF canvases, OCR output, scripture excerpts, and data tables stay **crisp, solid, and unblurred**.
- Zero static metadata pill badges; hairline dividers and subtle whitespace create hierarchy.
