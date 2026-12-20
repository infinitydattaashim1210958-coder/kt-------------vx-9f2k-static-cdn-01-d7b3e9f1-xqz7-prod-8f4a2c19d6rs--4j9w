import { PDFDocument, rgb } from "pdf-lib";
import { createZip } from "./archiveEngine";
import {
  addPageNumbersToPdf,
  addWatermarkToPdf,
  compressPdf,
  exportPdfToImagesZip,
  extractPdfAllText,
  openPdfJsDocument,
  reversePdfPages,
  rotateAllPages,
  sanitizePdf,
  splitPdfByIndices,
  stripPdfMetadata,
} from "./pdfEngine";
import {
  analyzePdfAccessibility,
  inspectAcroForms,
  inspectEmbeddedAttachments,
  inspectPdfSecurityAndSignatures,
  validatePdfStructure,
} from "./pdfPlatformCore";
import type {
  PdfBookmarkNode,
  PdfFullInspectionResult,
  PdfJobRecord,
} from "../types/pdfPlatform";
import { createJobRecord, finalizeJobRecord } from "./pdfPlatformCore";

/* ============================================================================
   Full Structure Inspection (Metadata + Outline + Pages + Forms + Security)
   ============================================================================ */

export async function inspectPdfFullStructure(bytes: Uint8Array): Promise<PdfFullInspectionResult> {
  const [validation, forms, secSig, accessibility, attachmentsRaw] = await Promise.all([
    validatePdfStructure(bytes),
    inspectAcroForms(bytes),
    inspectPdfSecurityAndSignatures(bytes),
    analyzePdfAccessibility(bytes),
    inspectEmbeddedAttachments(bytes).catch(() => []),
  ]);

  const doc = await PDFDocument.load(bytes, { ignoreEncryption: true });
  const metadata = {
    title: doc.getTitle() ?? "",
    author: doc.getAuthor() ?? "",
    subject: doc.getSubject() ?? "",
    keywords: doc.getKeywords() ?? "",
    creator: doc.getCreator() ?? "",
    producer: doc.getProducer() ?? "",
    creationDate: doc.getCreationDate()?.toISOString() ?? "",
    modificationDate: doc.getModificationDate()?.toISOString() ?? "",
  };

  const pages: PdfFullInspectionResult["pages"] = doc.getPages().map((p, index) => {
    const { width, height } = p.getSize();
    const rot = ((p.getRotation().angle % 360) + 360) % 360;
    const orientation =
      Math.abs(width - height) < 4 ? "square" : width > height ? "landscape" : "portrait";
    return {
      index,
      widthPt: Math.round(width),
      heightPt: Math.round(height),
      rotationDeg: rot,
      orientation,
      annotationCount: 0,
    };
  });

  const bookmarks: PdfBookmarkNode[] = [];
  const fontSet = new Set<string>();
  let externalLinkCount = 0;

  try {
    const pdf = await openPdfJsDocument(bytes);
    try {
      const outline = await pdf.getOutline();
      const walkOutline = async (items: typeof outline, depth: number) => {
        if (!items) return;
        for (const item of items) {
          let pageIndex = -1;
          try {
            if (typeof item.dest === "string") {
              const dest = await pdf.getDestination(item.dest);
              if (dest?.[0]) pageIndex = await pdf.getPageIndex(dest[0]);
            } else if (Array.isArray(item.dest) && item.dest[0]) {
              pageIndex = await pdf.getPageIndex(item.dest[0]);
            }
          } catch {
            pageIndex = -1;
          }
          bookmarks.push({ title: item.title || "Untitled Bookmark", pageIndex, depth });
          if (item.items?.length) await walkOutline(item.items, depth + 1);
        }
      };
      await walkOutline(outline, 0);

      // Sample first 15 pages for annotation counts, links, and font names
      const limit = Math.min(pdf.numPages, 15);
      for (let i = 1; i <= limit; i++) {
        const pg = await pdf.getPage(i);
        const annots = await pg.getAnnotations();
        if (pages[i - 1]) pages[i - 1].annotationCount = annots.length;
        for (const a of annots) {
          if (a.url) externalLinkCount++;
        }
        const ops = await pg.getOperatorList().catch(() => null);
        if (ops && pg.commonObjs) {
          for (const arg of ops.argsArray) {
            const first = Array.isArray(arg) ? arg[0] : null;
            if (typeof first === "string" && first.startsWith("g_d0_f")) {
              fontSet.add(first);
            }
          }
        }
      }
    } finally {
      await pdf.loadingTask.destroy();
    }
  } catch {
    // Graceful fallback if encrypted/corrupted
  }

  return {
    validation,
    metadata,
    pages,
    bookmarks,
    attachments: attachmentsRaw.map(({ name, sizeBytes, description, mimeType }) => ({
      name,
      sizeBytes,
      description,
      mimeType,
    })),
    securityTokens: secSig.securityTokens,
    signatureSummary: secSig.signatureSummary,
    accessibility,
    forms,
    fontNamesSample: Array.from(fontSet).slice(0, 20),
    externalLinkCount,
  };
}

/* ============================================================================
   Split by Real PDF Bookmarks (Outline)
   ============================================================================ */

export async function splitPdfByBookmarks(bytes: Uint8Array, baseName: string): Promise<{
  zipBytes: Uint8Array;
  sectionCount: number;
}> {
  const inspection = await inspectPdfFullStructure(bytes);
  const topLevel = inspection.bookmarks
    .filter((b) => b.depth === 0 && b.pageIndex >= 0)
    .sort((a, b) => a.pageIndex - b.pageIndex);

  if (topLevel.length === 0) {
    throw new Error("This PDF contains no top-level bookmarks/outline entries to split by. Try Split / Extract Range or Split Every N Pages.");
  }

  const totalPages = inspection.validation.pageCount;
  const files: Array<{ name: string; data: Uint8Array }> = [];
  for (let i = 0; i < topLevel.length; i++) {
    const start = topLevel[i].pageIndex;
    const end = i + 1 < topLevel.length ? Math.max(start, topLevel[i + 1].pageIndex - 1) : totalPages - 1;
    const indices = Array.from({ length: end - start + 1 }, (_, k) => start + k);
    const partBytes = await splitPdfByIndices(bytes, indices);
    const slug = topLevel[i].title.replace(/[^a-zA-Z0-9\u0980-\u09FF\u0900-\u097F_-]+/g, "_").slice(0, 36) || `section_${i + 1}`;
    files.push({ name: `${baseName}_${String(i + 1).padStart(2, "0")}_${slug}.pdf`, data: partBytes });
  }
  return { zipBytes: await createZip(files), sectionCount: files.length };
}

/* ============================================================================
   TRUE Irreversible Content-Removal Redaction (Raster Wipe + Extraction Check)
   ============================================================================ */

export interface RedactionBoxNorm {
  pageIndex: number; // 0-based
  x: number; // 0..1
  y: number; // 0..1 from top
  w: number; // 0..1
  h: number; // 0..1
}

export async function redactPdfPagesTruly(
  bytes: Uint8Array,
  boxes: RedactionBoxNorm[],
  onProgress?: (current: number, total: number) => void
): Promise<{
  bytes: Uint8Array;
  redactedPages: number[];
  verifiedZeroTextOnRedactedPages: boolean;
}> {
  if (boxes.length === 0) throw new Error("Add at least one redaction box before applying redaction.");
  const pdf = await openPdfJsDocument(bytes);
  const srcDoc = await PDFDocument.load(bytes);
  const out = await PDFDocument.create();
  const targetSet = new Set(boxes.map((b) => b.pageIndex));
  const redactedPages: number[] = [];

  try {
    for (let i = 0; i < pdf.numPages; i++) {
      onProgress?.(i + 1, pdf.numPages);
      if (!targetSet.has(i)) {
        const [copied] = await out.copyPages(srcDoc, [i]);
        out.addPage(copied);
        continue;
      }

      redactedPages.push(i + 1);
      const page = await pdf.getPage(i + 1);
      const origVp = page.getViewport({ scale: 1 });
      const vp = page.getViewport({ scale: 2.0 });
      const canvas = document.createElement("canvas");
      canvas.width = Math.max(1, Math.round(vp.width));
      canvas.height = Math.max(1, Math.round(vp.height));
      const ctx = canvas.getContext("2d");
      if (!ctx) throw new Error("Canvas unavailable.");
      ctx.fillStyle = "#FFFFFF";
      ctx.fillRect(0, 0, canvas.width, canvas.height);
      await page.render({ canvas, canvasContext: ctx, viewport: vp }).promise;

      // Permanently overwrite pixel region (destroys underlying text/OCR/objects on this page)
      ctx.fillStyle = "#000000";
      for (const box of boxes.filter((b) => b.pageIndex === i)) {
        const rx = Math.max(0, Math.floor(box.x * canvas.width));
        const ry = Math.max(0, Math.floor(box.y * canvas.height));
        const rw = Math.max(2, Math.ceil(box.w * canvas.width));
        const rh = Math.max(2, Math.ceil(box.h * canvas.height));
        ctx.fillRect(rx, ry, rw, rh);
      }

      const blob = await new Promise<Blob>((resolve, reject) =>
        canvas.toBlob((b) => (b ? resolve(b) : reject(new Error("Redaction encode failed"))), "image/png")
      );
      const img = await out.embedPng(new Uint8Array(await blob.arrayBuffer()));
      const newPage = out.addPage([origVp.width, origVp.height]);
      newPage.drawImage(img, { x: 0, y: 0, width: origVp.width, height: origVp.height });
    }
  } finally {
    await pdf.loadingTask.destroy();
  }

  // Strip document info metadata on redacted copy as an extra privacy precaution
  out.setTitle("");
  out.setAuthor("");
  out.setSubject("");
  out.setKeywords([]);
  out.setCreator("");
  out.setProducer("Swadhyay Redacted Export");

  const outBytes = await out.save({ useObjectStreams: true });
  const verify = await extractPdfAllText(outBytes);
  const verifiedZeroTextOnRedactedPages = redactedPages.every(
    (pNum) => (verify.pages[pNum - 1] ?? "").trim().length === 0
  );

  return { bytes: outBytes, redactedPages, verifiedZeroTextOnRedactedPages };
}

/* ============================================================================
   Blank Page Detection & Removal
   ============================================================================ */

export async function detectAndRemoveBlankPages(
  bytes: Uint8Array,
  darkRatioThreshold = 0.002,
  removeBlank = true
): Promise<{
  bytes: Uint8Array;
  blankPages: number[]; // 1-based
  keptPages: number;
}> {
  const pdf = await openPdfJsDocument(bytes);
  const blankPages: number[] = [];
  const keepIndices: number[] = [];

  try {
    for (let i = 1; i <= pdf.numPages; i++) {
      const page = await pdf.getPage(i);
      const vp = page.getViewport({ scale: 0.35 });
      const canvas = document.createElement("canvas");
      canvas.width = Math.max(16, Math.round(vp.width));
      canvas.height = Math.max(16, Math.round(vp.height));
      const ctx = canvas.getContext("2d");
      if (!ctx) throw new Error("Canvas unavailable.");
      ctx.fillStyle = "#FFFFFF";
      ctx.fillRect(0, 0, canvas.width, canvas.height);
      await page.render({ canvas, canvasContext: ctx, viewport: vp }).promise;
      const d = ctx.getImageData(0, 0, canvas.width, canvas.height).data;
      let darkPixels = 0;
      const totalPixels = canvas.width * canvas.height;
      for (let k = 0; k < d.length; k += 4) {
        const lum = 0.299 * d[k] + 0.587 * d[k + 1] + 0.114 * d[k + 2];
        if (lum < 245) darkPixels++;
      }
      const ratio = darkPixels / Math.max(1, totalPixels);
      if (ratio <= darkRatioThreshold) blankPages.push(i);
      else keepIndices.push(i - 1);
    }
  } finally {
    await pdf.loadingTask.destroy();
  }

  if (!removeBlank || blankPages.length === 0) {
    return { bytes, blankPages, keptPages: pdf.numPages };
  }
  if (keepIndices.length === 0) {
    throw new Error("All pages look blank under this threshold — original PDF preserved.");
  }
  const cleaned = await splitPdfByIndices(bytes, keepIndices);
  return { bytes: cleaned, blankPages, keptPages: keepIndices.length };
}

/* ============================================================================
   Invert Colors & Grayscale Image Export
   ============================================================================ */

export async function invertPdfColors(
  bytes: Uint8Array,
  onProgress?: (current: number, total: number) => void
): Promise<Uint8Array> {
  const pdf = await openPdfJsDocument(bytes);
  const out = await PDFDocument.create();
  try {
    for (let i = 1; i <= pdf.numPages; i++) {
      onProgress?.(i, pdf.numPages);
      const page = await pdf.getPage(i);
      const origVp = page.getViewport({ scale: 1 });
      const vp = page.getViewport({ scale: 1.5 });
      const canvas = document.createElement("canvas");
      canvas.width = Math.max(1, Math.round(vp.width));
      canvas.height = Math.max(1, Math.round(vp.height));
      const ctx = canvas.getContext("2d");
      if (!ctx) throw new Error("Canvas unavailable.");
      ctx.fillStyle = "#FFFFFF";
      ctx.fillRect(0, 0, canvas.width, canvas.height);
      await page.render({ canvas, canvasContext: ctx, viewport: vp }).promise;
      const imgData = ctx.getImageData(0, 0, canvas.width, canvas.height);
      const d = imgData.data;
      for (let k = 0; k < d.length; k += 4) {
        d[k] = 255 - d[k];
        d[k + 1] = 255 - d[k + 1];
        d[k + 2] = 255 - d[k + 2];
      }
      ctx.putImageData(imgData, 0, 0);
      const jpgBlob = await new Promise<Blob>((resolve, reject) =>
        canvas.toBlob((b) => (b ? resolve(b) : reject(new Error("Encode failed"))), "image/jpeg", 0.85)
      );
      const jpg = await out.embedJpg(new Uint8Array(await jpgBlob.arrayBuffer()));
      const p = out.addPage([origVp.width, origVp.height]);
      p.drawImage(jpg, { x: 0, y: 0, width: origVp.width, height: origVp.height });
    }
  } finally {
    await pdf.loadingTask.destroy();
  }
  return out.save({ useObjectStreams: true });
}

export async function pdfToGrayscaleImagesZip(
  bytes: Uint8Array,
  baseName: string,
  format: "png" | "jpeg" = "png",
  scale = 1.5,
  onProgress?: (current: number, total: number) => void
): Promise<Uint8Array> {
  const pdf = await openPdfJsDocument(bytes);
  const files: Array<{ name: string; data: Uint8Array }> = [];
  const mime = format === "png" ? "image/png" : "image/jpeg";
  try {
    for (let i = 1; i <= pdf.numPages; i++) {
      onProgress?.(i, pdf.numPages);
      const page = await pdf.getPage(i);
      const vp = page.getViewport({ scale });
      const canvas = document.createElement("canvas");
      canvas.width = Math.max(1, Math.round(vp.width));
      canvas.height = Math.max(1, Math.round(vp.height));
      const ctx = canvas.getContext("2d");
      if (!ctx) throw new Error("Canvas unavailable.");
      ctx.fillStyle = "#FFFFFF";
      ctx.fillRect(0, 0, canvas.width, canvas.height);
      await page.render({ canvas, canvasContext: ctx, viewport: vp }).promise;
      const imgData = ctx.getImageData(0, 0, canvas.width, canvas.height);
      const d = imgData.data;
      for (let k = 0; k < d.length; k += 4) {
        const g = Math.round(0.299 * d[k] + 0.587 * d[k + 1] + 0.114 * d[k + 2]);
        d[k] = g;
        d[k + 1] = g;
        d[k + 2] = g;
      }
      ctx.putImageData(imgData, 0, 0);
      const blob = await new Promise<Blob>((resolve, reject) =>
        canvas.toBlob((b) => (b ? resolve(b) : reject(new Error("Encode failed"))), mime, 0.88)
      );
      files.push({
        name: `${baseName}_gray_p${String(i).padStart(3, "0")}.${format}`,
        data: new Uint8Array(await blob.arrayBuffer()),
      });
    }
  } finally {
    await pdf.loadingTask.destroy();
  }
  return createZip(files);
}

/* ============================================================================
   Batch Processor (Category 12)
   ============================================================================ */

export type BatchOperationType =
  | "sanitize"
  | "stripMetadata"
  | "rotate90"
  | "reverse"
  | "watermark"
  | "pageNumbers"
  | "compress"
  | "imagesZip";

export async function runBatchPdfJob(
  files: Array<{ name: string; bytes: Uint8Array }>,
  operation: BatchOperationType,
  options: { watermarkText?: string; signal?: AbortSignal; onProgress?: (index: number, total: number, name: string) => void } = {}
): Promise<{
  zipBytes: Uint8Array;
  jobs: PdfJobRecord[];
  successCount: number;
  failedCount: number;
}> {
  if (files.length === 0) throw new Error("Select at least 1 PDF for batch processing.");
  const outputs: Array<{ name: string; data: Uint8Array }> = [];
  const jobs: PdfJobRecord[] = [];
  let successCount = 0;
  let failedCount = 0;

  for (let i = 0; i < files.length; i++) {
    const f = files[i];
    if (options.signal?.aborted) {
      const rec = finalizeJobRecord(createJobRecord(`batch:${operation}`, `Batch ${operation}`, "pdf-platform-batch", [f.name]), {
        status: "cancelled",
        errorMessage: "Cancelled by user.",
      });
      jobs.push(rec);
      failedCount++;
      break;
    }

    options.onProgress?.(i + 1, files.length, f.name);
    const job = createJobRecord(`batch:${operation}`, `Batch ${operation}`, "pdf-platform-batch", [f.name]);
    const base = f.name.replace(/\.pdf$/i, "") || `doc_${i + 1}`;
    try {
      let outBytes: Uint8Array;
      let ext = "pdf";
      switch (operation) {
        case "sanitize": {
          const r = await sanitizePdf(f.bytes);
          outBytes = r.bytes;
          break;
        }
        case "stripMetadata":
          outBytes = await stripPdfMetadata(f.bytes);
          break;
        case "rotate90":
          outBytes = await rotateAllPages(f.bytes, 90);
          break;
        case "reverse":
          outBytes = await reversePdfPages(f.bytes);
          break;
        case "watermark":
          outBytes = await addWatermarkToPdf(f.bytes, options.watermarkText || "SWADHYAY COPY", { opacity: 0.2 });
          break;
        case "pageNumbers":
          outBytes = await addPageNumbersToPdf(f.bytes, { prefix: "Page ", position: "bottom-center" });
          break;
        case "compress": {
          const r = await compressPdf(f.bytes, { scale: 1.25, jpegQuality: 0.62 });
          outBytes = r.bytes;
          break;
        }
        case "imagesZip":
          outBytes = await exportPdfToImagesZip(f.bytes, base, "png", 1.3);
          ext = "zip";
          break;
      }
      const outName = `${base}_${operation}.${ext}`;
      outputs.push({ name: outName, data: outBytes });
      jobs.push(
        finalizeJobRecord(job, {
          status: "completed",
          outputName: outName,
          outputBytes: outBytes.byteLength,
          validationSummary: ext === "pdf" ? "PDF output written" : "ZIP archive packaged",
        })
      );
      successCount++;
    } catch (e) {
      jobs.push(
        finalizeJobRecord(job, {
          status: "failed",
          errorMessage: e instanceof Error ? e.message : "Batch item failed.",
        })
      );
      failedCount++;
    }
  }

  // Always include job summary JSON inside the ZIP
  outputs.push({
    name: "_batch_report.json",
    data: new TextEncoder().encode(JSON.stringify({ generatedAt: new Date().toISOString(), operation, jobs }, null, 2)),
  });

  return { zipBytes: await createZip(outputs), jobs, successCount, failedCount };
}

export { rgb };
