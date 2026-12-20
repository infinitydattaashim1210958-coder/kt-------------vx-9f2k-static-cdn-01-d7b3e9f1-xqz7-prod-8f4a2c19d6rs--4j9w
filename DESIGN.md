---
version: alpha
name: Swadhyay (স্বাধ্যায়) — Liquid Glass Editorial
description: >-
  A serene, reading-first Vedic, Ramayana, Gita, and digital archive workspace
  paired with the শাস্ত্র-সহায়ক grounded agent. Anchored on warm sunlit ivory
  paper (light) and deep ink charcoal (dark), elevated with restrained
  liquid-glass hairline panels and a single earthy terracotta-saffron accent
  reserved strictly for primary actions, active navigation, and focus rings.
colors:
  canvas: "#FAF8F3"
  surface-card: "#FFFFFF"
  surface-glass: "rgba(255, 253, 248, 0.80)"
  surface-sunken: "#F1ECE1"
  ink: "#1C1A16"
  body: "#343028"
  muted: "#635D52"
  hairline: "#E2DACB"
  primary: "#B44C1E"
  primary-hover: "#943C16"
  on-primary: "#FFFFFF"
  accent-gold: "#9A6B1A"
  status-grounded: "#1F6E4A"
  status-warning: "#9A5B0C"
  status-error: "#B42318"
  focus-ring: "#B44C1E"
  dark-canvas: "#121110"
  dark-surface-card: "#1B1917"
  dark-surface-glass: "rgba(27, 25, 23, 0.82)"
  dark-surface-sunken: "#0D0C0B"
  dark-ink: "#F4F0E8"
  dark-body: "#D6CFC2"
  dark-muted: "#9E9689"
  dark-hairline: "#2E2A25"
  dark-primary: "#E07A47"
  dark-primary-hover: "#EB9366"
  dark-on-primary: "#121110"
  dark-accent-gold: "#D4A24C"
  dark-status-grounded: "#58B987"
  dark-status-warning: "#E2A24F"
  dark-status-error: "#E9766C"
  dark-focus-ring: "#F0A073"
typography:
  scripture-display:
    fontFamily: "'Noto Serif Bengali', 'Cormorant Garamond', 'Noto Serif Devanagari', Georgia, serif"
    fontSize: 24px
    fontWeight: 600
    lineHeight: 1.75
    letterSpacing: 0
  page-title:
    fontFamily: "'Noto Serif Bengali', 'Cormorant Garamond', Georgia, serif"
    fontSize: 32px
    fontWeight: 600
    lineHeight: 1.25
    letterSpacing: "-0.015em"
  section-heading:
    fontFamily: "'Hind Siliguri', 'Noto Sans Bengali', system-ui, sans-serif"
    fontSize: 18px
    fontWeight: 600
    lineHeight: 1.4
    letterSpacing: 0
  body-md:
    fontFamily: "'Hind Siliguri', 'Noto Sans Bengali', 'Lora', system-ui, sans-serif"
    fontSize: 16px
    fontWeight: 400
    lineHeight: 1.7
    letterSpacing: 0
  ui-label:
    fontFamily: "'Hind Siliguri', 'Noto Sans Bengali', system-ui, sans-serif"
    fontSize: 14px
    fontWeight: 500
    lineHeight: 1.25
    letterSpacing: 0
  citation-mono:
    fontFamily: "'JetBrains Mono', ui-monospace, SFMono-Regular, monospace"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 1.4
    letterSpacing: "0.02em"
rounded:
  none: 0px
  sm: 6px
  md: 10px
  lg: 14px
  xl: 20px
  full: 9999px
spacing:
  xs: 4px
  sm: 8px
  md: 12px
  base: 16px
  lg: 24px
  xl: 32px
  section: 48px
motion:
  fast: "150ms cubic-bezier(0.22, 1, 0.36, 1)"
  standard: "220ms cubic-bezier(0.22, 1, 0.36, 1)"
  spinner-delay: "180ms"
  spinner-min-duration: "350ms"
components:
  button-primary:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.on-primary}"
    typography: "{typography.ui-label}"
    rounded: "{rounded.md}"
    padding: "10px 18px"
    minHeight: "44px"
  shloka-card:
    backgroundColor: "{colors.surface-card}"
    textColor: "{colors.ink}"
    border: "1px solid {colors.hairline}"
    rounded: "{rounded.lg}"
    padding: "{spacing.lg}"
  glass-header:
    backgroundColor: "{colors.surface-glass}"
    borderBottom: "1px solid {colors.hairline}"
    backdropFilter: "blur(12px) saturate(140%)"
  citation-row:
    backgroundColor: "{colors.surface-sunken}"
    textColor: "{colors.muted}"
    typography: "{typography.citation-mono}"
    rounded: "{rounded.sm}"
    padding: "6px 10px"
  input-field:
    backgroundColor: "{colors.surface-card}"
    textColor: "{colors.ink}"
    border: "1px solid {colors.hairline}"
    rounded: "{rounded.md}"
    fontSize: "16px"
    minHeight: "44px"
---

# Swadhyay (স্বাধ্যায়) Design Philosophy

- **Design Read**: `Scholarly Scripture & Document Workspace | Classical Vedic/Ramayana Readers & Researchers | Calm, Archival, Unhurried | Liquid Glass Editorial | Dials: VARIANCE=3 MOTION=3 DENSITY=4`
- **Liquid Glass Restraint**: Apply `backdrop-filter: blur(12px) saturate(140%)` strictly to sticky headers, drawers, and floating bars — never blur dense reading cards.
- **60-30-10 Allocation**: 60% neutral paper/obsidian canvas, 30% elevated card and sunken tonal surfaces with hairline borders, 10% terracotta-saffron accent strictly for primary CTAs, active tabs, and focus rings.
- **DO**:
  - Wrap verbatim Sanskrit/Bengali mantras and database identifiers in `translate="no"`.
  - Use `font-variant-numeric: tabular-nums` on verse counts, database row gates, timestamps, and pagination counters.
  - Maintain `>= 1.7` line-height on Bengali/Devanagari prose and `>= 1.75` on shloka display blocks so matras never clip.
  - Keep mobile touch targets `>= 44x44px` and input font sizes `>= 16px` on mobile to prevent iOS Safari auto-zoom.
  - Always use explicit CSS transition properties (`transform`, `opacity`, `background-color`, `border-color`, `color`) — never `transition: all`.
- **DON'T**:
  - Never nest bordered cards inside bordered cards; separate inner groups with hairline dividers (`--border-hairline`) or sunken tonal shifts (`--bg-sunken`).
  - Never use static pill badges, purple/blue AI gradients, decorative pulsing dots, thick left accent borders (`border-l-4`), or `//` code-comment headings.
  - Never disable pinch-zoom (`user-scalable=no` / `maximum-scale=1`).
  - Never modify `app/src/main/assets/databases/`, `DatabaseVerificationTest.kt`, or `rust/`.
