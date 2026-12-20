import type { DocFormat } from "../types/workspace";

export const MAX_PDF_BYTES = 100 * 1024 * 1024; // 100 MB
export const MAX_IMAGE_BYTES = 25 * 1024 * 1024; // 25 MB
export const MAX_ARCHIVE_BYTES = 100 * 1024 * 1024; // 100 MB

export function formatBytes(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes <= 0) return "0 B";
  if (bytes < 1024) return `${Math.round(bytes)} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

export function sanitizeFilename(name: string, fallback = "document"): string {
  const cleaned = name
    .replace(/[\u0000-\u001f\u007f]/g, "")
    .replace(/[\\/:*?"<>|]+/g, "_")
    .replace(/\.{2,}/g, ".")
    .trim();
  return cleaned || fallback;
}

export function detectFormat(filename: string, mimeType = ""): DocFormat {
  const ext = filename.split(".").pop()?.toLowerCase() ?? "";
  if (ext === "pdf" || mimeType === "application/pdf") return "PDF";
  if (ext === "md" || ext === "markdown" || mimeType === "text/markdown") return "MD";
  if (ext === "txt" || ext === "log" || mimeType === "text/plain") return "TXT";
  if (ext === "html" || ext === "htm" || mimeType === "text/html") return "HTML";
  if (ext === "docx" || mimeType.includes("wordprocessingml")) return "DOCX";
  if (ext === "csv" || ext === "tsv" || mimeType === "text/csv") return "CSV";
  if (
    ["png", "jpg", "jpeg", "webp", "bmp", "gif"].includes(ext) ||
    mimeType.startsWith("image/")
  ) {
    return "IMAGE";
  }
  if (ext === "zip" || mimeType.includes("zip")) return "ZIP";
  return "OTHER";
}

export function validateFileSize(size: number, format: DocFormat): { ok: boolean; error?: string } {
  const limit = format === "IMAGE" ? MAX_IMAGE_BYTES : format === "ZIP" ? MAX_ARCHIVE_BYTES : MAX_PDF_BYTES;
  if (size > limit) {
    return {
      ok: false,
      error: `File exceeds the ${formatBytes(limit)} safety limit (${formatBytes(size)}).`,
    };
  }
  return { ok: true };
}

/** Check PDF magic bytes (%PDF-). */
export function hasPdfMagicBytes(bytes: Uint8Array): boolean {
  if (bytes.length < 5) return false;
  return (
    bytes[0] === 0x25 && // %
    bytes[1] === 0x50 && // P
    bytes[2] === 0x44 && // D
    bytes[3] === 0x46 && // F
    bytes[4] === 0x2d // -
  );
}

/** Check ZIP magic bytes (PK\x03\x04 or PK\x05\x06). */
export function hasZipMagicBytes(bytes: Uint8Array): boolean {
  if (bytes.length < 4) return false;
  return (
    bytes[0] === 0x50 &&
    bytes[1] === 0x4b &&
    ((bytes[2] === 0x03 && bytes[3] === 0x04) || (bytes[2] === 0x05 && bytes[3] === 0x06))
  );
}

/**
 * Validate a ZIP entry path against ZIP Slip (path traversal, absolute paths,
 * Windows drive letters, null bytes).
 */
export function isSafeZipEntryPath(entryName: string): { safe: boolean; reason?: string } {
  if (!entryName || entryName.includes("\0")) {
    return { safe: false, reason: "Empty path or null byte" };
  }
  if (entryName.startsWith("/") || entryName.startsWith("\\")) {
    return { safe: false, reason: "Absolute path not permitted" };
  }
  if (/^[a-zA-Z]:/.test(entryName)) {
    return { safe: false, reason: "Drive-prefixed path not permitted" };
  }
  const normalized = entryName.replace(/\\/g, "/");
  const segments = normalized.split("/");
  if (segments.some((s) => s === "..")) {
    return { safe: false, reason: "Parent directory traversal (..) detected" };
  }
  return { safe: true };
}

/** Strip dangerous scripts/handlers/iframes before displaying imported HTML. */
export function sanitizeHtmlPreview(html: string): string {
  return html
    .replace(/<script[\s\S]*?<\/script>/gi, "")
    .replace(/<iframe[\s\S]*?<\/iframe>/gi, "")
    .replace(/<object[\s\S]*?<\/object>/gi, "")
    .replace(/<embed[\s\S]*?>/gi, "")
    .replace(/\son[a-z]+\s*=\s*(?:"[^"]*"|'[^']*'|[^\s>]+)/gi, "")
    .replace(/(href|src)\s*=\s*["']\s*javascript:[^"']*["']/gi, '$1="#"');
}

/** Trigger browser file download cleanly and revoke object URL afterward. */
export function downloadBlob(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = sanitizeFilename(filename);
  document.body.appendChild(a);
  a.click();
  a.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 10_000);
}
