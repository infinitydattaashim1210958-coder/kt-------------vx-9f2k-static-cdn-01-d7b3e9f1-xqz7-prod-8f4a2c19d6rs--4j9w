import type { AppTheme, GlassPreset } from "../../types/workspace";

export type WebGlassRole =
  | "chromeBar"
  | "primaryCard"
  | "control"
  | "overlaySheet"
  | "clearMedia";

export interface GlassMaterialParams {
  clarity: number;
  blurPx: number;
  tintAlpha: number;
  refractionPx: number;
  bezelWidthPx: number;
  chromaticAberrationPx: number;
  saturationBoost: number;
  contrastBoost: number;
  vibrancy: number;
  rimWidthPx: number;
  rimIntensity: number;
  specularIntensity: number;
  superellipseExponent: number;
  tintRgb: [number, number, number];
}

/**
 * Synced 1:1 with `/docs/ui-ux/swadhyay-design-tokens.json` and
 * Android `GlassMaterialConfig.kt`.
 */
export function resolveGlassMaterial(
  preset: GlassPreset,
  theme: AppTheme,
  role: WebGlassRole = "chromeBar"
): GlassMaterialParams {
  const isDark = theme === "dark";
  const tintRgb: [number, number, number] = isDark
    ? [28 / 255, 28 / 255, 33 / 255]
    : [255 / 255, 253 / 255, 248 / 255];

  const base: GlassMaterialParams = (() => {
    switch (preset) {
      case "crystal":
        return {
          clarity: isDark ? 0.82 : 0.84,
          blurPx: isDark ? 8 : 7,
          tintAlpha: isDark ? 0.34 : 0.42,
          refractionPx: isDark ? 12.5 : 11.5,
          bezelWidthPx: 26,
          chromaticAberrationPx: isDark ? 1.55 : 1.35,
          saturationBoost: 1.28,
          contrastBoost: 1.05,
          vibrancy: 0.34,
          rimWidthPx: 1.35,
          rimIntensity: isDark ? 1.15 : 1.18,
          specularIntensity: 1.15,
          superellipseExponent: 3.6,
          tintRgb,
        };
      case "frosted":
        return {
          clarity: isDark ? 0.28 : 0.3,
          blurPx: isDark ? 24 : 22,
          tintAlpha: isDark ? 0.68 : 0.74,
          refractionPx: isDark ? 4.5 : 4.0,
          bezelWidthPx: 18,
          chromaticAberrationPx: isDark ? 0.35 : 0.3,
          saturationBoost: 1.12,
          contrastBoost: 1.02,
          vibrancy: 0.16,
          rimWidthPx: 1.15,
          rimIntensity: isDark ? 0.72 : 0.78,
          specularIntensity: isDark ? 0.65 : 0.72,
          superellipseExponent: 3.2,
          tintRgb,
        };
      case "lite":
        return {
          clarity: 0.35,
          blurPx: 0,
          tintAlpha: isDark ? 0.84 : 0.88,
          refractionPx: 0,
          bezelWidthPx: 0,
          chromaticAberrationPx: 0,
          saturationBoost: 1.0,
          contrastBoost: 1.0,
          vibrancy: 0.0,
          rimWidthPx: 1.0,
          rimIntensity: 0.5,
          specularIntensity: 0.35,
          superellipseExponent: 2.0,
          tintRgb,
        };
      case "default":
      default:
        return {
          clarity: isDark ? 0.56 : 0.58,
          blurPx: isDark ? 16 : 14,
          tintAlpha: isDark ? 0.54 : 0.62,
          refractionPx: isDark ? 8.5 : 7.5,
          bezelWidthPx: 22,
          chromaticAberrationPx: isDark ? 1.0 : 0.85,
          saturationBoost: 1.18,
          contrastBoost: 1.03,
          vibrancy: 0.24,
          rimWidthPx: 1.2,
          rimIntensity: isDark ? 0.85 : 0.92,
          specularIntensity: isDark ? 0.85 : 0.9,
          superellipseExponent: 3.4,
          tintRgb,
        };
    }
  })();

  if (role === "clearMedia" && preset !== "lite") {
    return {
      ...base,
      clarity: Math.min(0.9, base.clarity + 0.16),
      blurPx: Math.max(6, Math.min(16, base.blurPx * 0.68)),
      tintAlpha: Math.max(0.32, base.tintAlpha - 0.14),
      refractionPx: Math.min(13, base.refractionPx * 1.05),
      chromaticAberrationPx: base.chromaticAberrationPx * 0.65,
      rimIntensity: Math.min(1.25, base.rimIntensity * 1.08),
    };
  }
  if (role === "primaryCard") {
    return {
      ...base,
      blurPx: base.blurPx * 0.85,
      tintAlpha: Math.min(0.88, base.tintAlpha + 0.08),
      refractionPx: base.refractionPx * 0.55,
      chromaticAberrationPx: base.chromaticAberrationPx * 0.45,
      specularIntensity: base.specularIntensity * 0.72,
    };
  }
  if (role === "overlaySheet") {
    return {
      ...base,
      blurPx: Math.min(28, base.blurPx * 1.15),
      tintAlpha: Math.min(0.92, base.tintAlpha + 0.14),
      refractionPx: base.refractionPx * 0.7,
      chromaticAberrationPx: base.chromaticAberrationPx * 0.5,
    };
  }
  return base;
}
