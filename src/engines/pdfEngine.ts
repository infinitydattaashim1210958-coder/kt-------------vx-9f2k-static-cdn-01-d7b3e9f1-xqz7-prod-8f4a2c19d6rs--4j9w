import { PDFDocument, StandardFonts, degrees, rgb } from "pdf-lib";
import * as pdfjsLib from "pdfjs-dist";
import pdfWorkerUrl from "pdfjs-dist/build/pdf.worker.min.mjs?url";
import type {
  PageAnnotation,
  PdfMetadataInfo,
  PdfSecurityFinding,
} from "../types/workspace";
import { createZip } from "./archiveEngine";
import { hasPdfMagicBytes } from "./securityGuards";

// Configure pdf.js worker to use local bundled asset (100% offline, zero CDN fetch)
pdfjsLib.GlobalWorkerOptions.workerSrc = pdfWorkerUrl;

/** Safely convert Uint8Array to a Blob without SharedArrayBuffer type errors. */
export function bytesToBlob(bytes: Uint8Array, mimeType: string): Blob {
  const copy = new Uint8Array(bytes.byteLength);
  copy.set(bytes);
  return new Blob([copy.buffer], { type: mimeType });
}

/**
 * Pure range parser supporting:
 * - "1-5"
 * - "2,4,6"
 * - "1-3,7-10"
 * - "5-" (from 5 to end)
 * - "-3" (from 1 to 3)
 * Returns validated 0-based page indices preserving requested order (deduplicated).
 */
export function parsePageRanges(spec: string, pageCount: number): number[] {
  if (pageCount <= 0) return [];
  const trimmed = spec.trim();
  if (!trimmed) return [];
  const seen = new Set<number>();
  const out: number[] = [];

  for (const raw of trimmed.split(/[,;]+/)) {
    const token = raw.trim();
    if (!token) continue;
    const rangeMatch = token.match(/^(\d*)\s*-\s*(\d*)$/);
    if (rangeMatch && (rangeMatch[1] || rangeMatch[2])) {
      const start = rangeMatch[1] ? Number(rangeMatch[1]) : 1;
      const end = rangeMatch[2] ? Number(rangeMatch[2]) : pageCount;
      if (!Number.isInteger(start) || !Number.isInteger(end) || start < 1 || end < 1) {
        continue;
      }
      const step = start <= end ? 1 : -1;
      const clampedStart = Math.min(Math.max(start, 1), pageCount);
      const clampedEnd = Math.min(Math.max(end, 1), pageCount);
      for (let p = clampedStart; step > 0 ? p <= clampedEnd : p >= clampedEnd; p += step) {
        const idx = p - 1;
        if (!seen.has(idx)) {
          seen.add(idx);
          out.push(idx);
        }
      }
    } else if (/^\d+$/.test(token)) {
      const p = Number(token);
      if (p >= 1 && p <= pageCount && !seen.has(p - 1)) {
        seen.add(p - 1);
        out.push(p - 1);
      }
    }
  }
  return out;
}

export function validatePageRangeSpec(spec: string, pageCount: number): {
  valid: boolean;
  indices: number[];
  error?: string;
} {
  if (pageCount <= 0) return { valid: false, indices: [], error: "PDF has no pages." };
  if (!spec.trim()) return { valid: false, indices: [], error: "Enter a page range such as 1-3, 5, 8-." };
  const badToken = spec
    .split(/[,;]+/)
    .map((s) => s.trim())
    .find((t) => t && !/^\d+$/.test(t) && !/^(\d+\s*-\s*\d+|\d+\s*-|-\s*\d+)$/.test(t));
  if (badToken) {
    return { valid: false, indices: [], error: `Invalid range token: "${badToken}"` };
  }
  const indices = parsePageRanges(spec, pageCount);
  if (indices.length === 0) {
    return { valid: false, indices: [], error: `No valid pages found within 1–${pageCount}.` };
  }
  return { valid: true, indices };
}

export async function getPdfPageCount(bytes: Uint8Array): Promise<number> {
  if (!hasPdfMagicBytes(bytes)) throw new Error("Not a valid PDF file (missing %PDF- header).");
  const doc = await PDFDocument.load(bytes, { ignoreEncryption: true });
  return doc.getPageCount();
}

export async function openPdfJsDocument(bytes: Uint8Array): Promise<pdfjsLib.PDFDocumentProxy> {
  const copy = new Uint8Array(bytes.byteLength);
  copy.set(bytes);
  const task = pdfjsLib.getDocument({
    data: copy,
    // PDF.js v6 disables script eval by default for security
    useSystemFonts: true,
  });
  return task.promise;
}

export interface PdfSearchMatch {
  pageIndex: number; // 0-based
  snippet: string;
  countOnPage: number;
}

export async function extractPdfAllText(bytes: Uint8Array): Promise<{
  pages: string[];
  isLikelyScanned: boolean;
  totalChars: number;
}> {
  const pdf = await openPdfJsDocument(bytes);
  try {
    const pages: string[] = [];
    let totalChars = 0;
    for (let i = 1; i <= pdf.numPages; i++) {
      const page = await pdf.getPage(i);
      const tc = await page.getTextContent();
      const text = tc.items
        .map((item) => ("str" in item ? item.str : ""))
        .join(" ")
        .replace(/\s+/g, " ")
        .trim();
      pages.push(text);
      totalChars += text.length;
    }
    const avgChars = pdf.numPages > 0 ? totalChars / pdf.numPages : 0;
    return { pages, isLikelyScanned: avgChars < 20, totalChars };
  } finally {
    await pdf.loadingTask.destroy();
  }
}

export function searchExtractedPages(
  pages: string[],
  query: string,
  caseSensitive = false
): PdfSearchMatch[] {
  const q = query.trim();
  if (!q) return [];
  const needle = caseSensitive ? q : q.toLowerCase();
  const matches: PdfSearchMatch[] = [];
  pages.forEach((text, pageIndex) => {
    const hay = caseSensitive ? text : text.toLowerCase();
    let idx = hay.indexOf(needle);
    if (idx === -1) return;
    let count = 0;
    const firstIdx = idx;
    while (idx !== -1) {
      count++;
      idx = hay.indexOf(needle, idx + Math.max(1, needle.length));
    }
    const start = Math.max(0, firstIdx - 40);
    const end = Math.min(text.length, firstIdx + needle.length + 70);
    const snippet = (start > 0 ? "…" : "") + text.slice(start, end) + (end < text.length ? "…" : "");
    matches.push({ pageIndex, snippet, countOnPage: count });
  });
  return matches;
}

export async function renderPdfPageToBlob(
  bytes: Uint8Array,
  pageIndex: number,
  scale = 1.6,
  format: "image/png" | "image/jpeg" = "image/png",
  quality = 0.88
): Promise<{ blob: Blob; width: number; height: number }> {
  const pdf = await openPdfJsDocument(bytes);
  try {
    const safePage = Math.min(Math.max(pageIndex + 1, 1), pdf.numPages);
    const page = await pdf.getPage(safePage);
    const viewport = page.getViewport({ scale });
    const canvas = document.createElement("canvas");
    canvas.width = Math.max(1, Math.round(viewport.width));
    canvas.height = Math.max(1, Math.round(viewport.height));
    const ctx = canvas.getContext("2d");
    if (!ctx) throw new Error("Canvas context unavailable.");
    ctx.fillStyle = "#FFFFFF";
    ctx.fillRect(0, 0, canvas.width, canvas.height);
    await page.render({ canvas, canvasContext: ctx, viewport }).promise;
    const blob = await new Promise<Blob>((resolve, reject) => {
      canvas.toBlob(
        (b) => (b ? resolve(b) : reject(new Error("Failed to encode page image."))),
        format,
        quality
      );
    });
    return { blob, width: canvas.width, height: canvas.height };
  } finally {
    await pdf.loadingTask.destroy();
  }
}

export async function exportPdfToImagesZip(
  bytes: Uint8Array,
  baseName: string,
  format: "png" | "jpeg" = "png",
  scale = 1.5,
  onProgress?: (current: number, total: number) => void
): Promise<Uint8Array> {
  const pdf = await openPdfJsDocument(bytes);
  try {
    const files: Array<{ name: string; data: Uint8Array }> = [];
    const mime = format === "png" ? "image/png" : "image/jpeg";
    for (let i = 1; i <= pdf.numPages; i++) {
      onProgress?.(i, pdf.numPages);
      const page = await pdf.getPage(i);
      const viewport = page.getViewport({ scale });
      const canvas = document.createElement("canvas");
      canvas.width = Math.max(1, Math.round(viewport.width));
      canvas.height = Math.max(1, Math.round(viewport.height));
      const ctx = canvas.getContext("2d");
      if (!ctx) throw new Error("Canvas context unavailable.");
      ctx.fillStyle = "#FFFFFF";
      ctx.fillRect(0, 0, canvas.width, canvas.height);
      await page.render({ canvas, canvasContext: ctx, viewport }).promise;
      const blob = await new Promise<Blob>((resolve, reject) =>
        canvas.toBlob((b) => (b ? resolve(b) : reject(new Error("Encode failed"))), mime, 0.88)
      );
      const buf = new Uint8Array(await blob.arrayBuffer());
      files.push({ name: `${baseName}_page_${String(i).padStart(3, "0")}.${format}`, data: buf });
    }
    return createZip(files);
  } finally {
    await pdf.loadingTask.destroy();
  }
}

export async function mergePdfs(sources: Uint8Array[]): Promise<Uint8Array> {
  if (sources.length < 2) throw new Error("Select at least 2 PDF files to merge.");
  const out = await PDFDocument.create();
  for (const srcBytes of sources) {
    const src = await PDFDocument.load(srcBytes);
    const copied = await out.copyPages(src, src.getPageIndices());
    for (const p of copied) out.addPage(p);
  }
  return out.save();
}

export async function mixAlternatePdfs(sources: Uint8Array[]): Promise<Uint8Array> {
  if (sources.length < 2) throw new Error("Select at least 2 PDF files to alternate-mix.");
  const docs = await Promise.all(sources.map((b) => PDFDocument.load(b)));
  const maxPages = Math.max(...docs.map((d) => d.getPageCount()));
  const out = await PDFDocument.create();
  for (let i = 0; i < maxPages; i++) {
    for (const d of docs) {
      if (i < d.getPageCount()) {
        const [page] = await out.copyPages(d, [i]);
        out.addPage(page);
      }
    }
  }
  return out.save();
}

export async function splitPdfByIndices(bytes: Uint8Array, pageIndices: number[]): Promise<Uint8Array> {
  if (pageIndices.length === 0) throw new Error("Select at least 1 page.");
  const src = await PDFDocument.load(bytes);
  const valid = pageIndices.filter((i) => i >= 0 && i < src.getPageCount());
  if (valid.length === 0) throw new Error("No valid page indices.");
  const out = await PDFDocument.create();
  const copied = await out.copyPages(src, valid);
  for (const p of copied) out.addPage(p);
  return out.save();
}

export async function splitPdfEveryN(
  bytes: Uint8Array,
  n: number,
  baseName: string
): Promise<Uint8Array> {
  const chunkSize = Math.max(1, Math.floor(n));
  const src = await PDFDocument.load(bytes);
  const total = src.getPageCount();
  const files: Array<{ name: string; data: Uint8Array }> = [];
  let part = 1;
  for (let start = 0; start < total; start += chunkSize) {
    const end = Math.min(start + chunkSize, total);
    const out = await PDFDocument.create();
    const indices = Array.from({ length: end - start }, (_, k) => start + k);
    const copied = await out.copyPages(src, indices);
    for (const p of copied) out.addPage(p);
    files.push({
      name: `${baseName}_part${String(part).padStart(2, "0")}_p${start + 1}-${end}.pdf`,
      data: await out.save(),
    });
    part++;
  }
  return createZip(files);
}

export interface PageOp {
  sourceIndex: number; // -1 for blank page
  rotationDeg: number; // 0, 90, 180, 270
}

export async function organizePdf(bytes: Uint8Array, ops: PageOp[]): Promise<Uint8Array> {
  if (ops.length === 0) throw new Error("At least 1 page must remain in the PDF.");
  const src = await PDFDocument.load(bytes);
  const out = await PDFDocument.create();
  for (const op of ops) {
    if (op.sourceIndex === -1) {
      out.addPage([595.28, 841.89]); // A4 blank
      continue;
    }
    if (op.sourceIndex < 0 || op.sourceIndex >= src.getPageCount()) continue;
    const [copied] = await out.copyPages(src, [op.sourceIndex]);
    const current = copied.getRotation().angle;
    const nextAngle = (((current + op.rotationDeg) % 360) + 360) % 360;
    copied.setRotation(degrees(nextAngle));
    out.addPage(copied);
  }
  return out.save();
}

export async function rotateAllPages(bytes: Uint8Array, deg: number): Promise<Uint8Array> {
  const src = await PDFDocument.load(bytes);
  for (const page of src.getPages()) {
    const angle = (((page.getRotation().angle + deg) % 360) + 360) % 360;
    page.setRotation(degrees(angle));
  }
  return src.save();
}

export async function reversePdfPages(bytes: Uint8Array): Promise<Uint8Array> {
  const src = await PDFDocument.load(bytes);
  const reversed = [...src.getPageIndices()].reverse();
  return splitPdfByIndices(bytes, reversed);
}

export async function cropPdfPages(
  bytes: Uint8Array,
  marginPt: { top: number; right: number; bottom: number; left: number }
): Promise<Uint8Array> {
  const src = await PDFDocument.load(bytes);
  for (const page of src.getPages()) {
    const { x, y, width, height } = page.getMediaBox();
    const nx = x + Math.max(0, marginPt.left);
    const ny = y + Math.max(0, marginPt.bottom);
    const nw = Math.max(40, width - Math.max(0, marginPt.left) - Math.max(0, marginPt.right));
    const nh = Math.max(40, height - Math.max(0, marginPt.top) - Math.max(0, marginPt.bottom));
    page.setCropBox(nx, ny, nw, nh);
  }
  return src.save();
}

/** Combine 2 or 4 source pages onto each A4 sheet (N-Up layout). */
export async function nUpPdf(bytes: Uint8Array, perSheet: 2 | 4): Promise<Uint8Array> {
  const src = await PDFDocument.load(bytes);
  const out = await PDFDocument.create();
  const cols = perSheet === 2 ? 2 : 2;
  const rows = perSheet === 2 ? 1 : 2;
  const sheetW = perSheet === 2 ? 841.89 : 595.28; // Landscape A4 for 2-up
  const sheetH = perSheet === 2 ? 595.28 : 841.89;
  const margin = 20;
  const gap = 12;
  const cellW = (sheetW - margin * 2 - gap * (cols - 1)) / cols;
  const cellH = (sheetH - margin * 2 - gap * (rows - 1)) / rows;

  const embedded = await out.embedPdf(src, src.getPageIndices());
  for (let i = 0; i < embedded.length; i += perSheet) {
    const sheet = out.addPage([sheetW, sheetH]);
    for (let j = 0; j < perSheet && i + j < embedded.length; j++) {
      const ep = embedded[i + j];
      const col = j % cols;
      const row = Math.floor(j / cols);
      const scale = Math.min(cellW / ep.width, cellH / ep.height);
      const dw = ep.width * scale;
      const dh = ep.height * scale;
      const x = margin + col * (cellW + gap) + (cellW - dw) / 2;
      const y = sheetH - margin - (row + 1) * cellH - row * gap + (cellH - dh) / 2;
      sheet.drawPage(ep, { x, y, width: dw, height: dh });
    }
  }
  return out.save();
}

function hexToRgb(hex: string) {
  const m = hex.replace("#", "");
  const full = m.length === 3 ? m.split("").map((c) => c + c).join("") : m;
  const num = parseInt(full || "000000", 16);
  return rgb(((num >> 16) & 255) / 255, ((num >> 8) & 255) / 255, (num & 255) / 255);
}

/** Replace non-WinAnsi glyphs so pdf-lib standard fonts never throw; returns flag if replaced. */
function safeWinAnsi(text: string): { text: string; hadUnsupported: boolean } {
  let hadUnsupported = false;
  let out = "";
  for (const ch of text) {
    const code = ch.codePointAt(0) ?? 0;
    if (code === 10 || code === 13 || code === 9 || (code >= 32 && code <= 255)) {
      out += ch;
    } else {
      hadUnsupported = true;
      out += "?";
    }
  }
  return { text: out, hadUnsupported };
}

export async function addWatermarkToPdf(
  bytes: Uint8Array,
  text: string,
  options: { opacity?: number; fontSize?: number; color?: string; angle?: number; pageRange?: string } = {}
): Promise<Uint8Array> {
  const doc = await PDFDocument.load(bytes);
  const font = await doc.embedFont(StandardFonts.HelveticaBold);
  const { text: safeText, hadUnsupported } = safeWinAnsi(text.trim() || "SWADHYAY");
  if (hadUnsupported) {
    throw new Error(
      "Standard PDF watermark fonts currently support Latin characters only. For Bengali/Devanagari watermarks, use an image watermark or rasterized export."
    );
  }
  const color = hexToRgb(options.color ?? "#475569");
  const size = Math.min(120, Math.max(10, options.fontSize ?? 42));
  const opacity = Math.min(1, Math.max(0.05, options.opacity ?? 0.22));
  const angle = options.angle ?? 35;

  const targetIndices = options.pageRange?.trim()
    ? parsePageRanges(options.pageRange, doc.getPageCount())
    : doc.getPageIndices();

  for (const idx of targetIndices) {
    const page = doc.getPage(idx);
    const { width, height } = page.getSize();
    const tw = font.widthOfTextAtSize(safeText, size);
    page.drawText(safeText, {
      x: Math.max(12, width / 2 - tw / 2.2),
      y: height / 2,
      size,
      font,
      color,
      opacity,
      rotate: degrees(angle),
    });
  }
  return doc.save();
}

export async function addPageNumbersToPdf(
  bytes: Uint8Array,
  options: {
    position?: "bottom-center" | "bottom-right" | "top-right";
    prefix?: string;
    startAt?: number;
    header?: string;
    footer?: string;
  } = {}
): Promise<Uint8Array> {
  const doc = await PDFDocument.load(bytes);
  const font = await doc.embedFont(StandardFonts.Helvetica);
  const start = options.startAt ?? 1;
  const total = doc.getPageCount();
  const safePrefix = safeWinAnsi(options.prefix ?? "Page ").text;
  const safeHeader = options.header ? safeWinAnsi(options.header).text : "";
  const safeFooter = options.footer ? safeWinAnsi(options.footer).text : "";

  doc.getPages().forEach((page, idx) => {
    const { width, height } = page.getSize();
    const label = `${safePrefix}${start + idx} / ${start + total - 1}`;
    const size = 9.5;
    const tw = font.widthOfTextAtSize(label, size);
    const pos = options.position ?? "bottom-center";
    const x = pos === "bottom-center" ? (width - tw) / 2 : width - tw - 28;
    const y = pos === "top-right" ? height - 24 : 18;
    page.drawText(label, { x, y, size, font, color: rgb(0.32, 0.36, 0.44) });

    if (safeHeader) {
      page.drawText(safeHeader, { x: 28, y: height - 24, size: 9, font, color: rgb(0.35, 0.4, 0.48) });
    }
    if (safeFooter) {
      page.drawText(safeFooter, { x: 28, y: 18, size: 9, font, color: rgb(0.35, 0.4, 0.48) });
    }
  });
  return doc.save();
}

export async function readPdfMetadata(bytes: Uint8Array): Promise<PdfMetadataInfo> {
  const doc = await PDFDocument.load(bytes, { ignoreEncryption: true });
  return {
    title: doc.getTitle() ?? "",
    author: doc.getAuthor() ?? "",
    subject: doc.getSubject() ?? "",
    keywords: doc.getKeywords() ?? "",
    creator: doc.getCreator() ?? "",
    producer: doc.getProducer() ?? "",
    creationDate: doc.getCreationDate()?.toISOString() ?? "",
    modificationDate: doc.getModificationDate()?.toISOString() ?? "",
    pageCount: doc.getPageCount(),
  };
}

export async function updatePdfMetadata(
  bytes: Uint8Array,
  meta: Partial<Pick<PdfMetadataInfo, "title" | "author" | "subject" | "keywords" | "creator" | "producer">>
): Promise<Uint8Array> {
  const doc = await PDFDocument.load(bytes);
  if (meta.title !== undefined) doc.setTitle(meta.title);
  if (meta.author !== undefined) doc.setAuthor(meta.author);
  if (meta.subject !== undefined) doc.setSubject(meta.subject);
  if (meta.keywords !== undefined) {
    doc.setKeywords(
      meta.keywords
        .split(",")
        .map((k) => k.trim())
        .filter(Boolean)
    );
  }
  if (meta.creator !== undefined) doc.setCreator(meta.creator);
  if (meta.producer !== undefined) doc.setProducer(meta.producer);
  doc.setModificationDate(new Date());
  return doc.save();
}

export async function stripPdfMetadata(bytes: Uint8Array): Promise<Uint8Array> {
  return updatePdfMetadata(bytes, {
    title: "",
    author: "",
    subject: "",
    keywords: "",
    creator: "",
    producer: "",
  });
}

/** Static dictionary scan for potentially risky PDF actions/embedded content. */
export function scanPdfSecurityTokens(bytes: Uint8Array): PdfSecurityFinding[] {
  const decoder = new TextDecoder("latin1");
  const sample = decoder.decode(bytes.subarray(0, Math.min(bytes.byteLength, 8 * 1024 * 1024)));
  const checks: Array<{ token: string; regex: RegExp; severity: PdfSecurityFinding["severity"]; description: string }> = [
    { token: "/JavaScript", regex: /\/JavaScript\b/g, severity: "high", description: "Embedded PDF JavaScript action" },
    { token: "/JS", regex: /\/JS\b/g, severity: "high", description: "Shorthand PDF JavaScript entry" },
    { token: "/Launch", regex: /\/Launch\b/g, severity: "high", description: "External program launch action" },
    { token: "/OpenAction", regex: /\/OpenAction\b/g, severity: "warning", description: "Auto-triggered action on document open" },
    { token: "/AA", regex: /\/AA\b/g, severity: "warning", description: "Additional automatic event actions" },
    { token: "/EmbeddedFile", regex: /\/EmbeddedFile\b/g, severity: "warning", description: "Embedded attachment stream" },
    { token: "/RichMedia", regex: /\/RichMedia\b/g, severity: "warning", description: "Embedded multimedia object" },
    { token: "/URI", regex: /\/URI\b/g, severity: "info", description: "External web hyperlink" },
    { token: "/Encrypt", regex: /\/Encrypt\b/g, severity: "info", description: "Encryption dictionary present" },
  ];

  const findings: PdfSecurityFinding[] = [];
  for (const c of checks) {
    const matches = sample.match(c.regex);
    if (matches && matches.length > 0) {
      findings.push({
        token: c.token,
        severity: c.severity,
        count: matches.length,
        description: c.description,
      });
    }
  }
  return findings;
}

/**
 * Rebuild a clean PDF copy stripping catalog-level JavaScript/OpenAction/AA entries and metadata.
 */
export async function sanitizePdf(bytes: Uint8Array): Promise<{
  bytes: Uint8Array;
  beforeFindings: PdfSecurityFinding[];
  afterFindings: PdfSecurityFinding[];
}> {
  const beforeFindings = scanPdfSecurityTokens(bytes);
  const src = await PDFDocument.load(bytes);
  const clean = await PDFDocument.create();
  const copied = await clean.copyPages(src, src.getPageIndices());
  for (const p of copied) clean.addPage(p);
  clean.setTitle("");
  clean.setAuthor("");
  clean.setSubject("");
  clean.setKeywords([]);
  clean.setCreator("");
  clean.setProducer("Swadhyay Sanitized Export");
  const out = await clean.save({ useObjectStreams: true });
  const afterFindings = scanPdfSecurityTokens(out);
  return { bytes: out, beforeFindings, afterFindings };
}

/**
 * Real raster-downsampling PDF compression using pdfjs-dist + Canvas JPEG encoding + pdf-lib.
 * Honestly reports exact byte delta and rejects claiming savings if the output is larger.
 */
export async function compressPdf(
  bytes: Uint8Array,
  options: { scale?: number; jpegQuality?: number; grayscale?: boolean } = {},
  onProgress?: (current: number, total: number) => void
): Promise<{
  bytes: Uint8Array;
  originalBytes: number;
  compressedBytes: number;
  savedBytes: number;
  savedPercent: number;
  keptOriginal: boolean;
}> {
  const originalBytes = bytes.byteLength;
  const scale = options.scale ?? 1.25;
  const quality = options.jpegQuality ?? 0.62;
  const pdf = await openPdfJsDocument(bytes);
  try {
    const out = await PDFDocument.create();
    for (let i = 1; i <= pdf.numPages; i++) {
      onProgress?.(i, pdf.numPages);
      const page = await pdf.getPage(i);
      const origVp = page.getViewport({ scale: 1 });
      const vp = page.getViewport({ scale });
      const canvas = document.createElement("canvas");
      canvas.width = Math.max(1, Math.round(vp.width));
      canvas.height = Math.max(1, Math.round(vp.height));
      const ctx = canvas.getContext("2d");
      if (!ctx) throw new Error("Canvas context unavailable.");
      ctx.fillStyle = "#FFFFFF";
      ctx.fillRect(0, 0, canvas.width, canvas.height);
      await page.render({ canvas, canvasContext: ctx, viewport: vp }).promise;

      if (options.grayscale) {
        const img = ctx.getImageData(0, 0, canvas.width, canvas.height);
        const d = img.data;
        for (let k = 0; k < d.length; k += 4) {
          const g = Math.round(0.299 * d[k] + 0.587 * d[k + 1] + 0.114 * d[k + 2]);
          d[k] = g;
          d[k + 1] = g;
          d[k + 2] = g;
        }
        ctx.putImageData(img, 0, 0);
      }

      const jpgBlob = await new Promise<Blob>((resolve, reject) =>
        canvas.toBlob((b) => (b ? resolve(b) : reject(new Error("JPEG encode failed"))), "image/jpeg", quality)
      );
      const jpgBytes = new Uint8Array(await jpgBlob.arrayBuffer());
      const embedded = await out.embedJpg(jpgBytes);
      const p = out.addPage([origVp.width, origVp.height]);
      p.drawImage(embedded, { x: 0, y: 0, width: origVp.width, height: origVp.height });
    }
    const candidate = await out.save({ useObjectStreams: true });
    if (candidate.byteLength >= originalBytes) {
      return {
        bytes,
        originalBytes,
        compressedBytes: originalBytes,
        savedBytes: 0,
        savedPercent: 0,
        keptOriginal: true,
      };
    }
    const savedBytes = originalBytes - candidate.byteLength;
    return {
      bytes: candidate,
      originalBytes,
      compressedBytes: candidate.byteLength,
      savedBytes,
      savedPercent: Math.round((savedBytes / originalBytes) * 1000) / 10,
      keptOriginal: false,
    };
  } finally {
    await pdf.loadingTask.destroy();
  }
}

/** Convert image files (JPG/PNG/WebP) into a multi-page A4 PDF (optional grayscale scan mode). */
export async function imagesToPdf(
  files: Array<{ name: string; bytes: Uint8Array; mimeType: string }>,
  options: { grayscale?: boolean; marginPt?: number } = {}
): Promise<Uint8Array> {
  if (files.length === 0) throw new Error("Select at least 1 image.");
  const out = await PDFDocument.create();
  const pageW = 595.28;
  const pageH = 841.89;
  const margin = options.marginPt ?? 24;

  for (const f of files) {
    let imgBytes = f.bytes;
    let isPng = f.mimeType === "image/png" || f.name.toLowerCase().endsWith(".png");
    // Re-encode WebP/BMP or grayscale via canvas into JPEG/PNG
    if (options.grayscale || (!isPng && !f.mimeType.includes("jpeg") && !f.mimeType.includes("jpg"))) {
      const srcBlob = bytesToBlob(f.bytes, f.mimeType || "image/png");
      const bmp = await createImageBitmap(srcBlob);
      const canvas = document.createElement("canvas");
      canvas.width = bmp.width;
      canvas.height = bmp.height;
      const ctx = canvas.getContext("2d");
      if (!ctx) throw new Error("Canvas unavailable.");
      ctx.fillStyle = "#FFFFFF";
      ctx.fillRect(0, 0, canvas.width, canvas.height);
      ctx.drawImage(bmp, 0, 0);
      bmp.close();
      if (options.grayscale) {
        const id = ctx.getImageData(0, 0, canvas.width, canvas.height);
        for (let k = 0; k < id.data.length; k += 4) {
          const g = Math.round(0.299 * id.data[k] + 0.587 * id.data[k + 1] + 0.114 * id.data[k + 2]);
          id.data[k] = g;
          id.data[k + 1] = g;
          id.data[k + 2] = g;
        }
        ctx.putImageData(id, 0, 0);
      }
      const encoded = await new Promise<Blob>((resolve, reject) =>
        canvas.toBlob((b) => (b ? resolve(b) : reject(new Error("Image encode failed"))), "image/jpeg", 0.88)
      );
      imgBytes = new Uint8Array(await encoded.arrayBuffer());
      isPng = false;
    }

    const embedded = isPng ? await out.embedPng(imgBytes) : await out.embedJpg(imgBytes);
    const page = out.addPage([pageW, pageH]);
    const availW = pageW - margin * 2;
    const availH = pageH - margin * 2;
    const scale = Math.min(availW / embedded.width, availH / embedded.height);
    const dw = embedded.width * scale;
    const dh = embedded.height * scale;
    page.drawImage(embedded, {
      x: (pageW - dw) / 2,
      y: (pageH - dh) / 2,
      width: dw,
      height: dh,
    });
  }
  return out.save();
}

/**
 * Export Unicode-safe text (including Bengali, Sanskrit, Devanagari, Arabic!) into a real PDF
 * using browser Canvas typography shaping (complex script safe!) embedded cleanly per page.
 */
export async function unicodeTextToPdf(title: string, body: string): Promise<Uint8Array> {
  const hasNonLatin = /[^\u0000-\u00ff]/.test(`${title}\n${body}`);
  if (!hasNonLatin) {
    const doc = await PDFDocument.create();
    const font = await doc.embedFont(StandardFonts.Helvetica);
    const bold = await doc.embedFont(StandardFonts.HelveticaBold);
    const pageW = 595.28;
    const pageH = 841.89;
    const margin = 48;
    const maxW = pageW - margin * 2;
    let page = doc.addPage([pageW, pageH]);
    let y = pageH - margin;
    if (title.trim()) {
      page.drawText(title.trim(), { x: margin, y, size: 18, font: bold, color: rgb(0.06, 0.09, 0.16) });
      y -= 30;
    }
    const paragraphs = body.split(/\r?\n/);
    for (const para of paragraphs) {
      if (!para.trim()) {
        y -= 10;
        continue;
      }
      const words = para.split(/\s+/);
      let line = "";
      for (const word of words) {
        const test = line ? `${line} ${word}` : word;
        if (font.widthOfTextAtSize(test, 11) > maxW && line) {
          if (y < margin + 20) {
            page = doc.addPage([pageW, pageH]);
            y = pageH - margin;
          }
          page.drawText(line, { x: margin, y, size: 11, font, color: rgb(0.12, 0.15, 0.2) });
          y -= 16;
          line = word;
        } else {
          line = test;
        }
      }
      if (line) {
        if (y < margin + 20) {
          page = doc.addPage([pageW, pageH]);
          y = pageH - margin;
        }
        page.drawText(line, { x: margin, y, size: 11, font, color: rgb(0.12, 0.15, 0.2) });
        y -= 18;
      }
    }
    return doc.save();
  }

  // Complex-script path (Bengali / Devanagari / Arabic / mixed Unicode) via Canvas HarfBuzz shaping
  const doc = await PDFDocument.create();
  const cW = 1190; // 2x A4
  const cH = 1684;
  const padX = 96;
  const padY = 100;
  const maxW = cW - padX * 2;
  const lineH = 38;
  const bodyFont = '26px "Lora", "Hind Siliguri", "Noto Serif Devanagari", serif';
  const titleFont = 'bold 40px "Cormorant Garamond", "Hind Siliguri", serif';

  const makeCanvas = () => {
    const c = document.createElement("canvas");
    c.width = cW;
    c.height = cH;
    const ctx = c.getContext("2d")!;
    ctx.fillStyle = "#FFFFFF";
    ctx.fillRect(0, 0, cW, cH);
    return { c, ctx };
  };

  let { c: canvas, ctx } = makeCanvas();
  let y = padY + 34;

  const flushPage = async () => {
    const blob = await new Promise<Blob>((resolve, reject) =>
      canvas.toBlob((b) => (b ? resolve(b) : reject(new Error("Page encode failed"))), "image/jpeg", 0.9)
    );
    const jpg = await doc.embedJpg(new Uint8Array(await blob.arrayBuffer()));
    const page = doc.addPage([595.28, 841.89]);
    page.drawImage(jpg, { x: 0, y: 0, width: 595.28, height: 841.89 });
    const next = makeCanvas();
    canvas = next.c;
    ctx = next.ctx;
    y = padY + 30;
  };

  if (title.trim()) {
    ctx.font = titleFont;
    ctx.fillStyle = "#0F172A";
    ctx.fillText(title.trim(), padX, y, maxW);
    y += 66;
  }

  ctx.font = bodyFont;
  ctx.fillStyle = "#1E293B";
  for (const para of body.split(/\r?\n/)) {
    if (!para.trim()) {
      y += 22;
      continue;
    }
    const words = para.split(/\s+/);
    let line = "";
    for (const w of words) {
      const test = line ? `${line} ${w}` : w;
      if (ctx.measureText(test).width > maxW && line) {
        if (y > cH - padY) await flushPage();
        ctx.font = bodyFont;
        ctx.fillStyle = "#1E293B";
        ctx.fillText(line, padX, y);
        y += lineH;
        line = w;
      } else {
        line = test;
      }
    }
    if (line) {
      if (y > cH - padY) await flushPage();
      ctx.font = bodyFont;
      ctx.fillStyle = "#1E293B";
      ctx.fillText(line, padX, y);
      y += lineH + 8;
    }
  }
  await flushPage();
  return doc.save();
}

/** Burn vector annotations, sticky notes, and visual signature stamps into a new saved PDF copy. */
export async function burnAnnotationsToPdf(
  bytes: Uint8Array,
  annotationsByPage: Record<number, PageAnnotation[]>
): Promise<Uint8Array> {
  const doc = await PDFDocument.load(bytes);
  const font = await doc.embedFont(StandardFonts.Helvetica);

  for (const [pageKey, list] of Object.entries(annotationsByPage)) {
    const pageIndex = Number(pageKey);
    if (!list || list.length === 0 || pageIndex < 0 || pageIndex >= doc.getPageCount()) continue;
    const page = doc.getPage(pageIndex);
    const { width, height } = page.getSize();
    const toPdfY = (ny: number) => height - ny * height;

    for (const ann of list) {
      const col = hexToRgb(ann.color);
      const opacity = Math.min(1, Math.max(0.08, ann.opacity));
      if ((ann.kind === "pen" || ann.kind === "highlighter") && ann.points.length >= 2) {
        for (let i = 1; i < ann.points.length; i++) {
          page.drawLine({
            start: { x: ann.points[i - 1].x * width, y: toPdfY(ann.points[i - 1].y) },
            end: { x: ann.points[i].x * width, y: toPdfY(ann.points[i].y) },
            thickness: ann.strokeWidth,
            color: col,
            opacity: ann.kind === "highlighter" ? Math.min(opacity, 0.35) : opacity,
          });
        }
      } else if (ann.kind === "rect" && ann.points.length >= 2) {
        const [a, b] = ann.points;
        const x = Math.min(a.x, b.x) * width;
        const yTop = Math.min(a.y, b.y) * height;
        const w = Math.abs(b.x - a.x) * width;
        const h = Math.abs(b.y - a.y) * height;
        page.drawRectangle({
          x,
          y: height - yTop - h,
          width: w,
          height: h,
          borderColor: col,
          borderWidth: ann.strokeWidth,
          borderOpacity: opacity,
        });
      } else if (ann.kind === "circle" && ann.points.length >= 2) {
        const [a, b] = ann.points;
        const cx = ((a.x + b.x) / 2) * width;
        const cy = toPdfY((a.y + b.y) / 2);
        page.drawEllipse({
          x: cx,
          y: cy,
          xScale: (Math.abs(b.x - a.x) * width) / 2,
          yScale: (Math.abs(b.y - a.y) * height) / 2,
          borderColor: col,
          borderWidth: ann.strokeWidth,
          borderOpacity: opacity,
        });
      } else if ((ann.kind === "line" || ann.kind === "arrow") && ann.points.length >= 2) {
        const [a, b] = ann.points;
        page.drawLine({
          start: { x: a.x * width, y: toPdfY(a.y) },
          end: { x: b.x * width, y: toPdfY(b.y) },
          thickness: ann.strokeWidth,
          color: col,
          opacity,
        });
      } else if (ann.kind === "note" && ann.text && ann.points.length >= 1) {
        const pt = ann.points[0];
        const safe = safeWinAnsi(ann.text.slice(0, 80)).text;
        const boxW = Math.min(width * 0.45, Math.max(90, safe.length * 5.2 + 16));
        const boxH = 24;
        const x = Math.min(width - boxW - 8, Math.max(8, pt.x * width));
        const y = Math.min(height - boxH - 8, Math.max(8, toPdfY(pt.y) - boxH));
        page.drawRectangle({
          x,
          y,
          width: boxW,
          height: boxH,
          color: rgb(1, 0.96, 0.78),
          borderColor: rgb(0.75, 0.55, 0.1),
          borderWidth: 1,
        });
        page.drawText(safe, { x: x + 6, y: y + 8, size: 8.5, font, color: rgb(0.15, 0.12, 0.08) });
      } else if (ann.kind === "signature" && ann.imageDataUrl && ann.points.length >= 1) {
        const base64 = ann.imageDataUrl.split(",")[1];
        if (!base64) continue;
        const bin = atob(base64);
        const png = new Uint8Array(bin.length);
        for (let k = 0; k < bin.length; k++) png[k] = bin.charCodeAt(k);
        const embedded = await doc.embedPng(png);
        const drawW = width * (ann.widthRatio ?? 0.28);
        const drawH = drawW * (embedded.height / Math.max(1, embedded.width));
        const pt = ann.points[0];
        page.drawImage(embedded, {
          x: Math.max(8, Math.min(width - drawW - 8, pt.x * width)),
          y: Math.max(8, Math.min(height - drawH - 8, toPdfY(pt.y) - drawH)),
          width: drawW,
          height: drawH,
        });
      }
    }
  }
  return doc.save();
}

export async function compareTwoPdfs(
  a: Uint8Array,
  b: Uint8Array
): Promise<{
  pagesA: number;
  pagesB: number;
  sizeA: number;
  sizeB: number;
  firstPageSizeA: string;
  firstPageSizeB: string;
  differentPages: number[];
}> {
  const [docA, docB] = await Promise.all([extractPdfAllText(a), extractPdfAllText(b)]);
  const [pA, pB] = await Promise.all([PDFDocument.load(a), PDFDocument.load(b)]);
  const fmt = (d: PDFDocument) => {
    if (d.getPageCount() === 0) return "0 × 0 pt";
    const s = d.getPage(0).getSize();
    return `${Math.round(s.width)} × ${Math.round(s.height)} pt`;
  };
  const max = Math.max(docA.pages.length, docB.pages.length);
  const diff: number[] = [];
  for (let i = 0; i < max; i++) {
    if ((docA.pages[i] ?? "") !== (docB.pages[i] ?? "")) diff.push(i + 1);
  }
  return {
    pagesA: pA.getPageCount(),
    pagesB: pB.getPageCount(),
    sizeA: a.byteLength,
    sizeB: b.byteLength,
    firstPageSizeA: fmt(pA),
    firstPageSizeB: fmt(pB),
    differentPages: diff,
  };
}
