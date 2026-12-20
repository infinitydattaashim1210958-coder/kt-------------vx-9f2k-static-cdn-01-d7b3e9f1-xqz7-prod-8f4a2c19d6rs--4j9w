import type { WorkflowDef, WorkflowStep, WorkflowStepType } from "../types/workspace";
import {
  addPageNumbersToPdf,
  addWatermarkToPdf,
  compressPdf,
  exportPdfToImagesZip,
  getPdfPageCount,
  mergePdfs,
  parsePageRanges,
  reversePdfPages,
  rotateAllPages,
  sanitizePdf,
  splitPdfByIndices,
  stripPdfMetadata,
} from "./pdfEngine";

export interface StepCatalogItem {
  type: WorkflowStepType;
  label: string;
  description: string;
  acceptsMultiple?: boolean;
  outputType: "pdf" | "zip";
  defaultParams: Record<string, string | number | boolean>;
}

export const WORKFLOW_STEP_CATALOG: StepCatalogItem[] = [
  {
    type: "merge",
    label: "Merge PDFs",
    description: "Combine all selected input PDFs into a single document.",
    acceptsMultiple: true,
    outputType: "pdf",
    defaultParams: {},
  },
  {
    type: "split",
    label: "Extract Page Range",
    description: "Keep only specified pages (e.g. 1-5, 8).",
    outputType: "pdf",
    defaultParams: { range: "1-3" },
  },
  {
    type: "rotate",
    label: "Rotate Pages",
    description: "Rotate every page clockwise by 90°, 180°, or 270°.",
    outputType: "pdf",
    defaultParams: { angle: 90 },
  },
  {
    type: "reverse",
    label: "Reverse Page Order",
    description: "Invert the page order from last page to first.",
    outputType: "pdf",
    defaultParams: {},
  },
  {
    type: "watermark",
    label: "Add Text Watermark",
    description: "Stamp diagonal watermark text onto every page.",
    outputType: "pdf",
    defaultParams: { text: "SWADHYAY STUDY COPY", opacity: 0.2 },
  },
  {
    type: "pageNumbers",
    label: "Add Page Numbers",
    description: "Add sequential page numbering in the bottom margin.",
    outputType: "pdf",
    defaultParams: { prefix: "Page ", position: "bottom-center" },
  },
  {
    type: "compress",
    label: "Compress PDF",
    description: "Raster downsample + JPEG re-encode (keeps original if larger).",
    outputType: "pdf",
    defaultParams: { scale: 1.25, quality: 0.62, grayscale: false },
  },
  {
    type: "stripMetadata",
    label: "Strip Metadata",
    description: "Remove Title, Author, Subject, Keywords, Creator, Producer.",
    outputType: "pdf",
    defaultParams: {},
  },
  {
    type: "sanitize",
    label: "Sanitize PDF",
    description: "Rebuild PDF without JavaScript/auto-actions/metadata.",
    outputType: "pdf",
    defaultParams: {},
  },
  {
    type: "exportImagesZip",
    label: "Export Pages as Images (ZIP)",
    description: "Terminal step: render each page to PNG and package into ZIP.",
    outputType: "zip",
    defaultParams: { format: "png", scale: 1.5 },
  },
];

export const DEFAULT_WORKFLOWS: WorkflowDef[] = [
  {
    id: "tpl-study-clean",
    name: "Study Copy Pipeline",
    description: "Rotate 90°, compress, add watermark, and number pages.",
    createdAt: 1,
    steps: [
      { id: "s1", type: "sanitize", params: {} },
      { id: "s2", type: "watermark", params: { text: "STUDY COPY", opacity: 0.18 } },
      { id: "s3", type: "pageNumbers", params: { prefix: "Page ", position: "bottom-center" } },
    ],
  },
  {
    id: "tpl-merge-archive",
    name: "Merge & Clean Pack",
    description: "Merge multiple PDFs, strip metadata, and add page numbers.",
    createdAt: 2,
    steps: [
      { id: "s1", type: "merge", params: {} },
      { id: "s2", type: "stripMetadata", params: {} },
      { id: "s3", type: "pageNumbers", params: { prefix: "p. ", position: "bottom-right" } },
    ],
  },
  {
    id: "tpl-export-png",
    name: "Sanitize & Export PNG ZIP",
    description: "Rebuild clean PDF and export all pages as PNG images in a ZIP.",
    createdAt: 3,
    steps: [
      { id: "s1", type: "sanitize", params: {} },
      { id: "s2", type: "exportImagesZip", params: { format: "png", scale: 1.5 } },
    ],
  },
];

export function validateWorkflowSteps(steps: WorkflowStep[]): { valid: boolean; errors: string[] } {
  const errors: string[] = [];
  if (steps.length === 0) {
    return { valid: false, errors: ["Workflow must contain at least one step."] };
  }
  for (let i = 0; i < steps.length; i++) {
    const step = steps[i];
    if (step.type === "merge" && i > 0) {
      errors.push(`Step ${i + 1} (Merge PDFs) must be the first step so it can combine multiple inputs.`);
    }
    if (step.type === "exportImagesZip" && i < steps.length - 1) {
      errors.push(`Step ${i + 1} (Export Images ZIP) outputs a ZIP and must be the final step.`);
    }
  }
  return { valid: errors.length === 0, errors };
}

export async function runWorkflow(
  workflow: WorkflowDef,
  inputs: Array<{ name: string; bytes: Uint8Array }>,
  options: {
    signal?: AbortSignal;
    onStep?: (index: number, label: string) => void;
  } = {}
): Promise<{ outputBytes: Uint8Array; outputFormat: "pdf" | "zip"; outputName: string; log: string[] }> {
  const check = validateWorkflowSteps(workflow.steps);
  if (!check.valid) throw new Error(check.errors.join(" "));
  if (inputs.length === 0) throw new Error("Select at least 1 input PDF.");

  const log: string[] = [];
  let currentBytes = inputs[0].bytes;
  let outputFormat: "pdf" | "zip" = "pdf";
  const baseName = inputs[0].name.replace(/\.pdf$/i, "") || "workflow_output";

  for (let i = 0; i < workflow.steps.length; i++) {
    if (options.signal?.aborted) {
      throw new Error("Workflow cancelled by user.");
    }
    const step = workflow.steps[i];
    const meta = WORKFLOW_STEP_CATALOG.find((c) => c.type === step.type);
    options.onStep?.(i, meta?.label ?? step.type);

    switch (step.type) {
      case "merge":
        if (inputs.length < 2) {
          log.push(`Step ${i + 1}: Single PDF provided — passed through without merging.`);
        } else {
          currentBytes = await mergePdfs(inputs.map((x) => x.bytes));
          log.push(`Step ${i + 1}: Merged ${inputs.length} PDFs.`);
        }
        break;
      case "split": {
        const range = String(step.params.range ?? "1-1");
        const count = await getPdfPageCount(currentBytes);
        const indices = parsePageRanges(range, count);
        if (indices.length === 0) throw new Error(`Step ${i + 1}: Invalid range "${range}" for ${count} pages.`);
        currentBytes = await splitPdfByIndices(currentBytes, indices);
        log.push(`Step ${i + 1}: Extracted ${indices.length} page(s) (${range}).`);
        break;
      }
      case "rotate": {
        const angle = Number(step.params.angle ?? 90);
        currentBytes = await rotateAllPages(currentBytes, angle);
        log.push(`Step ${i + 1}: Rotated pages by ${angle}°.`);
        break;
      }
      case "reverse":
        currentBytes = await reversePdfPages(currentBytes);
        log.push(`Step ${i + 1}: Reversed page order.`);
        break;
      case "watermark": {
        const text = String(step.params.text ?? "STUDY COPY");
        const opacity = Number(step.params.opacity ?? 0.2);
        currentBytes = await addWatermarkToPdf(currentBytes, text, { opacity });
        log.push(`Step ${i + 1}: Added watermark "${text}".`);
        break;
      }
      case "pageNumbers": {
        const prefix = String(step.params.prefix ?? "Page ");
        const position = (step.params.position as "bottom-center" | "bottom-right" | "top-right") || "bottom-center";
        currentBytes = await addPageNumbersToPdf(currentBytes, { prefix, position });
        log.push(`Step ${i + 1}: Added page numbers (${position}).`);
        break;
      }
      case "compress": {
        const res = await compressPdf(currentBytes, {
          scale: Number(step.params.scale ?? 1.25),
          jpegQuality: Number(step.params.quality ?? 0.62),
          grayscale: Boolean(step.params.grayscale),
        });
        currentBytes = res.bytes;
        log.push(
          res.keptOriginal
            ? `Step ${i + 1}: Compression skipped (output was larger); kept original.`
            : `Step ${i + 1}: Compressed by ${res.savedPercent}% (${res.originalBytes} → ${res.compressedBytes} B).`
        );
        break;
      }
      case "stripMetadata":
        currentBytes = await stripPdfMetadata(currentBytes);
        log.push(`Step ${i + 1}: Stripped document metadata.`);
        break;
      case "sanitize": {
        const res = await sanitizePdf(currentBytes);
        currentBytes = res.bytes;
        log.push(`Step ${i + 1}: Sanitized (${res.beforeFindings.length} → ${res.afterFindings.length} tokens).`);
        break;
      }
      case "exportImagesZip": {
        const fmt = step.params.format === "jpeg" ? "jpeg" : "png";
        const scale = Number(step.params.scale ?? 1.5);
        currentBytes = await exportPdfToImagesZip(currentBytes, baseName, fmt, scale);
        outputFormat = "zip";
        log.push(`Step ${i + 1}: Exported pages as ${fmt.toUpperCase()} ZIP.`);
        break;
      }
    }
  }

  return {
    outputBytes: currentBytes,
    outputFormat,
    outputName: `${baseName}_${workflow.name.toLowerCase().replace(/[^a-z0-9]+/g, "_")}.${outputFormat}`,
    log,
  };
}
