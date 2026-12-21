/**
 * Optical Liquid Glass shaders for WebGL2 (GLSL ES 3.00) and WebGPU (WGSL).
 *
 * Implements:
 * - Warm editorial (light) & obsidian terracotta/gold (dark) ambient light field
 * - Superellipse / rounded-rectangle SDF optical glass panels (up to 6 live chrome rects)
 * - circleMap() curved-edge meniscus refraction profile
 * - Edge-only chromatic dispersion (keeping text & interior regions crisp)
 * - Rec.709 color controls & vibrancy
 * - Dynamic Fresnel rim & pointer-reactive specular glare
 */

export const GLASS_VERT_GLSL = `#version 300 es
precision highp float;
const vec2 POS[3] = vec2[3](
  vec2(-1.0, -1.0),
  vec2( 3.0, -1.0),
  vec2(-1.0,  3.0)
);
out vec2 vUv;
void main() {
  vec2 p = POS[gl_VertexID];
  vUv = p * 0.5 + 0.5;
  gl_Position = vec4(p, 0.0, 1.0);
}
`;

export const GLASS_FRAG_GLSL = `#version 300 es
precision highp float;

in vec2 vUv;
out vec4 outColor;

uniform vec2 uResolution;
uniform float uTime;
uniform vec2 uPointer;       // normalized [0..1]
uniform float uIsDark;       // 0.0 = light, 1.0 = dark
uniform float uClarity;
uniform float uRefraction;   // px
uniform float uBezelWidth;   // px
uniform float uChroma;       // px
uniform float uRimIntensity;
uniform float uSpecIntensity;
uniform float uSuperExp;
uniform float uVibrancy;
uniform float uSaturation;
uniform vec3 uTintColor;

// Up to 6 live glass chrome rectangles: (cx, cy, halfW, halfH) in CSS px (y-down)
uniform int uRectCount;
uniform vec4 uRects[6];
uniform float uRadii[6];

float circleMap(float x) {
  float c = clamp(x, 0.0, 1.0);
  return 1.0 - sqrt(max(1.0 - c * c, 0.0));
}

float sdSuperBox(vec2 p, vec2 b, float r, float nExp) {
  vec2 q = abs(p) - b + r;
  vec2 qPos = max(q, 0.0);
  float cornerDist;
  if (nExp <= 2.05) {
    cornerDist = length(qPos);
  } else {
    float pNorm = pow(pow(max(qPos.x, 1e-5), nExp) + pow(max(qPos.y, 1e-5), nExp), 1.0 / nExp);
    cornerDist = mix(length(qPos), pNorm, 0.55);
  }
  return min(max(q.x, q.y), 0.0) + cornerDist - r;
}

vec3 sampleAmbientField(vec2 uv) {
  float t = uTime * 0.16;
  vec2 aspect = vec2(uResolution.x / max(uResolution.y, 1.0), 1.0);
  vec2 p = uv * aspect;

  // Gentle drifting ambient light orbs matching Swadhyay's warm saffron/gold editorial palette
  vec2 c1 = vec2(0.18 + 0.07 * sin(t), 0.16 + 0.05 * cos(t * 0.8)) * aspect;
  vec2 c2 = vec2(0.84 + 0.06 * cos(t * 0.7), 0.28 + 0.08 * sin(t * 0.9)) * aspect;
  vec2 c3 = vec2(0.52 + 0.08 * sin(t * 0.6 + 1.4), 0.88 + 0.05 * cos(t * 0.5)) * aspect;

  float o1 = exp(-dot(p - c1, p - c1) * 4.2);
  float o2 = exp(-dot(p - c2, p - c2) * 3.8);
  float o3 = exp(-dot(p - c3, p - c3) * 4.6);

  if (uIsDark > 0.5) {
    vec3 base = vec3(0.071, 0.067, 0.063);
    vec3 col = base;
    col += vec3(0.32, 0.15, 0.07) * o1 * 0.42;
    col += vec3(0.28, 0.21, 0.09) * o2 * 0.36;
    col += vec3(0.12, 0.16, 0.20) * o3 * 0.30;
    return col;
  } else {
    vec3 base = vec3(0.980, 0.973, 0.953);
    vec3 col = base;
    col = mix(col, vec3(0.94, 0.84, 0.75), o1 * 0.32);
    col = mix(col, vec3(0.95, 0.89, 0.76), o2 * 0.28);
    col = mix(col, vec3(0.88, 0.90, 0.86), o3 * 0.24);
    return col;
  }
}

vec3 applyVibrancy(vec3 c) {
  float luma = dot(c, vec3(0.2126, 0.7152, 0.0722));
  float chroma = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));
  float sat = max(uSaturation + uVibrancy * (1.0 - chroma), 0.0);
  return clamp(mix(vec3(luma), c, sat), 0.0, 1.0);
}

void main() {
  vec2 px = vec2(vUv.x * uResolution.x, (1.0 - vUv.y) * uResolution.y);
  vec2 ambientUv = px / max(uResolution, vec2(1.0));

  // Subtle ambient background glow layer (non-obstructive, editorial warmth)
  vec3 field = sampleAmbientField(ambientUv);
  float glowAlpha = uIsDark > 0.5 ? 0.26 : 0.22;

  vec3 finalRgb = field;
  float finalAlpha = glowAlpha;

  // Directional pointer-reactive light vector
  vec2 lightPos = uPointer * uResolution;
  vec2 globalLight = normalize(vec2(-0.42, -0.90));

  // Evaluate active glass chrome surfaces for Fresnel rim, meniscus refraction & caustic glint
  for (int i = 0; i < 6; i++) {
    if (i >= uRectCount) break;
    vec4 rct = uRects[i];
    vec2 center = rct.xy;
    vec2 halfSize = max(rct.zw, vec2(2.0));
    float rad = clamp(uRadii[i], 2.0, min(halfSize.x, halfSize.y));
    vec2 localP = px - center;
    float d = sdSuperBox(localP, halfSize, rad, uSuperExp);

    float mask = 1.0 - smoothstep(-0.75, 0.75, d);
    if (mask > 0.002) {
      float eps = 1.0;
      float dx = sdSuperBox(localP + vec2(eps, 0.0), halfSize, rad, uSuperExp)
               - sdSuperBox(localP - vec2(eps, 0.0), halfSize, rad, uSuperExp);
      float dy = sdSuperBox(localP + vec2(0.0, eps), halfSize, rad, uSuperExp)
               - sdSuperBox(localP - vec2(0.0, eps), halfSize, rad, uSuperExp);
      vec2 grad = vec2(dx, dy);
      vec2 n = length(grad) > 1e-4 ? normalize(grad) : vec2(0.0, -1.0);

      float safeBezel = max(uBezelWidth, 1.0);
      float edgeT = clamp(1.0 + d / safeBezel, 0.0, 1.0);
      float lens = mix(edgeT * edgeT * (3.0 - 2.0 * edgeT), circleMap(edgeT), 0.72);

      // Refract ambient light field with localized edge-only chromatic split
      vec2 refractOffset = (-n * uRefraction * lens) / max(uResolution, vec2(1.0));
      vec3 refracted;
      if (edgeT > 0.06 && uChroma > 0.02) {
        vec2 ch = (n * uChroma * lens) / max(uResolution, vec2(1.0));
        refracted = vec3(
          sampleAmbientField(ambientUv + refractOffset + ch).r,
          sampleAmbientField(ambientUv + refractOffset).g,
          sampleAmbientField(ambientUv + refractOffset - ch).b
        );
      } else {
        refracted = sampleAmbientField(ambientUv + refractOffset);
      }
      refracted = applyVibrancy(refracted);

      vec2 toLight = lightPos - px;
      vec2 localLight = length(toLight) > 8.0 ? normalize(mix(globalLight, normalize(toLight), 0.45)) : globalLight;

      // Specular rim & caustic sheen along bezel
      float rimBand = 1.0 - smoothstep(0.0, 2.2, abs(d + 0.9));
      float primarySpec = pow(clamp(dot(n, localLight), 0.0, 1.0), 2.4);
      float bounceSpec = pow(clamp(dot(n, -localLight), 0.0, 1.0), 3.6) * 0.42;
      float caustic = (1.0 - smoothstep(0.0, safeBezel * 0.55, abs(d + safeBezel * 0.25)))
                    * clamp(dot(n, -localLight), 0.0, 1.0) * 0.14 * uSpecIntensity;

      // Subtle pointer glare highlight inside the glass slab
      float pDist = length(px - lightPos) / max(max(halfSize.x, halfSize.y) * 1.15, 60.0);
      float glare = exp(-pDist * pDist * 3.5) * 0.12 * uSpecIntensity;

      vec3 glassCol = mix(refracted, uTintColor, 0.22 * (1.0 - 0.35 * uClarity));
      float edgeGlow = rimBand * (0.20 + primarySpec * 0.85 + bounceSpec) * uRimIntensity;
      glassCol += vec3(edgeGlow * (uIsDark > 0.5 ? 0.52 : 0.72) + caustic + glare);

      // Output strictly optical edge/sheen composite so DOM text above stays 100% legible
      float slabAlpha = mask * (0.06 + rimBand * 0.46 + caustic * 0.85 + glare * 0.55);
      finalRgb = mix(finalRgb, clamp(glassCol, 0.0, 1.0), mask * clamp(slabAlpha * 1.6, 0.0, 0.78));
      finalAlpha = max(finalAlpha, slabAlpha * 0.82);
    }
  }

  finalAlpha = clamp(finalAlpha, 0.0, 0.72);
  outColor = vec4(finalRgb * finalAlpha, finalAlpha);
}
`;

export const GLASS_WGSL = /* wgsl */ `
struct Params {
  resolution: vec2<f32>,
  pointer: vec2<f32>,
  time: f32,
  isDark: f32,
  clarity: f32,
  rimIntensity: f32,
  specIntensity: f32,
  vibrancy: f32,
  _pad0: f32,
  _pad1: f32,
};

@group(0) @binding(0) var<uniform> u: Params;

struct VsOut {
  @builtin(position) pos: vec4<f32>,
  @location(0) uv: vec2<f32>,
};

@vertex
fn vs_main(@builtin(vertex_index) idx: u32) -> VsOut {
  var positions = array<vec2<f32>, 3>(
    vec2<f32>(-1.0, -1.0),
    vec2<f32>( 3.0, -1.0),
    vec2<f32>(-1.0,  3.0)
  );
  let p = positions[idx];
  var out: VsOut;
  out.pos = vec4<f32>(p, 0.0, 1.0);
  out.uv = p * 0.5 + 0.5;
  return out;
}

fn circleMap(x: f32) -> f32 {
  let c = clamp(x, 0.0, 1.0);
  return 1.0 - sqrt(max(1.0 - c * c, 0.0));
}

@fragment
fn fs_main(in: VsOut) -> @location(0) vec4<f32> {
  let t = u.time * 0.16;
  let aspect = vec2<f32>(u.resolution.x / max(u.resolution.y, 1.0), 1.0);
  let uv = vec2<f32>(in.uv.x, 1.0 - in.uv.y);
  let p = uv * aspect;

  let c1 = vec2<f32>(0.18 + 0.07 * sin(t), 0.16 + 0.05 * cos(t * 0.8)) * aspect;
  let c2 = vec2<f32>(0.84 + 0.06 * cos(t * 0.7), 0.28 + 0.08 * sin(t * 0.9)) * aspect;
  let c3 = vec2<f32>(0.52 + 0.08 * sin(t * 0.6 + 1.4), 0.88 + 0.05 * cos(t * 0.5)) * aspect;

  let o1 = exp(-dot(p - c1, p - c1) * 4.2);
  let o2 = exp(-dot(p - c2, p - c2) * 3.8);
  let o3 = exp(-dot(p - c3, p - c3) * 4.6);

  var col = vec3<f32>(0.980, 0.973, 0.953);
  if (u.isDark > 0.5) {
    col = vec3<f32>(0.071, 0.067, 0.063);
    col += vec3<f32>(0.32, 0.15, 0.07) * o1 * 0.42;
    col += vec3<f32>(0.28, 0.21, 0.09) * o2 * 0.36;
    col += vec3<f32>(0.12, 0.16, 0.20) * o3 * 0.30;
  } else {
    col = mix(col, vec3<f32>(0.94, 0.84, 0.75), o1 * 0.32);
    col = mix(col, vec3<f32>(0.95, 0.89, 0.76), o2 * 0.28);
    col = mix(col, vec3<f32>(0.88, 0.90, 0.86), o3 * 0.24);
  }

  let dPtr = length(uv - u.pointer);
  let glare = circleMap(clamp(1.0 - dPtr * 1.4, 0.0, 1.0)) * 0.08 * u.specIntensity;
  col = clamp(col + vec3<f32>(glare), vec3<f32>(0.0), vec3<f32>(1.0));

  let alpha = select(0.22, 0.26, u.isDark > 0.5);
  return vec4<f32>(col * alpha, alpha);
}
`;
