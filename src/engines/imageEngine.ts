export interface ImageTransformOptions {
  rotateDeg?: 0 | 90 | 180 | 270;
  flipH?: boolean;
  flipV?: boolean;
  grayscale?: boolean;
  blackAndWhite?: boolean; // high-contrast document scan threshold
  brightness?: number; // -100..100
  contrast?: number; // -100..100
  maxWidth?: number; // optional resize width
  format?: "image/jpeg" | "image/png" | "image/webp";
  quality?: number; // 0.1..1
}

export async function processImageBlob(
  blob: Blob,
  opts: ImageTransformOptions
): Promise<{ blob: Blob; width: number; height: number; dataUrl: string }> {
  const bmp = await createImageBitmap(blob);
  const rot = opts.rotateDeg ?? 0;
  const swap = rot === 90 || rot === 270;
  let w = swap ? bmp.height : bmp.width;
  let h = swap ? bmp.width : bmp.height;

  if (opts.maxWidth && opts.maxWidth > 0 && w > opts.maxWidth) {
    const scale = opts.maxWidth / w;
    w = Math.max(1, Math.round(w * scale));
    h = Math.max(1, Math.round(h * scale));
  }

  const canvas = document.createElement("canvas");
  canvas.width = w;
  canvas.height = h;
  const ctx = canvas.getContext("2d");
  if (!ctx) {
    bmp.close();
    throw new Error("Canvas context unavailable.");
  }

  if (opts.format === "image/jpeg") {
    ctx.fillStyle = "#FFFFFF";
    ctx.fillRect(0, 0, w, h);
  }

  ctx.save();
  ctx.translate(w / 2, h / 2);
  ctx.rotate((rot * Math.PI) / 180);
  ctx.scale(opts.flipH ? -1 : 1, opts.flipV ? -1 : 1);
  const dw = swap ? h : w;
  const dh = swap ? w : h;
  ctx.drawImage(bmp, -dw / 2, -dh / 2, dw, dh);
  ctx.restore();
  bmp.close();

  const bAdj = (opts.brightness ?? 0) * 2.55;
  const cVal = opts.contrast ?? 0;
  const cFactor = (259 * (cVal + 255)) / (255 * (259 - cVal));

  if (opts.grayscale || opts.blackAndWhite || bAdj !== 0 || cVal !== 0) {
    const img = ctx.getImageData(0, 0, w, h);
    const d = img.data;
    for (let i = 0; i < d.length; i += 4) {
      let r = cFactor * (d[i] + bAdj - 128) + 128;
      let g = cFactor * (d[i + 1] + bAdj - 128) + 128;
      let b = cFactor * (d[i + 2] + bAdj - 128) + 128;
      if (opts.grayscale || opts.blackAndWhite) {
        let gray = 0.299 * r + 0.587 * g + 0.114 * b;
        if (opts.blackAndWhite) gray = gray > 152 ? 255 : 0;
        r = gray;
        g = gray;
        b = gray;
      }
      d[i] = Math.min(255, Math.max(0, r));
      d[i + 1] = Math.min(255, Math.max(0, g));
      d[i + 2] = Math.min(255, Math.max(0, b));
    }
    ctx.putImageData(img, 0, 0);
  }

  const fmt = opts.format ?? "image/jpeg";
  const quality = Math.min(1, Math.max(0.1, opts.quality ?? 0.86));
  const outBlob = await new Promise<Blob>((resolve, reject) =>
    canvas.toBlob((res) => (res ? resolve(res) : reject(new Error("Image encode failed"))), fmt, quality)
  );
  const dataUrl = canvas.toDataURL(fmt, quality);
  return { blob: outBlob, width: w, height: h, dataUrl };
}
