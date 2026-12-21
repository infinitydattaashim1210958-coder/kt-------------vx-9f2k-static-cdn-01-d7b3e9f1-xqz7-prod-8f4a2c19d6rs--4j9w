import type { AppTheme, GlassPreset } from "../../types/workspace";

export type WebGlassRole =
  | "chromeBar"
  | "primaryCard"
  | "control"
  | "overlaySheet"
  | "clearMedia"
  | "softGlass";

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
  centerMagnify: number;
  fresnelStrength: number;
  edgeContrast: number;
  innerShadowStrength: number;
  tintRgb: [number, number, number];
}

/**
 * Synced 1:1 with `/docs/ui-ux/swadhyay-design-tokens.json` v3 and
 * Android `GlassMaterialConfig.kt`.
 * Light and Dark modes are calibrated independently so Light Mode stays
 * crisp over #FAF8F3 / #FFFFFF and Dark Mode stays crystalline over obsidian.
 */
export function resolveGlassMaterial(
  preset: GlassPreset,
  theme: AppTheme,
  role: WebGlassRole = "chromeBar"
): GlassMaterialParams {
  const isDark = theme === "dark";
  const tintRgb: [number, number, number] = isDark
    ? role === "overlaySheet"
      ? [16 / 255, 18 / 255, 24 / 255]
      : role === "clearMedia"
        ? [14 / 255, 16 / 255, 22 / 255]
        : [22 / 255, 25 / 255, 32 / 255]
    : role === "overlaySheet"
      ? [245 / 255, 244 / 255, 240 / 255]
      : role === "clearMedia"
        ? [244 / 255, 245 / 255, 247 / 255]
        : [246 / 255, 246 / 255, 244 / 255];

  const base: GlassMaterialParams = (() => {
    switch (preset) {
      case "crystal":
        return {
          clarity: isDark ? 0.9 : 0.92,
          blurPx: isDark ? 3.5 : 3.0,
          tintAlpha: isDark ? 0.14 : 0.15,
          refractionPx: isDark ? 20.0 : 18.5,
          bezelWidthPx: 28,
          chromaticAberrationPx: isDark ? 1.95 : 1.7,
          saturationBoost: isDark ? 1.32 : 1.3,
          contrastBoost: 1.06,
          vibrancy: isDark ? 0.4 : 0.38,
          rimWidthPx: 1.45,
          rimIntensity: isDark ? 1.3 : 1.22,
          specularIntensity: isDark ? 1.28 : 1.24,
          superellipseExponent: 3.8,
          centerMagnify: isDark ? 0.036 : 0.034,
          fresnelStrength: isDark ? 1.08 : 1.04,
          edgeContrast: isDark ? 0.38 : 0.66,
          innerShadowStrength: isDark ? 0.82 : 0.86,
          tintRgb,
        };
      case "frosted":
        return {
          clarity: isDark ? 0.42 : 0.44,
          blurPx: isDark ? 16.5 : 15.0,
          tintAlpha: isDark ? 0.38 : 0.42,
          refractionPx: isDark ? 8.0 : 7.5,
          bezelWidthPx: 20,
          chromaticAberrationPx: isDark ? 0.55 : 0.45,
          saturationBoost: 1.16,
          contrastBoost: 1.03,
          vibrancy: isDark ? 0.22 : 0.2,
          rimWidthPx: 1.2,
          rimIntensity: 0.88,
          specularIntensity: 0.82,
          superellipseExponent: 3.3,
          centerMagnify: isDark ? 0.012 : 0.01,
          fresnelStrength: 0.72,
          edgeContrast: isDark ? 0.28 : 0.48,
          innerShadowStrength: isDark ? 0.58 : 0.62,
          tintRgb,
        };
      case "lite":
        return {
          clarity: 0.35,
          blurPx: 0,
          tintAlpha: isDark ? 0.74 : 0.78,
          refractionPx: 0,
          bezelWidthPx: 0,
          chromaticAberrationPx: 0,
          saturationBoost: 1.0,
          contrastBoost: 1.0,
          vibrancy: 0.0,
          rimWidthPx: 1.15,
          rimIntensity: 0.6,
          specularIntensity: 0.45,
          superellipseExponent: 2.0,
          centerMagnify: 0,
          fresnelStrength: 0.4,
          edgeContrast: isDark ? 0.28 : 0.45,
          innerShadowStrength: 0.35,
          tintRgb,
        };
      case "default":
      default:
        return {
          clarity: isDark ? 0.72 : 0.74,
          blurPx: isDark ? 8.5 : 7.5,
          tintAlpha: isDark ? 0.22 : 0.24,
          refractionPx: isDark ? 15.5 : 14.5,
          bezelWidthPx: 24,
          chromaticAberrationPx: isDark ? 1.45 : 1.25,
          saturationBoost: isDark ? 1.26 : 1.24,
          contrastBoost: 1.05,
          vibrancy: isDark ? 0.34 : 0.32,
          rimWidthPx: 1.3,
          rimIntensity: isDark ? 1.1 : 1.05,
          specularIntensity: isDark ? 1.08 : 1.05,
          superellipseExponent: 3.6,
          centerMagnify: isDark ? 0.026 : 0.024,
          fresnelStrength: isDark ? 0.92 : 0.88,
          edgeContrast: isDark ? 0.32 : 0.56,
          innerShadowStrength: isDark ? 0.72 : 0.78,
          tintRgb,
        };
    }
  })();

  if (preset === "lite") return base;

  if (role === "control") {
    return {
      ...base,
      blurPx: Math.max(2.5, base.blurPx * 0.78),
      refractionPx: Math.min(22, base.refractionPx * 1.15),
      bezelWidthPx: base.bezelWidthPx * 0.82,
      centerMagnify: Math.min(0.05, base.centerMagnify * 1.18),
      chromaticAberrationPx: base.chromaticAberrationPx * 0.85,
    };
  }
  if (role === "clearMedia") {
    return {
      ...base,
      clarity: Math.min(0.95, base.clarity + 0.12),
      blurPx: Math.min(10, Math.max(2.5, base.blurPx * 0.62)),
      tintAlpha: Math.max(0.12, base.tintAlpha - 0.06),
      refractionPx: Math.min(21, base.refractionPx * 1.12),
      chromaticAberrationPx: base.chromaticAberrationPx * 0.75,
      rimIntensity: Math.min(1.38, base.rimIntensity * 1.1),
      edgeContrast: Math.min(0.78, base.edgeContrast * 1.15),
    };
  }
  if (role === "primaryCard") {
    return {
      ...base,
      blurPx: Math.min(18, base.blurPx * 1.25),
      tintAlpha: Math.min(0.48, base.tintAlpha + 0.1),
      refractionPx: base.refractionPx * 0.65,
      chromaticAberrationPx: base.chromaticAberrationPx * 0.5,
      specularIntensity: base.specularIntensity * 0.78,
      centerMagnify: base.centerMagnify * 0.45,
    };
  }
  if (role === "softGlass") {
    return {
      ...base,
      blurPx: Math.min(20, base.blurPx * 1.4),
      tintAlpha: Math.min(0.5, base.tintAlpha + 0.12),
      refractionPx: base.refractionPx * 0.55,
      chromaticAberrationPx: base.chromaticAberrationPx * 0.4,
      specularIntensity: base.specularIntensity * 0.7,
      centerMagnify: 0,
    };
  }
  if (role === "overlaySheet") {
    return {
      ...base,
      blurPx: Math.min(20, base.blurPx * 1.55),
      tintAlpha: Math.min(0.46, base.tintAlpha + 0.14),
      refractionPx: base.refractionPx * 0.82,
      chromaticAberrationPx: base.chromaticAberrationPx * 0.65,
      edgeContrast: Math.min(0.75, base.edgeContrast * 1.08),
    };
  }
  return base;
}
