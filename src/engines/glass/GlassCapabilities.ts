export type GlassBackendKind = "webgpu" | "webgl2" | "css";

export interface GlassCapabilities {
  backend: GlassBackendKind;
  hasWebGPU: boolean;
  hasWebGL2: boolean;
  reducedMotion: boolean;
  dpr: number;
  summary: string;
}

type MaybeGpuNavigator = {
  gpu?: {
    requestAdapter: () => Promise<unknown | null>;
  };
};

let cachedCaps: GlassCapabilities | null = null;

/**
 * Synchronous capability check for initial render (WebGL2 + reduced motion + DPR).
 * WebGPU adapter probing is completed asynchronously via [detectGlassCapabilitiesAsync].
 */
export function getGlassCapabilities(): GlassCapabilities {
  if (cachedCaps) return cachedCaps;
  if (typeof window === "undefined") {
    return {
      backend: "css",
      hasWebGPU: false,
      hasWebGL2: false,
      reducedMotion: false,
      dpr: 1,
      summary: "CSS Backdrop Fallback",
    };
  }

  const reducedMotion =
    window.matchMedia?.("(prefers-reduced-motion: reduce)")?.matches ?? false;
  const hasWebGPU = Boolean((navigator as unknown as MaybeGpuNavigator).gpu);

  let hasWebGL2 = false;
  try {
    const probe = document.createElement("canvas");
    const gl = probe.getContext("webgl2", {
      alpha: true,
      antialias: false,
      depth: false,
      stencil: false,
      powerPreference: "low-power",
    });
    hasWebGL2 = Boolean(gl);
    gl?.getExtension("WEBGL_lose_context")?.loseContext();
  } catch {
    hasWebGL2 = false;
  }

  const backend: GlassBackendKind = hasWebGPU
    ? "webgpu"
    : hasWebGL2
      ? "webgl2"
      : "css";

  const dpr = Math.min(window.devicePixelRatio || 1, 2);

  cachedCaps = {
    backend,
    hasWebGPU,
    hasWebGL2,
    reducedMotion,
    dpr,
    summary:
      backend === "webgpu"
        ? "WebGPU + WebGL2 Ready"
        : backend === "webgl2"
          ? "WebGL2 Optical Shader"
          : "CSS Backdrop Fallback",
  };
  return cachedCaps;
}

export async function detectGlassCapabilitiesAsync(): Promise<GlassCapabilities> {
  const base = getGlassCapabilities();
  if (!base.hasWebGPU || typeof navigator === "undefined") return base;

  try {
    const adapter = await (navigator as unknown as MaybeGpuNavigator).gpu?.requestAdapter();
    if (!adapter) {
      cachedCaps = {
        ...base,
        hasWebGPU: false,
        backend: base.hasWebGL2 ? "webgl2" : "css",
        summary: base.hasWebGL2 ? "WebGL2 Optical Shader" : "CSS Backdrop Fallback",
      };
    }
  } catch {
    cachedCaps = {
      ...base,
      hasWebGPU: false,
      backend: base.hasWebGL2 ? "webgl2" : "css",
      summary: base.hasWebGL2 ? "WebGL2 Optical Shader" : "CSS Backdrop Fallback",
    };
  }
  return cachedCaps!;
}
