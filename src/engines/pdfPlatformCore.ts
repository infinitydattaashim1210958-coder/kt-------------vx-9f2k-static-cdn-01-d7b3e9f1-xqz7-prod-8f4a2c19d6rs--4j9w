import {
  PDFArray,
  PDFBool,
  PDFCheckBox,
  PDFDict,
  PDFDocument,
  PDFDropdown,
  PDFHexString,
  PDFName,
  PDFOptionList,
  PDFRadioGroup,
  PDFRawStream,
  PDFSignature,
  PDFString,
  PDFTextField,
  StandardFonts,
  decodePDFRawStream,
  degrees,
  rgb,
  PDFButton,
} from "pdf-lib";
import type {
  AcroFormFieldInfo,
  AcroFormInspectionResult,
  EmbeddedAttachmentInfo,
  PdfJobRecord,
  PdfValidationResult,
} from "../types/pdfPlatform.ts";
import { hasPdfMagicBytes, sanitizeFilename } from "./securityGuards.ts";
import { parseCsv, serializeCsv } from "./officeEngine.ts";

/* ============================================================================
   Helpers
   ============================================================================ */

function hexToRgbColor(hex: string) {
  const m = hex.replace("#", "").trim();
  const full = m.length === 3 ? m.split("").map((c) => c + c).join("") : m;
  const num = Number.parseInt(full || "000000", 16);
  return rgb(((num >> 16) & 255) / 255, ((num >> 8) & 255) / 255, (num & 255) / 255);
}

function safeLatin(text: string): { text: string; replaced: boolean } {
  let replaced = false;
  let out = "";
  for (const ch of text) {
    const code = ch.codePointAt(0) ?? 0;
    if (code === 9 || code === 10 || code === 13 || (code >= 32 && code <= 255)) {
      out += ch;
    } else {
      replaced = true;
      out += "?";
    }
  }
  return { text: out, replaced };
}

function parseRangeTokens(spec: string, pageCount: number): number[] {
  if (!spec.trim() || pageCount <= 0) return Array.from({ length: pageCount }, (_, i) => i);
  const seen = new Set<number>();
  const out: number[] = [];
  for (const raw of spec.split(/[,;]+/)) {
    const token = raw.trim();
    if (!token) continue;
    const m = token.match(/^(\d*)\s*-\s*(\d*)$/);
    if (m && (m[1] || m[2])) {
      const start = m[1] ? Number(m[1]) : 1;
      const end = m[2] ? Number(m[2]) : pageCount;
      const step = start <= end ? 1 : -1;
      const cs = Math.min(Math.max(start, 1), pageCount);
      const ce = Math.min(Math.max(end, 1), pageCount);
      for (let p = cs; step > 0 ? p <= ce : p >= ce; p += step) {
        if (!seen.has(p - 1)) {
          seen.add(p - 1);
          out.push(p - 1);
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

function decodePdfTextValue(val: unknown): string {
  if (val instanceof PDFString) return val.decodeText();
  if (val instanceof PDFHexString) return val.decodeText();
  if (val && typeof val === "object" && "toString" in val) return String(val.toString()).replace(/^\//, "");
  return "";
}

export function extractPdfHeaderVersion(bytes: Uint8Array): string {
  const head = new TextDecoder("latin1").decode(bytes.subarray(0, 16));
  const match = head.match(/%PDF-(\d+\.\d+)/);
  return match ? match[1] : "unknown";
}

export function createJobRecord(
  operationId: string,
  operationName: string,
  engineId: string,
  inputNames: string[]
): PdfJobRecord {
  return {
    jobId: `job_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
    operationId,
    operationName,
    inputNames: inputNames.map((n) => sanitizeFilename(n)),
    engineId,
    status: "running",
    startedAt: Date.now(),
    warnings: [],
  };
}

export function finalizeJobRecord(
  job: PdfJobRecord,
  patch: Partial<Pick<PdfJobRecord, "status" | "outputName" | "outputBytes" | "errorMessage" | "warnings" | "validationSummary">>
): PdfJobRecord {
  const finishedAt = Date.now();
  return {
    ...job,
    ...patch,
    finishedAt,
    durationMs: Math.max(0, finishedAt - job.startedAt),
    warnings: patch.warnings ?? job.warnings,
  };
}

/* ============================================================================
   1. Validation & Repair (Category 9)
   ============================================================================ */

export async function validatePdfStructure(bytes: Uint8Array): Promise<PdfValidationResult> {
  const warnings: string[] = [];
  const errors: string[] = [];
  const headerVersion = extractPdfHeaderVersion(bytes);

  if (!hasPdfMagicBytes(bytes)) {
    return {
      valid: false,
      headerVersion,
      pageCount: 0,
      fileSizeBytes: bytes.byteLength,
      firstPageSize: "0 × 0 pt",
      warnings,
      errors: ["Missing %PDF- magic header signature."],
    };
  }

  try {
    const doc = await PDFDocument.load(bytes, { ignoreEncryption: true });
    const count = doc.getPageCount();
    if (doc.isEncrypted) {
      warnings.push("PDF has an encryption dictionary; some editing operations may require decrypting first.");
    }
    if (count === 0) {
      errors.push("PDF parsed but contains zero pages.");
    }
    const first = count > 0 ? doc.getPage(0).getSize() : { width: 0, height: 0 };
    return {
      valid: errors.length === 0,
      headerVersion,
      pageCount: count,
      fileSizeBytes: bytes.byteLength,
      firstPageSize: `${Math.round(first.width)} × ${Math.round(first.height)} pt`,
      warnings,
      errors,
    };
  } catch (e) {
    return {
      valid: false,
      headerVersion,
      pageCount: 0,
      fileSizeBytes: bytes.byteLength,
      firstPageSize: "0 × 0 pt",
      warnings,
      errors: [e instanceof Error ? e.message : "Failed to parse PDF structure."],
    };
  }
}

export async function repairRebuildPdf(bytes: Uint8Array): Promise<{
  bytes: Uint8Array;
  recoveredPages: number;
  skippedPages: number;
  warnings: string[];
}> {
  const warnings: string[] = [];
  const src = await PDFDocument.load(bytes, { ignoreEncryption: true, throwOnInvalidObject: false });
  const total = src.getPageCount();
  if (src.isEncrypted) {
    warnings.push("Source PDF is encrypted; copied accessible objects only.");
  }
  const out = await PDFDocument.create();
  let recoveredPages = 0;
  let skippedPages = 0;

  for (let i = 0; i < total; i++) {
    try {
      const [page] = await out.copyPages(src, [i]);
      out.addPage(page);
      recoveredPages++;
    } catch {
      skippedPages++;
      warnings.push(`Page ${i + 1} could not be copied due to damaged object references.`);
    }
  }
  if (recoveredPages === 0) {
    throw new Error("No readable pages could be recovered from this PDF.");
  }
  out.setProducer("Swadhyay Structural Rebuild");
  out.setModificationDate(new Date());
  const rebuilt = await out.save({ useObjectStreams: true });
  return { bytes: rebuilt, recoveredPages, skippedPages, warnings };
}

/* ============================================================================
   2. Organization: Odd/Even, Booklet, Bates, Resize, Insert (Category 2)
   ============================================================================ */

export async function splitOddEvenPdf(bytes: Uint8Array, mode: "odd" | "even"): Promise<Uint8Array> {
  const src = await PDFDocument.load(bytes);
  const indices = src
    .getPageIndices()
    .filter((idx) => (mode === "odd" ? idx % 2 === 0 : idx % 2 === 1));
  if (indices.length === 0) {
    throw new Error(`No ${mode} pages exist in a ${src.getPageCount()}-page document.`);
  }
  const out = await PDFDocument.create();
  const copied = await out.copyPages(src, indices);
  for (const p of copied) out.addPage(p);
  return out.save();
}

/**
 * True saddle-stitch 2-up booklet imposition.
 * Pads total page count to a multiple of 4 with blank sheets, then orders spreads as:
 * Sheet 1 front: [N, 1], back: [2, N-1], etc.
 */
export async function createBookletPdf(bytes: Uint8Array): Promise<{
  bytes: Uint8Array;
  originalPages: number;
  paddedPages: number;
  sheetSides: number;
}> {
  const src = await PDFDocument.load(bytes);
  const originalPages = src.getPageCount();
  if (originalPages === 0) throw new Error("PDF has no pages.");
  const paddedPages = Math.ceil(originalPages / 4) * 4;
  const out = await PDFDocument.create();
  const sheetW = 841.89; // Landscape A4
  const sheetH = 595.28;
  const halfW = sheetW / 2;
  const margin = 12;

  const embedded = await out.embedPdf(src, src.getPageIndices());

  const drawSlot = (sheet: ReturnType<PDFDocument["addPage"]>, pageNum1Based: number, side: "left" | "right") => {
    const idx = pageNum1Based - 1;
    if (idx < 0 || idx >= embedded.length) return; // padded blank page
    const ep = embedded[idx];
    const availW = halfW - margin * 2;
    const availH = sheetH - margin * 2;
    const scale = Math.min(availW / ep.width, availH / ep.height);
    const dw = ep.width * scale;
    const dh = ep.height * scale;
    const xBase = side === "left" ? 0 : halfW;
    sheet.drawPage(ep, {
      x: xBase + (halfW - dw) / 2,
      y: (sheetH - dh) / 2,
      width: dw,
      height: dh,
    });
  };

  let low = 1;
  let high = paddedPages;
  let sheetSides = 0;
  let front = true;
  while (low < high) {
    const sheet = out.addPage([sheetW, sheetH]);
    // Subtle fold line
    sheet.drawLine({
      start: { x: halfW, y: 8 },
      end: { x: halfW, y: sheetH - 8 },
      thickness: 0.4,
      color: rgb(0.75, 0.72, 0.68),
      opacity: 0.5,
    });
    if (front) {
      drawSlot(sheet, high, "left");
      drawSlot(sheet, low, "right");
    } else {
      drawSlot(sheet, low, "left");
      drawSlot(sheet, high, "right");
    }
    front = !front;
    low++;
    high--;
    sheetSides++;
  }

  return { bytes: await out.save(), originalPages, paddedPages, sheetSides };
}

export async function addBatesNumbersToPdf(
  bytes: Uint8Array,
  options: {
    prefix?: string;
    suffix?: string;
    startNumber?: number;
    digits?: number;
    position?: "bottom-right" | "bottom-left" | "top-right" | "top-left";
    fontSize?: number;
  } = {}
): Promise<{ bytes: Uint8Array; firstLabel: string; lastLabel: string }> {
  const doc = await PDFDocument.load(bytes);
  const font = await doc.embedFont(StandardFonts.CourierBold);
  const prefix = safeLatin(options.prefix ?? "SWAD-").text;
  const suffix = safeLatin(options.suffix ?? "").text;
  const start = Math.max(0, Math.floor(options.startNumber ?? 1));
  const digits = Math.min(10, Math.max(3, Math.floor(options.digits ?? 6)));
  const size = Math.min(18, Math.max(7, options.fontSize ?? 9));
  const pos = options.position ?? "bottom-right";

  const pages = doc.getPages();
  let firstLabel = "";
  let lastLabel = "";
  pages.forEach((page, i) => {
    const numStr = String(start + i).padStart(digits, "0");
    const label = `${prefix}${numStr}${suffix}`;
    if (i === 0) firstLabel = label;
    if (i === pages.length - 1) lastLabel = label;
    const { width, height } = page.getSize();
    const tw = font.widthOfTextAtSize(label, size);
    const x = pos.endsWith("right") ? Math.max(12, width - tw - 24) : 24;
    const y = pos.startsWith("top") ? Math.max(12, height - 22) : 16;
    page.drawText(label, { x, y, size, font, color: rgb(0.2, 0.18, 0.15) });
  });

  return { bytes: await doc.save(), firstLabel, lastLabel };
}

export const PAGE_SIZE_PRESETS: Record<"A4" | "Letter" | "Legal", [number, number]> = {
  A4: [595.28, 841.89],
  Letter: [612, 792],
  Legal: [612, 1008],
};

export async function resizeStandardizePages(
  bytes: Uint8Array,
  preset: "A4" | "Letter" | "Legal" = "A4",
  orientation: "portrait" | "landscape" = "portrait"
): Promise<Uint8Array> {
  const src = await PDFDocument.load(bytes);
  const out = await PDFDocument.create();
  const [bw, bh] = PAGE_SIZE_PRESETS[preset];
  const targetW = orientation === "portrait" ? bw : bh;
  const targetH = orientation === "portrait" ? bh : bw;
  const embedded = await out.embedPdf(src, src.getPageIndices());
  for (const ep of embedded) {
    const page = out.addPage([targetW, targetH]);
    const scale = Math.min(targetW / ep.width, targetH / ep.height);
    const dw = ep.width * scale;
    const dh = ep.height * scale;
    page.drawPage(ep, {
      x: (targetW - dw) / 2,
      y: (targetH - dh) / 2,
      width: dw,
      height: dh,
    });
  }
  return out.save();
}

export async function insertPdfPagesIntoPdf(
  baseBytes: Uint8Array,
  insertBytes: Uint8Array,
  afterPageIndex: number // 0 = before page 1; -1 or >= count = append at end
): Promise<Uint8Array> {
  const base = await PDFDocument.load(baseBytes);
  const extra = await PDFDocument.load(insertBytes);
  const copied = await base.copyPages(extra, extra.getPageIndices());
  const pos = afterPageIndex < 0 ? base.getPageCount() : Math.min(afterPageIndex, base.getPageCount());
  copied.forEach((p, idx) => base.insertPage(pos + idx, p));
  return base.save();
}

/* ============================================================================
   3. Editing Overlays: Image Watermark, BG Tint, Text Box, Strip Annots (Cat 3/4)
   ============================================================================ */

export async function addImageWatermarkOrOverlay(
  bytes: Uint8Array,
  imageBytes: Uint8Array,
  mimeType: string,
  options: {
    opacity?: number;
    widthRatio?: number;
    position?: "center" | "top-right" | "bottom-right" | "bottom-left";
    angle?: number;
    pageRange?: string;
  } = {}
): Promise<Uint8Array> {
  const doc = await PDFDocument.load(bytes);
  const isPng = mimeType.toLowerCase().includes("png");
  const img = isPng ? await doc.embedPng(imageBytes) : await doc.embedJpg(imageBytes);
  const opacity = Math.min(1, Math.max(0.05, options.opacity ?? 0.35));
  const widthRatio = Math.min(0.95, Math.max(0.08, options.widthRatio ?? 0.3));
  const pos = options.position ?? "center";
  const angle = options.angle ?? 0;
  const targets = parseRangeTokens(options.pageRange ?? "", doc.getPageCount());

  for (const idx of targets) {
    const page = doc.getPage(idx);
    const { width, height } = page.getSize();
    const dw = width * widthRatio;
    const dh = dw * (img.height / Math.max(1, img.width));
    let x = (width - dw) / 2;
    let y = (height - dh) / 2;
    if (pos === "top-right") {
      x = Math.max(16, width - dw - 24);
      y = Math.max(16, height - dh - 24);
    } else if (pos === "bottom-right") {
      x = Math.max(16, width - dw - 24);
      y = 24;
    } else if (pos === "bottom-left") {
      x = 24;
      y = 24;
    }
    page.drawImage(img, { x, y, width: dw, height: dh, opacity, rotate: degrees(angle) });
  }
  return doc.save();
}

export async function addBackgroundTintToPdf(
  bytes: Uint8Array,
  hexColor = "#FAF8F3",
  opacity = 0.35
): Promise<Uint8Array> {
  const src = await PDFDocument.load(bytes);
  const out = await PDFDocument.create();
  const col = hexToRgbColor(hexColor);
  const embedded = await out.embedPdf(src, src.getPageIndices());
  for (const ep of embedded) {
    const page = out.addPage([ep.width, ep.height]);
    page.drawRectangle({ x: 0, y: 0, width: ep.width, height: ep.height, color: col, opacity: Math.min(1, Math.max(0.05, opacity)) });
    page.drawPage(ep, { x: 0, y: 0, width: ep.width, height: ep.height });
  }
  return out.save();
}

export async function addTextOverlayBox(
  bytes: Uint8Array,
  pageIndex: number,
  text: string,
  options: { x?: number; y?: number; fontSize?: number; color?: string; withBox?: boolean } = {}
): Promise<Uint8Array> {
  const doc = await PDFDocument.load(bytes);
  if (doc.getPageCount() === 0) throw new Error("PDF has no pages.");
  const safeIdx = Math.min(Math.max(0, pageIndex), doc.getPageCount() - 1);
  const page = doc.getPage(safeIdx);
  const { width, height } = page.getSize();
  const { text: clean, replaced } = safeLatin(text.trim() || "Overlay Note");
  if (replaced) {
    throw new Error("Standard PDF overlay font supports Latin characters only. Use image overlay for Bengali/Devanagari.");
  }
  const font = await doc.embedFont(StandardFonts.Helvetica);
  const size = Math.min(48, Math.max(8, options.fontSize ?? 12));
  const x = Math.min(Math.max(12, options.x ?? 48), width - 48);
  const y = Math.min(Math.max(20, options.y ?? height - 64), height - 20);
  const lines = clean.split(/\r?\n/);
  const maxW = Math.max(...lines.map((l) => font.widthOfTextAtSize(l, size)), 60);
  const lineH = size * 1.35;
  const totalH = lines.length * lineH;

  if (options.withBox) {
    page.drawRectangle({
      x: x - 6,
      y: y - totalH + size - 6,
      width: Math.min(width - x - 6, maxW + 14),
      height: totalH + 12,
      color: rgb(0.99, 0.98, 0.95),
      borderColor: rgb(0.7, 0.3, 0.12),
      borderWidth: 0.8,
      opacity: 0.96,
    });
  }
  const col = hexToRgbColor(options.color ?? "#1C1A16");
  lines.forEach((line, idx) => {
    page.drawText(line, { x, y: y - idx * lineH, size, font, color: col });
  });
  return doc.save();
}

export async function removeAllAnnotationsFromPdf(bytes: Uint8Array): Promise<{ bytes: Uint8Array; removedCount: number }> {
  const doc = await PDFDocument.load(bytes);
  let removedCount = 0;
  for (const page of doc.getPages()) {
    const annots = page.node.lookup(PDFName.of("Annots"));
    if (annots instanceof PDFArray) {
      removedCount += annots.size();
    }
    page.node.delete(PDFName.of("Annots"));
  }
  return { bytes: await doc.save(), removedCount };
}

/* ============================================================================
   4. Interactive AcroForms (Category 5)
   ============================================================================ */

export async function createSampleAcroFormPdf(): Promise<Uint8Array> {
  const doc = await PDFDocument.create();
  doc.setTitle("Swadhyay Interactive Form Sample");
  const font = await doc.embedFont(StandardFonts.Helvetica);
  const bold = await doc.embedFont(StandardFonts.HelveticaBold);
  const page = doc.addPage([595.28, 841.89]);
  const form = doc.getForm();

  page.drawText("Swadhyay Interactive Study Form (AcroForm)", { x: 48, y: 780, size: 18, font: bold, color: rgb(0.11, 0.1, 0.09) });
  page.drawText("Fill, inspect, or flatten this real PDF form locally in Dockyard.", { x: 48, y: 756, size: 11, font, color: rgb(0.39, 0.36, 0.32) });

  page.drawText("Reader Name", { x: 48, y: 705, size: 11, font: bold });
  const nameField = form.createTextField("reader_name");
  nameField.setText("Swadhyay Reader");
  nameField.addToPage(page, { x: 48, y: 672, width: 320, height: 26 });

  page.drawText("Primary Corpus", { x: 48, y: 632, size: 11, font: bold });
  const corpusField = form.createDropdown("primary_corpus");
  corpusField.addOptions(["Rigveda", "Yajurveda", "Samaveda", "Atharvaveda", "Bhagavad Gita", "Ramayana"]);
  corpusField.select("Bhagavad Gita");
  corpusField.addToPage(page, { x: 48, y: 598, width: 240, height: 26 });

  page.drawText("Include Sanskrit Notes", { x: 76, y: 552, size: 11, font });
  const notesCb = form.createCheckBox("include_sanskrit");
  notesCb.check();
  notesCb.addToPage(page, { x: 48, y: 546, width: 18, height: 18 });

  page.drawText("Study Notes Summary", { x: 48, y: 506, size: 11, font: bold });
  const summaryField = form.createTextField("study_notes");
  summaryField.enableMultiline();
  summaryField.setText("Entered locally in Swadhyay.");
  summaryField.addToPage(page, { x: 48, y: 416, width: 490, height: 82 });

  return doc.save();
}

export async function inspectAcroForms(bytes: Uint8Array): Promise<AcroFormInspectionResult> {
  const doc = await PDFDocument.load(bytes, { ignoreEncryption: true });
  const acroDict = doc.catalog.lookup(PDFName.of("AcroForm"));
  const hasXfa = acroDict instanceof PDFDict && acroDict.has(PDFName.of("XFA"));
  const warnings: string[] = [];
  if (hasXfa) {
    warnings.push("XFA form dictionary detected. Browser-native pdf-lib supports AcroForm fields only; XFA editing is not supported.");
  }

  let fields: AcroFormFieldInfo[] = [];
  try {
    const form = doc.getForm();
    fields = form.getFields().map((f) => {
      const name = f.getName();
      const readOnly = f.isReadOnly();
      const required = f.isRequired();
      if (f instanceof PDFTextField) {
        return { name, type: "text", value: f.getText() ?? "", readOnly, required };
      }
      if (f instanceof PDFCheckBox) {
        return { name, type: "checkbox", value: f.isChecked() ? "true" : "false", checked: f.isChecked(), readOnly, required };
      }
      if (f instanceof PDFDropdown) {
        return { name, type: "dropdown", value: f.getSelected().join(", "), options: f.getOptions(), readOnly, required };
      }
      if (f instanceof PDFRadioGroup) {
        return { name, type: "radio", value: f.getSelected() ?? "", options: f.getOptions(), readOnly, required };
      }
      if (f instanceof PDFOptionList) {
        return { name, type: "optionlist", value: f.getSelected().join(", "), options: f.getOptions(), readOnly, required };
      }
      if (f instanceof PDFButton) {
        return { name, type: "button", value: "", readOnly, required };
      }
      if (f instanceof PDFSignature) {
        return { name, type: "signature", value: "[Signature Field]", readOnly, required };
      }
      return { name, type: "unknown", value: "", readOnly, required };
    });
  } catch {
    warnings.push("Could not enumerate AcroForm fields (document may be encrypted or malformed).");
  }

  return { hasAcroForm: Boolean(acroDict), hasXfa, fields, warnings };
}

export async function fillAcroFormFields(
  bytes: Uint8Array,
  values: Record<string, string | boolean>
): Promise<{ bytes: Uint8Array; updatedCount: number }> {
  const doc = await PDFDocument.load(bytes);
  const form = doc.getForm();
  let updatedCount = 0;

  for (const field of form.getFields()) {
    const key = field.getName();
    if (!(key in values)) continue;
    const raw = values[key];
    if (field instanceof PDFTextField && typeof raw === "string") {
      field.setText(safeLatin(raw).text);
      updatedCount++;
    } else if (field instanceof PDFCheckBox) {
      if (raw === true || raw === "true") field.check();
      else field.uncheck();
      updatedCount++;
    } else if (field instanceof PDFDropdown && typeof raw === "string" && field.getOptions().includes(raw)) {
      field.select(raw);
      updatedCount++;
    } else if (field instanceof PDFRadioGroup && typeof raw === "string" && field.getOptions().includes(raw)) {
      field.select(raw);
      updatedCount++;
    }
  }
  return { bytes: await doc.save(), updatedCount };
}

export async function flattenAcroForms(bytes: Uint8Array): Promise<Uint8Array> {
  const doc = await PDFDocument.load(bytes);
  const form = doc.getForm();
  form.flatten();
  return doc.save();
}

/* ============================================================================
   5. Embedded Attachments (Category 10)
   ============================================================================ */

export async function addEmbeddedAttachment(
  pdfBytes: Uint8Array,
  fileName: string,
  fileBytes: Uint8Array,
  options: { mimeType?: string; description?: string } = {}
): Promise<Uint8Array> {
  const doc = await PDFDocument.load(pdfBytes);
  const safeName = sanitizeFilename(fileName, "attachment.bin");
  await doc.attach(fileBytes, safeName, {
    mimeType: options.mimeType || "application/octet-stream",
    description: options.description || "Attached locally in Swadhyay Dockyard",
    creationDate: new Date(),
    modificationDate: new Date(),
  });
  return doc.save();
}

export async function inspectEmbeddedAttachments(pdfBytes: Uint8Array): Promise<Array<EmbeddedAttachmentInfo & { data: Uint8Array }>> {
  const doc = await PDFDocument.load(pdfBytes, { ignoreEncryption: true });
  const namesDict = doc.catalog.lookupMaybe(PDFName.of("Names"), PDFDict);
  if (!namesDict) return [];
  const efTree = namesDict.lookupMaybe(PDFName.of("EmbeddedFiles"), PDFDict);
  if (!efTree) return [];

  const collected: Array<EmbeddedAttachmentInfo & { data: Uint8Array }> = [];
  const visitNode = (node: PDFDict) => {
    const namesArr = node.lookupMaybe(PDFName.of("Names"), PDFArray);
    if (namesArr) {
      for (let i = 0; i + 1 < namesArr.size(); i += 2) {
        const keyName = decodePdfTextValue(namesArr.lookup(i)) || `attachment_${collected.length + 1}`;
        const fileSpec = namesArr.lookupMaybe(i + 1, PDFDict);
        if (!fileSpec) continue;
        const name =
          decodePdfTextValue(fileSpec.lookup(PDFName.of("UF"))) ||
          decodePdfTextValue(fileSpec.lookup(PDFName.of("F"))) ||
          keyName;
        const description = decodePdfTextValue(fileSpec.lookup(PDFName.of("Desc")));
        const efDict = fileSpec.lookupMaybe(PDFName.of("EF"), PDFDict);
        const ufCandidate = efDict?.lookup(PDFName.of("UF"));
        const fCandidate = efDict?.lookup(PDFName.of("F"));
        const rawStream =
          ufCandidate instanceof PDFRawStream
            ? ufCandidate
            : fCandidate instanceof PDFRawStream
              ? fCandidate
              : undefined;
        if (!rawStream) continue;
        let data: Uint8Array;
        try {
          data = decodePDFRawStream(rawStream).decode();
        } catch {
          data = rawStream.getContents();
        }
        const subtype = rawStream.dict.lookup(PDFName.of("Subtype"));
        collected.push({
          name: sanitizeFilename(name, `attachment_${collected.length + 1}`),
          sizeBytes: data.byteLength,
          description,
          mimeType: subtype ? decodePdfTextValue(subtype).replace(/#2F/gi, "/") : "application/octet-stream",
          data,
        });
      }
    }
    const kids = node.lookupMaybe(PDFName.of("Kids"), PDFArray);
    if (kids) {
      for (let k = 0; k < kids.size(); k++) {
        const kid = kids.lookupMaybe(k, PDFDict);
        if (kid) visitNode(kid);
      }
    }
  };
  visitNode(efTree);
  return collected;
}

/* ============================================================================
   6. Security, Signatures & Accessibility Audits (Cat 6, 7, 11)
   ============================================================================ */

export async function inspectPdfSecurityAndSignatures(bytes: Uint8Array) {
  const sample = new TextDecoder("latin1").decode(bytes.subarray(0, Math.min(bytes.byteLength, 8 * 1024 * 1024)));
  const checks: Array<{ token: string; regex: RegExp; severity: "info" | "warning" | "high"; description: string }> = [
    { token: "/JavaScript", regex: /\/JavaScript\b/g, severity: "high", description: "Embedded PDF JavaScript action" },
    { token: "/JS", regex: /\/JS\b/g, severity: "high", description: "Shorthand PDF JavaScript entry" },
    { token: "/Launch", regex: /\/Launch\b/g, severity: "high", description: "External program launch action" },
    { token: "/OpenAction", regex: /\/OpenAction\b/g, severity: "warning", description: "Auto-triggered action on document open" },
    { token: "/AA", regex: /\/AA\b/g, severity: "warning", description: "Additional automatic event actions" },
    { token: "/EmbeddedFile", regex: /\/EmbeddedFile\b/g, severity: "warning", description: "Embedded attachment stream" },
    { token: "/RichMedia", regex: /\/RichMedia\b/g, severity: "warning", description: "Embedded multimedia object" },
    { token: "/URI", regex: /\/URI\b/g, severity: "info", description: "External web hyperlink" },
    { token: "/Encrypt", regex: /\/Encrypt\b/g, severity: "info", description: "Encryption dictionary present" },
    { token: "/XFA", regex: /\/XFA\b/g, severity: "warning", description: "Adobe XFA dynamic form stream" },
  ];

  const securityTokens = checks.flatMap((c) => {
    const m = sample.match(c.regex);
    return m && m.length > 0 ? [{ token: c.token, severity: c.severity, count: m.length, description: c.description }] : [];
  });

  const sigMatches = sample.match(/\/Type\s*\/Sig\b|\/FT\s*\/Sig\b/g) ?? [];
  const byteRanges = sample.match(/\/ByteRange\s*\[/g) ?? [];
  const subFilters = Array.from(new Set(Array.from(sample.matchAll(/\/SubFilter\s*\/([A-Za-z0-9._-]+)/g), (m) => m[1])));
  const hasSignatureFields = sigMatches.length > 0 || byteRanges.length > 0;

  return {
    securityTokens,
    signatureSummary: {
      hasSignatureFields,
      sigDictCount: sigMatches.length,
      byteRangeCount: byteRanges.length,
      subFilters,
      cryptographicVerificationStatus: (hasSignatureFields ? "present_unverified" : "not_signed") as
        | "not_signed"
        | "present_unverified",
      note: hasSignatureFields
        ? "Signature dictionary detected. Cryptographic chain/revocation verification is NOT performed in browser-only mode; verify with a trusted PKCS#7/PAdES verifier (e.g., Acrobat, Okular/NSS, or OpenSSL)."
        : "No cryptographic digital signature dictionary (/Sig or /ByteRange) found in this PDF.",
    },
  };
}

export async function analyzePdfAccessibility(bytes: Uint8Array) {
  const doc = await PDFDocument.load(bytes, { ignoreEncryption: true });
  const markInfo = doc.catalog.lookupMaybe(PDFName.of("MarkInfo"), PDFDict);
  const markedVal = markInfo?.lookup(PDFName.of("Marked"));
  const isTagged = markedVal instanceof PDFBool ? markedVal.asBoolean() : false;
  const hasStructTree = doc.catalog.has(PDFName.of("StructTreeRoot"));
  const langVal = doc.catalog.lookup(PDFName.of("Lang"));
  const language = decodePdfTextValue(langVal);
  const hasLanguageTag = Boolean(language.trim());
  const hasTitle = Boolean((doc.getTitle() ?? "").trim());

  const issues: string[] = [];
  if (!isTagged) issues.push("Missing /MarkInfo << /Marked true >> flag (untagged PDF).");
  if (!hasStructTree) issues.push("Missing /StructTreeRoot logical reading-order structure tree.");
  if (!hasLanguageTag) issues.push("Missing /Lang document language tag (e.g. en, bn, sa).");
  if (!hasTitle) issues.push("Missing document Title metadata.");

  const scorePercent = [isTagged, hasStructTree, hasLanguageTag, hasTitle].filter(Boolean).length * 25;
  return {
    isTagged,
    hasStructTree,
    hasLanguageTag,
    language,
    hasTitle,
    scorePercent,
    issues,
    note: "Static structural inspection only — this analyzer does NOT perform full PDF/UA-1 (veraPDF) validation or auto-tagging repair.",
  };
}

/* ============================================================================
   7. Pure Conversion Helpers: CSV→PDF, PDF→JSON, PDF→HTML, PDF→CSV (Cat 1)
   ============================================================================ */

export async function csvToPdf(csvText: string, title = "CSV Table Export"): Promise<Uint8Array> {
  const rows = parseCsv(csvText).filter((r) => r.some((cell) => cell.trim() !== ""));
  if (rows.length === 0) throw new Error("CSV contains no data rows.");
  const doc = await PDFDocument.create();
  const font = await doc.embedFont(StandardFonts.Helvetica);
  const bold = await doc.embedFont(StandardFonts.HelveticaBold);
  const pageW = 841.89; // Landscape A4 for tables
  const pageH = 595.28;
  const margin = 32;
  const colCount = Math.max(...rows.map((r) => r.length), 1);
  const colW = (pageW - margin * 2) / colCount;
  const rowH = 20;

  let page = doc.addPage([pageW, pageH]);
  let y = pageH - margin;
  page.drawText(safeLatin(title).text, { x: margin, y, size: 14, font: bold, color: rgb(0.11, 0.1, 0.09) });
  y -= 26;

  rows.forEach((row, rIdx) => {
    if (y < margin + rowH) {
      page = doc.addPage([pageW, pageH]);
      y = pageH - margin;
    }
    if (rIdx === 0) {
      page.drawRectangle({ x: margin, y: y - 4, width: pageW - margin * 2, height: rowH, color: rgb(0.95, 0.93, 0.88) });
    }
    row.forEach((cell, cIdx) => {
      const clean = safeLatin(String(cell ?? "")).text;
      const maxChars = Math.max(4, Math.floor(colW / 5.2));
      const clipped = clean.length > maxChars ? `${clean.slice(0, maxChars - 1)}…` : clean;
      page.drawText(clipped, {
        x: margin + cIdx * colW + 4,
        y: y + 2,
        size: 8.5,
        font: rIdx === 0 ? bold : font,
        color: rgb(0.15, 0.14, 0.12),
      });
    });
    page.drawLine({
      start: { x: margin, y: y - 4 },
      end: { x: pageW - margin, y: y - 4 },
      thickness: 0.4,
      color: rgb(0.88, 0.85, 0.8),
    });
    y -= rowH;
  });

  return doc.save();
}

export function buildPdfJsonExport(
  title: string,
  pages: string[],
  metadata: Record<string, string | number>
): string {
  return JSON.stringify(
    {
      schema: "swadhyay.pdf.extract.v1",
      exportedAt: new Date().toISOString(),
      title,
      metadata,
      pageCount: pages.length,
      pages: pages.map((text, index) => ({
        pageNumber: index + 1,
        charCount: text.length,
        wordCount: text.trim() ? text.trim().split(/\s+/).length : 0,
        text,
      })),
    },
    null,
    2
  );
}

function escapeHtml(raw: string): string {
  return raw
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

export function buildPdfHtmlExport(title: string, pages: string[]): string {
  const safeTitle = escapeHtml(title || "Swadhyay PDF Export");
  const sections = pages
    .map(
      (p, i) =>
        `  <section style="margin:1.5rem 0;padding:1.25rem;border:1px solid #E2DACB;border-radius:10px;background:#FFFFFF;">\n` +
        `    <h2 style="margin:0 0 0.75rem;font-size:0.9rem;color:#635D52;">Page ${i + 1}</h2>\n` +
        `    <p style="margin:0;white-space:pre-wrap;line-height:1.72;">${escapeHtml(p)}</p>\n` +
        `  </section>`
    )
    .join("\n");
  return `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>${safeTitle}</title>
</head>
<body style="max-width:820px;margin:0 auto;padding:2rem 1rem;background:#FAF8F3;color:#1C1A16;font-family:Georgia,serif;">
  <h1 style="margin:0 0 1rem;">${safeTitle}</h1>
${sections}
</body>
</html>`;
}

export function extractTablesToCsv(pages: string[]): string {
  const rows: string[][] = [["Page", "Col1", "Col2", "Col3", "Col4", "Col5"]];
  pages.forEach((text, i) => {
    for (const line of text.split(/\r?\n/)) {
      const trimmed = line.trim();
      if (!trimmed) continue;
      // Split on tabs or 2+ spaces for columnar lines
      const cols = trimmed.includes("\t")
        ? trimmed.split("\t").map((c) => c.trim())
        : trimmed.split(/\s{2,}/).map((c) => c.trim());
      if (cols.length >= 2) {
        rows.push([String(i + 1), ...cols.slice(0, 5)]);
      }
    }
  });
  return serializeCsv(rows);
}
