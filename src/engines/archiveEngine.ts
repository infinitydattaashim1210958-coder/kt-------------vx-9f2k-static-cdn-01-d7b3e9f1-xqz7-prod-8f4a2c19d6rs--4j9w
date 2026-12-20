import JSZip from "jszip";
import { isSafeZipEntryPath } from "./securityGuards.ts";

export const MAX_ZIP_ENTRIES = 500;
export const MAX_ENTRY_BYTES = 64 * 1024 * 1024; // 64 MB
export const MAX_TOTAL_BYTES = 150 * 1024 * 1024; // 150 MB
export const MAX_RATIO_WARN = 100;

export interface ZipEntryReport {
  name: string;
  isDir: boolean;
  compressedBytes: number;
  uncompressedBytes: number;
  safe: boolean;
  warning?: string;
}

export interface ZipInspectionResult {
  entries: ZipEntryReport[];
  totalCompressed: number;
  totalUncompressed: number;
  warnings: string[];
  blockedCount: number;
}

/**
 * Inspect a ZIP file safely with ZIP-Slip path validation and decompression bomb checks.
 */
export async function inspectZip(bytes: Uint8Array): Promise<ZipInspectionResult> {
  const zip = await JSZip.loadAsync(bytes);
  const warnings: string[] = [];
  const entries: ZipEntryReport[] = [];
  let totalCompressed = 0;
  let totalUncompressed = 0;
  let blockedCount = 0;

  const keys = Object.keys(zip.files);
  if (keys.length > MAX_ZIP_ENTRIES) {
    warnings.push(`Archive contains ${keys.length} entries (exceeds recommended limit ${MAX_ZIP_ENTRIES}).`);
  }

  for (const name of keys) {
    const f = zip.files[name];
    const safety = isSafeZipEntryPath(name);
    // Access internal metadata if exposed by JSZip without decompressing
    const data = (f as unknown as { _data?: { compressedSize?: number; uncompressedSize?: number } })._data;
    const compressedBytes = Number(data?.compressedSize ?? 0);
    const uncompressedBytes = Number(data?.uncompressedSize ?? 0);
    totalCompressed += compressedBytes;
    totalUncompressed += uncompressedBytes;

    let warning: string | undefined;
    let safe = safety.safe;
    if (!safety.safe) {
      warning = safety.reason;
      blockedCount++;
    } else if (uncompressedBytes > MAX_ENTRY_BYTES) {
      safe = false;
      warning = `Entry exceeds ${Math.round(MAX_ENTRY_BYTES / (1024 * 1024))} MB limit`;
      blockedCount++;
    } else if (compressedBytes > 0 && uncompressedBytes / compressedBytes > MAX_RATIO_WARN) {
      warning = `High compression ratio (${Math.round(uncompressedBytes / compressedBytes)}:1) — possible bomb`;
      warnings.push(`${name}: ${warning}`);
    }

    entries.push({
      name,
      isDir: f.dir,
      compressedBytes,
      uncompressedBytes,
      safe,
      warning,
    });
  }

  if (totalUncompressed > MAX_TOTAL_BYTES) {
    warnings.push(`Declared total uncompressed size exceeds ${Math.round(MAX_TOTAL_BYTES / (1024 * 1024))} MB limit.`);
  }

  return { entries, totalCompressed, totalUncompressed, warnings, blockedCount };
}

/**
 * Safely extract a single entry from a ZIP after verifying path safety and enforcing actual byte cap.
 */
export async function extractSafeZipEntry(zipBytes: Uint8Array, entryName: string): Promise<Uint8Array> {
  const safety = isSafeZipEntryPath(entryName);
  if (!safety.safe) {
    throw new Error(`Blocked unsafe archive entry "${entryName}": ${safety.reason}`);
  }
  const zip = await JSZip.loadAsync(zipBytes);
  const entry = zip.files[entryName];
  if (!entry || entry.dir) {
    throw new Error(`Entry "${entryName}" not found or is a directory.`);
  }
  const content = await entry.async("uint8array");
  if (content.byteLength > MAX_ENTRY_BYTES) {
    throw new Error(`Entry "${entryName}" exceeds the maximum allowed extracted size.`);
  }
  return content;
}

/** Create a clean ZIP archive from multiple named byte arrays. */
export async function createZip(
  files: Array<{ name: string; data: Uint8Array }>
): Promise<Uint8Array> {
  const zip = new JSZip();
  const seen = new Set<string>();
  for (const f of files) {
    let safeName = f.name.replace(/\\/g, "/").replace(/^\/+/, "").replace(/\.\./g, "_").trim() || "file.bin";
    if (seen.has(safeName)) {
      const dot = safeName.lastIndexOf(".");
      const base = dot > 0 ? safeName.slice(0, dot) : safeName;
      const ext = dot > 0 ? safeName.slice(dot) : "";
      let i = 2;
      while (seen.has(`${base}_${i}${ext}`)) i++;
      safeName = `${base}_${i}${ext}`;
    }
    seen.add(safeName);
    zip.file(safeName, f.data);
  }
  return zip.generateAsync({ type: "uint8array", compression: "DEFLATE", compressionOptions: { level: 6 } });
}
