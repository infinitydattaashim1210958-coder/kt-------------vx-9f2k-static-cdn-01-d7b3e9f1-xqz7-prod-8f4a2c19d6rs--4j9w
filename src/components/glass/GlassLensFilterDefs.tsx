import React, { useEffect, useState } from "react";

interface LensMaps {
  chrome: string;
  clear: string;
  sheet: string;
}

/**
 * Detect Chromium engines where `backdrop-filter: url(#svg-filter)` renders live
 * hardware-accelerated displacement refraction. Non-Chromium browsers (Safari,
 * Firefox) keep the calibrated `blur() saturate() contrast()` + optical rim CSS
 * stack without ever dropping backdrop blur.
 */
function supportsChromiumSvgBackdropLens(): boolean {
  if (typeof navigator === "undefined" || typeof document === "undefined") return false;
  const ua = navigator.userAgent;
  const isChromium = /Chrome|Chromium|Edg\//.test(ua) && !/Firefox|FxiOS/.test(ua);
  const isSafariOnly = /Safari/.test(ua) && !/Chrome|Chromium|Edg\//.test(ua);
  return isChromium && !isSafariOnly;
}

/**
 * Generates a real procedural SDF squircle meniscus displacement map encoded
 * in RGB (R = X displacement slope, G = Y displacement slope, 128 = neutral center).
 * Follows the same circleMap(x) = 1 - sqrt(1 - x^2) curved-edge refraction profile
 * as liquid_glass.agsl so Chromium renders genuine live DOM backdrop lensing.
 */
function buildMeniscusDisplacementMap(
  width: number,
  height: number,
  cornerRadius: number,
  bezelWidth: number,
  centerMagnify: number
): string {
  if (typeof document === "undefined") return "";
  const canvas = document.createElement("canvas");
  canvas.width = width;
  canvas.height = height;
  const ctx = canvas.getContext("2d");
  if (!ctx) return "";

  const img = ctx.createImageData(width, height);
  const data = img.data;
  const hw = width * 0.5;
  const hh = height * 0.5;
  const r = Math.min(cornerRadius, hw - 2, hh - 2);
  const invMaxSpan = 1 / Math.max(hw, hh);

  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      const px = x + 0.5 - hw;
      const py = y + 0.5 - hh;

      const qx = Math.abs(px) - (hw - r);
      const qy = Math.abs(py) - (hh - r);
      const mx = Math.max(qx, 0);
      const my = Math.max(qy, 0);
      const outside = Math.hypot(mx, my);
      const inside = Math.min(Math.max(qx, qy), 0);
      const d = outside + inside - r;

      let dispX = 0;
      let dispY = 0;

      if (d < 0) {
        let nx = 0;
        let ny = 0;
        if (outside > 0.001) {
          nx = (mx / outside) * Math.sign(px);
          ny = (my / outside) * Math.sign(py);
        } else if (qx > qy) {
          nx = Math.sign(px);
        } else {
          ny = Math.sign(py);
        }

        const edgeT = Math.max(0, Math.min(1, 1 + d / bezelWidth));
        const circleSlope = 1 - Math.sqrt(Math.max(0, 1 - edgeT * edgeT));
        const bezelPull = circleSlope * 0.88 + edgeT * edgeT * 0.12;

        const magX = px * invMaxSpan * centerMagnify;
        const magY = py * invMaxSpan * centerMagnify;

        dispX = -nx * bezelPull - magX;
        dispY = -ny * bezelPull - magY;
      }

      const idx = (y * width + x) * 4;
      data[idx] = Math.max(0, Math.min(255, Math.round(128 + dispX * 124)));
      data[idx + 1] = Math.max(0, Math.min(255, Math.round(128 + dispY * 124)));
      data[idx + 2] = 128;
      data[idx + 3] = 255;
    }
  }

  ctx.putImageData(img, 0, 0);
  return canvas.toDataURL("image/png");
}

/**
 * Hidden SVG filter definitions providing live curved-edge DOM refraction
 * (`backdrop-filter: url(#sw-lg-lens-chrome)`) in Chromium browsers.
 */
export const GlassLensFilterDefs: React.FC<{ enabled: boolean }> = ({ enabled }) => {
  const [maps, setMaps] = useState<LensMaps | null>(null);

  useEffect(() => {
    const supported = supportsChromiumSvgBackdropLens();
    document.documentElement.setAttribute(
      "data-lg-svg-lens",
      enabled && supported ? "on" : "off"
    );
    if (!enabled || !supported || maps) return;
    setMaps({
      chrome: buildMeniscusDisplacementMap(256, 96, 40, 26, 0.22),
      clear: buildMeniscusDisplacementMap(256, 96, 38, 22, 0.18),
      sheet: buildMeniscusDisplacementMap(192, 256, 30, 26, 0.12),
    });
    return () => {
      document.documentElement.setAttribute("data-lg-svg-lens", "off");
    };
  }, [enabled, maps]);

  if (!enabled || !maps) return null;

  return (
    <svg
      width="0"
      height="0"
      aria-hidden="true"
      focusable="false"
      className="pointer-events-none fixed left-0 top-0 overflow-hidden"
    >
      <defs>
        <filter id="sw-lg-lens-chrome" x="-8%" y="-8%" width="116%" height="116%" colorInterpolationFilters="sRGB">
          <feImage href={maps.chrome} x="0%" y="0%" width="100%" height="100%" preserveAspectRatio="none" result="dispMap" />
          <feDisplacementMap in="SourceGraphic" in2="dispMap" scale="24" xChannelSelector="R" yChannelSelector="G" result="lensed" />
          <feGaussianBlur in="lensed" stdDeviation="0.4" />
        </filter>

        <filter id="sw-lg-lens-clear" x="-8%" y="-8%" width="116%" height="116%" colorInterpolationFilters="sRGB">
          <feImage href={maps.clear} x="0%" y="0%" width="100%" height="100%" preserveAspectRatio="none" result="dispMap" />
          <feDisplacementMap in="SourceGraphic" in2="dispMap" scale="20" xChannelSelector="R" yChannelSelector="G" />
        </filter>

        <filter id="sw-lg-lens-sheet" x="-6%" y="-6%" width="112%" height="112%" colorInterpolationFilters="sRGB">
          <feImage href={maps.sheet} x="0%" y="0%" width="100%" height="100%" preserveAspectRatio="none" result="dispMap" />
          <feDisplacementMap in="SourceGraphic" in2="dispMap" scale="16" xChannelSelector="R" yChannelSelector="G" />
        </filter>
      </defs>
    </svg>
  );
};
