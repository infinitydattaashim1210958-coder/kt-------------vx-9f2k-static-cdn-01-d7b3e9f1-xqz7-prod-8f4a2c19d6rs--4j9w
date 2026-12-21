import React, { useEffect, useRef } from "react";
import type { AppTheme, GlassPreset } from "../../types/workspace";
import { GlassRenderer } from "../../engines/glass/GlassRenderer";

interface GlassCanvasLayerProps {
  enabled: boolean;
  theme: AppTheme;
  preset: GlassPreset;
}

/**
 * Single shared non-blocking GPU optical glass backdrop layer.
 * Mounted once inside the shell when optical Liquid Glass is enabled.
 * Always pointer-events-none so reading, scrolling, selection, and PDF controls are unaffected.
 */
export const GlassCanvasLayer: React.FC<GlassCanvasLayerProps> = ({
  enabled,
  theme,
  preset,
}) => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const rendererRef = useRef<GlassRenderer | null>(null);

  useEffect(() => {
    if (!enabled || preset === "lite") {
      rendererRef.current?.destroy();
      rendererRef.current = null;
      return;
    }
    const canvas = canvasRef.current;
    if (!canvas) return;
    const renderer = new GlassRenderer(canvas, { theme, preset });
    rendererRef.current = renderer;
    return () => {
      renderer.destroy();
      if (rendererRef.current === renderer) rendererRef.current = null;
    };
  }, [enabled, preset]);

  useEffect(() => {
    rendererRef.current?.updateState({ theme, preset });
  }, [theme, preset]);

  if (!enabled || preset === "lite") return null;

  return (
    <canvas
      ref={canvasRef}
      aria-hidden="true"
      className="pointer-events-none fixed inset-0 z-0 h-full w-full"
    />
  );
};
