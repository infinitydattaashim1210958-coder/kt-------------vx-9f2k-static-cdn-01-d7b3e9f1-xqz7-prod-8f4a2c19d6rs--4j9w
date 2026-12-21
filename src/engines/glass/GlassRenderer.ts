import type { AppTheme, GlassPreset } from "../../types/workspace";
import { getGlassCapabilities, type GlassBackendKind } from "./GlassCapabilities";
import { resolveGlassMaterial } from "./GlassMaterial";
import { GLASS_FRAG_GLSL, GLASS_VERT_GLSL, GLASS_WGSL } from "./GlassShaders";

export interface GlassRendererState {
  theme: AppTheme;
  preset: GlassPreset;
}

interface MinimalGpuDevice {
  createShaderModule: (desc: { code: string }) => unknown;
  createBuffer: (desc: { size: number; usage: number }) => MinimalGpuBuffer;
  createRenderPipeline: (desc: unknown) => MinimalGpuPipeline;
  createBindGroup: (desc: unknown) => unknown;
  createCommandEncoder: () => MinimalGpuCommandEncoder;
  queue: {
    writeBuffer: (buf: MinimalGpuBuffer, offset: number, data: ArrayBufferView) => void;
    submit: (cmds: unknown[]) => void;
  };
  destroy: () => void;
}
interface MinimalGpuBuffer {
  destroy: () => void;
}
interface MinimalGpuPipeline {
  getBindGroupLayout: (idx: number) => unknown;
}
interface MinimalGpuCommandEncoder {
  beginRenderPass: (desc: unknown) => {
    setPipeline: (p: MinimalGpuPipeline) => void;
    setBindGroup: (idx: number, bg: unknown) => void;
    draw: (verts: number) => void;
    end: () => void;
  };
  finish: () => unknown;
}
interface MinimalGpuContext {
  configure: (desc: unknown) => void;
  getCurrentTexture: () => { createView: () => unknown };
}

/**
 * Shared single-context Liquid Glass GPU renderer.
 * - Uses WebGL2 GLSL ES 3.00 (primary for full multi-rect SDF optics across browsers)
 *   with automatic WebGPU WGSL ambient path when WebGL2 is unavailable.
 * - Handles context loss/restore, ResizeObserver, pointer-reactive glare, and clean disposal.
 * - Never blocks pointer events or DOM interactions.
 */
export class GlassRenderer {
  private canvas: HTMLCanvasElement;
  private state: GlassRendererState;
  private activeBackend: GlassBackendKind = "css";

  private gl: WebGL2RenderingContext | null = null;
  private program: WebGLProgram | null = null;
  private vao: WebGLVertexArrayObject | null = null;
  private uniforms: Record<string, WebGLUniformLocation | null> = {};

  private gpuDevice: MinimalGpuDevice | null = null;
  private gpuCtx: MinimalGpuContext | null = null;
  private gpuPipeline: MinimalGpuPipeline | null = null;
  private gpuUniformBuffer: MinimalGpuBuffer | null = null;
  private gpuBindGroup: unknown = null;

  private rafId = 0;
  private destroyed = false;
  private contextLost = false;
  private startMs = performance.now();
  private pointerX = 0.25;
  private pointerY = 0.15;
  private widthCss = 1;
  private heightCss = 1;
  private rectData = new Float32Array(24);
  private radiiData = new Float32Array(6);
  private resizeObserver: ResizeObserver | null = null;

  constructor(canvas: HTMLCanvasElement, initial: GlassRendererState) {
    this.canvas = canvas;
    this.state = initial;
    this.bindEvents();
    this.resize();
    this.initBackend();
    this.scheduleFrame();
  }

  public getBackend(): GlassBackendKind {
    return this.activeBackend;
  }

  public updateState(next: GlassRendererState) {
    this.state = next;
  }

  private bindEvents() {
    window.addEventListener("pointermove", this.handlePointerMove, { passive: true });
    this.canvas.addEventListener("webglcontextlost", this.handleContextLost, false);
    this.canvas.addEventListener("webglcontextrestored", this.handleContextRestored, false);

    if (typeof ResizeObserver !== "undefined") {
      this.resizeObserver = new ResizeObserver(() => this.resize());
      this.resizeObserver.observe(this.canvas);
    }
    window.addEventListener("resize", this.resize, { passive: true });
  }

  private handlePointerMove = (e: PointerEvent) => {
    const w = Math.max(window.innerWidth, 1);
    const h = Math.max(window.innerHeight, 1);
    this.pointerX = e.clientX / w;
    this.pointerY = e.clientY / h;
  };

  private handleContextLost = (e: Event) => {
    e.preventDefault();
    this.contextLost = true;
    this.activeBackend = "css";
  };

  private handleContextRestored = () => {
    this.contextLost = false;
    this.initWebGL2();
  };

  private resize = () => {
    const caps = getGlassCapabilities();
    const w = Math.max(window.innerWidth, 1);
    const h = Math.max(window.innerHeight, 1);
    this.widthCss = w;
    this.heightCss = h;
    const targetW = Math.floor(w * caps.dpr);
    const targetH = Math.floor(h * caps.dpr);
    if (this.canvas.width !== targetW || this.canvas.height !== targetH) {
      this.canvas.width = targetW;
      this.canvas.height = targetH;
    }
    if (this.gl) {
      this.gl.viewport(0, 0, targetW, targetH);
    }
  };

  private initBackend() {
    if (this.initWebGL2()) {
      this.activeBackend = "webgl2";
      return;
    }
    void this.initWebGPU();
  }

  private initWebGL2(): boolean {
    try {
      const gl = this.canvas.getContext("webgl2", {
        alpha: true,
        antialias: false,
        depth: false,
        stencil: false,
        premultipliedAlpha: true,
        powerPreference: "low-power",
      });
      if (!gl) return false;

      const vs = this.compileShader(gl, gl.VERTEX_SHADER, GLASS_VERT_GLSL);
      const fs = this.compileShader(gl, gl.FRAGMENT_SHADER, GLASS_FRAG_GLSL);
      if (!vs || !fs) return false;

      const program = gl.createProgram();
      if (!program) return false;
      gl.attachShader(program, vs);
      gl.attachShader(program, fs);
      gl.linkProgram(program);
      gl.deleteShader(vs);
      gl.deleteShader(fs);

      if (!gl.getProgramParameter(program, gl.LINK_STATUS)) {
        gl.deleteProgram(program);
        return false;
      }

      this.gl = gl;
      this.program = program;
      this.vao = gl.createVertexArray();

      const names = [
        "uResolution",
        "uTime",
        "uPointer",
        "uIsDark",
        "uClarity",
        "uRefraction",
        "uBezelWidth",
        "uChroma",
        "uRimIntensity",
        "uSpecIntensity",
        "uSuperExp",
        "uVibrancy",
        "uSaturation",
        "uTintColor",
        "uRectCount",
        "uRects",
        "uRadii",
      ];
      for (const n of names) {
        this.uniforms[n] = gl.getUniformLocation(program, n);
      }

      gl.disable(gl.DEPTH_TEST);
      gl.enable(gl.BLEND);
      gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
      return true;
    } catch {
      return false;
    }
  }

  private compileShader(
    gl: WebGL2RenderingContext,
    type: number,
    src: string
  ): WebGLShader | null {
    const shader = gl.createShader(type);
    if (!shader) return null;
    gl.shaderSource(shader, src);
    gl.compileShader(shader);
    if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS)) {
      gl.deleteShader(shader);
      return null;
    }
    return shader;
  }

  private async initWebGPU() {
    try {
      const gpu = (navigator as unknown as {
        gpu?: {
          requestAdapter: () => Promise<{ requestDevice: () => Promise<MinimalGpuDevice> } | null>;
          getPreferredCanvasFormat: () => string;
        };
      }).gpu;
      if (!gpu || this.destroyed) return;
      const adapter = await gpu.requestAdapter();
      if (!adapter || this.destroyed) return;
      const device = await adapter.requestDevice();
      const ctx = this.canvas.getContext("webgpu") as unknown as MinimalGpuContext | null;
      if (!ctx || this.destroyed) {
        device.destroy();
        return;
      }

      const format = gpu.getPreferredCanvasFormat();
      ctx.configure({
        device,
        format,
        alphaMode: "premultiplied",
      });

      const module = device.createShaderModule({ code: GLASS_WGSL });
      const pipeline = device.createRenderPipeline({
        layout: "auto",
        vertex: { module, entryPoint: "vs_main" },
        fragment: {
          module,
          entryPoint: "fs_main",
          targets: [{ format }],
        },
        primitive: { topology: "triangle-list" },
      });

      // 12 f32s = 48 bytes
      const buffer = device.createBuffer({
        size: 48,
        usage: 0x0040 | 0x0008, // UNIFORM | COPY_DST
      });
      const bindGroup = device.createBindGroup({
        layout: pipeline.getBindGroupLayout(0),
        entries: [{ binding: 0, resource: { buffer } }],
      });

      this.gpuDevice = device;
      this.gpuCtx = ctx;
      this.gpuPipeline = pipeline;
      this.gpuUniformBuffer = buffer;
      this.gpuBindGroup = bindGroup;
      this.activeBackend = "webgpu";
    } catch {
      this.activeBackend = "css";
    }
  }

  private collectSurfaceRects(): number {
    const nodes = document.querySelectorAll<HTMLElement>("[data-lg-surface='true']");
    let count = 0;
    for (let i = 0; i < nodes.length && count < 6; i++) {
      const el = nodes[i];
      const rect = el.getBoundingClientRect();
      if (rect.width < 24 || rect.height < 18) continue;
      if (rect.bottom < 0 || rect.top > this.heightCss) continue;
      const cx = rect.left + rect.width * 0.5;
      const cy = rect.top + rect.height * 0.5;
      const hw = rect.width * 0.5;
      const hh = rect.height * 0.5;
      const parsedRad = parseFloat(el.dataset.lgRadius || "22");
      this.rectData[count * 4 + 0] = cx;
      this.rectData[count * 4 + 1] = cy;
      this.rectData[count * 4 + 2] = hw;
      this.rectData[count * 4 + 3] = hh;
      this.radiiData[count] = Number.isFinite(parsedRad) ? parsedRad : 22;
      count++;
    }
    return count;
  }

  private renderFrame = () => {
    if (this.destroyed) return;
    const caps = getGlassCapabilities();
    const elapsedSec = caps.reducedMotion
      ? 0
      : (performance.now() - this.startMs) * 0.001;

    if (!this.contextLost && this.state.preset !== "lite") {
      if (this.gl && this.program && this.activeBackend === "webgl2") {
        this.drawWebGL2(elapsedSec);
      } else if (
        this.gpuDevice &&
        this.gpuCtx &&
        this.gpuPipeline &&
        this.gpuUniformBuffer &&
        this.activeBackend === "webgpu"
      ) {
        this.drawWebGPU(elapsedSec);
      }
    }

    this.scheduleFrame();
  };

  private drawWebGL2(elapsedSec: number) {
    const gl = this.gl!;
    const program = this.program!;
    const mat = resolveGlassMaterial(this.state.preset, this.state.theme, "chromeBar");
    const rectCount = this.collectSurfaceRects();

    gl.clearColor(0, 0, 0, 0);
    gl.clear(gl.COLOR_BUFFER_BIT);
    gl.useProgram(program);
    gl.bindVertexArray(this.vao);

    gl.uniform2f(this.uniforms.uResolution, this.widthCss, this.heightCss);
    gl.uniform1f(this.uniforms.uTime, elapsedSec);
    gl.uniform2f(this.uniforms.uPointer, this.pointerX, this.pointerY);
    gl.uniform1f(this.uniforms.uIsDark, this.state.theme === "dark" ? 1.0 : 0.0);
    gl.uniform1f(this.uniforms.uClarity, mat.clarity);
    gl.uniform1f(this.uniforms.uRefraction, mat.refractionPx);
    gl.uniform1f(this.uniforms.uBezelWidth, mat.bezelWidthPx);
    gl.uniform1f(this.uniforms.uChroma, mat.chromaticAberrationPx);
    gl.uniform1f(this.uniforms.uRimIntensity, mat.rimIntensity);
    gl.uniform1f(this.uniforms.uSpecIntensity, mat.specularIntensity);
    gl.uniform1f(this.uniforms.uSuperExp, mat.superellipseExponent);
    gl.uniform1f(this.uniforms.uVibrancy, mat.vibrancy);
    gl.uniform1f(this.uniforms.uSaturation, mat.saturationBoost);
    gl.uniform3f(this.uniforms.uTintColor, mat.tintRgb[0], mat.tintRgb[1], mat.tintRgb[2]);
    gl.uniform1i(this.uniforms.uRectCount, rectCount);
    gl.uniform4fv(this.uniforms.uRects, this.rectData);
    gl.uniform1fv(this.uniforms.uRadii, this.radiiData);

    gl.drawArrays(gl.TRIANGLES, 0, 3);
    gl.bindVertexArray(null);
  }

  private drawWebGPU(elapsedSec: number) {
    const mat = resolveGlassMaterial(this.state.preset, this.state.theme, "chromeBar");
    const params = new Float32Array([
      this.widthCss,
      this.heightCss,
      this.pointerX,
      this.pointerY,
      elapsedSec,
      this.state.theme === "dark" ? 1.0 : 0.0,
      mat.clarity,
      mat.rimIntensity,
      mat.specularIntensity,
      mat.vibrancy,
      0,
      0,
    ]);
    this.gpuDevice!.queue.writeBuffer(this.gpuUniformBuffer!, 0, params);
    const encoder = this.gpuDevice!.createCommandEncoder();
    const view = this.gpuCtx!.getCurrentTexture().createView();
    const pass = encoder.beginRenderPass({
      colorAttachments: [
        {
          view,
          clearValue: { r: 0, g: 0, b: 0, a: 0 },
          loadOp: "clear",
          storeOp: "store",
        },
      ],
    });
    pass.setPipeline(this.gpuPipeline!);
    pass.setBindGroup(0, this.gpuBindGroup!);
    pass.draw(3);
    pass.end();
    this.gpuDevice!.queue.submit([encoder.finish()]);
  }

  private scheduleFrame() {
    if (this.destroyed) return;
    this.rafId = window.requestAnimationFrame(this.renderFrame);
  }

  public destroy() {
    this.destroyed = true;
    if (this.rafId) window.cancelAnimationFrame(this.rafId);
    window.removeEventListener("pointermove", this.handlePointerMove);
    window.removeEventListener("resize", this.resize);
    this.canvas.removeEventListener("webglcontextlost", this.handleContextLost);
    this.canvas.removeEventListener("webglcontextrestored", this.handleContextRestored);
    this.resizeObserver?.disconnect();
    if (this.gl) {
      if (this.program) this.gl.deleteProgram(this.program);
      if (this.vao) this.gl.deleteVertexArray(this.vao);
      this.gl.getExtension("WEBGL_lose_context")?.loseContext();
      this.gl = null;
    }
    this.gpuUniformBuffer?.destroy();
    this.gpuDevice?.destroy();
    this.gpuDevice = null;
  }
}
